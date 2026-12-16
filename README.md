# Aplikacja Pogodowa – Protokół HTTP (Konspekty 7 i 8)

Aplikacja mobilna na system Android napisana w języku **Kotlin** z interfejsem **Jetpack Compose** (ciemny motyw Material 3 w odcieniach fioletu). Pobiera bieżące dane pogodowe z API **OpenWeather** dla miasta wpisanego przez użytkownika, korzysta z deklaratywnej warstwy sieciowej (**Retrofit** + **kotlinx.serialization**), zarządza stanem ekranu w **ViewModel** (`StateFlow`), obsługuje odświeżanie ręczne i automatyczne, pobiera ikony warunków pogodowych przez **Coil 3**, monitoruje potwierdzony dostęp do internetu (**ConnectivityManager**) oraz weryfikuje parsowanie odpowiedzi testami jednostkowymi.

---

## Zrzuty ekranu

| Ekran główny (`MainActivity`) | Ekran szczegółów (`WeatherActivity`) |
| :---: | :---: |
| <img src="screeny/screen_1.png" alt="Ekran główny" width="300"/> | <img src="screeny/screen_2.png" alt="Ekran szczegółów pogody" width="300"/> |

---

## Realizacja wymagań – Konspekt 8 (Protokół HTTP – część II)

### Zadanie 1 – Zapytanie napisane deklaracją (Retrofit + `kotlinx.serialization`)
* **Zależności i wtyczka kompilatora:** W `gradle/libs.versions.toml` i `app/build.gradle.kts` skonfigurowano:
  * `com.squareup.retrofit2:retrofit:3.0.0`
  * `com.squareup.retrofit2:converter-kotlinx-serialization:3.0.0`
  * `org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0`
  * wtyczkę kompilatora `org.jetbrains.kotlin.plugin.serialization` (w wersji zgodnej z Kotlin `2.4.10`).
* **Interfejs deklaratywny (`OpenWeatherApi.kt`):**
  * Adres bazowy `https://api.openweathermap.org/data/2.5/` zakończony jest wymaganym ukośnikiem `/`.
  * Ścieżka w adnotacji `@GET("weather")` nie zawiera wiodącego ukośnika, dzięki czemu nie gubi prefiksu `/data/2.5/`.
  * Parametry zapytania (`q`, `appid`, `units`, `lang`) opisano adnotacją `@Query`, a metoda `getCurrentWeather` jest funkcją `suspend` (wykonywaną przez Retrofit poza wątkiem głównym).
* **Model odpowiedzi (`WeatherDto.kt`):**
  * Klasy danych `WeatherResponseDto`, `WeatherConditionDto`, `WeatherMainDto` oraz `WeatherWindDto` oznaczono adnotacją `@Serializable`.
  * Pole JSON `feels_like` zmapowano na idiomatyczną nazwę Kotlinową `feelsLike` za pomocą `@SerialName("feels_like")`.
  * Konfiguracja `Json { ignoreUnknownKeys = true }` w `WeatherNetwork` pomija dodatkowe pola zwracane przez OpenWeather (oraz przyszłe rozszerzenia API).
* **Obsługa błędów (`WeatherViewModel.kt`):**
  * Kody odpowiedzi spoza zakresu `2xx` rozróżniane są na podstawie `HttpException.code()` (`404` – brak miasta, `401` – błędny lub brakujący klucz API, pozostałe – nieoczekiwana odpowiedź serwera).
  * Brak łączności lub przekroczenie czasu oczekiwania przechwytywane są jako `IOException`, a błędy struktury JSON jako `SerializationException`.

#### Do sprawozdania – porównanie ilości kodu (Konspekt 7 vs Konspekt 8)

| Element warstwy sieciowej i parsowania | Konspekt 7 (`HttpURLConnection` + `JSONObject`) | Konspekt 8 (`Retrofit` + `kotlinx.serialization`) | Różnica |
| :--- | :---: | :---: | :---: |
| Obsługa połączenia HTTP (URL, kodowanie parametrów, limity czasu, `responseCode`, strumień, zamykanie połączenia) | **64 linie** (`fetchWeatherFromApi`) | **9 linii** (`OpenWeatherApi`) + **15 linii** (`WeatherNetwork`) + **6 linii** wywołania w `ViewModel` | **−34 linie** |
| Rozbiór JSON i mapowanie pól odpowiedzi | **32 linie** (`parseWeatherJson`) | **25 linii** (`@Serializable` DTO) + **16 linii** (`toWeatherData` wraz z polem ikony) | **+9 linii** *(deklaratywne klasy + nowe pole `icon`)* |
| **Łącznie kod sieci + parsowania** | **96 linii** *(80 niepustych)* | **71 linii** *(w tym 49 linii czystych deklaracji w `OpenWeatherApi.kt` i `WeatherDto.kt`)* | **−25 linii ogółem / −47 linii względem kodu imperatywnego** |

**Wniosek:** Zniknęło kilkadziesiąt linii powtarzalnego, podatnego na błędy kodu imperatywnego (`URLEncoder`, otwieranie/zamykanie `HttpURLConnection`, ręczne odczytywanie `inputStream`, ręczne przełączanie wątku `withContext(Dispatchers.IO)`, ręczne wyciąganie kluczy z `JSONObject`). Nowy kod jest w pełni deklaratywny, bezpieczny typowo w czasie kompilacji, odporny na nowe pola w API (`ignoreUnknownKeys = true`) i bezpośrednio testowalny bez dostępu do sieci.

---

### Zadanie 2 – Jedno miejsce na stan ekranu (`ViewModel` + `StateFlow`)
* **Jeden obiekt stanu (`WeatherScreenState`):** Cały stan ekranu pogody przechowywany jest w jednej niemutowalnej klasie danych zawierającej: `weather`, `isInitialLoading`, `isRefreshing`, `errorMessage`, `fatalErrorMessage`, `isOnline` oraz `lastUpdatedMillis`.
* **Brak wycieków pamięci:** Zarówno `WeatherViewModel`, jak i `MainViewModel` dziedziczą po `AndroidViewModel` i korzystają wyłącznie z `applicationContext` (nigdy nie przechowują referencji do `Activity` ani komponentów UI).
* **Korutyny i cykl życia:** Wszystkie operacje sieciowe, obserwacja sieci i odliczanie działają w `viewModelScope`, a interfejs Compose odbiera `StateFlow` z użyciem `collectAsStateWithLifecycle()`.
* **Odporność na obrót ekranu:** Ponieważ `WeatherViewModel` przeżywa zmianę konfiguracji, a inicjalizacja jest jednorazowa (`hasInitialized`), obrót urządzenia nie kasuje danych, nie wysyła drugiego zapytania HTTP w Logcat ani nie restartuje 5-minutowego licznika.

---

### Zadanie 3 – Odświeżanie ręczne i automatyczne
* **Gest pociągnięcia w dół:** Ekran szczegółów (`WeatherActivity.kt`) opakowano w komponent Material 3 `PullToRefreshBox` ze stanem z `rememberPullToRefreshState()` oraz przewijalną kolumną (`verticalScroll`), co umożliwia wywołanie gestu na całej powierzchni ekranu.
* **Zdejmowanie wskaźnika w każdej sytuacji:** Flaga `isRefreshing` jest zawsze resetowana do `false` w bloku `finally` funkcji `fetchWeatherInternal` – również w przypadku błędu sieci, timeoutu lub błędu HTTP, dzięki czemu wskaźnik nigdy nie kręci się w nieskończoność.
* **Zachowanie dotychczasowych danych:** Odświeżanie nie opróżnia pola `weather`. Poprzednie dane pozostają widoczne do momentu nadejścia nowych, a w razie błędu obok nich wyświetlany jest komunikat błędu.
* **Automatyczne odświeżanie co 5 minut:** W `WeatherViewModel` działa pętla w korutynie `viewModelScope` z zawieszającym `delay(...)` (interwał 5 minut = `300_000 ms`). Każde zapytanie logowane jest w Logcat wraz z godziną i powodem wywołania.
  * **Pauza w tle i brak restartu przy obrocie:** `WeatherActivity` wywołuje `setScreenVisible(true)` w `onStart()` oraz `setScreenVisible(false)` w `onStop()` **wyłącznie gdy `!isChangingConfigurations`**. Dzięki temu przejście w tło wstrzymuje odliczanie (0 zapytań w tle), powrót je wznawia, a obrót telefonu pozwala na ciągłe odliczanie bez resetowania.
  * **Dlaczego nie `WorkManager`:** `WorkManager` wymusza minimalny okres pracy okresowej w tle wynoszący 15 minut, dlatego odświeżanie co 5 minut przy otwartej aplikacji realizowane jest korutyną w `viewModelScope`.

---

### Zadanie 4 – Ikona warunków pogodowych (Coil 3)
* **Kod i adres ikony:** Do `WeatherConditionDto` dodano pole `icon` (np. `"03d"` w dzień, `"01n"` w nocy), a `WeatherNetwork.buildIconUrl(iconCode)` buduje adres `https://openweathermap.org/img/wn/{kod}@2x.png`.
* **Biblioteka Coil 3:** Dołączono **oba wymagane artefakty** (`io.coil-kt.coil3:coil-compose:3.6.3` oraz `io.coil-kt.coil3:coil-network-okhttp:3.6.3`), dzięki czemu komponent `AsyncImage` pobiera i buforuje obrazki po HTTPS.
* **Dostępność, stany pośrednie i stabilność układu:**
  * `contentDescription` przekazuje opis bieżących warunków pogodowych z odpowiedzi serwera (`data.description`, z bezpiecznym zasobem zapasowym), dzięki czemu czytnik ekranu (TalkBack) odczytuje treść ikony.
  * Ustawiono dedykowane zasoby wektorowe dla stanu pobierania (`ic_weather_placeholder.xml`) oraz błędu (`ic_weather_error.xml`).
  * Ikona renderowana jest w stałym kontenerze `72.dp` (obrazek `64.dp`, `ContentScale.Fit`) – rozmiar jest dopasowany do rozdzielczości ikon serwisu, a ekran nie podskakuje w chwili załadowania grafiki.

---

### Zadanie 5 – Zachowanie bez dostępu do sieci (`ConnectivityManager`)
* **Uprawnienie:** W `AndroidManifest.xml` dopisano `android.permission.ACCESS_NETWORK_STATE`.
* **Monitorowanie potwierdzonego dostępu (`NetworkMonitor.kt`):**
  * Strumień `observeIsOnline()` zbudowany jest za pomocą `callbackFlow` i `ConnectivityManager.registerDefaultNetworkCallback(...)`.
  * Sprawdzane są **obie cechy sieci**: `NET_CAPABILITY_INTERNET` oraz **`NET_CAPABILITY_VALIDATED`**, co odróżnia rzeczywisty dostęp do internetu od samego połączenia z siecią (np. Wi-Fi z captive portalem).
  * Każda zmiana stanu sieci logowana jest w Logcat (`NetworkMonitor`).
  * W bloku `awaitClose` następuje wyrejestrowanie oddzwonienia (`unregisterNetworkCallback`), co gwarantuje brak wpisów w dzienniku i wycieków po zamknięciu ekranu lub przejściu w tło.
* **Dostosowanie interfejsu do braku sieci:**

| Element aplikacji | Zachowanie bez dostępu do internetu |
| :--- | :--- |
| Przycisk wyszukiwania (`MainActivity`) | Nieaktywny (`enabled = false`) |
| Gest pociągnięcia w dół (`WeatherActivity`) | Bez skutku (nie wysyła zapytania HTTP, wskaźnik nie kręci się w nieskończoność) |
| Automatyczne odświeżanie co 5 minut | Wstrzymane |
| Dane już pobrane | Pozostają widoczne na ekranie |
| Informacja dla użytkownika | Czerwony pasek u góry ekranu (`OfflineBanner`) + informacja o wieku danych (np. *„Dane sprzed 12 minut”*) |
| Odzyskanie połączenia | Aplikacja reaguje automatycznie bez gestu użytkownika – pasek znika, przycisk się aktywuje, a ekran szczegółów wznawia odświeżanie |

---

### Zadanie 6 – Testy jednostkowe rozbioru odpowiedzi
* **Zapisana odpowiedź serwisu:** Prawdziwa struktura odpowiedzi OpenWeather (dla miasta *Tarnów*) zapisana jest w `app/src/test/resources/weather_response_tarnow.json`.
* **Lokalne testy jednostkowe (`app/src/test/java/com/example/lab7/WeatherResponseParsingTest.kt`):**
  * `parsesSavedOpenWeatherResponseCorrectly` – sprawdza bez sieci i bez emulatora rozbiór pliku z zasobów testowych przez `WeatherNetwork.json` oraz mapowanie wszystkich pól (`cityName`, `description`, `iconCode`, `iconUrl`, `temp`, `feelsLike`, `humidity`, `pressure`, `windSpeed`).
  * `ignoresUnknownFieldsAddedByApi` – sprawdza, że odpowiedź wzbogacona o dodatkowe, nieznane pola (zarówno na poziomie głównym, jak i zagnieżdżone) parsuje się poprawnie bez zmian w kodzie (`ignoreUnknownKeys = true`).
  * `throwsSerializationExceptionOnMalformedResponse` – weryfikuje zachowanie parsera dla odpowiedzi o niepoprawnym kształcie.
* **Uruchomienie testów (bez emulatora):**
  ```bash
  ./gradlew :app:testDebugUnitTest
  ```

---

## Realizacja wymagań – Konspekt 7 (podstawa projektu)

* **Komunikacja między ekranami:** Nazwa miasta wpisywana w `MainActivity` przekazywana jest jawnym `Intent` (`EXTRA_CITY`) do `WeatherActivity`, a ewentualny błąd początkowego pobrania wraca przez `RESULT_CANCELED` (`rememberLauncherForActivityResult`).
* **Bezpieczeństwo ruchu i klucza API:** Wszystkie zapytania kierowane są wyłącznie po `https://`, a klucz `OPENWEATHER_API_KEY` wczytywany jest z wykluczonego z Git pliku `local.properties` do `BuildConfig`.
* **Zapamiętanie ostatniego poprawnego miasta:** Zastosowano `SharedPreferences` (`apply()` w tle) z zapisem wyłącznie po udanym pobraniu pogody.

---

## Lista weryfikacyjna (Konspekt 8)

- [x] Zapytanie i rozbiór odpowiedzi realizowane przez Retrofit + `kotlinx.serialization`.
- [x] Porównanie ilości kodu względem konspektu 7 zawarte w sprawozdaniu (`README.md`).
- [x] Stan ekranu przeżywa obrót telefonu bez drugiego zapytania i bez utraty danych.
- [x] Gest pociągnięcia w dół odświeża dane.
- [x] Wskaźnik odświeżania znika również przy nieudanym odświeżeniu.
- [x] Nieudane odświeżenie nie kasuje danych już pokazanych na ekranie.
- [x] Automatyczne odświeżanie co 5 minut przy otwartej aplikacji (wstrzymywane w tle).
- [x] Ikona warunków pogodowych pobierana z sieci (Coil 3 z `coil-network-okhttp`), z opisem `contentDescription`, `placeholder`/`error` i stałym rozmiarem.
- [x] Brak potwierdzonego dostępu do internetu blokuje przycisk wyszukiwania i odświeżanie, wyświetla pasek informacyjny oraz wiek danych, a po odzyskaniu sieci interfejs reaguje samoczynnie.
- [x] Lokalne testy jednostkowe rozbioru odpowiedzi (w tym z nieznanymi polami) przechodzą bez sieci i bez emulatora.

---

## Konfiguracja i uruchomienie projektu

1. Sklonuj repozytorium i otwórz projekt w **Android Studio** (Android 17 / API 37).
2. W głównym katalogu projektu utwórz lub edytuj plik `local.properties` i dodaj swój klucz z serwisu OpenWeather:
   ```properties
   OPENWEATHER_API_KEY=twoj_klucz_api
   ```
3. Zsynchronizuj projekt z Gradle i uruchom aplikację na emulatorze lub fizycznym urządzeniu albo uruchom testy jednostkowe:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```
