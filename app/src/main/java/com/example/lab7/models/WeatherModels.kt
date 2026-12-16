package com.example.lab7.models

import com.example.lab7.network.WeatherNetwork

object AppConstants {
    const val EXTRA_CITY = "extra_city"
    const val EXTRA_ERROR_MESSAGE = "extra_error_message"
    const val PREFS_NAME = "weather_prefs"
    const val KEY_LAST_CITY = "last_valid_city"
}

data class WeatherData(
    val cityName: String,
    val description: String,
    val iconCode: String,
    val temp: Double,
    val feelsLike: Double,
    val humidity: Int,
    val pressure: Int,
    val windSpeed: Double
) {
    val iconUrl: String
        get() = WeatherNetwork.buildIconUrl(iconCode)
}

data class WeatherScreenState(
    val weather: WeatherData? = null,
    val isInitialLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val fatalErrorMessage: String? = null,
    val isOnline: Boolean = true,
    val lastUpdatedMillis: Long? = null
)
