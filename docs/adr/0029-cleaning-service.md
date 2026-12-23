# 0029. cleaning-service normalizes text and reports duplicates

- Status: accepted
- Date: 2026-12-11

## Context

Extracted text carries invisible characters, mixed Unicode forms, words split at line ends and running page headers. The same content often arrives as several documents. The architecture puts a cleaning step with normalization, deduplication and quality scoring between extraction and PII detection, with the CLEANED status and the CLEAN artifact.

## Decision

- `cleaning-service` (namespace `recanta-curation`, port 8105) consumes `document.extracted`, writes the CLEAN artifact to `recanta-clean` and emits `document.cleaned`. privacy-service now reads the clean text; catalog records the artifact and moves EXTRACTED to CLEANED.
- Normalization: NFC, no BOM, zero-width characters or soft hyphens, ligatures spelled out, control characters removed, words split by a line-end hyphen joined, and in documents of 3+ pages short lines repeated on at least half of the pages (digits ignored, so "Strona 2 z 9" matches) removed. Tab-separated table rows are left alone.
- Exact duplicates: SHA-256 of the clean text. Near duplicates: a 64-bit SimHash with each word as a feature, compared up to Hamming distance 3. Word features keep a one-word edit of a short document within about 3 bits; 3-word shingles moved it by 8. Four 16-bit bands are indexed, so every match within distance 3 is found without a full scan.
- Versions of the same document are never duplicates of each other. Duplicates are reported in `duplicateOf` and `exactDuplicate`, not dropped: whether a copy should be published is a review decision.
- Quality is a 0 to 100 score with issue codes (`TOO_SHORT`, `LOW_LETTER_RATIO`, `ENCODING_ERRORS`, `NOISY_TEXT`, `REPETITIVE`, `OCR`). It informs reviewers and does not block the pipeline.

## Consequences

- Hashes, chunks and PII offsets are computed on one stable form of the text.
- Copies of the same policy across spaces become visible before they are indexed twice.
- Word-feature SimHash ignores word order, so a reordered text counts as a near duplicate; acceptable for a hint to reviewers.
- The quality score and duplicate link are in the event and in cleaning-service; showing them in the review queue is a follow-up.
- At cutover privacy-service subscribes to `document.cleaned` under its existing group and reads that topic from the start; its stored results make repeats no-ops.
