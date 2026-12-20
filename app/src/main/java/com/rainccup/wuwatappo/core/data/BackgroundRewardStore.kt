package com.rainccup.wuwatappo.core.data

import com.rainccup.wuwatappo.core.model.ChestResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * 暂存应用在后台开箱获得的奖励，回到前台后由首页轮播展示。
 *
 * 只保存在进程内存中，不做持久化；进程重启或退出账号后清空。
 */
class BackgroundRewardStore {
    val rewards: StateFlow<List<ChestResult>>
        field = MutableStateFlow(emptyList())

    fun add(reward: ChestResult) {
        rewards.update { it + reward }
    }

    fun clear() {
        rewards.value = emptyList()
    }
}
