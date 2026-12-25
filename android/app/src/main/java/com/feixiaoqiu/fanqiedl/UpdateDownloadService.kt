package com.feixiaoqiu.fanqiedl

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import com.feixiaoqiu.fanqiedl.data.ApkVerifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

class UpdateDownloadService : Service() {

    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private var downloadJob: Job? = null
    private var lastNotifyAt = 0L
    private var lastNotifyPct = -1

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val url = intent?.getStringExtra(EXTRA_URL) ?: run {
            stopSelf()
            return START_NOT_STICKY
        }
        val fileName = intent.getStringExtra(EXTRA_FILE_NAME) ?: "update.apk"
        val expectedSize = intent.getLongExtra(EXTRA_SIZE, 0L)
        val expectedDigest = intent.getStringExtra(EXTRA_DIGEST).orEmpty()

        createNotificationChannel()
        startForeground(NOTIF_DOWNLOAD_ID, buildProgressNotification(0f, false, "准备下载…"))
        UpdateDownloadState.start()

        downloadJob?.cancel()
        downloadJob = scope.launch {
            val cacheRoot = File(cacheDir, "update").apply { mkdirs() }
            val outFile = File(cacheRoot, fileName)
            // 先写 .part，校验通过后再改名，避免半包被当成可用安装包
            val partFile = File(cacheRoot, "$fileName.part")
            try {
                cacheRoot.listFiles()?.forEach { f ->
                    if (f.name.endsWith(".part")) f.delete()
                }
                if (partFile.exists()) partFile.delete()

                val client = OkHttpClient.Builder()
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .readTimeout(30, TimeUnit.SECONDS)
                    .build()
                val req = Request.Builder().url(url).get().build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        updateError("HTTP ${resp.code}")
                        return@launch
                    }
                    val body = resp.body
                    if (body == null) {
                        updateError("空响应")
                        return@launch
                    }
                    val total = if (body.contentLength() > 0) body.contentLength() else expectedSize
                    body.byteStream().use { input ->
                        partFile.outputStream().use { output ->
                            val buf = ByteArray(8192)
                            var read: Int
                            var bytesRead = 0L
                            while (input.read(buf).also { read = it } != -1) {
                                output.write(buf, 0, read)
                                bytesRead += read
                                val pct = if (total > 0) (bytesRead.toFloat() / total).coerceIn(0f, 1f) else 0f
                                val msg = if (total > 0) {
                                    "下载中 ${(pct * 100).toInt()}%"
                                } else {
                                    "下载中 ${bytesRead / 1024}KB"
                                }
                                updateProgress(pct, msg)
                            }
                        }
                    }
                }

                if (expectedSize > 0 && partFile.length() != expectedSize) {
                    val actual = partFile.length()
                    partFile.delete()
                    updateError("文件大小不一致（$actual/$expectedSize）")
                    return@launch
                }
                if (expectedDigest.startsWith("sha256:", ignoreCase = true)) {
                    val actual = ApkVerifier.sha256Hex(partFile)
                    if (!actual.equals(expectedDigest.substringAfter(':'), ignoreCase = true)) {
                        partFile.delete()
                        updateError("文件校验失败，请重试")
                        return@launch
                    }
                }
                if (outFile.exists()) outFile.delete()
                if (!partFile.renameTo(outFile)) {
                    partFile.copyTo(outFile, overwrite = true)
                    partFile.delete()
                }
                // 包名/签名必须与当前应用一致，防止被替换成同包名恶意包
                if (!ApkVerifier.isTrustedApk(this@UpdateDownloadService, outFile.absolutePath)) {
                    outFile.delete()
                    updateError("安装包签名校验失败，已删除")
                    return@launch
                }

                val uri = FileProvider.getUriForFile(
                    this@UpdateDownloadService,
                    "${packageName}.fileprovider",
                    outFile,
                )
                showCompleted(uri)
                UpdateDownloadState.complete()
            } catch (e: CancellationException) {
                partFile.delete()
                throw e
            } catch (e: Exception) {
                partFile.delete()
                updateError(e.message ?: "未知错误")
            }
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        downloadJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private fun updateProgress(pct: Float, message: String) {
        val now = System.currentTimeMillis()
        val pctInt = (pct * 100).toInt()
        if (pctInt == lastNotifyPct && now - lastNotifyAt < 600L) return
        if (now - lastNotifyAt < 300L && pctInt < 100) return
        lastNotifyAt = now
        lastNotifyPct = pctInt
        UpdateDownloadState.progress(pct, message)
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_DOWNLOAD_ID, buildProgressNotification(pct, false, message))
    }

    private fun updateError(msg: String) {
        UpdateDownloadState.error(msg)
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_DOWNLOAD_ID, buildProgressNotification(0f, true, "下载失败：$msg"))
        stopForeground(STOP_FOREGROUND_DETACH)
        stopSelf()
    }

    private fun showCompleted(uri: Uri) {
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val canInstall = ApkVerifier.canInstallPackages(this)
        val launch = if (canInstall) installIntent else ApkVerifier.unknownSourcesSettingsIntent(this)

        // 后台启动 Activity 在 Android 10+ 可能被系统拦截，失败时由通知兜底
        try {
            startActivity(launch)
        } catch (_: Exception) {
            // ignore
        }

        val openPi = PendingIntent.getActivity(
            this, 0,
            launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("下载完成")
            .setContentText(if (canInstall) "点击安装新版本" else "点击先允许安装未知应用")
            .setContentIntent(openPi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_COMPLETE_ID, notif)
        stopForeground(STOP_FOREGROUND_DETACH)
        stopSelf()
    }

    private fun buildProgressNotification(
        progress: Float,
        indeterminate: Boolean,
        text: String,
    ): Notification {
        val pi = PendingIntent.getActivity(
            this, 0,
            packageManager.getLaunchIntentForPackage(packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("观隅 更新下载")
            .setContentText(text)
            .setContentIntent(pi)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, (progress * 100).toInt(), indeterminate)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "更新下载",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "更新下载进度通知"
                setShowBadge(false)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "update_download"
        const val NOTIF_DOWNLOAD_ID = 1001
        const val NOTIF_COMPLETE_ID = 1002
        const val EXTRA_URL = "download_url"
        const val EXTRA_FILE_NAME = "file_name"
        const val EXTRA_SIZE = "expected_size"
        const val EXTRA_DIGEST = "expected_digest"

        fun start(
            context: Context,
            url: String,
            fileName: String,
            expectedSize: Long = 0L,
            expectedDigest: String = "",
        ) {
            val intent = Intent(context, UpdateDownloadService::class.java).apply {
                putExtra(EXTRA_URL, url)
                putExtra(EXTRA_FILE_NAME, fileName)
                putExtra(EXTRA_SIZE, expectedSize)
                putExtra(EXTRA_DIGEST, expectedDigest)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
