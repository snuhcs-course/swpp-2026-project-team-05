# FrameLESS — Iteration 5 Working Demo

This branch starts from the Iteration 5 `main` snapshot (`d9872a2`). FrameLESS
lets readers inspect source-linked wording differences across reports without
giving a truth or publisher-bias verdict.

## Run on Android

Use Android Studio with JDK 21 and Android SDK 37. Check out
`iteration-5-demo`, open `android/`, sync Gradle, and run the `app`
configuration on a phone. Continue as a guest; the public feed, articles and
stored analysis are available without signing in.

The standard Reader flow uses the team API at
`https://frameless-team05-api.vercel.app`. No local backend or model key is
needed.

Build a debug APK from the repository root:

```bash
cd android
./gradlew :app:assembleDebug
```

Output: `android/app/build/outputs/apk/debug/app-debug.apk`.

## TA demo flow

**A reader opens a report, notices a wording difference, checks another
outlet's evidence and opens that outlet's article.** Rehearsal target: about two
minutes; this is a suggested pace, not a course time limit.

| Time | Action | Show |
| --- | --- | --- |
| 0:00–0:12 | Enter the public feed as a guest. Introduce the app in one sentence. | A reader can start without an account. |
| 0:12–0:32 | Open a prepared article with a complete body and a comparison-backed expression. | The selected title, outlet and body belong to one article. |
| 0:32–0:55 | Read and scroll until the bottom note follows a highlighted expression. | The note updates with the expression in view while the article remains readable. |
| 0:55–1:20 | Open the note; show both outlet phrases and the stored explanation. | The comparison points back to source passages and leaves judgment to the reader. |
| 1:20–1:42 | Open the compared article, then return to the original. | The other outlet opens as a normal article and the return path works. |
| 1:42–2:00 | Show Firebase DebugView for the same session, if configured. | Point out `article_open`, `analysis_view`, `comparison_open` and `other_outlet_open` when received. |

## Prepare the demo

Choose an article already in the release dataset. Confirm that it opens as a
guest, has a readable body and visible analysis, and has a comparison with a
source phrase and displayed explanation. Check that the compared article opens
and returns to the original. Keep a second confirmed article available.

Before the TA meeting, rehearse on the exact build and network to be shown.
Record its app version, build variant, APK SHA-256, install source, device,
Android version and API deployment revision. Confirm the comparison flow and,
for a Firebase-configured build, event receipt in DebugView. Note which alpha
issues were fixed and retested, which remain open, and the release evidence for
beta readiness.

Firebase is included only when the local
`android/app/google-services.json` is present; the file is excluded from Git.
A build without it does not send Firebase telemetry.

The Reader uses stored analysis. Do not describe the demo as a live model run
or claim that FrameLESS determines factual truth or publisher bias. Keep
credentials, tester identities, article text and search terms out of view.
If a request fails, record it and switch to the second confirmed article; do
not substitute mock data as a live result.
