package com.feixiaoqiu.fanqiedl

import com.feixiaoqiu.fanqiedl.data.ChapterContent
import com.feixiaoqiu.fanqiedl.data.ChapterRef
import com.feixiaoqiu.fanqiedl.data.DownloadEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class DownloadEngineTest {

    private fun chapters(n: Int) = (0 until n).map {
        ChapterRef(itemId = "item-$it", title = "第${it + 1}章", index = it)
    }

    private fun content(ch: ChapterRef) = ChapterContent(ch.title, "正文-${ch.itemId}")

    @Test
    fun `并发抓取后仍按目录顺序返回`() = runBlocking {
        val engine = DownloadEngine(
            fetch = { ch, _ ->
                // 第一章故意慢，验证不会因为完成顺序乱掉
                if (ch.itemId == "item-0") delay(60) else delay(5)
                content(ch)
            },
            concurrency = 3,
        )
        val out = engine.run(chapters(6), resume = false)
        assertEquals(6, out.chapters.size)
        assertEquals(chapters(6).map { it.title }, out.chapters.map { it.title })
        assertEquals(0, out.errorCount)
        assertNull(out.abortedReason)
    }

    @Test
    fun `并发数被信号量限制住`() = runBlocking {
        val active = AtomicInteger(0)
        val maxActive = AtomicInteger(0)
        val engine = DownloadEngine(
            fetch = { ch, _ ->
                val now = active.incrementAndGet()
                maxActive.accumulateAndGet(now) { a, b -> maxOf(a, b) }
                delay(25)
                active.decrementAndGet()
                content(ch)
            },
            concurrency = 2,
        )
        engine.run(chapters(8), resume = false)
        assertTrue("最大并发应不超过 2，实际 ${maxActive.get()}", maxActive.get() <= 2)
        assertTrue("应至少并发起来，实际 ${maxActive.get()}", maxActive.get() >= 2)
    }

    @Test
    fun `缓存命中时不抓取并计入缓存数`() = runBlocking {
        val fetched = AtomicInteger(0)
        val engine = DownloadEngine(
            fetch = { ch, _ ->
                fetched.incrementAndGet()
                content(ch)
            },
            loadCache = { ch ->
                if (ch.index % 2 == 0) ChapterContent(ch.title, "缓存-${ch.itemId}") else null
            },
            concurrency = 4,
        )
        val out = engine.run(chapters(6), resume = true)
        assertEquals(6, out.chapters.size)
        assertEquals(3, out.cachedCount)
        assertEquals(3, fetched.get())
        assertEquals("缓存-item-0", out.chapters[0].text)
    }

    @Test
    fun `关闭续传时忽略缓存`() = runBlocking {
        val fetched = AtomicInteger(0)
        val engine = DownloadEngine(
            fetch = { ch, _ ->
                fetched.incrementAndGet()
                content(ch)
            },
            loadCache = { ch -> ChapterContent(ch.title, "缓存") },
            concurrency = 4,
        )
        val out = engine.run(chapters(4), resume = false)
        assertEquals(4, fetched.get())
        assertEquals(0, out.cachedCount)
        assertEquals(4, out.chapters.size)
    }

    @Test
    fun `单章失败被标记但不影响其它章节`() = runBlocking {
        val engine = DownloadEngine(
            fetch = { ch, _ ->
                if (ch.index == 2) throw IllegalStateException("节点超时")
                content(ch)
            },
            concurrency = 2,
        )
        val out = engine.run(chapters(5), resume = false)
        assertEquals(5, out.chapters.size)
        assertEquals(1, out.errorCount)
        assertEquals("第3章", out.chapters[2].title)
        assertTrue(out.chapters[2].text.contains("本章获取失败"))
        assertEquals("正文-item-4", out.chapters[4].text)
        assertNull(out.abortedReason)
    }

    @Test
    fun `失败章节按重试次数重试，重试成功则不算失败`() = runBlocking {
        val calls = AtomicInteger(0)
        val engine = DownloadEngine(
            fetch = { ch, _ ->
                if (ch.index == 1 && calls.getAndIncrement() == 0) {
                    throw IllegalStateException("偶发失败")
                }
                content(ch)
            },
            concurrency = 1,
            retries = 1,
            retryDelayMs = 1L,
        )
        val out = engine.run(chapters(3), resume = false)
        assertEquals(0, out.errorCount)
        assertEquals(2, calls.get())
        assertEquals("正文-item-1", out.chapters[1].text)
    }

    @Test
    fun `连续失败达到阈值中止，但已完成的章节照常返回`() = runBlocking {
        val engine = DownloadEngine(
            fetch = { _, _ -> throw IllegalStateException("节点挂了") },
            concurrency = 1,
            maxConsecutiveFailures = 3,
        )
        val out = engine.run(chapters(10), resume = false)
        assertNotNull(out.abortedReason)
        assertEquals(3, out.chapters.size)
        assertEquals(3, out.errorCount)
        assertTrue(out.chapters.all { it.text.contains("本章获取失败") })
    }

    @Test
    fun `空章节列表直接返回空结果`() = runBlocking {
        val engine = DownloadEngine(fetch = { _, _ -> error("不应被调用") })
        val out = engine.run(emptyList(), resume = true)
        assertTrue(out.chapters.isEmpty())
        assertEquals(0, out.errorCount)
    }

    @Test
    fun `进度回调会报告完成数与总数`() = runBlocking {
        val seen = mutableListOf<Pair<Int, Int>>()
        val engine = DownloadEngine(fetch = { ch, _ -> content(ch) }, concurrency = 2)
        engine.run(chapters(4), resume = false) { done, total, _ ->
            synchronized(seen) { seen.add(done to total) }
        }
        assertEquals(4, seen.size)
        assertTrue(seen.all { it.second == 4 })
        assertEquals((1..4).toSet(), seen.map { it.first }.toSet())
    }
}
