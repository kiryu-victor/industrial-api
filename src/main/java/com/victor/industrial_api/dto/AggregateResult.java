package com.victor.industrial_api.dto;

public record AggregateResult (
    String tag,
    String start,
    String end,
    Long count,
    Double avg,
    Double min,
    Double max
) {}
