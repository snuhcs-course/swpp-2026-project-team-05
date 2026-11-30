# Android branded startup

Date: 2026-11-30
Intent: replace the oversized launcher-icon launch appearance with one calm,
centered FrameLESS mark, following the supplied reference's restrained layout.

- Use AndroidX's native SplashScreen API, not a separate activity or a timed
  navigation route. Reuse the gradient F badge next to the Home wordmark through
  one shared `ic_brand_mark` vector, targeting a compact 48dp visible badge on the
  reference phone. Use relative inset padding inside the icon drawable because
  the system rescales its outer bounds; fixed child dimensions alone do not
  control the visible launch size.
  Do not use the older three-line launcher artwork. Keep the badge centered.
- Light uses white; dark uses the existing charcoal. Choose suitable mark colors
  for both. The saved app Light/Dark/System preference applies to startup too,
  including cold launches; System follows the actual device choice.
- Inform Android 12+ of the app's selected appearance so the system launch window
  can use it on the next cold launch. Older Android versions apply the saved
  resource configuration before creating the activity.
- Keep the native splash only while the existing session restoration is running;
  do not wait for news, weather or image downloads. Add no minimum display delay,
  extra spinner, slogan or second splash. Exit with a short fade and retain the
  existing onboarding/authentication return flow.
- On Android 12+, the mark gently fades in over 180ms through a native animated
  vector and exits with the existing 140ms native splash fade. Older versions
  keep the static mark and exit fade. No animation adds a minimum loading time.
  Keep the launch background opaque while only the icon fades out, then remove
  the launch surface so the logo does not overlap the already-drawn Home UI.
- No account, news API or database contract changes belong to startup branding.
- The installed app icon uses the same F outline and gradient palette. Android's
  adaptive mask determines its outer shape; the white F remains inside the safe
  area, including circular and themed monochrome icons. The app name stays
  FrameLESS. There is no separate older three-bar icon on supported Android
  versions (minimum API 26).
  The launcher F has slightly more inset space than before; this foreground-only
  adjustment keeps the icon's outer size and the in-app/startup badge unchanged.

Platform basis: [Android splash screens](https://developer.android.com/develop/ui/views/launch/splash-screen),
[dark theme](https://developer.android.com/develop/ui/views/theming/darktheme).
