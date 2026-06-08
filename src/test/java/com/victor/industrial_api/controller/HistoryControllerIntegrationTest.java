package com.victor.industrial_api.controller;

import com.victor.industrial_api.entity.HistoricalPointEntity;
import com.victor.industrial_api.model.Quality;
import com.victor.industrial_api.repository.HistoricalPointRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.ExceptionHandler;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class HistoryControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private HistoricalPointRepository repository;

    @BeforeEach
    void setUp() {
        repository.deleteAll();
    }

    @Test
    void getHistory_validTag_returns200() throws Exception {
        mockMvc.perform(get("/api/tags/history")
                        .param("tag", "temperature"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/json"));
    }

    @Test
    void getHistory_invalidTag_returns404() throws Exception {
        mockMvc.perform(get("/api/tags/history")
                        .param("tag", "invalid_tag"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Tag not found: invalid_tag"));
    }

    @Test
    void getHistory_pointsTooHigh_returns400() throws Exception {
        mockMvc.perform(get("/api/tags/history")
                        .param("tag", "temperature")
                        .param("points", "9999"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getHistory_startAfterEnd_returns400() throws Exception {
        mockMvc.perform(get("/api/tags/history")
                        .param("tag", "temperature")
                        .param("start", "2026-05-21T12:00:00Z")
                        .param("end",   "2026-05-21T10:00:00Z"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getHistory_withSeededData_returnsCorrectCount() throws Exception {
        insertPoints("temperature", 5);

        mockMvc.perform(get("/api/tags/history")
                        .param("tag", "temperature")
                        .param("points", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(5)));
    }

    @Test
    void getHistory_qualityFilter_returnsOnlyMatchingPoints() throws Exception {
        insertPointWithQuality("temperature", Quality.GOOD);
        insertPointWithQuality("temperature", Quality.GOOD);
        insertPointWithQuality("temperature", Quality.BAD);

        mockMvc.perform(get("/api/tags/history")
                        .param("tag", "temperature")
                        .param("quality", "GOOD"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    void getLatest_withData_returnsOnePoint() throws Exception {
        insertPoints("pressure", 3);

        mockMvc.perform(get("/api/tags/latest")
                        .param("tag", "pressure"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value").exists())
                .andExpect(jsonPath("$.quality").exists())
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void getLatest_noData_returns404() throws Exception {
        mockMvc.perform(get("/api/tags/latest")
                        .param("tag", "temperature"))
                .andExpect(status().isNotFound());
    }

    @Test
    void writeData_validRequest_returns200AndPersists() throws Exception {
        mockMvc.perform(post("/api/tags/data")
                        .contentType("application/json")
                        .content("{\"tag\":\"temperature\",\"value\":25.5,\"quality\":\"GOOD\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value").value(25.5))
                .andExpect(jsonPath("$.quality").value("GOOD"));

        // Verify it actually persisted
        long count = repository.count();
        assertEquals(1, count);
    }

    @Test
    void writeBatch_withInvalidTag_returns404AndRollsBack() throws Exception {
        mockMvc.perform(post("/api/tags/batch")
                        .contentType("application/json")
                        .content("""
                    [
                      {"tag":"temperature","value":23.5,"quality":"GOOD"},
                      {"tag":"invalid_tag","value":100.0,"quality":"GOOD"},
                      {"tag":"pressure","value":101.3,"quality":"GOOD"}
                    ]
                """))
                .andExpect(status().isNotFound());

        // Verify rollback: nothing was saved
        assertEquals(0, repository.count());
    }

    @Test
    void writeBatch_allValidTags_persistsAllPoints() throws Exception {
        mockMvc.perform(post("/api/tags/batch")
                        .contentType("application/json")
                        .content("""
                        [
                          {"tag":"temperature","value":23.5,"quality":"GOOD"},
                          {"tag":"humidity","value":100.0,"quality":"GOOD"},
                          {"tag":"pressure","value":101.3,"quality":"GOOD"}
                        ]
                        """))
                .andExpect(status().isOk());

        assertEquals(3, repository.count());
    }


    // Test after adding the indexes
    @Test
    void getHistory_largeDataset_returnsWithinReasonableTime() throws Exception {
        // Insert 500 points
        for (int i = 0; i < 500; i++) {
            repository.save(new HistoricalPointEntity(
                    "temperature",
                    Instant.now().minusSeconds(500 - i),
                    20.0f + i * 0.01f,
                    Quality.GOOD
            ));
        }

        long start = System.currentTimeMillis();

        mockMvc.perform(get("/api/tags/history")
                        .param("tag", "temperature")
                        .param("points", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(100))
                );

        long elapsed = System.currentTimeMillis() - start;

        // Does it complete in less than a second
        assertTrue(elapsed < 1000, "Query took too long: " + elapsed + "ms");
    }


    // --- Pagination tests
    @Test
    void getHistory_pagination_returnsCorrectPage() throws Exception {
        insertPoints("temperature", 20);

        // Page 0, 5 points per page
        mockMvc.perform(get("/api/tags/history")
                        .param("tag", "temperature")
                        .param("points", "5")
                        .param("page", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(5)));

        // Page 1, 5 points per page
        mockMvc.perform(get("/api/tags/history")
                        .param("tag", "temperature")
                        .param("points", "5")
                        .param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(5)));
    }

    @Test
    void getHistory_pageExceedsData_returnsEmptyList() throws Exception {
        insertPoints("temperature", 5);

        mockMvc.perform(get("/api/tags/history")
                        .param("tag", "temperature")
                        .param("points", "5")
                        .param("page", "99"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }


    // --- Aggregations ---
    @Test
    void aggregate_validTag_returnsAggregateResult() throws Exception {
        insertPoints("temperature", 10);

        mockMvc.perform(get("/api/tags/aggregate")
                        .param("tag", "temperature"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tag").value("temperature"))
                .andExpect(jsonPath("$.count").exists())
                .andExpect(jsonPath("$.avg").exists())
                .andExpect(jsonPath("$.min").exists())
                .andExpect(jsonPath("$.max").exists());
    }

    @Test
    void aggregate_invalidTag_return404() throws Exception {
        mockMvc.perform(get("/api/tags/aggregate")
                        .param("tag", "wind"))
                .andExpect(status().isNotFound());
    }

    /*
    @Test
    void aggregate_minLessThanMax() throws Exception {
        insertPoints("pressure", 20);

        mockMvc.perform(get("/api/tags/aggregate")
                        .param("tag", "pressure"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.min").value(
                        org.hamcrest.Matchers.lessThanOrEqualTo(
                                jsonPath("$.max"))));
    }

     */

    @Test
    void aggregate_noData_returnsNullAggregates() throws Exception {
        mockMvc.perform(get("/api/tags/aggregate")
                        .param("tag", "temperature"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avg").isEmpty());
    }


    // --- Time buckets
    @Test
    @org.junit.jupiter.api.Tag("postgres-only")
    void timeBuckets_hourlyBuckets_returnsGroupedData() throws Exception {
        // Insert 10 points spread across 2 hours
        Instant base = Instant.now().minus(2, ChronoUnit.HOURS);
        for (int i = 0; i < 10; i++) {
            repository.save(new HistoricalPointEntity(
                    "temperature",
                    base.plusSeconds(i * 720), // every 12 minutes
                    20.0f + i,
                    Quality.GOOD
            ));
        }

        mockMvc.perform(get("/api/tags/buckets")
                        .param("tag", "temperature")
                        .param("bucketSize", "hour"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[0].avg").exists())
                .andExpect(jsonPath("$[0].count").exists())
                .andExpect(jsonPath("$[0].bucket").exists());
    }

    @Test
    void timeBuckets_invalidBucketSize_returns400() throws Exception {
        mockMvc.perform(get("/api/tags/buckets")
                        .param("tag", "temperature")
                        .param("bucketSize", "decade"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void timeBuckets_invalidTag_returns404() throws Exception {
        mockMvc.perform(get("/api/tags/buckets")
                        .param("tag", "wind")
                        .param("bucketSize", "hour"))
                .andExpect(status().isNotFound());
    }

    @Test
    @org.junit.jupiter.api.Tag("postgres-only")
    void timeBuckets_emptyRange_returnsEmptyList() throws Exception {
        mockMvc.perform(get("/api/tags/buckets")
                        .param("tag", "temperature")
                        .param("bucketSize", "hour")
                        .param("start", "2020-01-01T00:00:00Z")
                        .param("end",   "2020-01-01T01:00:00Z"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }


    // --- Helpers ---
    private void insertPoints(String tagName, int count) {
        for (int i = 0; i < count; i++) {
            repository.save(new HistoricalPointEntity(
                    tagName,
                    Instant.now().minusSeconds(count - i),
                    20.0f + i,
                    Quality.GOOD
            ));
        }
    }

    private void insertPointWithQuality(String tagName, Quality quality) {
        repository.save(new HistoricalPointEntity(
                tagName,
                Instant.now(),
                25.0f,
                quality
        ));
    }


    // --- Downsampling
    @Test
    @org.junit.jupiter.api.Tag("postgres-only")
    void downsample_bucketMethod_returnsReducedPoints() throws Exception {
        insertPoints("temperature", 50);

        mockMvc.perform(get("/api/tags/downsample")
                        .param("tag", "temperature")
                        .param("targetPoints", "10")
                        .param("method", "bucket"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    @Test
    @org.junit.jupiter.api.Tag("postgres-only")
    void downsample_nthMethod_returnsReducedPoints() throws Exception {
        insertPoints("temperature", 50);

        mockMvc.perform(get("/api/tags/downsample")
                        .param("tag", "temperature")
                        .param("targetPoints", "10")
                        .param("method", "nth"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    @Test
    void downsample_invalidMethod_returns400() throws Exception {
        mockMvc.perform(get("/api/tags/downsample")
                        .param("tag", "temperature")
                        .param("method", "invalid"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void downsample_invalidTag_returns404() throws Exception {
        mockMvc.perform(get("/api/tags/downsample")
                        .param("tag", "wind")
                        .param("method", "bucket"))
                .andExpect(status().isNotFound());
    }
}