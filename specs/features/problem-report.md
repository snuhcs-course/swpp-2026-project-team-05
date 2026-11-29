# Problem report (Android)

| Field | Value |
| --- | --- |
| Status | Draft for review |
| Owner | Android |
| Clients | Android only |

## Purpose

Beta testers report a problem from inside the app, with the build and the device attached (Week 11-2 "Alpha, Beta,
and Release": "In-app 'Report a problem' with build and device attached"), so the team can reproduce and triage it.

## Behavior

- MY shows **문제 신고** ("앱 버전과 기기 정보를 붙여 메일로 보내요") below 튜토리얼 다시 보기, for guests and signed-in
  readers alike.
- Tapping it opens the reader's mail app with:
  - To: the team address (`BuildConfig.REPORT_EMAIL`);
  - Subject: `[FrameLESS 문제 신고] <versionName> (<versionCode>)`;
  - Body: three questions (what happened, on which screen while doing what, whether it happens again), a request to
    attach a screenshot, and a block the reader is asked to keep: app version with build type, device manufacturer and
    model, Android release and API level.
- Nothing is sent until the reader sends the mail. Without a mail app, the subject and body are copied to the
  clipboard and a notice names the address.
- The event `problem_report_open` (`mail_app`: whether a mail app opened) is recorded (specs/features/telemetry.md).

## Configuration

The address is `framelessReportEmail` from a Gradle property or `local.properties`, else the team default
`najaga0403@gmail.com`. An empty value hides the item.

## Privacy

The app adds no account, article or usage data to the mail. The reader sees the whole mail before sending it, and
their own e-mail address reaches the team only by sending it.

Tested by: `ProblemReportTest` (`subjectNamesTheAppVersion`, `bodyAsksWhatHappenedAndCarriesTheBuildAndDevice`).
