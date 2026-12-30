package com.boufnar.cactus

import org.junit.Assert.assertEquals
import org.junit.Test

class IconFinderTest {
    @Test fun largestLogoFirst() = assertEquals(
        listOf(
            "https://example.com/static/touch.png",
            "https://cdn.example.net/a.png?x=1&y=2",
            "https://example.com/en/small.ico",
            "https://example.com/apple-touch-icon.png",
            "https://example.com/favicon.ico"
        ),
        IconFinder.candidates(
            "https://example.com/en/",
            """<link rel="shortcut icon" href="small.ico"><link rel=stylesheet href=/a.css>
            <LINK href='https://cdn.example.net/a.png?x=1&amp;y=2' sizes="96x96" rel='icon'>
            <link rel="mask-icon" href="/mask.svg"><link rel="icon" type="image/svg+xml" href="/logo.svg">
            <link rel="icon" href="data:image/png;base64,AAAA">
            <link rel="apple-touch-icon" href="/static/touch.png">"""
        )
    )

    @Test fun usualPlacesWithoutAPage() {
        assertEquals(listOf("https://example.com/apple-touch-icon.png", "https://example.com/favicon.ico"), IconFinder.candidates("https://example.com/a/b", ""))
        assertEquals(emptyList<String>(), IconFinder.candidates("nothing", ""))
    }
}
