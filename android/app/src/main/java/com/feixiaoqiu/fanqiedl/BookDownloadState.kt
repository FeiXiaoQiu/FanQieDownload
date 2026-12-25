package com.feixiaoqiu.fanqiedl

import com.feixiaoqiu.fanqiedl.data.DownloadProgress
import com.feixiaoqiu.fanqiedl.data.DownloadResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 后台（前台服务）小说下载的共享状态，UI 与 Service 通过它解耦 */
object BookDownloadState {
    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private val _title = MutableStateFlow("")
    val title: StateFlow<String> = _title.asStateFlow()

    private val _progress = MutableStateFlow<DownloadProgress?>(null)
    val progress: StateFlow<DownloadProgress?> = _progress.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _result = MutableStateFlow<DownloadResult?>(null)
    val result: StateFlow<DownloadResult?> = _result.asStateFlow()

    fun start(title: String) {
        _title.value = title
        _running.value = true
        _progress.value = DownloadProgress(0, 0, "准备中…", 0)
        _message.value = "后台下载中"
        _result.value = null
    }

    fun progress(p: DownloadProgress) {
        _progress.value = p
        _message.value = p.message
    }

    fun complete(result: DownloadResult) {
        _running.value = false
        _progress.value = null
        _result.value = result
        _message.value = result.message
    }

    fun error(msg: String) {
        _running.value = false
        _progress.value = null
        _message.value = msg
    }

    /** UI 消费完结果后清空，避免重复弹窗 */
    fun consumeResult() {
        _result.value = null
    }

    fun reset() {
        _running.value = false
        _progress.value = null
        _message.value = null
        _title.value = ""
    }
}
