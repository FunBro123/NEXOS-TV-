package ru.nexos.tv

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.ComponentName
import android.os.Build
import android.content.pm.ResolveInfo
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.GridLayout
import android.widget.ImageView
import android.graphics.Bitmap
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("nexos_tv", MODE_PRIVATE) }
    private lateinit var root: LinearLayout
    private lateinit var body: LinearLayout
    private lateinit var clock: TextView
    private lateinit var date: TextView
    private lateinit var cityWeather: TextView
    private var weatherManager: CityWeatherManager? = null
    private var latestWeather: CityWeather? = null
    private val catalogManager by lazy { TvCatalogManager() }
    private var catalogLoaded = false
    private var catalogShows: List<TvMovie> = emptyList()
    private var catalogRows: LinearLayout? = null
    private lateinit var nav: LinearLayout
    private var section = "Главная"
    private var themeIndex = 0
    private val recentKey = "recent_apps"

    private val themes = listOf(
        Theme("Полночь", 0xFF080F20.toInt(), 0xFF172B49.toInt(), 0xFF8FC5FF.toInt()),
        Theme("Океан", 0xFF061B28.toInt(), 0xFF0D4052.toInt(), 0xFF7BE0E8.toInt()),
        Theme("Фиолетовый", 0xFF160F2C.toInt(), 0xFF342052.toInt(), 0xFFC5A6FF.toInt())
    )
    private val theme: Theme get() = themes[themeIndex]

    private val ticker = object : Runnable {
        override fun run() {
            if (!isFinishing) {
                clock.text = latestWeather?.localTime ?: SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                date.text = latestWeather?.localDate ?: SimpleDateFormat("EEEE, d MMMM", Locale("ru")).format(Date())
                updateCityBackdrop()
                handler.postDelayed(this, 30_000L)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        themeIndex = prefs.getInt("theme", 0).coerceIn(themes.indices)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN
            or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)
        buildShell()
        showSection()
        if (!prefs.getBoolean("first_run_completed", false)) handler.postDelayed({ showFavoriteAppSetup() }, 500)
        handler.post(ticker)
        weatherManager = CityWeatherManager(this, { result ->
            latestWeather = result
            cityWeather.text = "⌖ ${result.city} • ${result.temperature} • ${result.description} • ☀ ${result.sunrise} ☾ ${result.sunset}"
            clock.text = result.localTime
            date.text = result.localDate
            updateCityBackdrop()
        }, { error ->
            cityWeather.text = error
        })
        val savedCity = prefs.getString("weather_city", "").orEmpty()
        val hasLocation = checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED ||
            checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (savedCity.isNotBlank()) weatherManager?.refreshForCity(savedCity)
        else if (hasLocation) weatherManager?.refresh()
        else requestPermissions(arrayOf(android.Manifest.permission.ACCESS_COARSE_LOCATION, android.Manifest.permission.ACCESS_FINE_LOCATION), 410)
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        weatherManager?.close()
        catalogManager.close()
        super.onDestroy()
    }

    private fun buildShell() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(48), dp(26), dp(48), dp(24))
            background = pageBackground()
        }
        setContentView(root)

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val brandBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        brandBox.addView(TextView(this).apply {
            text = "⌕  Поиск"
            textSize = 22f
            letterSpacing = 0.20f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
        })
        brandBox.isFocusable = true
        brandBox.setOnClickListener { showSearchDialog() }
        brandBox.setOnFocusChangeListener { v, focused -> v.alpha = if (focused) 0.78f else 1f }
        brandBox.addView(TextView(this).apply {
            text = "NEXOS TV"
            textSize = 9f
            letterSpacing = 0.19f
            setTextColor(0xFF9FB5D2.toInt())
        })
        header.addView(brandBox, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        cityWeather = TextView(this).apply { text = "Определяем город и погоду…"; textSize = 11f; setTextColor(0xFFD8E8F8.toInt()); gravity = Gravity.END; maxLines = 1 }
        header.addView(cityWeather, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f))

        val timePanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
        }
        clock = TextView(this).apply {
            text = "--:--"
            textSize = 34f
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            setTextColor(Color.WHITE)
            gravity = Gravity.END
        }
        date = TextView(this).apply {
            textSize = 12f
            setTextColor(0xFFB9C9DF.toInt())
            gravity = Gravity.END
        }
        timePanel.addView(clock)
        timePanel.addView(date)
        header.addView(timePanel)
        root.addView(header)

        nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(22), 0, dp(20))
        }
        listOf("Главная", "Фильмы", "Приложения", "Игры", "Настройки").forEach { label ->
            nav.addView(navButton(label), LinearLayout.LayoutParams(dp(154), dp(50)).apply {
                rightMargin = dp(12)
            })
        }
        root.addView(nav)

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(18))
        }
        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))
    }

    private fun navButton(label: String): TextView = TextView(this).apply {
        text = label
        textSize = 14f
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        isFocusable = true
        isFocusableInTouchMode = true
        elevation = dp(1).toFloat()
        background = glass(section == label)
        setOnClickListener { section = label; showSection() }
        setOnFocusChangeListener { v, focused -> v.background = glass(focused || section == label); if (focused && section != label) { section = label; showSection() } }
    }

    private fun showSection() {
        body.removeAllViews()
        nav.children().forEachIndexed { index, view ->
            val label = listOf("Главная", "Фильмы", "Приложения", "Игры", "Настройки")[index]
            view.background = glass(section == label || view.hasFocus())
        }
        when (section) {
            "Фильмы" -> showMovies()
            "Приложения" -> showApplications(false)
            "Игры" -> showApplications(true)
            "Настройки" -> showSettings()
            else -> showHome()
        }
    }

    private fun showHome() {
        val all = installedApps()
        val saved = prefs.getStringSet("favorites", emptySet()) ?: emptySet()
        val recentPackages = prefs.getString(recentKey, "")?.split("|")?.filter { it.isNotBlank() } ?: emptyList()
        val recent = recentPackages.mapNotNull { pkg -> all.firstOrNull { it.activityInfo.packageName == pkg } }.reversed()
        val favorites = all.filter { saved.contains(it.activityInfo.packageName) }
        val games = all.filter { info ->
            val label = info.loadLabel(packageManager).toString().lowercase(Locale.ROOT)
            val pkg = info.activityInfo.packageName.lowercase(Locale.ROOT)
            val gameCategory = Build.VERSION.SDK_INT >= 26 && info.activityInfo.applicationInfo.category == android.content.pm.ApplicationInfo.CATEGORY_GAME
            gameCategory || label.contains("game") || label.contains("игр") || pkg.contains("game")
        }

        addSectionTitle("Любимые приложения", "Быстрый запуск сервисов на телевизоре")
        if (favorites.isNotEmpty()) addAppRow(favorites) else if (all.isNotEmpty()) addAppRow(all.take(8))
        addServiceShelf("Музыка и видеосервисы")
        if (recent.isNotEmpty()) {
            addSectionTitle("Недавно открывали", "Продолжить с того места, где остановились")
            addAppRow(recent)
        }
        addSectionTitle("Избранное", "Ваши фильмы и мультфильмы")
        catalogRows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(catalogRows, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        if (catalogLoaded) renderCatalogRows() else {
            addCatalogStatus("Загружаем семейную подборку…")
            catalogManager.load { shows ->
                runOnUiThread {
                    catalogLoaded = true
                    catalogShows = shows
                    if (section == "Главная") renderCatalogRows()
                }
            }
        }
        if (games.isNotEmpty()) {
            addSectionTitle("Игры", "Игры, установленные на телевизоре")
            addAppRow(games.take(14))
        }
        addSectionTitle("Все приложения", "Полная библиотека установленных сервисов")
        if (all.isNotEmpty()) addAppRow(all.take(20))
        else addInfoCard("Приложения не найдены", "Установленные приложения появятся здесь.")
    }

    private fun addServiceShelf(title: String) {
        addSectionTitle(title, "Открывайте установленные приложения или переходите на сайты сервисов")
        val services = listOf(
            arrayOf("КИНОПОИСК", "Фильмы и сериалы", "К", "com.kinopoisk", "https://www.kinopoisk.ru/"),
            arrayOf("VK ВИДЕО", "Видео и трансляции", "VK", "ru.vk.vkvideo", "https://vkvideo.ru/"),
            arrayOf("ИВИ", "Фильмы и мультфильмы", "И", "ru.ivi.client", "https://www.ivi.ru/"),
            arrayOf("RUTUBE", "Видео на русском", "R", "ru.rutube.app", "https://rutube.ru/"),
            arrayOf("ЯНДЕКС МУЗЫКА", "Музыка и подкасты", "Я", "ru.yandex.music", "https://music.yandex.ru/"),
            arrayOf("ЗВУК", "Музыка и аудио", "З", "com.zvooq.openplay", "https://zvuk.com/")
        )
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        services.forEach { item ->
            val tile = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(12), dp(12), dp(10))
                background = glass(false)
                isFocusable = true
                isFocusableInTouchMode = true
                setOnClickListener { openService(item[3], item[4], item[0]) }
                setOnFocusChangeListener { v, focused ->
                    v.background = glass(focused)
                    v.animate().scaleX(if (focused) 1.04f else 1f).scaleY(if (focused) 1.04f else 1f).setDuration(120).start()
                }
            }
            tile.addView(TextView(this).apply {
                text = item[2]
                textSize = 25f
                gravity = Gravity.CENTER
                typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
                setTextColor(theme.accent)
            }, LinearLayout.LayoutParams(dp(54), dp(48)))
            tile.addView(TextView(this).apply {
                text = item[0]
                textSize = 10f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
            })
            tile.addView(TextView(this).apply {
                text = item[1]
                textSize = 9f
                gravity = Gravity.CENTER
                setTextColor(0xFFB9C9DF.toInt())
                maxLines = 1
            })
            row.addView(tile, LinearLayout.LayoutParams(dp(154), dp(104)).apply { rightMargin = dp(10) })
        }
        val horizontal = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(row)
        }
        body.addView(horizontal, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(116)).apply { bottomMargin = dp(12) })
    }

    private fun openService(packageName: String, url: String, title: String) {
        val launch = packageManager.getLaunchIntentForPackage(packageName)
        try {
            if (launch != null) startActivity(launch)
            else startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)))
        } catch (_: Exception) {
            showMessage("Сервис недоступен", "$title не установлен, а открыть его сайт на этом телевизоре не удалось.")
        }
    }

    private fun showMovies() {
        addSectionTitle("Фильмы", "Детские и семейные фильмы на русском языке")
        catalogRows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(catalogRows)
        if (catalogLoaded) renderCatalogRows() else {
            addCatalogStatus("Обновляем каталог…")
            catalogManager.load { shows ->
                runOnUiThread {
                    catalogLoaded = true
                    catalogShows = shows
                    if (section == "Фильмы") renderCatalogRows()
                }
            }
        }
    }

    private fun showSearchDialog() {
        val field = android.widget.EditText(this).apply {
            hint = "Фильм или приложение"
            setSingleLine(true)
        }
        AlertDialog.Builder(this)
            .setTitle("Поиск в NEXOS TV")
            .setView(field)
            .setPositiveButton("Найти") { _, _ ->
                val query = field.text.toString().trim()
                if (query.isBlank()) return@setPositiveButton
                val apps = installedApps().filter {
                    it.loadLabel(packageManager).toString().contains(query, ignoreCase = true)
                }
                val movies = catalogShows.filter { it.name.contains(query, ignoreCase = true) }
                val labels = apps.map { "Приложение • ${it.loadLabel(packageManager)}" } +
                    movies.map { "Фильм • ${it.name}" }
                if (labels.isEmpty()) {
                    showMessage("Ничего не найдено", "Попробуйте изменить поисковый запрос.")
                } else {
                    AlertDialog.Builder(this)
                        .setTitle("Результаты поиска")
                        .setItems(labels.toTypedArray()) { _, index ->
                            if (index < apps.size) {
                                val info = apps[index]
                                try { startActivity(packageManager.getLaunchIntentForPackage(info.activityInfo.packageName)) }
                                catch (_: Exception) { showMessage("Ошибка", "Не удалось открыть приложение.") }
                            } else showMovieDetails(movies[index - apps.size])
                        }
                        .setNegativeButton("Закрыть", null)
                        .show()
                }
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun showFavoriteAppSetup() {
        val apps = installedApps()
        if (apps.isEmpty()) {
            prefs.edit().putBoolean("first_run_completed", true).apply()
            return
        }
        val labels = apps.map { it.loadLabel(packageManager).toString() }.toTypedArray()
        val selected = BooleanArray(apps.size)
        AlertDialog.Builder(this)
            .setTitle("Выберите любимые приложения")
            .setMessage("Отметьте приложения, которые хотите видеть на главном экране.")
            .setMultiChoiceItems(labels, selected) { _, which, checked -> selected[which] = checked }
            .setPositiveButton("Готово") { _, _ ->
                val favorites = apps.indices.filter { selected[it] }
                    .map { apps[it].activityInfo.packageName }.toSet()
                prefs.edit().putStringSet("favorites", favorites)
                    .putBoolean("first_run_completed", true).apply()
                showSection()
            }
            .setCancelable(false)
            .show()
    }

    private fun addCatalogStatus(message: String) {
        val target = catalogRows ?: return
        target.removeAllViews()
        target.addView(TextView(this).apply {
            text = message
            textSize = 13f
            setTextColor(0xFFB9C9DF.toInt())
            setPadding(dp(4), dp(12), dp(4), dp(18))
        })
    }

    private fun renderCatalogRows() {
        val target = catalogRows ?: return
        target.removeAllViews()
        if (catalogShows.isEmpty()) {
            addCatalogStatus("Подборка пока недоступна.")
            return
        }

        val categories = listOf(
            "Семейные фильмы",
            "Приключения",
            "Мультфильмы",
            "Сказки и фэнтези"
        )
        categories.forEach { category ->
            val items = catalogShows.filter { it.category == category }
            if (items.isNotEmpty()) addPosterShelf(target, category, items)
        }
        target.addView(TextView(this).apply {
            text = "Редакционная семейная подборка. Это карточки каталога NEXOS TV, а не официальные постеры. Доступность проверяйте в выбранном сервисе."
            textSize = 10f
            setTextColor(0xFF9FB5D2.toInt())
            setPadding(dp(4), dp(12), dp(4), dp(8))
        })
    }

    private fun addPosterShelf(target: LinearLayout, title: String, movies: List<TvMovie>) {
        target.addView(TextView(this).apply {
            text = title
            textSize = 18f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(Color.WHITE)
            setPadding(0, dp(12), 0, dp(8))
        })
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        movies.forEach { movie ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = glass(false)
                setPadding(dp(5), dp(5), dp(5), dp(7))
                isFocusable = true
                isFocusableInTouchMode = true
                setOnFocusChangeListener { v, focused ->
                    v.background = glass(focused)
                    v.animate().scaleX(if (focused) 1.04f else 1f)
                        .scaleY(if (focused) 1.04f else 1f).setDuration(120).start()
                }
                setOnClickListener { showMovieDetails(movie) }
            }
            val poster = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(8), dp(8), dp(8))
                background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    intArrayOf(0xFF355C7D.toInt(), 0xFF243B55.toInt(), 0xFF152438.toInt())
                ).apply {
                    cornerRadius = dp(10).toFloat()
                    setStroke(dp(1), 0x66D7EEFF)
                }
                addView(TextView(this@MainActivity).apply {
                    text = movie.age
                    textSize = 10f
                    setTextColor(0xFFE4F2FF.toInt())
                    gravity = Gravity.CENTER
                })
                addView(TextView(this@MainActivity).apply {
                    text = movie.name
                    textSize = 13f
                    typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                    maxLines = 4
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    setPadding(0, dp(8), 0, dp(4))
                })
                addView(TextView(this@MainActivity).apply {
                    text = movie.genre
                    textSize = 9f
                    setTextColor(0xFFD8E8F8.toInt())
                    gravity = Gravity.CENTER
                })
            }
            card.addView(poster, LinearLayout.LayoutParams(dp(132), dp(148)))
            card.addView(TextView(this).apply {
                text = movie.name
                textSize = 11f
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(Color.WHITE)
                setPadding(dp(3), dp(6), dp(3), 0)
            }, LinearLayout.LayoutParams(dp(132), dp(34)))
            row.addView(card, LinearLayout.LayoutParams(dp(142), dp(194)).apply {
                rightMargin = dp(10)
            })
        }
        val horizontal = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(row)
        }
        target.addView(horizontal, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(198)
        ))
    }

    private fun showMovieDetails(movie: TvMovie) {
        AlertDialog.Builder(this)
            .setTitle(movie.name)
            .setMessage("${movie.age} • ${movie.genre}\n${movie.description}\n\nДоступность фильма зависит от региона и подписки. NEXOS TV не может подтвердить наличие фильма в каталоге сервиса без официального API.")
            .setPositiveButton("Перейти к просмотру") { _, _ ->
                AlertDialog.Builder(this)
                    .setTitle("Где искать фильм?")
                    .setItems(arrayOf("PREMIER", "Кинопоиск")) { _, which ->
                        val url = if (which == 0) {
                            "https://premier.one/collections/kino-dlja-detej"
                        } else {
                            "https://www.kinopoisk.ru/index.php?kp_query=" + android.net.Uri.encode(movie.name)
                        }
                        try {
                            startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)))
                        } catch (_: Exception) {
                            showMessage("Не удалось открыть сервис", "На телевизоре не найдено приложение или браузер для этой ссылки.")
                        }
                    }
                    .setNegativeButton("Отмена", null)
                    .show()
            }
            .setNegativeButton("Закрыть", null)
            .show()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 410 && grantResults.any { it == android.content.pm.PackageManager.PERMISSION_GRANTED }) {
            weatherManager?.refresh()
        } else if (requestCode == 410) {
            cityWeather.text = "Геолокация отключена — можно включить доступ в настройках Android"
        }
    }

    private fun updateCityBackdrop() {
        val data = latestWeather
        val time = data?.localTime
        val current = if (time != null && time.length >= 5) (time.substring(0, 2).toIntOrNull() ?: 12) * 60 + (time.substring(3, 5).toIntOrNull() ?: 0) else { val now = java.util.Calendar.getInstance(); now.get(java.util.Calendar.HOUR_OF_DAY) * 60 + now.get(java.util.Calendar.MINUTE) }
        fun toMinutes(value: String?): Int? {
            if (value == null || value.length < 5) return null
            val h = value.substring(0, 2).toIntOrNull() ?: return null
            val m = value.substring(3, 5).toIntOrNull() ?: return null
            return h * 60 + m
        }
        val sunrise = toMinutes(data?.sunrise)
        val sunset = toMinutes(data?.sunset)
        val phase = when {
            sunrise != null && current in (sunrise - 50)..(sunrise + 40) -> "Рассвет"
            sunset != null && current in (sunset - 50)..(sunset + 40) -> "Закат"
            current >= (sunset ?: 19 * 60) || current < (sunrise ?: 6 * 60) -> "Ночь"
            else -> "День"
        }
        root.background = if (themeIndex == 0) CityBackdropDrawable(phase, (data?.weatherCode ?: 0) >= 2) else pageBackground()
    }

    private fun addAppRow(apps: List<ResolveInfo>) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        apps.forEach { info ->
            val tile = appTile(info)
            row.addView(tile, LinearLayout.LayoutParams(dp(138), dp(108)).apply {
                rightMargin = dp(12)
                bottomMargin = dp(8)
            })
        }
        val horizontal = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            clipToPadding = false
            addView(row)
        }
        body.addView(horizontal, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(122)
        ).apply { bottomMargin = dp(16) })
    }

    private fun showApplications(gamesOnly: Boolean) {
        val allApps = installedApps()
        val apps = allApps.filter { info ->
            if (!gamesOnly) true else {
                val n = info.loadLabel(packageManager).toString().lowercase(Locale.ROOT)
                val p = info.activityInfo.packageName.lowercase(Locale.ROOT)
                val systemGameCategory = Build.VERSION.SDK_INT >= 26 &&
                    info.activityInfo.applicationInfo.category == android.content.pm.ApplicationInfo.CATEGORY_GAME
                systemGameCategory || n.contains("game") || n.contains("игр") || p.contains("game")
            }
        }

        val banner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(26), dp(20), dp(26), dp(20))
            background = heroBackground()
        }
        banner.addView(TextView(this).apply {
            text = if (gamesOnly) "ИГРОВАЯ БИБЛИОТЕКА" else "ВАША БИБЛИОТЕКА"
            textSize = 10f
            letterSpacing = 0.20f
            setTextColor(theme.accent)
        })
        banner.addView(TextView(this).apply {
            text = if (gamesOnly) "Игры" else "Все приложения"
            textSize = 29f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, dp(5), 0, dp(3))
        })
        banner.addView(TextView(this).apply {
            text = if (gamesOnly) "${apps.size} игр доступно на телевизоре" else "${apps.size} приложений установлено"
            textSize = 13f
            setTextColor(0xFFD0DCEC.toInt())
        })
        body.addView(banner, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(126)
        ).apply { bottomMargin = dp(20) })

        if (apps.isEmpty()) {
            addInfoCard(
                if (gamesOnly) "Игры не найдены" else "Нет доступных приложений",
                "Приложения с ярлыками Android TV появятся здесь автоматически."
            )
            return
        }

        val favorites = prefs.getStringSet("favorites", emptySet()) ?: emptySet()
        val favoriteApps = apps.filter { favorites.contains(it.activityInfo.packageName) }
        if (!gamesOnly && favoriteApps.isNotEmpty()) {
            addSectionTitle("Избранное", "Ваши быстрые запуски")
            addAppGrid(favoriteApps)
        }
        addSectionTitle(if (gamesOnly) "Все игры" else "Установленные приложения",
            "Выберите карточку и нажмите OK для запуска · удерживайте OK для избранного")
        addAppGrid(apps)
    }

    private fun chooseWeatherCity() {
        val field = android.widget.EditText(this).apply {
            hint = "Например, Москва"
            setSingleLine(true)
            setText(prefs.getString("weather_city", ""))
        }
        AlertDialog.Builder(this)
            .setTitle("Город для погоды и времени")
            .setMessage("Укажите город вручную, если геолокация определяет его неправильно. Оставьте поле пустым, чтобы снова использовать автоматическое определение.")
            .setView(field)
            .setPositiveButton("Применить") { _, _ ->
                val city = field.text.toString().trim()
                prefs.edit().putString("weather_city", city).apply()
                if (city.isBlank()) {
                    cityWeather.text = "Определяем город по геолокации…"
                    weatherManager?.refresh()
                } else {
                    cityWeather.text = "Ищем город «$city»…"
                    weatherManager?.refreshForCity(city)
                }
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun showSettings() {
        addSectionTitle("Настройки NEXOS TV", "Лёгкая тема без постоянного размытия — для меньшей нагрузки на телевизор")
        val grid = newGrid()
        themes.forEachIndexed { index, item ->
            addActionTile(grid, item.name, if (themeIndex == index) "✓" else "◈",
                if (themeIndex == index) "Текущая тема" else "Применить тему") {
                themeIndex = index
                prefs.edit().putInt("theme", index).apply()
                root.background = pageBackground()
                showSection()
            }
        }
        addActionTile(grid, "Настройки Android", "⚙", "Открыть системные настройки") { openSystemSettings() }
        addActionTile(grid, "Быстрые настройки", "☷", "Сеть и системные панели") { openQuickSettings() }
        addActionTile(grid, "Экран и изображение", "▣", "Настройки экрана телевизора") { openDisplaySettings() }
        addActionTile(grid, "Сеть", "⌁", "Настройки Wi-Fi и подключения") { openNetworkSettings() }
        addActionTile(grid, "Город и погода", "☀", "Указать город вручную или вернуть автоопределение") { chooseWeatherCity() }
        addActionTile(grid, "Домашний экран", "⌂", "Открыть выбор приложения Home") { openHomeSettings() }
        addActionTile(grid, "Назад к Android TV Home", "⌂", "Открыть системный экран Android TV") { returnToTvHome() }
        addActionTile(grid, "О NEXOS TV", "ⓘ", "Информация о приложении") {
            AlertDialog.Builder(this)
                .setTitle("NEXOS TV")
                .setMessage("Лёгкая домашняя оболочка для Android TV. Не заменяет Android и не изменяет системные разделы. Версия 1.8.0.")
                .setPositiveButton("Закрыть", null)
                .show()
        }
        body.addView(grid)
        addInfoCard("Безопасность", "NEXOS TV работает как обычное приложение. Штатная система телевизора остаётся на месте.")
    }

    private fun installedApps(): List<ResolveInfo> {
        val standard = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val leanback = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
        val found = (packageManager.queryIntentActivities(standard, 0) +
            packageManager.queryIntentActivities(leanback, 0))
        return found
            .filter { it.activityInfo.packageName != applicationContext.packageName }
            .distinctBy { "${it.activityInfo.packageName}/${it.activityInfo.name}" }
            .sortedBy { it.loadLabel(packageManager).toString().lowercase(Locale.getDefault()) }
    }

    private fun addAppGrid(apps: List<ResolveInfo>) {
        val grid = newGrid()
        apps.forEach { info ->
            val pkg = info.activityInfo.packageName
            val tile = appTile(info)
            tile.setOnClickListener {
                val launch = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    .setComponent(ComponentName(pkg, info.activityInfo.name))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try {
                    val recent = (prefs.getString(recentKey, "") ?: "").split("|").filter { it.isNotBlank() }.toMutableList()
                    recent.remove(pkg)
                    recent.add(pkg)
                    prefs.edit().putString(recentKey, recent.takeLast(8).joinToString("|")).apply()
                    startActivity(launch)
                } catch (_: Exception) {
                    val fallback = packageManager.getLaunchIntentForPackage(pkg)
                    if (fallback != null) try { startActivity(fallback) } catch (_: Exception) {
                        showMessage("Не удалось открыть приложение", "Android не смог запустить выбранное приложение.")
                    } else showMessage("Не удалось открыть приложение", "Для этого приложения не найден ярлык запуска.")
                }
            }
            tile.setOnLongClickListener {
                val set = (prefs.getStringSet("favorites", emptySet()) ?: emptySet()).toMutableSet()
                val added = if (set.contains(pkg)) { set.remove(pkg); false } else { set.add(pkg); true }
                prefs.edit().putStringSet("favorites", set).apply()
                showSection()
                toast(if (added) "Добавлено в избранное" else "Убрано из избранного")
                true
            }
            grid.addView(tile, tileParams())
        }
        body.addView(grid)
    }

    private fun appTile(info: ResolveInfo): LinearLayout {
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(7), dp(5), dp(7), dp(5))
            background = glass(false)
            isFocusable = true
            isFocusableInTouchMode = true
            elevation = dp(4).toFloat()
        }
        val iconPlate = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0x557DAEDC, 0x223A5A80)
            ).apply {
                cornerRadius = dp(15).toFloat()
                setStroke(dp(1), 0x447EA7D8)
            }
        }
        val icon = ImageView(this).apply {
            setImageDrawable(info.loadIcon(packageManager))
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        iconPlate.addView(icon, LinearLayout.LayoutParams(dp(38), dp(38)))
        tile.addView(iconPlate, LinearLayout.LayoutParams(dp(58), dp(58)))
        tile.addView(TextView(this).apply {
            text = info.loadLabel(packageManager).toString()
            textSize = 11f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, dp(9), 0, 0)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(30)))
        tile.setOnFocusChangeListener { v, focused ->
            v.background = glass(focused)
            v.animate().scaleX(if (focused) 1.045f else 1f)
                .scaleY(if (focused) 1.045f else 1f).setDuration(130).start()
            v.elevation = dp(if (focused) 14 else 4).toFloat()
        }
        return tile
    }

    private fun newGrid() = GridLayout(this).apply {
        val screenWidthDp = (resources.displayMetrics.widthPixels / resources.displayMetrics.density).toInt()
        columnCount = (screenWidthDp / 190).coerceIn(3, 6)
        rowCount = GridLayout.UNDEFINED
        alignmentMode = GridLayout.ALIGN_BOUNDS
        useDefaultMargins = false
    }

    private fun addActionTile(grid: GridLayout, title: String, icon: String, subtitle: String, action: () -> Unit) {
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(12), dp(10), dp(10))
            background = glass(false)
            isFocusable = true
            isFocusableInTouchMode = true
            elevation = dp(2).toFloat()
        }
        tile.addView(TextView(this).apply {
            text = icon
            textSize = 29f
            gravity = Gravity.CENTER
            setTextColor(theme.accent)
        }, LinearLayout.LayoutParams(dp(48), dp(48)))
        tile.addView(TextView(this).apply {
            text = title
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(24)))
        tile.addView(TextView(this).apply {
            text = subtitle
            textSize = 10f
            gravity = Gravity.CENTER
            setTextColor(0xFF9FB5D2.toInt())
            maxLines = 1
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(20)))
        tile.setOnClickListener { action() }
        tile.setOnFocusChangeListener { v, focused ->
            v.background = glass(focused)
            v.animate().scaleX(if (focused) 1.035f else 1f)
                .scaleY(if (focused) 1.035f else 1f).setDuration(130).start()
            v.elevation = dp(if (focused) 12 else 3).toFloat()
        }
        grid.addView(tile, tileParams())
    }

    private fun addSectionTitle(title: String, subtitle: String?) {
        val block = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        block.addView(TextView(this).apply {
            text = title
            textSize = 21f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setTextColor(Color.WHITE)
            letterSpacing = 0.01f
        })
        if (subtitle != null) block.addView(TextView(this).apply {
            text = subtitle
            textSize = 11f
            setTextColor(0xFF9FB5D2.toInt())
            setPadding(0, dp(3), 0, 0)
        })
        body.addView(block, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) })
    }

    private fun addInfoCard(title: String, message: String) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(16))
            background = glass(false)
        }
        card.addView(TextView(this).apply {
            text = title
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        })
        card.addView(TextView(this).apply {
            text = message
            textSize = 13f
            setTextColor(0xFFB9C9DF.toInt())
            setPadding(0, dp(6), 0, 0)
        })
        body.addView(card, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(18) })
    }

    private fun pageBackground() = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(theme.top, theme.bottom, 0xFF070B16.toInt())
    ).apply {
        gradientType = GradientDrawable.LINEAR_GRADIENT
    }

    // Layered glass surfaces: tinted glass base, bright upper reflection and a crisp rim.
    private fun heroBackground(): LayerDrawable {
        val base = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xEE426B91.toInt(), 0xCC24466D.toInt(), 0xAA142B49.toInt())
        ).apply {
            cornerRadius = dp(30).toFloat()
            setStroke(dp(1), 0x99D8F0FF.toInt())
        }
        val reflection = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0x66FFFFFF, 0x22D9F0FF, 0x00FFFFFF, 0x00FFFFFF)
        ).apply { cornerRadius = dp(30).toFloat() }
        val rim = GradientDrawable().apply {
            setColor(Color.TRANSPARENT)
            cornerRadius = dp(30).toFloat()
            setStroke(dp(1), 0x55FFFFFF)
        }
        return LayerDrawable(arrayOf(base, reflection, rim))
    }

    private fun glass(focused: Boolean): LayerDrawable {
        val radius = dp(23).toFloat()
        val base = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            if (focused) intArrayOf(0xF078A9D2.toInt(), 0xEE4779A8.toInt(), 0xDD24496F.toInt())
            else intArrayOf(0x995F88AE.toInt(), 0x77507194.toInt(), 0x66405D7D.toInt())
        ).apply {
            cornerRadius = radius
            setStroke(dp(if (focused) 2 else 1),
                if (focused) 0xFFFFFFFF.toInt() else 0x88D7EEFF.toInt())
        }
        val shine = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            if (focused) intArrayOf(0x88FFFFFF.toInt(), 0x33FFFFFF, 0x08FFFFFF, 0x00FFFFFF)
            else intArrayOf(0x66FFFFFF, 0x22FFFFFF, 0x05FFFFFF, 0x00FFFFFF)
        ).apply { cornerRadius = radius }
        val innerRim = GradientDrawable().apply {
            setColor(Color.TRANSPARENT)
            cornerRadius = radius
            setStroke(dp(1), if (focused) 0x99FFFFFF.toInt() else 0x44FFFFFF)
        }
        return LayerDrawable(arrayOf(base, shine, innerRim))
    }

    private fun tileParams() = GridLayout.LayoutParams().apply {
        width = dp(168)
        height = dp(166)
        setMargins(dp(8), dp(8), dp(8), dp(8))
    }

    private fun openSystemSettings() {
        try { startActivity(Intent(android.provider.Settings.ACTION_SETTINGS)) }
        catch (_: Exception) { showMessage("Настройки недоступны", "Телевизор не открыл системные настройки.") }
    }

    private fun openQuickSettings() {
        val actions = listOf(
            "Интернет и подключение" to "android.settings.panel_internet",
            "Громкость" to "android.settings.panel_volume",
            "Настройки Android" to android.provider.Settings.ACTION_SETTINGS
        )
        val labels = actions.map { it.first }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Быстрые настройки")
            .setItems(labels) { _, which ->
                try { startActivity(Intent(actions[which].second)) }
                catch (_: Exception) { openSystemSettings() }
            }.show()
    }

    private fun openDisplaySettings() {
        try { startActivity(Intent(android.provider.Settings.ACTION_DISPLAY_SETTINGS)) }
        catch (_: Exception) { openSystemSettings() }
    }

    private fun openNetworkSettings() {
        try { startActivity(Intent(android.provider.Settings.ACTION_WIFI_SETTINGS)) }
        catch (_: Exception) { openSystemSettings() }
    }

    private fun returnToTvHome() {
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val candidates = try {
            packageManager.queryIntentActivities(homeIntent, 0)
                .filter { it.activityInfo.packageName != packageName }
                .filterNot {
                    it.activityInfo.packageName.contains("patchwall", ignoreCase = true) ||
                        it.loadLabel(packageManager).toString().contains("PatchWall", ignoreCase = true)
                }
        } catch (_: Exception) {
            emptyList()
        }

        if (candidates.isEmpty()) {
            // No separate system Home was exposed by the TV. Close only our
            // Activity and let Android return to the previous/system screen.
            toast("Системный экран не найден. Закрываем NEXOS TV.")
            finish()
            return
        }

        fun priority(info: ResolveInfo): Int {
            val label = info.loadLabel(packageManager).toString().lowercase(Locale.ROOT)
            val pkg = info.activityInfo.packageName.lowercase(Locale.ROOT)
            return when {
                label.contains("android tv home") || pkg.contains("com.google.android.tvlauncher") -> 0
                label.contains("system launcher") || pkg.contains("launcher3") -> 1
                label.contains("android tv") || pkg.contains("tvlauncher") -> 2
                else -> 3
            }
        }

        val sorted = candidates.sortedBy { priority(it) }
        val preferred = sorted.first()
        if (priority(preferred) < 3 || sorted.size == 1) {
            try {
                startActivity(Intent(homeIntent).setClassName(
                    preferred.activityInfo.packageName,
                    preferred.activityInfo.name
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {
                // If the system Home cannot be launched, close our own screen.
                finish()
            }
        } else {
            showHomeChooser(sorted)
        }
    }

    private fun showHomeChooser(candidates: List<ResolveInfo>) {
        val labels = candidates.map {
            "${it.loadLabel(packageManager)} — ${it.activityInfo.packageName}"
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Выберите экран Android TV")
            .setItems(labels) { _, which ->
                val item = candidates[which]
                try {
                    startActivity(Intent(Intent.ACTION_MAIN)
                        .addCategory(Intent.CATEGORY_HOME)
                        .setClassName(item.activityInfo.packageName, item.activityInfo.name)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Exception) {
                    toast("Не удалось открыть системный экран. Закрываем NEXOS TV.")
                    finish()
                }
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun openHomeSettings() {
        try { startActivity(Intent("android.settings.HOME_SETTINGS")) }
        catch (_: Exception) { openSystemSettings() }
    }

    private fun showMessage(title: String, message: String) {
        AlertDialog.Builder(this).setTitle(title).setMessage(message)
            .setPositiveButton("OK", null).show()
    }

    private fun toast(message: String) {
        android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun LinearLayout.children(): List<View> =
        (0 until childCount).map { getChildAt(it) }

    private data class Theme(val name: String, val top: Int, val bottom: Int, val accent: Int)
}
