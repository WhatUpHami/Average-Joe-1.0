package com.example.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Thread-safe, cached date and time formatting utilities.
 * Eliminates repeated SimpleDateFormat allocations across UI, ViewModel, and background tasks.
 */
object TimeFmt {
    private val timeFormat = ThreadLocal.withInitial {
        SimpleDateFormat("HH:mm:ss", Locale.US)
    }
    private val dateTimeFormat = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    }
    private val dateFormat = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd", Locale.US)
    }
    private val fileStampFormat = ThreadLocal.withInitial {
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
    }
    private val shortFileStampFormat = ThreadLocal.withInitial {
        SimpleDateFormat("yyyyMMdd_HHmm", Locale.US)
    }
    private val monthDayTimeFormat = ThreadLocal.withInitial {
        SimpleDateFormat("MM-dd HH:mm", Locale.US)
    }
    private val monthDayFormat = ThreadLocal.withInitial {
        SimpleDateFormat("MMM d, HH:mm", Locale.US)
    }

    fun time(date: Date = Date()): String = timeFormat.get()?.format(date).orEmpty()
    fun dateTime(date: Date = Date()): String = dateTimeFormat.get()?.format(date).orEmpty()
    fun date(date: Date = Date()): String = dateFormat.get()?.format(date).orEmpty()
    fun fileStamp(date: Date = Date()): String = fileStampFormat.get()?.format(date).orEmpty()
    fun shortFileStamp(date: Date = Date()): String = shortFileStampFormat.get()?.format(date).orEmpty()
    fun monthDayTime(date: Date = Date()): String = monthDayTimeFormat.get()?.format(date).orEmpty()
    fun monthDay(date: Date = Date()): String = monthDayFormat.get()?.format(date).orEmpty()
}
