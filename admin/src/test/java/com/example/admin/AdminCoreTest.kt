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
    fun `admin database stores isolated users, view-only links, and dms`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AdminDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val dao = db.adminDao()

        dao.upsertUser(ObservedUserEntity(sessionNonce = "n1", adminUserId = "USR-112233", messageCount = 2))
        dao.upsertPrivateLink(PrivateRoomLinkEntity(roomId = "roomXYZ12345678", inviteUri = "blastspam://join/roomXYZ12345678#key"))
        dao.upsertDm(AdminDmEntity("dm1", "n1", "USR-112233", "Private admin notice", dispatched = false, timestamp = 1000L))

        assertEquals(1, dao.observeUsers().first().size)
        assertEquals(1, dao.observePrivateLinks().first().size)
        assertEquals(1, dao.observeDmsForUser("n1").first().size)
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
