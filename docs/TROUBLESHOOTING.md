# Tuition Desk — Troubleshooting Guide

## Docker Desktop on Windows Requires UAC Elevation
- Symptom: `winget install Docker.DockerDesktop` fails with exit code `4294967291` (`The operation was canceled by the user`).
- Fix: Run the installer interactively in a normal PowerShell window so you can accept the UAC prompt, then restart if prompted:
  ```powershell
  & "$env:LOCALAPPDATA\Temp\WinGet\Docker.DockerDesktop.4.103.0\Docker%20Desktop%20Installer.exe" install --accept-license --backend=wsl-2
  ```
- Verify: `docker info` succeeds and `wsl -l -v` shows `docker-desktop`.

## Flyway / Hibernate `ddl-auto=validate` Errors
- **Symptom**: `wrong column type encountered in column [payload] ... found [VARCHAR] expecting [CLOB]`.
- **Cause**: `@Lob` on a `String` field combined with SQL `TEXT` in H2 MySQL mode.
- **Resolution**: Already fixed by omitting `@Lob` and keeping `columnDefinition = "TEXT"` on `OutboxEvent.payload` and `AuditLog.payload`.
- **MySQL fresh start**: If schema checksums diverge after editing a local migration, reset only your local dev DB volume (`docker compose down -v`). Never run `down -v` against production data.

## JWT Startup Failures
- **Symptom**: `IllegalStateException: Insecure default JWT secret is not allowed` or `must be at least 32 bytes long`.
- **Fix**: Set a random `JWT_SECRET` environment variable of at least 32 UTF-8 bytes in `.env` or Kubernetes `Secret`.

## Redis Unavailable or High Cache Error Rate
- Check `GET /api/admin/cache/stats` or Grafana panel **Redis Cache Hit / Miss / Error Rates**.
- `ResilientCacheErrorHandler` intentionally prevents request failures by falling back to MySQL when Redis drops; check `docker compose ps redis` and `REDIS_HOST` / `REDIS_PORT`.

## Kafka Outbox Growing / Consumer Lag
- Check `GET /api/admin/events/stats` (`outboxPending`, `outboxFailed`, `deadLetteredEvents`).
- Verify broker health: `docker compose ps kafka` and `docker compose logs kafka --tail=50`.
- Temporary outages are safe: `outbox_events` rows remain `PENDING` and retry automatically with exponential backoff (up to 60s cap) once Kafka returns.
- Inspect poison messages in `tuition.domain.events.dlt` via `docker compose --profile tools up kafka-ui` at http://localhost:8085.

## Signed File Download Returns `410 Gone` or `403`
- `410 Gone`: The submission's file expired under the 10-day retention policy. Academic metadata, grade, and remarks are still available.
- `403 Forbidden`: User does not own the submission (students can access only their own files) or HMAC signature/expiry failed for local signed URLs.
- MinIO browser link unreachable: Ensure `MINIO_PUBLIC_ENDPOINT` matches the host-reachable URL (`http://localhost:9000`) while `MINIO_ENDPOINT` uses the container DNS (`http://minio:9000`).

## Kubernetes HPA Shows `<unknown>` CPU Utilization
- `kind` and minimal local clusters do not bundle `metrics-server` by default.
- Install `metrics-server` and patch `--kubelet-insecure-tls` for local `kind` testing:
  ```bash
  kubectl apply -f https://github.com/kubernetes-sigs/metrics-server/releases/latest/download/components.yaml
  kubectl patch deployment metrics-server -n kube-system --type='json' -p='[{"op":"add","path":"/spec/template/spec/containers/0/args/-","value":"--kubelet-insecure-tls"}]'
  ```

## Maven / Mockito Tests Hang on JDK 21
- JDK 21 warns and may hang during dynamic inline Mockito agent attach in restricted environments.
- Fixed in `pom.xml` via `maven-dependency-plugin:properties` + `maven-surefire-plugin` `<argLine>-javaagent:${org.mockito:mockito-core:jar}</argLine>`.
