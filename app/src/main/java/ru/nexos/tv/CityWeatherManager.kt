package ru.nexos.tv

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors

data class CityWeather(
    val city: String,
    val temperature: String,
    val description: String,
    val sunrise: String,
    val sunset: String,
    val weatherCode: Int,
    val localTime: String,
    val localDate: String
)

class CityWeatherManager(private val activity: Activity, private val onResult: (CityWeather) -> Unit, private val onError: (String) -> Unit = {}) {
    private val executor = Executors.newSingleThreadExecutor()
    private val locationManager = activity.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    fun refreshForCity(cityName: String) {
        val query = java.net.URLEncoder.encode(cityName.trim(), "UTF-8")
        executor.execute {
            try {
                val url = URL("https://geocoding-api.open-meteo.com/v1/search?name=$query&count=1&language=ru&format=json")
                val connection = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 8000
                    requestMethod = "GET"
                }
                val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                connection.disconnect()
                val results = json.optJSONArray("results")
                if (results == null || results.length() == 0) {
                    activity.runOnUiThread { onError("Город «$cityName» не найден. Проверьте написание.") }
                    return@execute
                }
                val place = results.getJSONObject(0)
                val lat = place.optDouble("latitude", Double.NaN)
                val lon = place.optDouble("longitude", Double.NaN)
                val resolvedName = place.optString("name", cityName)
                if (lat.isNaN() || lon.isNaN()) {
                    activity.runOnUiThread { onError("Не удалось определить координаты города «$cityName».") }
                    return@execute
                }
                val country = place.optString("country")
                val label = if (country.isNotBlank()) "$resolvedName, $country" else resolvedName
                load(lat, lon, label)
            } catch (_: Exception) {
                activity.runOnUiThread { onError("Не удалось загрузить погоду. Проверьте подключение к интернету.") }
            }
        }
    }

    fun refresh() {
        val hasPermission =
            activity.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            activity.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        executor.execute {
            try {
                if (!hasPermission) {
                    loadFromIp()
                    return@execute
                }
                var best: Location? = null
                for (provider in locationManager.getProviders(true)) {
                    val candidate = try { locationManager.getLastKnownLocation(provider) } catch (_: Exception) { null }
                    if (candidate != null && (best == null || candidate.time > best!!.time)) best = candidate
                }
                if (best != null && System.currentTimeMillis() - best!!.time < 24L * 60L * 60L * 1000L) {
                    val location = best!!
                    load(location.latitude, location.longitude, cityFromCoordinates(location))
                } else {
                    loadFromIp()
                }
            } catch (_: Exception) {
                try { loadFromIp() } catch (_: Exception) { }
            }
        }
    }

    private fun cityFromCoordinates(location: Location): String {
        return try {
            val geocoder = Geocoder(activity, Locale.getDefault())
            @Suppress("DEPRECATION")
            val address = geocoder.getFromLocation(location.latitude, location.longitude, 1)?.firstOrNull()
            address?.locality ?: address?.subAdminArea ?: address?.adminArea ?: "Ваш район"
        } catch (_: Exception) { "Ваш район" }
    }

    private fun loadFromIp() {
        val connection = (URL("https://ipapi.co/json/").openConnection() as HttpURLConnection).apply {
            connectTimeout = 7000
            readTimeout = 7000
            requestMethod = "GET"
        }
        val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        connection.disconnect()
        val lat = json.optDouble("latitude", Double.NaN)
        val lon = json.optDouble("longitude", Double.NaN)
        if (!lat.isNaN() && !lon.isNaN()) {
            val city = json.optString("city").ifBlank { json.optString("region").ifBlank { "Ваш регион" } }
            load(lat, lon, city)
        }
    }

    private fun load(latitude: Double, longitude: Double, city: String) {
        try {
            val endpoint = "https://api.open-meteo.com/v1/forecast?latitude=$latitude&longitude=$longitude&current=temperature_2m,weather_code&daily=sunrise,sunset&timezone=auto&forecast_days=1"
            val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10000
                readTimeout = 10000
                requestMethod = "GET"
            }
            val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            connection.disconnect()
            val current = json.getJSONObject("current")
            val daily = json.getJSONObject("daily")
            val code = current.optInt("weather_code", 0)
            val temp = current.optDouble("temperature_2m", 0.0).toInt()
            val sunrise = daily.getJSONArray("sunrise").optString(0).takeLast(5)
            val sunset = daily.getJSONArray("sunset").optString(0).takeLast(5)
            val localDateTime = current.optString("time")
            val localDate = if (localDateTime.length >= 16) localDateTime.substring(0, 10) else ""
            val localTime = if (localDateTime.length >= 16) localDateTime.substring(11, 16) else "--:--"
            activity.runOnUiThread {
                onResult(CityWeather(city, "$temp°C", description(code), sunrise, sunset, code, localTime, localDate))
            }
        } catch (_: Exception) { }
    }

    private fun description(code: Int): String = when (code) {
        0 -> "Ясно"
        1, 2 -> "Малооблачно"
        3 -> "Облачно"
        45, 48 -> "Туман"
        51, 53, 55, 56, 57 -> "Морось"
        61, 63, 65, 66, 67 -> "Дождь"
        71, 73, 75, 77, 85, 86 -> "Снег"
        80, 81, 82 -> "Ливень"
        95, 96, 99 -> "Гроза"
        else -> "Погода"
    }

    fun close() { executor.shutdownNow() }
}
