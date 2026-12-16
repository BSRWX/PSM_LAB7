package com.example.lab7

import com.example.lab7.network.WeatherNetwork
import com.example.lab7.network.WeatherResponseDto
import com.example.lab7.network.toWeatherData
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class WeatherResponseParsingTest {

    private fun readResource(fileName: String): String {
        val stream = javaClass.classLoader?.getResourceAsStream(fileName)
        assertNotNull("Brak pliku zasobu testowego: $fileName", stream)
        return stream!!.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    @Test
    fun parsesSavedOpenWeatherResponseCorrectly() {
        val rawJson = readResource("weather_response_tarnow.json")

        val dto = WeatherNetwork.json.decodeFromString<WeatherResponseDto>(rawJson)
        val weather = dto.toWeatherData(fallbackCity = "Fallback")

        assertEquals("Tarnów", weather.cityName)
        assertEquals("Zachmurzenie małe", weather.description)
        assertEquals("03d", weather.iconCode)
        assertEquals("https://openweathermap.org/img/wn/03d@2x.png", weather.iconUrl)
        assertEquals(17.42, weather.temp, 0.001)
        assertEquals(16.85, weather.feelsLike, 0.001)
        assertEquals(62, weather.humidity)
        assertEquals(1016, weather.pressure)
        assertEquals(3.6, weather.windSpeed, 0.001)
    }

    @Test
    fun ignoresUnknownFieldsAddedByApi() {
        val jsonWithUnknownFields = """
            {
              "name": "Kraków",
              "uv_index": 5.4,
              "future_service_metadata": {
                "provider": "openweather-v3",
                "experimental": true
              },
              "weather": [
                {
                  "description": "bezchmurnie",
                  "icon": "01n",
                  "extra_weather_flag": 123
                }
              ],
              "main": {
                "temp": 9.5,
                "feels_like": 7.8,
                "pressure": 1022,
                "humidity": 54,
                "dew_point": 1.2
              },
              "wind": {
                "speed": 2.4,
                "extra_gust_category": "calm"
              }
            }
        """.trimIndent()

        val dto = WeatherNetwork.json.decodeFromString<WeatherResponseDto>(jsonWithUnknownFields)
        val weather = dto.toWeatherData()

        assertEquals("Kraków", weather.cityName)
        assertEquals("Bezchmurnie", weather.description)
        assertEquals("01n", weather.iconCode)
        assertEquals("https://openweathermap.org/img/wn/01n@2x.png", weather.iconUrl)
        assertEquals(9.5, weather.temp, 0.001)
        assertEquals(7.8, weather.feelsLike, 0.001)
        assertEquals(54, weather.humidity)
        assertEquals(1022, weather.pressure)
        assertEquals(2.4, weather.windSpeed, 0.001)
    }

    @Test(expected = SerializationException::class)
    fun throwsSerializationExceptionOnMalformedResponse() {
        val malformedJson = """{"name": "Tarnów", "main": {"temp": "nie-liczba"}}"""
        WeatherNetwork.json.decodeFromString<WeatherResponseDto>(malformedJson)
    }
}
