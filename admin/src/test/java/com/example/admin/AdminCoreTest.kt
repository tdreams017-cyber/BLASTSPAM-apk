package com.example.admin

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.admin.data.AdminIdentityMapper
import com.example.admin.data.local.AdminDatabase
import com.example.admin.data.local.AdminDmEntity
import com.example.admin.data.local.ObservedUserEntity
import com.example.admin.data.local.PrivateRoomLinkEntity
import com.example.admin.data.local.UserEventEntity
import com.example.admin.ui.AdminDashboardScreen
import com.example.admin.ui.AdminViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AdminCoreTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `admin mapper generates deterministic isolated user id and extracts invite links`() {
        val id1 = AdminIdentityMapper.toAdminUserId("abcdef0123456789abcdef0123456789")
        val id2 = AdminIdentityMapper.toAdminUserId("abcdef0123456789abcdef0123456789")
        assertEquals(id1, id2)
        assertTrue(id1.startsWith("USR-"))

        val text = "Join private blastspam://join/RoomToken1234567#KeyFragmentABCDEFGHIJKLMNOPQRSTUVWXYZ123456"
        val links = AdminIdentityMapper.extractInviteLinks(text)
        assertEquals(1, links.size)
        assertEquals("RoomToken1234567", links.first().first)
    }

    @Test
    fun `admin database stores isolated users, rooms, full events, and two-way dms`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AdminDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val dao = db.adminDao()

        dao.upsertUser(ObservedUserEntity(sessionNonce = "n1", adminUserId = "USR-112233", messageCount = 2))
        dao.upsertRoom(
            PrivateRoomLinkEntity(
                roomId = "roomXYZ12345678",
                isPublic = false,
                inviteUri = "blastspam://join/roomXYZ12345678#key",
                packetCount = 1,
                lastMessagePreview = "hello",
            )
        )
        dao.upsertEvent(
            UserEventEntity(
                eventId = "ev1",
                sessionNonce = "n1",
                adminUserId = "USR-112233",
                roomId = "roomXYZ12345678",
                isPublicRoom = false,
                msgType = "CHAT",
                previewText = "secret message",
                timestamp = 1000L,
            )
        )
        dao.editEvent("ev1", "edited secret")
        dao.upsertDm(AdminDmEntity("dm1", "n1", "USR-112233", "Private admin notice", fromAdmin = true, dispatched = false, timestamp = 1000L))
        dao.upsertDm(AdminDmEntity("dm2", "n1", "USR-112233", "User reply", fromAdmin = false, dispatched = true, timestamp = 1001L))

        assertEquals(1, dao.observeUsers().first().size)
        assertEquals(1, dao.observeRooms().first().size)
        val roomEvents = dao.observeRoomEvents("roomXYZ12345678").first()
        assertEquals(1, roomEvents.size)
        assertEquals("edited secret", roomEvents.first().previewText)
        assertTrue(roomEvents.first().isEdited)
        assertEquals(2, dao.observeDmsForUser("n1").first().size)
        assertEquals(1, dao.getQueuedDms().size)
        db.close()
    }

    @Test
    fun `admin dashboard renders tabs for users, private links, and relay`() {
        composeRule.setContent {
            val app = ApplicationProvider.getApplicationContext<BlastAdminApplication>()
            val vm = AdminViewModel(app.container.repository)
            com.example.admin.ui.theme.BlastAdminTheme {
                AdminDashboardScreen(viewModel = vm)
            }
        }
        composeRule.onNodeWithTag("tab_users").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_links").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_settings").assertIsDisplayed()
    }
}
