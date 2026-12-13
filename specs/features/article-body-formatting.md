# Article body formatting

Article summaries/subtitles and photo captions imported into `body_text` remain
part of that source text. Show confirmed summaries as compact 14sp/22sp semibold
sans text before the body; captions use the existing muted 13sp/20sp sans style.
Do not duplicate a summary in another card, add a label to every paragraph, or
remove an expression/economic highlight that happens to be in a summary.

Store one optional Article JSON field, `body_formatting`, containing
`{"content_hash": "…", "ranges": [{"kind": "SUMMARY", "start": 0, "end": 92}]}`.
`CAPTION` is the other supported kind. Ranges are sorted, non-overlapping,
nonempty, half-open Unicode code-point offsets into the exact stored body.
The hash binds formatting to the exact title/body content-hash contract.

Article detail exposes only the valid `ranges` as `body_formatting: []` by default.
Invalid or stale optional formatting falls back to ordinary body text; it must
never prevent reading. Feed payloads do not include it. Import accepts an
explicit validated value, preserves an existing value when omitted for unchanged
text, and rejects changed source text through the existing import contract.
Android caches formatting with detail (Room 2→3 adds one nullable column), and
converts offsets to UTF-16 only for rendering. Web uses the same source offsets.

Keep article text, hashes, IDs, images, findings, economic/frame metadata, saving,
and navigation intact. Split rendering blocks at formatting boundaries and
images; marker tap/scroll/coach geometry still uses the original global offsets.
Whitespace at block boundaries may be trimmed for display, as at image edges;
never rewrite stored text. Existing single-cell caption markup remains supported.

Backfill only ranges matched to publisher DOM after whitespace-only normalization in the private audit.
Repeated caption quotes are classified only at their exact standalone source
lines/table cells; ordinary inline repetitions remain body text. An explicit
leading source summary takes precedence over a duplicate caption role. Do not infer short paragraphs as subtitles, strip copyright in formatting work, or guess blocked
sources. Apply with an atomic hash-checked management command: dry run by default,
explicit apply with an exclusive private backup, validate every row before any
write, and update only `body_formatting`. The backup can be reapplied through the
same command. Public artifacts contain neither article bodies nor credentials.

Confirmed terminal page contamination is handled only by the separately audited
[footer integrity maintenance](article-footer-integrity.md), not this command.

Behavioral oracles: [test specification](../testing/article-body-formatting.spec.md).
