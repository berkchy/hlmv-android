package dev.hlmv.app

import android.app.Application
import android.content.Intent
import android.os.Process
import kotlin.system.exitProcess

class CrashHandler private constructor(private val app: Application) : Thread.UncaughtExceptionHandler {
    private val defaultHandler: Thread.UncaughtExceptionHandler? = Thread.getDefaultUncaughtExceptionHandler()

    @Volatile
    private var handling: Boolean = false

    override fun uncaughtException(thread: Thread, throwable: Throwable) {
        if (CrashState.crashActivityActive || handling) {
            fallback(thread, throwable)
            return
        }
        handling = true
        try {
            val report = CrashReport.capture(app, thread, throwable)
            val savedFile = CrashStore.save(app, report)
            launchCrashActivity(report, savedFile?.absolutePath)
        } catch (_: Throwable) {
            fallback(thread, throwable)
        } finally {
            handling = false
            try {
                Process.killProcess(Process.myPid())
            } catch (_: Throwable) {
            }
            exitProcess(10)
        }
    }

    private fun launchCrashActivity(report: CrashReport, savedPath: String?) {
        val intent = Intent(app, CrashActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra(CrashActivity.EXTRA_REPORT, report.formatted())
            putExtra(CrashActivity.EXTRA_REPORT_PATH, savedPath)
            putExtra(CrashActivity.EXTRA_LAST_LOADED_MDL, CrashState.lastLoadedMdl())
        }
        app.startActivity(intent)
    }

    private fun fallback(thread: Thread, throwable: Throwable) {
        try {
            defaultHandler?.uncaughtException(thread, throwable)
        } catch (_: Throwable) {
        }
    }

    companion object {
        fun install(app: Application) {
            Thread.setDefaultUncaughtExceptionHandler(CrashHandler(app))
        }
    }
}
