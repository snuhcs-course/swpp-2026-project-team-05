package com.swpp.team5.frameless.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PublisherOrderingTest {
    @Test fun catalogAndSubscriptionsUseTheirOwnStableOrders() {
        val items = listOf(
            PublisherItem("mbc", "MBC", null, true, followOrder = 0),
            PublisherItem("yna", "연합뉴스", null, true, followOrder = 1),
            PublisherItem("donga", "동아일보", null, true),
            PublisherItem("a2", "ABC", null), PublisherItem("a", "abc", null),
            PublisherItem("kookmin", "국민일보", null),
            PublisherItem("decomposed", "ㄱㅏ", null)
        )
        val catalog = listOf("decomposed", "kookmin", "donga", "yna", "a", "a2", "mbc")
        assertEquals(catalog, items.orderedPublishers().map { it.code })
        assertEquals(catalog, items.reversed().orderedPublishers().map { it.code })
        assertEquals(listOf("mbc", "yna", "donga"), items.orderedPublishers(PublisherListFilter.SUBSCRIBED).map { it.code })
        assertEquals(listOf("donga", "yna", "mbc"), items.filter { it.isFollowed }
            .map { it.copy(followOrder = null) }.orderedPublishers(PublisherListFilter.SUBSCRIBED).map { it.code })
        assertEquals(emptyList<PublisherItem>(), items.map { it.copy(isFollowed = false) }
            .orderedPublishers(PublisherListFilter.SUBSCRIBED))
    }
}
