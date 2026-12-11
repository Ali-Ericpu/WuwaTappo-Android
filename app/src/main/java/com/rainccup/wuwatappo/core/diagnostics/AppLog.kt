package com.rainccup.wuwatappo.core.diagnostics

import android.content.Context
import android.os.Build
import android.os.Process
import android.util.Log
import com.rainccup.wuwatappo.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicLong

/**
 * 应用内运行日志。
 *
 * 设计目标：用户遇到问题时不需要连电脑，直接在「设置 → 反馈与诊断」里就能拿到
 * 最近的运行日志、设备信息和崩溃记录。
 *
 * - 内存：最多保留 [MAX_MEMORY_ENTRIES] 条，超出后丢弃最旧的条目；
 * - 文件：异步写入 `files/logs/diagnostics.log`，超过 [MAX_FILE_BYTES] 时轮转为
 *   `diagnostics.log.1`，最多占用约 1 MB；
 * - 崩溃：未捕获异常会同步写入 `files/logs/last_crash.txt`，下次启动时可随诊断
 *   报告一起导出；
 * - 脱敏：所有消息在写入前都会经过 [LogFormat.scrubSensitive]，URL 只记录路径，
 *   不记录 token、手机号、验证码等敏感信息。
 *
 * 注意：日志是排障用的，不承担业务持久化职责；不要在日志里构造 UI 状态。
 */
object AppLog {
    private const val TAG = "AppLog"
    private const val MAX_MEMORY_ENTRIES = 2_000
    private const val MAX_FILE_BYTES = 512L * 1024L
    private const val LOG_DIR = "logs"
    private const val LOG_FILE = "diagnostics.log"
    private const val ROTATED_LOG_FILE = "diagnostics.log.1"
    private const val CRASH_FILE = "last_crash.txt"
    private const val MAX_CRASH_REPORT_CHARS = 16_000

    private val buffer = ArrayDeque<LogEntry>(MAX_MEMORY_ENTRIES)
    private val bufferLock = Any()

    /**
     * 日志代次。清除日志后旧队列里尚未落盘的行会被写协程丢弃，
     * 避免「清除后文件又出现旧日志」。
     */
    private val logGeneration = AtomicLong(0)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var writeQueue: Channel<PendingLine>? = null

    private data class PendingLine(val generation: Long, val text: String)

    @Volatile
    private var crashReport: String? = null

    @Volatile
    private var initialized = false

    /**
     * 在 Application.onCreate 中调用一次。
     *
     * 初始化之前的日志仍然会进入内存缓冲区，只是不会落盘；因此越早调用越好。
     */
    @Synchronized
    fun initialize(context: Context) {
        if (initialized) return
        initialized = true
        val application = context.applicationContext
        appContext = application

        val queue = Channel<PendingLine>(
            capacity = 512,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )
        writeQueue = queue
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch { consume(queue) }

        installCrashHandler(application)
        loadCrashReport(application)
        i(TAG, "logger initialized, file=${logFilePath()}")
    }

    /** 调试日志，默认不落盘。 */
    fun v(tag: String, message: String) = log(LogLevel.VERBOSE, tag, message, null)

    fun d(tag: String, message: String) = log(LogLevel.DEBUG, tag, message, null)

    fun i(tag: String, message: String) = log(LogLevel.INFO, tag, message, null)

    fun w(tag: String, message: String, throwable: Throwable? = null) =
        log(LogLevel.WARN, tag, message, throwable)

    fun e(tag: String, message: String, throwable: Throwable? = null) =
        log(LogLevel.ERROR, tag, message, throwable)

    /**
     * 写入一条日志。任何异常都被吞掉：日志系统自身绝不能影响主流程。
     */
    fun log(level: LogLevel, tag: String, message: String, throwable: Throwable? = null) {
        runCatching {
            val safeTag = tag.ifBlank { "App" }.take(32)
            val safeMessage = LogFormat.scrubSensitive(
                LogFormat.truncate(message.ifBlank { "(empty)" }),
            )
            val entry = LogEntry(
                timestamp = System.currentTimeMillis(),
                level = level,
                tag = safeTag,
                message = safeMessage,
                throwable = throwable,
            )
            if (level != LogLevel.VERBOSE) {
                synchronized(bufferLock) {
                    buffer.addLast(entry)
                    while (buffer.size > MAX_MEMORY_ENTRIES) buffer.removeFirst()
                }
            }
            if (BuildConfig.DEBUG || level >= LogLevel.WARN) {
                writeLogcat(level, safeTag, safeMessage, throwable)
            }
            if (level != LogLevel.VERBOSE) {
                writeQueue?.trySend(
                    PendingLine(logGeneration.get(), LogFormat.formatEntry(entry)),
                )
            }
        }
    }

    /** 最近 [limit] 条日志，按时间正序返回。 */
    fun snapshot(limit: Int = LogFormat.PREVIEW_LINES): String {
        val entries = synchronized(bufferLock) {
            if (limit <= 0) emptyList() else buffer.takeLast(limit)
        }
        return entries.joinToString("\n") { LogFormat.formatEntry(it) }
    }

    /** 内存中当前的日志条数，用于设置页展示。 */
    fun count(): Int = synchronized(bufferLock) { buffer.size }

    /** 完整日志文件内容（最多保留约 1 MB），用于用户导出。 */
    fun exportText(maxChars: Int = 800_000): String {
        val context = appContext
        if (context != null) {
            val file = logFile(context)
            val rotated = rotatedLogFile(context)
            val text = runCatching {
                buildString {
                    if (rotated.exists()) append(rotated.readText())
                    if (file.exists()) append(file.readText())
                }
            }.getOrDefault("")
            if (text.isNotBlank()) return text.takeLast(maxChars)
        }
        return snapshot(MAX_MEMORY_ENTRIES)
    }

    /** 上次崩溃的同步记录；没有崩溃时返回 null。 */
    fun lastCrashReport(): String? = crashReport

    /** 日志文件路径，仅用于诊断报告展示。 */
    fun logFilePath(): String {
        val context = appContext ?: return "(not initialized)"
        return logFile(context).absolutePath
    }

    /** 清除内存日志、落盘日志和上次崩溃记录。 */
    @Synchronized
    fun clear() {
        logGeneration.incrementAndGet()
        synchronized(bufferLock) { buffer.clear() }
        crashReport = null
        val context = appContext
        if (context != null) {
            runCatching { logFile(context).delete() }
            runCatching { rotatedLogFile(context).delete() }
            runCatching { crashFile(context).delete() }
        }
        i(TAG, "diagnostics cleared by user")
    }

    private fun writeLogcat(
        level: LogLevel,
        tag: String,
        message: String,
        throwable: Throwable?,
    ) {
        val priority = when (level) {
            LogLevel.VERBOSE -> Log.VERBOSE
            LogLevel.DEBUG -> Log.DEBUG
            LogLevel.INFO -> Log.INFO
            LogLevel.WARN -> Log.WARN
            LogLevel.ERROR -> Log.ERROR
        }
        if (throwable != null) {
            Log.println(priority, tag, "$message\n${Log.getStackTraceString(throwable)}")
        } else {
            Log.println(priority, tag, message)
        }
    }

    /**
     * 单写协程消费 Channel，批量追加，避免每次日志都打开/关闭文件。
     * 队列满时丢弃最旧的消息，优先保证 UI 线程不被日志阻塞。
     */
    private suspend fun consume(queue: Channel<PendingLine>) {
        for (first in queue) {
            val batch = StringBuilder(first.text.length + 128)
            batch.append(first.text).append('\n')
            var drained = 0
            while (drained < 32) {
                val next = queue.tryReceive().getOrNull() ?: break
                batch.append(next.text).append('\n')
                drained++
            }
            runCatching { appendBatch(first.generation, batch.toString()) }
        }
    }

    @Synchronized
    private fun appendBatch(generation: Long, text: String) {
        if (generation != logGeneration.get()) return
        val context = appContext ?: return
        val file = logFile(context)
        val parent = file.parentFile ?: return
        if (!parent.exists() && !parent.mkdirs()) return
        if (file.length() + text.length > MAX_FILE_BYTES) rotate(file)
        FileOutputStream(file, true).use { output ->
            output.write(text.toByteArray(Charsets.UTF_8))
        }
    }

    private fun rotate(file: File) {
        val rotated = File(file.parentFile, ROTATED_LOG_FILE)
        runCatching { rotated.delete() }
        runCatching { file.renameTo(rotated) }
    }

    private fun installCrashHandler(context: Context) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val report = buildCrashReport(context, thread, error)
                crashReport = report.take(MAX_CRASH_REPORT_CHARS)
                crashFile(context).apply {
                    parentFile?.mkdirs()
                    writeText(report.take(MAX_CRASH_REPORT_CHARS))
                }
                log(LogLevel.ERROR, "Crash", "uncaught exception on ${thread.name}", error)
            }
            previous?.uncaughtException(thread, error)
                ?: Process.killProcess(Process.myPid())
        }
    }

    private fun buildCrashReport(context: Context, thread: Thread, error: Throwable): String =
        buildString {
            val timestamp = LogFormat
                .formatLine(System.currentTimeMillis(), LogLevel.ERROR, "Crash", "")
                .substringBefore(" | E |")
            appendLine("Wuwa Tappo crash report")
            appendLine("time: $timestamp")
            appendLine("thread: ${thread.name}")
            appendLine("version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("device: ${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine()
            appendLine(LogFormat.scrubSensitive(LogFormat.stackTrace(error)))
            appendLine("---- recent logs ----")
            appendLine(snapshot(300))
        }

    private fun loadCrashReport(context: Context) {
        val file = crashFile(context)
        if (!file.exists()) return
        runCatching {
            crashReport = file.readText().take(MAX_CRASH_REPORT_CHARS)
        }
        if (crashReport != null) {
            w("Crash", "previous crash report detected, included in diagnostics")
        }
    }

    private fun logFile(context: Context): File = File(File(context.filesDir, LOG_DIR), LOG_FILE)

    private fun rotatedLogFile(context: Context): File =
        File(File(context.filesDir, LOG_DIR), ROTATED_LOG_FILE)

    private fun crashFile(context: Context): File = File(File(context.filesDir, LOG_DIR), CRASH_FILE)
}