# 0038. Send poor-quality and duplicate versions to review

- Status: accepted
- Date: 2026-12-14

## Context

cleaning-service scores each version's text from 0 to 100 and finds versions of other documents with the same or nearly the same text. It reports these in `document.cleaned` and drops nothing: reviewers are meant to decide. catalog-service only moved the version on, so a version of unreadable OCR output or a copy of another document could be approved automatically and indexed twice.

## Decision

- catalog-service stores the quality score, issues and the duplicate in `version_cleaning`, one row per version.
- When it decides on review, a version goes to a person if its score is below `recanta.catalog.min-quality` (`CATALOG_MIN_QUALITY`, default 50) or it repeats another document, in addition to the space's review policy and the steward screening.
- The review item carries `qualityScore`, `qualityIssues`, `duplicateOf` and `exactDuplicate`. The console shows them as badges in the review queue and on the document page.
- A version whose `document.cleaned` arrives after the decision is decided without it. The pipeline runs cleaning before privacy, so this only happens when events are replayed out of order.

## Consequences

- Reviewers see why a version came to them and which document it repeats, and can reject the copy instead of indexing it twice.
- A new version of the same document is never a duplicate: cleaning-service compares only with other documents.
