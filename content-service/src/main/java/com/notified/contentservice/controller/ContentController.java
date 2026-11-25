package com.notified.contentservice.controller;

import com.notified.contentservice.dto.MovieRequest;
import com.notified.contentservice.dto.MovieResponse;
import com.notified.contentservice.model.Genre;
import com.notified.contentservice.service.ContentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("api/v1/movies")
@Slf4j
@RequiredArgsConstructor
public class ContentController {

    private final ContentService contentService;

    //add new movie to catalog

    @PostMapping
    public ResponseEntity<MovieResponse> addMovie(@Valid @RequestBody MovieRequest movieRequest) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(contentService.addMovie(movieRequest));
    }

    //get all the movies as a list

    @GetMapping
    public ResponseEntity<List<MovieResponse>> getAllMovies() {
        return ResponseEntity.ok(contentService.getAllMovies());
    }

    //get movies by genre
    @GetMapping("/genre/{genre}")
    public ResponseEntity<List<MovieResponse>> getMoviesByGenre(@PathVariable Genre genre) {
        return ResponseEntity.ok(contentService.getMoviesByGenre(genre));
    }

    //get movies by id
    @GetMapping("/{movieId}")
    public ResponseEntity<MovieResponse> getMoviesById(@PathVariable String movieId) {
        return ResponseEntity.ok(contentService.getMoviesById(movieId));
    }

    //search the movies
    @GetMapping("/search")
    public ResponseEntity<List<MovieResponse>> searchMovies(@RequestParam String title) {
        return ResponseEntity.ok(contentService.searchMovies(title));
    }

    //update movie status / HLS URL
    @PutMapping("/{movieId}/status")
    public ResponseEntity<MovieResponse> updateMovieStatus(
            @PathVariable String movieId,
            @RequestParam(required = false) com.notified.contentservice.model.VideoStatus status,
            @RequestParam(required = false) String hlsUrl) {
        log.info("REST request to update status for movie {}: status={}, hlsUrl={}", movieId, status, hlsUrl);
        if (hlsUrl != null && !hlsUrl.isEmpty()) {
            contentService.updateHlsUrl(movieId, hlsUrl);
        } else if (status != null) {
            contentService.updateVideoStatus(movieId, status);
        }
        return ResponseEntity.ok(contentService.getMoviesById(movieId));
    }

    //delete movie by id
    @DeleteMapping("/{movieId}")
    public ResponseEntity<Void> deleteMovie(@PathVariable String movieId) {
        log.info("REST request to delete movie: {}", movieId);
        contentService.deleteMovie(movieId);
        return ResponseEntity.noContent().build();
    }
}
















