package io.github.muszkarol.recanta.recall.adapter.in.web;

import io.github.muszkarol.recanta.recall.application.NotificationReads;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Target of the link in notification emails; the signed token replaces a login. */
@RestController
class NotificationReadController {

    private final NotificationReads reads;

    NotificationReadController(NotificationReads reads) {
        this.reads = reads;
    }

    @GetMapping(path = "/api/notifications/{notificationId}/read", produces = MediaType.TEXT_PLAIN_VALUE)
    ResponseEntity<String> confirm(@PathVariable String notificationId, @RequestParam String token) {
        if (!reads.confirm(notificationId, token)) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok("Thank you. Your confirmation has been recorded.");
    }
}
