package com.notified.contentservice.dto;

import com.notified.contentservice.model.Genre;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class MovieRequest {

    @NotBlank(message = "Title is required")
    private String title;

    private String id;
    private com.notified.contentservice.model.VideoStatus videoStatus;
    private String hlsUrl;
    private String videoKey;

    private String description;

    @NotNull(message = "Genre is required")
    private Genre genre;

    private String director;
    private String cast;
    private int releaseYear;
    private double rating;
    private String thumbnailUrl;
    private int durationMinutes;
}
