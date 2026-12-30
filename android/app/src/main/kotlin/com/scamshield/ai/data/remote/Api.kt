package com.scamshield.ai.data.remote

import com.scamshield.engine.Analysis
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Url

@Serializable data class AnalyzeRequest(val content: String, val language: String = "en", val home: String = "MY")
@Serializable data class AnalyzeResponse(val result: Analysis)
@Serializable data class BatchRequest(val kind: String, val items: List<String>, val language: String = "en", val home: String = "MY")
@Serializable data class BatchItem(val content: String, val result: Analysis)
@Serializable data class BatchResponse(val items: List<BatchItem>)
@Serializable data class ReportRequest(@SerialName("install_id") val installId: String, val kind: String, val value: String, val category: String, val note: String)
@Serializable data class ForgetRequest(@SerialName("install_id") val installId: String)
/** An answer to "Was this right?". There is no field for what was checked. */
@Serializable data class FeedbackRequest(val kind: String, val level: String, val score: Int, val category: String, val model: String, val answer: String)
@Serializable data class ConnectRequest(val challenge: String)
@Serializable data class ConnectResponse(val code: String)
@Serializable data class TokenRequest(val code: String, val verifier: String)
@Serializable data class TokenResponse(val key: String, val member: Member)
/** What the app shows about an account. The key is never part of it. */
@Serializable data class Member(
    val name: String = "", val email: String = "", val plus: Boolean = false, val left: Int = 0, val limit: Int = 0,
    /** What they can use ([plan]), what they pay for ([paid]), and a plan given to them by the owner. An admin has no monthly limit. */
    val plan: String = "", val paid: String = "free", val gift: Gift? = null, val admin: Boolean = false, val blocked: Boolean = false,
    /** The rest is the dashboard, the same as on the website (web/lib/activity.ts). [sync] is null until the person has said whether checks may be saved. */
    val since: String = "", val resets: String = "", val sync: Boolean? = null, val phones: Int = 0, val month: Int = 0, val total: Int = 0, val risky: Int = 0, val app: Int = 0, val web: Int = 0,
    val levels: Map<String, Int> = emptyMap(), val kinds: Map<String, Int> = emptyMap(), val days: List<DayCount> = emptyList(), val types: List<TypeCount> = emptyList(), val recent: List<RecentItem> = emptyList(),
)
@Serializable data class Gift(val plan: String, val until: String? = null)
/** The page for managing the account (web/app/api/app/account). Kept in memory only. */
@Serializable data class MyAccount(val username: String = "", val email: String = "", /** False for someone who signs in with Google only. */ val password: Boolean = false, val google: Boolean = false, val phones: List<SignedInPhone> = emptyList(), val plan: MyPlan = MyPlan())
@Serializable data class SignedInPhone(val since: String, @SerialName("this") val current: Boolean = false)
/** [yearly]: the plan is paid by the year. [open]: this person can buy. [live]: Stripe itself answered, and not only the website's own copy. [next]: the plan that starts when the paid month ends. */
@Serializable data class MyPlan(val open: Boolean = false, val test: Boolean = false, val paid: String = "free", val until: String? = null, val ending: Boolean = false, val late: Boolean = false, val receipts: Boolean = false, val yearly: Boolean = false, val next: String? = null, @SerialName("next_yearly") val nextYearly: Boolean = false, val card: PayCard? = null, val live: Boolean = true,
    val prices: Map<String, String> = emptyMap(), @SerialName("prices_year") val pricesYear: Map<String, String> = emptyMap(), val opinions: Map<String, Int> = emptyMap())
/** What Stripe lets us show of a card. The app never sees its number. */
@Serializable data class PayCard(val brand: String = "", val last4: String = "", val until: String = "")
@Serializable data class AccountChange(@SerialName("do") val what: String, val username: String? = null, val now: String? = null, val next: String? = null, val confirm: String? = null) { /** Holds passwords, so it never prints them. */ override fun toString() = "AccountChange($what)" }
@Serializable data class PlanRequest(@SerialName("do") val what: String, val plan: String? = null, val id: String? = null, /** month or year */ val every: String? = null)
/** [secret], [kind] and [key] open Stripe's card form. [sen] is a price in sen. */
@Serializable data class PlanAnswer(val secret: String? = null, val kind: String = "", val key: String? = null, val test: Boolean = false, val sen: Int? = null, val plan: String? = null, val receipts: List<Receipt> = emptyList())
@Serializable data class Receipt(val number: String = "", val at: String? = null, val sen: Int = 0)
/** What the owner wants to tell everyone. */
@Serializable data class OwnerNotice(val id: String, val en: String, val ms: String)
@Serializable data class NoticeResponse(val notice: OwnerNotice? = null)
@Serializable data class DayCount(val day: String, val n: Int, val risky: Int = 0)
@Serializable data class TypeCount(val id: String, val n: Int)
/** [level] and [score] are missing when scam.ai gave no answer. */
@Serializable data class RecentItem(val id: String, val what: String, val source: String, val kind: String, val level: String? = null, val score: Int? = null, val at: String)
/** What the account learns about one check. There is no field for what was checked. */
@Serializable data class Outcome(val id: String, val kind: String, val level: String, val score: Int, val category: String, val at: Long)
@Serializable data class ActivityRequest(val sync: Boolean? = null, val clear: Boolean = false, val gone: List<String> = emptyList(), val add: List<Outcome> = emptyList())
@Serializable data class ActivityResponse(val sync: Boolean? = null)
@Serializable data class OpinionRequest(val kind: String, val content: String, val language: String, val home: String)
@Serializable data class OpinionResponse(val result: Analysis, val left: Int = 0)
@Serializable data class Message(val message: String = "", val ms: String = "")
@Serializable data class AdapterStatus(val id: String, val name: String, val access: String, val status: String, val records: Int = 0, val note: String = "")
@Serializable data class SystemStatus(val status: String, val scamai: String = "not_set_up", @SerialName("model_version") val modelVersion: String = "", @SerialName("engine_version") val engineVersion: String = "", val adapters: List<AdapterStatus> = emptyList(),
    @SerialName("latest_app_version") val latestAppVersion: Int = 0, @SerialName("release_url") val releaseUrl: String = "")

@Serializable data class BnmAlert(val name: String = "", @SerialName("added_date") val added: String = "", val websites: List<String>? = null)
@Serializable data class BnmResponse(val data: List<BnmAlert> = emptyList())

interface ScamShieldApi {
    @POST("api/v1/analyze/{type}") suspend fun analyze(@Path("type") type: String, @Body body: AnalyzeRequest): AnalyzeResponse
    @POST("api/v1/analyze/batch") suspend fun batch(@Body body: BatchRequest): BatchResponse
    @POST("api/v1/reports") suspend fun report(@Body b: ReportRequest): Message
    @POST("api/v1/reports/forget") suspend fun forget(@Body b: ForgetRequest): Message
    @GET("api/v1/system/status") suspend fun status(): SystemStatus
}

/** Bank Negara Malaysia's public Open API. */
interface BnmApi { @GET suspend fun alerts(@Url url: String, @Header("Accept") accept: String = "application/vnd.BNM.API.v1+json"): BnmResponse }

/** The ScamShield website: the answers to "Was this right?", and the optional account (web/lib/phone.ts). */
interface SiteApi {
    @POST("api/feedback") suspend fun feedback(@Header("X-ScamShield-App") version: String, @Body body: FeedbackRequest): Message
    @POST("api/connect") suspend fun connect(@Header("X-ScamShield-App") version: String, @Header("Authorization") session: String, @Body body: ConnectRequest): ConnectResponse
    @POST("api/app/token") suspend fun token(@Header("X-ScamShield-App") version: String, @Body body: TokenRequest): TokenResponse
    @GET("api/app/me") suspend fun me(@Header("X-ScamShield-App") version: String, @Header("Authorization") key: String): Member
    @POST("api/app/activity") suspend fun activity(@Header("X-ScamShield-App") version: String, @Header("Authorization") key: String, @Body body: ActivityRequest): ActivityResponse
    @POST("api/app/opinion") suspend fun opinion(@Header("X-ScamShield-App") version: String, @Header("Authorization") key: String, @Body body: OpinionRequest): OpinionResponse
    @GET("api/app/account") suspend fun mine(@Header("X-ScamShield-App") version: String, @Header("Authorization") key: String): MyAccount
    @POST("api/app/account") suspend fun change(@Header("X-ScamShield-App") version: String, @Header("Authorization") key: String, @Body body: AccountChange): Message
    @POST("api/app/plan") suspend fun plan(@Header("X-ScamShield-App") version: String, @Header("Authorization") key: String, @Body body: PlanRequest): PlanAnswer
    @GET("api/notice") suspend fun notice(@Header("X-ScamShield-App") version: String): NoticeResponse
    @POST("api/app/sign-out") suspend fun signOut(@Header("X-ScamShield-App") version: String, @Header("Authorization") key: String): Message
}
