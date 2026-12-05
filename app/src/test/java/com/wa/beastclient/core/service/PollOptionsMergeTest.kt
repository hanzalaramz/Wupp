package com.wa.beastclient.core.service

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Options people add to a poll must never be lost, whichever copy of the poll arrives first. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PollOptionsMergeTest {

    @Test
    fun nothingStoredKeepsTheIncomingList() {
        assertEquals(listOf("Yes", "No"), mergePollOptions(listOf("Yes", "No"), null))
    }

    @Test
    fun anAddedOptionSurvivesTheOriginalPollArrivingLater() {
        val stored = """["Yes","No","Maybe"]"""
        assertEquals(listOf("Yes", "No", "Maybe"), mergePollOptions(listOf("Yes", "No"), stored))
    }

    @Test
    fun theFullListKeepsItsOrderAndHasNoDuplicates() {
        val stored = """["Yes","No"]"""
        assertEquals(listOf("Yes", "No", "Maybe"), mergePollOptions(listOf("Yes", "No", "Maybe"), stored))
    }

    @Test
    fun aBrokenStoredCopyIsIgnored() {
        assertEquals(listOf("Yes", "No"), mergePollOptions(listOf("Yes", "No"), "not json"))
    }
}
