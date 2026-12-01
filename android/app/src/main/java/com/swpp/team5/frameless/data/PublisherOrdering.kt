package com.swpp.team5.frameless.data

import java.text.Normalizer
import java.util.Locale

internal enum class PublisherListFilter { ALL, SUBSCRIBED }

private fun PublisherItem.normalizedName(): String =
    Normalizer.normalize(name, Normalizer.Form.NFKC).trim().lowercase(Locale.ROOT)

private val publisherNameOrder = compareBy<PublisherItem>(
    { publisher -> publisher.normalizedName().firstOrNull().let { it !in '가'..'힣' && it !in 'ㄱ'..'ㅣ' } },
    { it.normalizedName() },
    { it.code }
)

internal fun List<PublisherItem>.orderedPublishers(
    filter: PublisherListFilter = PublisherListFilter.ALL
): List<PublisherItem> = when (filter) {
    PublisherListFilter.ALL -> sortedWith(publisherNameOrder)
    PublisherListFilter.SUBSCRIBED -> filter { it.isFollowed }.sortedWith(
        compareBy<PublisherItem> { it.followOrder ?: Int.MAX_VALUE }.then(publisherNameOrder)
    )
}
