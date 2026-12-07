package com.example.callerid.network

import com.google.i18n.phonenumbers.PhoneNumberUtil
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

data class LookupResponse(
    val found: Boolean,
    val name: String?,
    val category: String?,
    val locationLabel: String? = null,
    val isSpam: Boolean = false,
    val spamScore: Int = 0,
    val isVerified: Boolean = false
)

data class SpamReportRequest(
    val e164Number: String,
    val suggestedName: String = "Suspected Spam",
    val category: String = "Spam",
    val locationLabel: String? = null,
    val deviceHash: String,
    val reason: String = "Reported from CallerID app"
)

data class SpamReportResponse(
    val success: Boolean
)

interface CallerApiService {
    @GET("api/v1/lookup/{number}")
    suspend fun lookupNumber(@Path("number") e164Number: String): LookupResponse

    @POST("api/v1/report")
    suspend fun reportSpam(@Body request: SpamReportRequest): SpamReportResponse
}

object CallerApiClient {
    private val retrofit = Retrofit.Builder()
        .baseUrl("http://10.0.2.2:3000/") // Use https://your-api-domain.com/ in production
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    val api: CallerApiService = retrofit.create(CallerApiService::class.java)

    fun normalizeToE164(rawNumber: String, defaultRegion: String = "CA"): String {
        return try {
            val phoneUtil = PhoneNumberUtil.getInstance()
            val parsed = phoneUtil.parse(rawNumber, defaultRegion)
            phoneUtil.format(parsed, PhoneNumberUtil.PhoneNumberFormat.E164)
        } catch (e: Exception) {
            rawNumber.trim()
        }
    }
}
