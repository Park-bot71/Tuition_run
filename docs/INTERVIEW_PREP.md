# Tuition Desk — Interview Preparation Guide

## 1. Why Keep a Modular Monolith Instead of Splitting into Microservices?
At ~50+ students and ~300+ submissions/week (stress-tested to 100 RPS), splitting authentication, grading, and students into separate microservices adds network latency, distributed transactions, and operational overhead without payoff. Instead, we used a **modular monolith** paired with **Apache Kafka** to cleanly decouple asynchronous side effects (notifications, email, audit logging) using independent consumer groups.

## 2. How Did You Fix Security & Auth Vulnerabilities?
- **Disabled accounts kept JWT access**: `JwtAuthenticationFilter` previously validated signature & expiry without checking `userDetails.isEnabled()`. Now it rejects disabled users immediately (`401`).
- **JWT claim parsing order**: `JwtService` previously decoded claims *before* verifying HMAC-SHA256 signature and never checked `alg == "HS256"`. Now signature and algorithm are verified first, and startup rejects weak/default secrets.
- **Exception mapping**: Added Spring Security `AuthenticationEntryPoint`/`AccessDeniedHandler` and `GlobalExceptionHandler` handlers so auth/validation/integrity errors return clean JSON `ApiError` (401/403/400/409) instead of 500s.
- **File upload validation**: Added `%PDF-` magic-byte inspection in `PdfFileValidator` so renamed non-PDF files with spoofed MIME types are rejected.

## 3. Explain the Storage Strategy Pattern & Migration Workflow
- Business services depend only on `StorageService`, implemented by `@Primary StorageServiceRouter`.
- Writes route to the configured active provider (`MINIO`, `R2`, `CLOUDINARY`, or `LOCAL`); reads/deletes route by the `storage_provider` column persisted on each row.
- `StorageMigrationService` copies files in background batches, verifies `fileExists` + byte length + SHA-256 checksum, atomically swaps DB metadata, keeps original references for **rollback**, retries only failed items, and deletes sources only after verification.

## 4. Why Change the 10-Day Retention Semantics?
The original job called `storageService.deleteFile()` before the DB transaction, deleted `Remark` rows, and set `Submission.deletedAt` (hiding grades from student views after 10 days). Now cleanup acquires an atomic DB lease (`distributed_locks`), deletes binary storage objects first, marks only `file_deleted_at` + nulls `file_id`/`file_url`, and preserves grades, status, metadata, and remarks. In Kubernetes, the scheduler is disabled on web pods and executed by a single `CronJob` (`concurrencyPolicy: Forbid`).

## 5. Explain Redis Caching, Stale Data Prevention & Fallback
- Cached high-read, low-write aggregates (`teacher:dashboard:stats`, `teacher:class:stats`, `teacher:class:roster`, `student:dashboard:summary`, `school:classes`) with explicit TTLs and per-student key isolation.
- Avoided `LinkedHashMap` deserialization errors on Java `record`s with a custom Jackson `TypedJsonRedisSerializer<T>`.
- `CacheInvalidationService` evicts keys inside `TransactionSynchronization.afterCommit` so concurrent readers or rolled-back transactions don't corrupt cache state.
- `ResilientCacheErrorHandler` catches Redis connection failures, increments `tuition.cache.errors`, and degrades gracefully to MySQL.
- Honest benchmark takeaway: hit rate hit **99.79%**, while P95 latency delta was only **-5.5%** on in-process H2 — demonstrating why benchmarking against networked MySQL 8 is essential before claiming cache latency wins.

## 6. Why Transactional Outbox + Manual Ack + Idempotent Consumers?
- Writing directly to Kafka inside a service method risks **dual-write inconsistency** (DB commits, Kafka fails → lost notification) or failing user uploads during a Kafka blip.
- Storing events in `outbox_events` inside the **same DB transaction** guarantees atomic persistence. `OutboxRelayService` polls and publishes with exponential backoff.
- Consumers use `MANUAL_IMMEDIATE` offset ack and a unique `(event_id, consumer_group)` constraint in `processed_events`, plus unique constraints on `notifications` and `audit_logs`.
- Validated with a **10,000-event KRaft benchmark** (`0` lost events across mid-stream consumer restart, `250` duplicates suppressed with `0` duplicate side effects, malformed poison messages routed to `tuition.domain.events.dlt`).

## 7. Explain Zero-Downtime Rolling Updates & HPA in Kubernetes
- `RollingUpdate` with `maxSurge: 1` and `maxUnavailable: 0` ensures old pods remain healthy until new pods pass their `startupProbe` and `readinessProbe` (`/actuator/health/readiness`).
- `preStop: sleep 5` + `terminationGracePeriodSeconds: 45` + `server.shutdown: graceful` allows load balancers to drain in-flight HTTP requests before JVM shutdown.
- `HorizontalPodAutoscaler` (`autoscaling/v2`) scales backend replicas from 2 to 5 at 60% average CPU utilization.
