package dev.hlmv.app

import android.app.Application
import java.io.File

object CrashStore {
    const val LAST_CRASH_FILE = "last_crash.txt"

    fun file(app: Application): File = File(app.filesDir, LAST_CRASH_FILE)

    fun save(app: Application, report: CrashReport): File? = try {
        val target = file(app)
        val tmp = File(app.filesDir, "$LAST_CRASH_FILE.tmp")
        tmp.writeText(report.formatted())
        if (target.exists() && !target.delete()) {
            tmp.delete()
            return null
        }
        if (!tmp.renameTo(target)) {
            target.writeText(report.formatted())
            tmp.delete()
        }
        target
    } catch (_: Throwable) {
        try {
            file(app).writeText(report.formatted())
            file(app)
        } catch (_: Throwable) {
            null
        }
    }

    fun load(app: Application): String? = try {
        val f = file(app)
        if (f.exists() && f.length() > 0L) f.readText() else null
    } catch (_: Throwable) {
        null
    }

    fun clear(app: Application): Boolean = try {
        val f = file(app)
        !f.exists() || f.delete()
    } catch (_: Throwable) {
        false
    }
}
