package com.rainccup.wuwatappo.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore

/** 全应用共享的 Preferences DataStore 文件。 */
val Context.wuwaDataStore: DataStore<Preferences> by preferencesDataStore(name = "wuwa")

/**
 * DataStore 的 key 字典。
 *
 * 会话、设置、悬浮窗参数和素材缓存都放在同一个 store 里；按用户区分的
 * 外观 key 通过 [appearanceCharacterId] 等方法动态生成。掉落记录已迁移到独立文件，见
 * [LootHistoryRepository]。
 */
object PrefKeys {
    val sessionToken = stringPreferencesKey("session_token")
    val sessionExpire = longPreferencesKey("session_expire")
    val sessionPlayerId = longPreferencesKey("session_player_id")
    val sessionPlayerName = stringPreferencesKey("session_player_name")
    val sessionServerId = stringPreferencesKey("session_server_id")
    val sessionLevel = stringPreferencesKey("session_level")
    val sessionHeadPhoto = stringPreferencesKey("session_head_photo")
    val sessionUid = longPreferencesKey("session_uid")
    val sessionCuid = stringPreferencesKey("session_cuid")
    val sessionCname = stringPreferencesKey("session_cname")
    val sessionPhone = stringPreferencesKey("session_phone")
    val sessionAccessToken = stringPreferencesKey("session_access_token")
    /** 当前设备是否处于休眠（非活跃）状态；冷启动时据此直接恢复休眠动画。 */
    val sessionSleeping = booleanPreferencesKey("session_sleeping")
    /** 服务端 /user/me 返回的用户 ID，外观缓存按此 ID 存取；休眠冷启动时无法再请求该接口。 */
    val sessionMeId = longPreferencesKey("session_me_id")
    val lastPhone = stringPreferencesKey("last_phone")

    val darkTheme = booleanPreferencesKey("dark_theme")
    val autoClaim = booleanPreferencesKey("auto_claim")
    val autoReplenishClicks = booleanPreferencesKey("auto_replenish_clicks")
    val overlayEnabled = booleanPreferencesKey("overlay_enabled")
    val randomCharacter = booleanPreferencesKey("random_character")
    val randomAccessory = booleanPreferencesKey("random_accessory")
    val randomScope = stringPreferencesKey("random_scope")
    val alwaysShowChest = booleanPreferencesKey("always_show_chest")
    val chestVisibility = stringPreferencesKey("chest_visibility")
    val showClickCount = booleanPreferencesKey("show_click_count")
    /** 房间怪盗模式：把其他玩家的点击计入自己的总数并上传。 */
    val phantomThief = booleanPreferencesKey("phantom_thief")
    val overlayX = intPreferencesKey("overlay_x")
    val overlayY = intPreferencesKey("overlay_y")
    /** 横屏位置，与竖屏位置分开保存。 */
    val overlayLandscapeX = intPreferencesKey("overlay_landscape_x")
    val overlayLandscapeY = intPreferencesKey("overlay_landscape_y")
    val overlayWidthDp = intPreferencesKey("overlay_width_dp")
    val overlayHeightDp = intPreferencesKey("overlay_height_dp")
    val overlayScale = floatPreferencesKey("overlay_scale")
    val overlayScalePercent = intPreferencesKey("overlay_scale_percent")
    val overlayOpacity = floatPreferencesKey("overlay_opacity")
    val overlayTouchThrough = booleanPreferencesKey("overlay_touch_through")
    val overlayAutoHideFullscreen = booleanPreferencesKey("overlay_auto_hide_fullscreen")
    val overlayNotification = booleanPreferencesKey("overlay_notification")
    val overlayShowChestReward = booleanPreferencesKey("overlay_show_chest_reward")
    /** 房间页功能开关：用全屏悬浮窗展示联机玩家桌宠（含自己）。 */
    val roomOverlayEnabled = booleanPreferencesKey("room_overlay_enabled")
    /** 联机玩家桌宠位置：userId:x,y;...，x/y 为全屏窗口内的归一化中心坐标。 */
    val roomOverlayPositions = stringPreferencesKey("room_overlay_positions")
    /** 联机玩家悬浮窗中单独隐藏的玩家 userId，逗号分隔。 */
    val roomOverlayHiddenUsers = stringPreferencesKey("room_overlay_hidden_users")
    /** 联机玩家悬浮窗是否只显示在线玩家。 */
    val roomOverlayOnlineOnly = booleanPreferencesKey("room_overlay_online_only")
    /** 联机玩家悬浮窗是否显示玩家昵称。 */
    val roomOverlayShowNicknames = booleanPreferencesKey("room_overlay_show_nicknames")
    val screenClickListen = booleanPreferencesKey("screen_click_listen")
    val rootInput = booleanPreferencesKey("root_input")
    val emoteChance = floatPreferencesKey("emote_chance")
    /** 旧版掉落记录 key，仅用于迁移到 `loot_history.json`；迁移完成后删除。 */
    val lootHistory = stringPreferencesKey("loot_history")
    /** 用户选择忽略的版本；仅抑制该版本的启动自动提醒。 */
    val ignoredUpdateVersion = stringPreferencesKey("ignored_update_version")
    /** 上次启动时的应用 versionCode，用于检测版本升级。 */
    val lastVersionCode = intPreferencesKey("last_version_code")
    /** 大屏双页左右比例，0.5 为均分；实际显示时按左右最小 1/3 再约束。 */
    val splitPaneFraction = floatPreferencesKey("split_pane_fraction")

    val assetsTs = longPreferencesKey("assets_ts")
    val dictTs = longPreferencesKey("dict_ts")

    fun appearanceCharacterId(userId: Long) = longPreferencesKey("appearance_${userId}_character_id")
    fun appearanceCharacterName(userId: Long) = stringPreferencesKey("appearance_${userId}_character_name")
    fun appearanceAccessoryId(userId: Long) = longPreferencesKey("appearance_${userId}_accessory_id")
    fun appearanceAccessoryName(userId: Long) = stringPreferencesKey("appearance_${userId}_accessory_name")
    fun appearanceEmotes(userId: Long) = stringPreferencesKey("appearance_${userId}_emotes")
}
