package com.notified.encodingservice.service;

import com.notified.encodingservice.event.VideoEncodedEvent;
import com.notified.encodingservice.event.VideoUploadedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Service
@RequiredArgsConstructor
@Slf4j
public class EncodingService {

    private final S3Client s3Client;
    private final KafkaTemplate<String, VideoEncodedEvent> kafkaTemplate;

    @Value("${aws.s3.bucket-name}")
    private String bucketName;

    @Value("${ffmpeg.path:ffmpeg}")
    private String ffmpegPath;

    @Value("${encoding.temp-dir:/tmp/encoding}")
    private String tempDir;

    @Value("${content.service.url:https://notified-content-service.onrender.com}")
    private String contentServiceUrl;

    private static final String VIDEO_ENCODED_TOPIC = "video.encoded";

    // Telemetry and status tracking for observability
    public static volatile String lastEncodingStage = "Idle";
    public static volatile String lastEncodingError = "None";
    public static volatile String lastProcessedMovie = "None";

    // Track in-progress jobs to avoid running redundant duplicate transcode processes
    private final Set<String> activeJobs = ConcurrentHashMap.newKeySet();

    // Video qualities to encode: resolution, bitrate, height
    private static final List<int[]> VIDEO_QUALITIES = Arrays.asList(
            new int[]{1920, 4000, 1080},  // 1080p — 4000k bitrate
            new int[]{1280, 2200, 720},   // 720p  — 2200k bitrate
            new int[]{854,  1000, 480},   // 480p  — 1000k bitrate
            new int[]{640,  600,  360}    // 360p  — 600k bitrate
    );

    /**
     * Main encoding pipeline.
     */
    public void encodeVideo(VideoUploadedEvent event) {
        String movieId = event.getMovieId();
        lastProcessedMovie = movieId;
        lastEncodingStage = "Starting pipeline";
        log.info("Starting encoding pipeline request for movie: {}", movieId);

        // Deduplicate simultaneous requests
        if (!activeJobs.add(movieId)) {
            log.info("Encoding job already running for movie: {}, skipping duplicate trigger", movieId);
            return;
        }

        String encodedPrefix = "encoded/" + movieId + "/";
        String masterPlaylistKey = encodedPrefix + "master.m3u8";

        // Fast-path: Check if already encoded in S3
        try {
            lastEncodingStage = "Checking S3 cache";
            s3Client.headObject(HeadObjectRequest.builder()
                    .bucket(bucketName)
                    .key(masterPlaylistKey)
                    .build());
            log.info("Movie {} is already encoded in S3! Updating Content Service directly.", movieId);
            notifyContentService(movieId, masterPlaylistKey);
            lastEncodingStage = "Ready (Cached)";
            lastEncodingError = "None";
            activeJobs.remove(movieId);
            return;
        } catch (Exception notFound) {
            // Needs transcode
        }

        String jobDir = tempDir + "/" + movieId;

        try {
            // Create temp directories
            lastEncodingStage = "Creating directories";
            Files.createDirectories(Paths.get(jobDir));
            Files.createDirectories(Paths.get(jobDir + "/encoded"));

            // Step 1: Download raw video from S3
            lastEncodingStage = "Downloading raw video from S3";
            String localVideoPath = jobDir + "/raw_video.mp4";
            downloadFromS3(event.getVideoKey(), localVideoPath);
            log.info("Raw video downloaded to: {}", localVideoPath);

            // Step 2 & 3: Encode to multiple qualities + generate HLS
            for (int[] quality : VIDEO_QUALITIES) {
                int width = quality[0];
                int bitrate = quality[1];
                int height = quality[2];

                lastEncodingStage = "Encoding " + height + "p HLS";
                String qualityDir = jobDir + "/encoded/" + height + "p";
                Files.createDirectories(Paths.get(qualityDir));

                encodeToHLS(localVideoPath, qualityDir, width, height, bitrate, movieId);
                log.info("Encoded {}p successfully for movie: {}", height, movieId);
            }

            // Step 4: Generate master playlist
            lastEncodingStage = "Generating master playlist";
            String masterPlaylistPath = jobDir + "/encoded/master.m3u8";
            generateMasterPlaylist(masterPlaylistPath);
            log.info("Master playlist generated for movie: {}", movieId);

            // Step 5: Upload all encoded files to S3
            lastEncodingStage = "Uploading HLS files to S3";
            uploadEncodedFilesToS3(jobDir + "/encoded", encodedPrefix);
            log.info("All encoded files uploaded to S3 for movie: {}", movieId);

            // Step 6: Notify Content Service directly (guaranteed state update)
            lastEncodingStage = "Notifying Content Service";
            notifyContentService(movieId, masterPlaylistKey);

            lastEncodingStage = "Ready";
            lastEncodingError = "None";

            // Step 7: Publish VideoEncodedEvent to Kafka (event-driven broadcast)
            try {
                String hlsUrl = "https://" + bucketName + ".s3.amazonaws.com/" + masterPlaylistKey;
                VideoEncodedEvent encodedEvent = new VideoEncodedEvent(
                        movieId,
                        hlsUrl,
                        masterPlaylistKey,
                        true,
                        null
                );
                kafkaTemplate.send(VIDEO_ENCODED_TOPIC, movieId, encodedEvent);
                log.info("VideoEncodedEvent published to Kafka for movie: {}", movieId);
            } catch (Exception ke) {
                log.warn("Kafka event publish skipped/failed for movie {}: {}", movieId, ke.getMessage());
            }

        } catch (Exception e) {
            lastEncodingError = e.getClass().getName() + ": " + e.getMessage();
            log.error("Encoding failed for movie: {} at stage: {} — {}", movieId, lastEncodingStage, e.getMessage(), e);

            try {
                VideoEncodedEvent failureEvent = new VideoEncodedEvent(
                        movieId,
                        null,
                        null,
                        false,
                        e.getMessage()
                );
                kafkaTemplate.send(VIDEO_ENCODED_TOPIC, movieId, failureEvent);
            } catch (Exception ignore) {}

        } finally {
            activeJobs.remove(movieId);
            cleanupTempFiles(jobDir);
        }
    }

    private void notifyContentService(String movieId, String masterPlaylistKey) {
        try {
            String encodedKey = java.net.URLEncoder.encode(masterPlaylistKey, StandardCharsets.UTF_8);
            String url = contentServiceUrl + "/api/v1/movies/" + movieId + "/status?status=READY&hlsUrl=" + encodedKey;
            java.net.http.HttpClient client = java.net.http.HttpClient.newHttpClient();
            java.net.http.HttpRequest request = java.net.http.HttpRequest.newBuilder()
                    .uri(java.net.URI.create(url))
                    .PUT(java.net.http.HttpRequest.BodyPublishers.noBody())
                    .timeout(java.time.Duration.ofSeconds(10))
                    .build();
            client.sendAsync(request, java.net.http.HttpResponse.BodyHandlers.discarding());
            log.info("Dispatched status update to Content Service for movie {}: READY", movieId);
        } catch (Exception e) {
            log.warn("Could not notify Content Service directly: {}", e.getMessage());
        }
    }

    /**
     * Download file from S3 to local path with resilient fallback lookup.
     */
    private void downloadFromS3(String s3Key, String localPath) {
        String actualKey = s3Key;
        try {
            if (s3Key.endsWith("/")) {
                actualKey = findFirstKeyWithPrefix(s3Key);
            }
            GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                    .bucket(bucketName)
                    .key(actualKey)
                    .build();

            s3Client.getObject(getObjectRequest, Paths.get(localPath));
        } catch (Exception ex) {
            log.warn("Direct S3 download failed for key {}, attempting prefix lookup: {}", actualKey, ex.getMessage());
            String prefix = s3Key.contains("/") ? s3Key.substring(0, s3Key.lastIndexOf("/") + 1) : s3Key;
            String fallbackKey = findFirstKeyWithPrefix(prefix);
            if (fallbackKey != null && !fallbackKey.equals(actualKey)) {
                log.info("Found fallback S3 key: {}", fallbackKey);
                GetObjectRequest fallbackReq = GetObjectRequest.builder()
                        .bucket(bucketName)
                        .key(fallbackKey)
                        .build();
                s3Client.getObject(fallbackReq, Paths.get(localPath));
            } else {
                throw new RuntimeException("Could not find or download raw video from S3 for key: " + s3Key, ex);
            }
        }
    }

    private String findFirstKeyWithPrefix(String prefix) {
        for (int attempt = 0; attempt < 3; attempt++) {
            var listRes = s3Client.listObjectsV2(software.amazon.awssdk.services.s3.model.ListObjectsV2Request.builder()
                    .bucket(bucketName)
                    .prefix(prefix)
                    .maxKeys(10)
                    .build());
            for (var obj : listRes.contents()) {
                if (!obj.key().endsWith("/")) {
                    return obj.key();
                }
            }
            try {
                Thread.sleep(1200);
            } catch (InterruptedException ignored) {}
        }
        return prefix;
    }

    /**
     * Encode video to HLS format using FFmpeg with ultrafast/veryfast presets
     * and full stream draining to prevent pipe deadlock.
     */
    private void encodeToHLS(String inputPath, String outputDir,
                             int width, int height, int bitrate, String movieId) throws IOException, InterruptedException {

        String playlistPath = outputDir + "/playlist.m3u8";
        String segmentPattern = outputDir + "/segment_%03d.ts";

        List<String> command = Arrays.asList(
                ffmpegPath,
                "-y",
                "-i", inputPath,
                "-vf", "scale=" + width + ":" + height + ",format=yuv420p",
                "-c:v", "libx264",
                "-preset", "ultrafast",
                "-tune", "zerolatency",
                "-threads", "2",
                "-sn",
                "-b:v", bitrate + "k",
                "-c:a", "aac",
                "-b:a", "128k",
                "-hls_time", "6",
                "-hls_list_size", "0",
                "-hls_segment_filename", segmentPattern,
                "-f", "hls",
                playlistPath
        );

        ProcessBuilder processBuilder = new ProcessBuilder(command);
        processBuilder.redirectErrorStream(true);
        Process process = processBuilder.start();

        // Read all output to prevent OS pipe buffer deadlock
        String ffmpegOutput;
        try (InputStream is = process.getInputStream()) {
            ffmpegOutput = new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }

        int exitCode = process.waitFor();
        if (exitCode != 0) {
            log.error("FFmpeg failed for movie {} with exit code {}. Log: {}", movieId, exitCode, ffmpegOutput);
            throw new RuntimeException("FFmpeg failed (exit code " + exitCode + "): " + ffmpegOutput);
        }
    }

    /**
     * Generate master HLS playlist referencing all quality playlists.
     */
    private void generateMasterPlaylist(String masterPlaylistPath) throws IOException {
        StringBuilder master = new StringBuilder();
        master.append("#EXTM3U\n");
        master.append("#EXT-X-VERSION:3\n\n");

        int[][] qualities = {{5000, 1920, 1080}, {2800, 1280, 720},
                {1400, 854, 480}, {800, 640, 360}};

        for (int[] q : qualities) {
            int bitrate = q[0];
            int width = q[1];
            int height = q[2];

            master.append("#EXT-X-STREAM-INF:BANDWIDTH=")
                    .append(bitrate * 1000)
                    .append(",RESOLUTION=").append(width).append("x").append(height)
                    .append(",CODECS=\"avc1.42e01e,mp4a.40.2\"\n");
            master.append(height).append("p/playlist.m3u8\n\n");
        }

        Files.writeString(Paths.get(masterPlaylistPath), master.toString());
    }

    /**
     * Upload all encoded files from local directory to S3 concurrently in parallel.
     */
    private void uploadEncodedFilesToS3(String localDir, String s3Prefix) throws IOException {
        File directory = new File(localDir);
        List<File> allFiles = new ArrayList<>();
        collectFiles(directory, allFiles);

        ExecutorService uploadExecutor = Executors.newFixedThreadPool(5);
        try {
            List<CompletableFuture<Void>> futures = new ArrayList<>();
            for (File file : allFiles) {
                String relativePath = file.getAbsolutePath()
                        .substring(localDir.length() + 1)
                        .replace("\\", "/");

                String s3Key = s3Prefix + relativePath;

                String contentType = file.getName().endsWith(".m3u8")
                        ? "application/x-mpegURL"
                        : "video/MP2T";

                futures.add(CompletableFuture.runAsync(() -> {
                    PutObjectRequest putRequest = PutObjectRequest.builder()
                            .bucket(bucketName)
                            .key(s3Key)
                            .contentType(contentType)
                            .build();

                    s3Client.putObject(putRequest, RequestBody.fromFile(file));
                    log.debug("Uploaded: {}", s3Key);
                }, uploadExecutor));
            }
            CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
        } finally {
            uploadExecutor.shutdown();
        }
    }

    private void collectFiles(File dir, List<File> result) {
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        for (File file : files) {
            if (file.isDirectory()) {
                collectFiles(file, result);
            } else {
                result.add(file);
            }
        }
    }

    /**
     * Clean up temp files after encoding.
     */
    private void cleanupTempFiles(String jobDir) {
        try {
            Path dirPath = Paths.get(jobDir);
            if (Files.exists(dirPath)) {
                Files.walk(dirPath)
                        .sorted(java.util.Comparator.reverseOrder())
                        .map(Path::toFile)
                        .forEach(File::delete);
                log.info("Temp files cleaned up for job: {}", jobDir);
            }
        } catch (IOException e) {
            log.warn("Failed to cleanup temp files: {}", e.getMessage());
        }
    }
}
