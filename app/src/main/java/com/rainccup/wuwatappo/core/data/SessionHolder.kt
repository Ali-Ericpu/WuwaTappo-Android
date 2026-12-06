package com.rainccup.wuwatappo.core.data

/**
 * 网络拦截器需要同步读取 token，DataStore 是异步的，这里保存一份最新值。
 */
class SessionHolder {
    @Volatile
    var token: String? = null
}
