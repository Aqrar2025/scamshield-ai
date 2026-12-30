package com.scamshield.engine

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@Serializable data class PieceCase(val text: String, val ids: List<Long>, val logit: Double = 0.0)

class PiecesTest {
    private fun file(n: String) = javaClass.getResourceAsStream("/$n")!!.bufferedReader()
    /** The same text, cut by mmBERT's own tokenizer in Python, must give the same numbers. */
    @Test fun sameAsTheOriginal() {
        val p = Pieces(file("pieces.txt")); val cases = EngineJson.decodeFromString(ListSerializer(PieceCase.serializer()), file("piece_cases.json").readText()); assertTrue(cases.size > 150)
        for (c in cases) assertArrayEquals(c.text.take(80), c.ids.toLongArray(), p.part(p.cut(TextFeatures.reading(c.text))))
    }
}
