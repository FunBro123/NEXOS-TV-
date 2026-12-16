package ru.nexos.tv

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var root: LinearLayout
    private lateinit var content: GridLayout
    private lateinit var clock: TextView
    private lateinit var status: TextView
    private var selectedSection = "Главная"
    private val favorites by lazy { getSharedPreferences("nexos_tv", MODE_PRIVATE) }
    private val accent = Color.rgb(135, 190, 255)
    private val sections = listOf("Главная", "Приложения", "Игры", "Настройки")

    private val clockTick = object : Runnable {
        override fun run() {
            if (!isFinishing) {
                clock.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                status.text = SimpleDateFormat("EEE, d MMMM", Locale("ru")).format(Date())
                handler.postDelayed(this, 30_000)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(8, 13, 27)
        window.navigationBarColor = Color.rgb(8, 13, 27)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        buildLayout()
        render()
        handler.post(clockTick)
    }

    override fun onDestroy() {
        handler.removeCallbacks(clockTick)
        super.onDestroy()
    }

    private fun buildLayout() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(34), dp(20), dp(34), dp(20))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(8, 14, 30), Color.rgb(18, 30, 55), Color.rgb(9, 17, 34))
            )
        }
        setContentView(root)

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val brand = TextView(this).apply {
            text = "NEXOS  TV"
            textSize = 25f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            letterSpacing = 0.08f
        }
        header.addView(brand, LinearLayout.LayoutParams(0, dp(52), 1f))
        val timeBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.END }
        clock = TextView(this).apply { textSize = 25f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD }
        status = TextView(this).apply { textSize = 12f; setTextColor(0xFFB7C7DF.toInt()) }
        timeBox.addView(clock)
        timeBox.addView(status)
        header.addView(timeBox)
        root.addView(header)

        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(12), 0, dp(14))
        }
        sections.forEach { section ->
            val button = makeButton(section)
            button.setOnClickListener { selectedSection = section; render() }
            nav.addView(button, LinearLayout.LayoutParams(dp(145), dp(46)).apply { rightMargin = dp(10) })
        }
        root.addView(nav)

        val title = TextView(this).apply {
            text = "Ваш экран. Ваш выбор."
            textSize = 22f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(2), 0, dp(12))
        }
        root.addView(title)

        content = GridLayout(this).apply {
            columnCount = 5
            rowCount = GridLayout.UNDEFINED
            alignmentMode = GridLayout.ALIGN_BOUNDS
            useDefaultMargins = false
        }
        root.addView(content, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))
    }

    private fun render() {
        content.removeAllViews()
        when (selectedSection) {
            "Настройки" -> showSettings()
            "Игры" -> showApps(true)
            "Приложения" -> showApps(false)
            else -> showHome()
        }
    }

    private fun showHome() {
        val favoritesSet = favorites.getStringSet("favorites", emptySet()) ?: emptySet()
        val apps = launcherApps().filter { favoritesSet.contains(it.activityInfo.packageName) }
        if (apps.isEmpty()) {
            addMessage("Избранное пока пусто", "Откройте раздел «Приложения» и удерживайте OK на плитке, чтобы добавить её в избранное.")
        } else {
            apps.forEach { addAppTile(it, true) }
        }
        addActionTile("Все приложения", "▦") { selectedSection = "Приложения"; render() }
        addActionTile("Настройки Android", "⚙") { openAndroidSettings() }
    }

    private fun showApps(gamesOnly: Boolean) {
        val apps = launcherApps().filter { app ->
            if (!gamesOnly) true else {
                val name = app.loadLabel(packageManager).toString().lowercase(Locale.ROOT)
                name.contains("game") || name.contains("игр") || name.contains("play")
            }
        }
        if (apps.isEmpty()) {
            addMessage(if (gamesOnly) "Игры не найдены" else "Приложения не найдены",
                "Установленные приложения с ярлыками появятся здесь.")
        } else apps.forEach { addAppTile(it, false) }
    }

    private fun showSettings() {
        addActionTile("Настройки Android", "⚙") { openAndroidSettings() }
        addActionTile("Обои и оформление", "◈") {
            AlertDialog.Builder(this).setTitle("Оформление NEXOS TV")
                .setMessage("Используется облегчённая стеклянная тема. Она не требует постоянного размытия фона и снижает нагрузку на телевизор.")
                .setPositiveButton("Понятно", null).show()
        }
        addActionTile("О NEXOS TV", "ⓘ") {
            AlertDialog.Builder(this).setTitle("NEXOS TV")
                .setMessage("Версия 1.0.0\nЛёгкая домашняя оболочка для Android TV. Системные приложения и Android остаются нетронутыми.")
                .setPositiveButton("Закрыть", null).show()
        }
    }

    private fun launcherApps(): List<android.content.pm.ResolveInfo> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return packageManager.queryIntentActivities(intent, 0)
            .filter { it.activityInfo.packageName != applicationContext.packageName }
            .distinctBy { it.activityInfo.packageName }
            .sortedBy { it.loadLabel(packageManager).toString().lowercase(Locale.getDefault()) }
    }

    private fun addAppTile(info: android.content.pm.ResolveInfo, isFavorite: Boolean) {
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(10), dp(8), dp(8))
            background = glassBackground(false)
            isFocusable = true
            isFocusableInTouchMode = true
        }
        val icon = TextView(this).apply {
            gravity = Gravity.CENTER
            text = "◆"
            textSize = 28f
            setTextColor(accent)
        }
        val drawable = info.loadIcon(packageManager)
        val iconView = android.widget.ImageView(this).apply {
            setImageDrawable(drawable)
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
        }
        tile.addView(iconView, LinearLayout.LayoutParams(dp(52), dp(52)))
        val label = TextView(this).apply {
            text = info.loadLabel(packageManager).toString()
            textSize = 13f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, dp(8), 0, 0)
        }
        tile.addView(label, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(38)))
        tile.setOnClickListener {
            val launch = packageManager.getLaunchIntentForPackage(info.activityInfo.packageName)
            if (launch != null) try { startActivity(launch) } catch (_: Exception) { }
        }
        tile.setOnLongClickListener {
            val set = (favorites.getStringSet("favorites", emptySet()) ?: emptySet()).toMutableSet()
            val pkg = info.activityInfo.packageName
            if (set.contains(pkg)) set.remove(pkg) else set.add(pkg)
            favorites.edit().putStringSet("favorites", set).apply()
            label.text = info.loadLabel(packageManager).toString() + if (set.contains(pkg)) "  ★" else ""
            true
        }
        tile.setOnFocusChangeListener { v, focused -> v.background = glassBackground(focused) }
        content.addView(tile, tileParams())
        if (isFavorite) tile.contentDescription = "Избранное: ${info.loadLabel(packageManager)}"
    }

    private fun addActionTile(title: String, symbol: String, action: () -> Unit) {
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(10), dp(8), dp(8))
            background = glassBackground(false)
            isFocusable = true
            isFocusableInTouchMode = true
        }
        tile.addView(TextView(this).apply {
            text = symbol; textSize = 30f; gravity = Gravity.CENTER; setTextColor(accent)
        }, LinearLayout.LayoutParams(dp(52), dp(52)))
        tile.addView(TextView(this).apply {
            text = title; textSize = 13f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(38)))
        tile.setOnClickListener { action() }
        tile.setOnFocusChangeListener { v, focused -> v.background = glassBackground(focused) }
        content.addView(tile, tileParams())
    }

    private fun addMessage(title: String, message: String) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(18), dp(22), dp(18))
            background = glassBackground(false)
        }
        box.addView(TextView(this).apply {
            text = title; textSize = 19f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
        })
        box.addView(TextView(this).apply {
            text = message; textSize = 14f; setTextColor(0xFFB7C7DF.toInt()); setPadding(0, dp(8), 0, 0)
        })
        content.addView(box, GridLayout.LayoutParams().apply {
            width = dp(620); height = ViewGroup.LayoutParams.WRAP_CONTENT; setMargins(dp(6), dp(6), dp(6), dp(6))
        })
    }

    private fun makeButton(text: String): Button = Button(this).apply {
        this.text = text
        textSize = 13f
        isAllCaps = false
        setTextColor(Color.WHITE)
        background = glassBackground(false)
        isFocusable = true
        setOnFocusChangeListener { v, focused -> v.background = glassBackground(focused) }
    }

    private fun glassBackground(focused: Boolean): GradientDrawable = GradientDrawable().apply {
        setColor(if (focused) 0xCC345783.toInt() else 0x553B5A7D)
        cornerRadius = dp(16).toFloat()
        setStroke(dp(if (focused) 2 else 1), if (focused) 0xFFE2F1FF.toInt() else 0x667EA7D8.toInt())
    }

    private fun tileParams() = GridLayout.LayoutParams().apply {
        width = dp(142); height = dp(132)
        setMargins(dp(6), dp(6), dp(6), dp(6))
    }

    private fun openAndroidSettings() {
        try { startActivity(Intent(android.provider.Settings.ACTION_SETTINGS)) } catch (_: Exception) { }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
