package com.scamshield.ai.data.remote

import com.scamshield.engine.Analysis
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.HTTP
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Url

@Serializable data class AnalyzeRequest(val content: String, val save: Boolean = false, @SerialName("share_anonymous") val shareAnonymous: Boolean = false)
@Serializable data class AnalyzeResponse(@SerialName("scan_id") val scanId: String? = null, val result: Analysis)
@Serializable data class RegisterRequest(val email: String, val password: String, @SerialName("display_name") val displayName: String)
@Serializable data class LoginRequest(val email: String, val password: String)
@Serializable data class EmailRequest(val email: String)
@Serializable data class VerifyRequest(val email: String, val code: String)
@Serializable data class ResetRequest(val email: String, val code: String, @SerialName("new_password") val newPassword: String)
@Serializable data class RefreshRequest(@SerialName("refresh_token") val refreshToken: String)
@Serializable data class PasswordRequest(val password: String)
@Serializable data class TokenPair(@SerialName("access_token") val access: String, @SerialName("refresh_token") val refresh: String, @SerialName("email_verified") val verified: Boolean = false, @SerialName("display_name") val name: String = "")
@Serializable data class Message(val message: String = "")
@Serializable data class ReportRequest(val kind: String, val value: String, val category: String, val note: String, val region: String)

@Serializable data class Count(val key: String, val count: Int)
@Serializable data class SourceCount(val source: String, val count: Int, @SerialName("last_sync") val lastSync: String? = null)
@Serializable data class VerifiedBlock(val total: Int, @SerialName("by_source") val bySource: List<SourceCount>)
@Serializable data class CommunityBlock(val total: Int, @SerialName("by_category") val byCategory: List<Count>, @SerialName("by_region") val byRegion: List<Count>, @SerialName("min_group") val minGroup: Int)
@Serializable data class ModelBlock(val total: Int, @SerialName("by_category") val byCategory: List<Count>, @SerialName("by_level") val byLevel: List<Count>)
@Serializable data class Overview(@SerialName("generated_at") val generatedAt: String, val demo: Boolean = false, val verified: VerifiedBlock, val community: CommunityBlock, val model: ModelBlock)
@Serializable data class TrendPoint(val date: String, val community: Int, val model: Int)
@Serializable data class Trends(val days: Int, val series: List<TrendPoint>)
@Serializable data class AdapterStatus(val id: String, val name: String, val access: String, val status: String, val records: Int = 0, val note: String = "")
@Serializable data class SystemStatus(val status: String, val edge: Boolean = false, @SerialName("model_version") val modelVersion: String = "", @SerialName("engine_version") val engineVersion: String = "", @SerialName("uptime_seconds") val uptime: Long = 0, @SerialName("median_latency_ms") val latency: Double? = null, val adapters: List<AdapterStatus> = emptyList())

@Serializable data class BnmAlert(val name: String = "", @SerialName("regisration_number") val regTypo: String = "", @SerialName("registration_number") val reg: String = "", @SerialName("added_date") val added: String = "", val websites: List<String>? = null)
@Serializable data class BnmResponse(val data: List<BnmAlert> = emptyList())

interface ScamShieldApi {
    @POST("api/v1/analyze/{type}") suspend fun analyze(@Path("type") type: String, @Body body: AnalyzeRequest): AnalyzeResponse
    @POST("api/v1/auth/register") suspend fun register(@Body b: RegisterRequest): Message
    @POST("api/v1/auth/login") suspend fun login(@Body b: LoginRequest): TokenPair
    @POST("api/v1/auth/refresh") suspend fun refresh(@Body b: RefreshRequest): TokenPair
    @POST("api/v1/auth/logout") suspend fun logout(@Body b: RefreshRequest): Message
    @POST("api/v1/auth/verify") suspend fun verify(@Body b: VerifyRequest): Message
    @POST("api/v1/auth/verify/resend") suspend fun resend(@Body b: EmailRequest): Message
    @POST("api/v1/auth/forgot") suspend fun forgot(@Body b: EmailRequest): Message
    @POST("api/v1/auth/reset") suspend fun reset(@Body b: ResetRequest): Message
    @HTTP(method = "DELETE", path = "api/v1/me", hasBody = true) suspend fun deleteAccount(@Body b: PasswordRequest): Message
    @DELETE("api/v1/scans") suspend fun deleteScans(): Message
    @POST("api/v1/reports") suspend fun report(@Body b: ReportRequest): Message
    @GET("api/v1/intelligence/overview") suspend fun overview(): Overview
    @GET("api/v1/intelligence/trends") suspend fun trends(@Query("days") days: Int): Trends
    @GET("api/v1/system/status") suspend fun status(): SystemStatus
}

/** Bank Negara Malaysia's public Open API. */
interface BnmApi { @GET suspend fun alerts(@Url url: String, @Header("Accept") accept: String = "application/vnd.BNM.API.v1+json"): BnmResponse }
