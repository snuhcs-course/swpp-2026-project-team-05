# Android release signing

ONE Store registration/distribution was confirmed by the owner on 2026-12-07.
The existing certificate is preserved; this change does not rotate it or change
applicationId. Signing files/passwords belong outside git and build artifacts.

Local: configure the ignored `android/local.properties` entry
`framelessSigning=/private/path/keystore.properties`, or pass that Gradle property.
The properties file contains `storeFile` (relative to itself), `storePassword`,
`keyAlias`, `keyPassword`. Set owner-only file permissions. A release without this
configuration fails; debug verification works without signing secrets.

The manually triggered `Signed Android release` workflow uses the repository
secrets `FRAMELESS_RELEASE_KEYSTORE_BASE64` and
`FRAMELESS_RELEASE_PROPERTIES_BASE64`, decodes them only into RUNNER_TEMP, uploads
only the APK and removes the temporary files. Keep the keystore filename in
`storeFile` consistent with `frameless-release.jks` in this workflow.

Previously committed copies remain in Git history and public clones. Moving
files is containment, not revocation. Before changing any certificate, the
owner must inspect ONE Store's app-signing settings to distinguish an upload
key from the installed app-signing key, and confirm the supported compromised-
key/reset/upgrade procedure. Do not rewrite shared history or publish a new
incompatible key automatically. Compare the installed/store APK certificate
with the preserved keystore before the next public release.

References:
- https://dev.onestore.net/devpoc/support/news/noticeView.omp?noticeId=33127
- https://developer.android.com/studio/publish/app-signing
