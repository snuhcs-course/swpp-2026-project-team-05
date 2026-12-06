package com.swpp.team5.frameless.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import com.swpp.team5.frameless.BuildConfig

/**
 * The in-app problem report (specs/features/problem-report.md): MY → 문제 신고 opens the reader's mail app with the
 * team's address, a subject that names the app version, and a body that asks what happened and carries the app version
 * and the device. Nothing is sent until the reader sends the mail.
 */
internal data class ProblemReportInfo(
    val versionName: String,
    val versionCode: Int,
    val buildType: String,
    val manufacturer: String,
    val model: String,
    val androidRelease: String,
    val apiLevel: Int
) {
    companion object {
        fun current() = ProblemReportInfo(
            versionName = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE,
            buildType = BuildConfig.BUILD_TYPE,
            manufacturer = Build.MANUFACTURER.orEmpty(),
            model = Build.MODEL.orEmpty(),
            androidRelease = Build.VERSION.RELEASE.orEmpty(),
            apiLevel = Build.VERSION.SDK_INT
        )
    }
}

internal fun problemReportSubject(info: ProblemReportInfo) =
    "[FrameLESS 문제 신고] ${info.versionName} (${info.versionCode})"

internal fun problemReportBody(info: ProblemReportInfo) = """
    어떤 문제가 있었나요?


    어느 화면에서 무엇을 하다가 생겼나요? (예: 경제 기사 비교 화면에서 '원 기사 바로가기'를 눌렀을 때)


    다시 해도 똑같이 생기나요? (예 / 아니오)


    화면을 캡처해 첨부해 주시면 원인을 찾는 데 도움이 돼요.

    ─ 아래 정보는 지우지 말아 주세요 ─
    앱 버전: ${info.versionName} (${info.versionCode}, ${info.buildType})
    기기: ${info.manufacturer} ${info.model}
    Android: ${info.androidRelease} (API ${info.apiLevel})
""".trimIndent()

/** True when a mail app opened; otherwise the report text is copied and a notice names the address. */
internal fun openProblemReport(context: Context, email: String, info: ProblemReportInfo = ProblemReportInfo.current()): Boolean {
    val subject = problemReportSubject(info)
    val body = problemReportBody(info)
    val uri = Uri.parse("mailto:$email?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}")
    val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
        putExtra(Intent.EXTRA_EMAIL, arrayOf(email))
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, body)
    }
    return try {
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(subject, "$subject\n\n$body"))
        Toast.makeText(context, "메일 앱이 없어요. 신고 양식을 복사했으니 $email 로 보내 주세요.", Toast.LENGTH_LONG).show()
        false
    }
}
