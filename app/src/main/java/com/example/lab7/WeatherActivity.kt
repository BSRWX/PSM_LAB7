package com.example.lab7

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.example.lab7.models.AppConstants
import com.example.lab7.models.WeatherData
import com.example.lab7.models.WeatherScreenState
import com.example.lab7.ui.components.OfflineBanner
import com.example.lab7.viewmodel.WeatherViewModel
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.seconds

class WeatherActivity : ComponentActivity() {

    private val weatherViewModel: WeatherViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )

        val city = intent.getStringExtra(AppConstants.EXTRA_CITY).orEmpty()
        weatherViewModel.initialize(city)

        setContent {
            WeatherDarkTheme {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .systemBarsPadding(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val uiState by weatherViewModel.uiState.collectAsStateWithLifecycle()

                    val fatalError = uiState.fatalErrorMessage
                    if (fatalError != null) {
                        LaunchedEffect(fatalError) {
                            returnErrorAndFinish(fatalError)
                        }
                    }

                    val weather = uiState.weather
                    when {
                        weather != null -> {
                            LaunchedEffect(Unit) {
                                setResult(RESULT_OK)
                            }
                            WeatherDetailsScreen(
                                state = uiState,
                                data = weather,
                                onRefresh = { weatherViewModel.refreshManually() }
                            )
                        }
                        uiState.isInitialLoading -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator()
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        weatherViewModel.setScreenVisible(true)
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            weatherViewModel.setScreenVisible(false)
        }
    }

    private fun returnErrorAndFinish(errorMsg: String) {
        val resultIntent = Intent().apply {
            putExtra(AppConstants.EXTRA_ERROR_MESSAGE, errorMsg)
        }
        setResult(RESULT_CANCELED, resultIntent)
        finish()
    }
}

@Composable
fun WeatherDetailsScreen(
    state: WeatherScreenState,
    data: WeatherData,
    onRefresh: () -> Unit
) {
    val pullToRefreshState = rememberPullToRefreshState()
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()

    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = onRefresh,
        state = pullToRefreshState,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp)
        ) {
            if (!state.isOnline) {
                OfflineBanner(
                    message = stringResource(R.string.offline_banner_weather),
                    modifier = Modifier.padding(bottom = 16.dp)
                )
            } else if (!state.errorMessage.isNullOrBlank()) {
                OfflineBanner(
                    message = state.errorMessage,
                    modifier = Modifier.padding(bottom = 16.dp)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .background(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(16.dp)
                        )
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(16.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = data.iconUrl,
                        contentDescription = data.description.ifBlank {
                            stringResource(R.string.weather_icon_fallback_desc)
                        },
                        placeholder = painterResource(R.drawable.ic_weather_placeholder),
                        error = painterResource(R.drawable.ic_weather_error),
                        fallback = painterResource(R.drawable.ic_weather_error),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(64.dp)
                    )
                }

                Spacer(modifier = Modifier.width(16.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = data.cityName,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = data.description,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }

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
                value = String.format(locale, "%.1f m/s", data.windSpeed)
            )

            state.lastUpdatedMillis?.let { updatedMillis ->
                Spacer(modifier = Modifier.height(20.dp))
                LastUpdatedFooter(
                    lastUpdatedMillis = updatedMillis,
                    isOnline = state.isOnline,
                    locale = locale
                )
            }
        }
    }
}

@Composable
private fun LastUpdatedFooter(
    lastUpdatedMillis: Long,
    isOnline: Boolean,
    locale: Locale
) {
    var nowMillis by remember(lastUpdatedMillis) {
        mutableLongStateOf(System.currentTimeMillis())
    }

    LaunchedEffect(lastUpdatedMillis) {
        while (true) {
            delay(30.seconds)
            nowMillis = System.currentTimeMillis()
        }
    }

    val formattedTime = remember(lastUpdatedMillis, locale) {
        SimpleDateFormat("HH:mm", locale).format(Date(lastUpdatedMillis))
    }

    val footerText = if (isOnline) {
        stringResource(R.string.updated_at_format, formattedTime)
    } else {
        val elapsedMinutes = ((nowMillis - lastUpdatedMillis).coerceAtLeast(0L)) / 60_000L
        val ageText = when {
            elapsedMinutes < 1L -> stringResource(R.string.data_age_just_now)
            elapsedMinutes == 1L -> stringResource(R.string.data_age_one_minute)
            elapsedMinutes < 60L -> stringResource(R.string.data_age_minutes, elapsedMinutes)
            else -> stringResource(R.string.data_age_over_hour)
        }
        "$ageText ($formattedTime)"
    }

    Text(
        text = footerText,
        fontSize = 13.sp,
        color = if (isOnline) {
            MaterialTheme.colorScheme.onSurfaceVariant
        } else {
            MaterialTheme.colorScheme.error
        }
    )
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
