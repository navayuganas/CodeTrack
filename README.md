# CodeTrack

CodeTrack is a student coding performance monitoring and report generation system built with a React + TypeScript frontend and a Java 21 / Spring Boot 3 backend. All student records and collected statistics are held strictly in memory (no database).

## Structure

```text
codetrack/
  frontend/   React, TypeScript, Vite, Tailwind CSS
  backend/    Java 21, Spring Boot 3, Maven, Apache POI, OpenCSV
```

In development, Vite proxies `/api/*` requests to `http://localhost:8080`. CORS is configured in `backend/src/main/resources/application.yaml` under `codetrack.cors.allowed-origins`.

## Prerequisites

- Node.js 22 or newer (npm 10+)
- JDK 21 or newer
- Maven 3.9 or newer

## Running the Project

### Backend

```powershell
cd backend
mvn spring-boot:run
```

> **Windows Unicode path note:** If the workspace path contains non-ASCII characters (such as `ドキュメント`) and `mvn spring-boot:run` fails with `ClassNotFoundException`, build and run the JAR directly:
> ```powershell
> mvn -o -f backend/pom.xml package -DskipTests
> java -jar backend/target/codetrack-0.0.1-SNAPSHOT.jar
> ```

API listens on `http://localhost:8080`.

### Frontend

```powershell
cd frontend
copy .env.example .env
npm install
npm run dev
```

Open `http://localhost:5173`.

## API Overview

- `GET /api/health` — Backend health check.
- `POST /api/students/upload` — Multipart CSV/XLSX upload with full-workbook inspection, dynamic header/table discovery, optional candidate/sheet/header-row/mapping overrides, and row-level validation preview.
- `GET /api/students`, `PUT /api/students` — Read or confirm the in-memory student roster.
- `GET /api/platforms` — Supported platform capabilities and access policy metadata.
- `GET /api/stats` — Current in-memory student statistics snapshot.
- `POST /api/stats/fetch` — Fetch or refresh a single `(rollNumber, platform)` lookup.
- `POST /api/stats/retry-failed` — Retry failed/rate-limited/pending lookups on supported platforms.
- `POST /api/stats/collect` — Trigger collection for the confirmed roster.
- `GET /api/analytics` — Compute analytics over currently collected in-memory stats.

## Platform Data Access Policy

- **Codeforces:** Uses the official public REST API (`https://codeforces.com/api`) with rate limiting (1 req / 2s) and 15-minute caching.
- **LeetCode & CodeChef:** Do not provide open official public APIs for user statistics. CodeTrack does not scrape or call unofficial endpoints; lookups report `UNAVAILABLE` with `null` values (never fabricated zeros).

## Testing

```powershell
# Backend
mvn -o -f backend/pom.xml test

# Frontend
npm --prefix frontend run build
npm --prefix frontend run lint
```
