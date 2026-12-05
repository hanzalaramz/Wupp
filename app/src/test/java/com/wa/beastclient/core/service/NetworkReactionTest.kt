package com.wa.beastclient.core.service

import org.junit.Assert.assertEquals
import org.junit.Test

class NetworkReactionTest {

    private fun decide(
        switched: Boolean,
        connected: Boolean,
        skip: Boolean = false,
        sinceLastReactionMs: Long = 60_000L
    ) = WaRealtimeService.decideNetworkReaction(
        switched = switched,
        connected = connected,
        skipBackgroundReconnect = skip,
        sinceLastReactionMs = sinceLastReactionMs
    )

    @Test
    fun switchingNetworksWhileConnectedReconnectsOnTheNewOne() {
        assertEquals(NetworkReaction.RECONNECT_ON_NEW_NETWORK, decide(switched = true, connected = true))
    }

    @Test
    fun theSameNetworkComingBackLeavesALiveLinkAlone() {
        assertEquals(NetworkReaction.NONE, decide(switched = false, connected = true))
    }

    @Test
    fun aNetworkComingBackWhileDisconnectedResetsTheSocket() {
        assertEquals(NetworkReaction.RESET_SOCKET, decide(switched = false, connected = false))
        assertEquals(NetworkReaction.RESET_SOCKET, decide(switched = true, connected = false))
    }

    @Test
    fun offlineModeOrABanBackoffNeverReconnects() {
        assertEquals(NetworkReaction.NONE, decide(switched = true, connected = true, skip = true))
        assertEquals(NetworkReaction.NONE, decide(switched = false, connected = false, skip = true))
    }

    @Test
    fun aFlappingNetworkWaitsOutTheGap() {
        val justNow = WaRealtimeService.NETWORK_REACTION_GAP_MS - 1
        assertEquals(NetworkReaction.NONE, decide(switched = true, connected = true, sinceLastReactionMs = justNow))
        assertEquals(NetworkReaction.NONE, decide(switched = false, connected = false, sinceLastReactionMs = justNow))
        assertEquals(
            NetworkReaction.RECONNECT_ON_NEW_NETWORK,
            decide(switched = true, connected = true, sinceLastReactionMs = WaRealtimeService.NETWORK_REACTION_GAP_MS)
        )
    }
}
