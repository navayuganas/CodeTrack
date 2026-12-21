<<<<<<< HEAD
# CodeTrack
=======
# CodeTrack

CodeTrack is a student coding performance monitoring and report generation system. This phase sets up the React frontend and the Spring Boot API. There is no database and no authentication yet.

## Structure

```text
codetrack/
  frontend/   React, TypeScript, Vite, Tailwind CSS
  backend/    Java 21, Spring Boot 3, Maven
```

The frontend calls `/api/*`. In development, Vite proxies those requests to `http://localhost:8080`. The backend also allows the Vite origins through CORS, so the API can be called directly.

## Prerequisites

- Node.js 22 or newer
- npm 10 or newer
- JDK 21 or newer (the Maven build targets Java 21)
- Maven 3.9 or newer

## Backend

```powershell
cd backend
mvn spring-boot:run
```

The API listens on [http://localhost:8080](http://localhost:8080).

Health check:

```powershell
curl http://localhost:8080/api/health
```

Expected shape:

```json
{
  "status": "UP",
  "service": "codetrack",
  "timestamp": "2026-12-21T00:00:00Z"
}
```

Run the API test:

```powershell
cd backend
mvn test
```

CORS origins are configured in `backend/src/main/resources/application.yaml` under `codetrack.cors.allowed-origins`.

## Frontend

```powershell
cd frontend
copy .env.example .env
npm install
npm run dev
```

Open [http://localhost:5173](http://localhost:5173). **Get Started** opens the dashboard. The Overview page shows the live health check.

`frontend/.env.example` documents `VITE_API_BASE_URL`. Leave it empty to use the Vite proxy. Set it to the API origin when you are not using that proxy.

Production build:

```powershell
cd frontend
npm run build
```

## What is included

- Landing page with the CodeTrack name, a short description, and a Get Started button
- Dashboard shell with sidebar navigation
- `GET /api/health`
- Shared API client and dev proxy
- Validation support on the classpath for later request DTOs

Students, performance scoring, and report generation are navigation placeholders for later phases.
>>>>>>> 824d3c9 (Initialize CodeTrack project architecture)
