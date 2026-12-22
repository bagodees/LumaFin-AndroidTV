package org.jellyfin.androidtv.util

import android.os.Build
import android.os.Process
import android.os.SystemClock
import android.util.Log

/**
 * Logs how long a cold start takes to reach each step, up to Home's rows being filled in.
 * One line per step under the "LumaFinStartup" tag, in release builds too, so slow starts can be
 * measured on real TVs with logcat. Stops after the first Home load.
 */
object StartupTrace {
	private const val TAG = "LumaFinStartup"
	private val fallbackStart by lazy { SystemClock.uptimeMillis() }

	@Volatile
	private var finished = false

	private fun elapsed(): Long {
		val start = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) Process.getStartUptimeMillis() else fallbackStart
		return SystemClock.uptimeMillis() - start
	}

	fun mark(step: String) {
		if (finished) return
		// Plain JVM unit tests have no Android clock or log
		try { Log.i(TAG, "$step at ${elapsed()} ms") } catch (_: RuntimeException) { finished = true }
	}

	fun finish(step: String) {
		if (finished) return
		mark(step)
		finished = true
	}
}
