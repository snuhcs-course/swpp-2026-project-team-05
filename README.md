# FrameLESS — Iteration 5 Working Demo

FrameLESS helps readers inspect how different outlets describe the same event.
It links highlighted wording to passages from other reports so readers can
compare the coverage themselves; it does not decide which report is true or
which outlet is biased.

## Run the Android app

Use Android Studio with JDK 21 and Android SDK 37. Check out
`iteration-5-demo`, open `android/`, sync Gradle, and run the `app`
configuration on a phone. Continue as a guest to browse public news, articles,
and stored analysis.

The Reader uses the team API at
<https://frameless-team05-api.vercel.app>. A local backend and model key are
not needed for the prepared reading flow.

To build a debug APK from the repository root:

```bash
cd android
./gradlew :app:assembleDebug
```

The APK is written to `android/app/build/outputs/apk/debug/app-debug.apk`.
The current Android configuration is version `1.0.0` (`versionCode` 10).
Merging a change does not update an APK already installed on a phone; install a
new build from Android Studio or download and install the CI artifact.

## Demo flow

The walkthrough follows one reader task from the feed into source-linked
comparison and back:

| Step | Action | What it demonstrates |
| --- | --- | --- |
| 1 | Enter the public feed as a guest and open a prepared article. | Public reading starts without account setup. |
| 2 | Read the article and scroll through an analyzed passage. | The article remains primary; the bottom note follows the relevant highlighted expression. |
| 3 | Open the note and inspect the compared outlet's wording and explanation. | The comparison is grounded in the stored source passages. |
| 4 | Open that outlet's article, inspect its available analysis, then return. | A comparison destination is a normal Reader article with a working return path. |
| 5 | If Firebase is configured, show the corresponding events in DebugView. | The observed session can be checked against the app's privacy-conscious event vocabulary. |

The main path is:

```text
Guest feed → article → scroll-synced note → source-linked comparison
→ compared article → return to the original
```

Use an article already present in the release dataset. Before the walkthrough,
confirm that the article has a readable body, visible analysis, at least one
comparison with a source phrase and explanation, and an accessible compared
article. Keep a second confirmed article available in case a request fails.

## Verification and release evidence

The demo code is synchronized with `main` through `eaece99` (PR #157). The
repository's **Verify** workflow passed for that commit, and the Vercel API and
Web deployment checks succeeded. See the [Verify workflow run](https://github.com/snuhcs-course/swpp-2026-project-team-05/actions/runs/47293307838).

The workflow builds Android JVM tests, lint, a debug APK, and instrumentation
test APKs; it also runs backend and Web checks. CI artifacts are retained for
14 days. A successful CI run is automated evidence, not a substitute for
checking the final installed build and its deployed data.

For the release record, identify the exact commit and APK, build variant,
installation source, device and Android version, API deployment revision, and
the outcome of the Reader walkthrough. For a Firebase-configured build, verify
the events in DebugView on the same session. Record alpha feedback, severity,
and retested fixes before using the build for beta readiness. Do not combine
results from different builds or deployments as one release result.

Firebase telemetry is enabled only when the local
`android/app/google-services.json` is present; this configuration file is
excluded from Git. A build without it does not send Firebase events.

## Demo video

[Watch the Iteration 5 demo](demo/iteration-5-demo.mp4).

The walkthrough presents the guest-to-Reader journey, the scroll-synced
analysis note, source-linked comparison, and navigation to another outlet's
article.

## Scope and privacy

The Reader displays stored analysis; the walkthrough does not represent a live
model run or an editorial accuracy evaluation. Keep credentials, tester
identities, article text, and search terms out of view. If a request fails,
record it and continue with the second confirmed article; do not present mock
data as a live result.
