# FrameLESS — Iteration 5 Working Demo

This branch starts from the current `main` snapshot (`d9872a2`, 2026-12-04).
It is prepared for the Iteration 5 TA working demo. The recording is intentionally
not included yet; add it only after the final demo build and flow have been
verified.

## Build and run

Open `android/` in Android Studio with JDK 21 and Android SDK 37, sync Gradle,
and run the `app` configuration on an Android phone. From the repository root,
assemble a debug APK with:

```bash
cd android
./gradlew :app:assembleDebug
```

The ordinary Reader flow uses the team's API. Firebase telemetry is enabled
only in builds configured with the team's local `google-services.json`; that
file is intentionally not committed. Do not describe telemetry as verified
until the selected demo build's events have appeared in Firebase DebugView.

## Demo story

**Show one complete FrameLESS task:** a reader opens a current article, notices
an annotated expression while reading, checks how another outlet describes the
same point, and follows the source into its own article.

| Approx. time | Action | What the TA should be able to observe |
| --- | --- | --- |
| 0:00–0:10 | Start in the public feed as a guest. Briefly identify the news section and choose a prechecked article. | A first-time reader can begin without an account. |
| 0:10–0:35 | Open the article and scroll naturally until the bottom annotation follows a highlighted expression. | Article reading remains primary; the note tracks the expression in view. |
| 0:35–1:00 | Open the note and inspect the paired wording, outlet attribution and explanation. | The analysis is tied to source text and does not declare a winner or label an outlet as biased. |
| 1:00–1:20 | Open the compared article, then return to the starting article. | Comparison leads to a normal article, with a coherent way back. |
| 1:20–1:40 | If the final build is configured, show the corresponding Firebase DebugView events separately. | The release/alpha telemetry path records the tested journey without exposing account identity, article text or search text. |

The timing is a rehearsal target, not a course time limit. The course notice
asks teams to bring working demo code to the TA meeting and does not specify a
separate demo-video duration.

## Rehearsal checklist

Before the TA meeting, fill in and verify these facts against the exact build
being demonstrated:

- APK version, build variant, SHA-256, install source, device and Android version;
- API deployment revision and connectivity used;
- one current article with a visible comparison and complete source evidence;
- the exact user journey above, including a successful return from the compared article;
- Firebase configuration for the tested package and receipt of the relevant events in DebugView;
- the alpha issues that were fixed or remain open, and the beta-test readiness status.

Do not put credentials, tester identities, full search queries or article text
into the README or telemetry evidence. If a live service fails during rehearsal,
record that as a failure and choose another verified article before the TA demo;
do not substitute a mock while presenting it as live behavior.

## Scope

This branch contains the application code at its base commit plus this working
demo guide. It is not a claim that the release candidate, beta distribution,
Firebase receipt, alpha retests or final demo walkthrough have been verified.
Record those results only after checking the actual build and environment.
