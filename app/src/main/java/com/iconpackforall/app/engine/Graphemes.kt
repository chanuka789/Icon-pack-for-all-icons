package com.iconpackforall.app.engine

import java.text.BreakIterator

/** Splits text into what a person sees as single characters, so emoji are never cut in half. */
object Graphemes {
    fun split(text: String): List<String> {
        val iterator = BreakIterator.getCharacterInstance().apply { setText(text) }
        val out = ArrayList<String>()
        var start = iterator.first()
        var end = iterator.next()
        while (end != BreakIterator.DONE) {
            val piece = text.substring(start, end)
            // Older ICU tables split joined emoji: glue joiners, modifiers and variation selectors back on
            val previous = out.lastOrNull()
            if (previous != null && (previous.endsWith('\u200D') || isExtender(piece))) {
                out[out.lastIndex] = previous + piece
            } else {
                out.add(piece)
            }
            start = end
            end = iterator.next()
        }
        return out
    }

    fun take(text: String, count: Int): String = split(text).take(count).joinToString("")

    private fun isExtender(piece: String): Boolean {
        val cp = piece.codePointAt(0)
        return cp == 0x200D || cp in 0xFE00..0xFE0F || cp in 0x1F3FB..0x1F3FF || cp == 0x20E3 || cp in 0xE0020..0xE007F
    }
}
