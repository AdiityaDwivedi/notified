package com.notified.streamingservice.service;

import com.notified.streamingservice.dto.StreamingResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.URL;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class StreamingService {

    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final RedisTemplate<String, String> redisTemplate;

    @Value("${aws.s3.bucket-name}")
    private String bucketName;

    @Value("${aws.s3.presigned-url-expiry}")
    private long presignedUrlExpiry;

    private static final String STREAMING_URL_CACHE_PREFIX = "streaming:url:";
    private static final String MASTER_PLAYLIST_KEY_PREFIX = "streaming:playlist:";

    /**
     * Get streaming URL for a movie.
     * Serves master.m3u8 through streaming-service so variant playlists
     * and segments are dynamically signed.
     */
    public StreamingResponse getStreamingUrl(String movieId) {
        log.info("Getting streaming URL for movie: {}", movieId);

        // Verify master playlist key exists in Redis
        String playlistKey = redisTemplate.opsForValue()
                .get(MASTER_PLAYLIST_KEY_PREFIX + movieId);

        if (playlistKey == null) {
            throw new RuntimeException("Movie not ready for streaming: " + movieId);
        }

        String masterUrl = "http://localhost:8084/api/v1/stream/" + movieId + "/master.m3u8";

        return new StreamingResponse(
                movieId,
                masterUrl,
                "1080p, 720p, 480p, 360p",
                presignedUrlExpiry
        );
    }

    /**
     * Build and serve master.m3u8 with variant playlists routed
     * through this streaming service for dynamic segment signing.
     */
    public String getMasterPlaylist(String movieId) {
        log.info("Generating master.m3u8 for movie: {}", movieId);

        String playlistKey = redisTemplate.opsForValue()
                .get(MASTER_PLAYLIST_KEY_PREFIX + movieId);

        if (playlistKey == null) {
            throw new RuntimeException("Movie not ready for streaming: " + movieId);
        }

        String basePath = playlistKey.substring(0, playlistKey.lastIndexOf("/") + 1);
        String s3Master = readFromS3(playlistKey);

        StringBuilder sb = new StringBuilder();
        for (String line : s3Master.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                sb.append(line).append("\n");
            } else {
                String variantKey = basePath + trimmed;
                sb.append("http://localhost:8084/api/v1/stream/")
                  .append(movieId)
                  .append("/playlist?path=")
                  .append(variantKey)
                  .append("\n");
            }
        }
        return sb.toString();
    }

    /**
     * Read m3u8 file from S3 and rewrite all
     * segment URLs with presigned URLs.
     *
     * This is the KEY method that makes everything secure.
     *
     * Original m3u8:
     * #EXTM3U
     * 1080p/playlist.m3u8
     * 720p/playlist.m3u8
     *
     * Rewritten m3u8:
     * #EXTM3U
     * https://s3.../1080p/playlist.m3u8?X-Amz-Signature=...
     * https://s3.../720p/playlist.m3u8?X-Amz-Signature=...
     */
    public String getSignedPlaylist(String movieId, String playlistPath) {
        log.info("Getting signed playlist for movie: {} path: {}",
                movieId, playlistPath);

        // Get base path for this playlist
        String basePath = playlistPath.substring(0,
                playlistPath.lastIndexOf("/") + 1);

        // Read m3u8 content from S3
        String m3u8Content = readFromS3(playlistPath);

        // Rewrite each line that is a segment or playlist reference
        String signedContent = rewriteM3u8WithSignedUrls(
                m3u8Content, basePath);

        return signedContent;
    }

    /**
     * Rewrite m3u8 content replacing relative paths
     * with presigned S3 URLs.
     */
    private String rewriteM3u8WithSignedUrls(
            String m3u8Content, String basePath) {

        StringBuilder rewritten = new StringBuilder();

        for (String line : m3u8Content.split("\n")) {
            String trimmed = line.trim();

            // Skip empty lines and comments
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                rewritten.append(line).append("\n");
                continue;
            }

            // This is a segment or playlist reference
            // Build full S3 key and sign it
            String fullKey = basePath + trimmed;
            String signedUrl = generatePresignedUrl(fullKey);

            rewritten.append(signedUrl).append("\n");
        }

        return rewritten.toString();
    }

    /**
     * Read file content from S3.
     */
    private String readFromS3(String s3Key) {
        GetObjectRequest request = GetObjectRequest.builder()
                .bucket(bucketName)
                .key(s3Key)
                .build();

        ResponseInputStream<GetObjectResponse> response =
                s3Client.getObject(request);

        return new BufferedReader(new InputStreamReader(response))
                .lines()
                .collect(Collectors.joining("\n"));
    }

    /**
     * Generate presigned URL for S3 object.
     */
    private String generatePresignedUrl(String s3Key) {
        GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                .bucket(bucketName)
                .key(s3Key)
                .build();

        GetObjectPresignRequest presignRequest =
                GetObjectPresignRequest.builder()
                        .signatureDuration(Duration.ofMinutes(presignedUrlExpiry))
                        .getObjectRequest(getObjectRequest)
                        .build();

        return s3Presigner.presignGetObject(presignRequest)
                .url()
                .toString();
    }

    /**
     * Invalidate cached URL.
     */
    public void invalidateCache(String movieId) {
        redisTemplate.delete(STREAMING_URL_CACHE_PREFIX + movieId);
        log.info("Cache invalidated for movie: {}", movieId);
    }
}
