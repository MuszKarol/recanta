# 0028. extraction-service owns parsing and OCR

- Status: accepted
- Date: 2026-12-11

## Context

In the MVP ingestion-service parsed uploads with Tika in the same process that serves uploads. Scanned PDFs and images came out empty, and a long parse slowed the upload API. The architecture names a separate extraction-service for parsing, OCR, metadata and tables.

## Decision

- `extraction-service` (namespace `recanta-curation`, port 8104) consumes `document.uploaded`, reads the RAW artifact, writes the TEXT artifact and emits `document.extracted` and `answer.reingested`, as ingestion did before.
- OCR uses Tesseract through Tika, with Polish and English packs. PDF pages are rendered for OCR only where they have no text layer (`TextPolicy.AUTO`), at most 200 pages per file. Without the binary the service still runs and logs that scans will fail.
- `document.extracted` gains `ocr`, `pages`, `tables` and `metadata` (title, author, subject, dates, producer); all have defaults, so older consumers keep working. Table rows are lines with tab-separated cells in the text.
- A file that cannot be read emits the new `document.extraction_failed` with a reason: `ENCRYPTED`, `UNPARSEABLE` or `NO_TEXT`. Storage and broker errors are not failures of the file; they propagate and the event is retried.
- The service keeps one row per version with the outcome. A redelivered upload event finds it and does nothing.
- ingestion-service follows both events to set its upload status, and now accepts PNG, JPEG and TIFF uploads.
- The image is built by Jib on a base image with Tesseract (`services/extraction-service/docker/Dockerfile`), which CI builds and passes as `extractionBaseImage`. KEDA scales the workers on the lag of `document.uploaded`.

## Consequences

- Uploads return as soon as the file is stored; heavy parsing scales on its own.
- Scans and photos of documents become searchable.
- One more database and one more image to patch; the base image follows the Temurin and Ubuntu updates through CI.
- At cutover the `extraction-service` consumer group is created at the end of `document.uploaded` (`kafka-consumer-groups --reset-offsets --to-latest`) before ingestion stops extracting; otherwise the retained uploads are extracted again. Consumers tolerate that, but it costs OCR time.
- OCR text is less reliable than a text layer. The `ocr` flag lets reviewers and cleaning treat it with care.
