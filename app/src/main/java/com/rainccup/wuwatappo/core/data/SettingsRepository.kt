package com.rainccup.wuwatappo.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.math.roundToInt

/**
 * 用户设置仓库：主题、自动开箱、悬浮窗参数、随机换装等。
 *
 * 所有值都暴露为冷 Flow，DataStore 变更会自动推送；写入方法负责范围校验
 * （如缩放 0.5~1.5、透明度 0.2~1）。滚动条拖动中的预览值不写这里，见
 * [OverlayScaleState]。
 */
class SettingsRepository(private val dataStore: DataStore<Preferences>) {

    val darkTheme: Flow<Boolean> = dataStore.data.map { it[PrefKeys.darkTheme] ?: false }

    val autoClaim: Flow<Boolean> = dataStore.data.map { it[PrefKeys.autoClaim] ?: false }

    val autoReplenishClicks: Flow<Boolean> =
        dataStore.data.map { it[PrefKeys.autoReplenishClicks] ?: false }

    val overlayEnabled: Flow<Boolean> = dataStore.data.map { it[PrefKeys.overlayEnabled] ?: false }

    val randomCharacter: Flow<Boolean> = dataStore.data.map { it[PrefKeys.randomCharacter] ?: false }

    val randomAccessory: Flow<Boolean> = dataStore.data.map { it[PrefKeys.randomAccessory] ?: false }

    val randomScope: Flow<String> = dataStore.data.map { it[PrefKeys.randomScope] ?: SCOPE_BAG }

    val chestVisibility: Flow<ChestVisibility> = dataStore.data.map { preferences ->
        val stored = preferences[PrefKeys.chestVisibility]
        ChestVisibility.entries.firstOrNull { it.name == stored }
            ?: if (preferences[PrefKeys.alwaysShowChest] == true) {
                ChestVisibility.ALWAYS
            } else {
                ChestVisibility.READY
            }
    }

    val showClickCount: Flow<Boolean> = dataStore.data.map { it[PrefKeys.showClickCount] ?: true }

    /** 房间怪盗模式：开启后把其他玩家的点击计入自己的点击数。 */
    val phantomThief: Flow<Boolean> = dataStore.data.map { it[PrefKeys.phantomThief] ?: false }

    /** 悬浮窗位置；null 表示使用默认右上角位置。 */
    val overlayPosition: Flow<Pair<Int, Int>?> = dataStore.data.map { preferences ->
        val x = preferences[PrefKeys.overlayX]
        val y = preferences[PrefKeys.overlayY]
        if (x == null || y == null) null else x to y
    }

    /** 横屏位置；null 表示还没保存过，旋转时按竖屏相对位置换算。 */
    val overlayLandscapePosition: Flow<Pair<Int, Int>?> = dataStore.data.map { preferences ->
        val x = preferences[PrefKeys.overlayLandscapeX]
        val y = preferences[PrefKeys.overlayLandscapeY]
        if (x == null || y == null) null else x to y
    }

    /**
     * 单一缩放参数，窗口宽高和 Compose 内容都按它等比缩放。
     * 旧版本保存的是独立宽高，这里用宽度/基准宽度迁移到 scale。
     */
    val overlayScale: Flow<Float> = dataStore.data.map { preferences ->
        val percent = preferences[PrefKeys.overlayScalePercent]
        val savedScale = preferences[PrefKeys.overlayScale]
        val oldWidth = preferences[PrefKeys.overlayWidthDp]
        val oldHeight = preferences[PrefKeys.overlayHeightDp]
        val value = when {
            percent != null -> percent / 100f
            savedScale != null -> savedScale
            oldWidth != null -> oldWidth.toFloat() / DEFAULT_OVERLAY_WIDTH_DP
            oldHeight != null -> oldHeight.toFloat() / DEFAULT_OVERLAY_HEIGHT_DP
            else -> DEFAULT_OVERLAY_SCALE
        }
        value.coerceIn(MIN_OVERLAY_SCALE, MAX_OVERLAY_SCALE)
    }

    val overlayOpacity: Flow<Float> = dataStore.data.map { it[PrefKeys.overlayOpacity] ?: 1f }

    val overlayTouchThrough: Flow<Boolean> = dataStore.data.map { it[PrefKeys.overlayTouchThrough] ?: false }

    val overlayAutoHideFullscreen: Flow<Boolean> =
        dataStore.data.map { it[PrefKeys.overlayAutoHideFullscreen] ?: false }

    val overlayNotification: Flow<Boolean> =
        dataStore.data.map { it[PrefKeys.overlayNotification] ?: true }

    val overlayShowChestReward: Flow<Boolean> =
        dataStore.data.map { it[PrefKeys.overlayShowChestReward] ?: true }

    /** 房间页开关：开启后用全屏悬浮窗统一展示房间内在线玩家（含自己）。 */
    val roomOverlayEnabled: Flow<Boolean> =
        dataStore.data.map { it[PrefKeys.roomOverlayEnabled] ?: false }

    /** 联机玩家桌宠位置：userId -> 归一化中心坐标 (0..1, 0..1)。 */
    val roomOverlayPositions: Flow<Map<Long, Pair<Float, Float>>> =
        dataStore.data.map { preferences ->
            parseRoomOverlayPositions(preferences[PrefKeys.roomOverlayPositions].orEmpty())
        }

    /** 联机玩家悬浮窗中单独隐藏的玩家 userId 集合。 */
    val roomOverlayHiddenUsers: Flow<Set<Long>> =
        dataStore.data.map { preferences ->
            parseRoomOverlayHiddenUsers(preferences[PrefKeys.roomOverlayHiddenUsers].orEmpty())
        }

    /** 联机玩家悬浮窗只显示在线玩家，默认开启。 */
    val roomOverlayOnlineOnly: Flow<Boolean> =
        dataStore.data.map { it[PrefKeys.roomOverlayOnlineOnly] ?: true }

    /** 联机玩家悬浮窗是否显示昵称，默认开启。 */
    val roomOverlayShowNicknames: Flow<Boolean> =
        dataStore.data.map { it[PrefKeys.roomOverlayShowNicknames] ?: true }

    val screenClickListen: Flow<Boolean> = dataStore.data.map { it[PrefKeys.screenClickListen] ?: false }

    /** 可选实验功能：用 root getevent 读取原始触摸，替代无障碍/手动点击。 */
    val rootInput: Flow<Boolean> = dataStore.data.map { it[PrefKeys.rootInput] ?: false }

    /** 悬浮窗点击时弹出已装备表情的概率，0..1。 */
    val emoteChance: Flow<Float> = dataStore.data.map {
        (it[PrefKeys.emoteChance] ?: DEFAULT_EMOTE_CHANCE).coerceIn(0f, 1f)
    }

    /** 用户选择忽略的版本；空字符串表示未忽略任何版本。 */
    val ignoredUpdateVersion: Flow<String> = dataStore.data.map {
        it[PrefKeys.ignoredUpdateVersion].orEmpty()
    }

    /** 大屏双页分割比例；默认均分。 */
    val splitPaneFraction: Flow<Float> = dataStore.data.map {
        (it[PrefKeys.splitPaneFraction] ?: 0.5f).coerceIn(0.25f, 0.75f)
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        dataStore.edit { it[PrefKeys.darkTheme] = enabled }
    }

    suspend fun setAutoClaim(enabled: Boolean) {
        dataStore.edit { it[PrefKeys.autoClaim] = enabled }
    }

    suspend fun setAutoReplenishClicks(enabled: Boolean) {
        dataStore.edit { it[PrefKeys.autoReplenishClicks] = enabled }
    }

    suspend fun setOverlayEnabled(enabled: Boolean) {
        dataStore.edit { it[PrefKeys.overlayEnabled] = enabled }
    }

    suspend fun setRandomCharacter(enabled: Boolean) {
        dataStore.edit { it[PrefKeys.randomCharacter] = enabled }
    }

    suspend fun setRandomAccessory(enabled: Boolean) {
        dataStore.edit { it[PrefKeys.randomAccessory] = enabled }
    }

    suspend fun setRandomScope(scope: String) {
        dataStore.edit { it[PrefKeys.randomScope] = scope }
    }

    suspend fun setChestVisibility(visibility: ChestVisibility) {
        dataStore.edit {
            it[PrefKeys.chestVisibility] = visibility.name
            it.remove(PrefKeys.alwaysShowChest)
        }
    }

    suspend fun setShowClickCount(enabled: Boolean) {
        dataStore.edit { it[PrefKeys.showClickCount] = enabled }
    }

    suspend fun setPhantomThief(enabled: Boolean) {
        dataStore.edit { it[PrefKeys.phantomThief] = enabled }
    }

    suspend fun setOverlayPosition(x: Int, y: Int) {
        dataStore.edit {
            it[PrefKeys.overlayX] = x
            it[PrefKeys.overlayY] = y
        }
    }

    suspend fun setOverlayLandscapePosition(x: Int, y: Int) {
        dataStore.edit {
            it[PrefKeys.overlayLandscapeX] = x
            it[PrefKeys.overlayLandscapeY] = y
        }
    }

    suspend fun resetOverlayPosition() {
        dataStore.edit {
            it.remove(PrefKeys.overlayX)
            it.remove(PrefKeys.overlayY)
            it.remove(PrefKeys.overlayLandscapeX)
            it.remove(PrefKeys.overlayLandscapeY)
        }
    }

    suspend fun setOverlayScale(scale: Float) {
        dataStore.edit {
            val percent = (scale.coerceIn(MIN_OVERLAY_SCALE, MAX_OVERLAY_SCALE) * 100).roundToInt()
            it[PrefKeys.overlayScalePercent] = percent
            it.remove(PrefKeys.overlayScale)
            it.remove(PrefKeys.overlayWidthDp)
            it.remove(PrefKeys.overlayHeightDp)
        }
    }

    suspend fun setOverlayOpacity(opacity: Float) {
        dataStore.edit { it[PrefKeys.overlayOpacity] = opacity.coerceIn(0.2f, 1f) }
    }

    suspend fun setOverlayTouchThrough(enabled: Boolean) {
        dataStore.edit { it[PrefKeys.overlayTouchThrough] = enabled }
    }

    suspend fun setOverlayAutoHideFullscreen(enabled: Boolean) {
        dataStore.edit { it[PrefKeys.overlayAutoHideFullscreen] = enabled }
    }

    suspend fun setOverlayNotification(enabled: Boolean) {
        dataStore.edit { it[PrefKeys.overlayNotification] = enabled }
    }

    suspend fun setOverlayShowChestReward(enabled: Boolean) {
        dataStore.edit { it[PrefKeys.overlayShowChestReward] = enabled }
    }

    suspend fun setRoomOverlayEnabled(enabled: Boolean) {
        dataStore.edit { it[PrefKeys.roomOverlayEnabled] = enabled }
    }

    suspend fun saveRoomOverlayPositions(positions: Map<Long, Pair<Float, Float>>) {
        dataStore.edit {
            it[PrefKeys.roomOverlayPositions] = serializeRoomOverlayPositions(positions)
        }
    }

    /** 单独控制某位玩家是否出现在联机玩家悬浮窗中。 */
    suspend fun setRoomOverlayUserVisible(userId: Long, visible: Boolean) {
        if (userId <= 0) return
        dataStore.edit { preferences ->
            val current = parseRoomOverlayHiddenUsers(
                preferences[PrefKeys.roomOverlayHiddenUsers].orEmpty()
            )
            val next = if (visible) current - userId else current + userId
            if (next.isEmpty()) {
                preferences.remove(PrefKeys.roomOverlayHiddenUsers)
            } else {
                preferences[PrefKeys.roomOverlayHiddenUsers] = serializeRoomOverlayHiddenUsers(next)
            }
        }
    }

    /** 退出房间时清空联机玩家桌宠的隐藏状态与坐标，下次进入房间重新开始。 */
    suspend fun clearRoomOverlayMemberState() {
        dataStore.edit { preferences ->
            preferences.remove(PrefKeys.roomOverlayHiddenUsers)
            preferences.remove(PrefKeys.roomOverlayPositions)
        }
    }

    suspend fun setRoomOverlayOnlineOnly(enabled: Boolean) {
        dataStore.edit { it[PrefKeys.roomOverlayOnlineOnly] = enabled }
    }

    suspend fun setRoomOverlayShowNicknames(enabled: Boolean) {
        dataStore.edit { it[PrefKeys.roomOverlayShowNicknames] = enabled }
    }

    suspend fun setScreenClickListen(enabled: Boolean) {
        dataStore.edit { it[PrefKeys.screenClickListen] = enabled }
    }

    suspend fun setRootInput(enabled: Boolean) {
        dataStore.edit { it[PrefKeys.rootInput] = enabled }
    }

    suspend fun setEmoteChance(chance: Float) {
        dataStore.edit { it[PrefKeys.emoteChance] = chance.coerceIn(0f, 1f) }
    }

    suspend fun setSplitPaneFraction(fraction: Float) {
        dataStore.edit { it[PrefKeys.splitPaneFraction] = fraction.coerceIn(0.25f, 0.75f) }
    }

    /**
     * 记录当前启动的版本号，并返回上一次记录的值。
     * 返回 null 表示升级前没有记录（包括首次安装或首次引入版本记录）。
     */
    suspend fun consumePreviousVersionCode(currentCode: Int): Int? {
        var previous: Int? = null
        dataStore.edit { prefs ->
            previous = prefs[PrefKeys.lastVersionCode]
            prefs[PrefKeys.lastVersionCode] = currentCode
        }
        return previous
    }

    suspend fun setIgnoredUpdateVersion(version: String) {
        dataStore.edit {
            if (version.isBlank()) {
                it.remove(PrefKeys.ignoredUpdateVersion)
            } else {
                it[PrefKeys.ignoredUpdateVersion] = version
            }
        }
    }

    companion object {
        const val SCOPE_BAG = "bag"
        const val SCOPE_PRESETS = "presets"
        const val DEFAULT_OVERLAY_WIDTH_DP = 240
        const val DEFAULT_OVERLAY_HEIGHT_DP = 280
        const val MIN_OVERLAY_SCALE = 0.3f
        const val MAX_OVERLAY_SCALE = 1.5f
        const val DEFAULT_OVERLAY_SCALE = 1f
        const val DEFAULT_EMOTE_CHANCE = 0.30f
    }
}

private fun parseRoomOverlayPositions(raw: String): Map<Long, Pair<Float, Float>> {
    if (raw.isBlank()) return emptyMap()
    return buildMap {
        raw.split(';').forEach { entry ->
            val idPart = entry.substringBefore(':', missingDelimiterValue = "")
            val xyPart = entry.substringAfter(':', missingDelimiterValue = "")
            val id = idPart.toLongOrNull() ?: return@forEach
            val x = xyPart.substringBefore(',', missingDelimiterValue = "").toFloatOrNull()
                ?: return@forEach
            val y = xyPart.substringAfter(',', missingDelimiterValue = "").toFloatOrNull()
                ?: return@forEach
            if (!x.isFinite() || !y.isFinite()) return@forEach
            put(id, x.coerceIn(0f, 1f) to y.coerceIn(0f, 1f))
        }
    }
}

private fun serializeRoomOverlayPositions(
    positions: Map<Long, Pair<Float, Float>>,
): String = positions.entries
    .filter { it.value.first.isFinite() && it.value.second.isFinite() }
    .sortedBy { it.key }
    .joinToString(";") { [id, position] ->
        val x = position.first.coerceIn(0f, 1f)
        val y = position.second.coerceIn(0f, 1f)
        "$id:$x,$y"
    }

private fun parseRoomOverlayHiddenUsers(raw: String): Set<Long> {
    if (raw.isBlank()) return emptySet()
    return buildSet {
        raw.split(',').forEach { part ->
            val id = part.trim().toLongOrNull() ?: return@forEach
            if (id > 0) add(id)
        }
    }
}

private fun serializeRoomOverlayHiddenUsers(users: Set<Long>): String =
    users.filter { it > 0 }.sorted().joinToString(",")