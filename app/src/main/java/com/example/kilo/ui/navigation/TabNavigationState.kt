package com.example.kilo.ui.navigation

import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf
import com.example.kilo.models.MainTab
import com.example.kilo.models.ScreenNav

/**
 * Per-tab back stack preservation for Kilo navigation architecture.
 *
 * Preserves navigation state independently for each of the 7 tabs, allowing
 * users to navigate between tabs without losing their position in each.
 *
 * This is an enhanced version that provides additional back stack management
 * capabilities beyond the basic TabBackStack.
 *
 * Usage:
 * ```kotlin
 * val navState = remember { TabNavigationState() }
 *
 * // When selecting a tab
 * navState.selectTab(MainTab.HOME)
 *
 * // When pushing a screen
 * navState.push(ScreenNav.ARTIST_DETAIL)
 *
 * // When popping
 * val previous = navState.pop()
 * ```
 */
@Stable
class TabNavigationState {

    // Current selected tab
    private var currentTab: MainTab = MainTab.HOME
        private set

    // Back stack for each tab
    private val backStacks: MutableMap<MainTab, MutableList<ScreenNav>> = mutableMapOf()

    // Initialize all tab stacks with their root screen
    init {
        MainTab.all.forEach { tab ->
            backStacks[tab] = mutableStateListOf(tab.screenNav)
        }
    }

    /**
     * Gets the current selected tab.
     */
    fun getCurrentTab(): MainTab = currentTab

    /**
     * Gets a snapshot of all screen entries in the current tab's back stack.
     * Bottom-first ordering.
     */
    val currentBackStack: List<ScreenNav> get() = backStacks[currentTab]!!.toList()

    /**
     * Pushes a screen onto the current tab's back stack.
     */
    fun push(screen: ScreenNav) {
        val stack = backStacks[currentTab] ?: return
        if (stack.lastOrNull() != screen) {
            stack.add(screen)
        }
    }

    /**
     * Pops the top screen from the current tab's back stack.
     * Returns null if at root (no pop possible).
     */
    fun pop(): ScreenNav? {
        val stack = backStacks[currentTab]
        if (stack != null && stack.size > 1) {
            return stack.removeAt(stack.lastIndex)
        }
        return null
    }

    /**
     * Selects a tab. Saves current position and restores saved position for the new tab.
     */
    fun selectTab(tab: MainTab) {
        if (tab == currentTab) return
        currentTab = tab
    }

    /**
     * Gets the current screen (top of stack) for the specified tab.
     */
    fun getCurrentScreen(tab: MainTab = currentTab): ScreenNav {
        return backStacks[tab]?.lastOrNull() ?: tab.screenNav
    }

    /**
     * Gets the complete back stack for a specific tab.
     */
    fun getBackStack(tab: MainTab): List<ScreenNav> {
        return backStacks[tab]?.toList() ?: listOf(tab.screenNav)
    }

    /**
     * Checks if back stack can pop (not at root).
     */
    fun canPop(tab: MainTab = currentTab): Boolean {
        return backStacks[tab]?.size ?: 1 > 1
    }

    /**
     * Clears the back stack for a specific tab and resets to root.
     */
    fun clear(tab: MainTab = currentTab) {
        val stack = backStacks[tab] ?: return
        stack.clear()
        stack.add(tab.screenNav)
    }

    /**
     * Clears all tab back stacks.
     */
    fun clearAll() {
        backStacks.forEach { (tab, stack) ->
            stack.clear()
            stack.add(tab.screenNav)
        }
    }

    /**
     * Jumps to a specific screen in the current tab's back stack,
     * removing all screens above it.
     */
    fun navigateTo(screen: ScreenNav) {
        val stack = backStacks[currentTab] ?: return
        val index = stack.indexOf(screen)
        if (index >= 0) {
            while (stack.size > index + 1) {
                stack.removeAt(stack.lastIndex)
            }
        } else {
            // Screen not in stack, push it
            push(screen)
        }
    }

    /**
     * Checks if a screen exists anywhere in the current tab's back stack.
     */
    fun contains(screen: ScreenNav): Boolean {
        return backStacks[currentTab]?.contains(screen) ?: false
    }

    /**
     * Gets the back stack entry at a specific index (0 = root, last = top).
     */
    fun getEntry(index: Int, tab: MainTab = currentTab): ScreenNav? {
        val stack = backStacks[tab] ?: return null
        return if (index in stack.indices) stack[index] else null
    }

    /**
     * Gets the depth (number of screens) in the current tab's back stack.
     */
    fun getDepth(tab: MainTab = currentTab): Int {
        return backStacks[tab]?.size ?: 1
    }

    /**
     * Serializes current back stack state for persistence.
     */
    fun serializeState(): Map<MainTab, List<ScreenNav>> {
        return backStacks.mapValues { it.value.toList() }
    }

    /**
     * Restores the back stack for all tabs to a specific state.
     * Used for process death restoration.
     */
    fun restoreStacks(stacks: Map<MainTab, List<ScreenNav>>) {
        stacks.forEach { (tab, screens) ->
            backStacks[tab]?.clear()
            backStacks[tab]?.addAll(screens)
        }
    }

    /**
     * Checks if a screen exists in any tab's back stack.
     */
    fun containsInAnyStack(screen: ScreenNav): Boolean {
        return backStacks.values.any { it.contains(screen) }
    }

    /**
     * Finds which tab contains a specific screen in its back stack.
     */
    fun findTabContaining(screen: ScreenNav): MainTab? {
        return backStacks.entries.find { it.value.contains(screen) }?.key
    }

    /**
     * Gets the current back stack for the specified tab.
     */
    fun getCurrentBackStack(tab: MainTab = currentTab): List<ScreenNav> {
        return backStacks[tab]?.toList() ?: listOf(tab.screenNav)
    }
}