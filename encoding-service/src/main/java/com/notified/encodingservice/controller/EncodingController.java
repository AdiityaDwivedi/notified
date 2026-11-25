package com.notified.encodingservice.controller;

import com.notified.encodingservice.event.VideoUploadedEvent;
import com.notified.encodingservice.service.EncodingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.concurrent.CompletableFuture;

@RestController
@RequestMapping("/api/v1/encode")
@CrossOrigin(origins = "*")
@RequiredArgsConstructor
@Slf4j
public class EncodingController {

    private final EncodingService encodingService;

    @GetMapping("/{movieId}")
    public ResponseEntity<String> checkStatus(@PathVariable String movieId) {
        return ResponseEntity.ok("Encoding worker is online and listening for movie: " + movieId);
    }

    @PostMapping("/{movieId}")
    public ResponseEntity<String> triggerEncoding(
            @PathVariable String movieId,
            @RequestBody(required = false) VideoUploadedEvent event) {

        log.info("Received direct REST encoding trigger for movie: {}", movieId);

        VideoUploadedEvent targetEvent = (event != null && event.getVideoKey() != null) ? event : new VideoUploadedEvent(
                movieId,
                "raw/" + movieId + "/",
                null,
                "video.mp4",
                0L
        );

        // Run encoding in background thread so the HTTP trigger returns 202 immediately
        CompletableFuture.runAsync(() -> {
            try {
                encodingService.encodeVideo(targetEvent);
            } catch (Exception e) {
                log.error("Async encoding execution failed for movie {}: {}", movieId, e.getMessage(), e);
            }
        });

        return ResponseEntity.accepted().body("Encoding started for movie: " + movieId);
    }
}
