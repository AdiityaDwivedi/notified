package com.notified.videoservice.service;

import com.notified.videoservice.event.VideoUploadedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.io.IOException;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class VideoService {
    private final S3Client s3Client;
    private final KafkaTemplate<String, VideoUploadedEvent> kafkaTemplate;

    @Value("${aws.s3.bucket-name}")
    private String bucketName;

    @Value("${encoding.service.url:https://notified-encoding-service.onrender.com}")
    private String encodingServiceUrl;

    private static final String VIDEO_UPLOADED_TOPIC = "video.uploaded";


    public String uploadVideo(String movieId, MultipartFile file) throws IOException {
        log.info("Starting video upload for movie: {} file {}",
                movieId, file.getOriginalFilename());

        String videoKey = "raw/" + movieId + "/" +
                UUID.randomUUID() + "_" + file.getOriginalFilename();

        log.info("Uploading to s3 with key: {}", videoKey);

        PutObjectRequest putObjectRequest = PutObjectRequest.builder()
                .bucket(bucketName)
                .key(videoKey)
                .contentType(file.getContentType())
                .contentLength(file.getSize())
                .build();

        s3Client.putObject(putObjectRequest,
                RequestBody.fromInputStream(file.getInputStream(), file.getSize()));

        log.info("Video uploaded to S3 successfully. Key: {}", videoKey);

        VideoUploadedEvent event = new VideoUploadedEvent(
                movieId,
                videoKey,
                bucketName,
                file.getOriginalFilename(),
                file.getSize()
        );

        try {
            kafkaTemplate.send(VIDEO_UPLOADED_TOPIC, movieId, event);
            log.info("VideoUploadedEvent published for movie: {}", movieId);
        } catch (Exception e) {
            log.warn("Could not dispatch Kafka event for movie {}: {}", movieId, e.getMessage());
        }

        // Direct REST fallback to Encoding Service
        triggerDirectEncoding(event);

        return videoKey;
    }

    private void triggerDirectEncoding(VideoUploadedEvent event) {
        java.util.concurrent.CompletableFuture.runAsync(() -> {
            String url = encodingServiceUrl + "/api/v1/encode/" + event.getMovieId();
            java.net.http.HttpClient client = java.net.http.HttpClient.newBuilder()
                    .connectTimeout(java.time.Duration.ofSeconds(15))
                    .build();

            String safeFileName = event.getOriginalFileName() != null
                    ? event.getOriginalFileName().replace("\"", "").replace("\\", "")
                    : "video.mp4";

            String jsonPayload = String.format(
                    "{\"movieId\":\"%s\",\"videoKey\":\"%s\",\"bucketName\":\"%s\",\"originalFileName\":\"%s\",\"fileSizeBytes\":%d}",
                    event.getMovieId(), event.getVideoKey(), event.getBucketName(), safeFileName, event.getFileSizeBytes()
            );

            for (int attempt = 1; attempt <= 3; attempt++) {
                try {
                    log.info("Dispatching direct REST encoding request to {} (attempt {})", url, attempt);
                    java.net.http.HttpRequest request = java.net.http.HttpRequest.newBuilder()
                            .uri(java.net.URI.create(url))
                            .header("Content-Type", "application/json")
                            .POST(java.net.http.HttpRequest.BodyPublishers.ofString(jsonPayload))
                            .timeout(java.time.Duration.ofSeconds(35))
                            .build();

                    java.net.http.HttpResponse<String> response = client.send(request, java.net.http.HttpResponse.BodyHandlers.ofString());
                    log.info("Encoding service response code for movie {}: {} body: {}", event.getMovieId(), response.statusCode(), response.body());
                    if (response.statusCode() >= 200 && response.statusCode() < 300) {
                        return; // Successfully triggered!
                    }
                } catch (Exception e) {
                    log.warn("Attempt {} to trigger encoding for movie {} failed: {}", attempt, event.getMovieId(), e.getMessage());
                }

                try {
                    Thread.sleep(3000);
                } catch (InterruptedException ignored) {}
            }
        });
    }
}
