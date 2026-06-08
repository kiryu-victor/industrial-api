# Spring Boot — Industrial API Learning Notes

This document covers every concept introduced in this project, in the order it was built,
with the reason for that order and the reason each concept exists.

---

## How to Read This Document

Each section follows this structure:

- **What it is** — the concept in plain language
- **Why now** — why this step comes before the next one
- **Why it exists** — the problem it solves
- **Where it lives in the project** — the file(s) involved

---

## 1. Spring Boot Project Setup

**What it is:**
A Spring Boot project is a Java application pre-configured to run a web server
with minimal setup. The entry point is a class annotated with `@SpringBootApplication`.

**Why now:**
Everything else depends on this. Without a running application, nothing can be tested.

**Why it exists:**
Plain Java has no built-in HTTP server. Spring Boot embeds Tomcat so you can receive
HTTP requests without external configuration.

**Where it lives:**
```
IndustrialApiApplication.java
pom.xml
```

---

## 2. Controllers — HTTP Interface Layer

**File:** `controller/HistoryController.java`

### 2.1 First Endpoint

**What it is:**
A controller is a class that receives HTTP requests and returns responses.
`@RestController` marks the class. `@GetMapping` maps a URL path to a method.

```java
@RestController
public class HistoryController {
    @GetMapping("/api/tags/history")
    public String history() {
        return "Hello";
    }
}
```

**Why now:**
The controller is the entry point to your application. You need to verify that HTTP
requests reach your code before adding any logic behind it.

**Why it exists:**
Without a controller, the application has no way to receive requests. Controllers
translate HTTP into Java method calls.

---

### 2.2 Query Parameters

**What it is:**
`@RequestParam` binds a URL parameter to a method argument.

```java
@GetMapping("/api/tags/history")
public String history(@RequestParam String tag) {
    return "History for: " + tag;
}
```

Called with: `GET /api/tags/history?tag=temperature`

**Why now:**
After a basic endpoint works, you need to accept input. Query parameters are simpler
than request bodies because there is no JSON parsing involved yet.

**Why it exists:**
APIs are useless without input. `@RequestParam` is Spring's way of extracting values
from the URL query string.

---

### 2.3 Returning Structured Data

**What it is:**
Instead of returning a String, return a Java object. Spring serializes it to JSON
automatically using Jackson.

```java
public record HistoricalPoint(Instant timestamp, float value, Quality quality) {}

@GetMapping("/api/tags/history")
public List<HistoricalPoint> history(@RequestParam String tag) {
    return List.of(new HistoricalPoint(Instant.now(), 25.5f, Quality.GOOD));
}
```

**Why now:**
Real APIs return JSON, not plain strings. This step introduces Spring's automatic
serialization before business logic adds complexity.

**Why it exists:**
Clients expect structured data. Spring (via Jackson) converts Java objects to JSON
without any manual work.

---

### 2.4 Optional and Default Parameters

**What it is:**
`@RequestParam` can be made optional or given a default value.

```java
@GetMapping("/api/tags/history")
public List<HistoricalPoint> history(
        @RequestParam String tag,
        @RequestParam(defaultValue = "10") int points,
        @RequestParam(required = false) String start,
        @RequestParam(required = false) String end,
        @RequestParam(required = false) Quality quality) {
    // ...
}
```

**Why now:**
After basic parameters work, you add flexibility. Clients should not be forced to
provide every parameter every time.

**Why it exists:**
Real APIs have optional filters. `defaultValue` prevents null checks for common
parameters. `required = false` allows parameters to be omitted entirely.

---

### 2.5 Request Body (`@RequestBody`)

**What it is:**
For POST requests, data arrives in the request body as JSON.
`@RequestBody` tells Spring to deserialize the JSON into a Java object.

```java
@PostMapping("/api/tags/data")
public HistoricalPoint writeData(@RequestBody DataPointRequest request) {
    // ...
}
```

**Why now:**
After GET endpoints work, you add write operations. POST with a body is the standard
way to send data to create resources.

**Why it exists:**
Query parameters are unsuitable for complex or sensitive data. Request bodies carry
structured payloads and are the REST standard for write operations.

---

## 3. Models — Data Structure Layer

**Files:** `model/HistoricalPoint.java`, `model/Quality.java`

### 3.1 Records

**What it is:**
A Java record is an immutable data class. It auto-generates constructor, getters,
`equals`, `hashCode`, and `toString`.

```java
public record HistoricalPoint(Instant timestamp, float value, Quality quality) {}
```

**Why now:**
Introduced alongside the first structured response. Models define the shape of data
before logic operates on it.

**Why it exists:**
Controllers and services need a shared language for data. Records are concise and
immutable, making them suitable for API responses that should not be modified after creation.

---

### 3.2 Enums

**What it is:**
An enum defines a fixed set of allowed values.

```java
public enum Quality {
    GOOD, BAD, UNCERTAIN
}
```

**Why now:**
Introduced when data quality tracking was added. Before enums, quality was a free
String — any value was accepted.

**Why it exists:**
Enums prevent invalid values at the Java level. Spring also validates enum query
parameters automatically, returning 400 for unknown values without any manual check.

---

## 4. Service Layer — Business Logic

**File:** `service/TagHistoryService.java`

### 4.1 Creating a Service

**What it is:**
A service is a class annotated with `@Service` that contains business logic.
It sits between the controller and the data source.

```java
@Service
public class TagHistoryService {
    public List<HistoricalPoint> getHistoricalData(String tagName) {
        // logic here
    }
}
```

**Why now:**
After the controller works, it contains logic that does not belong there. The service
extracts that logic into a dedicated layer.

**Why it exists:**
Controllers should only handle HTTP — receive input, return output. Business rules
belong in a service so they can be:
- Reused from multiple controllers
- Tested independently of HTTP
- Changed without touching the controller

---

### 4.2 Dependency Injection

**What it is:**
Instead of creating a service with `new`, you declare it as a dependency and Spring
provides it. This is called Dependency Injection (DI).

```java
@RestController
public class HistoryController {
    private final TagHistoryService tagHistoryService;

    // Spring calls this constructor and passes the service
    public HistoryController(TagHistoryService tagHistoryService) {
        this.tagHistoryService = tagHistoryService;
    }
}
```

**Why now:**
After the service exists, you need to connect it to the controller. DI is how Spring
wires components together.

**Why it exists:**
If you write `new TagHistoryService()` inside the controller:
- The controller controls the service's lifecycle
- You cannot replace the service with a mock for testing
- If the service needs dependencies, you manage them manually

With DI, Spring manages the lifecycle. You declare what you need, Spring provides it.

**Note on `@Autowired`:**
`@Autowired` on a field also works, but constructor injection (shown above) is preferred
because it makes dependencies explicit and the class easier to test.

---

### 4.3 Stateless Services

**What it is:**
A stateless service stores no data in its fields. Every method call receives what it
needs via parameters and returns a result without modifying shared state.

```java
@Service
public class TagHistoryService {
    // No fields storing request data

    public List<HistoricalPoint> getData(String tag) {
        // Generate fresh data each call
    }
}
```

**Why now:**
After dependency injection works, you learn service lifecycle. Need to understand
services are singletons by default.

**Why it exists:**
Services are shared across all requests — Spring creates one instance for the entire
application. If you store request data in a field, all concurrent requests read and
write the same field simultaneously, corrupting each other's data.

---

### 4.4 Tag Configuration (Code Reuse)

**What it is:**
A private record inside the service that holds per-tag configuration, extracted
into a single method to avoid duplicating the switch statement.

```java
public record TagConfig(float baseValue, float range, int intervalSeconds) {}

public TagConfig getTagConfig(String tagName) {
    return switch (tagName) {
        case "temperature" -> new TagConfig(0.0f, 10.0f, 10);
        case "pressure"    -> new TagConfig(20.0f, 20.0f, 20);
        // ...
        default -> throw new TagNotFoundException(tagName);
    };
}
```

**Why now:**
Introduced when multiple methods needed to know tag parameters. Without extraction,
the switch was duplicated in each method.

**Why it exists:**
Single source of truth. If temperature's range changes, you change it in one place.
Multiple callers use the same configuration without duplication.

---

## 5. Validation and Error Handling

**Files:** `exception/TagNotFoundException.java`, `exception/GlobalExceptionHandler.java`,
`exception/ErrorResponse.java`

### 5.1 Input Validation

**What it is:**
Checks on method parameters that reject invalid input before processing begins.

```java
if (tagName == null || tagName.isEmpty()) {
    throw new IllegalArgumentException("Tag name cannot be null or empty");
}
if (points < 1 || points > 1000) {
    throw new IllegalArgumentException("Points must be between 1 and 1000");
}
```

**Why now:**
After services work, you add defensive checks. Validation belongs in the service,
not the controller, because the service is the entry point for all callers.

**Why it exists:**
Without validation, bad input reaches the database. Errors appear deep in the stack
with unhelpful messages. Clients cannot tell what they did wrong.

---

### 5.2 Custom Exceptions

**What it is:**
A domain-specific exception that extends `RuntimeException`.

```java
public class TagNotFoundException extends RuntimeException {
    public TagNotFoundException(String tagName) {
        super("Tag not found: " + tagName);
    }
}
```

**Why now:**
After validation exists, you replace generic exceptions with domain-specific ones.
`IllegalArgumentException` does not convey intent. `TagNotFoundException` does.

**Why it exists:**
- Clarity: the exception name describes exactly what went wrong
- HTTP mapping: different exceptions can map to different status codes (404 vs 400)
- Searchability: you can find all places that throw `TagNotFoundException`

---

### 5.3 Global Exception Handler

**What it is:**
A class annotated with `@RestControllerAdvice` that intercepts exceptions thrown
anywhere in the application and converts them to HTTP responses.

```java
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(TagNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleTagNotFound(TagNotFoundException ex) {
        ErrorResponse error = new ErrorResponse(404, ex.getMessage());
        return new ResponseEntity<>(error, HttpStatus.NOT_FOUND);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> handleBadRequest(IllegalArgumentException ex) {
        ErrorResponse error = new ErrorResponse(400, ex.getMessage());
        return new ResponseEntity<>(error, HttpStatus.BAD_REQUEST);
    }
}
```

**Why now:**
After custom exceptions exist, you need to translate them into proper HTTP responses.
Without this, all exceptions return 500.

**Why it exists:**
- Centralized: one place handles all errors instead of every controller
- Correct status codes: 404 for missing resources, 400 for bad input, 500 for bugs
- Consistent format: all errors return the same JSON structure

**Error response record:**
```java
public record ErrorResponse(int status, String message) {}
```

---

## 6. Database Integration

**Files:** `entity/HistoricalPointEntity.java`,
`repository/HistoricalPointRepository.java`,
`docker-compose.yml`,
`application.properties`

### 6.1 Docker and PostgreSQL

**What it is:**
Docker runs PostgreSQL in an isolated container. `docker-compose.yml` defines
the container configuration.

```yaml
services:
  postgres:
    image: postgres:16-alpine
    container_name: industrial_db
    environment:
      POSTGRES_USER: industrial
      POSTGRES_PASSWORD: industrial123
      POSTGRES_DB: industrial_api
    ports:
      - "5432:5432"
    volumes:
      - postgres_data:/var/lib/postgresql/data
```

**Commands:**
```bash
docker-compose up -d       # start in background
docker-compose down        # stop
docker ps                  # list running containers
docker logs industrial_db  # view database logs
```

**Why now:**
Before any database code can work, the database must exist and be reachable.

**Why it exists:**
- No system-level PostgreSQL installation needed
- Same setup works on any OS
- Data persists in a Docker volume across container restarts
- Production environments also use containers

---

### 6.2 Dependencies and Configuration

**What it is:**
Two additions to `pom.xml` and connection settings in `application.properties`.

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-data-jpa</artifactId>
</dependency>
<dependency>
    <groupId>org.postgresql</groupId>
    <artifactId>postgresql</artifactId>
    <scope>runtime</scope>
</dependency>
```

```properties
spring.datasource.url=jdbc:postgresql://localhost:5432/industrial_api
spring.datasource.username=industrial
spring.datasource.password=industrial123
spring.jpa.hibernate.ddl-auto=update
spring.jpa.show-sql=true
spring.jpa.properties.hibernate.format_sql=true
```

**Why now:**
After Docker is running, you add the libraries and tell Spring where the database is.

**Why it exists:**
- `spring-boot-starter-data-jpa`: Spring's ORM layer (Hibernate under the hood)
- `postgresql`: JDBC driver that lets Java connect to PostgreSQL
- `ddl-auto=update`: auto-creates or updates tables from entity definitions
- `show-sql=true`: prints generated SQL in the console (useful for learning)

---

### 6.3 Entity Class

**File:** `entity/HistoricalPointEntity.java`

**What it is:**
A Java class mapped to a database table. JPA annotations define the mapping.

```java
@Entity
@Table(name = "historical_points", indexes = {
    @Index(name = "idx_tag_timestamp", columnList = "tag_name, time_stamp"),
    @Index(name = "idx_tag_name",      columnList = "tag_name")
})
public class HistoricalPointEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String tagName;

    @Column(nullable = false)
    private Instant timeStamp;

    @Column(name = "\"value\"", nullable = false)
    private float dataValue;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Quality quality;

    public HistoricalPointEntity() {} // Required by JPA

    public HistoricalPointEntity(String tagName, Instant timeStamp,
                                  float dataValue, Quality quality) { ... }

    // Getters and setters for every field
}
```

**Annotation reference:**

| Annotation | Meaning |
|---|---|
| `@Entity` | Marks this class as a database entity |
| `@Table(name = "...")` | Sets the table name in PostgreSQL |
| `@Index` | Creates a database index on the specified columns |
| `@Id` | Marks the primary key field |
| `@GeneratedValue(strategy = GenerationType.IDENTITY)` | Auto-increment ID |
| `@Column(nullable = false)` | Column cannot be null |
| `@Enumerated(EnumType.STRING)` | Store enum as string, not integer |

**Why now:**
After configuration, you define what the table looks like. JPA reads this class
and creates the table automatically.

**Why it exists:**
JPA cannot persist a record — records are immutable and have no default constructor.
The entity is a mutable class that JPA can instantiate and populate from database rows.

**Why not use `HistoricalPoint` (the record) directly:**
- The entity has `id` and `tagName` which the API response does not expose
- Database structure and API structure should be independent
- If the database changes, the API stays stable

**Field naming note:**
`value` is a reserved word in H2. The column name is quoted explicitly:
`@Column(name = "\"value\"")`. The Java field is named `dataValue` to avoid
the conflict entirely.

**camelCase to snake_case:**
Hibernate automatically converts Java camelCase field names to snake_case column names.
`timeStamp` → `time_stamp`. Repository method names must match the Java field name,
not the database column name.

---

### 6.4 Database Indexes

**What it is:**
An index is a separate data structure that maps field values to row locations.
Like a book index — instead of reading every page, you jump directly to the right rows.

```java
@Table(name = "historical_points", indexes = {
    @Index(name = "idx_tag_timestamp", columnList = "tag_name, time_stamp"),
    @Index(name = "idx_tag_name",      columnList = "tag_name")
})
```

**Why now:**
Added before queries. Every query you write hits the database. Without indexes,
every query does a full table scan — reads every row. With indexes, queries jump
directly to matching rows.

**Why it exists:**
Without index: `SELECT * WHERE tag_name = 'temperature'` reads all 1,000,000 rows.
With index: the same query reads ~20 rows (B-tree depth).

**Composite index `idx_tag_timestamp`:**
The most common query filters by both `tag_name` AND `time_stamp`. A composite index
on both together is more efficient than two separate indexes because PostgreSQL can
satisfy both conditions in one index lookup.

**Verify with EXPLAIN ANALYZE:**
```sql
EXPLAIN ANALYZE
SELECT * FROM historical_points
WHERE tag_name = 'temperature'
AND time_stamp > NOW() - INTERVAL '1 hour';
```
Look for `Index Scan` in the output — this confirms the index is being used.
`Seq Scan` means the index is not being used.

---

### 6.5 Repository Interface

**File:** `repository/HistoricalPointRepository.java`

**What it is:**
An interface that extends `JpaRepository`. Spring generates the implementation
automatically from method names.

```java
@Repository
public interface HistoricalPointRepository
        extends JpaRepository<HistoricalPointEntity, Long> {

    List<HistoricalPointEntity> findByTagName(String tagName);

    List<HistoricalPointEntity> findByTagNameAndTimeStampBetween(
            String tagName, Instant start, Instant end);

    HistoricalPointEntity findFirstByTagNameOrderByTimeStampDesc(String tagName);

    Page<HistoricalPointEntity> findByTagNameAndTimeStampBetween(
            String tagName, Instant start, Instant end, Pageable pageable);
}
```

**Method name conventions:**

| Part | Meaning |
|---|---|
| `findBy` | SELECT query |
| `TagName` | WHERE tag_name = ? |
| `And` | AND |
| `TimeStamp` | time_stamp field |
| `Between` | BETWEEN ? AND ? |
| `OrderBy...Desc` | ORDER BY ... DESC |
| `First` | LIMIT 1 |

**Why now:**
After the entity exists, you create the data access layer. The repository sits between
the service and the database.

**Why it exists:**
- Services should not write SQL directly — it is fragile and hard to test
- `JpaRepository` provides `save`, `saveAll`, `findAll`, `deleteAll`, `count` for free
- Spring generates query implementations from method names

**Critical note — field name matching:**
Repository method names must match the Java field name exactly, not the database column name.

```java
// Java field: private Instant timeStamp
// Database column: time_stamp

findByTagNameAndTimeStampBetween(...)   // CORRECT — matches Java field
findByTagNameAndTimestampBetween(...)   // WRONG — throws exception at startup
```

---

### 6.6 Entity-to-Record Conversion

**What it is:**
Private helper methods in the service that convert between the database type
(`HistoricalPointEntity`) and the API type (`HistoricalPoint`).

```java
private HistoricalPoint toRecord(HistoricalPointEntity entity) {
    return new HistoricalPoint(
        entity.getTimeStamp(),
        entity.getDataValue(),
        entity.getQuality()
    );
}

private List<HistoricalPoint> toRecordList(List<HistoricalPointEntity> entities) {
    return entities.stream()
        .map(this::toRecord)
        .toList();
}
```

**Why now:**
Introduced when the service started receiving entities from the repository and
needed to return records to the controller.

**Why it exists:**
- Hides database fields (`id`, `tagName`) from the API response
- Decouples database structure from API contract
- If the entity gains new fields, the API response stays the same unless explicitly updated

---

### 6.7 Transactions (`@Transactional`)

**What it is:**
`@Transactional` wraps a method in a database transaction. If anything fails,
all database operations in that method are rolled back.

```java
@Transactional
public List<HistoricalPoint> writeBatch(List<DataPointRequest> requests) {
    // If any save fails, ALL saves are rolled back
    List<HistoricalPointEntity> saved = repository.saveAll(entities);
    return toRecordList(saved);
}
```

**Why now:**
Introduced with batch write operations, where partial success is worse than total failure.

**Why it exists:**
Without transactions, a batch of 100 points could save 60 and fail on the 61st,
leaving the database in a partial state. With `@Transactional`, all 100 succeed or none do.

---

## 7. Pagination

**File:** `service/TagHistoryService.java`, `repository/HistoricalPointRepository.java`

**What it is:**
Instead of fetching all matching rows and trimming in Java, you tell the database
to return only the rows you need.

```java
Pageable pageable = PageRequest.of(page, points, Sort.by("timeStamp").descending());

Page<HistoricalPointEntity> entityPage = repository.findByTagNameAndTimeStampBetween(
    tagName, startTime, endTime, pageable
);

List<HistoricalPointEntity> entities = entityPage.getContent();
```

The generated SQL:
```sql
SELECT * FROM historical_points
WHERE tag_name = ? AND time_stamp BETWEEN ? AND ?
ORDER BY time_stamp DESC
LIMIT ? OFFSET ?
```

**Why now:**
Added after repositories work. The previous approach fetched all rows into memory
then discarded most of them — correct but wasteful at scale.

**Why it exists:**
Without pagination, a request for 10 points from a tag with 1,000,000 rows loads
all 1,000,000 into memory, keeps 10, and discards 999,990. This crashes applications
under real historian load.

**`PageRequest.of(page, size, sort)` parameters:**
- `page` — zero-indexed page number (0 = first page)
- `size` — number of rows to return
- `sort` — `Sort.by("timeStamp").descending()` = most recent first

**`Page` vs `List`:**
`Page<T>` contains the results plus metadata (total count, total pages).
`.getContent()` extracts just the list. The metadata is available if you need it
for building paginated API responses.

---

## 8. DTOs — Request Shape Definition

**File:** `dto/DataPointRequest.java`

**What it is:**
A Data Transfer Object defines the shape of data coming into the API.

```java
public record DataPointRequest(
    String tag,
    float value,
    Quality quality
) {}
```

**Why now:**
Introduced with the write endpoint. The entity cannot be used directly as a request
body because clients do not provide `id` or `timestamp`.

**Why it exists:**
- Client sends only what it knows: tag name, value, quality
- Server generates: `id` (database), `timestamp` (current time)
- Separates "what the client sends" from "what the database stores"

---

## 9. Write Operations

### 9.1 Single Write

**What it is:**
A POST endpoint that accepts one data point and saves it to the database.

```java
// Controller
@PostMapping("/api/tags/data")
public HistoricalPoint writeData(@RequestBody DataPointRequest request) {
    return tagHistoryService.writeDataPoint(
        request.tag(), request.value(), request.quality());
}

// Service
@Transactional
public HistoricalPoint writeDataPoint(String tagName, float value, Quality quality) {
    getTagConfig(tagName);

    HistoricalPointEntity entity = new HistoricalPointEntity(
        tagName, Instant.now(), value, quality);

    HistoricalPointEntity saved = repository.save(entity);
    return toRecord(saved);
}
```

**Why now:**
After read operations work, you add writes. Single writes are simpler than batch.

**Why it exists:**
Real systems ingest data. Without write endpoints, the API is read-only.

---

### 9.2 Batch Write

**What it is:**
A POST endpoint that accepts a list of data points and saves them all in one transaction.

```java
@Transactional
public List<HistoricalPoint> writeBatch(List<DataPointRequest> requests) {
    List<HistoricalPointEntity> entities = new ArrayList<>();
    Instant timestamp = Instant.now();  // all points share the same timestamp

    for (DataPointRequest request : requests) {
        getTagConfig(request.tag());
        entities.add(new HistoricalPointEntity(
            request.tag(), timestamp, request.value(), request.quality()));
    }

    return toRecordList(repository.saveAll(entities));
}
```

**Why now:**
After single writes work, you optimize for bulk.

**Why it exists:**
Industrial systems receive data from many tags simultaneously. OPC servers send
batches, not single points. `saveAll` is one transaction vs N separate transactions.

---

## 10. Admin and Seeding

**Files:** `controller/AdminController.java`, `service/DataSeedService.java`

### 10.1 Data Seeding

**What it is:**
An admin endpoint that generates and inserts realistic historical data for testing.

```java
@PostMapping("/api/admin/seed")
public String seedData(
        @RequestParam String tag,
        @RequestParam(defaultValue = "7") int days,
        @RequestParam(defaultValue = "100") int pointsPerDay) {
    int total = dataSeedService.seedHistoricalData(tag, days, pointsPerDay);
    return String.format("Seeded %d points for tag '%s' over %d days", total, tag, days);
}
```

Seeding uses gradual drift instead of random jumps:
```java
float drift = (float) (Math.random() - 0.5) * (config.range() / 10);
currentValue += drift;
```

**Why now:**
After database integration, the database is empty. Seeding fills it for testing.

**Why it exists:**
Random jumps don't simulate sensors. Gradual drift produces realistic time-series
data that makes aggregation and downsampling results meaningful.

---

### 10.2 Clear Endpoint

**What it is:**
A DELETE endpoint that removes data, optionally filtered by tag.

**Why it exists:**
Development utility. Keeps the database clean between test runs.

---

## 11. Native SQL Queries

**File:** `repository/HistoricalPointRepository.java`

**What it is:**
`@Query(nativeQuery = true)` sends SQL directly to PostgreSQL instead of generating
it from method names. Required when the query is too complex for method name conventions.

```java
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
```

**Why now:**
Introduced before aggregation and time-bucket queries, which cannot be expressed
as JPA method names.

**Why it exists:**
JPA method names cover simple queries. Complex queries — aggregations, window functions,
`GROUP BY`, `DATE_TRUNC` — require raw SQL. `nativeQuery = true` is the escape hatch.

**`:paramName` vs `?`:**
Named parameters (`:tagName`) are clearer than positional parameters (`?`).
Each named parameter is bound via `@Param("tagName")` on the method argument.

**Return types for aggregate functions:**
Use `Double` and `Long` (boxed types), not `double` and `long` (primitives).
Aggregate functions return `null` when there are no matching rows. Primitives cannot
be null — they would throw a `NullPointerException` at runtime.

**Enums in native queries:**
Native queries do not know about Java enums. Pass enum values as `String`
(e.g. `"GOOD"`) and PostgreSQL compares against the `varchar` column directly.

---

## 12. Aggregation

**Files:** `dto/AggregateResult.java`, `service/TagHistoryService.java`,
`controller/HistoryController.java`

**What it is:**
Endpoint that calculates `AVG`, `MIN`, `MAX`, and `COUNT` over a time range,
delegating the calculation to PostgreSQL rather than fetching rows into Java.

```
GET /api/tags/aggregate?tag=temperature&start=...&end=...
```

```json
{
  "tag": "temperature",
  "start": "2026-05-28T...",
  "end": "2026-06-04T...",
  "count": 700,
  "avg": 4.923,
  "min": 0.021,
  "max": 9.987
}
```

**Why now:**
After native queries exist and the database has real data. Aggregating random
generated data teaches nothing — you need real data to aggregate.

**Why SQL aggregation, not Java:**
You could fetch all 700 points into Java and calculate `avg` yourself. For 700 rows
this works. For 10,000,000 rows it loads gigabytes into memory. SQL calculates
aggregates server-side — only the result crosses the network.

**`AggregateResult` is a DTO, not an entity:**
It has no corresponding database table. It exists only as an API response shape.

---

## 13. Time-Bucket Queries

**Files:** `dto/TimeBucketResult.java`, `repository/HistoricalPointRepository.java`,
`service/TagHistoryService.java`

**What it is:**
Groups data into time intervals (minute, hour, day, week, month) and returns
one aggregate row per interval.

```
GET /api/tags/buckets?tag=temperature&bucketSize=day
```

```json
[
  {"bucket":"2026-05-28T00:00:00Z","avg":4.91,"min":0.03,"max":9.98,"count":100},
  {"bucket":"2026-05-29T00:00:00Z","avg":5.12,"min":0.11,"max":9.94,"count":100}
]
```

**The SQL:**
```sql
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
```

**`DATE_TRUNC`:**
Truncates a timestamp to the specified precision.
`DATE_TRUNC('hour', '2026-06-04T10:37:22Z')` → `'2026-06-04T10:00:00Z'`.
All points in the same hour get the same truncated timestamp, so `GROUP BY bucket`
groups them together.

**`GROUP BY`:**
Required whenever you use aggregate functions (`AVG`, `MIN`, `MAX`, `COUNT`) alongside
non-aggregate columns. Every column in `SELECT` that is not an aggregate must appear
in `GROUP BY`.

**Why now:**
After aggregation (section 12) works. Time buckets are aggregation applied over
time intervals — the same SQL functions, combined with `DATE_TRUNC` and `GROUP BY`.

**Why it exists:**
This is the core pattern of historian systems. Ignition's `queryTagHistory` with
aggregation modes does exactly this. A dashboard showing a week of temperature data
doesn't need 10,000 raw points — it needs 168 hourly averages.

**Industrial relevance:**
Time buckets are the correct approach for alert threshold detection. To check if
temperature ever exceeded 30°C, query `MAX` per hour bucket and check if any bucket's
`max > 30`. This reads the entire dataset without loading it into Java.

**`List<Object[]>` return type:**
Native queries returning custom columns (not a full entity) cannot be mapped to
`HistoricalPointEntity`. Spring returns raw JDBC rows as `Object[]`. Each element
is one column: `[0]=bucket`, `[1]=avg`, `[2]=min`, `[3]=max`, `[4]=count`.

**Type conversion helpers:**
The JDBC driver's Java type for each SQL column depends on the driver version.
The same query may return `Timestamp`, `OffsetDateTime`, or `Instant` for a timestamp
column on different environments. Defensive converters handle all cases:

```java
private Instant toInstant(Object value) {
    if (value instanceof Instant i)              return i;
    if (value instanceof java.sql.Timestamp ts)  return ts.toInstant();
    if (value instanceof OffsetDateTime odt)     return odt.toInstant();
    if (value instanceof LocalDateTime ldt)      return ldt.toInstant(ZoneOffset.UTC);
    throw new IllegalStateException(
        "Unexpected timestamp type: " + value.getClass().getName());
}

private Double toDouble(Object value) {
    if (value == null)                   return null;
    if (value instanceof Double d)       return d;
    if (value instanceof BigDecimal bd)  return bd.doubleValue();
    if (value instanceof Float f)        return f.doubleValue();
    return ((Number) value).doubleValue();
}

private Long toLong(Object value) {
    if (value == null)                   return null;
    if (value instanceof Long l)         return l;
    if (value instanceof BigDecimal bd)  return bd.longValue();
    if (value instanceof Integer i)      return i.longValue();
    return ((Number) value).longValue();
}
```

**H2 compatibility:**
`DATE_TRUNC` is PostgreSQL-specific. H2 (used in tests) does not support it.
Tests that use this endpoint are tagged `@Tag("postgres-only")` and excluded
from the standard test run via Maven Surefire configuration.

---

## 14. Downsampling

**Files:** `dto/DownsampleResult.java`, `repository/HistoricalPointRepository.java`,
`service/TagHistoryService.java`

**What it is:**
Reduces a large dataset to a target number of points while preserving the shape
of the data. Used when a frontend chart can only render N points.

```
GET /api/tags/downsample?tag=temperature&targetPoints=100&method=bucket
GET /api/tags/downsample?tag=temperature&targetPoints=100&method=nth
```

**Why now:**
After time buckets exist, downsampling is a natural extension — it uses both
time buckets (for the `bucket` method) and a new window function query (for the
`nth` method).

**Why it exists:**
700 raw points for a 100-pixel-wide chart wastes bandwidth and rendering time.
Downsampling gives the chart exactly what it needs.

---

### Method A: Every Nth Point

Selects one actual data point every N rows. Preserves real values but can miss
spikes that fall between sampled rows.

```sql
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
```

**`ROW_NUMBER() OVER (...)`:**
A window function that assigns a sequential integer to each row in the result set
ordered by `time_stamp`. Unlike `GROUP BY`, window functions do not collapse rows —
every row keeps its data and gains an extra `rn` column.

**Why the subquery:**
PostgreSQL does not allow window functions in a `WHERE` clause. The inner query
runs first and computes `rn` for each row. The outer query then filters on `rn`.
This is a standard SQL pattern when you need to filter on a computed window value.

**`MOD(rn, nth) = 0`:**
Keeps only rows where the row number is divisible by N. With `nth=7`, keeps rows
7, 14, 21, 28... — evenly spaced through the dataset.

**N calculation:**
```java
long totalPoints = repository.countByTagAndTimeRange(tagName, startTime, endTime);
int nth = (int) Math.max(1, totalPoints / targetPoints);
```

If you have 700 points and want 100, `nth = 700 / 100 = 7`. Every 7th row is kept.

---

### Method B: Time Buckets

Reuses the `findTimeBuckets` query from section 13. Automatically selects the
bucket size based on the time range and target point count.

```java
long totalSeconds = ChronoUnit.SECONDS.between(startTime, endTime);
long secondsPerBucket = Math.max(1, totalSeconds / targetPoints);

String bucketSize;
if (secondsPerBucket < 120)    bucketSize = "minute";
else if (secondsPerBucket < 7200)  bucketSize = "hour";
else if (secondsPerBucket < 172800) bucketSize = "day";
else                            bucketSize = "week";
```

**Why bucket aggregation catches spikes that Nth point misses:**
Nth point skips rows before looking at them — a spike between two sampled rows
is never seen. Time buckets compute `MAX` over every row in each interval — a spike
always contributes to the `MAX` regardless of how many rows surround it.

---

### Choosing the Right Method

| Use case | Method | Reason |
|---|---|---|
| Line chart showing trend | bucket (avg) | Trend is preserved, noise reduced |
| Alert threshold detection | bucket (max) | Spikes caught within each interval |
| Daily min/max report | bucket (min/max) | Exact aggregates, not sampled values |
| Export of actual sensor readings | nth | Preserves real values, not averages |

---

## 15. Testing

**Files:** `src/test/java/...`

### 15.1 Unit Tests

**What it is:**
Tests that verify one class in isolation with no Spring context, no database,
and no HTTP. Dependencies are replaced with mocks.

```java
class TagHistoryServiceTest {

    private HistoricalPointRepository repository;
    private TagHistoryService service;

    @BeforeEach
    void setUp() {
        repository = mock(HistoricalPointRepository.class);
        service = new TagHistoryService(repository);
    }

    @Test
    void getTagConfig_invalidTag_throwsTagNotFoundException() {
        assertThrows(TagNotFoundException.class, () -> {
            service.getTagConfig("invalid_tag");
        });
    }
}
```

**Why now:**
After the service layer is stable. Unit tests test business logic — they're
meaningless before there is logic to test.

**Why it exists:**
- Fast: no Spring startup, no database — runs in milliseconds
- Isolated: if a test fails, you know the service is broken, not the database
- Focused: one class, one concern at a time

**`mock(HistoricalPointRepository.class)`:**
Creates a fake repository with all the same methods, but they do nothing and return
null by default. Your service thinks it has a real repository. It doesn't.

**`@BeforeEach`:**
Runs before every test method. Recreates the mock and service fresh so tests don't
affect each other.

**`assertThrows`:**
Verifies a specific exception is thrown. If the code does NOT throw, the test fails.

**`assertEquals`:**
Verifies two values are equal. If they differ, the test fails.

---

### 15.2 Integration Tests

**What it is:**
Tests that verify the full HTTP stack — request in, response out — with a real
database (H2 in-memory).

```java
@SpringBootTest
@AutoConfigureMockMvc
class HistoryControllerIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private HistoricalPointRepository repository;

    @BeforeEach
    void setUp() {
        repository.deleteAll();
    }

    @Test
    void getHistory_invalidTag_returns404() throws Exception {
        mockMvc.perform(get("/api/tags/history")
                .param("tag", "invalid_tag"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.status").value(404));
    }
}
```

**Why now:**
After unit tests work. Integration tests are slower and more complex — unit tests
verify logic, integration tests verify the system works end-to-end.

**Why it exists:**
Unit tests mock the repository. Integration tests use a real database. This catches
bugs that only appear when all layers work together (SQL syntax errors, JPA mapping
issues, HTTP serialization problems).

**`@SpringBootTest`:**
Starts the full Spring application context. All beans, all wiring, real configuration.

**`@AutoConfigureMockMvc`:**
Provides `MockMvc` — simulates HTTP requests without starting a real server.

**`MockMvc.perform()`:**
Simulates an HTTP request. `.param()` adds query parameters.

**`andExpect()`:**
Asserts on the response. Common matchers:
- `status().isOk()` — HTTP 200
- `status().isNotFound()` — HTTP 404
- `status().isBadRequest()` — HTTP 400
- `jsonPath("$.field").value(x)` — JSON field equals value
- `jsonPath("$", hasSize(n))` — JSON array has n elements

**H2 in-memory database:**
Integration tests use H2 instead of PostgreSQL. H2 starts fresh, creates the schema,
runs the tests, then drops everything. No data bleeds between test runs.
Test configuration lives in `src/test/resources/application.properties`.

**`@Tag("postgres-only")`:**
Some queries use PostgreSQL-specific syntax (`DATE_TRUNC`, window functions via
subqueries) that H2 does not support. These tests are tagged and excluded from the
standard Maven test run:

```xml
<plugin>
    <groupId>org.apache.maven.plugins</groupId>
    <artifactId>maven-surefire-plugin</artifactId>
    <configuration>
        <excludedGroups>postgres-only</excludedGroups>
    </configuration>
</plugin>
```

---

## 16. Git Workflows

### 16.1 .gitignore

Files that must never be committed:
```gitignore
target/
*.class
application.properties       # contains database credentials
application-*.properties
*.env
.idea/
*.iml
.vscode/
.DS_Store
postgres_data/
```

`application.properties.example` is committed — it shows what needs configuring
without exposing real credentials.

---

### 16.2 Commit Message Convention

```
type: short description in sentence case
```

Types: `feat`, `fix`, `refactor`, `docs`, `test`, `chore`

```
feat: add batch write endpoint with transactional rollback
fix: rename timeStamp field to match JPA method name convention
refactor: extract TagConfig to reduce switch duplication
docs: add SPRING_NOTES.md with architecture documentation
test: add unit and integration tests for service and controller
```

**One commit = one logical change.**
If you changed two unrelated things, make two commits.

---

### 16.3 GitHub Flow

```
main (always working, always deployable)
  ↓ branch from
feature/add-aggregation-endpoint
  ↓ work on branch
  ↓ open Pull Request on GitHub
  ↓ squash and merge into main
  ↓ delete feature branch
```

**Commands:**
```bash
git checkout -b feature/name    # create and switch to branch
git branch                      # check current branch
git add src/path/to/file.java   # stage specific files (avoid git add .)
git commit -m "feat: description"
git push origin feature/name
# merge via GitHub PR
git checkout main
git pull origin main
git branch -d feature/name      # delete local branch
```

**Avoid `git add .`:**
Stages everything, including files you didn't intend to commit. Stage files
explicitly so you know exactly what each commit contains.

**SSH authentication:**
GitHub no longer accepts passwords. Set up SSH:
```bash
ssh-keygen -t ed25519 -C "your@email.com"
cat ~/.ssh/id_ed25519.pub       # copy this to GitHub Settings → SSH keys
git remote set-url origin git@github.com:username/repo.git
ssh -T git@github.com           # verify
```

---

## Final Architecture Reference

```
src/main/java/com/victor/industrial_api/
│
├── controller/
│   ├── HistoryController.java    Read, write, aggregate, bucket, downsample endpoints
│   └── AdminController.java      Seed and clear endpoints
│
├── service/
│   ├── TagHistoryService.java    All business logic and query orchestration
│   └── DataSeedService.java      Test data generation and insertion
│
├── repository/
│   └── HistoricalPointRepository.java   JPA methods + native SQL queries
│
├── entity/
│   └── HistoricalPointEntity.java   Database table mapping (mutable, JPA-compatible)
│
├── model/
│   ├── HistoricalPoint.java     API response record (read operations)
│   └── Quality.java             Enum: GOOD, BAD, UNCERTAIN
│
├── dto/
│   ├── DataPointRequest.java    Write request shape
│   ├── AggregateResult.java     Aggregation response shape
│   ├── TimeBucketResult.java    Time-bucket response shape
│   └── DownsampleResult.java    Downsampling response shape
│
└── exception/
    ├── TagNotFoundException.java      404 — tag does not exist
    ├── GlobalExceptionHandler.java    Converts exceptions to HTTP responses
    └── ErrorResponse.java             Standard error response record
```

---

## Complete API Reference

| Method | Endpoint | Description |
|---|---|---|
| GET | `/api/tags/history` | Paginated historical data with optional filters |
| GET | `/api/tags/latest` | Single most recent point for a tag |
| GET | `/api/tags/aggregate` | AVG, MIN, MAX, COUNT over a time range |
| GET | `/api/tags/buckets` | Time-bucketed aggregates (hourly, daily, etc.) |
| GET | `/api/tags/downsample` | Reduced dataset for charting (nth or bucket method) |
| POST | `/api/tags/data` | Insert single data point |
| POST | `/api/tags/batch` | Insert multiple data points in one transaction |
| POST | `/api/admin/seed` | Generate and insert test data |
| DELETE | `/api/admin/clear` | Remove data (optionally filtered by tag) |

---

## Key Rules to Remember

**Controllers:**
- Only handle HTTP (extract input, return output)
- No business logic
- Call services, return results

**Services:**
- Contain all business logic
- Stateless — one instance shared across all requests, no mutable fields for request data
- Call repositories, return domain objects

**Repositories:**
- Only handle database access
- No business logic
- JPA method names must match Java field names, not database column names
- Use `@Query(nativeQuery = true)` when JPA method names are insufficient

**Entities vs Records:**
- Entities: mutable, for database (JPA requirement)
- Records: immutable, for API responses (clean, concise)
- Never expose entities directly in API responses

**Transactions:**
- Use `@Transactional` on any method that writes to the database
- Especially important for batch operations
- Guarantees all-or-nothing behavior

**Native queries:**
- Use `Double`/`Long` (boxed), not `double`/`long` (primitive) — aggregates can return null
- Pass enums as `String` — native queries don't know about Java enums
- Window functions cannot appear in `WHERE` — wrap in a subquery
- Use defensive type converters for `Object[]` results — JDBC types vary by driver version

**Testing:**
- Unit tests: mock dependencies, test one class, fast
- Integration tests: full stack, real database (H2), slower
- Tag PostgreSQL-specific tests with `@Tag("postgres-only")` and exclude from CI
