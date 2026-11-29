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
3. Painting the actual launch drawable into the system's 288dp icon bounds keeps
   its visible badge centered and compact (32–56dp rather than filling the outer
   icon area). Native drawing, not its nominal intrinsic width, determines this
   check. Tested by:
   `StartupAppearanceTest.splashArtworkStaysCompactAndCenteredInsideSystemIconBounds`.
4. After updating the app, the launcher and app-info icon show the same F brand
   as Home; adaptive masks and monochrome theming do not clip the letter.
   Tip: visually inspect the installed icon on the connected launcher; the app's
   account and stored preferences must survive the package update.
