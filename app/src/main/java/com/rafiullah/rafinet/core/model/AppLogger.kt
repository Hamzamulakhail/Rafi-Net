package com.rafiullah.rafinet.core.model

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LogEntry(
    val timestamp: Long = System.currentTimeMillis(),
    val tag: String,
    val level: String,
    val message: String,
    val throwableMessage: String? = null
) {
    fun formattedTime(): String = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date(timestamp))
}

object AppLogger {
    private const val MAX_LOGS = 500
    private val _logFlow = MutableStateFlow<List<LogEntry>>(emptyList())
    val logFlow: StateFlow<List<LogEntry>> = _logFlow.asStateFlow()

    fun d(tag: String, msg: String) {
        Log.d("RafiNet_$tag", msg)
        appendLog("DEBUG", tag, msg)
    }

    fun i(tag: String, msg: String) {
        Log.i("RafiNet_$tag", msg)
        appendLog("INFO", tag, msg)
    }

    fun w(tag: String, msg: String, t: Throwable? = null) {
        Log.w("RafiNet_$tag", msg, t)
        appendLog("WARN", tag, msg, t?.message)
    }

    fun e(tag: String, msg: String, t: Throwable? = null) {
        Log.e("RafiNet_$tag", msg, t)
        appendLog("ERROR", tag, msg, t?.message)
    }

    private fun appendLog(level: String, tag: String, message: String, throwableMsg: String? = null) {
        val entry = LogEntry(tag = tag, level = level, message = message, throwableMessage = throwableMsg)
        val current = _logFlow.value.toMutableList()
        if (current.size >= MAX_LOGS) current.removeAt(0)
        current.add(entry)
        _logFlow.value = current
    }

    fun clearLogs() {
        _logFlow.value = emptyList()
    }
}
