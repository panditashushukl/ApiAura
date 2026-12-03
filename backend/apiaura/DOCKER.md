# ApiAura Backend Docker Guide

Reference guide for building, running, seeding, debugging, and shipping the ApiAura backend (`backend/apiaura/`) with Docker and Docker Compose.

---

## Files Included

- [`Dockerfile`](Dockerfile) — Multi-stage build (`maven:3.9.9-eclipse-temurin:21-alpine` -> `eclipse-temurin:21-jre-alpine`), Spring Boot layered JAR extraction, non-root `appuser` (`UID 10001`), container-aware JVM flags (`-XX:MaxRAMPercentage=75.0`), and `/actuator/health` `HEALTHCHECK`.
- [`.dockerignore`](.dockerignore) — Excludes `.env` secrets, `target/`, `logs/`, IDE files, and docs from the build context.
- [`docker-compose.yml`](docker-compose.yml) — Orchestrates PostgreSQL 18.1, the Spring Boot backend (with Flyway `V1`–`V6` enabled and `JPA_DDL_AUTO=validate`), and an opt-in `seed` profile service.

---

## 1. Quick Start (Docker Compose)

Run all commands from `backend/apiaura/`:

```bash
cd backend/apiaura

# 1. Build the backend image and start PostgreSQL + Backend in the background
docker compose up -d --build

# 2. Seed initial RBAC permissions (37 rows), roles, and Super Admin user (one-shot task)
docker compose run --rm seed

# 3. Verify health check and Flyway logs
docker compose ps
curl -s http://localhost:8080/actuator/health
```

> **Note on local ports & `.env`:**
> - Compose maps container PostgreSQL to `127.0.0.1:5434` by default (override with `DOCKER_DB_PORT`) so it never clashes with a host PostgreSQL server on `5432` or `5433`.
> - Even if your local `.env` points to `DB_HOST=127.0.0.1` for non-Docker runs, `docker-compose.yml` automatically routes container traffic to `DB_HOST=postgres` and uses an isolated Docker database (`apiaura`).

---

## 2. Everyday Docker Compose Commands

### Lifecycle & Rebuilds
```bash
# Build images without starting containers
docker compose build

# Force a clean rebuild ignoring Docker cache
docker compose build --no-cache

# Start only PostgreSQL (useful if running backend locally via ./mvnw spring-boot:run)
docker compose up -d postgres

# Start or update stack in detached mode
docker compose up -d

# Stop containers while preserving database & log volumes
docker compose down

# Stop containers AND delete database & log volumes (fresh wipe!)
docker compose down -v
```

### Seeding & Custom CLI Arguments
```bash
# Run default seeder (uses ADMIN_EMAIL / ADMIN_PASSWORD from env or Compose defaults)
docker compose run --rm seed

# Seed with custom Super Admin credentials
docker compose run --rm seed --seed --exit \
  --admin-email=admin@yourdomain.com \
  --admin-password=StrongPassword123! \
  --admin-name="Root Admin"
```

### Logs, Status & Debugging
```bash
# Check container health & ports
docker compose ps

# Follow backend logs in real time
docker compose logs -f backend

# View last 100 lines from all services
docker compose logs --tail=100

# Open a shell inside the running backend container
docker compose exec backend sh

# Open an interactive psql prompt inside the Compose PostgreSQL container
docker compose exec postgres psql -U "${DOCKER_DB_USERNAME:-apiaura}" -d "${DOCKER_DB_DATABASE:-apiaura}"

# Check Flyway migration history inside Compose PostgreSQL
docker compose exec postgres psql -U "${DOCKER_DB_USERNAME:-apiaura}" -d "${DOCKER_DB_DATABASE:-apiaura}" \
  -c "SELECT installed_rank, version, description, success FROM flyway_schema_history ORDER BY installed_rank;"

# Validate resolved Compose configuration
docker compose config
```

---

## 3. Standalone Docker Commands (Without Compose)

Use these when testing a single image or building for cloud registries (such as AWS ECR / ECS Fargate).

### Build & Inspect Image
```bash
# Build local image
docker build -t apiaura-backend:local .

# Build explicitly for x86_64 Linux (e.g., standard AWS ECS Fargate / EC2 from an Apple Silicon Mac)
docker buildx build --platform linux/amd64 -t apiaura-backend:amd64 --load .

# Build for ARM64 Graviton (AWS Graviton ECS / EC2)
docker buildx build --platform linux/arm64 -t apiaura-backend:arm64 --load .

# Check image size and layers
docker images apiaura-backend
docker history apiaura-backend:local
```

### Run & Seed Standalone Container
```bash
# Run backend with explicit env file (ensure DB_HOST is reachable from container, e.g., RDS endpoint)
docker run -d \
  --name apiaura-backend \
  -p 8080:8080 \
  --env-file .env.prod \
  -e SPRING_PROFILES_ACTIVE=prod \
  -e FLYWAY_BASELINE_ON_MIGRATE=false \
  -e JPA_DDL_AUTO=validate \
  apiaura-backend:local

# Run one-shot Flyway + Admin seed task and auto-remove container
docker run --rm \
  --env-file .env.prod \
  -e FLYWAY_BASELINE_ON_MIGRATE=false \
  -e JPA_DDL_AUTO=validate \
  apiaura-backend:local --seed --exit

# Inspect container resource usage (CPU / RAM — watch GraalJS heap usage)
docker stats apiaura-backend

# Stop and remove standalone container
docker stop apiaura-backend && docker rm apiaura-backend
```

---

## 4. Pushing to AWS ECR (Production Workflow)

```bash
AWS_REGION="ap-south-1"
AWS_ACCOUNT_ID="123456789012"
ECR_URI="${AWS_ACCOUNT_ID}.dkr.ecr.${AWS_REGION}.amazonaws.com/apiaura-backend"
IMAGE_TAG="$(git rev-parse --short HEAD)"

# 1. Authenticate Docker to Amazon ECR
aws ecr get-login-password --region "${AWS_REGION}" | \
  docker login --username AWS --password-stdin "${AWS_ACCOUNT_ID}.dkr.ecr.${AWS_REGION}.amazonaws.com"

# 2. Build, tag with Git commit SHA, and push
docker build --platform linux/amd64 -t "${ECR_URI}:${IMAGE_TAG}" -t "${ECR_URI}:latest" .
docker push "${ECR_URI}:${IMAGE_TAG}"
docker push "${ECR_URI}:latest"
```

---

## 5. Housekeeping & Cleanup

```bash
# Remove stopped containers and dangling (<none>) images
docker system prune -f

# Remove unused BuildKit cache (if disk space gets low)
docker builder prune -f
```
