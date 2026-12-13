# FrameLESS specifications

This directory contains product contracts and behavioral test oracles. Current operating
guides and measured results live in `docs/`; historical notes, pilots, and
presentations live under `docs/archive/`.

## Structure

```text
specs/
├── product/   Core product, data, and API contracts
├── ui/        Cross-client flows, states, and wireframes
├── features/  Incremental feature contracts
└── testing/   Behavioral test oracles and coverage gaps
```

Use this dependency direction:

```text
product / UI / feature specification
                ↓
       behavioral test specification
                ↓
 executable backend, Web, and Android tests
                ↓
      CI and documentation evidence
```

Product behavior belongs under `specs/`; consolidated implementation history and
results belong in `docs/`. Test specifications retain exact executable references,
coverage gaps, and brief dated verification notes. New substantial features should receive their own file under `features/`
rather than extending an unrelated contract. The existing news feature document
contains the three tightly related, already-implemented discovery slices and may
be split when one of them evolves independently.

## Current presentation and release references (2026-12-13)

- Android Reader: `features/reader-editorial-ui.md` and
  `testing/reader-editorial-ui.spec.md` (paths relative to `specs/`).
- Web story feed, Reader and account differences: `features/web-news-parity.md`
  and `testing/web-news-parity.spec.md`.
- Subscription name/FIFO ordering and search: `testing/publisher-directory.spec.md`.
- Production settings/readiness, deletion and signing:
  `testing/production-runtime.spec.md`, `testing/account-deletion.spec.md`,
  `features/release-signing-hardening.md`.

The old expression-pair layout and six-example feed promotion are superseded;
retained compatibility helpers do not prescribe current UI. Frozen acceptance
and dated execution records remain historical. Current test-reference mappings
are distinct from actual execution evidence; see the dated repository review in
`docs/spec-test-sync-20261213.md` (relative to the repository root).
