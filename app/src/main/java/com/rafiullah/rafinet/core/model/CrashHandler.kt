package com.rafiullah.rafinet.core.model

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CrashHandler {
    private const val MAX_CRASH_FILE_SIZE = 50 * 1024 // 50 KB
    private const val MAX_LIFECYCLE_LOGS = 300

    fun init(context: Context) {
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            saveCrashReport(context, thread, throwable)
            defaultHandler?.uncaughtException(thread, throwable)
        }
    }

    fun saveCrashReport(context: Context, thread: Thread, throwable: Throwable) {
        try {
            val crashDir = File(context.filesDir, "crash")
            if (!crashDir.exists()) crashDir.mkdirs()
            val crashFile = File(crashDir, "last_crash.txt")

            val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            val sb = StringBuilder()
            sb.append("=== RAFINET UNCAUGHT CRASH REPORT ===\n")
            sb.append("Timestamp: $time\n")
            sb.append("Thread: ${thread.name} (id: ${thread.id})\n")
            sb.append("OS Version: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})\n")
            sb.append("Manufacturer: ${Build.MANUFACTURER} (${Build.MODEL})\n")
            sb.append("Exception: ${throwable.javaClass.name}: ${throwable.message}\n\n")

            sb.append("Stack Trace:\n")
            val sw = java.io.StringWriter()
            val pw = java.io.PrintWriter(sw)
            throwable.printStackTrace(pw)
            sb.append(sw.toString())

            var content = sb.toString()
            if (content.length > MAX_CRASH_FILE_SIZE) {
                content = content.substring(0, MAX_CRASH_FILE_SIZE) + "\n...[Truncated]"
            }

            crashFile.writeText(content)
        } catch (_: Exception) {}
    }

    fun getLastCrashReport(context: Context): String? {
        return try {
            val file = File(File(context.filesDir, "crash"), "last_crash.txt")
            if (file.exists() && file.length() > 0) file.readText() else null
        } catch (_: Exception) {
            null
        }
    }

    fun clearCrashReport(context: Context) {
        try {
            val file = File(File(context.filesDir, "crash"), "last_crash.txt")
            if (file.exists()) file.delete()
        } catch (_: Exception) {}
    }

    fun logLifecycleEvent(context: Context, event: String) {
        try {
            val crashDir = File(context.filesDir, "crash")
            if (!crashDir.exists()) crashDir.mkdirs()
            val file = File(crashDir, "tunnel_lifecycle.log")

            val time = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
            val entry = "[$time] $event\n"

            val currentLines = if (file.exists()) file.readLines() else emptyList()
            val newLines = (currentLines + entry).takeLast(MAX_LIFECYCLE_LOGS)
            file.writeText(newLines.joinToString("\n"))
        } catch (_: Exception) {}
    }

    fun getPersistentLifecycleLogs(context: Context): String {
        return try {
            val file = File(File(context.filesDir, "crash"), "tunnel_lifecycle.log")
            if (file.exists()) file.readText() else "No persistent lifecycle logs recorded."
        } catch (_: Exception) {
            "Error reading lifecycle logs."
        }
    }

    fun clearLifecycleLogs(context: Context) {
        try {
            val file = File(File(context.filesDir, "crash"), "tunnel_lifecycle.log")
            if (file.exists()) file.delete()
        } catch (_: Exception) {}
    }

    fun getHistoricalExitReasons(context: Context): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return "Process exit reasons history requires Android 11+ (API 30)."
        }
        return try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val reasons = am.getHistoricalProcessExitReasons(context.packageName, 0, 10)
            if (reasons.isEmpty()) {
                "No historical process exit reasons found."
            } else {
                reasons.joinToString("\n------------------\n") { reason ->
                    val type = when (reason.reason) {
                        ApplicationExitInfo.REASON_CRASH -> "REASON_CRASH (Java Exception)"
                        ApplicationExitInfo.REASON_CRASH_NATIVE -> "REASON_CRASH_NATIVE (JNI / Signal)"
                        ApplicationExitInfo.REASON_LOW_MEMORY -> "REASON_LOW_MEMORY (LMK Kill)"
                        ApplicationExitInfo.REASON_SIGNALED -> "REASON_SIGNALED (System Signal)"
                        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "REASON_EXCESSIVE_RESOURCE_USAGE (ANR / CPU / Memory)"
                        ApplicationExitInfo.REASON_USER_REQUESTED -> "REASON_USER_REQUESTED (User Force Stop)"
                        else -> "REASON_OTHER (${reason.reason})"
                    }
                    val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(reason.timestamp))
                    "Time: $time\nReason: $type\nDescription: ${reason.description ?: "N/A"}\nImportance: ${reason.importance}"
                }
            }
        } catch (e: Exception) {
            "Error fetching exit reasons: ${e.message}"
        }
    }
}
