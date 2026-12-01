package com.wa.beastclient.ui.screens

import com.wa.beastclient.domain.appearance.DEFAULT_NAV_TAB_ORDER
import com.wa.beastclient.domain.appearance.HomeAppearanceConfig
import com.wa.beastclient.domain.appearance.deserializeHomeAppearance
import com.wa.beastclient.domain.appearance.homeAppearanceFromMap
import com.wa.beastclient.domain.appearance.homeAppearanceToMap
import com.wa.beastclient.domain.appearance.mergeNavTabSubset
import com.wa.beastclient.domain.appearance.moveNavTab
import com.wa.beastclient.domain.appearance.sanitizeNavTabOrder
import com.wa.beastclient.domain.appearance.sanitizeHiddenNavTabs
import com.wa.beastclient.domain.appearance.serializeHomeAppearance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class HomeNavCustomizationTest {

    @Test
    fun hidingTabsRemovesThemFromTabOrder() {
        val order = resolveHomeTabOrder(
            separateGroupsAndChats = true,
            separateChannelsTab = false,
            hiddenNavTabs = setOf(2, 5) // hide Communities and Calls
        )
        assertEquals(listOf(0, 4, 1, 3), order)
    }

    @Test
    fun hidingAllTabsFallsBackToChatsTab() {
        val order = resolveHomeTabOrder(
            separateGroupsAndChats = true,
            separateChannelsTab = false,
            hiddenNavTabs = setOf(0, 4, 1, 2, 5, 3)
        )
        assertEquals(listOf(0), order)
    }

    @Test
    fun sanitizeHiddenNavTabsNeverAllowsAllSevenTabsHidden() {
        val sanitized = sanitizeHiddenNavTabs(setOf(0, 4, 1, 6, 2, 5, 3, 99))
        assertFalse(0 in sanitized)
        assertFalse(99 in sanitized)
    }

    @Test
    fun serializeAndDeserializePreservesHiddenNavTabs() {
        val cfg = HomeAppearanceConfig(hiddenNavTabs = setOf(1, 2, 5))
        val raw = serializeHomeAppearance(cfg)
        val restored = deserializeHomeAppearance(raw)
        assertEquals(setOf(1, 2, 5), restored.hiddenNavTabs)
    }

    @Test
    fun tabOrderFollowsSavedOrder() {
        val order = resolveHomeTabOrder(
            separateGroupsAndChats = true,
            separateChannelsTab = false,
            navTabOrder = listOf(3, 5, 0, 4, 1, 6, 2)
        )
        assertEquals(listOf(3, 5, 0, 4, 1, 2), order)
    }

    @Test
    fun savedOrderSkipsGroupsWhenChatsAndGroupsAreMerged() {
        val order = resolveHomeTabOrder(
            separateGroupsAndChats = false,
            separateChannelsTab = true,
            hiddenNavTabs = setOf(5),
            navTabOrder = listOf(6, 4, 0, 1, 2, 5, 3)
        )
        assertEquals(listOf(6, 0, 1, 2, 3), order)
    }

    @Test
    fun sanitizeNavTabOrderDropsUnknownAndDuplicateIdsAndAppendsMissingOnes() {
        assertEquals(listOf(5, 0, 4, 1, 6, 2, 3), sanitizeNavTabOrder(listOf(5, 99, 5, 0)))
        assertEquals(DEFAULT_NAV_TAB_ORDER, sanitizeNavTabOrder(emptyList()))
    }

    @Test
    fun moveNavTabSwapsWithVisibleNeighbourAndSkipsHiddenTabs() {
        // Updates (1) and Channels (6) are hidden/unavailable, so Groups (4) moving later lands past them.
        val visible = listOf(0, 4, 2, 5, 3)
        val moved = moveNavTab(DEFAULT_NAV_TAB_ORDER, visible, tabId = 4, step = 1)
        assertEquals(listOf(0, 2, 1, 6, 4, 5, 3), moved)
        assertEquals(listOf(0, 2, 4, 5, 3), resolveHomeTabOrder(true, false, setOf(1), moved))
    }

    @Test
    fun moveNavTabAtEdgeKeepsOrder() {
        val visible = listOf(0, 1, 2, 5, 3)
        assertEquals(DEFAULT_NAV_TAB_ORDER, moveNavTab(DEFAULT_NAV_TAB_ORDER, visible, tabId = 0, step = -1))
        assertEquals(DEFAULT_NAV_TAB_ORDER, moveNavTab(DEFAULT_NAV_TAB_ORDER, visible, tabId = 3, step = 1))
    }

    @Test
    fun mergeNavTabSubsetKeepsTabsOutsideTheSubsetInPlace() {
        // Editor without Channels (6): reordering its rows must not move Channels.
        val merged = mergeNavTabSubset(DEFAULT_NAV_TAB_ORDER, listOf(3, 0, 4, 1, 2, 5))
        assertEquals(listOf(3, 0, 4, 6, 1, 2, 5), merged)
    }

    @Test
    fun navTabOrderSurvivesSaveAndSettingsExport() {
        val cfg = HomeAppearanceConfig(navTabOrder = listOf(5, 3, 0, 4, 1, 6, 2))
        assertEquals(cfg.navTabOrder, deserializeHomeAppearance(serializeHomeAppearance(cfg)).navTabOrder)
        assertEquals(cfg.navTabOrder, homeAppearanceFromMap(homeAppearanceToMap(cfg)).navTabOrder)
    }

    @Test
    fun configsSavedBeforeReorderingUseDefaultOrder() {
        val legacy = "layoutPreset=ios_inspired\nhiddenNavTabs=2"
        val restored = deserializeHomeAppearance(legacy)
        assertEquals(DEFAULT_NAV_TAB_ORDER, restored.navTabOrder)
        assertEquals(setOf(2), restored.hiddenNavTabs)
    }
}
