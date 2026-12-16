package com.example.lab7.viewmodel

import android.app.Application
import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.lab7.BuildConfig
import com.example.lab7.R
import com.example.lab7.models.AppConstants
import com.example.lab7.models.WeatherScreenState
import com.example.lab7.network.NetworkMonitor
import com.example.lab7.network.WeatherNetwork
import com.example.lab7.network.toWeatherData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds

class WeatherViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext: Context = application.applicationContext
    private val networkMonitor = NetworkMonitor(appContext)

    private val _uiState = MutableStateFlow(
        WeatherScreenState(isOnline = networkMonitor.isCurrentlyOnline())
    )
    val uiState: StateFlow<WeatherScreenState> = _uiState.asStateFlow()

    private var currentCity: String = ""
    private var hasInitialized = false
    private var isScreenVisible = false

    private var networkObserverJob: Job? = null
    private var autoRefreshJob: Job? = null
    private var fetchJob: Job? = null

    private var remainingAutoRefreshMs: Long = AUTO_REFRESH_INTERVAL_MS
    private var autoRefreshCountdownStartedAtMs: Long? = null

    fun initialize(city: String) {
        if (hasInitialized) return
        hasInitialized = true
        currentCity = city

        if (city.isBlank()) {
            val msg = appContext.getString(R.string.error_city_not_found)
            _uiState.update {
                it.copy(
                    isInitialLoading = false,
                    isRefreshing = false,
                    errorMessage = msg,
                    fatalErrorMessage = msg
                )
            }
            return
        }

        if (!networkMonitor.isCurrentlyOnline()) {
            val msg = appContext.getString(R.string.error_no_network)
            _uiState.update {
                it.copy(
                    isInitialLoading = false,
                    isRefreshing = false,
                    isOnline = false,
                    errorMessage = msg,
                    fatalErrorMessage = msg
                )
            }
            return
        }

        launchFetch(reason = "wejście na ekran", isManualRefresh = false)
    }

    fun setScreenVisible(visible: Boolean) {
        if (isScreenVisible == visible) return
        isScreenVisible = visible

        if (visible) {
            Log.d(TAG, "[${formatLogTime()}] Ekran pogody widoczny – wznawiam obserwację sieci i odliczanie")
            startObservingNetwork()
            if (_uiState.value.isOnline && _uiState.value.weather != null) {
                startAutoRefreshTimerIfNeeded()
            }
        } else {
            Log.d(TAG, "[${formatLogTime()}] Aplikacja w tle – wstrzymuję odliczanie i obserwację sieci")
            pauseAutoRefreshTimer("przejście w tło")
            networkObserverJob?.cancel()
            networkObserverJob = null
        }
    }

    fun refreshManually() {
        if (currentCity.isBlank()) return

        if (!_uiState.value.isOnline) {
            Log.d(TAG, "[${formatLogTime()}] Gest odświeżania zablokowany – brak dostępu do internetu")
            _uiState.update {
                it.copy(
                    isRefreshing = false,
                    errorMessage = appContext.getString(R.string.error_offline_refresh_unavailable)
                )
            }
            return
        }

        if (fetchJob?.isActive == true) return
        launchFetch(reason = "gest pociągnięcia w dół", isManualRefresh = true)
    }

    private fun startObservingNetwork() {
        if (networkObserverJob?.isActive == true) return
        networkObserverJob = viewModelScope.launch {
            networkMonitor.observeIsOnline().collect { online ->
                val wasOnline = _uiState.value.isOnline
                val offlineMsg = appContext.getString(R.string.error_offline_refresh_unavailable)

                _uiState.update { state ->
                    state.copy(
                        isOnline = online,
                        errorMessage = if (online && state.errorMessage == offlineMsg) {
                            null
                        } else {
                            state.errorMessage
                        }
                    )
                }

                if (!online) {
                    pauseAutoRefreshTimer("brak sieci")
                } else {
                    if (!wasOnline && currentCity.isNotBlank() && _uiState.value.weather != null) {
                        Log.d(TAG, "[${formatLogTime()}] Odzyskano sieć – automatyczne odświeżenie danych")
                        launchFetch(reason = "odzyskanie sieci", isManualRefresh = false)
                    } else if (_uiState.value.weather != null) {
                        startAutoRefreshTimerIfNeeded()
                    }
                }
            }
        }
    }

    private fun launchFetch(reason: String, isManualRefresh: Boolean) {
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            val succeeded = fetchWeatherInternal(reason = reason, isManualRefresh = isManualRefresh)
            if (succeeded || _uiState.value.weather != null) {
                resetAndRestartAutoRefreshTimer()
            }
        }
    }

    private suspend fun fetchWeatherInternal(reason: String, isManualRefresh: Boolean): Boolean {
        val hasExistingData = _uiState.value.weather != null
        _uiState.update { state ->
            state.copy(
                isInitialLoading = !hasExistingData,
                isRefreshing = hasExistingData && isManualRefresh,
                errorMessage = if (isManualRefresh) null else state.errorMessage
            )
        }

        Log.d(TAG, "[${formatLogTime()}] Zapytanie HTTP dla '$currentCity' (powód: $reason)")

        return try {
            val apiKey = BuildConfig.OPENWEATHER_API_KEY
            if (apiKey.isBlank()) {
                Log.e(TAG, "Brak klucza OPENWEATHER_API_KEY w local.properties!")
                handleFetchFailure(appContext.getString(R.string.error_invalid_api_key))
                return false
            }

            val lang = Locale.getDefault().language.ifBlank { "pl" }
            val response = WeatherNetwork.api.getCurrentWeather(
                city = currentCity,
                apiKey = apiKey,
                units = "metric",
                lang = lang
            )
            val weatherData = response.toWeatherData(fallbackCity = currentCity)

            appContext.getSharedPreferences(AppConstants.PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(AppConstants.KEY_LAST_CITY, weatherData.cityName)
                .apply()

            _uiState.update { state ->
                state.copy(
                    weather = weatherData,
                    isInitialLoading = false,
                    isRefreshing = false,
                    errorMessage = null,
                    fatalErrorMessage = null,
                    lastUpdatedMillis = System.currentTimeMillis()
                )
            }
            Log.d(TAG, "[${formatLogTime()}] Pobrano pogodę dla '${weatherData.cityName}' (ikona: ${weatherData.iconCode})")
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            Log.e(TAG, "Błąd HTTP ${e.code()} podczas pobierania pogody", e)
            val msg = when (e.code()) {
                404 -> appContext.getString(R.string.error_city_not_found)
                401 -> appContext.getString(R.string.error_invalid_api_key)
                else -> appContext.getString(R.string.error_unexpected_response)
            }
            handleFetchFailure(msg)
            false
        } catch (e: IOException) {
            Log.e(TAG, "Błąd sieci / wejścia-wyjścia podczas pobierania pogody", e)
            handleFetchFailure(appContext.getString(R.string.error_no_network))
            false
        } catch (e: SerializationException) {
            Log.e(TAG, "Błąd serializacji odpowiedzi JSON", e)
            handleFetchFailure(appContext.getString(R.string.error_unexpected_response))
            false
        } catch (e: Exception) {
            Log.e(TAG, "Nieoczekiwany błąd podczas pobierania pogody", e)
            handleFetchFailure(appContext.getString(R.string.error_unexpected_response))
            false
        } finally {
            _uiState.update { state ->
                state.copy(
                    isInitialLoading = false,
                    isRefreshing = false
                )
            }
        }
    }

    private fun handleFetchFailure(message: String) {
        _uiState.update { state ->
            if (state.weather == null) {
                state.copy(
                    isInitialLoading = false,
                    isRefreshing = false,
                    errorMessage = message,
                    fatalErrorMessage = message
                )
            } else {
                state.copy(
                    isInitialLoading = false,
                    isRefreshing = false,
                    errorMessage = message
                )
            }
        }
    }

    private fun resetAndRestartAutoRefreshTimer() {
        autoRefreshJob?.cancel()
        autoRefreshJob = null
        autoRefreshCountdownStartedAtMs = null
        remainingAutoRefreshMs = AUTO_REFRESH_INTERVAL_MS
        startAutoRefreshTimerIfNeeded()
    }

    private fun startAutoRefreshTimerIfNeeded() {
        if (!isScreenVisible || !_uiState.value.isOnline || _uiState.value.weather == null) return
        if (autoRefreshJob?.isActive == true) return

        autoRefreshJob = viewModelScope.launch {
            while (isActive && isScreenVisible && _uiState.value.isOnline) {
                val delayMs = remainingAutoRefreshMs.coerceAtLeast(1_000L)
                autoRefreshCountdownStartedAtMs = SystemClock.elapsedRealtime()
                Log.d(TAG, "[${formatLogTime()}] Odliczanie auto-odświeżania: ${delayMs / 1000}s")

                delay(delayMs.milliseconds)

                autoRefreshCountdownStartedAtMs = null
                remainingAutoRefreshMs = AUTO_REFRESH_INTERVAL_MS

                if (isScreenVisible && _uiState.value.isOnline && fetchJob?.isActive != true) {
                    fetchWeatherInternal(
                        reason = "automatyczne co 5 minut",
                        isManualRefresh = false
                    )
                }
            }
        }
    }

    private fun pauseAutoRefreshTimer(reason: String) {
        val startedAt = autoRefreshCountdownStartedAtMs
        if (startedAt != null) {
            val elapsed = SystemClock.elapsedRealtime() - startedAt
            remainingAutoRefreshMs = (remainingAutoRefreshMs - elapsed).coerceAtLeast(1_000L)
            autoRefreshCountdownStartedAtMs = null
        }
        if (autoRefreshJob != null) {
            autoRefreshJob?.cancel()
            autoRefreshJob = null
            Log.d(
                TAG,
                "[${formatLogTime()}] Wstrzymano auto-odświeżanie ($reason), pozostało: ${remainingAutoRefreshMs / 1000}s"
            )
        }
    }

    private fun formatLogTime(): String {
        return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
    }

    companion object {
        private const val TAG = "WeatherApp"
        const val AUTO_REFRESH_INTERVAL_MS = 5 * 60 * 1_000L
    }
}
