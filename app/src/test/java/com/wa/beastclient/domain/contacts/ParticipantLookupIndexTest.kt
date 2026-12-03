package com.wa.beastclient.domain.contacts

import com.wa.beastclient.ui.ResolvedParticipantUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap

/**
 * The member lookups behind group headers and group info. They used to scan the whole LID->phone
 * map once per member, which froze the app in big groups (ANR in 1.1.0).
 */
class ParticipantLookupIndexTest {

    private val ownPn = "923001234567@s.whatsapp.net"
    private val ownLid = "11112222333344@lid"

    private fun bigAliasMap(entries: Int): ConcurrentHashMap<String, String> {
        val map = ConcurrentHashMap<String, String>()
        for (i in 0 until entries) {
            map["${100000000000000L + i}@lid"] = "${920000000000L + i}@s.whatsapp.net"
        }
        return map
    }

    @Test
    fun selfIsFoundThroughAnotherLidThatMapsToMyNumber() {
        val otherLid = "99998888777766@lid"
        val map = bigAliasMap(500).apply { put(otherLid, ownPn) }
        assertTrue(ParticipantDisplayResolver.isSelfParticipant(otherLid, ownJid = ownPn, lidToPn = map))
        assertTrue(ParticipantDisplayResolver.isSelfParticipant("99998888777766:3@lid", ownJid = ownPn, lidToPn = map))
        assertFalse(ParticipantDisplayResolver.isSelfParticipant("100000000000007@lid", ownJid = ownPn, lidToPn = map))
    }

    @Test
    fun newAndChangedAliasesAreSeenRightAway() {
        val map = bigAliasMap(100)
        val lateLid = "55554444333322@lid"
        assertFalse(ParticipantDisplayResolver.isSelfParticipant(lateLid, ownJid = ownPn, ownLid = ownLid, lidToPn = map))

        // Added later (size changes).
        map[lateLid] = ownPn
        assertTrue(ParticipantDisplayResolver.isSelfParticipant(lateLid, ownJid = ownPn, ownLid = ownLid, lidToPn = map))

        // Re-pointed to someone else (same size): the service invalidates the index.
        map[lateLid] = "920000000099@s.whatsapp.net"
        ParticipantDisplayResolver.invalidateIdIndexes()
        assertFalse(ParticipantDisplayResolver.isSelfParticipant(lateLid, ownJid = ownPn, ownLid = ownLid, lidToPn = map))
    }

    @Test
    fun altJidComesFromTheReverseIndex() {
        val map = bigAliasMap(1000)
        val pn = "920000000042@s.whatsapp.net"
        assertEquals("100000000000042@lid", ParticipantDisplayResolver.resolveAltJid(pn, pn, null, map))
        assertEquals("", ParticipantDisplayResolver.resolveAltJid("929999999999@s.whatsapp.net", "929999999999@s.whatsapp.net", null, map))
    }

    @Test
    fun metaIsFoundByAlternateIdAndNumberInMapOrder() {
        val first = ResolvedParticipantUi(jid = "a@lid", altJid = "923330000001@s.whatsapp.net", pushName = "First")
        val second = ResolvedParticipantUi(jid = "b@lid", altJid = "923330000001:2@s.whatsapp.net", pushName = "Second")
        val meta = linkedMapOf("a@lid" to first, "b@lid" to second)
        assertSame(first, ParticipantDisplayResolver.lookupMeta("923330000001@s.whatsapp.net", meta))
        // Matches by bare number on another server too.
        assertSame(first, ParticipantDisplayResolver.lookupMeta("923330000001@c.us", meta))
        assertEquals(null, ParticipantDisplayResolver.lookupMeta("923330000009@s.whatsapp.net", meta))
    }

    @Test
    fun bigGroupLookupsStayFast() {
        val map = bigAliasMap(50_000)
        val members = (0 until 1_000).map { "${100000000000000L + it * 37}@lid" }
        val meta = members.associateWith { ResolvedParticipantUi(jid = it, altJid = map[it].orEmpty()) }
        // Warm up once (builds the indexes), then time a full pass like a header refresh.
        members.forEach { ParticipantDisplayResolver.isSelfParticipant(it, ownJid = ownPn, ownLid = ownLid, lidToPn = map) }
        val start = System.nanoTime()
        repeat(5) {
            members.forEach { jid ->
                val m = ParticipantDisplayResolver.lookupMeta(jid, meta, map)
                val canonical = ParticipantDisplayResolver.resolveCanonicalJid(jid, m, map)
                ParticipantDisplayResolver.resolveAltJid(jid, canonical, m, map)
                ParticipantDisplayResolver.isSelfParticipant(jid, m?.altJid.orEmpty(), ownPn, ownLid, map)
            }
        }
        val ms = (System.nanoTime() - start) / 1_000_000
        // Was minutes on a phone before (1,000 members x 50,000 aliases per pass). Generous bound for slow CI.
        assertTrue("5 passes over 1,000 members took ${ms}ms", ms < 1_500)
    }
}
