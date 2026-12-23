package com.yplay.player.ui.state

import com.yplay.player.ui.icons.MainNavTab

/**
 * Exact screen location snapshot used by [NavHistoryStack] so Back always returns
 * to the precise tab, sub-screen, and Settings page where the user left off.
 */
data class NavEntry(
    val tab: MainNavTab,
    val subScreen: SubScreen = SubScreen.NONE,
    val settingsSubPage: SettingsSubPage = SettingsSubPage.ROOT,
    val playlistId: String? = null
)

/**
 * Pure Kotlin bounded navigation history stack replacing fragmented per-tab/settings stacks.
 * Keeps push/pop semantics deterministic and directly unit-testable on JVM.
 */
class NavHistoryStack(private val maxEntries: Int = 32) {
    private val history = ArrayDeque<NavEntry>()
    private val lastByTab = mutableMapOf<MainNavTab, NavEntry>()

    val isNotEmpty: Boolean
        get() = history.isNotEmpty()

    val size: Int
        get() = history.size

    fun snapshotForTab(tab: MainNavTab): NavEntry? = lastByTab[tab]

    fun recordTransition(current: NavEntry, target: NavEntry): Boolean {
        if (current == target) return false
        lastByTab[current.tab] = current
        lastByTab[target.tab] = target
        if (history.lastOrNull() != current) {
            history.addLast(current)
            while (history.size > maxEntries) {
                history.removeFirst()
            }
        }
        return true
    }

    fun popPrevious(current: NavEntry): NavEntry? {
        while (history.isNotEmpty() && history.lastOrNull() == current) {
            history.removeLast()
        }
        val prev = history.removeLastOrNull() ?: return null
        lastByTab[prev.tab] = prev
        return prev
    }

    fun resetTabToRoot(tab: MainNavTab) {
        lastByTab[tab] = NavEntry(tab = tab)
        // Drop intermediate sub-pages belonging to this tab so Back doesn't bounce back into cleared pages
        val filtered = history.filterNot {
            it.tab == tab && (it.subScreen != SubScreen.NONE || it.settingsSubPage != SettingsSubPage.ROOT)
        }
        history.clear()
        history.addAll(filtered)
    }

    fun peekLast(): NavEntry? = history.lastOrNull()
}
