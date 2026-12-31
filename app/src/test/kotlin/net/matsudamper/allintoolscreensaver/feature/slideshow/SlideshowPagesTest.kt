package net.matsudamper.allintoolscreensaver.feature.slideshow

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class SlideshowPagesTest {
    @Test
    fun 半分以下の幅では縦長の画像も1枚ずつ表示する() {
        val pages = SlideshowPages(listOf("P1", "P2", "L1", "L2", "L3")).fill(currentPage = 0, pairsPortrait = false)

        assertEquals(
            listOf(listOf("L2"), listOf("L3"), listOf("P1"), listOf("P2"), listOf("L1")),
            pages.around(0),
        )
    }

    @Test
    fun 離れた位置にある縦長の画像を2枚組にして横長の画像は1枚で表示する() {
        val pages = SlideshowPages(listOf("P1", "L1", "P2", "L2", "L3", "P3", "L4", "P4"))
            .fill(currentPage = 0, pairsPortrait = true)

        assertEquals(
            listOf(listOf("L4"), listOf("P3", "P4"), listOf("P1", "P2"), listOf("L1"), listOf("L2")),
            pages.around(0),
        )
    }

    @Test
    fun 縦長の画像が1枚しかない場合は1枚で表示する() {
        val pages = SlideshowPages(listOf("P1", "L1", "L2")).fill(currentPage = 0, pairsPortrait = true)

        assertEquals(listOf("P1"), pages.getImages(0))
        assertEquals(listOf("L1"), pages.getImages(1))
    }

    @Test
    fun 余った縦長の画像は次の周の縦長の画像と組にする() {
        val pages = SlideshowPages(listOf("P1", "P2", "P3")).fill(currentPage = 0, pairsPortrait = true)

        assertEquals(listOf("P1", "P2"), pages.getImages(0))
        assertEquals(listOf("P3", "P1"), pages.getImages(1))
        assertEquals(listOf("P2", "P3"), pages.getImages(2))
    }

    @Test
    fun 幅が変わっても表示中の画像を残して組み直す() {
        val single = SlideshowPages(listOf("L1", "P1", "L2", "P2", "L3"))
            .fill(currentPage = 0, pairsPortrait = false)
            .fill(currentPage = 1, pairsPortrait = false)
        val paired = single.fill(currentPage = 1, pairsPortrait = true)
        val singleAgain = paired.fill(currentPage = 1, pairsPortrait = false)

        assertEquals(listOf("P1"), single.getImages(1))
        assertEquals(listOf("P1", "P2"), paired.getImages(1))
        assertEquals(listOf("L1"), paired.getImages(0))
        assertEquals(listOf("P1"), singleAgain.getImages(1))
        assertEquals(listOf("P2"), singleAgain.getImages(2))
    }

    @Test
    fun 画像が追加されても組み立て済みのページは変わらない() {
        val pages = SlideshowPages(listOf("L1", "L2", "L3", "L4", "L5")).fill(currentPage = 0, pairsPortrait = true)
        val extended = pages.withOrder(listOf("L1", "L2", "L3", "L4", "L5", "L6"))
            .fill(currentPage = 1, pairsPortrait = true)

        assertEquals(pages.around(0), extended.around(0))
        assertEquals(listOf("L6"), extended.getImages(3))
    }

    private fun SlideshowPages<String>.around(currentPage: Int): List<List<String>> {
        return (currentPage - 2..currentPage + 2).map { getImages(it) }
    }

    private fun SlideshowPages<String>.fill(currentPage: Int, pairsPortrait: Boolean): SlideshowPages<String> {
        return generateSequence(this) { pages ->
            runBlocking {
                pages.addMissingPage(currentPage, pairsPortrait) { it.startsWith("P") }
            }.takeIf { it !== pages }
        }.last()
    }
}
