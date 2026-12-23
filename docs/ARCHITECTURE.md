# Tuition Desk — Architecture & Design Decisions

## 1. High-Level System Architecture

```mermaid
flowchart LR
    Browser["React 19 SPA (Browser)"] --> Nginx["NGINX Reverse Proxy"]
    Nginx -->|"/api, /auth"| API["Spring Boot 4 Backend (2-5 Replicas)"]
    API --> MySQL[("MySQL 8.0\n(Flyway V1-V3)")]
    API -->|"Cache-Aside / Post-Commit Evict"| Redis[("Redis 7\n(Graceful Fallback)")]
    API -->|"Strategy Router"| Storage["Object Storage\n(MinIO / R2 / Cloudinary / Local)"]
    API -->|"Transactional Outbox Poll"| Kafka["Apache Kafka (KRaft, 6 Partitions)"]
    Kafka --> NotifC["Notification Consumer Group\n(Manual Ack + Idempotent)"]
    Kafka --> AuditC["Audit Consumer Group\n(Manual Ack + Idempotent)"]
    Kafka -->|"Poison / Exhausted Retries"| DLT["DLT Topic\n(tuition.domain.events.dlt)"]
    NotifC --> MySQL
    NotifC --> Mailpit["Mailpit SMTP"]
    AuditC --> MySQL
    Prom["Prometheus"] -->|"Scrape /actuator/prometheus"| API
    Grafana["Grafana Dashboards"] --> Prom
    Cron["K8s CronJob\n(--app.cleanup.run-once=true)"] --> MySQL
    Cron --> Storage
```

## 2. Authentication & Security Flow

- **JWT Hardening**: `JwtService` validates the HMAC-SHA256 signature and confirms `alg == "HS256"` **before** decoding claims, preventing algorithm-confusion and forged-claim attacks. Weak secrets (`< 32` bytes) and `"change-me-in-production"` are rejected at startup.
- **Immediate Disabled-Account Revocation**: On every authenticated request, `JwtAuthenticationFilter` loads `UserDetails` and explicitly checks `userDetails.isEnabled()`. Disabling a student immediately invalidates already-issued unexpired tokens (`401`).
- **Actuator Exposure**: Only `/actuator/health/**`, `/actuator/info`, and `/actuator/prometheus` are permitted; all sensitive management endpoints (`/actuator/env`, `/actuator/heapdump`, `/actuator/beans`, etc.) are denied.

## 3. Object Storage Strategy & Zero-Downtime Migration

```mermaid
flowchart TD
    Service["SubmissionService / TeacherReviewService"] --> Router["StorageServiceRouter (@Primary)"]
    Router -->|"Writes use active storage.provider"| Active["Active Strategy"]
    Router -->|"Reads/Deletes use entity.storageProvider"| Map{"Provider Map"}
    Map --> MinIO["MinioStorageService (S3 v2)"]
    Map --> R2["CloudflareR2StorageService (S3 v2)"]
    Map --> Cloud["CloudinaryStorageService (REST)"]
    Map --> Local["LocalFileStorageService (HMAC URLs)"]
```

- **Why store `storage_provider` per row?** During a migration (e.g., Cloudinary → R2 or MinIO → R2), existing records stay readable from their original provider while new uploads go directly to the target provider.
- **Migration Workflow (`StorageMigrationService`)**:
  1. Snapshot active objects for `sourceProvider` into `storage_migration_items`.
  2. Download bytes from source → compute SHA-256 → upload to target.
  3. Verify `fileExists`, byte size, and SHA-256 checksum on target.
  4. Atomically update DB metadata (`storage_provider`, `file_id`, `file_url`, `file_checksum`), keeping original source references in `storage_migration_items` for rollback.
  5. Delete source object **only** if `deleteSourceAfterVerify = true` and verification succeeded.
  6. Supports retrying only `FAILED` items and rolling back any `MIGRATED` item whose source was retained.

## 4. 10-Day File Retention & Distributed Cleanup

Original baseline defect: cleanup deleted the storage file *before* the DB transaction, permanently deleted `Remark` rows, and soft-deleted `Submission` (`deletedAt`), hiding student grades after 10 days.

Upgraded semantics:
- **Eligibility**: `deletedAt IS NULL AND fileDeletedAt IS NULL AND min(reviewedAt, usedAt) <= now - retentionDays`.
- **Distributed Coordination**: `DistributedLockService` acquires an atomic lease row in `distributed_locks` so multiple backend replicas or overlapping runs never double-execute.
- **Kubernetes CronJob**: Web replicas set `SUBMISSION_CLEANUP_SCHEDULER_ENABLED=false`; a dedicated `batch/v1` `CronJob` (`concurrencyPolicy: Forbid`) invokes the backend with `APP_CLEANUP_RUN_ONCE=true`.
- **Record Preservation**: Only after storage deletion succeeds do we set `file_deleted_at = now` and null out `file_id` / `file_url`. The `Submission` row, `grade`, `status`, `title`, `reviewedAt`, and all `Remark` rows remain permanently readable. Requests for expired files return `410 Gone`.

## 5. Redis Caching Strategy

| Cache Name | Key | TTL | Invalidated On |
|---|---|---|---|
| `teacher:dashboard:stats` | `'global'` | 5m | Submission upload, grade, review, remark, student create/disable |
| `teacher:class:stats` | `classLevel` | 5m | Same (scoped to affected class) |
| `teacher:class:roster` | `classLevel` | 2m | Same (scoped to affected class) |
| `student:dashboard:summary` | `studentId` | 3m | Same (strict per-student isolation) |
| `school:classes` | `classLevel` | 30m | Reference data |

- Uses Jackson 2 `TypedJsonRedisSerializer` with explicit `JavaType` so Java `record`s and `List<T>` deserialize cleanly without `LinkedHashMap` bugs.
- `CacheInvalidationService` hooks `TransactionSynchronization.afterCommit` so rolled-back transactions never leave stale evicted/repopulated state.
- `ResilientCacheErrorHandler` intercepts Redis failures, records `tuition.cache.errors`, and falls through to MySQL transparently.

## 6. Transactional Outbox & Apache Kafka (KRaft)

```mermaid
sequenceDiagram
    participant Client
    participant Service as Spring Service
    participant DB as MySQL (Single TX)
    participant Relay as OutboxRelayService
    participant Kafka as Kafka KRaft (6 Partitions)
    participant Consumer as Notification / Audit Consumer
    participant DLT as tuition.domain.events.dlt

    Client->>Service: Grade Submission / Upload PDF
    Service->>DB: Save Entity + Insert outbox_events (PENDING)
    DB-->>Service: Commit
    Service-->>Client: 200 OK (never blocked by Kafka outage)
    loop Every 500ms
        Relay->>DB: Fetch PENDING ready rows
        Relay->>Kafka: Publish (key = submission:<id>)
        Kafka-->>Relay: Broker ACK (acks=all)
        Relay->>DB: Mark PUBLISHED (or backoff retry)
    end
    Kafka->>Consumer: Deliver record
    Consumer->>DB: Check processed_events (idempotency)
    Consumer->>DB: Save Notification / AuditLog + processed_events
    Consumer-->>Kafka: Manual Ack (MANUAL_IMMEDIATE)
    Consumer--xDLT: Poison/exhausted retries -> DLT
```

## 7. Design Trade-Offs

- **Modular monolith over microservices**: Avoids unnecessary distributed network hops and operational sprawl at Tuition Desk's scale while cleanly decoupling async notifications/auditing via Kafka consumer groups.
- **DB-backed distributed lock vs Redis Redlock**: Since cleanup already writes `cleanup_job_runs` and mutates MySQL rows, a MySQL lease table provides strong consistency even if Redis is temporarily down.
- **Transactional outbox vs direct `KafkaTemplate.send`**: Guarantees at-least-once event delivery with zero dual-write loss when Kafka is briefly unreachable.
