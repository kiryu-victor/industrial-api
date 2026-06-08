package com.victor.industrial_api.service;

import com.victor.industrial_api.dto.AggregateResult;
import com.victor.industrial_api.dto.DataPointRequest;
import com.victor.industrial_api.dto.DownsampleResult;
import com.victor.industrial_api.dto.TimeBucketResult;
import com.victor.industrial_api.entity.HistoricalPointEntity;
import com.victor.industrial_api.exception.TagNotFoundException;
import com.victor.industrial_api.model.HistoricalPoint;
import com.victor.industrial_api.model.Quality;
import com.victor.industrial_api.repository.HistoricalPointRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

// --- BUSINESS LOGIC: processing data ---
// Single Responsibility Principle: takes the business logic away from CONTROLLERS
// Reusable: can be called from controllers, scheduled jobs...
// Testable: can test business logic without HTTP
@Service("ths")
public class TagHistoryService {
    // State-less: no variable on the service
    // The lists are generated on demand
    // One place to handle all the possible cases for the query parameters



    // ----- TAG CONFIG -----
    public record TagConfig(float baseValue, float range, int intervalSeconds) {}


    public TagConfig getTagConfig(String tagName) {
        return switch (tagName) {
            case "flow" -> new TagConfig(100.0f, 50.0f, 10);
            case "humidity" -> new TagConfig(40.0f, 30.0f, 90);
            case "pressure" -> new TagConfig(20.0f, 20.0f, 20);
            case "temperature" -> new TagConfig(0.0f, 10.0f, 10);
            case "voltage" -> new TagConfig(220.0f, 20.0f, 45);
            default -> throw new TagNotFoundException(tagName);
        };
    }



    // --- REPOSITORIES ---
    private final HistoricalPointRepository repository;


    // Constructor injection
    public TagHistoryService(HistoricalPointRepository repository) {
        this.repository = repository;
    }


    // Conversion methods
    private HistoricalPoint toRecord(HistoricalPointEntity entity) {
        return new HistoricalPoint(
                entity.getTimeStamp(),
                entity.getDataValue(),
                entity.getQuality()
        );
    }

    private List<HistoricalPoint> toRecordList(List<HistoricalPointEntity> entities) {
        return entities.stream().map(this::toRecord).toList();
    }



    // Other methods
    // READ
    public HistoricalPoint getLatestData(String tagName) {
        getTagConfig(tagName);

        HistoricalPointEntity entity = repository.findFirstByTagNameOrderByTimeStampDesc(tagName);

        if (entity == null) {
            throw new TagNotFoundException(tagName + " (no data available)");
        }

        return toRecord(entity);
    }


    public List<HistoricalPoint> getHistoricalData(
            String tagName, int points, int page,
            String start, String end, Quality quality) {
        // Validation
        if (tagName == null || tagName.isEmpty()) {
            throw new IllegalArgumentException("Tag name cannot be null or empty");
        }
        if (points < 1 || points > 1000) {
            throw new IllegalArgumentException("Points must be between 1 and 1000");
        }

        // Validate tag exists
        getTagConfig(tagName);

        // Parse timestamps
        Instant startTime = (start != null)
                ? Instant.parse(start)
                : Instant.now().minus(10, ChronoUnit.HOURS);
        Instant endTime = (end != null)
                ? Instant.parse(end)
                : Instant.now();

        // Validate time
        if (startTime.isAfter(endTime)) {
            throw new IllegalArgumentException("Starting time cannot be after end time");
        }

        // Query DB
        /*
        List<HistoricalPointEntity> entities = repository.findByTagNameAndTimeStampBetween(tagName, startTime, endTime);

        // Filter by quality
        if (quality != null) {
            entities = entities.stream()
                    .filter(e -> e.getQuality() == quality)
                    .toList();
        }

        // Limit to request points
        if (entities.size() > points) {
            entities = entities.subList(0, points);
        }

        return toRecordList(entities);
        */

        // Query DB with pagination instead
        Pageable pageable = PageRequest.of(page, points, Sort.by("timeStamp").descending());

        Page<HistoricalPointEntity> entityPage = repository.findByTagNameAndTimeStampBetween(
                tagName, startTime, endTime, pageable
        );

        List<HistoricalPointEntity> entities = entityPage.getContent();

        if (quality != null) {
            entities = entities.stream()
                    .filter(e -> e.getQuality() == quality)
                    .toList();
        }

        return toRecordList(entities);
    }


    // CREATE
    @Transactional
    public HistoricalPoint writeDataPoint(String tagName, float value, Quality quality) {
        // Validate tag exists
        getTagConfig(tagName);

        // Create entity
        HistoricalPointEntity entity = new HistoricalPointEntity(
                tagName,
                Instant.now(),
                value,
                quality
        );

        // Save to database
        HistoricalPointEntity saved = repository.save(entity);

        // Return as API response format
        return toRecord(saved);
    }

    public List<HistoricalPoint> writeBatch(List<DataPointRequest> requests) {
        List<HistoricalPointEntity> entities = new ArrayList<>();
        Instant timestamp = Instant.now();

        for (DataPointRequest request: requests) {
            getTagConfig(request.tag());

            HistoricalPointEntity entity = new HistoricalPointEntity(
                    request.tag(),
                    timestamp,
                    request.value(),
                    request.quality()
            );

            entities.add(entity);
        }

        List<HistoricalPointEntity> saved = repository.saveAll(entities);

        return toRecordList(saved);
    }


    // --- AGGREGATION ---
    public AggregateResult getAggregates(String tagName, String start, String end) {
        // Validate tag
        getTagConfig(tagName);

        Instant startTime = (start != null)
                ? Instant.parse(start)
                : Instant.now().minus(10, ChronoUnit.HOURS);
        Instant endTime = (end != null)
                ? Instant.parse(end)
                : Instant.now();

        if (startTime.isAfter(endTime)) {
            throw new IllegalArgumentException("Start time cannot be after end time.");
        }

        Double avg = repository.avgByTagAndTimeRange(tagName, startTime, endTime);
        Double min = repository.minByTagAndTimeRange(tagName, startTime, endTime);
        Double max = repository.maxByTagAndTimeRange(tagName, startTime, endTime);
        Long count = repository.countByTag(tagName);

        return new AggregateResult(
                tagName,
                startTime.toString(),
                endTime.toString(),
                count,
                avg,
                min,
                max
        );
    }


    // --- TIME BUCKETS ---
    /*
    public List<TimeBucketResult> getTimeBucket(String tagName, String bucketSize, String start, String end) {
        // Validate tag
        getTagConfig(tagName);

        // Validate bucket size
        List<String> validBuckets = List.of("minute", "hour", "day", "week", "month");
        if (!validBuckets.contains(bucketSize)) {
            throw new IllegalArgumentException("Invalid bucket size. Valid values: " + validBuckets);
        }

        Instant startTime = (start != null)
                ? Instant.parse(start)
                : Instant.now().minus(2, ChronoUnit.HOURS);
        Instant endTime = (end != null)
                ? Instant.parse(end)
                : Instant.now();

        if (startTime.isAfter(endTime)) {
            throw new IllegalArgumentException("Start time cannot be after end time");
        }

        List<Object[]> rows = repository.findTimeBuckets(tagName, bucketSize, startTime, endTime);

        return rows.stream()
                .map(row -> new TimeBucketResult(
                        ((java.sql.Timestamp) row[0]).toInstant(),
                        (Double) row[1],
                        (Double) row[2],
                        (Double) row[3],
                        (Long) row[4]
                ))
                .toList();
    }

     */

    public List<TimeBucketResult> getTimeBucket(String tagName, String bucketSize, String start, String end) {
        // Validate tag
        getTagConfig(tagName);

        // Validate bucket size
        List<String> validBuckets = List.of("minute", "hour", "day", "week", "month");
        if (!validBuckets.contains(bucketSize)) {
            throw new IllegalArgumentException("Invalid bucket size. Valid values: " + validBuckets);
        }

        Instant startTime = (start != null)
                ? Instant.parse(start)
                : Instant.now().minus(2, ChronoUnit.HOURS);
        Instant endTime = (end != null)
                ? Instant.parse(end)
                : Instant.now();

        if (startTime.isAfter(endTime)) {
            throw new IllegalArgumentException("Start time cannot be after end time");
        }

        List<Object[]> rows = repository.findTimeBuckets(tagName, bucketSize, startTime, endTime);

        return rows.stream()
                .map(row -> new TimeBucketResult(
                        toInstant(row[0]),
                        toDouble(row[1]),
                        toDouble(row[2]),
                        toDouble(row[3]),
                        toLong(row[4])
                ))
                .toList();
    }


    // --- DOWNSAMPLE
    public List<DownsampleResult> downsample(
            String tagName, int targetPoints, String method, String start, String end) {
        // Validate tag
        getTagConfig(tagName);

        // Validate method
        if (!List.of("nth", "bucket").contains(method)) {
            throw new IllegalArgumentException("Invalid method. Valid values: nth, bucket");
        }

        if (targetPoints < 1 || targetPoints > 1000) {
            throw new IllegalArgumentException("targetPoints must be between 1 and 1000");
        }

        Instant startTime = (start != null)
                ? Instant.parse(start)
                : Instant.now().minus(7, ChronoUnit.DAYS);

        Instant endTime = (end != null)
                ? Instant.parse(end)
                : Instant.now();

        if (startTime.isAfter(endTime)) {
            throw new IllegalArgumentException("Start time cannot be after end time");
        }

        if (method.equals("nth")) {
            return downsampleNth(tagName, targetPoints, startTime, endTime);
        } else {
            return downsampleBucket(tagName, targetPoints, startTime, endTime);
        }
    }


    private List<DownsampleResult> downsampleNth(
            String tagName, int targetPoints, Instant startTime, Instant endTime) {
        // Calculate total points in range
        long totalPoints = repository.countByTagAndTimeRange(tagName, startTime, endTime);

        // Calculate N
        int nth = (int) Math.max(1, totalPoints / targetPoints);

        List<HistoricalPointEntity> entities = repository.findEveryNthPoint(
                tagName, startTime, endTime, nth, targetPoints
        );

        return entities.stream()
                .map(e -> new DownsampleResult(
                        e.getTimeStamp(),
                        (double) e.getDataValue(),
                        e.getQuality(),
                        "nth",
                        targetPoints,
                        entities.size()
                ))
                .toList();
    }


    private List<DownsampleResult> downsampleBucket(
            String tagName, int targetPoints,
            Instant startTime, Instant endTime) {

        // Calculate bucket size based on time range and target points
        long totalSeconds = ChronoUnit.SECONDS.between(startTime, endTime);
        long secondsPerBucket = Math.max(1, totalSeconds / targetPoints);

        // Choose DATE_TRUNC interval based on bucket size
        String bucketSize;
        if (secondsPerBucket < 120) {
            bucketSize = "minute";
        } else if (secondsPerBucket < 7200) {
            bucketSize = "hour";
        } else if (secondsPerBucket < 172800) {
            bucketSize = "day";
        } else {
            bucketSize = "week";
        }

        List<Object[]> rows = repository.findTimeBuckets(
                tagName, bucketSize, startTime, endTime);

        // Limit to targetPoints
        List<Object[]> limited = rows.size() > targetPoints
                ? rows.subList(0, targetPoints)
                : rows;

        return limited.stream()
                .map(row -> new DownsampleResult(
                        toInstant(row[0]),
                        toDouble(row[1]),  // avg value
                        Quality.GOOD,      // bucket averages don't have a single quality
                        "bucket",
                        targetPoints,
                        limited.size()
                ))
                .toList();
    }


    // --- RAW ROW CONVERSION HELPERS ---
    private Instant toInstant(Object value) {
        if (value instanceof java.time.Instant i)      // ← add this first
            return i;
        if (value instanceof java.sql.Timestamp ts)
            return ts.toInstant();
        if (value instanceof java.time.OffsetDateTime odt)
            return odt.toInstant();
        if (value instanceof java.time.LocalDateTime ldt)
            return ldt.toInstant(java.time.ZoneOffset.UTC);
        throw new IllegalStateException(
                "Unexpected timestamp type: " + value.getClass().getName());
    }

    private Double toDouble(Object value) {
        if (value == null) return null;
        if (value instanceof Double d) return d;
        if (value instanceof java.math.BigDecimal bd) return bd.doubleValue();
        if (value instanceof Float f) return f.doubleValue();
        return ((Number) value).doubleValue();
    }

    private Long toLong(Object value) {
        if (value == null) return null;
        if (value instanceof Long l) return l;
        if (value instanceof java.math.BigDecimal bd) return bd.longValue();
        if (value instanceof Integer i) return i.longValue();
        return ((Number) value).longValue();
    }
}