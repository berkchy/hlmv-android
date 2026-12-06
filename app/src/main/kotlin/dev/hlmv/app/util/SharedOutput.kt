package dev.hlmv.app.util

import android.os.Environment
import java.io.File

object SharedOutput {
    private const val FOLDER = "hlmv/models"

    fun outputDirectory(): File = File(Environment.getExternalStorageDirectory(), FOLDER)

    fun writeMdl(fileName: String, bytes: ByteArray): String {
        val safeName = fileName.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "compiled.mdl" }
        val dir = outputDirectory()
        if (!dir.isDirectory && !dir.mkdirs()) {
            throw IllegalStateException("Cannot create ${dir.absolutePath} (storage permission missing?)")
        }
        val out = File(dir, safeName)
        out.writeBytes(bytes)
        if (!out.isFile || out.length() != bytes.size.toLong()) {
            throw IllegalStateException("Failed to write ${out.absolutePath}")
        }
        return out.absolutePath
    }
}
