package com.scamshield.engine

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

val EngineJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

@Serializable
data class LocalText(val en: String, val ms: String) {
    fun get(lang: String) = if (lang == "ms") ms else en
    fun fill(params: Map<String, String>): LocalText {
        var a = en; var b = ms
        params.forEach { (k, v) -> a = a.replace("{$k}", v); b = b.replace("{$k}", v) }
        return LocalText(a, b)
    }
}

@Serializable data class Thresholds(val caution: Int = 25, val high: Int = 50, val critical: Int = 75)
@Serializable data class Rule(val id: String, val contextOnly: Boolean = false, val weight: Double, val categories: Map<String, Double>, val patterns: List<String>, val suppress: List<String>, val title: LocalText, val why: LocalText)
@Serializable data class IndicatorDef(val weight: Double, val title: LocalText, val why: LocalText)
@Serializable data class OfficialLine(val number: String, val name: String, val alt: String = "")
@Serializable data class Hotline(val name: String, val number: String, val hours: LocalText)
@Serializable data class Step(val title: LocalText, val body: LocalText)
@Serializable data class VerifyLink(val id: String, val name: String, val url: String, val what: LocalText)
@Serializable data class Police(val number: String)
@Serializable data class Emergency(@SerialName("verified_on") val verifiedOn: String, val hotline: Hotline, val police: Police, val sources: List<String>, val steps: List<Step>, val links: List<VerifyLink>)

/** A result told in words, where a number would say more than we know. */
@Serializable data class Verdict(val title: LocalText, val body: LocalText, val actions: List<String>)

@Serializable
data class DetectionData(
    val version: String, val thresholds: Thresholds, val levels: Map<String, LocalText>, val confidence: Map<String, LocalText>,
    val rules: List<Rule>, val categories: Map<String, LocalText>, val urlIndicators: Map<String, IndicatorDef>,
    val phoneIndicators: Map<String, IndicatorDef>, val qrIndicators: Map<String, IndicatorDef>, val intelText: Map<String, LocalText>,
    val brands: List<Brand>, val suffixes: List<String>, val riskyTlds: List<String>, val shorteners: List<String>, val sensitiveWords: List<String>,
    val redirectParams: List<String>, val personalParams: List<String>, val actions: Map<String, LocalText>, val categoryActions: Map<String, List<String>>,
    val emergency: Emergency, val officialLines: List<OfficialLine>, val countries: Map<String, LocalText> = emptyMap(),
    /** Raised on every change to the rules or the model: the date and a counter, as in 2026123001. */ val revision: Int = 0,
    val commonWords: String = "", val eased: Map<String, List<String>> = emptyMap(), val verdicts: Map<String, Verdict> = emptyMap(),
)

@Serializable data class LanguageModel(val intercept: Double, val vocab: Map<String, List<Double>>)
@Serializable data class Fusion(val intercept: Double, val language: Double, val rules: Double, val link: Double, @SerialName("has_link") val hasLink: Double)
@Serializable data class TypeModel(val names: List<String>, val bias: List<Double>, val vocab: Map<String, List<Double>>)
@Serializable data class ModelData(val version: String, val language: LanguageModel, val fusion: Fusion, val category: TypeModel? = null)

/** status is one of: confirmed, unverified, suspicion, info. Only an external list can produce "confirmed". */
@Serializable data class Indicator(val id: String, val source: String, val status: String, val title: LocalText, val why: LocalText, val evidence: String = "", val weight: Double = 0.0)
@Serializable data class Highlight(val start: Int, val end: Int, val indicator: String)

/** Same JSON shape as the backend response, so local and remote results are interchangeable. */
@Serializable
data class Analysis(
    val type: String, val score: Int, val level: String, val category: String, val confidence: String, val basis: String,
    val indicators: List<Indicator>, val highlights: List<Highlight>, val contributions: Map<String, Double>, val actions: List<String>,
    val details: Map<String, String> = emptyMap(), @SerialName("engine_version") val engineVersion: String = "", @SerialName("model_version") val modelVersion: String = "",
    @SerialName("analyzed_at") val analyzedAt: String = "",
) {
    /** unread, no_record or official when the result is told in words. The score must not be shown then. */
    val verdict: String? get() = details["verdict"]
}

data class ConfirmedMatch(val source: String, val name: String)
data class Intel(val confirmed: List<ConfirmedMatch> = emptyList(), val communityReports: Int = 0, val domainAgeDays: Int? = null)

/** One message of the "Scam or not?" practice, the same list the website uses. */
@Serializable data class PracticeItem(val scam: Boolean, val text: LocalText, val why: LocalText)

/** One scam of the guide, the same list the website uses. */
@Serializable data class GuideItem(val id: String, val name: LocalText, val says: LocalText, val how: LocalText, val act: LocalText)

object DetectionAssets {
    private fun read(name: String) = (DetectionAssets::class.java.getResourceAsStream("/$name") ?: error("$name missing from the build")).bufferedReader().use { it.readText() }
    val data: DetectionData by lazy { EngineJson.decodeFromString(DetectionData.serializer(), read("detection.json")) }
    val model: ModelData by lazy { EngineJson.decodeFromString(ModelData.serializer(), read("model.json")) }
    val guide: List<GuideItem> by lazy { EngineJson.decodeFromString(kotlinx.serialization.builtins.ListSerializer(GuideItem.serializer()), read("guide.json")) }
    val practice: List<PracticeItem> by lazy { EngineJson.decodeFromString(kotlinx.serialization.builtins.ListSerializer(PracticeItem.serializer()), read("practice.json")) }
}
