package it.mauronofrio.modwatch.weather

import it.mauronofrio.modwatch.tr
import it.mauronofrio.modwatch.R
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.Manifest
import it.mauronofrio.modwatch.App
import it.mauronofrio.modwatch.AppSettings
import it.mauronofrio.modwatch.core.Day
import it.mauronofrio.modwatch.core.Weather
import it.mauronofrio.modwatch.core.gb
import it.mauronofrio.modwatch.core.placeLanguage
import it.mauronofrio.modwatch.core.weatherMessage
import it.mauronofrio.modwatch.link.WatchHub
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Meteo da Open-Meteo (gratuito, senza account) verso gli orologi: ogni 30 minuti e quando un orologio
 * lo chiede. Il luogo è una città scelta o l'ultima posizione del telefono (presa con l'app aperta).
 */
object WeatherService {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private const val EVERY = 30 * 60_000L

    /** L'ultimo meteo, per la schermata Impostazioni. */
    data class Last(val weather: Weather, val at: Long)
    private val _last = MutableStateFlow<Last?>(null)
    val last: StateFlow<Last?> = _last

    fun start(ctx: Context) {
        if (job?.isActive == true) return
        val app = ctx.applicationContext
        job = scope.launch { while (isActive) { runCatching { update(app) }; delay(EVERY) } }
    }

    fun stop() { job?.cancel(); job = null }

    /** Un orologio chiede il meteo: subito quello che c'è, poi uno nuovo se è vecchio. */
    fun sendTo(ctx: Context, address: String) {
        val app = ctx.applicationContext
        AppSettings.weatherMessage(app)?.let { WatchHub.sendTo(address, it) }
        scope.launch { if (System.currentTimeMillis() - (_last.value?.at ?: 0) > EVERY) runCatching { update(app) } }
    }

    /** Scarica e manda a tutti gli orologi. */
    suspend fun update(ctx: Context): Weather? {
        if (!AppSettings.weather(ctx)) return null
        val place = AppSettings.weatherPlace(ctx) ?: return null
        val w = fetch(place.lat, place.lon, place.name)
        val js = gb(weatherMessage(w))
        AppSettings.setWeatherMessage(ctx, js)
        _last.value = Last(w, System.currentTimeMillis())
        WatchHub.send(js)
        return w
    }

    private fun fetch(lat: Double, lon: Double, name: String?): Weather {
        val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
            "&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m" +
            "&daily=temperature_2m_max,temperature_2m_min,weather_code,precipitation_probability_max" +
            "&timezone=auto&forecast_days=7"
        val j = JSONObject(get(url))
        val c = j.getJSONObject("current")
        val d = j.getJSONObject("daily")
        val hi = d.getJSONArray("temperature_2m_max"); val lo = d.getJSONArray("temperature_2m_min")
        val code = d.getJSONArray("weather_code"); val rain = d.getJSONArray("precipitation_probability_max")
        // Il giorno 0 è oggi (massima e minima di adesso); le previsioni per l'orologio partono da domani
        val days = (1 until hi.length()).map { i -> Day(hi.getDouble(i), lo.getDouble(i), code.getInt(i), rain.optInt(i, 0)) }
        return Weather(c.getDouble("temperature_2m"), hi.getDouble(0), lo.getDouble(0), c.getInt("relative_humidity_2m"),
            c.getInt("weather_code"), c.getDouble("wind_speed_10m"), name, days)
    }

    private fun language() = placeLanguage(App.ctx.resources.configuration.locales[0].language)

    /** Città trovate per nome (Open-Meteo geocoding). */
    data class Place(val name: String, val detail: String, val lat: Double, val lon: Double)

    suspend fun search(query: String): List<Place> = withContext(Dispatchers.IO) {
        val url = "https://geocoding-api.open-meteo.com/v1/search?count=5&language=${language()}&format=json&name=" + URLEncoder.encode(query, "UTF-8")
        val r = JSONObject(get(url)).optJSONArray("results") ?: return@withContext emptyList()
        (0 until r.length()).map { i ->
            val o = r.getJSONObject(i)
            Place(o.getString("name"), listOf(o.optString("admin1"), o.optString("country")).filter { it.isNotBlank() }.joinToString(", "),
                o.getDouble("latitude"), o.getDouble("longitude"))
        }
    }

    /** La posizione del telefono (approssimata) e il nome del luogo; null senza permesso o senza posizione. */
    @SuppressLint("MissingPermission")
    suspend fun locate(ctx: Context): Place? {
        if (ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) return null
        val lm = ctx.getSystemService(LocationManager::class.java)
        val provider = if (lm.isProviderEnabled(LocationManager.FUSED_PROVIDER)) LocationManager.FUSED_PROVIDER else LocationManager.NETWORK_PROVIDER
        val loc = suspendCancellableCoroutine { k ->
            val cancel = CancellationSignal()
            k.invokeOnCancellation { cancel.cancel() }
            runCatching { lm.getCurrentLocation(provider, cancel, ctx.mainExecutor) { k.resume(it) } }.onFailure { k.resume(null) }
        } ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) ?: return null
        val name = withContext(Dispatchers.IO) {
            runCatching {
                @Suppress("DEPRECATION")
                Geocoder(ctx, Locale.forLanguageTag(language())).getFromLocation(loc.latitude, loc.longitude, 1)?.firstOrNull()?.locality
            }.getOrNull()
        }
        return Place(name ?: tr(R.string.current_location), "", loc.latitude, loc.longitude)
    }

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000; c.readTimeout = 20_000
        try {
            check(c.responseCode == 200) { tr(R.string.openmeteo_replied, c.responseCode) }
            return c.inputStream.bufferedReader().readText()
        } finally { c.disconnect() }
    }
}
