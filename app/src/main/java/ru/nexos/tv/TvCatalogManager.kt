package ru.nexos.tv

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

data class TvShow(
    val id: Int,
    val name: String,
    val genres: List<String>,
    val summary: String,
    val imageUrl: String,
    val rating: String
)

class TvCatalogManager {
    private val executor = Executors.newFixedThreadPool(3)
    private val imageCache = object : LinkedHashMap<String, Bitmap>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean = size > 40
    }

    fun load(onResult: (List<TvShow>) -> Unit) {
        executor.execute {
            try {
                val connection = (URL("https://api.tvmaze.com/shows?page=0").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 9000
                    readTimeout = 12000
                    requestMethod = "GET"
                }
                val array = JSONArray(connection.inputStream.bufferedReader().use { it.readText() })
                connection.disconnect()
                val shows = ArrayList<TvShow>()
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val image = item.optJSONObject("image")
                    val imageUrl = image?.optString("medium").orEmpty()
                    if (imageUrl.isBlank() || imageUrl == "null") continue
                    val genresArray = item.optJSONArray("genres") ?: JSONArray()
                    val genres = (0 until genresArray.length()).mapNotNull { genresArray.optString(it).takeIf { value -> value.isNotBlank() } }
                    if (genres.none { it.equals("Children", true) || it.equals("Family", true) || it.equals("Animation", true) }) continue
                    val summary = item.optString("summary").replace(Regex("<[^>]*>"), " ").replace("&amp;", "&").replace("&quot;", "\"").trim()
                    val rating = item.optJSONObject("rating")?.optDouble("average", 0.0) ?: 0.0
                    shows.add(TvShow(item.optInt("id"), item.optString("name", "Без названия"), genres, summary, imageUrl, if (rating > 0) String.format(java.util.Locale.US, "%.1f", rating) else "—"))
                }
                onResult(shows)
            } catch (_: Exception) {
                onResult(emptyList())
            }
        }
    }

    fun loadImage(url: String, onResult: (Bitmap?) -> Unit) {
        synchronized(imageCache) {
            val cached = imageCache[url]
            if (cached != null) {
                onResult(cached)
                return
            }
        }
        executor.execute {
            val bitmap = try {
                val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 7000
                    readTimeout = 9000
                }
                val result = connection.inputStream.use { BitmapFactory.decodeStream(it) }
                connection.disconnect()
                result
            } catch (_: Exception) { null }
            if (bitmap != null) synchronized(imageCache) { imageCache[url] = bitmap }
            onResult(bitmap)
        }
    }

    fun close() { executor.shutdownNow() }
}
