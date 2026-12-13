# Reader expression evidence compatibility verification

Source: [expression compatibility](../features/reader-expression-pair.md).
Layout superseded by the approved editorial redesign; reconciled 2026-12-13.
Current UI oracles live in [editorial verification](reader-editorial-ui.spec.md).
This file retains helper behavior; it does not prescribe a paired panel.

## Intent and preconditions

Use local findings and comparison evidence with BODY/TITLE ranges, empty phrases,
repeated context and Unicode text. No model, publisher page or live DB is needed.

## Postconditions

- The helper pairs exact stored finding text with the first BODY evidence.
  Tested by: `ExpressionPairTest.pairsTheFindingPhraseWithTheFirstBodyEvidenceVerbatim`.
- Without BODY evidence, it uses the first available evidence, including TITLE.
  Tested by: `ExpressionPairTest.fallsBackToTitleEvidenceWhenThereIsNoBodyEvidence`.
- A missing phrase yields no invented pair.
  Tested by: `ExpressionPairTest.returnsNullInsteadOfInventingAMissingSide`.
- Context windows preserve source characters and omit a context that only
  repeats the marker. Tested by:
  `ExpressionPairTest.contextWindowKeepsThePhraseVisibleWithoutAlteringText`,
  `ExpressionPairTest.contextThatOnlyRepeatsThePhraseIsDropped`.
- Current comparison pages show grounded neighbouring context without the
  retired pair card; in-app reading passes the target body and evidence onward.
  Tested by: `ExpressionPairInstrumentedTest.eachPageShowsTheComparedSentenceWithoutThePairCard`,
  `ExpressionPairInstrumentedTest.comparisonSheetKeepsInAppReadingAndOmitsExternalLink`.
- Android's ordinary Reader has no external-original action.
  Tested by: `NewsScreensInstrumentedTest.readerOmitsExternalOriginalLinkAndKeepsArticleBody`.

## Boundaries

The helper's choice of first evidence does not establish a classification,
neutrality or truth. Current sheet height, selection, grouping, explanation
continuity and dismissal have their own editorial regression oracles. A test
identifier denotes coverage, not a newly executed device test.
