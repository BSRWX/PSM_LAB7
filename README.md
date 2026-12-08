# Aplikacja Pogodowa – Protokół HTTP (Konspekt 7)

Aplikacja mobilna na system Android napisana w języku **Kotlin** z interfejsem **Jetpack Compose** (ciemny motyw Material 3 w odcieniach fioletu). Pobiera bieżące dane pogodowe z API **OpenWeather** dla miasta wpisanego przez użytkownika, obsługuje stany ładowania i błędów oraz zapamiętuje ostatnie poprawnie wyszukane miasto.

---

## Zrzuty ekranu

| Ekran główny (`MainActivity`) | Ekran szczegółów (`WeatherActivity`) |
| :---: | :---: |
| <img src="screeny/screen_1.png" alt="Ekran główny" width="300"/> | <img src="screeny/screen_2.png" alt="Ekran szczegółów pogody" width="300"/> |

---

## Realizacja wymagań laboratorium

### Zadanie 1 – Zapytanie HTTP GET
* **Komunikacja między ekranami:** Nazwa miasta wpisywana na pierwszym ekranie (`MainActivity`) jest przekazywana za pomocą jawnego `Intent` (`EXTRA_CITY`) do drugiego ekranu (`WeatherActivity`).
* **Uprawnienia i bezpieczeństwo ruchu:** W `AndroidManifest.xml` zadeklarowano uprawnienie `android.permission.INTERNET`. Wszystkie zapytania kierowane są wyłącznie po szyfrowanym protokole `https://` bez wyłączania systemowej blokady ruchu `cleartext`.
* **Kodowanie parametrów URL:** Nazwa miasta jest kodowana przy użyciu `URLEncoder.encode(city, "UTF-8")`, co zapewnia poprawne działanie dla nazw zawierających spacje i polskie znaki (np. *„Zielona Góra”*).
* **Ochrona klucza API:** Klucz API przechowywany jest lokalnie w pliku `local.properties` (wykluczonym z repozytorium przez `.gitignore`) i udostępniany w kodzie przez wygenerowaną klasę `BuildConfig`.
* **Wątek roboczy i limity czasu:** Połączenie realizowane jest za pomocą `HttpURLConnection` w korutynie na kontekście `Dispatchers.IO` (zarządzanym przez `ViewModel`) z ustawionymi limitami czasu (`connectTimeout` i `readTimeout` po 10 s).
* **Parsowanie JSON:** Surowa odpowiedź serwera jest analizowana za pomocą `org.json.JSONObject`, a na ekranie prezentowane są: nazwa miasta, opis pogody, temperatura aktualna, temperatura odczuwalna, wilgotność, ciśnienie atmosferyczne oraz prędkość wiatru.

### Zadanie 2 – Obsługa stanów i błędów
* **Modelowanie stanu (`sealed interface`):** Ekran szczegółów korzysta z typowanego stanu `WeatherUiState` (`Loading`, `Ready`, `Failed`), co wyklucza niespójne stany interfejsu. W trakcie pobierania danych wyświetlany jest wskaźnik postępu (`CircularProgressIndicator`).
* **Zwrot powodu błędu:** W przypadku niepowodzenia `WeatherActivity` kończy działanie z wynikiem `RESULT_CANCELED` i przekazuje komunikat błędu do `MainActivity` (`rememberLauncherForActivityResult`), gdzie zostaje on wyświetlony bezpośrednio pod polem tekstowym.
* **Rozróżnienie przypadków błędów:**
  * `HTTP 404` – komunikat o nieznalezieniu miasta i prośba o sprawdzenie pisowni.
  * `IOException` / timeout – osobny komunikat o braku połączenia z siecią lub przekroczeniu czasu oczekiwania.
  * `HTTP 401` / brak klucza w `BuildConfig` – komunikat diagnostyczny o nieprawidłowej konfiguracji klucza API.
  * `JSONException` / inne kody – ogólny komunikat o nieoczekiwanej odpowiedzi serwera bez zamykania aplikacji.
* **Walidacja i odporność UI:** Przycisk jest nieaktywny dla pustego pola oraz w trakcie nawigacji (ochrona przed podwójnym kliknięciem), a użycie `ViewModel` zapobiega ponawianiu zapytań przy obrocie ekranu.

### Zadanie 3 – Zapamiętanie ostatniego poprawnego miasta
* Zastosowano mechanizm `SharedPreferences` (`apply()` w tle).
* Zapis nazwy miasta następuje **wyłącznie po otrzymaniu poprawnej odpowiedzi `HTTP 200`**, dzięki czemu błędnie wpisane nazwy nie nadpisują ostatniego poprawnego wyniku.
* Przy ponownym uruchomieniu aplikacji pole tekstowe na ekranie głównym jest automatycznie wypełniane ostatnim poprawnym miastem.

---

## Konfiguracja i uruchomienie projektu

1. Sklonuj repozytorium i otwórz projekt w **Android Studio** (Android 17 / API 37).
2. W głównym katalogu projektu utwórz lub edytuj plik `local.properties` i dodaj swój klucz z serwisu OpenWeather:
   ```properties
   OPENWEATHER_API_KEY=twoj_klucz_api