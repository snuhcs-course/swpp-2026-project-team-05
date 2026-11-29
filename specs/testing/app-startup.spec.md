# Android startup appearance

Source: [Branded startup](../features/app-startup.md).

1. Light/Dark/System choices persist to the platform startup configuration;
   returning to System clears the per-app forced night qualifier. Existing
   Compose mode semantics remain unchanged.
   Tested by:
   `StartupAppearanceTest.explicitPreferencesReachTheNativeLaunchWindowAndSystemReleasesTheOverride`,
   `StartupAppearanceTest.olderLaunchResourcesHonorTheSavedModeWithoutChangingSystemResources`.
   The older-version resource policy is exercised on the SDK 35 host runtime;
   this is not a claim of an installed API 30 device run.
2. The native splash uses one centered vector with white/charcoal backgrounds,
   holds only for session restoration and exits without an artificial wait or
   second splash route. News and weather do not gate startup.
   Tip: verify cold launches in Light/Dark/System on the connected phone; avoid
   claiming pixel placement from build success alone.
