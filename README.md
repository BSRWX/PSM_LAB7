# Aplikacja Pogodowa – Protokół HTTP (Konspekty 7 i 8)

Aplikacja mobilna na system Android napisana w języku **Kotlin** z interfejsem **Jetpack Compose** (ciemny motyw Material 3 w odcieniach fioletu). Rozbudowuje bazową aplikację z konspektu 7 (komunikacja przez `https://`, klucz API w `local.properties`, zapis ostatniego poprawnego miasta w `SharedPreferences`) o deklaratywną warstwę sieciową (**Retrofit** + **kotlinx.serialization**), zarządzanie stanem w **ViewModel**, odświeżanie ręczne i automatyczne, ikony warunków pogodowych (**Coil 3**), monitorowanie stanu sieci (**ConnectivityManager**) oraz lokalne testy jednostkowe.

---

## Zrzuty ekranu

| Ekran główny (`MainActivity`) | Ekran szczegółów (`WeatherActivity`) |
| :---: | :---: |
| <img src="screeny/screen_1.png" alt="Ekran główny" width="300"/> | <img src="screeny/screen_2.png" alt="Ekran szczegółów pogody" width="300"/> |

---

## Realizacja wymagań – Konspekt 8

### 1. Warstwa sieciowa i serializacja (Retrofit + `kotlinx.serialization`)
* **Konfiguracja:** Interfejs `OpenWeatherApi` (`@GET("weather")` z parametrami `@Query`, adres bazowy `https://api.openweathermap.org/data/2.5/`) oraz modele `@Serializable` w `WeatherDto.kt` z mapowaniem `@SerialName("feels_like")` i włączonym `ignoreUnknownKeys = true`.
* **Obsługa błędów (`WeatherViewModel`):** Rozróżnianie kodów HTTP przez `HttpException.code()` (`404` – brak miasta, `401` – błędny klucz API), braku sieci przez `IOException` oraz błędów struktury przez `SerializationException`.

#### Porównanie ilości kodu (do sprawozdania)

| Element warstwy sieciowej i parsowania | Konspekt 7 (`HttpURLConnection` + `JSONObject`) | Konspekt 8 (`Retrofit` + `kotlinx.serialization`) | Różnica |
| :--- | :---: | :---: | :---: |
| Obsługa połączenia HTTP (URL, kodowanie, limity czasu, `responseCode`, strumienie) | **64 linie** (`fetchWeatherFromApi`) | **9 linii** (`OpenWeatherApi`) + **15 linii** (`WeatherNetwork`) + **6 linii** wywołania w `ViewModel` | **−34 linie** |
| Rozbiór JSON i mapowanie pól | **32 linie** (`parseWeatherJson`) | **25 linii** (`@Serializable` DTO) + **16 linii** (`toWeatherData` z ikoną) | **+9 linii** *(deklaracje + pole `icon`)* |
| **Łącznie** | **96 linii** *(80 niepustych)* | **71 linii** *(w tym 49 linii czystych deklaracji)* | **−25 linii ogółem** |

Zniknął imperatywny kod obsługi strumieni, kodowania URL i ręcznego przeszukiwania drzewa `JSONObject` – warstwa sieciowa jest bezpieczna typowo w czasie kompilacji i odporna na nowe pola w odpowiedzi API.

---

### 2. Zarządzanie stanem i odświeżanie (`ViewModel` + `StateFlow`)
* **Jeden obiekt stanu (`WeatherScreenState`):** Przechowuje dane pogody, flagi `isInitialLoading` / `isRefreshing`, komunikaty błędów, status `isOnline` oraz czas ostatniej aktualizacji; odbierany w Compose przez `collectAsStateWithLifecycle()`.
* **Odporność na obrót i brak wycieków:** `WeatherViewModel` oraz `MainViewModel` dziedziczą po `AndroidViewModel` (używają wyłącznie `applicationContext`). Obrót ekranu nie ponawia zapytania HTTP ani nie resetuje licznika odświeżania.
* **Odświeżanie ręczne i co 5 minut:**
  * Gest pociągnięcia w dół zrealizowano przez `PullToRefreshBox`; wskaźnik ładowania jest zawsze zdejmowany w bloku `finally`, a nieudane odświeżenie nie kasuje danych widocznych już na ekranie.
  * Automatyczne odświeżanie działa w pętli z `delay(300_000L)` w `viewModelScope` (zamiast `WorkManager`, który ma dolny próg 15 minut) i jest wstrzymywane w `onStop()` przy przejściu aplikacji w tło.

---

### 3. Ikona pogody (Coil 3)
* Pobierana przez `AsyncImage` (`coil-compose` + `coil-network-okhttp`) spod adresu `https://openweathermap.org/img/wn/{kod}@2x.png`.
* Wyposażona w opis warunków dla czytnika ekranu (`contentDescription`), zasoby wektorowe na czas ładowania i błędu (`ic_weather_placeholder`, `ic_weather_error`) oraz stały rozmiar (`72.dp` / `64.dp`), co zapobiega przeskakiwaniu interfejsu.

---

### 4. Zachowanie bez dostępu do internetu (`ConnectivityManager`)
`NetworkMonitor` obserwuje domyślną sieć za pomocą `callbackFlow` i `registerDefaultNetworkCallback`, weryfikując `NET_CAPABILITY_INTERNET` oraz **`NET_CAPABILITY_VALIDATED`**, a przy zakończeniu wyrejestrowuje callback w `awaitClose`.

| Element | Zachowanie offline |
| :--- | :--- |
| Przycisk wyszukiwania (`MainActivity`) | Nieaktywny (`enabled = false`) |
| Odświeżanie ręczne i co 5 minut (`WeatherActivity`) | Zablokowane / wstrzymane |
| Pobrane wcześniej dane | Pozostają widoczne z informacją o wieku danych (np. *„Dane sprzed 12 minut”*) |
| Powiadomienie i powrót sieci | Czerwony pasek u góry ekranu (`OfflineBanner`); po odzyskaniu sieci aplikacja reaguje automatycznie bez gestu użytkownika |

---

### 5. Testy jednostkowe
Lokalne testy w `app/src/test/java/com/example/lab7/WeatherResponseParsingTest.kt` działają bez sieci i emulatora na zapisanej odpowiedzi `weather_response_tarnow.json`:
* weryfikują poprawne mapowanie wszystkich pól odpowiedzi,
* sprawdzają ignorowanie dodatkowych, nieznanych pól (`ignoreUnknownKeys = true`),
* sprawdzają rzucanie `SerializationException` dla uszkodzonego JSON-a.

---

## Konfiguracja i uruchomienie

1. Otwórz projekt w **Android Studio** (Android 17 / API 37).
2. W głównym katalogu w pliku `local.properties` dopisz swój klucz OpenWeather:
   ```properties
   OPENWEATHER_API_KEY=twoj_klucz_api