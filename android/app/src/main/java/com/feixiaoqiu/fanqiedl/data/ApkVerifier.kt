package com.feixiaoqiu.fanqiedl.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import java.io.File
import java.security.MessageDigest

/**
 * 更新包校验：包名 + 签名必须与当前应用一致，防止镜像/网络劫持替换安装包。
 */
object ApkVerifier {

    @Suppress("DEPRECATION")
    fun isTrustedApk(context: Context, apkPath: String): Boolean {
        return try {
            val pm = context.packageManager
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                PackageManager.GET_SIGNATURES
            }
            val archive = pm.getPackageArchiveInfo(apkPath, flags) ?: return false
            if (archive.packageName != context.packageName) return false

            val current = pm.getPackageInfo(context.packageName, flags)
            val mine = signers(current)
            val theirs = signers(archive)
            if (mine.isEmpty() || theirs.isEmpty()) return false
            theirs.any { candidate -> mine.any { it.contentEquals(candidate) } }
        } catch (_: Exception) {
            false
        }
    }

    fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { b -> "%02x".format(b.toInt() and 0xFF) }
    }

    fun canInstallPackages(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    fun unknownSourcesSettingsIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        )

    @Suppress("DEPRECATION")
    private fun signers(info: PackageInfo): List<ByteArray> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners?.map { it.toByteArray() } ?: emptyList()
        } else {
            info.signatures?.map { it.toByteArray() } ?: emptyList()
        }
    }
}
