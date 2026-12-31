package net.matsudamper.allintoolscreensaver.feature.slideshow

/** 画像の向きの読み込みを必要な分だけに抑えるため、表示位置の周辺のページだけを順に組み立てる */
class SlideshowPages<T> private constructor(
    private val order: List<T>,
    private val pairsPortrait: Boolean,
    private val pages: Map<Int, List<T>>,
    private val forwardQueue: List<T>,
    private val backwardQueue: List<T>,
) {
    constructor(order: List<T>) : this(
        order = order,
        pairsPortrait = false,
        pages = mapOf(),
        forwardQueue = order,
        backwardQueue = order.reversed(),
    )

    fun getImages(pageIndex: Int): List<T> = pages[pageIndex].orEmpty()

    fun withOrder(newOrder: List<T>): SlideshowPages<T> {
        val pagedImages = pages.values.flatten().toSet()
        val remaining = newOrder.filterNot { it in pagedImages }
        return SlideshowPages(
            order = newOrder,
            pairsPortrait = pairsPortrait,
            pages = pages,
            forwardQueue = remaining,
            backwardQueue = remaining.reversed(),
        )
    }

    /** 足りないページを1つ追加する。全て揃っている場合は同じインスタンスを返す */
    suspend fun addMissingPage(
        currentPage: Int,
        pairsPortrait: Boolean,
        isPortrait: suspend (T) -> Boolean,
    ): SlideshowPages<T> {
        if (order.isEmpty()) return this
        if (this.pairsPortrait != pairsPortrait) {
            return regroup(currentPage = currentPage, pairsPortrait = pairsPortrait)
                .addMissingPage(currentPage = currentPage, pairsPortrait = pairsPortrait, isPortrait = isPortrait)
        }

        val firstPage = pages.keys.minOrNull()
        val lastPage = pages.keys.maxOrNull()
        return when {
            firstPage == null || lastPage == null -> addForwardPage(currentPage, isPortrait)
            lastPage < currentPage + PRELOAD_PAGE_COUNT -> addForwardPage(lastPage + 1, isPortrait)
            firstPage > currentPage - PRELOAD_PAGE_COUNT -> addBackwardPage(firstPage - 1, isPortrait)
            else -> this
        }
    }

    private fun regroup(currentPage: Int, pairsPortrait: Boolean): SlideshowPages<T> {
        val (previousPages, followingPages) = pages.toSortedMap().entries.partition { it.key < currentPage }
        return SlideshowPages(
            order = order,
            pairsPortrait = pairsPortrait,
            pages = mapOf(),
            forwardQueue = followingPages.flatMap { it.value } + forwardQueue,
            backwardQueue = previousPages.flatMap { it.value }.reversed() + backwardQueue,
        )
    }

    private suspend fun addForwardPage(pageIndex: Int, isPortrait: suspend (T) -> Boolean): SlideshowPages<T> {
        val (images, remaining) = takePage(queue = forwardQueue, nextCycle = order, isPortrait = isPortrait)
        return SlideshowPages(
            order = order,
            pairsPortrait = pairsPortrait,
            pages = pages + (pageIndex to images),
            forwardQueue = remaining,
            backwardQueue = backwardQueue,
        )
    }

    private suspend fun addBackwardPage(pageIndex: Int, isPortrait: suspend (T) -> Boolean): SlideshowPages<T> {
        val (images, remaining) = takePage(
            queue = backwardQueue,
            nextCycle = order.reversed(),
            isPortrait = isPortrait,
        )
        return SlideshowPages(
            order = order,
            pairsPortrait = pairsPortrait,
            pages = pages + (pageIndex to images.reversed()),
            forwardQueue = forwardQueue,
            backwardQueue = remaining,
        )
    }

    private suspend fun takePage(
        queue: List<T>,
        nextCycle: List<T>,
        isPortrait: suspend (T) -> Boolean,
    ): Pair<List<T>, List<T>> {
        val filledQueue = queue.ifEmpty { nextCycle }
        val image = filledQueue.first()
        val remaining = filledQueue.drop(1)
        if (!pairsPortrait || !isPortrait(image)) return listOf(image) to remaining

        val candidates = if (remaining.size < PARTNER_SEARCH_LIMIT) remaining + nextCycle else remaining
        val partnerIndex = candidates.take(PARTNER_SEARCH_LIMIT)
            .indexOfFirst { it != image && isPortrait(it) }
            .takeIf { it >= 0 }
        return if (partnerIndex == null) {
            listOf(image) to remaining
        } else {
            listOf(image, candidates[partnerIndex]) to
                candidates.filterIndexed { index, _ -> index != partnerIndex }
        }
    }

    companion object {
        const val PRELOAD_PAGE_COUNT = 2

        /** 縦長の画像がほとんど無いフォルダで、全画像の読み込みを待たせないための上限 */
        private const val PARTNER_SEARCH_LIMIT = 50
    }
}
