package com.example.core.security

import java.util.concurrent.ConcurrentHashMap

class RateLimiter(
    private val capacity: Double = 6.0,
    private val refillPerSecond: Double = 1.25,
) {
    private var tokens: Double = capacity
    private var lastRefillMs: Long = System.currentTimeMillis()
    private val incomingWindow = ConcurrentHashMap<String, ArrayDeque<Long>>()

    @Synchronized
    fun tryConsumeOutgoing(nowMs: Long = System.currentTimeMillis()): Boolean {
        val elapsedSec = ((nowMs - lastRefillMs).coerceAtLeast(0L)) / 1000.0
        tokens = (tokens + elapsedSec * refillPerSecond).coerceAtMost(capacity)
        lastRefillMs = nowMs
        return if (tokens >= 1.0) {
            tokens -= 1.0
            true
        } else {
            false
        }
    }

    fun allowIncomingPacket(roomId: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val deque = incomingWindow.getOrPut(roomId) { ArrayDeque() }
        synchronized(deque) {
            while (deque.isNotEmpty() && nowMs - deque.first() > 2_000L) {
                deque.removeFirst()
            }
            if (deque.size >= 40) {
                return false
            }
            deque.addLast(nowMs)
            return true
        }
    }
}
