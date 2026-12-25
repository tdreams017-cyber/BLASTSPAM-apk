package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.crypto.BlastCrypto
import com.example.data.local.BlastDatabase
import com.example.data.local.MessageEntity
import com.example.data.local.MessageStatus
import com.example.data.local.MessageType
import com.example.data.local.RoomEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BlastRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `aes gcm encryption and invite link roundtrip works`() {
        val roomId = BlastCrypto.generateRoomToken()
        val key = BlastCrypto.generateRoomKeyBase64()
        val link = BlastCrypto.buildInviteUri(roomId, key)

        val parsed = BlastCrypto.parseInviteLink(link)
        assertNotNull(parsed)
        assertEquals(roomId, parsed?.roomId)
        assertEquals(key, parsed?.keyBase64)

        val secret = "SPAM: zero-identity encrypted pulse".toByteArray(Charsets.UTF_8)
        val encrypted = BlastCrypto.encryptAesGcm(secret, key)
        val decrypted = BlastCrypto.decryptAesGcm(encrypted, key)
        assertArrayEquals(secret, decrypted)
    }

    @Test
    fun `invalid invite links are rejected`() {
        assertNull(BlastCrypto.parseInviteLink("https://evil.example/join/abc#123"))
        assertNull(BlastCrypto.parseInviteLink("blastspam://join/short#badkey"))
    }

    @Test
    fun `room dao deduplicates messages and purges expired disappearing messages`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, BlastDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val dao = db.blastDao()

        dao.upsertRoom(RoomEntity(id = "public", isPublic = true))

        val now = System.currentTimeMillis()
        val msg = MessageEntity(
            messageId = "msg-1",
            roomId = "public",
            type = MessageType.TEXT,
            text = "Hello SPAM",
            isOutgoing = true,
            status = MessageStatus.SENT,
            timestamp = now,
            expiresAt = now - 5_000L, // Already expired
        )
        assertTrue(dao.insertMessageIfAbsent(msg) != -1L)
        // Duplicate insert must be ignored (-1L)
        assertEquals(-1L, dao.insertMessageIfAbsent(msg))

        val deleted = dao.deleteExpiredMessages(now)
        assertEquals(1, deleted)
        assertTrue(dao.observeMessages("public").first().isEmpty())
        db.close()
    }

    @Test
    fun `app opens directly into messaging screen with zero login gate`() {
        composeRule.setContent {
            val app = ApplicationProvider.getApplicationContext<BlastSpamApplication>()
            val vm = com.example.ui.BlastViewModel(app.container.repository, app.container.voiceAudioManager)
            com.example.ui.theme.BlastSpamTheme {
                com.example.ui.screens.BlastHomeScreen(viewModel = vm)
            }
        }
        composeRule.onNodeWithTag("message_input").assertIsDisplayed()
        composeRule.onNodeWithTag("connection_status_pill").assertIsDisplayed()
    }
}
