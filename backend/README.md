# BLAST SPAM — Architecture, Backend & Build Guide

## 1. Zero-Identity Design
- **No accounts, no login, no usernames, no visible IDs.**
- Every message renders with the single sender label **`SPAM`**.
- **Public Room (`public`)**: Real-time TLS WebSocket (`wss://`) broadcast channel.
- **Private Ephemeral Rooms**: End-to-end encrypted with **AES-256-GCM**. The 256-bit key is generated on-device and placed only in the URL fragment (`blastspam://join/<roomId>#<key>`), never sent to the relay server.
- **Zero-ID Edits & Deletes**: Each outgoing message attaches `SHA-256(editSecret)` while keeping `editSecret` only on the sender's device.

## 2. Live Default Transport vs Self-Hosted Relay
Out of the box, the Android app connects via TLS WebSocket (`wss://`) to the free public MQTT-over-WSS cluster (`broker.emqx.io:8084/mqtt` with failover to `broker.hivemq.com:8884/mqtt`).

To run your own dedicated private relay:
```bash
cd backend
npm install
PORT=8084 npm start
```
Put a TLS reverse proxy (Nginx/Caddy/Cloudflare) in front of port `8084` (`wss://your-domain/mqtt`), then paste your `wss://` URL in **BLAST SPAM Settings -> Transport Relay (WSS)**.

## 3. Building the Android APK
```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```
Debug APK output:
`app/build/outputs/apk/debug/app-debug.apk`

For a signed Release APK, set `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD` environment variables and run:
```bash
./gradlew :app:assembleRelease
```
