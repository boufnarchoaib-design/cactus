package com.boufnar.cactus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchSuggestionsTest {
    @Test fun readsTheList() = assertEquals(
        listOf("cactus", "cactus flower"),
        SearchSuggestions.parse("""["cact",["cactus","cactus flower","cactus",""],[],{"google:suggestsubtypes":[[512]]}]""")
    )

    @Test fun ignoresOtherAnswers() {
        assertEquals(emptyList<String>(), SearchSuggestions.parse("<html>Blocked</html>"))
        assertEquals(emptyList<String>(), SearchSuggestions.parse("""{"error":1}"""))
        assertEquals(emptyList<String>(), SearchSuggestions.parse("""["cact"]"""))
        assertEquals(emptyList<String>(), SearchSuggestions.parse(""))
    }

    @Test fun keepsAddressesPrivate() {
        listOf("example.com", "example.com/my?token=1", "https://example.com", "http://", "192.168.1.1", "localhost:80", "").forEach {
            assertFalse(it, SearchSuggestions.isSearch(it))
        }
        assertFalse(SearchSuggestions.isSearch("a".repeat(101)))
        listOf("cactus", "how old is a cactus", "\u0637\u0642\u0633").forEach { assertTrue(it, SearchSuggestions.isSearch(it)) }
    }
}
