package com.example.data.network

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

sealed interface MqttPacket {
    data class ConnAck(val sessionPresent: Boolean, val returnCode: Int) : MqttPacket
    data class Publish(val topic: String, val payload: ByteArray, val qos: Int, val packetId: Int?) : MqttPacket
    data class PubAck(val packetId: Int) : MqttPacket
    data class SubAck(val packetId: Int) : MqttPacket
    data object PingResp : MqttPacket
}

object MqttWebSocketCodec {
    fun encodeConnect(clientId: String, keepAliveSec: Int = 30): ByteArray {
        val varHeader = ByteArrayOutputStream().apply {
            // Protocol Name "MQTT"
            writeUtf8("MQTT")
            // Protocol Level 4 (3.1.1)
            write(0x04)
            // Connect Flags: Clean Session (bit 1) = 0x02
            write(0x02)
            // Keep Alive (2 bytes big endian)
            write((keepAliveSec shr 8) and 0xFF)
            write(keepAliveSec and 0xFF)
        }.toByteArray()

        val payload = ByteArrayOutputStream().apply {
            writeUtf8(clientId)
        }.toByteArray()

        return framePacket(0x10, varHeader + payload)
    }

    fun encodeSubscribe(packetId: Int, topics: List<String>, qos: Int = 1): ByteArray {
        val body = ByteArrayOutputStream().apply {
            write((packetId shr 8) and 0xFF)
            write(packetId and 0xFF)
            topics.forEach { topic ->
                writeUtf8(topic)
                write(qos and 0x03)
            }
        }.toByteArray()
        return framePacket(0x82, body)
    }

    fun encodeUnsubscribe(packetId: Int, topics: List<String>): ByteArray {
        val body = ByteArrayOutputStream().apply {
            write((packetId shr 8) and 0xFF)
            write(packetId and 0xFF)
            topics.forEach { topic ->
                writeUtf8(topic)
            }
        }.toByteArray()
        return framePacket(0xA2, body)
    }

    fun encodePublish(topic: String, payload: ByteArray, packetId: Int?, qos: Int = 1): ByteArray {
        val flags = when (qos) {
            1 -> 0x32
            else -> 0x30
        }
        val body = ByteArrayOutputStream().apply {
            writeUtf8(topic)
            if (qos > 0 && packetId != null) {
                write((packetId shr 8) and 0xFF)
                write(packetId and 0xFF)
            }
            write(payload)
        }.toByteArray()
        return framePacket(flags, body)
    }

    fun encodePubAck(packetId: Int): ByteArray {
        return byteArrayOf(
            0x40.toByte(),
            0x02.toByte(),
            ((packetId shr 8) and 0xFF).toByte(),
            (packetId and 0xFF).toByte(),
        )
    }

    fun encodePingReq(): ByteArray = byteArrayOf(0xC0.toByte(), 0x00.toByte())

    fun encodeDisconnect(): ByteArray = byteArrayOf(0xE0.toByte(), 0x00.toByte())

    private fun framePacket(fixedHeaderByte: Int, remaining: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(remaining.size + 5)
        out.write(fixedHeaderByte)
        var x = remaining.size
        do {
            var digit = x % 128
            x /= 128
            if (x > 0) {
                digit = digit or 0x80
            }
            out.write(digit)
        } while (x > 0)
        out.write(remaining)
        return out.toByteArray()
    }

    private fun ByteArrayOutputStream.writeUtf8(value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        write((bytes.size shr 8) and 0xFF)
        write(bytes.size and 0xFF)
        write(bytes)
    }
}

class MqttStreamDecoder {
    private var buffer = ByteArray(0)

    @Synchronized
    fun reset() {
        buffer = ByteArray(0)
    }

    @Synchronized
    fun feed(chunk: ByteArray): List<MqttPacket> {
        if (chunk.isEmpty()) return emptyList()
        buffer = buffer + chunk
        val packets = mutableListOf<MqttPacket>()

        while (buffer.size >= 2) {
            val header = buffer[0].toInt() and 0xFF
            var multiplier = 1
            var remainingLength = 0
            var offset = 1
            var completeVarInt = false

            while (offset < buffer.size && offset <= 4) {
                val encodedByte = buffer[offset].toInt() and 0xFF
                remainingLength += (encodedByte and 127) * multiplier
                offset++
                if ((encodedByte and 128) == 0) {
                    completeVarInt = true
                    break
                }
                multiplier *= 128
            }

            if (!completeVarInt) break
            val totalPacketLength = offset + remainingLength
            if (buffer.size < totalPacketLength) break

            val body = buffer.copyOfRange(offset, totalPacketLength)
            buffer = if (totalPacketLength == buffer.size) {
                ByteArray(0)
            } else {
                buffer.copyOfRange(totalPacketLength, buffer.size)
            }

            decodePacket(header, body)?.let { packets.add(it) }
        }
        return packets
    }

    private fun decodePacket(header: Int, body: ByteArray): MqttPacket? {
        val type = (header shr 4) and 0x0F
        return when (type) {
            2 -> { // CONNACK
                if (body.size < 2) null
                else MqttPacket.ConnAck(
                    sessionPresent = (body[0].toInt() and 0x01) != 0,
                    returnCode = body[1].toInt() and 0xFF,
                )
            }
            3 -> { // PUBLISH
                val qos = (header shr 1) and 0x03
                if (body.size < 2) return null
                val bb = ByteBuffer.wrap(body)
                val topicLen = bb.short.toInt() and 0xFFFF
                if (bb.remaining() < topicLen) return null
                val topicBytes = ByteArray(topicLen)
                bb.get(topicBytes)
                val topic = String(topicBytes, Charsets.UTF_8)
                val packetId = if (qos > 0) {
                    if (bb.remaining() < 2) return null
                    bb.short.toInt() and 0xFFFF
                } else {
                    null
                }
                val payload = ByteArray(bb.remaining())
                bb.get(payload)
                MqttPacket.Publish(topic = topic, payload = payload, qos = qos, packetId = packetId)
            }
            4 -> { // PUBACK
                if (body.size < 2) null
                else MqttPacket.PubAck(((body[0].toInt() and 0xFF) shl 8) or (body[1].toInt() and 0xFF))
            }
            9 -> { // SUBACK
                if (body.size < 2) null
                else MqttPacket.SubAck(((body[0].toInt() and 0xFF) shl 8) or (body[1].toInt() and 0xFF))
            }
            13 -> MqttPacket.PingResp
            else -> null
        }
    }
}
