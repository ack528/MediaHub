package com.localtg.data

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class ViewerFeedTest {
    private fun item(id: String) = Item(id, "group", id, "jpg", "photo")

    @Test fun paginationKeepsMixedItemsAndDeduplicates() = runBlocking {
        var page = 0
        val feed = ViewerFeed(listOf(item("1"))) { _, _ ->
            if (page++ == 0) listOf(item("1"), item("2").copy(type = "video")) to "next"
            else listOf(item("3")) to null
        }
        assertTrue(feed.loadMore()); assertFalse(feed.exhausted)
        assertTrue(feed.loadMore()); assertTrue(feed.exhausted)
        assertEquals(listOf("1", "2", "3"), feed.items.map { it.id })
        assertEquals("video", feed.items[1].type)
        assertFalse(feed.loadMore()); assertEquals(2, page)
    }

    @Test fun cancellationDoesNotExhaustFeed() = runBlocking {
        var cancel = true
        val feed = ViewerFeed(listOf(item("1"))) { _, _ ->
            if (cancel) throw CancellationException("left viewer")
            listOf(item("2")) to null
        }
        try { feed.loadMore(); fail("cancellation swallowed") } catch (_: CancellationException) { }
        assertFalse(feed.exhausted)
        cancel = false; assertTrue(feed.loadMore()); assertTrue(feed.exhausted)
    }

    @Test fun simultaneousPrefetchAndAdvanceSerializePages() = runBlocking {
        var page = 1
        var active = 0
        val feed = ViewerFeed(listOf(item("0"))) { _, _ ->
            active++; assertEquals(1, active); delay(10)
            val next = page++; active--
            listOf(item(next.toString())) to if (next < 2) "next" else null
        }
        awaitAll(async { feed.loadMore() }, async { feed.loadMore() })
        assertEquals(listOf("0", "1", "2"), feed.items.map { it.id })
        assertTrue(feed.exhausted)
    }

    @Test fun loadBeforePrependsUntilHeadAndKeepsRank() = runBlocking {
        var calls = 0
        val feed = ViewerFeed(listOf(item("5"), item("6")), prevLoader = { cursor, firstId ->
            calls++
            if (cursor == null) { assertEquals("5", firstId); listOf(item("3"), item("4"), item("5")) to "p1" }
            else { assertEquals("p1", cursor); listOf(item("1"), item("2"), item("3")) to null }
        })
        assertFalse(feed.headExhausted)
        assertNull(feed.rankOf(0))
        feed.noteRank("5", 4, 10)
        assertEquals(4, feed.rankOf(0)); assertEquals(10, feed.total)
        assertEquals(2, feed.loadBefore()) // "5" 已经在里面,只插入 3、4
        assertEquals(listOf("3", "4", "5", "6"), feed.items.map { it.id })
        assertEquals(2, feed.rankOf(0)) // 插到前面以后,按记下的那一项换算
        assertEquals(2, feed.loadBefore()) // "3" 重复,只插入 1、2
        assertEquals(listOf("1", "2", "3", "4", "5", "6"), feed.items.map { it.id })
        assertTrue(feed.headExhausted)
        assertEquals(0, feed.loadBefore()); assertEquals(2, calls)
        assertEquals(0, feed.rankOf(0))
    }

    @Test fun loadBeforeFailureCanRetry() = runBlocking {
        var fail = true
        val feed = ViewerFeed(listOf(item("2")), onLoadError = {}, prevLoader = { _, _ ->
            if (fail) throw java.io.IOException("offline") else listOf(item("1")) to null
        })
        assertEquals(-1, feed.loadBefore()); assertFalse(feed.headExhausted)
        fail = false
        var applied: List<Item>? = null
        assertEquals(1, feed.loadBefore { applied = it; feed.items.addAll(0, it) })
        assertEquals(listOf("1"), applied?.map { it.id })
        assertEquals(listOf("1", "2"), feed.items.map { it.id }); assertTrue(feed.headExhausted)
    }
}
