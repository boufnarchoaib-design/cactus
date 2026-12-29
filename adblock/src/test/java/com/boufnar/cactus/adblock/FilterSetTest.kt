package com.boufnar.cactus.adblock

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterSetTest {
    private val page = "https://www.news.com/story"

    private fun blocks(rules: String, url: String, page: String = this.page, accept: String? = "*/*") =
        FilterSet.Builder().apply { rules.lines().forEach(::add) }.build().blocks(url, page, accept)

    @Test fun hostRules() {
        assertTrue(blocks("||ads.com^", "https://ads.com/x"))
        assertTrue(blocks("||ads.com^", "https://a.b.ADS.com:8080/x"))
        assertTrue(blocks("||ads.com^", "https://ads.com"))
        assertFalse(blocks("||ads.com^", "https://badads.com/x"))
        assertFalse(blocks("||ads.com^", "https://ads.com.org/x"))
        assertFalse(blocks("||ads.com^", "https://good.com/?u=https://ads.com/"))
        assertFalse(blocks("||ads.com^", "https://ads.com@good.com/"))
    }

    @Test fun thirdParty() {
        assertTrue(blocks("||cdn.com^\$third-party", "https://cdn.com/x"))
        assertFalse(blocks("||cdn.com^\$third-party", "https://img.cdn.com/x", "https://www.cdn.com/"))
        assertFalse(blocks("||cdn.com^\$third-party", "https://cdn.com/x", page = ""))
        assertTrue(blocks("/ad.js\$~third-party", "https://static.news.com/ad.js"))
        assertFalse(blocks("/ad.js\$~third-party", "https://other.com/ad.js"))
        assertTrue(blocks("||a.co.uk^\$3p", "https://a.co.uk/", "https://b.co.uk/"))
    }

    @Test fun patterns() {
        assertTrue(blocks("/banner/*/img^", "https://x.com/banner/foo/img?x"))
        assertTrue(blocks("/banner/*/img^", "https://x.com/banner/foo/img"))
        assertFalse(blocks("/banner/*/img^", "https://x.com/banner/foo/imgs"))
        assertTrue(blocks("|https://x.com/ad", "https://x.com/advert"))
        assertFalse(blocks("|https://x.com/ad", "https://y.com/?https://x.com/ad"))
        assertTrue(blocks("/swf|", "https://x.com/swf"))
        assertFalse(blocks("/swf|", "https://x.com/swf/a"))
        assertTrue(blocks("||x.com/ads/", "https://www.x.com/ads/1"))
        assertFalse(blocks("||x.com/ads/", "https://y.com/x.com/ads/1"))
        assertTrue(blocks("-ad-300", "https://x.com/some-ad-300x250.png"))
        assertTrue(blocks("||x.*/track", "https://x.org/track"))
        assertTrue(blocks("_ads*.gif|", "https://x.com/a_ads.gif/b_ads2.gif"))
        assertTrue(blocks("/AdServer/", "https://x.com/adserver/"))
    }

    @Test fun expressions() {
        val rule = """/\/[0-9a-f]{8}\/invoke\.js$/${'$'}script,third-party"""
        assertTrue(blocks(rule, "https://x.com/0123abcd/invoke.js"))
        assertFalse(blocks(rule, "https://x.com/0123abcg/invoke.js"))
        assertTrue(blocks("""/ads[0-9]+\.js$/""", "https://x.com/ads12.js"))
        assertFalse(blocks("/ads[/", "https://x.com/ads[/"))
    }

    @Test fun domains() {
        val rule = "/pixel\$domain=news.com|~sport.news.com"
        assertTrue(blocks(rule, "https://x.com/pixel"))
        assertFalse(blocks(rule, "https://x.com/pixel", "https://sport.news.com/"))
        assertFalse(blocks(rule, "https://x.com/pixel", "https://othernews.com/"))
        assertTrue(blocks("/pixel\$domain=~a.com", "https://x.com/pixel"))
        assertFalse(blocks("/pixel\$domain=~a.com", "https://x.com/pixel", "https://a.com/"))
        assertTrue(blocks("\$script,domain=news.com", "https://x.com/anything"))
        assertFalse(blocks("\$script,domain=news.com", "https://x.com/anything", "https://y.com/"))
        assertTrue(blocks("/pixel\$domain=google.*", "https://x.com/pixel", "https://www.google.co.uk/"))
        assertFalse(blocks("/pixel\$domain=google.*", "https://x.com/pixel", "https://google.evil.com/"))
    }

    @Test fun kinds() {
        assertTrue(blocks("/ad.\$image", "https://x.com/ad.php", accept = "image/avif,image/webp,*/*;q=0.8"))
        assertFalse(blocks("/ad.\$image", "https://x.com/ad.js"))
        assertFalse(blocks("/ad.\$~script", "https://x.com/ad.js"))
        assertTrue(blocks("/ad.\$subdocument", "https://x.com/ad.htm", accept = "text/html,application/xhtml+xml"))
        assertFalse(blocks("/ad.\$popup", "https://x.com/ad.htm"))
        assertFalse(blocks("||x.com^\$document", "https://x.com/ad.htm"))
    }

    @Test fun pingRulesDontStopOtherRequests() {
        assertFalse(blocks("*\$ping,third-party", "https://x.com/api"))
        assertTrue(blocks("||x.com^\$ping,script", "https://x.com/api"))
    }

    @Test fun exceptions() {
        val rules = "||ads.com^\n@@||ads.com/needed.js"
        assertFalse(blocks(rules, "https://ads.com/needed.js"))
        assertTrue(blocks(rules, "https://ads.com/other.js"))
        assertFalse(blocks("||ads.com^\n@@||ads.com^\$domain=news.com", "https://ads.com/a.js"))
        assertTrue(blocks("||ads.com/a\$important\n@@||ads.com^", "https://ads.com/a"))
        assertFalse(blocks("||ads.com^\n@@||news.com^\$document", "https://ads.com/a.js"))
        assertTrue(blocks("||ads.com^\n@@||news.com^\$generichide", "https://ads.com/a.js"))
    }

    @Test fun skipsWhatItCantApply() {
        val rules = "! comment\n[Adblock Plus 2.0]\nnews.com##.ad\n\$csp=script-src 'none',domain=news.com\n||x.com^\$replace=/a/b/"
        assertFalse(blocks(rules, "https://x.com/ad"))
        assertFalse(blocks("||ads.com^", "data:text/plain,ads.com"))
    }

    @Test fun popups() {
        val rules = build("||ads.com^\$popup\n||shop.com^\$popup,third-party\n@@||ads.com/ok\$popup\n||plain.com^")
        assertTrue(rules.blocksPopup("https://x.ads.com/a", page))
        assertFalse(rules.blocksPopup("https://ads.com/ok", page))
        assertFalse(rules.blocksPopup("https://shop.com/a", "https://www.shop.com/"))
        assertFalse(rules.blocksPopup("https://plain.com/", page))
        // Rules for pop-ups say nothing about what a page loads
        assertFalse(rules.blocks("https://ads.com/a.js", page, "*/*"))
    }

    @Test fun hijackedTaps() {
        val site = "https://films.com/list"
        assertTrue(AdBlocker.isHijacked("https://bet.example/", site, "https://films.com/one"))
        assertFalse(AdBlocker.isHijacked("https://bank.com/", site, "https://www.bank.com/login"))
        assertFalse(AdBlocker.isHijacked("https://films.com/two", site, "https://films.com/one"))
        assertFalse(AdBlocker.isHijacked("https://login.com/", site, "$site#"))
        assertFalse(AdBlocker.isHijacked("https://login.com/", site, null))
    }

    @Test fun hiding() {
        val rules = build(
            "##.ad\n###top\n##div[id^=\"ad-\"]\nnews.com,~m.news.com##.promo\n~blog.com##.side\nshop.com#@#.ad\n" +
                "@@||quiet.com^\$generichide\nquiet.com##.own\n@@||off.com^\$elemhide\noff.com##.own\n" +
                "##.x{color:red}\nnews.com#?#.y:-abp-has(a)\n##.z:-abp-contains(b)"
        )
        fun hides(site: String, selector: String) = selector in rules.hidingStyle("https://$site/").split(',', '{', '\n')
        assertTrue(hides("a.com", ".ad") && hides("a.com", "#top") && hides("a.com", "div[id^=\"ad-\"]"))
        assertTrue(hides("www.news.com", ".promo") && !hides("m.news.com", ".promo") && !hides("a.com", ".promo"))
        assertTrue(hides("a.com", ".side") && !hides("www.blog.com", ".side"))
        assertTrue(!hides("shop.com", ".ad") && hides("shop.com", "#top"))
        assertTrue(!hides("quiet.com", ".ad") && hides("quiet.com", ".own"))
        assertEquals("", rules.hidingStyle("https://off.com/"))
        val all = rules.hidingStyle("https://news.com/")
        assertFalse("color" in all || "abp" in all)
    }

    private fun build(text: String) = FilterSet.Builder().apply { text.lines().forEach(::add) }.build()

    @Test fun sites() {
        assertEquals("example.co.uk", Hosts.site("a.b.example.co.uk"))
        assertEquals("example.com", Hosts.site("www.example.com"))
        assertEquals("me.github.io", Hosts.site("x.me.github.io"))
        assertEquals("t.co", Hosts.site("t.co"))
        assertEquals("192.168.1.1", Hosts.site("192.168.1.1"))
        assertEquals("[::1]", Hosts.of("http://[::1]:80/a"))
        assertTrue(AdBlocker.isAllowed("https://www.news.com/", setOf("news.com")))
        assertFalse(AdBlocker.isAllowed("https://fakenews.com/", setOf("news.com")))
    }

    @Test fun realLists() {
        val folder = File("src/main/assets/filters")
        var start = System.nanoTime()
        val builder = FilterSet.Builder()
        for (name in listOf("easylist.txt", "easyprivacy.txt")) File(folder, name).forEachLine { builder.add(it) }
        val rules = builder.build()
        println("Loaded ${rules.size} rules in ${(System.nanoTime() - start) / 1_000_000} ms")
        assertTrue(rules.size > 100_000)
        assertTrue(File(folder, "easylist.txt").inputStream().use(FilterLists::dateOf) > 0)

        val blocked = listOf(
            "https://securepubads.g.doubleclick.net/tag/js/gpt.js",
            "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js",
            "https://www.google-analytics.com/analytics.js",
            "https://static.criteo.net/js/ld/publishertag.js",
            "https://sb.scorecardresearch.com/beacon.js",
            "https://cdn.taboola.com/libtrc/news/loader.js"
        )
        val allowed = listOf(
            "https://www.news.com/main.js",
            "https://code.jquery.com/jquery-3.7.1.min.js",
            "https://cdnjs.cloudflare.com/ajax/libs/react/18.2.0/umd/react.production.min.js",
            "https://fonts.googleapis.com/css2?family=Roboto",
            "https://upload.wikimedia.org/wikipedia/commons/a/a9/Example.jpg"
        )
        blocked.forEach { assertTrue(it, rules.blocks(it, page, "*/*")) }
        allowed.forEach { assertFalse(it, rules.blocks(it, page, "*/*")) }

        assertTrue(rules.blocksPopup("https://adzerk.net/x", page))
        start = System.nanoTime()
        val style = rules.hidingStyle(page)
        println("Style of ${style.length} characters in ${(System.nanoTime() - start) / 1000} µs")
        assertTrue(style.length > 200_000 && ".adsense728" in style)

        start = System.nanoTime()
        repeat(1000) { (blocked + allowed).forEach { rules.blocks(it, page, "*/*") } }
        println("${(System.nanoTime() - start) / 11_000 / 1000} µs per request")
    }
}
