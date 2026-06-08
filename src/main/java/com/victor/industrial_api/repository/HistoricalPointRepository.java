package com.victor.industrial_api.repository;

import com.victor.industrial_api.entity.HistoricalPointEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface HistoricalPointRepository extends JpaRepository<HistoricalPointEntity, Long> {
    // Find all points for a specific tag
    List<HistoricalPointEntity> findByTagName(String tagName);

    // Find points for a tag within a time range
    List<HistoricalPointEntity> findByTagNameAndTimeStampBetween(
            String tagName,
            Instant start,
            Instant end
    );

    // Find the latest point for a tag
    HistoricalPointEntity findFirstByTagNameOrderByTimeStampDesc(String tagName);

    // Adding pagination
    Page<HistoricalPointEntity> findByTagNameAndTimeStampBetween(
            String tagName,
            Instant start,
            Instant end,
            Pageable pageable
    );


    // --- QUERIES ---

    // Use of Double and Long: they can return null, while float and long can't
    // Use of String instead of Quality enum: the native queries DON'T KNOW about enums (varchar on the DB)

    // Sends the query directly to PostgreSQL
    // :tagName will take the value from @Param("tagName") String tagName
    // nativeQuery = true, so Spring treats it as SQL query and no JPQL
    @Query(value = """
            SELECT COUNT(*)
            FROM historical_points
            WHERE tag_name = :tagName
            """, nativeQuery = true)
    long countByTag(@Param("tagName") String tagName);

    @Query(value = """
            SELECT AVG(data_value)
            FROM historical_points
            WHERE tag_name = :tagName
            AND time_stamp BETWEEN :start AND :end
            """, nativeQuery = true)
    Double avgByTagAndTimeRange(
            @Param("tagName") String tagName,
            @Param("start") Instant start,
            @Param("end") Instant end
    );

    @Query(value = """
            SELECT MIN(data_value)
            FROM historical_points
            WHERE tag_name = :tagName
            AND time_stamp BETWEEN :start AND :end
            """, nativeQuery = true)
    Double minByTagAndTimeRange(
            @Param("tagName") String tagName,
            @Param("start") Instant start,
            @Param("end") Instant end
    );

    @Query(value = """
            SELECT MAX(data_value)
            FROM historical_points
            WHERE tag_name = :tagName
            AND time_stamp BETWEEN :start AND :end
            """, nativeQuery = true)
    Double maxByTagAndTimeRange(
            @Param("tagName") String tagName,
            @Param("start") Instant start,
            @Param("end") Instant end
    );

    @Query(value = """
            SELECT COUNT(*)
            FROM historical_points
            WHERE tag_name = :tagName
            AND time_stamp BETWEEN :start AND :end
            AND quality = :quality
            """, nativeQuery = true)
    Long countByTagAndQuality(
            @Param("tagName") String tagName,
            @Param("start") Instant start,
            @Param("end") Instant end,
            @Param("quality") String quality
    );

    // --- TIME BUCKET ---
    @Query(value = """
            SELECT
                DATE_TRUNC(:bucketSize, time_stamp) AS bucket,
                AVG(data_value) AS avg,
                MIN(data_value) AS min,
                MAX(data_value) AS max,
                COUNT(*) AS count
            FROM historical_points
            WHERE tag_name = :tagName
            AND time_stamp BETWEEN :start AND :end
            GROUP BY bucket
            ORDER BY bucket ASC
            """, nativeQuery = true)
    // List<Objet[]> : Native queries return custom object that can't be mapped to HistoricalPointEntity
    // Each array element is one column in the SELECT: [0]=bucket, [1]=avg...
    List<Object[]> findTimeBuckets(
            @Param("tagName") String tagName,
            @Param("bucketSize") String bucketSize,
            @Param("start") Instant start,
            @Param("end") Instant end
    );


    // --- NTH POINT ---
    // MOD: module functions for filtering
    @Query(value = """
    SELECT * FROM (
        SELECT *,
            ROW_NUMBER() OVER (ORDER BY time_stamp ASC) AS rn
        FROM historical_points
        WHERE tag_name = :tagName
        AND time_stamp BETWEEN :start AND :end
    ) AS numbered
    WHERE MOD(CAST(rn AS INTEGER), :nth) = 0
    ORDER BY time_stamp ASC
    LIMIT :maxPoints
    """, nativeQuery = true)
    List<HistoricalPointEntity> findEveryNthPoint(
            @Param("tagName") String tagName,
            @Param("start") Instant start,
            @Param("end") Instant end,
            @Param("nth") int nth,
            @Param("maxPoints") int maxPoints
    );

    @Query(value = """
            SELECT COUNT(*)
            FROM historical_points
            WHERE tag_name = :tagName
            AND time_stamp BETWEEN :start AND :end
            """, nativeQuery = true)
    long countByTagAndTimeRange(
            @Param("tagName") String tagName,
            @Param("start") Instant start,
            @Param("end") Instant end
    );
}