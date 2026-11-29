package com.swpp.team5.frameless.telemetry

/**
 * Product telemetry (specs/features/telemetry.md).
 *
 * Every event has a fixed name, and every parameter is a fixed code, a count, a duration, a flag, or a publisher code.
 * No account, e-mail, search text, pasted link, article title or body, or article id is ever recorded.
 */
internal fun interface Telemetry {
    fun record(event: String, params: Map<String, Any>)

    /**
     * A handled failure that is not a lost connection, kept as a non-fatal crash report with the place it happened.
     * Fatal crashes and ANRs are collected by the crash reporter itself.
     */
    fun recordError(where: String, error: Throwable) {}

    /** The screen the user is on, attached to later crash reports. */
    fun setScreen(screen: String) {}

    /** A timed span (a performance trace); stop it once with its result. */
    fun startTrace(name: String): TelemetryTrace = TelemetryTrace.None

    companion object {
        /** Used when Firebase is not configured (no app/google-services.json): every event is dropped. */
        val None = Telemetry { _, _ -> }
    }
}

/** A running performance trace. */
internal fun interface TelemetryTrace {
    fun stop(attributes: Map<String, String>)

    companion object {
        val None = TelemetryTrace { }
    }
}

/** Event and parameter names, kept in one place so the analytics dashboard and the code agree. */
internal object TelemetryEvent {
    const val SCREEN_VIEW = "screen_view"            // screen_name
    const val CATEGORY_SELECT = "category_select"    // category
    const val SEARCH_SUBMIT = "search_submit"        // filter
    const val SEARCH_RESULT = "search_result"        // results (0, 1-5, 6-20, 21+)
    const val ARTICLE_OPEN = "article_open"          // source
    const val ANALYSIS_VIEW = "analysis_view"        // findings, with_comparison, economic, publisher, ms
    const val COMPARISON_OPEN = "comparison_open"    // pages
    const val COMPARISON_PAGE = "comparison_page"    // page, pages
    const val ORIGINAL_OPEN = "original_open"        // from (reader, comparison)
    const val ECONOMIC_CARD_VIEW = "economic_card_view" // stance
    const val OTHER_OUTLET_OPEN = "other_outlet_open"
    const val SAVE_TOGGLE = "save_toggle"            // saved
    const val ANALYSIS_TOGGLE = "analysis_toggle"    // enabled
    const val OFFLINE_MODE = "offline_mode"          // where, saved (0, 1-5, 6-20, 21+)
    const val PROBLEM_REPORT_OPEN = "problem_report_open" // mail_app (flag)
    const val LINK_ANALYSIS_RESULT = "link_analysis_result" // result, code, seconds
    const val TUTORIAL_REPLAY = "tutorial_replay"
    const val TUTORIAL_INTRO_DONE = "tutorial_intro_done"
    const val API_ERROR = "api_error"                // where, code

    /** Performance trace from opening an article to its analysis on screen (attribute result). */
    const val TRACE_ANALYSIS_DISPLAY = "analysis_display"

    /** A count as a coarse bucket, so the dashboard groups it and no exact list size is kept. */
    fun bucket(count: Int): String = when {
        count <= 0 -> "0"
        count <= 5 -> "1-5"
        count <= 20 -> "6-20"
        else -> "21+"
    }
}
