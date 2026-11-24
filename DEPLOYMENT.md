# 🚀 NOTIFIED — Cloud Deployment Guide (Vercel & Render)

This guide covers deploying the **Notified** distributed streaming platform live to the cloud using the industry-standard hybrid architecture:
- **Frontend Web Player:** Deployed to **Vercel** (Global Edge CDN, instantaneous deployments, free tier).
- **Backend Microservices:** Deployed to **Render** via Docker containers (or Railway / AWS).
- **Object Storage:** **AWS S3** (already configured).
- **Databases & Messaging:** Cloud MySQL, Redis, and Apache Kafka.

---

## 📑 Architecture Overview for Production

```
                                 ┌─────────────────────────────────┐
                                 │       Vercel (Edge CDN)         │
                                 │  https://notified.vercel.app     │
                                 └────────────────┬────────────────┘
                                                  │
                                                  │ HTTPS REST
                                                  ▼
      ┌────────────────────────────────────────────────────────────────────────────────────────┐
      │                               Render Cloud Platform                                    │
      │                                                                                        │
      │  ┌──────────────────────┐  ┌──────────────────────┐  ┌──────────────────────────────┐  │
      │  │   content-service    │  │    video-service     │  │      streaming-service       │  │
      │  │       (:8081)        │  │       (:8082)        │  │           (:8084)            │  │
      │  └──────────┬───────────┘  └──────────┬───────────┘  └──────────────┬───────────────┘  │
      │             │                         │                             │                  │
      │             │                         ▼                             ▼                  │
      │             │               ┌───────────────────┐        ┌─────────────────────┐       │
      │             │               │   AWS S3 Bucket   │◄───────│     Redis Cache     │       │
      │             │               └─────────▲─────────┘        └─────────────────────┘       │
      │             ▼                         │                                                │
      │    ┌──────────────────┐               │                                                │
      │    │  Cloud MySQL DB  │               ▼                                                │
      │    └──────────────────┘     ┌───────────────────┐                                      │
      │                             │   Kafka Broker    │                                      │
      │                             └─────────▲─────────┘                                      │
      │                                       │                                                │
      │                            ┌──────────┴────────────┐                                   │
      │                            │   encoding-service    │                                   │
      │                            │ (FFmpeg Worker :8083) │                                   │
      │                            └───────────────────────┘                                   │
      └────────────────────────────────────────────────────────────────────────────────────────┘
```

---

## Part 1: Deploying the Frontend to Vercel (2 Minutes)

Vercel is the ideal host for the single-page web client (`index.html` + `config.js` + `favicon.svg`).

### Option A: 1-Click Git Deployment (Recommended)
1. Push your repository to **GitHub**:
   ```bash
   git add .
   git commit -m "Configure live cloud deployment for Vercel & Render"
   git push origin main
   ```
2. Go to [Vercel Dashboard](https://vercel.com/dashboard) and click **"Add New Project"**.
3. Import your `notified` GitHub repository.
4. Keep the default settings:
   - **Framework Preset:** `Other`
   - **Root Directory:** `./`
   - **Build Command:** *(Leave blank)*
   - **Output Directory:** `./`
5. Click **Deploy**. Vercel will build and assign you a live HTTPS URL (e.g. `https://notified.vercel.app`) in under 30 seconds!

### Option B: Deploy via Vercel CLI
```bash
# Run inside the notified directory
npx vercel
```

---

## Part 2: Connecting Vercel to Your Backend

Once your backend services are running (on Render, Railway, or local tunnel):

### Method 1: Using the In-App Modal (No Code Changes Needed!)
1. Open your live Vercel site (`https://notified.vercel.app`).
2. Click the **`⚡ Live Stack`** button in the top navbar.
3. Click **`⚙️ Configure Cloud URLs`**.
4. Paste your live service URLs:
   - **Content Service:** `https://notified-content.onrender.com`
   - **Video Service:** `https://notified-video.onrender.com`
   - **Encoding Service:** `https://notified-encoding.onrender.com`
   - **Streaming Service:** `https://notified-streaming.onrender.com`
5. Click **Save & Reconnect**. The frontend will instantly point to your cloud backend!

### Method 2: Setting `config.js`
Edit `config.js` in the repository root and push to GitHub:
```javascript
window.NOTIFIED_CONFIG = {
    contentApiUrl: 'https://notified-content.onrender.com',
    videoApiUrl: 'https://notified-video.onrender.com',
    encodingApiUrl: 'https://notified-encoding.onrender.com',
    streamingApiUrl: 'https://notified-streaming.onrender.com'
};
```

---

## Part 3: Deploying the Backend to Render

Render supports native Docker services and includes a Blueprint template ([render.yaml](render.yaml)).

### 1. Cloud Databases Setup (Free Tier)
Before starting the microservices on Render, you need cloud database endpoints:

| Service | Recommended Free Cloud Provider | Setup Time |
| :--- | :--- | :--- |
| **MySQL Database** | **Aiven MySQL** (Free) or **Render MySQL** | ~2 minutes |
| **Redis Cache** | **Upstash Redis** (Free Tier, 10k req/day) | ~1 minute |
| **Apache Kafka** | **Upstash Kafka** (Free Serverless Kafka) or **Aiven Kafka** | ~2 minutes |
| **AWS S3** | **AWS S3** (Already configured in project) | Active |

---

### 2. Deploying via Render Blueprint (`render.yaml`)
1. Go to [Render Dashboard](https://dashboard.render.com/).
2. Click **Blueprints** $\rightarrow$ **New Blueprint Instance**.
3. Select your `notified` GitHub repository.
4. Render will automatically read `render.yaml` and discover all 4 microservices + the web service:
   - `notified-content-service` (Web Service, Port 8081)
   - `notified-video-service` (Web Service, Port 8082)
   - `notified-encoding-service` (Worker Service with FFmpeg, Port 8083)
   - `notified-streaming-service` (Web Service, Port 8084)
5. Fill in the required environment variables:
   - `AWS_ACCESS_KEY` & `AWS_SECRET_KEY`
   - `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`
   - `KAFKA_BOOTSTRAP_SERVERS`
   - `REDIS_HOST` & `REDIS_PORT`
6. Click **Apply**. Render will build the Dockerfiles and launch your live cluster!

---

### 3. Alternative: Manual Service Deployment on Render
If you prefer creating services individually without the Blueprint:
1. In Render, click **New +** $\rightarrow$ **Web Service**.
2. Select repository, choose **Docker** runtime.
3. Set **Docker Context** to the service folder (e.g. `content-service`).
4. Set **Dockerfile Path** to `content-service/Dockerfile`.
5. Under **Environment Variables**, add the database and AWS keys from your `.env` file.
6. Repeat for `video-service`, `encoding-service` (choose **Background Worker**), and `streaming-service`.

---

## Part 4: Testing the Live Cloud Pipeline

1. Open your Vercel URL: `https://notified.vercel.app`
2. Check the `⚡ Live Stack` modal: all 4 services should report **ONLINE**.
3. Go to **🚀 Studio & Upload**, enter movie title, attach `sample-5s.mp4`, and click **Publish & Transcode Movie**.
4. The pipeline will:
   - Ingest metadata to Cloud MySQL.
   - Stream raw video to AWS S3.
   - Dispatch event to Cloud Kafka.
   - Transcode 4 ABR profiles with FFmpeg in Render.
   - Cache manifest in Cloud Redis.
5. Watch the movie stream live in 1080p from AWS S3!
