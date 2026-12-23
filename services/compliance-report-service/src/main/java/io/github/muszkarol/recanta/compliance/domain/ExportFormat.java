package io.github.muszkarol.recanta.compliance.domain;

/** EVIDENCE is a ZIP with the report, the reach snapshot and the recall timeline, each with its SHA-256. */
public enum ExportFormat {
    DOCX("application/vnd.openxmlformats-officedocument.wordprocessingml.document", "docx"),
    PDF("application/pdf", "pdf"),
    EVIDENCE("application/zip", "zip");

    private final String contentType;
    private final String extension;

    ExportFormat(String contentType, String extension) {
        this.contentType = contentType;
        this.extension = extension;
    }

    public String contentType() {
        return contentType;
    }

    public String extension() {
        return extension;
    }
}
