package com.notified.contentservice.service;

import com.notified.contentservice.dto.MovieRequest;
import com.notified.contentservice.dto.MovieResponse;
import com.notified.contentservice.model.Genre;
import com.notified.contentservice.model.Movie;
import com.notified.contentservice.model.VideoStatus;
import com.notified.contentservice.repository.MovieRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class ContentService {

    private final MovieRepository movieRepository;

    public MovieResponse addMovie(MovieRequest request) {
        log.info("Adding new movie: {}", request.getTitle());

        Movie movie = new Movie();
        if (request.getId() != null && !request.getId().isEmpty()) {
            movie.setId(request.getId());
        }
        movie.setTitle(request.getTitle());
        movie.setDescription(request.getDescription());
        movie.setGenre(request.getGenre());
        movie.setDirector(request.getDirector());
        movie.setCast(request.getCast());
        movie.setReleaseYear(request.getReleaseYear());
        movie.setRating(request.getRating());
        movie.setThumbnailUrl(request.getThumbnailUrl());
        movie.setDurationMinutes(request.getDurationMinutes());
        movie.setVideoKey(request.getVideoKey());
        movie.setHlsUrl(request.getHlsUrl());
        movie.setVideoStatus(request.getVideoStatus() != null ? request.getVideoStatus() : (request.getHlsUrl() != null ? VideoStatus.READY : VideoStatus.PENDING));

        Movie savedMovie = movieRepository.save(movie);
        log.info("Movie added with ID: {}", savedMovie.getId());

        return mapToResponse(savedMovie);
    }

    private MovieResponse mapToResponse(Movie movie) {
        MovieResponse response = new MovieResponse();

        response.setId(movie.getId());
        response.setTitle(movie.getTitle());
        response.setDescription(movie.getDescription());
        response.setGenre(movie.getGenre());
        response.setDirector(movie.getDirector());
        response.setCast(movie.getCast());
        response.setReleaseYear(movie.getReleaseYear());
        response.setRating(movie.getRating());
        response.setThumbnailUrl(movie.getThumbnailUrl());
        response.setDurationMinutes(movie.getDurationMinutes());
        response.setVideoKey(movie.getVideoKey());
        VideoStatus status = movie.getVideoStatus();
        if (movie.getHlsUrl() != null && !movie.getHlsUrl().isEmpty()) {
            status = VideoStatus.READY;
        }
        response.setVideoStatus(status);
        response.setHlsUrl(movie.getHlsUrl());
        response.setCreatedAt(movie.getCreatedAt());

        return response;
    }

    //get all the movies
    public List<MovieResponse> getAllMovies() {
        return movieRepository.findAll().stream().map(this::mapToResponse).collect(Collectors.toList());
    }


    //get movie by ID

    public MovieResponse getMoviesById(String movieId) {
        Movie movie = movieRepository.findById(movieId)
                .orElseThrow(() -> new RuntimeException("Movie not found: "+ movieId));

        return mapToResponse(movie);
    }

    // get movie by genre

    public List<MovieResponse> getMoviesByGenre(Genre genre) {
        return movieRepository.findByGenre(genre)
                .stream().map(this::mapToResponse).collect(Collectors.toList());
    }

    //search movies

    public List<MovieResponse> searchMovies(String title) {
        return movieRepository.findByTitleContainingIgnoreCase(title)
                .stream().map(this::mapToResponse).collect(Collectors.toList());
    }

    public void updateVideoKey(String movieId, String videoKey) {
        log.info("Updating video key for movie: {}", movieId);
        Movie movie = movieRepository.findById(movieId).
                orElseThrow(() -> new RuntimeException("Movie not found: " + movieId));

        movie.setVideoKey(videoKey);
        if (movie.getVideoStatus() != VideoStatus.READY) {
            movie.setVideoStatus(VideoStatus.UPLOADED);
        }
        movieRepository.save(movie);
    }

    public void updateHlsUrl(String movieId, String hlsUrl) {
        log.info("Updating HLS URL for movieL: {}", movieId);
        Movie movie = movieRepository.findById(movieId)
                .orElseThrow(() -> new RuntimeException("Movie not found: "+ movieId));

        movie.setHlsUrl(hlsUrl);
        movie.setVideoStatus(VideoStatus.READY);
        movieRepository.save(movie);

        log.info("Movie {} is now ready for streaming ", movieId);
    }


    public void updateVideoStatus(String movieId, VideoStatus status){
        Movie movie = movieRepository.findById(movieId)
                .orElseThrow(() -> new RuntimeException("Movie not Found: "+ movieId));
        movie.setVideoStatus(status);
        movieRepository.save(movie);
    }

    public void deleteMovie(String movieId) {
        log.info("Deleting movie with ID: {}", movieId);
        Movie movie = movieRepository.findById(movieId)
                .orElseThrow(() -> new RuntimeException("Movie not found: " + movieId));
        movieRepository.delete(movie);
        log.info("Movie {} deleted successfully", movieId);
    }
}
























