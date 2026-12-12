# VoD System

A self-hosted platform for managing video clips and live streams. You can upload and compress videos, stream to it from OBS, save clips and VoDs from the stream, and organise them through a web UI. Everything runs under Docker.

The project started in secondary school during lockdown as a Python script for getting game clips under Discord's 8 MB upload limit. It's since grown into a Spring Boot backend, a React frontend and an nginx-rtmp server for live streaming.

---

## Features

**Uploading and compressing**

- Upload a video, trim it down to the part you want, and pick the resolution, frame rate and file size
- Watch the progress while it compresses, then download the result
- No account needed to compress a video. If you're logged in, it's also saved to your clips

**Live streaming**

- Stream from OBS or any other streaming software using the stream key on your Profile page
- The Stream page shows whether you're live
- The last few hours of your stream are kept, so you can go back and save moments after they happen (how long is set in `.env`)
- Stream history shows your past streams

**Clips and VoDs**

- Clip the last few seconds of your stream with one click while you're live
- Drop markers during a stream, then save everything between two markers as a VoD
- Give clips and VoDs a title and description, and edit or delete them later
- Browse your clips and VoDs in My Clips and My VoDs, grouped by date
- Everything is private by default. Make a clip or VoD public to share a link that anyone can watch without logging in

**Accounts**

- Sign in with your Google account
- Light and dark themes

---

## Tech Stack

| Layer     | Technology                                                       |
|-----------|------------------------------------------------------------------|
| Backend   | Java 21, Spring Boot 3.4, Spring Security, JPA, Flyway, FFmpeg   |
| Frontend  | React 19, TypeScript, Vite, Tailwind CSS v4, React Router        |
| Database  | PostgreSQL 15                                                    |
| Streaming | nginx-rtmp (HLS output)                                          |
| Auth      | Google OAuth 2.0, JWT and refresh token cookies                  |
| Testing   | JUnit 5, Testcontainers                                          |
| Runtime   | Docker Compose                                                   |

---

## Requirements

- Docker and Docker Compose
- A Google Cloud project with OAuth 2.0 credentials (client ID and secret)

The backend, frontend, database and RTMP server all run in containers, so you don't need a JDK, Node or FFmpeg installed to run it.

---

## Getting Started

### 1. Configure the environment

Copy the example file and fill it in:

```bash
cp .env.example .env
```

```dotenv
# OAuth credentials from the Google Cloud Console
GOOGLE_CLIENT_ID=
GOOGLE_CLIENT_SECRET=

# Long random string used to sign JWTs. Treat it like a password
JWT_SECRET_KEY=

# Absolute paths on the host for persistent data
POSTGRES_DATA=/path/to/postgres/data
STREAM_DATA=/path/to/stream/data
MEDIA_DATA=/path/to/media/data

# Database credentials. Change these before deploying
POSTGRES_URL=jdbc:postgresql://postgres:5432/vodSystem
POSTGRES_USER=myuser
POSTGRES_PASSWORD=mypassword
POSTGRES_DB=vodSystem

# URLs the frontend uses to reach itself and the backend
FRONTEND_URL=http://localhost:5173
BACKEND_URL=http://localhost:8080

# How many seconds of a live stream to keep (required, 28800 = 8 hours)
STREAM_RING_LENGTH_SECOND=28800
```

### 2. Start it

```bash
docker compose up --build
```

This starts four containers: `vod_postgres`, `vod_backend`, `vod_frontend` and `vod_rtmp`. Database migrations run automatically on startup.

Once it's up:

- Frontend: http://localhost:5173
- Backend API: http://localhost:8080/api/v1
- RTMP ingest: `rtmp://localhost:1935/live`

### 3. Log in and stream

- Log in with your Google account
- Copy your stream key from the Profile page
- In OBS, set the server to `rtmp://localhost:1935/live` and paste the key in as the stream key

---

## Development

`docker-compose.dev.yml` only starts Postgres and the RTMP server, so you can run the backend and frontend on your machine:

```bash
docker compose -f docker-compose.dev.yml up
```

- Run the backend with the `local` Spring profile. This uses `./videos/` for temp files and reads `MEDIA_DATA` and `STREAM_DATA` from the environment, so the values from `.env` need to be exported in your shell
- For the frontend, copy `frontend/.env.example` to `frontend/.env`, set `VITE_GOOGLE_CLIENT_ID`, then run `npm install` and `npm run dev` inside `frontend/`
- The Vite dev server runs on port 5173 and calls the backend at `VITE_API_URL` (`http://localhost:8080` in the example), so `FRONTEND_URL` needs to be `http://localhost:5173` for CORS to allow it
- Use rootless Docker, otherwise the RTMP container and the backend running on the host will fight over file permissions in the stream folder

To test streaming without OBS, there's a script that sends a test pattern with FFmpeg:

```bash
src/test/simulate-stream.sh <stream_key> [rtmp_url]
```

---

## Testing

```bash
./mvnw test     # unit tests
./mvnw verify   # unit and integration tests
```

- Integration tests are the `*IT` classes under `src/test/java/.../integration`
- They start a real Postgres through Testcontainers, so Docker has to be running
- The media tests call FFmpeg and ffprobe, so both need to be installed locally

---

## API

The REST API lives under `/api/v1`. Most endpoints need you to be logged in. The exceptions are login/refresh/logout, compression, everything under `/jobs`, the RTMP callbacks, and viewing public clips and VoDs.

| Resource  | Path                  | What it does                                                    |
|-----------|-----------------------|-----------------------------------------------------------------|
| Users     | `/users`              | Login, refresh, logout, current user                            |
| Media     | `/media`              | Compress an upload, clip the stream, save a stream section      |
| Jobs      | `/jobs`               | Poll job progress, download the output                          |
| Clips     | `/clips`              | List, view, edit, delete, stream media, thumbnails              |
| VoDs      | `/vods`               | List, view, edit, delete, stream media, thumbnails              |
| Markers   | `/markers`            | Create, list and delete stream markers                          |
| Stream    | `/stream`             | RTMP start/stop/heartbeat callbacks, current stream, history    |

A [Bruno](https://www.usebruno.com/) collection in `bruno/VoD-System/` has requests for most of these. Import it into Bruno and use the `local` environment.

---

## Deployment

- CI runs on Gitea Actions (`.gitea/workflows/ci.yml`) on every push
- It runs the unit and integration tests, and on `master` it builds the backend, frontend and RTMP images and pushes them to the Gitea container registry
- It then copies `docker-compose.prod.yml` to the server over SSH and restarts the containers with the new images

---

## Future Plans

- Convert non-MP4 uploads with FFmpeg so more input formats work
- Import videos from YouTube
- Generated API docs
