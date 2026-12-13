# Reader text-size verification

Source: [approved Reader text-size intent](../features/reader-text-size.md).
Preconditions: deterministic stored prose and exact ranges, local preferences,
normal/large OS fonts, light/dark theme. No live API/model or production account.

## Postconditions

- Missing/unknown preferences use DEFAULT; each bounded size persists through
  store recreation. Tested by: `ReaderTextSizeTest.preferenceFallbackAndRoundTrip`.
- Both entry points open the same controls, selection applies immediately,
  survives dismiss/reopen, and reset restores DEFAULT without changing fonts.
  Tested by: `ReaderTextSizeTest.sheetSelectsPersistsAndResets`,
  `ReaderTextSizeTest.myEntryUsesTheSharedTextSizeAction`.
- Larger text changes only prose size/line height. Preview and controls remain
  available in both themes and enlarged system fonts. Tested by:
  `ReaderTextSizeTest.sheetStaysUsableWithLargeSystemTextInBothThemes`.
- Original text/ranges survive layout at every size, including a wrapped marker;
  fresh glyph fragments map to the same source offsets. A captured body anchor
  restores the same source line after reflow; wrong hashes remain rejected.
  Tested by: `ReaderBodyLayoutTest.textSizeReflowPreservesRangesAndReadingAnchor`.
- Reader toolbar `글자 크기` opens the shared sheet. Text top stays at zero;
  body reading anchor and selected finding survive changing size and closing.
  Tested by: `ReaderTextSizeTest.readerActionReflowsAroundTheSameSourceLine`,
  `ReaderTextSizeTest.resizingAtTheTopPreservesSelectedFindingAndArticle`.
  Tip: verify marker taps and coach geometry on the installed phone; host cases
  cover mid-body reflow, article top, selected explanation and no extra haptic.
- Existing comparison passages scale with the same choice, while toolbar/dock
  controls retain their existing semantics and user-selected fonts never change.
  Tip: visually inspect long comparison contexts, narrow screens, captions and
  title/body coach marks on the installed phone with large OS fonts.

## Boundaries

One text-size setting per installation. Unknown values do not create a new size.
No accessibility zoom override, font picker, source-text modification or offline
write queue. No test/coverage gate is removed or weakened by this feature.
