# FrameLESS — Iteration 5 Working Demo

FrameLESS lets a reader start with a normal news article and inspect how other
outlets describe the same point. The app presents source-linked wording and
explanations for readers to consider; it does not decide which report is true
or label a publisher as biased.

This branch contains the application at the Iteration 5 demo baseline and the
run guide for the TA demonstration. It starts from `main` at `d9872a2`.

## Run the Android app

Use Android Studio with JDK 21 and Android SDK 37.

1. Clone the repository and check out `iteration-5-demo`.
2. Open `android/` in Android Studio and let Gradle sync.
3. Select the `app` run configuration and run it on an Android phone.
4. Continue as a guest. Public feeds, articles and stored analysis are available
   without signing in.

The app uses the team's API at `https://frameless-team05-api.vercel.app` for the
normal feed and Reader flow. No local backend or model key is required.

To assemble a debug APK from the repository root:

```bash
cd android
./gradlew :app:assembleDebug
```

The APK is written to `android/app/build/outputs/apk/debug/app-debug.apk`.
Firebase telemetry is enabled when the build has the team's local
`android/app/google-services.json`; that configuration is excluded from Git.

## Demo narrative

**A reader opens a report, notices a difference in wording, checks the evidence
from another outlet, and follows that source into its article.** This single
journey shows the product's core value and exercises the Android telemetry used
to understand beta user stories.

| Time | Action and narration | Evidence to show |
| --- | --- | --- |
| 0:00–0:12 | Start on the public feed as a guest. Say: “FrameLESS starts with the article, then lets readers inspect how other outlets cover the same point.” | Guest access and the ordinary news feed. |
| 0:12–0:32 | Open a prechecked article with a complete body and at least one comparison-backed expression. | The selected headline, publisher and article body belong to the same story. |
| 0:32–0:55 | Read and scroll naturally until the bottom annotation follows a highlighted expression. | The article remains readable while the relevant explanation updates with the reading position. |
| 0:55–1:20 | Open the annotation and show the paired phrases, publisher names and stored explanation. | Both expressions and the explanation are grounded in the displayed source passages. The interface offers evidence without giving a truth or bias verdict. |
| 1:20–1:42 | Open the compared article and return to the original article. | The compared outlet opens as a normal Reader article and navigation back to the source is coherent. |
| 1:42–2:05 | Show Firebase DebugView for the same test session. Point out `article_open`, `analysis_view`, `comparison_open` and `other_outlet_open` when received. | The instrumented user journey can be observed without sending account identity, article text or search text as event parameters. |
| 2:05–2:15 | Close with one sentence: “The same flow gives us task-completion, responsiveness and error signals to review during beta testing.” | Connects the demonstrated user story to Iteration 5's telemetry and beta goals. |

The times are a rehearsal guide, not a course-imposed duration. The sequence
follows the Iteration 5 working-demo instruction: bring the current working
implementation to the TA meeting and demonstrate it.

## Choose the demo article

Use one article already available in the release dataset. Before the meeting,
confirm that it:

- opens from the public feed without account setup;
- has a complete, readable article body;
- contains a visible expression annotation;
- has at least one comparison article with a source phrase and a displayed
  explanation; and
- opens the selected comparison in the Reader and returns to the original
  article successfully.

Keep a second article with the same properties ready in case the first one is
temporarily unavailable. The demo uses stored, reviewed analysis; do not wait
for or imply a live model generation.

## Rehearsal and release checks

Run the exact build and environment intended for the TA meeting through this
checklist:

1. Record the app version, build variant, APK SHA-256, install source, device and
   Android version.
2. Record the API deployment revision and confirm the device can reach the
   public feed and selected article.
3. Complete the demo narrative twice from a clean guest session, including
   opening the compared article and returning to the source.
4. For a Firebase-configured build, confirm the selected package appears in
   DebugView and the journey events arrive. The Gradle build omits Firebase
   when `google-services.json` is absent, so a local build without that file
   cannot establish telemetry delivery.
5. Review the alpha findings and distinguish fixes that were retested from
   issues that remain open. State beta readiness using the release and
   telemetry evidence for the build being shown.

The course announcement asks teams to instrument the app, verify event receipt
during alpha testing, and relate usage measures such as task completion, time
and errors to user stories. The demo should show the observed event path; it
must not present a DebugView screenshot or an automated test as proof of
real-user behavior.

## Privacy and presentation boundaries

- Do not show passwords, API keys, tester identities or notification content.
- Telemetry parameters are fixed event names, codes, counts, durations and
  flags; do not expose account IDs, email addresses, article titles or bodies,
  search text or pasted URLs.
- Describe analysis as stored source-linked output. Do not claim that the app
  verifies factual truth, detects publisher bias, or generates an answer during
  the demonstrated reading flow.
- If a live request fails, record the failure and rehearse with the alternate
  verified article. Do not replace live behavior with a mock and call it a
  successful live flow.

## Verification record

Tie release, API, telemetry and manual observations to the exact build shown at
the TA meeting. Record CI and device checks in Testing Documentation; this
README describes the demo flow and does not replace those results.
