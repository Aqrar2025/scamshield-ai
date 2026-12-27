package com.scamshield.engine

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

/** The Kotlin engine must reproduce what the Python engine produced for shared/parity.json. */
class ParityTest {
    private val an = Analyzer()
    private val cases = Json.parseToJsonElement(javaClass.getResourceAsStream("/parity.json")!!.bufferedReader().readText()).jsonObject

    private fun check(c: JsonObject, a: Analysis) {
        val label = "${a.type}: ${c["in"]!!.jsonPrimitive.content}"
        assertEquals("score $label", c["score"]!!.jsonPrimitive.int, a.score)
        assertEquals("level $label", c["level"]!!.jsonPrimitive.content, a.level)
        assertEquals("category $label", c["category"]!!.jsonPrimitive.content, a.category)
        assertEquals("confidence $label", c["confidence"]!!.jsonPrimitive.content, a.confidence)
        assertEquals("indicators $label", c["indicators"]!!.jsonArray.map { it.jsonPrimitive.content }, a.indicators.map { it.id })
        assertEquals("actions $label", c["actions"]!!.jsonArray.map { it.jsonPrimitive.content }, a.actions)
        assertEquals("highlights $label", c["highlights"]!!.jsonArray.map { h -> Triple(h.jsonArray[0].jsonPrimitive.int, h.jsonArray[1].jsonPrimitive.int, h.jsonArray[2].jsonPrimitive.content) }, a.highlights.map { Triple(it.start, it.end, it.indicator) })
        c["contributions"]!!.jsonObject.forEach { (k, v) -> assertEquals("contribution $k $label", v.jsonPrimitive.double, a.contributions.getValue(k), .11) }
        assertEquals("details $label", c["details"]!!.jsonObject.mapValues { it.value.jsonPrimitive.content }, a.details)
    }

    @Test fun messages() = cases["message"]!!.jsonArray.forEach { e ->
        val c = e.jsonObject; val t = c["in"]!!.jsonPrimitive.content; val s = an.signals(t)
        assertEquals("logit $t", c["logit"]!!.jsonPrimitive.double, s.logit, 1e-5)
        assertEquals("rules $t", c["rule_sum"]!!.jsonPrimitive.double, s.ruleSum, 1e-6)
        check(c, an.message(t))
    }
    @Test fun urls() = cases["url"]!!.jsonArray.forEach { check(it.jsonObject, an.url(it.jsonObject["in"]!!.jsonPrimitive.content)) }
    @Test fun phones() = cases["phone"]!!.jsonArray.forEach { check(it.jsonObject, an.phone(it.jsonObject["in"]!!.jsonPrimitive.content, home = it.jsonObject["home"]?.jsonPrimitive?.content ?: "MY")) }
    @Test fun qrCodes() = cases["qr"]!!.jsonArray.forEach { check(it.jsonObject, an.qr(it.jsonObject["in"]!!.jsonPrimitive.content)) }
    @Test fun intelligence() = cases["intel"]!!.jsonArray.forEach { e ->
        val c = e.jsonObject; val x = c["in"]!!.jsonPrimitive.content
        check(c, when (c["kind"]!!.jsonPrimitive.content) {
            "confirmed" -> an.url(x, Intel(confirmed = listOf(ConfirmedMatch("BNM", "Example Fake Fund"))))
            "community3" -> an.phone(x, Intel(communityReports = 3))
            else -> an.url(x, Intel(domainAgeDays = 5))
        })
    }
}
