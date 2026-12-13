# Reader text size (Android)

Intent: user-approved Reader `가` action and MY entry; the follow-up explicitly
excludes font selection. Keep existing fonts and analysis semantics. Local,
account-independent sizing requires no backend, schema or Web change.

- Reader toolbar: quiet `가` action beside bookmark, accessible as `글자 크기`,
  with a 48dp target. MY → 뉴스 설정 opens the same sheet.
- A theme-aware sheet offers `작게`, `기본`, `크게`, a live text preview,
  `기본값으로` and `완료`. Selection applies immediately; dismissing does not
  undo it. Reset returns to the existing default. No font-family chooser.
- Sizes are bounded: 14/15/18sp equivalent body bases, scaling existing title,
  body, summary, caption and comparison-passage sizes/line heights proportionally.
  Existing fonts stay unchanged; smaller captions remain smaller than prose.
  App chrome, buttons, dock and analysis labels do not grow with this preference.
  Android's system font scale still applies normally; never override density.
- Persist only the enum in device SharedPreferences. Missing/corrupt/future
  values fall back to DEFAULT. Settings survive process recreation and login
  changes; no article body or user/account data enters this preference.
- On reflow, retain the same source-text anchor when body geometry is available.
  Exact article top stays at top; a point before the body retains its offset.
  Clear old body/title layouts, rebuild highlight/coach/touch geometry, suppress
  automatic finding changes/haptics during restoration, and preserve selection.
  Repeated changes use any pending anchor; clamp restoration to the new range.
  Text content, offsets, hashes and image positions never change.
- Reflow may alter line boundaries and visible neighbouring text. Exact pixel
  equality across sizes is not promised. Existing source-hash validation,
  comparison focus, manual selection and ordinary scroll rules remain in force.

Verification: [reader-text-size.spec.md](../testing/reader-text-size.spec.md).
