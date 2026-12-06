package io.github.l1zerox.pandora

import org.junit.Assert.*
import org.junit.Test

class MusicQueueTest {
    @Test fun upcomingFollowsThePlayersOrderAndStopsAfterOneCycle() {
        val shuffledCycle=mapOf(2 to 0,0 to 4,4 to 3,3 to 1,1 to 2)
        assertEquals(listOf(0,4,3,1),upcomingQueueIndices(5,2) { shuffledCycle.getValue(it) })
        assertEquals(listOf(3,4),upcomingQueueIndices(5,2) { it+1 })
        assertEquals(emptyList<Int>(),upcomingQueueIndices(5,4) { -1 })
        assertEquals(emptyList<Int>(),upcomingQueueIndices(0,0) { error("Empty player has no next item") })
    }

    @Test fun editingNormalUpcomingLeavesHistoryAndCurrentInPlace() {
        assertEquals(listOf(0,1,4,2,3),applyMoves(5,1,listOf(2,3,4),listOf(4,2,3)))
        assertEquals(emptyList<MusicQueueMove>(),musicQueueMoves(4,1,listOf(2,3),listOf(2,3)))
    }

    @Test fun shuffledAndWrappedItemsCanMoveAfterThePlayingTrackWithoutMovingIt() {
        assertEquals(listOf(1,3,2,4,0,5),applyMoves(6,2,listOf(5,0,4),listOf(4,0,5)))
        assertEquals(listOf(3,0,4,1,2),applyMoves(5,3,listOf(4,0,1,2),listOf(0,4,1,2)))
        // A shuffled order can become the existing physical order without any move calls.
        assertEquals(emptyList<MusicQueueMove>(),musicQueueMoves(3,0,listOf(2,1),listOf(1,2)))
    }

    @Test fun invalidDraftsCannotMoveTheCurrentTrackOrDropQueueItems() {
        assertNull(musicQueueMoves(4,1,listOf(1,2),listOf(2,1)))
        assertNull(musicQueueMoves(4,1,listOf(2,3),listOf(2,2)))
        assertNull(musicQueueMoves(4,1,listOf(2,3),listOf(3)))
        assertNull(musicQueueMoves(4,1,listOf(2,4),listOf(4,2)))
    }

    @Test fun editingShuffledTailPreservesHistoryAndCurrentSlot() {
        val shuffled=listOf(5,1,4,0,2,3)
        assertArrayEquals(intArrayOf(5,1,4,3,0,2),
            editedShuffleOrder(shuffled,4,listOf(0,2,3),listOf(3,0,2)))
    }

    @Test fun repeatAllReordersAcrossTheWrapWithoutChangingTheCycleBoundary() {
        val shuffled=listOf(2,0,4,3,1)
        assertArrayEquals(intArrayOf(1,2,4,0,3),
            editedShuffleOrder(shuffled,4,listOf(3,1,2,0),listOf(0,3,1,2)))
    }

    @Test fun repeatedEditsApplyToTheNewPermutation() {
        val shuffled=listOf(2,0,3,1)
        val first=editedShuffleOrder(shuffled,2,listOf(0,3,1),listOf(1,0,3))!!
        val second=editedShuffleOrder(first.toList(),2,listOf(1,0,3),listOf(0,1,3))!!
        assertArrayEquals(intArrayOf(2,0,1,3),second)
    }

    @Test fun staleAndMalformedShuffleDraftsAreRejected() {
        val shuffled=listOf(2,0,3,1)
        assertNull(editedShuffleOrder(shuffled,2,listOf(1,0,3),listOf(0,1,3)))
        assertNull(editedShuffleOrder(shuffled,0,listOf(3,1),listOf(3,3)))
        assertNull(editedShuffleOrder(shuffled,0,listOf(3,1),listOf(0,1)))
        assertNull(editedShuffleOrder(shuffled,-1,emptyList(),emptyList()))
        assertNull(editedShuffleOrder(listOf(0,0,1),0,listOf(1),listOf(1)))
    }

    private fun applyMoves(count: Int, current: Int, upcoming: List<Int>, desired: List<Int>): List<Int> {
        val items=(0 until count).toMutableList()
        requireNotNull(musicQueueMoves(count,current,upcoming,desired)).forEach { (from,to) ->
            assertNotEquals(current,items[from])
            items.add(to,items.removeAt(from))
        }
        return items
    }
}
