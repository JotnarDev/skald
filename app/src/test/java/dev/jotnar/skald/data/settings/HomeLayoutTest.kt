package dev.jotnar.skald.data.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class HomeLayoutTest {
    @Test fun withoutAnythingSavedHomeStaysAsBefore() {
        val layout = HomeLayout.decode(null)
        assertFalse(HomeSection.MostPlayed in layout.visible)
        assertEquals(HomeSection.Continue, layout.visible.first())
    }

    @Test fun orderAndHiddenSurviveSaving() {
        val layout = HomeLayout().show(HomeSection.MostPlayed, true).show(HomeSection.Continue, false).move(HomeSection.Books, 0)
        assertEquals(layout, HomeLayout.decode(layout.encode()))
        assertEquals(listOf(HomeSection.Books, HomeSection.MostPlayed, HomeSection.Replay), layout.visible.take(3))
    }

    @Test fun sectionsAddedLaterKeepTheSavedOrder() {
        val layout = HomeLayout.decode("Books,-Continue,Gone,Books")
        assertEquals(HomeSection.entries.size, layout.order.size)
        assertEquals(HomeSection.MostPlayed, layout.order.first())
        assertEquals(setOf(HomeSection.Continue, HomeSection.MostPlayed), layout.hidden)
        assertEquals(layout.order.indexOf(HomeSection.Books) + 1, layout.order.indexOf(HomeSection.Episodes))
    }
}
