package com.notified.contentservice.service;

import com.notified.contentservice.model.VideoStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
@Slf4j
@RequiredArgsConstructor
public class VideoUploadedEncodedEventConsumer {

    private final ContentService contentService;

    @KafkaListener(topics = "video.uploaded", groupId = "content-service-group")
    public void consumeVideoUploadedEvent(@Payload Map<String, Object> payload) {
        if (payload == null) return;
        String movieId = (String) payload.get("movieId");
        String videoKey = (String) payload.get("videoKey");

        log.info("Kafka consumer: Video uploaded for movie: {} key: {}", movieId, videoKey);
        if (movieId != null && videoKey != null) {
            contentService.updateVideoKey(movieId, videoKey);
        }
    }

    @KafkaListener(topics = "video.encoded", groupId = "content-service-group")
    public void consumeVideoEncodedEvent(@Payload Map<String, Object> payload) {
        if (payload == null) return;
        String movieId = (String) payload.get("movieId");
        String hlsUrl = (String) payload.get("hlsUrl");
        Object successObj = payload.get("success");
        boolean success = Boolean.TRUE.equals(successObj) || "true".equalsIgnoreCase(String.valueOf(successObj));

        log.info("Kafka consumer: Video encoded for movie: {} success: {}", movieId, success);
        if (movieId != null) {
            if (success) {
                contentService.updateHlsUrl(movieId, hlsUrl);
            } else {
                contentService.updateVideoStatus(movieId, VideoStatus.FAILED);
            }
        }
    }
}
