# Industrial API

A general-purpose industrial historian backend for storing, querying, and analysing
time-series sensor data. Designed around the same data patterns used in SCADA and
MES systems - tags, timestamps, quality states, and historian-style aggregation.

Built with Spring Boot, PostgreSQL, and Docker as a foundation project before
[vehicle-telemetry](https://github.com/kiryu-victor/vehicle-telemetry).

---

## Problem

Industrial systems generate continuous streams of tagged sensor readings. Querying
that data efficiently - by time range, quality state, or aggregated over intervals -
requires a backend designed around time-series access patterns rather than regular
CRUD APIs.

This project implements those patterns: paginated range queries, SQL-level aggregation,
time-bucket grouping, and downsampling strategies for reducing large datasets to a
target number of points.

> [!NOTE]  
> Keep in mind that this project will be starting as an overly simplified one, so data will differ from real life data.


---

## Quick Start

Requires: Docker, Java 21, Maven.

```bash
git clone git@github.com:kiryu-victor/industrial-api.git
cd industrial-api

# Copy and fill in database credentials
cp src/main/resources/application.properties.example \
   src/main/resources/application.properties

# Start PostgreSQL
docker-compose up -d

# Run the application
./mvnw spring-boot:run

# Seed test data
curl -X POST "http://localhost:8080/api/admin/seed?tag=temperature&days=7&pointsPerDay=100"
curl -X POST "http://localhost:8080/api/admin/seed?tag=pressure&days=7&pointsPerDay=100"
```

---

## Supported Tags

Five tag types with realistic industrial value ranges:

| Tag | Unit | Min | Max | Sample pattern |
|-----|------|-----|-----|----------------|
| `flow` | L/min | 100 | 150 | Gradual drift |
| `humidity` | %    | 40 | 70 | Gradual drift |
| `pressure` | bar  | 20 | 40 | Gradual drift |
| `temperature` | °C   | 0 | 10 | Gradual drift |
| `voltage` | V    | 220 | 240 | Gradual drift |

Quality states: `GOOD`, `BAD`, `UNCERTAIN` (95% / 2% / 3% distribution).

---

## API Reference

### Historical Data

```
GET /api/tags/history?tag=temperature
GET /api/tags/history?tag=temperature&quality=GOOD
GET /api/tags/history?tag=temperature&start=2026-05-01T00:00:00Z&end=2026-05-08T00:00:00Z
GET /api/tags/history?tag=temperature&points=100&page=0
GET /api/tags/latest?tag=temperature
```

All paginated endpoints accept `page` (default 0) and `points` (default 10, max 1000).
Timestamps use ISO-8601 format.

### Aggregation

```
GET /api/tags/aggregate?tag=temperature
GET /api/tags/aggregate?tag=temperature&start=2026-05-01T00:00:00Z&end=2026-05-08T00:00:00Z
```

Returns `avg`, `min`, `max`, `count` over the requested time range.

### Time-Bucket Queries

```
GET /api/tags/buckets?tag=temperature&bucketSize=hour
GET /api/tags/buckets?tag=temperature&bucketSize=day
GET /api/tags/buckets?tag=temperature&bucketSize=minute
```

Valid bucket sizes: `minute`, `hour`, `day`, `week`, `month`.

Returns one row per bucket with `avg`, `min`, `max`, `count` - the same pattern
used by historian systems for trend views and dashboard charts.

### Downsampling

```
GET /api/tags/downsample?tag=temperature&targetPoints=100&method=bucket
GET /api/tags/downsample?tag=temperature&targetPoints=100&method=nth
```

Two strategies:

- **`bucket`** - time-bucket averages, automatically selecting interval size based
  on the time range and target point count. Preserves trend shape, smooths noise.
  Correct for threshold detection (uses MAX per bucket).

- **`nth`** - selects every Nth actual data point using `ROW_NUMBER()` window function.
  Preserves real sensor values, but can miss spikes between sampled points.

**Known limitations:** downsampling responses repeat metadata (`targetPoints`, `actualPoints`) on every
  data point. A future improvement would wrap results in a response envelope with
  metadata at the top level.

### Admin

```
POST   /api/admin/seed?tag=temperature&days=7&pointsPerDay=100
DELETE /api/admin/clear?tag=temperature
DELETE /api/admin/clear
```

---

## Example Responses

### Time-bucket query - `GET /api/tags/buckets?tag=temperature&bucketSize=day`

```json
[
  {"bucket":"2026-05-28T00:00:00Z","avg":4.91,"min":0.03,"max":9.98,"count":100},
  {"bucket":"2026-05-29T00:00:00Z","avg":5.12,"min":0.11,"max":9.94,"count":100}
]
```

### Downsampling - `GET /api/tags/downsample?tag=temperature&targetPoints=7&method=bucket`

```json
[
  {"timestamp":"2026-05-28T00:00:00Z","value":-1.19,"quality":"GOOD","method":"bucket","targetPoints":7,"actualPoints":7},
  {"timestamp":"2026-05-29T00:00:00Z","value":0.17,"quality":"GOOD","method":"bucket","targetPoints":7,"actualPoints":7}
]
```

### Aggregate - `GET /api/tags/aggregate?tag=temperature`

```json
{
  "tag": "temperature",
  "start": "2026-05-28T22:00:00Z",
  "end": "2026-06-04T22:00:00Z",
  "count": 700,
  "avg": 4.923,
  "min": 0.021,
  "max": 9.987
}
```

---

## Architecture

```
Controller  →  Service  →  Repository  →  PostgreSQL
```

- **Controllers** handle HTTP only - no business logic
- **Services** contain validation, query orchestration, and entity-to-DTO conversion
- **Repositories** use Spring Data JPA for standard queries and
  `@Query(nativeQuery = true)` for aggregations, time buckets, and window functions
- **Entities** (mutable, JPA-managed) are separate from **records** (immutable, API-facing)
- **Pagination** via Spring Data `Pageable` - database-level `LIMIT/OFFSET`

### Key Technical Patterns

**SQL aggregation over Java aggregation:**
`AVG`, `MIN`, `MAX` are calculated by PostgreSQL, not by fetching rows into Java.
For large datasets, this is the only viable approach.

**`DATE_TRUNC` for time buckets:**
Groups timestamps into intervals server-side. The same function used by TimescaleDB
and InfluxDB under the hood. H2-incompatible - tests using this endpoint are tagged
`@Tag("postgres-only")`.

**Window functions with subquery:**
The Nth-point downsampling query uses `ROW_NUMBER() OVER (ORDER BY time_stamp ASC)`
inside a subquery. PostgreSQL does not allow window functions in `WHERE` clauses -
the inner query computes row numbers, the outer query filters on them.

**Defensive JDBC type conversion:**
Native queries returning `Object[]` require explicit type conversion because the
JDBC driver's Java type for a SQL column varies by driver version. The service
uses pattern-matched converters (`toInstant`, `toDouble`, `toLong`) that handle
`Timestamp`, `OffsetDateTime`, `Instant`, `BigDecimal`, and `Long` without
crashing on unexpected types.

**Database indexes:**
Composite index on `(tag_name, time_stamp)` - matches the most common query
pattern. Single index on `tag_name` for simple lookups. Verified with
`EXPLAIN ANALYZE` to confirm `Index Scan` rather than `Seq Scan`.

---

## Database Schema

```
historical_points
├── id          (PK, bigint, auto-increment)
├── tag_name    (varchar, not null)
├── value       (float4, not null) - quoted column: reserved word in H2
├── quality     (varchar: GOOD / BAD / UNCERTAIN)
└── time_stamp  (timestamptz, not null)

Indexes:
  idx_tag_timestamp  (tag_name, time_stamp)  - composite, for range queries
  idx_tag_name       (tag_name)              - for simple lookups
```

---

## Testing

```bash
mvn test
```

- **Unit tests** - `TagHistoryServiceTest`: validates service logic with mocked
  repository. Tests validation, exception throwing, and tag config lookup.
- **Integration tests** - `HistoryControllerIntegrationTest`: full HTTP stack
  with H2 in-memory database. Tests all endpoints including error cases.
- Tests using PostgreSQL-specific SQL are tagged `@Tag("postgres-only")` and
  excluded from the standard Maven test run via Surefire configuration.

---

## Tech Stack

| Component | Technology |
|-----------|-----------|
| Language | Java 21 |
| Framework | Spring Boot 3.4 |
| Database | PostgreSQL 16 |
| ORM | Spring Data JPA / Hibernate |
| Containerisation | Docker / Docker Compose |
| Build | Maven |

---

## Related Project

[vehicle-telemetry](https://github.com/kiryu-victor/vehicle-telemetry) - applies
the patterns established here to a domain-specific problem: Porsche 992 GT3 R
session data analysis with lap-aware storage, tyre degradation modelling, and
sector/aggregate analysis endpoints.
