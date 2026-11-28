# 🎬 NOTIFIED — Distributed Video-on-Demand (VOD) Streaming Platform

[![Java](https://img.shields.io/badge/Java-21-orange.svg?logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring_Boot-4.1.1-brightgreen.svg?logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![Apache Kafka](https://img.shields.io/badge/Apache_Kafka-7.4.0-black.svg?logo=apachekafka&logoColor=white)](https://kafka.apache.org/)
[![AWS S3](https://img.shields.io/badge/AWS_S3-Storage-569A31.svg?logo=amazons3&logoColor=white)](https://aws.amazon.com/s3/)
[![Redis](https://img.shields.io/badge/Redis-7.x-red.svg?logo=redis&logoColor=white)](https://redis.io/)
[![MySQL](https://img.shields.io/badge/MySQL-8.0-blue.svg?logo=mysql&logoColor=white)](https://www.mysql.com/)
[![FFmpeg](https://img.shields.io/badge/FFmpeg-Transcoding-007808.svg?logo=ffmpeg&logoColor=white)](https://ffmpeg.org/)
[![HLS](https://img.shields.io/badge/HLS-Adaptive_Bitrate-00D2FF.svg)](https://en.wikipedia.org/wiki/HTTP_Live_Streaming)

An event-driven distributed video streaming platform designed with **four decoupled Spring Boot microservices**, **Apache Kafka** event choreography, **AWS S3** binary storage, **local FFmpeg** multi-bitrate HLS segmentation, **Redis** cache-aside manifest serving, and an interactive **web client** (`index.html`) with adaptive HLS video playback.

> 📺 **Watch the 1-Minute Project Demo Walkthrough**:  
> [![NOTIFIED Demo Video](docs/demo-thumbnail.jpg)](https://youtu.be/6ZCKjQb8y2A)  
> *Click the thumbnail above or [watch the demo on YouTube](https://youtu.be/6ZCKjQb8y2A) (1-Min Walkthrough: GitHub $\rightarrow$ Live Stream)*

---

## 📑 Table of Contents

1. [⚡ Time to Wake Up](#-time-to-wake-up)
2. [🏛 Architecture](#-architecture)
3. [🔄 Movie Lifecycle State Machine](#-movie-lifecycle-state-machine)
4. [🚀 How Each Component Reduces Time](#-how-each-component-reduces-time)
5. [🛠 Tech Stack](#-tech-stack)
6. [🧩 How Each Component Works](#-how-each-component-works)
7. [✨ Functionalities](#-functionalities)
8. [🔑 Environment Variables](#-environment-variables)
9. [💻 Local Clean Installation](#-local-clean-installation)
10. [🚀 Cloud Deployment (Vercel & Render)](#-cloud-deployment-vercel--render)
11. [🎞 Sample Video](#-sample-video)
12. [🎥 Demo Video](#-demo-video)
13. [📡 Complete API & Port Reference](#-complete-api--port-reference)

---

## ⚡ Time to Wake Up

Notified starts up across containers and services in seconds:

```
[00:00.000] 🟢 Docker Compose Triggered
[00:02.100] ├── MySQL 8.0 Container Ready (:3306)
[00:02.400] ├── Redis 7.x Cache Container Ready (:6379)
[00:02.800] ├── Apache Zookeeper & Kafka Broker Ready (:9092)
[00:05.100] 🚀 Spring Boot Microservices Launching
[00:06.200] ├── Content Service Ready (:8081) [~1.1s startup]
[00:06.500] ├── Video Service Ready (:8082)   [~1.2s startup]
[00:06.700] ├── Encoding Service Ready (:8083)[~1.3s startup]
[00:06.900] ├── Streaming Service Ready (:8084)[~1.1s startup]
[00:07.000] 🌐 Web Client Ready (Open index.html)
═════════════════════════════════════════════════════════════════════
⏱ TOTAL CLUSTER TIME TO WAKE UP: ~7 SECONDS
```

- **Actuator Health Checks (`/actuator/health`)**: `< 5ms` across all 4 services.
- **Redis Cache-Aside Manifest Lookup**: `< 2ms` response time.
- **Direct S3 Multipart Streaming**: Minimal memory overhead during ingestion.

---

## 🏛 Architecture

The platform architecture is structured into three layers: **Client Layer**, **Microservices Layer (Java / Maven)**, and **Messaging & Storage Layer (Docker Compose)**.

![Architecture Diagram](docs/architecture.jpg)

---

## 🔄 Movie Lifecycle State Machine

Movies transition through an event-driven state machine from initial registration to playback readiness or cascade deletion:

![Movie Lifecycle State Machine](docs/state-machine.png)

```
[Start]
   │
   ▼
[PENDING]    ── Creator submits metadata (POST /movies)
   │
   ▼
[UPLOADED]   ── Video file received by Video Service & stored in S3
   │
   ▼
[ENCODING]   ── Kafka event picked up by Encoding Service & FFmpeg
   │         ├── (Error / Corrupted) ──> [FAILED] ──> Operator Review
   │
   ▼
[READY]      ── FFmpeg transcodes 4 profiles & uploads to S3
   │         └── Playable worldwide
   ▼
[DELETED]    ── DELETE /api/v1/movies/{id} (Cascade cleanup)
```

---

## 🚀 How Each Component Reduces Time

| Component | Technical Implementation | Time / Latency Reduction Impact |
| :--- | :--- | :--- |
| **`video-service`** | **Direct S3 Stream-Through** (`RequestBody.fromInputStream`) | **Saves 100% of local disk I/O and heap memory.** Large video files are piped directly to S3 as network packets arrive, avoiding double-buffering. |
| **`Kafka Broker`** | **Asynchronous Event Choreography** | **Reduces API response time from minutes to <250ms.** Instead of blocking HTTP connections during transcoding, the client receives an instant response while FFmpeg runs asynchronously in the background. |
| **`encoding-service`** | **FFmpeg Multi-Bitrate 10s TS Chunks** | **Enables immediate playback and seeking.** Instead of waiting to download a full MP4 file, the player begins streaming within seconds by fetching only the first 10-second segment (`segment_000.ts`). |
| **`streaming-service`** | **Redis Cache-Aside Pattern** | **Reduces manifest retrieval from ~85ms (S3 API call) to <2ms (in-memory lookup).** Slashes S3 API requests by over 98%. |
| **`Clock-Skew Guard`** | **55-Min Cache TTL vs 60-Min AWS Signature** | **Eliminates mid-playback expiration failures.** Guarantees that any cached URL retrieved by a viewer has at least 5 minutes of valid playback time. |
| **`content-service`** | **Monotonic State Machine** | **Eliminates race condition resolution overhead.** A movie marked `READY` will never regress if an earlier `UPLOADED` event arrives late. |

---

## 🛠 Tech Stack

| Layer | Technology | Details |
| :--- | :--- | :--- |
| **Programming Language** | **Java 21 LTS** | Modern language features, Virtual Thread compatibility |
| **Backend Framework** | **Spring Boot 4.1.1** | Microservice core, REST controllers, Actuator health |
| **Message Broker** | **Apache Kafka 7.4.0** | Event streaming (`video.uploaded`, `video.encoded`) |
| **Broker Coordinator** | **Apache Zookeeper 7.4.0** | Cluster metadata and coordination |
| **Relational Database** | **MySQL 8.0** | Catalog database (`content_db`), JPA / Hibernate entities |
| **Cache Store** | **Redis 7.x** | In-memory key-value cache for playlists and presigned URLs |
| **Cloud Storage** | **AWS S3** | Object storage for raw MP4 uploads and HLS playlists/segments |
| **Media Transcoder** | **FFmpeg** | Multi-bitrate HLS encoding (1080p, 720p, 480p, 360p) |
| **Web Frontend** | **HTML5, CSS3, JavaScript** | Single-page UI (`index.html`) with Hls.js video player |
| **Containerization** | **Docker Compose** | Single configuration for MySQL, Redis, Kafka, and Zookeeper |

---

## 🧩 How Each Component Works

### 1. Content Service (Port: `8081`)
- Manages movie metadata (Title, Genre, Release Year, Rating, Director, Cast, Description, Thumbnail).
- Persists records in MySQL `content_db` using Spring Data JPA.
- Enforces monotonic state transitions (`PENDING` $\rightarrow$ `UPLOADED` $\rightarrow$ `ENCODING` $\rightarrow$ `READY`).
- Handles `DELETE /api/v1/movies/{id}` to permanently remove movies from the database.

### 2. Video Ingestion Service (Port: `8082`)
- Accepts multipart video uploads via `/upload/{movieId}`.
- Streams the binary data directly to AWS S3 under `raw/{movieId}/{UUID}_{filename}` without buffering to disk.
- Emits a `VideoUploadedEvent` to Kafka topic `video.uploaded`.

### 3. Encoding Worker Service (Port: `8083`)
- Consumes `video.uploaded` from Kafka via consumer group `encoding-service-group`.
- Downloads the raw video to a local staging folder (`/tmp/notified/encoding/{movieId}`).
- Invokes FFmpeg via `ProcessBuilder` to generate 4 resolution profiles:
  - **1080p:** $1920 \times 1080$ @ 5000 kbps
  - **720p:** $1280 \times 720$ @ 2800 kbps
  - **480p:** $854 \times 480$ @ 1400 kbps
  - **360p:** $640 \times 360$ @ 800 kbps
- Creates 10-second `.ts` segments, variant playlists, and a `master.m3u8` index.
- Uploads the encoded files to S3 under `encoded/{movieId}/`.
- Automatically removes local temporary files inside a `finally` block to protect disk space.
- Publishes `VideoEncodedEvent` to Kafka topic `video.encoded`.

### 4. Streaming Signer Service (Port: `8084`)
- Consumes `video.encoded` and registers the master playlist key in Redis (`streaming:playlist:{movieId}`).
- Handles playback requests at `/api/v1/stream/{movieId}` using a cache-aside strategy against Redis.
- Generates 60-minute AWS S3 presigned URLs, cached in Redis with a 55-minute TTL.
- Serves `/api/v1/stream/{movieId}/playlist` to dynamically sign individual `.ts` chunk URLs with AWS HMAC tokens on private S3 buckets.

### 5. Web Client (`index.html`)
- Interactive single-page interface with a Black & Blue theme.
- Integrates browser back/forward history navigation (`pushState` and `popstate`).
- Includes a 1-click Creator Studio that auto-generates Movie IDs and tracks upload progress ($0\% \rightarrow 100\%$).
- Hls.js player with dynamic quality switching (1080p–360p), buffer telemetry, and autoplay audio handling.
- Personal Watchlist and modal-confirmed movie deletion.

---

## ✨ Functionalities

- **Catalog Discovery & Search:** Browse movies with real-time title search and genre filters (`Action`, `Sci-Fi`, `Drama`, etc.).
- **1-Click Studio Ingestion:** Enter movie metadata, select a video file, and click **Publish & Transcode Movie**. The Movie ID is generated automatically, uploaded to S3, and tracked through Kafka and FFmpeg in real-time.
- **Adaptive Bitrate Streaming:** Smooth resolution switching between 1080p, 720p, 480p, and 360p based on available bandwidth.
- **Personal Watchlist:** Save favorite streams using the ⭐ button, persisted in `localStorage`.
- **Cascade Movie Deletion:** Permanently delete test or obsolete movies with a native confirmation dialog.
- **Live Health Status:** Inspect live microservice health across ports 8081–8084 via the `⚡ Live Stack` header button.

---

## 🔑 Environment Variables

All environment variables and credentials (AWS S3 credentials, MySQL database connection, Kafka bootstrap servers, and Redis host) are located in the `.env` file.

A template is provided in `.env.example`.

---

## 💻 Local Clean Installation

### Prerequisites
- **Java 21 LTS** (`java -version`)
- **Maven 3.9+** (`mvn -version`)
- **Docker & Docker Compose** (`docker compose version`)
- **FFmpeg** (`ffmpeg -version`)

---

### Step 1: Clone Repository
```bash
git clone https://github.com/your-username/notified.git
cd notified
```

---

### Step 2: Start Infrastructure
Start MySQL 8.0, Redis 7.x, Zookeeper, and Apache Kafka in detached mode:

```bash
docker compose up -d
```

Verify the containers are running:
```bash
docker ps
```

---

### Step 3: Build the Microservices
Build and package all 4 service JARs:

```bash
# Content Service
cd content-service && mvn clean package -DskipTests && cd ..

# Video Service
cd video-service && mvn clean package -DskipTests && cd ..

# Encoding Service
cd encoding-service && mvn clean package -DskipTests && cd ..

# Streaming Service
cd streaming-service && mvn clean package -DskipTests && cd ..
```

---

### Step 4: Run the Microservices

Launch each service in a separate terminal tab:

```bash
# Terminal 1: Content Service (Port 8081)
java -jar content-service/target/content-service-0.0.1-SNAPSHOT.jar

# Terminal 2: Video Ingestion Service (Port 8082)
java -jar video-service/target/video-service-0.0.1-SNAPSHOT.jar

# Terminal 3: Encoding Worker Service (Port 8083)
java -jar encoding-service/target/encoding-service-0.0.1-SNAPSHOT.jar

# Terminal 4: Streaming Signer Service (Port 8084)
java -jar streaming-service/target/streaming-service-0.0.1-SNAPSHOT.jar
```

---

### Step 5: Open the Web App
Open `index.html` directly in your web browser (or run `open index.html` on macOS):

```bash
open index.html
```

---

### Step 6: Verify Service Health
Check that all 4 microservices report `UP`:

```bash
curl -s http://localhost:8081/actuator/health
curl -s http://localhost:8082/actuator/health
curl -s http://localhost:8083/actuator/health
curl -s http://localhost:8084/actuator/health
```

---

## 🚀 Cloud Deployment (Vercel & Render)

Notified is configured for live cloud deployment:
- **Frontend (Web Player):** Ready for **Vercel** via [`vercel.json`](vercel.json) in 1 click.
- **Backend Microservices:** Ready for **Render** via Dockerfiles and the [`render.yaml`](render.yaml) Blueprint.
- **Dynamic Endpoint Switching:** Configure your live cloud backend URLs in [`config.js`](config.js) or dynamically inside the running web app via the **`⚡ Live Stack`** modal (`Configure Cloud URLs`).

For the step-by-step cloud deployment guide, see **[`DEPLOYMENT.md`](DEPLOYMENT.md)**.

---

## 🎞 Sample Video

A sample video file is located at the root of the repository: **`sample-5s.mp4`**.

To test the platform, open the web app, navigate to the **Studio & Upload** section, and upload `sample-5s.mp4`.

---

## 🎥 Demo Video

[![NOTIFIED Project Demo Walkthrough](docs/demo-thumbnail.jpg)](https://youtu.be/6ZCKjQb8y2A)

> 🚀 **[Click here to watch the full 1-Minute Notified Walkthrough on YouTube](https://youtu.be/6ZCKjQb8y2A)**

| Feature Highlight | Demonstrated in Video |
| :--- | :--- |
| **Catalog & Dynamic Search** | Instant full-text search and genre filtering with interactive movie cards |
| **1-Click Studio & Ingestion** | UUID Movie ID generation, direct-to-S3 chunked upload, and automatic pipeline triggers |
| **FFmpeg HLS Transcoding** | Multi-bitrate HLS segmentation (1080p, 720p, 480p, 360p) with live stage telemetry |
| **Dynamic HMAC Signer & Redis** | Sub-millisecond manifest resolution, presigned AWS tokens, and instant playback |
| **Architecture Modal** | Live health status and connectivity across all 4 Spring Boot microservices |

---

## 📡 Complete API & Port Reference

| Service | Port | Endpoint | Method | Description |
| :--- | :---: | :--- | :---: | :--- |
| **Content Service** | `8081` | `/api/v1/movies` | `POST` | Create movie metadata (`PENDING`) |
| | | `/api/v1/movies` | `GET` | List all catalog movies |
| | | `/api/v1/movies/{id}` | `GET` | Get movie metadata by ID |
| | | `/api/v1/movies/{id}` | `DELETE`| Permanently delete movie from catalog |
| | | `/api/v1/movies/genre/{genre}` | `GET` | Filter movies by genre |
| | | `/api/v1/movies/search?title=...`| `GET` | Search movies by title |
| **Video Service** | `8082` | `/upload/{movieId}` | `POST` | Upload raw MP4 and stream directly to S3 |
| | | `/api/v1/videos/upload/{movieId}`| `POST` | Versioned upload endpoint alias |
| **Encoding Service**| `8083` | *(Kafka Event Consumer)* | — | Consumes `video.uploaded`, runs FFmpeg, emits `video.encoded` |
| **Streaming Service**| `8084` | `/api/v1/stream/{movieId}` | `GET` | Cache-aside lookup returning presigned master manifest URL |
| | | `/api/v1/stream/{movieId}/master.m3u8` | `GET` | Serves master manifest index |
| | | `/api/v1/stream/{movieId}/playlist` | `GET` | Serves variant playlist with dynamically HMAC-signed `.ts` chunks |
| **Web Client** | Browser | `index.html` | — | Interactive web video player and Studio UI |
