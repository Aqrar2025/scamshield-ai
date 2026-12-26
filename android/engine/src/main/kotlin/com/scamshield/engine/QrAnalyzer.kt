package com.scamshield.engine

/** QR payload identification, including EMVCo / DuitNow payment codes. Mirrors backend/app/engine/qr.py. */
object QrAnalyzer {
    data class Content(val kind: String, val info: Map<String, String> = emptyMap())

    fun crc16(s: String): String {
        var c = 0xFFFF
        for (b in s.toByteArray()) { c = c xor ((b.toInt() and 0xFF) shl 8); repeat(8) { c = if (c and 0x8000 != 0) ((c shl 1) xor 0x1021) and 0xFFFF else (c shl 1) and 0xFFFF } }
        return "%04X".format(c)
    }

    private fun tlv(s: String): Map<String, String>? {
        val out = LinkedHashMap<String, String>(); var i = 0
        while (i + 4 <= s.length) {
            val tag = s.substring(i, i + 2); val n = s.substring(i + 2, i + 4)
            if (!(tag + n).all { it in '0'..'9' } || i + 4 + n.toInt() > s.length) return null
            out[tag] = s.substring(i + 4, i + 4 + n.toInt()); i += 4 + n.toInt()
        }
        return if (i == s.length) out else null
    }

    fun classify(payload: String): Content {
        val p = payload.trim(); val low = p.lowercase()
        if (p.startsWith("000201")) {
            val f = tlv(p) ?: return Content("payment", mapOf("crc_ok" to "false", "name" to "", "city" to "", "country" to "", "amount" to "", "currency" to ""))
            val ok = p.length > 8 && p.substring(p.length - 8, p.length - 4) == "6304" && crc16(p.dropLast(4)) == p.takeLast(4).uppercase()
            return Content("payment", mapOf("crc_ok" to ok.toString(), "name" to f["59"].orEmpty().trim(), "city" to f["60"].orEmpty().trim(), "country" to f["58"].orEmpty(), "amount" to f["54"].orEmpty(), "currency" to f["53"].orEmpty()))
        }
        if (low.startsWith("http://") || low.startsWith("https://") || low.startsWith("www.")) return Content("url")
        if (Regex("^(?:tel|sms|smsto):").containsMatchIn(low)) return Content("phone", mapOf("name" to p.split(':', '?')[1]))
        if (low.startsWith("wifi:")) return Content("wifi", mapOf("name" to (Regex("S:([^;]*)").find(p)?.groupValues?.get(1).orEmpty())))
        if (Regex("^[a-z0-9\\-]+(\\.[a-z0-9\\-]+)*\\.[a-z]{2,}(/\\S*)?$").matches(low)) return Content("url")
        return Content("text")
    }
}
