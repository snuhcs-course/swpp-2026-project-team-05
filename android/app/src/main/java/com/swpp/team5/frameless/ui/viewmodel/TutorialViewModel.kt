package com.swpp.team5.frameless.ui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.swpp.team5.frameless.data.TutorialStore
import com.swpp.team5.frameless.telemetry.Telemetry
import com.swpp.team5.frameless.telemetry.TelemetryEvent

/** 기사 화면 코치마크 단계. 순서대로 진행한다. */
internal enum class ReaderCoachStep { TAP_FINDING, ANNOTATION_DOCK, COMPARISON }

/**
 * 첫 실행 온보딩과 첫 기사 코치마크의 진행 상태.
 *
 * - 온보딩은 끝내거나 건너뛰면 다시 나오지 않는다.
 * - 코치마크는 표시할 표현 분석이 있는 기사를 처음 열 때 시작한다.
 *   분석이 없는 기사에서는 시작하지 않고 다음 기사를 기다린다.
 * - 어느 단계에서든 건너뛰거나 닫으면 완료로 기록한다.
 */
internal class TutorialViewModel(
    private val store: TutorialStore,
    private val telemetry: Telemetry = Telemetry.None
) : ViewModel() {
    var showIntro by mutableStateOf(!store.introSeen)
        private set
    var readerStep by mutableStateOf<ReaderCoachStep?>(null)
        private set
    var showReadingGuide by mutableStateOf(!store.readerCoachSeen)
        private set

    fun finishIntro() {
        if (showIntro) telemetry.record(TelemetryEvent.TUTORIAL_INTRO_DONE, emptyMap())
        store.introSeen = true
        showIntro = false
    }

    /** MY 또는 아직 완료하지 않은 뉴스 안내에서 소개와 기사 코치마크를 다시 연다. */
    fun replay() {
        telemetry.record(TelemetryEvent.TUTORIAL_REPLAY, emptyMap())
        readerStep = null
        store.readerCoachSeen = false
        showReadingGuide = true
        showIntro = true
    }

    /** 표시할 표현이 있는 기사가 열렸을 때 호출한다. */
    fun onReaderEligible() {
        if (showIntro || store.readerCoachSeen || readerStep != null) return
        readerStep = ReaderCoachStep.TAP_FINDING
    }

    /** 사용자가 표현을 눌러 하단 주석을 선택했다. */
    fun onFindingOpened() {
        if (readerStep == ReaderCoachStep.TAP_FINDING) readerStep = ReaderCoachStep.ANNOTATION_DOCK
    }

    /** 하단 주석 단계에서 다음으로. 비교 기사가 없으면 여기서 끝난다. */
    fun onAnnotationNext(hasComparisons: Boolean) {
        if (readerStep != ReaderCoachStep.ANNOTATION_DOCK) return
        if (hasComparisons) readerStep = ReaderCoachStep.COMPARISON else finishReaderCoach()
    }

    /** 바로 앞 코치마크 단계로 돌아간다. */
    fun previousReaderStep() {
        readerStep = when (readerStep) {
            ReaderCoachStep.ANNOTATION_DOCK -> ReaderCoachStep.TAP_FINDING
            ReaderCoachStep.COMPARISON -> ReaderCoachStep.ANNOTATION_DOCK
            else -> readerStep
        }
    }

    fun finishReaderCoach() {
        if (readerStep == null) return
        store.readerCoachSeen = true
        showReadingGuide = false
        readerStep = null
    }
}
