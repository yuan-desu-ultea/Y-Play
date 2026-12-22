package com.yplay.player.twins

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TwinsAuthPrivacyTest {

    @Test
    fun pendingOrBlockedFriend_neverExposesUserIdOrPartyInvite() {
        val pending = TwinsFriend(internalUid = "uuid-secret-123", displayName = "Arjun", status = TwinsFriendStatus.PENDING)
        val blocked = TwinsFriend(internalUid = "uuid-secret-456", displayName = "Spam", status = TwinsFriendStatus.BLOCKED)

        assertNull(pending.visibleUserIdOrNull())
        assertFalse(pending.canInviteToParty())
        assertNull(blocked.visibleUserIdOrNull())
        assertFalse(blocked.canInviteToParty())
    }

    @Test
    fun acceptedFriend_exposesNamePfpInitialsAndCanInvite() {
        val friend = TwinsFriend(
            internalUid = "uuid-friend-789",
            displayName = "Riya",
            avatarUrl = "https://example.com/riya.jpg",
            status = TwinsFriendStatus.ACCEPTED
        )

        assertEquals("uuid-friend-789", friend.visibleUserIdOrNull())
        assertEquals("R", friend.initials)
        assertTrue(friend.canInviteToParty())
    }

    @Test
    fun emailValidator_acceptsValidAndRejectsMalformed() {
        assertTrue(TwinsAuthStore.isValidEmail("user@example.com"))
        assertFalse(TwinsAuthStore.isValidEmail("not-an-email"))
        assertFalse(TwinsAuthStore.isValidEmail(""))
    }

    @Test
    fun outgoingPendingFriend_isMarkedNotIncoming() {
        val outgoing = TwinsFriend(
            internalUid = "uuid-out-1",
            displayName = "Sent request",
            status = TwinsFriendStatus.PENDING,
            isIncoming = false
        )
        assertFalse(outgoing.isIncoming)
        assertNull(outgoing.visibleUserIdOrNull())
        assertFalse(outgoing.canInviteToParty())
    }
}
