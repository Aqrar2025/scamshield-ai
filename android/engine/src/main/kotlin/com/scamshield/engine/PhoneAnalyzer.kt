package com.scamshield.engine

import java.lang.Math.rint
import com.google.i18n.phonenumbers.NumberParseException
import com.google.i18n.phonenumbers.PhoneNumberUtil
import com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberFormat
import com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberType
import com.google.i18n.phonenumbers.Phonenumber.PhoneNumber
import kotlin.math.exp
import kotlin.math.min

data class PhoneResult(val e164: String, val display: String, val region: String, val country: String, val kind: String, val valid: Boolean, val score: Int, val indicators: List<Pair<String, Map<String, String>>>)

/** Mirrors backend/app/engine/phone.py. */
class PhoneAnalyzer(private val d: DetectionData) {
    private val util by lazy { PhoneNumberUtil.getInstance() }

    /** Dialling code, for example 60 for MY. */
    fun code(region: String) = util.getCountryCodeForRegion(region)
    fun country(region: String) = d.countries[region]?.en ?: region

    /** Numbers from any country. Without a + the home country is tried first, then the digits as an international number. */
    private fun parse(raw: String, home: String, digits: String): PhoneNumber {
        val n = util.parse(raw, home)
        if (!util.isValidNumber(n) && '+' !in raw && digits.length in 8..15 && !digits.startsWith("0")) {
            try { util.parse("+$digits", null).let { if (util.isValidNumber(it)) return it } } catch (_: NumberParseException) { }
        }
        return n
    }

    fun analyze(raw: String, homeRegion: String = "MY"): PhoneResult {
        val home = if (homeRegion in d.countries) homeRegion else "MY"
        val digits = raw.filter { it in '0'..'9' }
        if (home == "MY") d.officialLines.firstOrNull { l -> digits.isNotEmpty() && (digits == l.number.filter { it.isDigit() } || digits == l.alt) }?.let {
            return PhoneResult(it.number, it.alt.ifEmpty { it.number }, "MY", "Malaysia", "short_code", true, 0, listOf("official_line" to mapOf("name" to it.name)))
        }
        var region = ""; var e164 = raw.trim(); var display = raw.trim(); var kind = "unknown"; var valid = false
        try {
            val n = parse(raw, home, digits)
            valid = util.isValidNumber(n)
            region = util.getRegionCodeForNumber(n) ?: util.getRegionCodeForCountryCode(n.countryCode).orEmpty()
            e164 = util.format(n, PhoneNumberFormat.E164)
            display = util.format(n, PhoneNumberFormat.INTERNATIONAL)
            kind = when (util.getNumberType(n)) {
                PhoneNumberType.FIXED_LINE -> "landline"; PhoneNumberType.MOBILE -> "mobile"; PhoneNumberType.FIXED_LINE_OR_MOBILE -> "landline_or_mobile"
                PhoneNumberType.TOLL_FREE -> "toll_free"; PhoneNumberType.PREMIUM_RATE -> "premium"; PhoneNumberType.SHARED_COST -> "shared_cost"; PhoneNumberType.VOIP -> "voip"; else -> "unknown"
            }
        } catch (_: NumberParseException) { }
        val country = country(region)
        val ind = mutableListOf<Pair<String, Map<String, String>>>()
        if (!valid) ind += "invalid_number" to emptyMap()
        if (region.isNotEmpty() && region !in setOf(home, "ZZ", "001")) ind += "foreign_number" to mapOf("country" to country)
        if (kind == "premium") ind += "premium_rate" to emptyMap()
        if (Regex("(\\d)\\1{4,}").containsMatchIn(digits)) ind += "repeated_digits" to emptyMap()
        // A pattern alone can never push a number past "Caution": unknown is not the same as scam.
        val score = min(rint(100 * (1 - exp(-ind.sumOf { d.phoneIndicators.getValue(it.first).weight }))).toInt(), d.thresholds.high - 1)
        ind += "unknown_number" to emptyMap()
        return PhoneResult(e164, display, region, country, kind, valid, score, ind)
    }
}
