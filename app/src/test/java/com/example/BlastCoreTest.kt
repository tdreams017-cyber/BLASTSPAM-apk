package com.example

import com.example.core.security.RateLimiter
import com.example.data.network.MqttPacket
import com.example.data.network.MqttStreamDecoder
import com.example.data.network.MqttWebSocketCodec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlastCoreTest {

    @Test
    fun `mqtt codec encodes and decodes segmented publish packets`() {
        val topic = "blastspam/v1/rooms/public/events"
        val payload = """{"kind":"CHAT","text":"SPAM live test"}""".toByteArray(Charsets.UTF_8)
        val raw = MqttWebSocketCodec.encodePublish(topic, payload, packetId = 42, qos = 1)

        val decoder = MqttStreamDecoder()
        // Split packet across two arbitrary WebSocket frame boundaries
        val splitIdx = raw.size / 2
        val part1 = decoder.feed(raw.copyOfRange(0, splitIdx))
        assertTrue(part1.isEmpty())

        val part2 = decoder.feed(raw.copyOfRange(splitIdx, raw.size))
        assertEquals(1, part2.size)
        val publish = part2.first() as MqttPacket.Publish
        assertEquals(topic, publish.topic)
        assertEquals(1, publish.qos)
        assertEquals(42, publish.packetId)
        assertArrayEquals(payload, publish.payload)
    }

    @Test
    fun `mqtt codec encodes connect subscribe and puback`() {
        val connect = MqttWebSocketCodec.encodeConnect("bs_test123", keepAliveSec = 30)
        assertEquals(0x10.toByte(), connect[0])

        val sub = MqttWebSocketCodec.encodeSubscribe(7, listOf("blastspam/v1/rooms/public/events"))
        assertEquals(0x82.toByte(), sub[0])

        val ack = MqttWebSocketCodec.encodePubAck(300)
        assertEquals(4, ack.size)
        assertEquals(0x40.toByte(), ack[0])
    }

    @Test
    fun `rate limiter blocks rapid bursts and allows refilled tokens`() {
        val limiter = RateLimiter(capacity = 3.0, refillPerSecond = 1.0)
        val t0 = 10_000L
        assertTrue(limiter.tryConsumeOutgoing(t0))
        assertTrue(limiter.tryConsumeOutgoing(t0))
        assertTrue(limiter.tryConsumeOutgoing(t0))
        assertFalse(limiter.tryConsumeOutgoing(t0))
        // After 1.5s, 1 token should refill
        assertTrue(limiter.tryConsumeOutgoing(t0 + 1_500L))
    }

    @Test
    fun `incoming flood circuit breaker caps excessive bursts`() {
        val limiter = RateLimiter()
        val now = 50_000L
        repeat(40) {
            assertTrue(limiter.allowIncomingPacket("public", now))
        }
        assertFalse(limiter.allowIncomingPacket("public", now))
        // Cleared after 2.1s window
        assertTrue(limiter.allowIncomingPacket("public", now + 2_100L))
    }
}
