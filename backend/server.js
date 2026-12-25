/**
 * BLAST SPAM — Zero-Identity MQTT-over-WebSocket Relay Server
 * No accounts, no user tables, no IP retention, built-in flood protection.
 */
const http = require("http");
const Aedes = require("aedes");
const { WebSocketServer, createWebSocketStream } = require("ws");

const PORT = Number(process.env.PORT || 8084);
const MAX_PAYLOAD_BYTES = 2 * 1024 * 1024; // 2 MB cap
const ALLOWED_TOPIC_REGEX = /^blastspam\/v1\/rooms\/(public|priv_[A-Za-z0-9_-]{12,64})\/events$/;

// In-memory ephemeral token bucket per transient socket connection (no IP storage)
const rateBuckets = new WeakMap();

function consumeRateToken(client) {
  const now = Date.now();
  let bucket = rateBuckets.get(client);
  if (!bucket) {
    bucket = { tokens: 12, lastMs: now };
    rateBuckets.set(client, bucket);
  }
  const elapsedSec = Math.max(0, (now - bucket.lastMs) / 1000);
  bucket.tokens = Math.min(12, bucket.tokens + elapsedSec * 2.5);
  bucket.lastMs = now;
  if (bucket.tokens < 1) return false;
  bucket.tokens -= 1;
  return true;
}

const aedes = new Aedes({
  heartbeatInterval: 60000,
  connectTimeout: 30000,
  authorizePublish(client, packet, callback) {
    if (!ALLOWED_TOPIC_REGEX.test(packet.topic)) {
      return callback(new Error("Topic not permitted"));
    }
    if (packet.payload.length > MAX_PAYLOAD_BYTES) {
      return callback(new Error("Payload exceeds 2MB limit"));
    }
    if (packet && !consumeRateToken(client)) {
      return callback(new Error("Rate limit exceeded"));
    }
    // Strip retained flags to enforce ephemeral zero-storage relay policy
    packet.retain = false;
    callback(null);
  },
  authorizeSubscribe(client, sub, callback) {
    if (!ALLOWED_TOPIC_REGEX.test(sub.topic)) {
      return callback(null, null);
    }
    callback(null, sub);
  },
});

const httpServer = http.createServer((req, res) => {
  if (req.url === "/health") {
    res.writeHead(200, { "Content-Type": "application/json" });
    res.end(JSON.stringify({ status: "ok", brand: "BLAST SPAM", identityRequired: false }));
    return;
  }
  res.writeHead(404);
  res.end();
});

const wss = new WebSocketServer({
  server: httpServer,
  path: "/mqtt",
  maxPayload: MAX_PAYLOAD_BYTES,
});

wss.on("connection", (ws) => {
  const stream = createWebSocketStream(ws);
  aedes.handle(stream);
});

httpServer.listen(PORT, () => {
  console.log(`BLAST SPAM relay listening on port ${PORT} (/mqtt)`);
});
