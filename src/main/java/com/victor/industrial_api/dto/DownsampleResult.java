package com.victor.industrial_api.dto;

import com.victor.industrial_api.model.Quality;

import java.time.Instant;

public record DownsampleResult(
        Instant timestamp,
        Double value,
        Quality quality,
        String method,
        int targetPoints,
        int actualPoints
) {
}
