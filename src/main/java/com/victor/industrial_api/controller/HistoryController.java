package com.victor.industrial_api.controller;

import com.victor.industrial_api.dto.AggregateResult;
import com.victor.industrial_api.dto.DataPointRequest;
import com.victor.industrial_api.dto.DownsampleResult;
import com.victor.industrial_api.dto.TimeBucketResult;
import com.victor.industrial_api.model.HistoricalPoint;
import com.victor.industrial_api.model.Quality;
import com.victor.industrial_api.service.TagHistoryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class HistoryController {
    @Autowired TagHistoryService tagHistoryController;

    // --- READ ---
    @GetMapping("/api/tags/history")
    public List<HistoricalPoint> history(
            @RequestParam String tag,
            @RequestParam(defaultValue = "10") int points,
            @RequestParam(required = false) String start,
            @RequestParam(required = false) String end,
            @RequestParam(required = false) Quality quality,
            @RequestParam(defaultValue = "0") int page
            ) {
        return tagHistoryController.getHistoricalData(tag, points, page, start, end, quality);
    }

    @GetMapping("/api/tags/latest")
    // Se pide el tag como parámetro en el endpoint
    // Hay que meterlo como "/api/tags/latest?tag=temperature"
    public HistoricalPoint latest(@RequestParam String tag) {
        return tagHistoryController.getLatestData(tag);
    }

    @GetMapping("/api/tags/aggregate")
    public AggregateResult aggregate(
            @RequestParam String tag,
            @RequestParam(required = false) String start,
            @RequestParam(required = false) String end) {
        return tagHistoryController.getAggregates(tag, start, end);
    }

    @GetMapping("/api/tags/downsample")
    public List<DownsampleResult> downsample (
            @RequestParam String tag,
            @RequestParam(defaultValue = "100") int targetPoints,
            @RequestParam(defaultValue = "bucket") String method,
            @RequestParam(required = false) String start,
            @RequestParam(required = false) String end) {
        return tagHistoryController.downsample(tag, targetPoints, method, start, end);
    }

    @GetMapping("/api/tags/buckets")
    public List<TimeBucketResult> timeBuckets(
            @RequestParam String tag,
            @RequestParam(defaultValue = "hour") String bucketSize,
            @RequestParam(required = false) String start,
            @RequestParam(required = false) String end) {
        return tagHistoryController.getTimeBucket(tag, bucketSize, start, end);
    }

    // --- CREATE ---
    @PostMapping("/api/tags/data")
    public HistoricalPoint writeData(@RequestBody DataPointRequest request) {
        return tagHistoryController.writeDataPoint(
                request.tag(),
                request.value(),
                request.quality()
        );
    }

    @PostMapping("/api/tags/batch")
    public List<HistoricalPoint> writeBatch(@RequestBody List<DataPointRequest> requests) {
        return tagHistoryController.writeBatch(requests);
    }
}