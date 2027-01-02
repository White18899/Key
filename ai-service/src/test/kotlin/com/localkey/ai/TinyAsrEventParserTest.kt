package com.localkey.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TinyAsrEventParserTest {

    @Test
    fun `parses commit partial replace join and eou events accurately`() {
        val parser = TinyAsrEventParser()

        parser.applyEventsJson(
            """[{"type":"partial","open":[{"text":"hello","start":0.10,"end":0.30}],"tail":[{"text":"wor","start":0.30,"end":0.45}]}]"""
        )
        assertEquals("hello wor", parser.currentText(includePartials = true))
        assertEquals("", parser.currentText(includePartials = false))

        parser.applyEventsJson(
            """[{"type":"commit","words":[{"text":"Hello,","start":0.10,"end":0.35},{"text":"world!","start":0.35,"end":0.60}]},{"type":"eou","at":0.65,"p":0.920}]"""
        )
        assertEquals("Hello, world!", parser.currentText(includePartials = true))
        assertEquals("Hello, world!", parser.currentText(includePartials = false))
        assertTrue(parser.lastEouProbability > 0.9f)

        parser.applyEventsJson(
            """[{"type":"partial","open":[{"text":"It\"s","start":0.80,"end":1.00}],"tail":[{"text":"good","start":1.00,"end":1.20},{"text":"\n","start":1.20,"end":1.21,"join":true}]}]"""
        )
        assertEquals("Hello, world! It\"s good\n", parser.currentText(includePartials = true))

        parser.applyEventsJson(
            """[{"type":"replace","words":[{"text":"Hello,","start":0.10,"end":0.35},{"text":"world!","start":0.35,"end":0.60},{"text":"It's","start":0.80,"end":1.00},{"text":"great.","start":1.00,"end":1.30}]}]"""
        )
        assertEquals("Hello, world! It's great.", parser.currentText(includePartials = true))
    }
}
