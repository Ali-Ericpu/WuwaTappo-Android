package com.rainccup.wuwatappo.core.data

import android.content.Context
import android.content.SharedPreferences
import com.rainccup.wuwatappo.core.model.Appearance
import com.rainccup.wuwatappo.core.model.Player
import com.rainccup.wuwatappo.core.model.SdkAccount
import com.rainccup.wuwatappo.core.model.Session
import java.security.SecureRandom

class SessionStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("wuwa_tappo", Context.MODE_PRIVATE)

    val deviceNum: String
        get() = prefs.getString(KEY_DEVICE, null) ?: randomDeviceNum().also {
            prefs.edit().putString(KEY_DEVICE, it).apply()
        }

    val cid: String
        get() = prefs.getString(KEY_CID, null) ?: randomHex(32).also {
            prefs.edit().putString(KEY_CID, it).apply()
        }

    val token: String? get() = prefs.getString(KEY_TOKEN, null)

    fun newFrid(): String = randomHex(32)

    var phone: String
        get() = prefs.getString(KEY_PHONE, "") ?: ""
        set(value) = prefs.edit().putString(KEY_PHONE, value).apply()

    var lastPhone: String
        get() = prefs.getString(KEY_LAST_PHONE, "") ?: ""
        set(value) = prefs.edit().putString(KEY_LAST_PHONE, value).apply()

    fun saveSession(session: Session) {
        prefs.edit()
            .putString(KEY_TOKEN, session.token)
            .putLong(KEY_EXPIRE, session.expireTime)
            .putLong(KEY_SDK_UID, session.account.uid)
            .putString(KEY_CUID, session.account.cuid)
            .putString(KEY_CNAME, session.account.cname)
            .putString(KEY_ACCESS_TOKEN, session.account.accessToken)
            .putLong(KEY_PLAYER_ID, session.player.playerId)
            .putString(KEY_PLAYER_NAME, session.player.playerName)
            .putString(KEY_SERVER_ID, session.player.serverId)
            .putInt(KEY_LEVEL, session.player.level)
            .putString(KEY_HEAD_PHOTO, session.player.headPhoto)
            .apply()
    }

    fun loadSession(): Session? {
        val token = token ?: return null
        val expire = prefs.getLong(KEY_EXPIRE, 0)
        if (expire in 1 until System.currentTimeMillis()) return null
        val playerId = prefs.getLong(KEY_PLAYER_ID, 0)
        if (playerId == 0L) return null
        return Session(
            token = token,
            expireTime = expire,
            player = Player(
                playerId = playerId,
                playerName = prefs.getString(KEY_PLAYER_NAME, "") ?: "",
                serverId = prefs.getString(KEY_SERVER_ID, "") ?: "",
                level = prefs.getInt(KEY_LEVEL, 0),
                headPhoto = prefs.getString(KEY_HEAD_PHOTO, "") ?: "",
            ),
            account = SdkAccount(
                uid = prefs.getLong(KEY_SDK_UID, 0),
                cuid = prefs.getString(KEY_CUID, "") ?: "",
                cname = prefs.getString(KEY_CNAME, "") ?: "",
                phone = phone,
                accessToken = prefs.getString(KEY_ACCESS_TOKEN, "") ?: "",
            ),
        )
    }

    fun clearSession() {
        prefs.edit()
            .remove(KEY_TOKEN)
            .remove(KEY_EXPIRE)
            .remove(KEY_PLAYER_ID)
            .remove(KEY_PLAYER_NAME)
            .remove(KEY_SERVER_ID)
            .remove(KEY_LEVEL)
            .remove(KEY_HEAD_PHOTO)
            .remove(KEY_ACCESS_TOKEN)
            .apply()
    }

    fun loadAppearance(userId: Long): Appearance? {
        val characterId = prefs.getLong(appearanceKey(userId, "character_id"), 0)
        val accessoryId = prefs.getLong(appearanceKey(userId, "accessory_id"), 0)
        if (characterId == 0L && accessoryId == 0L) return null
        return Appearance(
            characterId = characterId,
            characterName = prefs.getString(appearanceKey(userId, "character_name"), "") ?: "",
            accessoryId = accessoryId,
            accessoryName = prefs.getString(appearanceKey(userId, "accessory_name"), "") ?: "",
            emoteIds = prefs.getString(appearanceKey(userId, "emotes"), "")
                ?.split(',')
                ?.mapNotNull { it.toLongOrNull() }
                ?: emptyList(),
        )
    }

    fun saveAppearance(userId: Long, appearance: Appearance?) {
        val editor = prefs.edit()
        val keys = listOf("character_id", "character_name", "accessory_id", "accessory_name", "emotes")
        if (appearance == null) {
            keys.forEach { editor.remove(appearanceKey(userId, it)) }
        } else {
            editor.putLong(appearanceKey(userId, "character_id"), appearance.characterId)
            editor.putString(appearanceKey(userId, "character_name"), appearance.characterName)
            editor.putLong(appearanceKey(userId, "accessory_id"), appearance.accessoryId)
            editor.putString(appearanceKey(userId, "accessory_name"), appearance.accessoryName)
            editor.putString(appearanceKey(userId, "emotes"), appearance.emoteIds.joinToString(","))
        }
        editor.apply()
    }

    var assetsJsonTs: Long
        get() = prefs.getLong(KEY_ASSETS_TS, 0)
        set(value) = prefs.edit().putLong(KEY_ASSETS_TS, value).apply()

    var dictJsonTs: Long
        get() = prefs.getLong(KEY_DICT_TS, 0)
        set(value) = prefs.edit().putLong(KEY_DICT_TS, value).apply()

    private fun appearanceKey(userId: Long, field: String) = "appearance_${userId}_$field"

    private fun randomHex(length: Int): String {
        val chars = "0123456789abcdef"
        val random = SecureRandom()
        return buildString { repeat(length) { append(chars[random.nextInt(chars.length)]) } }
    }

    private fun randomDeviceNum(): String {
        val chars = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
        val random = SecureRandom()
        return buildString { repeat(32) { append(chars[random.nextInt(chars.length)]) } }
    }

    private companion object {
        const val KEY_DEVICE = "device_num"
        const val KEY_CID = "blm_cid"
        const val KEY_TOKEN = "token"
        const val KEY_EXPIRE = "expire_time"
        const val KEY_PHONE = "phone"
        const val KEY_LAST_PHONE = "last_phone"
        const val KEY_SDK_UID = "sdk_uid"
        const val KEY_CUID = "cuid"
        const val KEY_CNAME = "cname"
        const val KEY_ACCESS_TOKEN = "access_token"
        const val KEY_PLAYER_ID = "player_id"
        const val KEY_PLAYER_NAME = "player_name"
        const val KEY_SERVER_ID = "server_id"
        const val KEY_LEVEL = "level"
        const val KEY_HEAD_PHOTO = "head_photo"
        const val KEY_ASSETS_TS = "assets_ts"
        const val KEY_DICT_TS = "dict_ts"
    }
}
