package com.example.admin.data.network

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

sealed interface AdminMqttPacket {
    data class ConnAck(val returnCode: Int) : AdminMqttPacket
    data class Publish(val topic: String, val payload: ByteArray, val qos: Int, val packetId: Int?) : AdminMqttPacket
    data class PubAck(val packetId: Int) : AdminMqttPacket
    data class SubAck(val packetId: Int) : AdminMqttPacket
    data object PingResp : AdminMqttPacket
}

object AdminMqttCodec {
    fun encodeConnect(clientId: String, keepAliveSec: Int = 30): ByteArray {
        val varHeader = ByteArrayOutputStream().apply {
            writeUtf8("MQTT")
            write(0x04)
            write(0x02)
            write((keepAliveSec shr 8) and 0xFF)
            write(keepAliveSec and 0xFF)
        }.toByteArray()
        val payload = ByteArrayOutputStream().apply {
            writeUtf8(clientId)
        }.toByteArray()
        return frame(0x10, varHeader + payload)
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
        return frame(0x82, body)
    }

    fun encodePublish(topic: String, payload: ByteArray, packetId: Int?, qos: Int = 1): ByteArray {
        val flags = if (qos == 1) 0x32 else 0x30
        val body = ByteArrayOutputStream().apply {
            writeUtf8(topic)
            if (qos > 0 && packetId != null) {
                write((packetId shr 8) and 0xFF)
                write(packetId and 0xFF)
            }
            write(payload)
        }.toByteArray()
        return frame(flags, body)
    }

    fun encodePubAck(packetId: Int): ByteArray = byteArrayOf(
        0x40.toByte(),
        0x02.toByte(),
        ((packetId shr 8) and 0xFF).toByte(),
        (packetId and 0xFF).toByte(),
    )

    fun encodePingReq(): ByteArray = byteArrayOf(0xC0.toByte(), 0x00.toByte())

    private fun frame(header: Int, body: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(body.size + 5)
        out.write(header)
        var x = body.size
        do {
            var digit = x % 128
            x /= 128
            if (x > 0) digit = digit or 0x80
            out.write(digit)
        } while (x > 0)
        out.write(body)
        return out.toByteArray()
    }

    private fun ByteArrayOutputStream.writeUtf8(v: String) {
        val bytes = v.toByteArray(Charsets.UTF_8)
        write((bytes.size shr 8) and 0xFF)
        write(bytes.size and 0xFF)
        write(bytes)
    }
}

class AdminMqttStreamDecoder {
    private var buffer = ByteArray(0)

    @Synchronized
    fun reset() {
        buffer = ByteArray(0)
    }

    @Synchronized
    fun feed(chunk: ByteArray): List<AdminMqttPacket> {
        if (chunk.isEmpty()) return emptyList()
        buffer = buffer + chunk
        val result = mutableListOf<AdminMqttPacket>()
        while (buffer.size >= 2) {
            val header = buffer[0].toInt() and 0xFF
            var multiplier = 1
            var remainingLength = 0
            var offset = 1
            var done = false
            while (offset < buffer.size && offset <= 4) {
                val b = buffer[offset].toInt() and 0xFF
                remainingLength += (b and 127) * multiplier
                offset++
                if ((b and 128) == 0) {
                    done = true
                    break
                }
                multiplier *= 128
            }
            if (!done) break
            val totalLen = offset + remainingLength
            if (buffer.size < totalLen) break
            val body = buffer.copyOfRange(offset, totalLen)
            buffer = if (totalLen == buffer.size) ByteArray(0) else buffer.copyOfRange(totalLen, buffer.size)
            decode(header, body)?.let(result::add)
        }
        return result
    }

    private fun decode(header: Int, body: ByteArray): AdminMqttPacket? {
        return when ((header shr 4) and 0x0F) {
            2 -> if (body.size < 2) null else AdminMqttPacket.ConnAck(body[1].toInt() and 0xFF)
            3 -> {
                val qos = (header shr 1) and 0x03
                if (body.size < 2) return null
                val bb = ByteBuffer.wrap(body)
                val tLen = bb.short.toInt() and 0xFFFF
                if (bb.remaining() < tLen) return null
                val tb = ByteArray(tLen)
                bb.get(tb)
                val topic = String(tb, Charsets.UTF_8)
                val pid = if (qos > 0) {
                    if (bb.remaining() < 2) return null
                    bb.short.toInt() and 0xFFFF
                } else null
                val payload = ByteArray(bb.remaining())
                bb.get(payload)
                AdminMqttPacket.Publish(topic, payload, qos, pid)
            }
            4 -> if (body.size < 2) null else AdminMqttPacket.PubAck(((body[0].toInt() and 0xFF) shl 8) or (body[1].toInt() and 0xFF))
            9 -> if (body.size < 2) null else AdminMqttPacket.SubAck(((body[0].toInt() and 0xFF) shl 8) or (body[1].toInt() and 0xFF))
            13 -> AdminMqttPacket.PingResp
            else -> null
        }
    }
}
