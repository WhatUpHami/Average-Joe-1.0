# AverageJoeTrading 24/7 Cloud Execution Worker

This standalone Node.js worker runs your crypto trailing stops, limit orders, Kraken REST execution (with serialized nonce mutexes), live heartbeat updates, slippage telemetry, and SHA-256 hash-chained `auditLogs` 24/7—even when your phone is turned off.

## Quick Deploy Steps
1. **Pick a host**: Railway, Render, Fly.io, Google Cloud Run (with min-instances = 1), or any Linux VPS with Node.js 20+.
2. **Copy secrets**: Copy `.env.example` into your host's Environment Variables dashboard:
   - `FIREBASE_PROJECT_ID=gen-lang-client-0644203804`
   - `FIRESTORE_DATABASE_ID=ai-studio-android-alphanod-3a6b579f-99b0-4fc8-8ce7-482e97027eae`
   - `TARGET_USER_UID=<your Firebase Auth UID>`
   - `FIREBASE_SERVICE_ACCOUNT_JSON=<entire JSON key from Firebase Console -> Project Settings -> Service Accounts>`
   - `KRAKEN_API_KEY=<spot query/trade key only — NEVER withdrawal permission>`
   - `KRAKEN_API_SECRET=<matching base64 Kraken secret>`
3. **Start the worker**: Run `npm install && npm start` (or build with the included `Dockerfile`).
4. **Verify health**: Open `https://<your-worker-url>/health` and confirm `status` updates.
5. **Switch ownership in the Android app**: Open **Assets -> 24/7 & RISK -> CLOUD SERVER** so the phone pauses its local background bot and the server takes single-writer control.
