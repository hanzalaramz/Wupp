package com.wa.beastclient.ui.screens

import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.registerOnLayoutRectChanged
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireLayoutCoordinates

/**
 * Where a message's bubble is on screen, for the menu that opens beside it on a long-press.
 *
 * Bubbles only leave their name here. Nothing is measured or stored while the chat scrolls: the
 * position is looked up when a menu opens, and only that one bubble is followed until it closes.
 * Every bubble used to report its position on every frame it moved.
 */
@Stable
internal class BubbleSpots {
    private val bubbles = HashMap<String, BubbleSpotNode>()
    private val followed = mutableStateOf<Rect?>(null)
    private var followedId: String? = null

    /** The followed bubble, in the coordinates of the whole window. Null while it isn't on screen. */
    val spot: State<Rect?> get() = followed

    fun shapeOf(id: String): Shape? = bubbles[id]?.shape

    fun follow(id: String) {
        if (followedId == id) return
        followedId?.let { stopFollowing(it) }
        followedId = id
        bubbles[id]?.follow()
    }

    fun stopFollowing(id: String) {
        if (followedId != id) return
        bubbles[id]?.unfollow()
        followedId = null
        followed.value = null
    }

    internal fun add(bubble: BubbleSpotNode) {
        bubbles[bubble.id] = bubble
        if (bubble.id == followedId) bubble.follow()
    }

    /** The last place stays known, so a menu doesn't jump when its bubble scrolls off. */
    internal fun remove(bubble: BubbleSpotNode) {
        bubble.unfollow()
        if (bubbles[bubble.id] === bubble) bubbles.remove(bubble.id)
    }

    internal fun moved(bubble: BubbleSpotNode, bounds: Rect) {
        if (bubble.id == followedId) followed.value = bounds
    }
}

/** Lets [spots] find this bubble by its message. */
internal fun Modifier.bubbleSpot(spots: BubbleSpots?, id: String, shape: Shape): Modifier =
    if (spots == null) this else then(BubbleSpotElement(spots, id, shape))

private data class BubbleSpotElement(val spots: BubbleSpots, val id: String, val shape: Shape) :
    ModifierNodeElement<BubbleSpotNode>() {
    override fun create() = BubbleSpotNode(spots, id, shape)
    override fun update(node: BubbleSpotNode) = node.update(spots, id, shape)
}

internal class BubbleSpotNode(private var spots: BubbleSpots, id: String, shape: Shape) : Modifier.Node() {
    var id = id
        private set
    var shape = shape
        private set
    private var following: DelegatableNode.RegistrationHandle? = null

    override fun onAttach() = spots.add(this)

    override fun onDetach() = spots.remove(this)

    fun update(spots: BubbleSpots, id: String, shape: Shape) {
        this.shape = shape
        if (spots === this.spots && id == this.id) return
        this.spots.remove(this)
        this.spots = spots
        this.id = id
        spots.add(this)
    }

    fun follow() {
        if (following != null) return
        val coordinates = requireLayoutCoordinates()
        if (coordinates.isAttached) spots.moved(this, coordinates.boundsInRoot())
        following = registerOnLayoutRectChanged(throttleMillis = 0, debounceMillis = 0) {
            val now = requireLayoutCoordinates()
            if (now.isAttached) spots.moved(this, now.boundsInRoot())
        }
    }

    fun unfollow() {
        following?.unregister()
        following = null
    }
}
