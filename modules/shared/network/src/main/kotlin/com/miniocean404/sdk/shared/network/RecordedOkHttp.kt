package com.miniocean404.sdk.shared.network

import javax.inject.Qualifier

/**
 * 带网络记录拦截器的客户端限定符。其他模块可注入它，release 下不记录。
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
public annotation class RecordedOkHttp
