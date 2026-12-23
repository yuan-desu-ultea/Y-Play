package com.yplay.player.ui.state

import com.yplay.player.ui.icons.MainNavTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NavHistoryStackTest {

    @Test
    fun nestedSettingsBack_restoresExactPreviousSubPage() {
        val stack = NavHistoryStack()
        val root = NavEntry(MainNavTab.SETTINGS, settingsSubPage = SettingsSubPage.ROOT)
        val network = NavEntry(MainNavTab.SETTINGS, settingsSubPage = SettingsSubPage.NETWORK)
        val streaming = NavEntry(MainNavTab.SETTINGS, settingsSubPage = SettingsSubPage.STREAMING)

        stack.recordTransition(root, network)
        stack.recordTransition(network, streaming)

        assertEquals(network, stack.popPrevious(streaming))
        assertEquals(root, stack.popPrevious(network))
        assertNull(stack.popPrevious(root))
    }

    @Test
    fun crossTabFromSettingsSubPage_returnsDirectlyToSettingsSubPage() {
        val stack = NavHistoryStack()
        val settingsNet = NavEntry(MainNavTab.SETTINGS, settingsSubPage = SettingsSubPage.NETWORK)
        val homeProfile = NavEntry(MainNavTab.HOME, subScreen = SubScreen.PROFILE)

        stack.recordTransition(settingsNet, homeProfile)

        assertEquals(settingsNet, stack.popPrevious(homeProfile))
        assertEquals(SettingsSubPage.NETWORK, stack.snapshotForTab(MainNavTab.SETTINGS)?.settingsSubPage)
    }

    @Test
    fun homeLibraryToStream_popsBackInExactOrder() {
        val stack = NavHistoryStack()
        val home = NavEntry(MainNavTab.HOME, subScreen = SubScreen.NONE)
        val library = NavEntry(MainNavTab.HOME, subScreen = SubScreen.LIBRARY)
        val stream = NavEntry(MainNavTab.STREAM, subScreen = SubScreen.NONE)

        stack.recordTransition(home, library)
        stack.recordTransition(library, stream)

        assertEquals(library, stack.popPrevious(stream))
        assertEquals(home, stack.popPrevious(library))
    }

    @Test
    fun duplicateConsecutivePush_isIgnoredAndStackIsBounded() {
        val stack = NavHistoryStack(maxEntries = 4)
        val a = NavEntry(MainNavTab.HOME, subScreen = SubScreen.NONE)
        val b = NavEntry(MainNavTab.HOME, subScreen = SubScreen.LIBRARY)
        val c = NavEntry(MainNavTab.HOME, subScreen = SubScreen.PLAYLISTS)
        val d = NavEntry(MainNavTab.HOME, subScreen = SubScreen.DOWNLOADS)
        val e = NavEntry(MainNavTab.STREAM, subScreen = SubScreen.NONE)
        val f = NavEntry(MainNavTab.SETTINGS, settingsSubPage = SettingsSubPage.AUDIO)

        assertTrue(stack.recordTransition(a, b))
        assertTrue(!stack.recordTransition(b, b))
        stack.recordTransition(b, c)
        stack.recordTransition(c, d)
        stack.recordTransition(d, e)
        stack.recordTransition(e, f)

        assertTrue(stack.size <= 4)
        assertEquals(e, stack.popPrevious(f))
    }

    @Test
    fun resetTabToRoot_clearsIntermediateSubPagesForThatTab() {
        val stack = NavHistoryStack()
        val home = NavEntry(MainNavTab.HOME)
        val settingsRoot = NavEntry(MainNavTab.SETTINGS, settingsSubPage = SettingsSubPage.ROOT)
        val settingsNet = NavEntry(MainNavTab.SETTINGS, settingsSubPage = SettingsSubPage.NETWORK)
        val settingsAudio = NavEntry(MainNavTab.SETTINGS, settingsSubPage = SettingsSubPage.AUDIO)

        stack.recordTransition(home, settingsRoot)
        stack.recordTransition(settingsRoot, settingsNet)
        stack.recordTransition(settingsNet, settingsAudio)
        stack.resetTabToRoot(MainNavTab.SETTINGS)

        assertEquals(SettingsSubPage.ROOT, stack.snapshotForTab(MainNavTab.SETTINGS)?.settingsSubPage)
        // Resetting Settings to ROOT drops Network/Audio so pressing Back from ROOT returns straight to Home
        assertEquals(home, stack.popPrevious(settingsRoot))
        assertNull(stack.popPrevious(home))
    }
}
