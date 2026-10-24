package com.notified.videoservice.controller;

import com.notified.videoservice.service.VideoService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping
@Slf4j
@RequiredArgsConstructor
public class VideoController {

    private final VideoService videoService;

    /**
     * upload video file for a movie
     * its accepts multipart file upload
     *
     * POST /api/v1/video/upload/{movieId}
     */


    public ResponseEntity<String> uploadVideo(@PathVariable String movieId, @RequestParam("file")MultipartFile file) {
        log.info("Video upload request for movie: {} file size: {}MB", movieId, file.getSize()). (1024*1024);

        if(file.isEmpty()) {
            return ResponseEntity.badRequest().body("File is empty");
        }

        String videoKey = videoService
    }
}

















