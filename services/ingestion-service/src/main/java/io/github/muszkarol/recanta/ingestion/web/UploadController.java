package io.github.muszkarol.recanta.ingestion.web;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.ingestion.upload.IngestionException;
import io.github.muszkarol.recanta.ingestion.upload.Upload;
import io.github.muszkarol.recanta.ingestion.upload.UploadService;
import io.github.muszkarol.recanta.ingestion.upload.UploadService.UploadRequest;
import io.github.muszkarol.recanta.ingestion.upload.UploadStore;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api")
class UploadController {

    private final UploadService uploads;
    private final UploadStore store;

    UploadController(UploadService uploads, UploadStore store) {
        this.uploads = uploads;
        this.store = store;
    }

    record UploadView(String documentId, String versionId, int number, String status, String contentType,
            String sha256, Instant uploadedAt, @Nullable String error) {

        static UploadView of(Upload u) {
            return new UploadView(u.documentId(), u.versionId(), u.number(), u.status().name(), u.contentType(),
                    u.sha256(), u.uploadedAt(), u.error());
        }
    }

    @PostMapping(path = "/spaces/{spaceId}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.ACCEPTED)
    UploadView newDocument(@AuthenticationPrincipal Jwt jwt, @PathVariable String spaceId,
            @RequestPart("file") MultipartFile file, @RequestParam(defaultValue = "") String title,
            @RequestParam(defaultValue = "") List<String> tags) throws IOException {
        return UploadView.of(uploads.newDocument(CallerContext.from(jwt), spaceId, request(file, title, tags)));
    }

    @PostMapping(path = "/documents/{documentId}/versions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.ACCEPTED)
    UploadView newVersion(@AuthenticationPrincipal Jwt jwt, @PathVariable String documentId,
            @RequestPart("file") MultipartFile file, @RequestParam(defaultValue = "") String title,
            @RequestParam(defaultValue = "") List<String> tags) throws IOException {
        return UploadView.of(uploads.newVersion(CallerContext.from(jwt), documentId, request(file, title, tags)));
    }

    @GetMapping("/uploads/{versionId}")
    UploadView status(@AuthenticationPrincipal Jwt jwt, @PathVariable String versionId) {
        return store.find(CallerContext.from(jwt).tenantId(), versionId).map(UploadView::of)
                .orElseThrow(() -> new IngestionException(IngestionException.Reason.NOT_FOUND, versionId));
    }

    @ExceptionHandler(IngestionException.class)
    ProblemDetail handle(IngestionException e) {
        HttpStatus status = switch (e.reason()) {
            case FORBIDDEN -> HttpStatus.FORBIDDEN;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case UNSUPPORTED_TYPE -> HttpStatus.UNSUPPORTED_MEDIA_TYPE;
            case UNCHANGED -> HttpStatus.CONFLICT;
            case EMPTY, INVALID -> HttpStatus.BAD_REQUEST;
        };
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, e.getMessage());
        problem.setProperty("code", e.reason().name());
        return problem;
    }

    private static UploadRequest request(MultipartFile file, String title, List<String> tags) throws IOException {
        return new UploadRequest(Objects.requireNonNullElse(file.getOriginalFilename(), "upload.bin"), file.getBytes(),
                title.strip(), tags.stream().map(String::strip).filter(t -> !t.isEmpty()).distinct().toList());
    }
}
