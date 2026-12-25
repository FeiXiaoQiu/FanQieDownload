package com.feixiaoqiu.fanqiedl.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.coroutineContext

/**
 * 并发下载引擎。
 *
 * 设计要点：
 *  1. 用 [Semaphore] 限流而非无脑 async 全开 —— 节点普遍有频率限制，
 *     并发过高会被掐断，4~6 是吞吐与稳定性的平衡点。
 *  2. 抓取 / 缓存读写通过构造参数注入，不依赖 Android API，可在 JVM 上直接单测。
 *  3. 结果按章节下标写回定长数组，保证导出顺序与目录顺序一致
 *     （并发完成顺序是乱的，绝不能 append 到 List）。
 *  4. 单章失败按 [retries] 重试，重试仍失败才标记失败；
 *     连续失败达到阈值即停止派发新任务，但**已完成的章节照常返回**，
 *     不会因为最后几章失败把整本书都丢掉。
 */
class DownloadEngine(
    private val fetch: suspend (ChapterRef, Int) -> ChapterContent,
    private val loadCache: (suspend (ChapterRef) -> ChapterContent?)? = null,
    private val saveCache: (suspend (ChapterRef, ChapterContent) -> Unit)? = null,
    private val concurrency: Int = 5,
    private val maxConsecutiveFailures: Int = 10,
    private val retries: Int = 0,
    private val retryDelayMs: Long = 1_200L,
) {
    init {
        require(concurrency in 1..16) { "并发数应在 1..16 之间" }
        require(retries in 0..5) { "重试次数应在 0..5 之间" }
    }

    data class Outcome(
        /** 按目录顺序排列的章节，失败章节带失败标记；中止后未抓取的章节不在其中 */
        val chapters: List<ChapterContent>,
        val errorCount: Int,
        val cachedCount: Int,
        val abortedReason: String?,
    )

    suspend fun run(
        chapters: List<ChapterRef>,
        resume: Boolean,
        onProgress: ((done: Int, total: Int, cached: Int) -> Unit)? = null,
    ): Outcome = coroutineScope {
        val total = chapters.size
        if (total == 0) return@coroutineScope Outcome(emptyList(), 0, 0, null)

        val slots = arrayOfNulls<ChapterContent>(total)
        val sem = Semaphore(concurrency)
        // 缓存读写串行化：抓取是并发的，调用方的缓存实现未必线程安全
        val cacheLock = Mutex()
        val done = AtomicInteger(0)
        val errors = AtomicInteger(0)
        val cached = AtomicInteger(0)
        val consecutive = AtomicInteger(0)
        val aborted = AtomicBoolean(false)
        val abortReason = AtomicReference<String?>(null)

        chapters.mapIndexed { idx, ch ->
            async(Dispatchers.IO) {
                sem.withPermit {
                    coroutineContext.ensureActive()
                    // 已触发中止：剩余任务直接放弃，不再发请求
                    if (aborted.get()) return@withPermit

                    val fallbackTitle = ch.title.ifBlank { "第${idx + 1}章" }

                    // 1) 先尝试命中缓存
                    if (resume && loadCache != null) {
                        val hit = runCatching {
                            cacheLock.withLock { loadCache.invoke(ch) }
                        }.getOrNull()
                        if (hit != null) {
                            slots[idx] = hit
                            cached.incrementAndGet()
                            consecutive.set(0)
                            onProgress?.invoke(done.incrementAndGet(), total, cached.get())
                            return@withPermit
                        }
                    }

                    // 2) 真正抓取（失败按 retries 重试，重试仍失败才标记）
                    var lastError: Exception? = null
                    var attempt = 0
                    while (attempt <= retries) {
                        try {
                            val got = fetch(ch, idx)
                            slots[idx] = got
                            consecutive.set(0)
                            if (resume && saveCache != null) {
                                runCatching {
                                    cacheLock.withLock { saveCache.invoke(ch, got) }
                                }
                            }
                            lastError = null
                            break
                        } catch (e: Exception) {
                            // 取消信号必须继续抛出，否则协程无法及时停止
                            coroutineContext.ensureActive()
                            lastError = e
                            if (attempt < retries) {
                                attempt++
                                delay(retryDelayMs)
                            } else {
                                break
                            }
                        }
                    }

                    if (lastError != null) {
                        slots[idx] = ChapterContent(
                            fallbackTitle,
                            "【本章获取失败：${lastError.message ?: "未知错误"}】",
                        )
                        errors.incrementAndGet()
                        if (consecutive.incrementAndGet() >= maxConsecutiveFailures) {
                            aborted.set(true)
                            abortReason.compareAndSet(
                                null,
                                "连续 ${consecutive.get()} 章获取失败",
                            )
                        }
                    }

                    onProgress?.invoke(done.incrementAndGet(), total, cached.get())
                }
            }
        }.forEach { it.await() }

        Outcome(
            chapters = slots.filterNotNull(),
            errorCount = errors.get(),
            cachedCount = cached.get(),
            abortedReason = abortReason.get(),
        )
    }
}
