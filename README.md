# Roblox AI Studio

Android text-to-video starter app for Roblox-inspired cinematic scenes.

## What is included
- Kotlin + Jetpack Compose Android app
- Prompt, aspect-ratio, duration and resolution controls
- Generation status polling, video preview and MP4 download
- Node.js backend that keeps the Kling API key off the phone
- GitHub Actions workflow to build a debug APK in the cloud

## Requirements
- A Kling AI developer API key and sufficient API credits
- A deployed HTTPS backend for a physical Android phone
- GitHub Actions enabled for this repository

## Build the APK on GitHub
1. Open **Actions** in this repository.
2. Select **Build Android APK**.
3. Tap **Run workflow** and choose the main branch.
4. When it finishes, open the run and download the `RobloxAIStudio-debug-apk` artifact.
5. Extract the ZIP and install `app-debug.apk` on Android. Allow installs from the browser/files app if Android asks.

The workflow builds a debug APK for testing; it is not a Play Store-signed release.

## Backend setup
Deploy the `backend` folder to a Node.js 20+ host with HTTPS.
Set these environment variables on the host:
- `KLING_API_KEY`: your Kling API key (secret; never commit it)
- `PORT`: usually provided by the hosting service
- `KLING_BASE_URL`: optional; defaults to `https://api-singapore.klingai.com`

The backend exposes:
- `GET /health`
- `POST /api/generate`
- `GET /api/tasks/:id`

In the Android app, enter the deployed backend URL in **Backend server URL**. For Android emulator testing only, use `http://10.0.2.2:3000`.

## Security before public launch
This repository is public. Do not commit API keys, passwords, private URLs, or customer data.
Before real public use, add authentication, rate limiting, per-user quotas, billing limits, abuse controls, HTTPS-only deployment, and a privacy policy.
