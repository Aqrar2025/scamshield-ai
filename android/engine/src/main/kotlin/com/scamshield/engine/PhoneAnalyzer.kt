package com.scamshield.engine

import java.lang.Math.rint
import com.google.i18n.phonenumbers.NumberParseException
import com.google.i18n.phonenumbers.PhoneNumberUtil
import com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberFormat
import com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberType
import kotlin.math.exp
import kotlin.math.min

data class PhoneResult(val e164: String, val display: String, val region: String, val country: String, val kind: String, val valid: Boolean, val score: Int, val indicators: List<Pair<String, Map<String, String>>>)

/** Mirrors backend/app/engine/phone.py. */
class PhoneAnalyzer(private val d: DetectionData) {
    private val util by lazy { PhoneNumberUtil.getInstance() }

    fun analyze(raw: String): PhoneResult {
        val digits = raw.filter { it.isDigit() }
        d.officialLines.firstOrNull { l -> digits.isNotEmpty() && (digits == l.number.filter { it.isDigit() } || digits == l.alt) }?.let {
            return PhoneResult(it.number, it.alt.ifEmpty { it.number }, "MY", "Malaysia", "short_code", true, 0, listOf("official_line" to mapOf("name" to it.name)))
        }
        var region = ""; var e164 = raw.trim(); var display = raw.trim(); var kind = "unknown"; var valid = false
        try {
            val n = util.parse(raw, "MY")
            valid = util.isValidNumber(n)
            region = util.getRegionCodeForNumber(n) ?: util.getRegionCodeForCountryCode(n.countryCode).orEmpty()
            e164 = util.format(n, PhoneNumberFormat.E164)
            display = util.format(n, PhoneNumberFormat.INTERNATIONAL)
            kind = when (util.getNumberType(n)) {
                PhoneNumberType.FIXED_LINE -> "landline"; PhoneNumberType.MOBILE -> "mobile"; PhoneNumberType.FIXED_LINE_OR_MOBILE -> "landline_or_mobile"
                PhoneNumberType.TOLL_FREE -> "toll_free"; PhoneNumberType.PREMIUM_RATE -> "premium"; PhoneNumberType.SHARED_COST -> "shared_cost"; PhoneNumberType.VOIP -> "voip"; else -> "unknown"
            }
        } catch (_: NumberParseException) { }
        val country = Countries.names[region] ?: region
        val ind = mutableListOf<Pair<String, Map<String, String>>>()
        if (!valid) ind += "invalid_number" to emptyMap()
        if (region.isNotEmpty() && region !in setOf("MY", "ZZ", "001")) ind += "foreign_number" to mapOf("country" to country)
        if (kind == "premium") ind += "premium_rate" to emptyMap()
        if (Regex("(\\d)\\1{4,}").containsMatchIn(digits)) ind += "repeated_digits" to emptyMap()
        // A pattern alone can never push a number past "Caution": unknown is not the same as scam.
        val score = min(rint(100 * (1 - exp(-ind.sumOf { d.phoneIndicators.getValue(it.first).weight }))).toInt(), d.thresholds.high - 1)
        ind += "unknown_number" to emptyMap()
        return PhoneResult(e164, display, region, country, kind, valid, score, ind)
    }
}

object Countries {
    val names = mapOf("MY" to "Malaysia", "SG" to "Singapore", "ID" to "Indonesia", "TH" to "Thailand", "PH" to "Philippines", "VN" to "Vietnam", "KH" to "Cambodia", "MM" to "Myanmar", "LA" to "Laos", "BN" to "Brunei", "CN" to "China", "HK" to "Hong Kong", "TW" to "Taiwan", "JP" to "Japan", "KR" to "South Korea", "IN" to "India", "BD" to "Bangladesh", "PK" to "Pakistan", "NP" to "Nepal", "LK" to "Sri Lanka", "AU" to "Australia", "NZ" to "New Zealand", "GB" to "United Kingdom", "US" to "United States", "CA" to "Canada", "AE" to "United Arab Emirates", "SA" to "Saudi Arabia", "NG" to "Nigeria", "GH" to "Ghana", "KE" to "Kenya", "ZA" to "South Africa", "RU" to "Russia", "TR" to "Türkiye", "DE" to "Germany", "FR" to "France", "IT" to "Italy", "ES" to "Spain", "NL" to "Netherlands", "BR" to "Brazil", "MX" to "Mexico")
}
