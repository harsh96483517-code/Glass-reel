package com.harsh.glassreels

import android.app.Application
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/** Saves any crash stack trace to a local file so the next launch can show it. Nothing leaves the phone. */
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                val sw = StringWriter()
                error.printStackTrace(PrintWriter(sw))
                File(filesDir, "last_crash.txt").writeText("Thread: ${thread.name}\n$sw")
            } catch (_: Throwable) { }
            previous?.uncaughtException(thread, error)
        }
    }
}
