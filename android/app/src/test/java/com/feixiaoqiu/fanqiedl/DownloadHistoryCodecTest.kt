package com.feixiaoqiu.fanqiedl

import com.feixiaoqiu.fanqiedl.data.DownloadHistoryCodec
import com.feixiaoqiu.fanqiedl.data.DownloadHistoryEntry
import com.feixiaoqiu.fanqiedl.data.ExportFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadHistoryCodecTest {

    private val sample = listOf(
        DownloadHistoryEntry(
            id = "h-1",
            bookId = "7143038691944959011",
            title = "测试书 & 标题",
            filename = "测试书-7143038691944959011-20261226_010000.epub",
            displayPath = "Download/FanQieDownload/测试书-7143038691944959011-20261226_010000.epub",
            format = ExportFormat.EPUB,
            status = "done",
            done = 120,
            total = 120,
            errorCount = 0,
            message = "下载完成",
            timestamp = 1_790_000_000_000L,
        ),
        DownloadHistoryEntry(
            id = "h-2",
            bookId = "7143038691944959012",
            title = "第二本",
            filename = "第二本.txt",
            displayPath = "Download/FanQieDownload/第二本.txt",
            format = ExportFormat.TXT,
            status = "partial",
            done = 8,
            total = 20,
            errorCount = 2,
            message = "已中止：连续 10 章获取失败",
            timestamp = 1_790_000_100_000L,
        ),
    )

    @Test
    fun `序列化后能原样解析回来`() {
        val got = DownloadHistoryCodec.parse(DownloadHistoryCodec.serialize(sample))
        assertEquals(sample, got)
    }

    @Test
    fun `空串与损坏的 JSON 返回空列表而不是崩`() {
        assertTrue(DownloadHistoryCodec.parse(null).isEmpty())
        assertTrue(DownloadHistoryCodec.parse("").isEmpty())
        assertTrue(DownloadHistoryCodec.parse("not json").isEmpty())
        assertTrue(DownloadHistoryCodec.parse("[{\"title\":\"\"}]").isEmpty())
    }
}
