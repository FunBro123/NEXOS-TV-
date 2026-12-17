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

data class CityWeather(val city: String, val temperature: String, val description: String, val sunrise: String, val sunset: String, val weatherCode: Int)

class CityWeatherManager(private val activity: Activity, private val onResult: (CityWeather) -> Unit) {
    private val executor = Executors.newSingleThreadExecutor()
    private val locationManager = activity.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    fun refresh() {
        if (activity.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            activity.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return
        executor.execute {
            try {
                var best: Location? = null
                for (provider in locationManager.getProviders(true)) {
                    val candidate = try { locationManager.getLastKnownLocation(provider) } catch (_: Exception) { null }
                    if (candidate != null && (best == null || candidate.time > best!!.time)) best = candidate
                }
                best?.let { load(it) }
            } catch (_: Exception) { }
        }
    }

    private fun load(location: Location) {
        try {
            val city = try {
                val geocoder = Geocoder(activity, Locale.getDefault())
                @Suppress("DEPRECATION")
                val address = geocoder.getFromLocation(location.latitude, location.longitude, 1)?.firstOrNull()
                address?.locality ?: address?.subAdminArea ?: address?.adminArea ?: "Ваш район"
            } catch (_: Exception) { "Ваш район" }
            val endpoint = "https://api.open-meteo.com/v1/forecast?latitude=\${location.latitude}&longitude=\${location.longitude}&current=temperature_2m,weather_code&daily=sunrise,sunset&timezone=auto&forecast_days=1"
            val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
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
            activity.runOnUiThread { onResult(CityWeather(city, "$temp°C", description(code), sunrise, sunset, code)) }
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
