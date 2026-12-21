# Tuition Desk — Production-Grade Full-Stack Upgrade

Tuition Desk is a Spring Boot 4 / Java 21 + React 19 / Vite 7 + MySQL 8 application for managing tuition classes, student accounts, PDF assignment submissions, teacher grading/remarks, response files, cloud object storage, automated 10-day file retention, Redis caching, event-driven Kafka KRaft notifications/auditing, Prometheus/Grafana observability, and Kubernetes deployment.

## Key Capabilities

- **Backend Hardening & Schema Evolution**
  - Spring Boot 4.0.6, Java 21, constructor-based DI, layered Controller → Service → Repository architecture.
  - Hardened JWT authentication (verifies `alg == HS256` & HMAC-SHA256 signature before parsing claims, enforces `>= 32`-byte secrets, rejects default secrets, immediately blocks disabled accounts).
  - BCrypt password hashing, RBAC (`TEACHER` / `STUDENT`), JSON 401/403 security responses, complete `GlobalExceptionHandler` coverage.
  - Flyway migrations (`V1` initial schema + indexes, `V2` storage/retention/lock/migration tables, `V3` transactional outbox/processed events/notifications/audit logs) with Hibernate `ddl-auto: validate`.
  - PDF magic-byte (`%PDF-`) validation and safe teacher response file MIME allowlist.
  - Batch-fetch `JOIN FETCH` queries eliminating N+1 loads, paginated endpoints (`/paged`), and SQL-aggregated dashboard stats.
- **Object Storage Strategy Pattern & 10-Day Retention**
  - Configurable `StorageServiceRouter` supporting `MINIO`, `R2` (Cloudflare R2 S3-compatible), `CLOUDINARY`, and `LOCAL` (HMAC-signed local dev URLs).
  - Private object access with time-limited signed download URLs (`/api/files/**`).
  - Transaction-rollback orphan cleanup hook + scheduled orphan detector.
  - Complete storage migration engine (`/api/admin/storage/migrations`) with copy, SHA-256 verification, progress tracking, retry, and rollback.
  - 10-day retention cleanup removes binary objects via distributed lease locking (`distributed_locks`) while **preserving** academic records, grades, submission metadata, and teacher remarks. Supports one-shot Kubernetes `CronJob` mode (`--app.cleanup.run-once=true`).
- **Redis Caching & Resilience**
  - Selective `@Cacheable` on teacher dashboard stats, class stats, class rosters, student summary, and school classes using typed JSON serialization (record-safe).
  - Post-commit `CacheInvalidationService`, `ResilientCacheErrorHandler` (graceful fallback to DB during Redis outages), and Micrometer/admin hit-miss monitoring (`/api/admin/cache/stats`).
- **Event-Driven Apache Kafka (KRaft) & Notifications**
  - Domain events: `SubmissionCreated`, `SubmissionGraded`, `RemarkAdded`, `StudentRegistered`, `FileDeleted`.
  - Transactional outbox (`outbox_events`) guarantees temporary broker outages never fail uploads, grading, remarks, or registration.
  - Exponential-backoff `OutboxRelayService`, manual-ack (`MANUAL_IMMEDIATE`) consumers, idempotency via `processed_events`, retry + dead-letter topic (`tuition.domain.events.dlt`), persistent `audit_logs`, in-app `notifications`, and Mailpit email testing.
- **Frontend UI**
  - Preserves original Tuition Desk design system while adding Notifications history + auto-refreshing sidebar unread badge, real XHR upload progress bar + retry + client validation, signed download URLs, retention-expired notices, and server-aggregated dashboards.
- **Observability, Docker & Kubernetes**
  - Spring Boot Actuator + Micrometer Prometheus metrics (`/actuator/prometheus`), provisioned Grafana 13-panel dashboard.
  - Multi-stage non-root Dockerfiles, NGINX reverse proxy, full `docker-compose.yml` stack (optional `tools` profile for Kafka UI).
  - 14 Kubernetes manifests (`k8s/`) with HPA (2–5 replicas), probes, rolling updates (`maxUnavailable: 0`), graceful shutdown, and dedicated retention `CronJob`.

---

## Quick Start 1 — Full Stack via Docker Compose

```bash
cp .env.example .env
# Edit .env with strong local values (no real cloud credentials needed)
docker compose up --build
```

Optional Kafka UI:
```bash
docker compose --profile tools up --build
```

| Service | Local URL | Credentials (default local) |
|---|---|---|
| Frontend (NGINX) | http://localhost:3000 | See demo accounts below |
| Backend API | http://localhost:8080 | JWT Bearer |
| Health Readiness | http://localhost:8080/actuator/health/readiness | Public probe |
| Prometheus | http://localhost:9090 | — |
| Grafana | http://localhost:3001 | `admin` / `admin` |
| MinIO Console | http://localhost:9001 | `minioadmin` / `minioadmin-change-me` |
| Mailpit Web UI | http://localhost:8025 | — |
| Kafka UI (`tools` profile) | http://localhost:8085 | — |

---

## Quick Start 2 — Local Dev Without Docker

Backend (Windows PowerShell):
```powershell
cd tuition-management-backend
.\mvnw.cmd package -o -DskipTests
$env:SPRING_PROFILES_ACTIVE="dev"
$env:STORAGE_PROVIDER="local"
$env:APP_CACHE_BACKEND="simple"
$env:APP_KAFKA_ENABLED="false"
$env:APP_OUTBOX_LOCAL_FALLBACK_ENABLED="true"
$env:APP_SEED_ENABLED="true"
$env:JWT_SECRET="local-dev-jwt-secret-key-at-least-32-bytes-long!"
java -jar target\tuition-management-backend-0.0.1-SNAPSHOT.jar
```

Frontend:
```powershell
cd tuition-management-frontend
npm install
npm run dev
```
Open http://localhost:5173.

---

## Synthetic Demo Accounts (Dev / Docker Seed Data)

| Role | Email | Password |
|---|---|---|
| Teacher | `teacher@example.com` | `ChangeMe123!` |
| Class 9 Students | `class9.student01@example.com` … `class9.student25@example.com` | `ChangeMe123!` |
| Class 10 Students | `class10.student01@example.com` … `class10.student25@example.com` | `ChangeMe123!` |
| Test Student | `test.punishment.student@example.com` | `TestStudent123!` |

*(Seed data is disabled automatically in the `prod` profile.)*

---

## Quick Start 3 — Local Kubernetes (`kind`)

```bash
kind create cluster --config k8s/kind-cluster.yaml
docker build -t tuition-desk/backend:local ./tuition-management-backend
docker build -t tuition-desk/frontend:local ./tuition-management-frontend
kind load docker-image tuition-desk/backend:local tuition-desk/frontend:local --name tuition-desk

kubectl apply -f k8s/00-namespace.yaml
kubectl apply -f k8s/01-configmap.yaml
cp k8s/02-secrets.example.yaml k8s/02-secrets.yaml  # edit local values
kubectl apply -f k8s/02-secrets.yaml
kubectl apply -f k8s/03-mysql.yaml -f k8s/04-redis.yaml -f k8s/05-kafka.yaml -f k8s/06-minio.yaml -f k8s/07-mailpit.yaml
kubectl apply -f k8s/08-backend.yaml -f k8s/09-backend-hpa.yaml -f k8s/10-cleanup-cronjob.yaml -f k8s/11-frontend.yaml -f k8s/12-ingress.yaml
```

Install `metrics-server` (with `--kubelet-insecure-tls` for `kind`) to enable CPU-based HPA scaling between 2 and 5 replicas.

---

## Automated Tests

```powershell
cd tuition-management-backend
.\mvnw.cmd test -DexcludedGroups=benchmark          # Unit, Flyway, MockMvc E2E, Embedded Kafka KRaft (+ Testcontainers if Docker running)
.\mvnw.cmd test -Dgroups=benchmark -Dtest=Kafka10kReliabilityBenchmarkTest   # 10,000-event Kafka reliability suite
```

Frontend build:
```powershell
cd tuition-management-frontend
npm run build
```

## Load Testing (`k6`)

```powershell
k6 run -e BASE_URL=http://localhost:8080 load-tests/read-cache-benchmark.js
k6 run -e BASE_URL=http://localhost:8080 -e TARGET_RPS=100 -e DURATION=60s load-tests/sustained-100rps.js
k6 run -e BASE_URL=http://localhost:8080 load-tests/rolling-update-zero-5xx.js
k6 run -e BASE_URL=http://localhost:8080 load-tests/hpa-cpu-load.js
```

## Documentation

- [Architecture & Mermaid Diagrams](docs/ARCHITECTURE.md)
- [Benchmark Methodology & Measured Results](docs/BENCHMARKS.md)
- [Troubleshooting Guide](docs/TROUBLESHOOTING.md)
- [Interview Preparation Guide](docs/INTERVIEW_PREP.md)
