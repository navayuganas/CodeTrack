# CodeTrack — Project Status

Last updated: 2026-12-21

## Completed Phases

### 1. Project Foundation
- React + TypeScript + Vite + Tailwind CSS frontend (`frontend/`).
- Java 21 + Spring Boot 3 + Maven backend (`backend/`).
- `GET /api/health`, CORS configuration, and Vite `/api` dev proxy.
- Strict in-memory architecture (no database, no JPA/Hibernate).

### 2. Dynamic Student Spreadsheet Upload (`/dashboard/students`)
- **Full-workbook inspection:** Apache POI (`poi-ooxml 6.0.1`) inspects **every** worksheet, non-empty row, dimension, and merged cell region. CSV parsing uses OpenCSV (`5.12.0`).
- **Intelligent header & table discovery (`StudentTableDetector`):**
  - Never assumes worksheet name, worksheet order, header row position, or fixed column indexes.
  - Detects title rows, merged banners, blank gaps, summary rows (`Total`, `Average`, etc.), and multiple tables per worksheet or across worksheets.
  - Calculates confidence scores and surfaces `RECOMMENDED`, `MULTIPLE_CANDIDATES`, or `MANUAL_REQUIRED`.
- **Safe cell extraction:** Handles strings, dates, formulas (cached + evaluated fallback), leading zeros, and large numeric registration numbers without scientific notation.
- **Dynamic column mapping (`ColumnMappingDetector`):** Supports common header aliases across colleges, line breaks, and punctuation, plus manual overrides and duplicate-mapping protection.
- **Multi-step frontend workflow:** Upload → Workbook discovery & candidate/manual table selection → Column mapping → Searchable/filterable validation preview → Confirm into in-memory roster (without triggering platform collection).
- **Temp file safety:** XLSX uploads use a temporary file deleted immediately in `finally`.

### 3. Modular Coding Platform Integrations (`/dashboard/collection`)
- Common `CodingPlatformClient` adapter interface with `PlatformInfo` capabilities.
- **Codeforces:** Official public API (`user.info`, `user.rating`, `user.status`) with rate-limit gate, timeouts, error classification, partial-result handling, and 15-minute caching.
- **LeetCode & CodeChef:** Report `UNAVAILABLE` with `null` stats (no scraping or unofficial APIs).
- Per-lookup fetch/refresh (`POST /api/stats/fetch`) and retry failed (`POST /api/stats/retry-failed`) with live UI status indicators.

## Upcoming Phases
- Performance & analytics dashboard (`/dashboard/performance`).
- Report generation and export (`/dashboard/reports`).
