package com.example.lab7.network

import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query

interface OpenWeatherApi {
    @GET("weather")
    suspend fun getCurrentWeather(
        @Query("q") city: String,
        @Query("appid") apiKey: String,
        @Query("units") units: String = "metric",
        @Query("lang") lang: String = "pl"
    ): WeatherResponseDto
}

object WeatherNetwork {
    const val BASE_URL = "https://api.openweathermap.org/data/2.5/"
    private const val ICON_BASE_URL = "https://openweathermap.org/img/wn/"

    val json: Json = Json {
        ignoreUnknownKeys = true
    }

    val api: OpenWeatherApi by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(OpenWeatherApi::class.java)
    }

    fun buildIconUrl(iconCode: String): String {
        return if (iconCode.isBlank()) "" else "${ICON_BASE_URL}${iconCode}@2x.png"
    }
}
