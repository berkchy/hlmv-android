package dev.hlmv.app

import android.app.Application
import android.content.pm.PackageInfo
import android.os.Build
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CrashReport(
    val timestampMillis: Long,
    val timestamp: String,
    val exceptionClass: String,
    val exceptionMessage: String,
    val stackTrace: String,
    val threadName: String,
    val appVersion: String,
    val appBuild: String,
    val packageName: String,
    val androidSdk: Int,
    val androidRelease: String,
    val deviceModel: String,
    val deviceManufacturer: String,
    val buildFingerprint: String,
    val lastLoadedMdl: String?
) {
    fun formatted(): String = buildString {
        appendLine("Crash report")
        appendLine("Timestamp millis: $timestampMillis")
        appendLine("Timestamp: $timestamp")
        appendLine("App version: ${appVersion.ifBlank { UNKNOWN }}")
        appendLine("App build: ${appBuild.ifBlank { UNKNOWN }}")
        appendLine("Package: ${packageName.ifBlank { UNKNOWN }}")
        appendLine("Android SDK: $androidSdk")
        appendLine("Android release: ${androidRelease.ifBlank { UNKNOWN }}")
        appendLine("Device model: ${deviceModel.ifBlank { UNKNOWN }}")
        appendLine("Device manufacturer: ${deviceManufacturer.ifBlank { UNKNOWN }}")
        appendLine("Build fingerprint: ${buildFingerprint.ifBlank { UNKNOWN }}")
        appendLine("Thread: ${threadName.ifBlank { UNKNOWN }}")
        appendLine("Exception class: ${exceptionClass.ifBlank { UNKNOWN }}")
        appendLine("Message: ${exceptionMessage.ifBlank { "(no message)" }}")
        appendLine("Last loaded .mdl: ${lastLoadedMdl ?: UNKNOWN}")
        appendLine("Stack trace:")
        appendLine(stackTrace.ifBlank { UNKNOWN })
    }

    companion object {
        const val UNKNOWN = "unknown"

        fun capture(app: Application, thread: Thread, throwable: Throwable): CrashReport {
            val now = System.currentTimeMillis()
            val packageInfo = packageInfo(app)
            return CrashReport(
                timestampMillis = now,
                timestamp = formatTimestamp(now),
                exceptionClass = throwable.javaClass.name,
                exceptionMessage = throwable.message.orEmpty(),
                stackTrace = throwable.stackTraceToString(),
                threadName = thread.name.orEmpty(),
                appVersion = packageInfo?.versionName.orEmpty(),
                appBuild = versionCode(packageInfo).toString(),
                packageName = app.packageName.orEmpty(),
                androidSdk = Build.VERSION.SDK_INT,
                androidRelease = Build.VERSION.RELEASE.orEmpty(),
                deviceModel = Build.MODEL.orEmpty(),
                deviceManufacturer = Build.MANUFACTURER.orEmpty(),
                buildFingerprint = Build.FINGERPRINT.orEmpty(),
                lastLoadedMdl = CrashState.lastLoadedMdl()
            )
        }

        private fun packageInfo(app: Application): PackageInfo? = try {
            app.packageManager.getPackageInfo(app.packageName, 0)
        } catch (_: Throwable) {
            null
        }

        private fun versionCode(info: PackageInfo?): Long {
            if (info == null) return 0L
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
        }

        private fun formatTimestamp(millis: Long): String {
            val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ", Locale.US)
            return format.format(Date(millis))
        }
    }
}
