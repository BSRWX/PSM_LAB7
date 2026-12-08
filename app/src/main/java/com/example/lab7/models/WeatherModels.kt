package com.example.lab7.models

object AppConstants {
    const val EXTRA_CITY = "extra_city"
    const val EXTRA_ERROR_MESSAGE = "extra_error_message"
    const val PREFS_NAME = "weather_prefs"
    const val KEY_LAST_CITY = "last_valid_city"
}

data class WeatherData(
    val cityName: String,
    val description: String,
    val temp: Double,
    val feelsLike: Double,
    val humidity: Int,
    val pressure: Int,
    val windSpeed: Double
)

sealed interface WeatherUiState {
    data object Loading : WeatherUiState
    data class Ready(val data: WeatherData) : WeatherUiState
    data class Failed(val errorMessage: String) : WeatherUiState
}