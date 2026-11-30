# Android Home headline rolling

Confirmed behavior (2026-11-30): both collapsed readership trends and reaction
Issues rotate every five seconds. Issues cycle through the top three qualifying
reaction topics; Breaking stays separate. This extends the existing Home design.

- Trends keep two compact 40dp rows. Every five seconds the window advances one
  place through the fetched top five and wraps, preserving original position
  numbers (1/2 → 2/3 → … → 5/1). Expanded trends show all actual entries in order
  and stop rolling. Collapsing/re-entering starts at the first entry.
- Issue's compact 36dp row rotates through at most three qualifying topics using the
  existing recent-24-hour distinct-user score, tie order and representative
  policy. Keep the small blue Issue label. A trailing chevron expands the actual
  candidates into a static list; collapsing restarts at the first entry. With
  one candidate no rolling/expand control is needed; with zero omit the row.
- Each step slides upward by one row with a light crossfade over 360ms with a gentle ease-in/out curve, clipped
  inside a fixed-height window. Initial content does not fly in. Expanding/collapsing eases the section height over 260ms; expanded lists
  keep a restrained 220ms refreshed-row transition. No extra carousel copy/dots,
  permanently flashing label, network refresh, sound or haptic is added.
- Roll only while Home is RESUMED, the section intersects the visible viewport,
  data is usable, the user is not touching/scrolling/refreshing, and the section
  is collapsed. Pause for TalkBack touch exploration or disabled system animation.
  Expansion provides a stable alternative with all entries accessible.
- Pausing retains the current entry; resuming waits a fresh five seconds without
  catch-up. A changed fetched snapshot resets to its first entry and gets a full
  interval. Equal snapshots/recomposition do not restart the interval. Leaving
  Home disposes its timer. Empty/single-window content never starts a timer.
- Each rendered headline retains its own article ID through transitions and
  wraparound. Touch tracking does not consume gestures or interfere with Home
  pull refresh, article taps or the expand controls. Breaking expiry, offline,
  account reset, optional-row spacing and the existing 60-second data cache hold.

## Bounded response extension

`GET /api/v1/home-highlights` adds `issues: IssueHeadline[]` (0–3). Each object is
identical to the existing `issue`; `issue` remains the first item or null for old
clients. Aggregate in SQL, take at most three clustered and three singleton
candidates, combine by the existing order, and hydrate at most three story keys
in one batch. Exclude Breaking's topic from the whole Issue list. Do not fill
missing slots with unqualified latest stories or change trend ranks. No schema,
ranking cache, counter, retention job or new endpoint is needed.

Android accepts the optional array while preserving compatibility with the old
single field; malformed/inconsistent optional arrays fall back to the valid
single Issue rather than hiding otherwise usable Home content. Rotate only
already-fetched content; Home entry/resume and pull refresh remain the fetch rules.

Oracles: [behavioral tests](../testing/home-headline-rolling.spec.md).
