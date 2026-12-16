package com.example.lab7

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.lab7.models.AppConstants
import com.example.lab7.ui.components.OfflineBanner
import com.example.lab7.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        setContent {
            WeatherDarkTheme {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .systemBarsPadding(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MainScreen()
                }
            }
        }
    }
}

@Composable
fun MainScreen(mainViewModel: MainViewModel = viewModel()) {
    val context = LocalContext.current
    val isOnline by mainViewModel.isOnline.collectAsStateWithLifecycle()

    val prefs = remember {
        context.getSharedPreferences(AppConstants.PREFS_NAME, Context.MODE_PRIVATE)
    }

    var cityInput by rememberSaveable {
        mutableStateOf(prefs.getString(AppConstants.KEY_LAST_CITY, "") ?: "")
    }
    var hasSavedCity by rememberSaveable {
        mutableStateOf(cityInput.isNotBlank())
    }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var isNavigating by remember { mutableStateOf(false) }

    val weatherLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        isNavigating = false
        if (result.resultCode == Activity.RESULT_CANCELED) {
            val returnedError = result.data?.getStringExtra(AppConstants.EXTRA_ERROR_MESSAGE)
            if (!returnedError.isNullOrBlank()) {
                errorMessage = returnedError
            }
        } else if (result.resultCode == Activity.RESULT_OK) {
            errorMessage = null
            hasSavedCity = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Top
    ) {
        if (!isOnline) {
            OfflineBanner(
                message = stringResource(R.string.offline_banner_main),
                modifier = Modifier.padding(bottom = 16.dp)
            )
        }

        Text(
            text = stringResource(R.string.title_main),
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 24.dp)
        )

        OutlinedTextField(
            value = cityInput,
            onValueChange = {
                cityInput = it
                if (errorMessage != null) errorMessage = null
            },
            label = { Text(stringResource(R.string.label_city)) },
            isError = errorMessage != null,
            supportingText = {
                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = {
                val trimmedCity = cityInput.trim()
                if (trimmedCity.isNotEmpty() && !isNavigating && isOnline) {
                    isNavigating = true
                    errorMessage = null
                    val intent = Intent(context, WeatherActivity::class.java).apply {
                        putExtra(AppConstants.EXTRA_CITY, trimmedCity)
                    }
                    weatherLauncher.launch(intent)
                }
            },
            enabled = cityInput.trim().isNotEmpty() && !isNavigating && isOnline,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Text(text = stringResource(R.string.btn_check_weather))
        }

        if (hasSavedCity && errorMessage == null) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.last_city_hint),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
