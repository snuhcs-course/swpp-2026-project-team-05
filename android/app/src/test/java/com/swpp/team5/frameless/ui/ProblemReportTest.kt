package com.swpp.team5.frameless.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** specs/features/problem-report.md */
class ProblemReportTest {
    private val info = ProblemReportInfo(
        versionName = "1.0.1",
        versionCode = 11,
        buildType = "release",
        manufacturer = "samsung",
        model = "SM-S901N",
        androidRelease = "14",
        apiLevel = 34
    )

    @Test
    fun subjectNamesTheAppVersion() {
        assertEquals("[FrameLESS 문제 신고] 1.0.1 (11)", problemReportSubject(info))
    }

    @Test
    fun bodyAsksWhatHappenedAndCarriesTheBuildAndDevice() {
        val body = problemReportBody(info)
        assertTrue(body.startsWith("어떤 문제가 있었나요?"))
        assertTrue("앱 버전: 1.0.1 (11, release)" in body)
        assertTrue("기기: samsung SM-S901N" in body)
        assertTrue("Android: 14 (API 34)" in body)
    }
}
