package com.victor.industrial_api.dto;

import java.time.Instant;

public record TimeBucketResult(
        Instant bucket,
        Double avg,
        Double min,
        Double max,
        Long count
) {
}
