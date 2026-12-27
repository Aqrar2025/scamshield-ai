package com.scamshield.engine

import kotlin.math.exp
import kotlin.math.sqrt

/** Which kind of scam the wording is closest to. Only used to name the type, never for the score. */
fun scamType(text: String, m: TypeModel): List<Pair<String, Double>> {
    val keys = TextFeatures.ngrams(TextFeatures.tokens(text)).keys.filter { it in m.vocab }.sorted()
    if (keys.isEmpty()) return emptyList()
    val norm = sqrt(keys.size.toDouble())
    val z = m.bias.mapIndexed { i, b -> b + keys.sumOf { m.vocab.getValue(it)[i] } / norm }
    val top = z.max(); val e = z.map { exp(it - top) }; val sum = e.sum()
    return m.names.mapIndexed { i, n -> n to e[i] / sum }
}
