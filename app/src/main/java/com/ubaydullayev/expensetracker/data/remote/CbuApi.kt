package com.ubaydullayev.expensetracker.data.remote

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET

/**
 * O'zbekiston Respublikasi Markaziy banki: bugungi rasmiy kurslar.
 * https://cbu.uz/uz/arkhiv-kursov-valyut/json/ - barcha valyutalar, "1 [Nominal] birlik = Rate so'm".
 */
interface CbuApi {

    @GET("uz/arkhiv-kursov-valyut/json/")
    suspend fun latestRates(): List<CbuRateDto>

    companion object {
        private const val BASE_URL = "https://cbu.uz/"

        fun create(): CbuApi = Retrofit.Builder()
            .baseUrl(BASE_URL)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(CbuApi::class.java)
    }
}

/** API javobidagi bitta valyuta. R8 maydon nomlarini o'zgartirmasin (Gson nomi bo'yicha o'qiydi). */
@Keep
data class CbuRateDto(
    @SerializedName("Ccy") val code: String?,
    @SerializedName("Nominal") val nominal: String?,
    @SerializedName("Rate") val rate: String?,
    @SerializedName("Date") val date: String?,
)
