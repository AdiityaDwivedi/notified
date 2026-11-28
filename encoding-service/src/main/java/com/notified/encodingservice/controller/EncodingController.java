package com.notified.encodingservice.controller;

import com.notified.encodingservice.event.VideoUploadedEvent;
import com.notified.encodingservice.service.EncodingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

@RestController
@RequestMapping("/api/v1/encode")
@CrossOrigin(origins = "*")
@RequiredArgsConstructor
@Slf4j
public class EncodingController {

    private final EncodingService encodingService;

    @GetMapping("/{movieId}")
    public ResponseEntity<Map<String, Object>> checkStatus(@PathVariable String movieId) {
        return ResponseEntity.ok(Map.of(
                "movieId", movieId,
                "lastProcessedMovie", EncodingService.lastProcessedMovie,
                "currentStage", EncodingService.lastEncodingStage,
                "lastError", EncodingService.lastEncodingError
        ));
    }

    @PostMapping("/{movieId}")
    public ResponseEntity<String> triggerEncoding(
            @PathVariable String movieId,
            @RequestBody(required = false) Map<String, Object> payload) {

        log.info("Received direct REST encoding trigger for movie: {} payload: {}", movieId, payload);

        String videoKey = "raw/" + movieId + "/";
        String bucketName = null;
        String originalFileName = "video.mp4";
        long fileSizeBytes = 0L;

        if (payload != null) {
            if (payload.get("videoKey") != null && !String.valueOf(payload.get("videoKey")).isBlank()) {
                videoKey = String.valueOf(payload.get("videoKey"));
            }
            if (payload.get("bucketName") != null) {
                bucketName = String.valueOf(payload.get("bucketName"));
            }
            if (payload.get("originalFileName") != null) {
                originalFileName = String.valueOf(payload.get("originalFileName"));
            }
            if (payload.get("fileSizeBytes") != null) {
                try {
                    fileSizeBytes = Long.parseLong(String.valueOf(payload.get("fileSizeBytes")));
                } catch (Exception ignored) {}
            }
        }

        VideoUploadedEvent targetEvent = new VideoUploadedEvent(
                movieId,
                videoKey,
                bucketName,
                originalFileName,
                fileSizeBytes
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
