package com.example.lab7.network

import com.example.lab7.models.WeatherData
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable
data class WeatherResponseDto(
    val name: String = "",
    val weather: List<WeatherConditionDto> = emptyList(),
    val main: WeatherMainDto,
    val wind: WeatherWindDto
)

@Serializable
data class WeatherConditionDto(
    val description: String = "",
    val icon: String = ""
)

@Serializable
data class WeatherMainDto(
    val temp: Double,
    @SerialName("feels_like")
    val feelsLike: Double,
    val pressure: Int,
    val humidity: Int
)

@Serializable
data class WeatherWindDto(
    val speed: Double
)

fun WeatherResponseDto.toWeatherData(fallbackCity: String = ""): WeatherData {
    val firstCondition = weather.firstOrNull()
    val rawDesc = firstCondition?.description.orEmpty()
    val formattedDesc = rawDesc.replaceFirstChar {
        if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
    }
    return WeatherData(
        cityName = name.ifBlank { fallbackCity },
        description = formattedDesc,
        iconCode = firstCondition?.icon.orEmpty(),
        temp = main.temp,
        feelsLike = main.feelsLike,
        humidity = main.humidity,
        pressure = main.pressure,
        windSpeed = wind.speed
    )
}
