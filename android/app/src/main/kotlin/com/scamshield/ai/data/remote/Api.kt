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
@Serializable data class Member(val name: String = "", val email: String = "", val plus: Boolean = false, val left: Int = 0, val limit: Int = 0)
@Serializable data class OpinionRequest(val kind: String, val content: String, val language: String, val home: String)
@Serializable data class OpinionResponse(val result: Analysis, val left: Int = 0)
@Serializable data class Message(val message: String = "")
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
    @POST("api/app/opinion") suspend fun opinion(@Header("X-ScamShield-App") version: String, @Header("Authorization") key: String, @Body body: OpinionRequest): OpinionResponse
    @POST("api/app/sign-out") suspend fun signOut(@Header("X-ScamShield-App") version: String, @Header("Authorization") key: String): Message
}
