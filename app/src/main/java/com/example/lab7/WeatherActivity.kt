package com.example.lab7

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.lab7.models.AppConstants
import com.example.lab7.models.WeatherData
import com.example.lab7.models.WeatherUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.roundToInt

class WeatherViewModel : ViewModel() {
    private val _uiState = MutableStateFlow<WeatherUiState>(WeatherUiState.Loading)
    val uiState: StateFlow<WeatherUiState> = _uiState.asStateFlow()

    private var hasFetched = false

    fun loadWeatherIfNeeded(city: String, context: Context) {
        if (hasFetched) return
        hasFetched = true

        viewModelScope.launch {
            _uiState.value = WeatherUiState.Loading
            val result = fetchWeatherFromApi(city, context)
            _uiState.value = result
        }
    }

    private suspend fun fetchWeatherFromApi(city: String, context: Context): WeatherUiState =
        withContext(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                val apiKey = BuildConfig.OPENWEATHER_API_KEY
                if (apiKey.isBlank()) {
                    Log.e("WeatherApp", "Brak klucza OPENWEATHER_API_KEY w local.properties!")
                    return@withContext WeatherUiState.Failed(
                        context.getString(R.string.error_invalid_api_key)
                    )
                }

                val encodedCity = URLEncoder.encode(city, "UTF-8")
                val lang = Locale.getDefault().language.ifBlank { "pl" }
                val urlString =
                    "https://api.openweathermap.org/data/2.5/weather?q=$encodedCity&appid=$apiKey&units=metric&lang=$lang"

                val url = URL(urlString)
                connection = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10_000
                    readTimeout = 10_000
                }

                val responseCode = connection.responseCode
                Log.d("WeatherApp", "HTTP Response Code: $responseCode")

                when (responseCode) {
                    HttpURLConnection.HTTP_OK -> {
                        val rawResponse = connection.inputStream.bufferedReader().use { it.readText() }
                        Log.d("WeatherApp", "Raw JSON: $rawResponse")

                        val weatherData = parseWeatherJson(rawResponse, city)

                        context.getSharedPreferences(AppConstants.PREFS_NAME, Context.MODE_PRIVATE)
                            .edit()
                            .putString(AppConstants.KEY_LAST_CITY, weatherData.cityName)
                            .apply()

                        WeatherUiState.Ready(weatherData)
                    }
                    HttpURLConnection.HTTP_NOT_FOUND -> {
                        WeatherUiState.Failed(context.getString(R.string.error_city_not_found))
                    }
                    HttpURLConnection.HTTP_UNAUTHORIZED -> {
                        Log.e("WeatherApp", "Błąd 401: Nieprawidłowy klucz API OpenWeather.")
                        WeatherUiState.Failed(context.getString(R.string.error_invalid_api_key))
                    }
                    else -> {
                        WeatherUiState.Failed(context.getString(R.string.error_unexpected_response))
                    }
                }
            } catch (e: IOException) {
                Log.e("WeatherApp", "Błąd sieci / timeout", e)
                WeatherUiState.Failed(context.getString(R.string.error_no_network))
            } catch (e: JSONException) {
                Log.e("WeatherApp", "Błąd parsowania JSON", e)
                WeatherUiState.Failed(context.getString(R.string.error_unexpected_response))
            } catch (e: Exception) {
                Log.e("WeatherApp", "Nieoczekiwany błąd", e)
                WeatherUiState.Failed(context.getString(R.string.error_unexpected_response))
            } finally {
                connection?.disconnect()
            }
        }

    private fun parseWeatherJson(jsonString: String, fallbackCity: String): WeatherData {
        val root = JSONObject(jsonString)

        val cityName = root.optString("name", fallbackCity).ifBlank { fallbackCity }

        val weatherArray = root.getJSONArray("weather")
        val firstWeather = weatherArray.getJSONObject(0)
        val rawDesc = firstWeather.getString("description")
        val description = rawDesc.replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
        }

        val mainObj = root.getJSONObject("main")
        val temp = mainObj.getDouble("temp")
        val feelsLike = mainObj.getDouble("feels_like")
        val pressure = mainObj.getInt("pressure")
        val humidity = mainObj.getInt("humidity")

        val windObj = root.getJSONObject("wind")
        val windSpeed = windObj.getDouble("speed")

        return WeatherData(
            cityName = cityName,
            description = description,
            temp = temp,
            feelsLike = feelsLike,
            humidity = humidity,
            pressure = pressure,
            windSpeed = windSpeed
        )
    }
}

class WeatherActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val city = intent.getStringExtra(AppConstants.EXTRA_CITY).orEmpty()

        setContent {
            WeatherDarkTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val viewModel: WeatherViewModel = viewModel()
                    val uiState by viewModel.uiState.collectAsState()

                    LaunchedEffect(city) {
                        if (city.isBlank()) {
                            returnErrorAndFinish(getString(R.string.error_city_not_found))
                        } else {
                            viewModel.loadWeatherIfNeeded(city, applicationContext)
                        }
                    }

                    when (val state = uiState) {
                        is WeatherUiState.Loading -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator()
                            }
                        }
                        is WeatherUiState.Ready -> {
                            LaunchedEffect(Unit) {
                                setResult(Activity.RESULT_OK)
                            }
                            WeatherDetailsScreen(data = state.data)
                        }
                        is WeatherUiState.Failed -> {
                            LaunchedEffect(state.errorMessage) {
                                returnErrorAndFinish(state.errorMessage)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun returnErrorAndFinish(errorMsg: String) {
        val resultIntent = Intent().apply {
            putExtra(AppConstants.EXTRA_ERROR_MESSAGE, errorMsg)
        }
        setResult(Activity.RESULT_CANCELED, resultIntent)
        finish()
    }
}

@Composable
fun WeatherDetailsScreen(data: WeatherData) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {
        Text(
            text = data.cityName,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = data.description,
            fontSize = 16.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 16.dp)
        )
        Text(
            text = "${data.temp.roundToInt()}°C",
            fontSize = 60.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = 24.dp)
        )

        WeatherDetailRow(
            label = stringResource(R.string.label_feels_like),
            value = "${data.feelsLike.roundToInt()}°C"
        )
        Spacer(modifier = Modifier.height(12.dp))
        WeatherDetailRow(
            label = stringResource(R.string.label_humidity),
            value = "${data.humidity}%"
        )
        Spacer(modifier = Modifier.height(12.dp))
        WeatherDetailRow(
            label = stringResource(R.string.label_pressure),
            value = "${data.pressure} hPa"
        )
        Spacer(modifier = Modifier.height(12.dp))
        WeatherDetailRow(
            label = stringResource(R.string.label_wind),
            value = String.format(Locale.getDefault(), "%.1f m/s", data.windSpeed)
        )
    }
}

@Composable
fun WeatherDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(12.dp)
            )
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                shape = RoundedCornerShape(12.dp)
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 16.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}