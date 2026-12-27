package com.scamshield.engine

/** Splits "one, two, three" into items to check together. */
object Batch {
    const val MAX = 20
    /** A comma can be part of a web address, so it only separates links when another address starts right after it. */
    private val linkBreak = Regex("[\\s;，；]+|,+(?=\\s*(?:https?://|www\\.|[a-z0-9-]+(?:\\.[a-z0-9-]+)*\\.[a-z]{2,}(?:[/:?#,\\s]|$)))", RegexOption.IGNORE_CASE)

    fun links(text: String): List<String> = text.split(linkBreak).map { it.trim().trim(',') }.filter { it.isNotEmpty() }.distinct()
    fun phones(text: String): List<String> = text.split(Regex("[,;，；\\n]+")).map { it.trim() }.filter { x -> x.any { it.isLetterOrDigit() } }.distinct()
}
