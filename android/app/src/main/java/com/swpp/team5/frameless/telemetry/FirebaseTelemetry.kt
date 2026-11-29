package com.swpp.team5.frameless.telemetry

import android.content.Context
import android.os.Bundle
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.firebase.perf.FirebasePerformance

/**
 * Sends events to Firebase Analytics (GA4), handled failures and the current screen to Crashlytics, and timed spans to
 * Performance Monitoring. Crashlytics collects fatal crashes and ANRs by itself, and Performance Monitoring times app
 * start and every HTTP request by itself. Numbers stay numbers; codes and flags are sent as text.
 */
internal class FirebaseTelemetry(
    private val analytics: FirebaseAnalytics,
    private val crashlytics: FirebaseCrashlytics,
    private val performance: FirebasePerformance
) : Telemetry {
    override fun record(event: String, params: Map<String, Any>) {
        val bundle = Bundle()
        params.forEach { (key, value) ->
            when (value) {
                is Int -> bundle.putLong(key, value.toLong())
                is Long -> bundle.putLong(key, value)
                else -> bundle.putString(key, value.toString())
            }
        }
        analytics.logEvent(event, bundle)
    }

    override fun recordError(where: String, error: Throwable) {
        crashlytics.setCustomKey("where", where)
        crashlytics.recordException(error)
    }

    override fun setScreen(screen: String) = crashlytics.setCustomKey("screen", screen)

    override fun startTrace(name: String): TelemetryTrace {
        val trace = performance.newTrace(name).apply { start() }
        return TelemetryTrace { attributes ->
            attributes.forEach { (key, value) -> trace.putAttribute(key, value) }
            trace.stop()
        }
    }

    companion object {
        /** Firebase starts only when the build had a google-services.json; otherwise events are dropped. */
        fun create(context: Context): Telemetry =
            if (FirebaseApp.initializeApp(context) != null) {
                FirebaseTelemetry(
                    FirebaseAnalytics.getInstance(context),
                    FirebaseCrashlytics.getInstance(),
                    FirebasePerformance.getInstance()
                )
            } else Telemetry.None
    }
}
