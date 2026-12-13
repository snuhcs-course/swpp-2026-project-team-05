# Existing ONE Store signing-key containment

The owner confirmed ONE Store registration/distribution on 2026-12-07. Preserve
the current certificate so existing installed users can receive compatible
updates. Do not generate/rotate keys, change applicationId, rewrite Git history
or delete the owner's only copy automatically.

Before removing tracked signing files, preserve the keystore and properties in
an owner-readable external directory and set the local ignored signing path.
Remove the repository allowlist; CI debug tests require no signing secrets.
Release builds without explicit available signing material fail clearly rather
than silently delivering an unsigned APK. A manual release workflow reconstructs
the existing material only in runner temporary storage from GitHub secrets and
uploads only the signed APK. Never print secret values or include them in artifacts.

Previously published Git history remains exposure; moving files is containment,
not revocation. The owner must confirm ONE Store app-signing versus upload-key
management and supported compromised-key handling before any certificate change.
References: ONE Store developer app-signing guidance and Android app-signing docs.

## Configuration-cache regression (2026-12-11)

The release guard is a typed Gradle task with an explicit boolean input and
must not capture build-script objects in its execution action. This preserves
the same missing-material failure while supporting the repository's default
configuration cache. No password/key is added to task inputs. The manual signed
release workflow is the separate operational regression check: with the existing
private material it must build a signed APK without a configuration-cache error;
without signing configuration the guard must still fail. Existing debug CI must
continue to work without signing secrets. Do not disable the guard or lower CI
gates to work around serialization errors.
