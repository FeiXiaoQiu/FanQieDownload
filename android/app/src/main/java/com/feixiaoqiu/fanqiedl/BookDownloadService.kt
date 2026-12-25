package com.feixiaoqiu.fanqiedl

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.feixiaoqiu.fanqiedl.data.DownloadProgress
import com.feixiaoqiu.fanqiedl.data.DownloadRequest
import com.feixiaoqiu.fanqiedl.data.DownloadResult
import com.feixiaoqiu.fanqiedl.data.ExportFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 小说 TXT 后台下载：前台服务 + 通知栏进度，退出界面后继续下载。
 */
class BookDownloadService : Service() {

    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private var downloadJob: Job? = null
    private var lastNotifyAt = 0L
    private var lastNotifyPct = -1

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val bookId = intent?.getStringExtra(EXTRA_BOOK_ID)
        if (bookId.isNullOrBlank()) {
            stopSelf()
            return START_NOT_STICKY
        }

        // 重复 start 时以最后一次任务为准
        downloadJob?.cancel()

        val request = DownloadRequest(
            bookId = bookId,
            title = intent.getStringExtra(EXTRA_TITLE).orEmpty(),
            startChapter = intent.getIntExtra(EXTRA_START, 0),
            endChapter = intent.getIntExtra(EXTRA_END, 0),
            resume = true,
            format = ExportFormat.fromName(intent.getStringExtra(EXTRA_FORMAT)),
            concurrency = intent.getIntExtra(EXTRA_CONCURRENCY, 5),
            retries = intent.getIntExtra(EXTRA_RETRIES, 2),
            coverUrl = intent.getStringExtra(EXTRA_COVER).orEmpty(),
        )

        createChannel()
        startForeground(NOTIF_PROGRESS_ID, progressNotification(0, "准备下载…"))
        BookDownloadState.start(request.title)

        downloadJob = scope.launch {
            try {
                val container = (application as FanqieApp).container
                container.downloads.download(request).collect { event ->
                    when (event) {
                        is DownloadProgress -> {
                            BookDownloadState.progress(event)
                            notifyProgress(event)
                        }

                        is DownloadResult -> {
                            BookDownloadState.complete(event)
                            notifyCompleted(event)
                        }
                    }
                }
            } catch (e: CancellationException) {
                BookDownloadState.error("已取消下载")
                throw e
            } catch (e: Exception) {
                val msg = e.message ?: "未知错误"
                BookDownloadState.error("下载失败：$msg")
                notifyFailed(msg)
            } finally {
                downloadJob = null
                stopForeground(STOP_FOREGROUND_DETACH)
                stopSelf()
            }
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        downloadJob?.cancel()
        scope.cancel()
        // 进程/服务被系统回收时让 UI 知道任务已停
        if (BookDownloadState.running.value) {
            BookDownloadState.error("后台下载已停止")
        }
        super.onDestroy()
    }

    private fun notifyProgress(p: DownloadProgress) {
        val now = System.currentTimeMillis()
        // 节流：最多 2 次/秒，且百分比必须变化
        if (p.percent == lastNotifyPct && now - lastNotifyAt < 800L) return
        if (now - lastNotifyAt < 500L && p.percent < 100) return
        lastNotifyAt = now
        lastNotifyPct = p.percent
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIF_PROGRESS_ID, progressNotification(p.percent, p.message))
    }

    private fun notifyCompleted(result: DownloadResult) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("下载完成 · ${result.title}")
            .setContentText(result.message)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("${result.message}\n${result.displayPath}")
            )
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        manager.notify(NOTIF_DONE_ID, notification)
    }

    private fun notifyFailed(msg: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("下载失败")
            .setContentText(msg)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        manager.notify(NOTIF_DONE_ID, notification)
    }

    private fun progressNotification(percent: Int, text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(BookDownloadState.title.value.ifBlank { "观隅 下载" })
            .setContentText(text)
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, percent.coerceIn(0, 100), false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

    private fun openAppIntent(): PendingIntent {
        val intent = packageManager.getLaunchIntentForPackage(packageName) ?: Intent()
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "小说下载",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "后台下载进度与结果"
                setShowBadge(false)
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "book_download"
        const val NOTIF_PROGRESS_ID = 2001
        const val NOTIF_DONE_ID = 2002
        private const val EXTRA_BOOK_ID = "book_id"
        private const val EXTRA_TITLE = "book_title"
        private const val EXTRA_START = "start_chapter"
        private const val EXTRA_END = "end_chapter"
        private const val EXTRA_FORMAT = "export_format"
        private const val EXTRA_CONCURRENCY = "concurrency"
        private const val EXTRA_RETRIES = "retries"
        private const val EXTRA_COVER = "cover_url"

        fun start(context: Context, request: DownloadRequest) {
            val intent = Intent(context, BookDownloadService::class.java).apply {
                putExtra(EXTRA_BOOK_ID, request.bookId)
                putExtra(EXTRA_TITLE, request.title)
                putExtra(EXTRA_START, request.startChapter)
                putExtra(EXTRA_END, request.endChapter)
                putExtra(EXTRA_FORMAT, request.format.name)
                putExtra(EXTRA_CONCURRENCY, request.concurrency)
                putExtra(EXTRA_RETRIES, request.retries)
                putExtra(EXTRA_COVER, request.coverUrl)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        /** 停止下载：直接停服务，onDestroy 会取消协程并清理前台通知 */
        fun cancel(context: Context) {
            context.stopService(Intent(context, BookDownloadService::class.java))
        }
    }
}
