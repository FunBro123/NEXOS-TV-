package ru.nexos.tv

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Shader
import android.graphics.drawable.Drawable
import kotlin.math.max

class CityBackdropDrawable(private val phase: String, private val cloudy: Boolean) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun draw(canvas: Canvas) {
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        val colors = when (phase) {
            "Рассвет" -> intArrayOf(0xFF342F58.toInt(), 0xFFE18B73.toInt(), 0xFFFFC58B.toInt())
            "Закат" -> intArrayOf(0xFF28264D.toInt(), 0xFFB85F69.toInt(), 0xFFFFA36B.toInt())
            "День" -> intArrayOf(0xFF367CA5.toInt(), 0xFF76B8D0.toInt(), 0xFFC1D8D4.toInt())
            else -> intArrayOf(0xFF070F27.toInt(), 0xFF142B4D.toInt(), 0xFF263B59.toInt())
        }
        paint.shader = LinearGradient(0f, 0f, 0f, h, colors, null, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
        paint.color = if (phase == "Ночь") 0xFFE4ECFF.toInt() else 0xFFFFE1A3.toInt()
        canvas.drawCircle(if (phase == "Закат") w * .78f else w * .22f, if (phase == "День") h * .25f else h * .38f, max(12f, h * .075f), paint)
        if (cloudy) {
            paint.color = 0x66FFFFFF
            canvas.drawCircle(w * .52f, h * .26f, h * .07f, paint)
            canvas.drawCircle(w * .57f, h * .23f, h * .09f, paint)
            canvas.drawCircle(w * .63f, h * .27f, h * .065f, paint)
        }
        paint.color = 0xAA10243A.toInt()
        val skyline = Path().apply {
            moveTo(0f, h * .72f); lineTo(0f, h * .54f); lineTo(w * .08f, h * .54f); lineTo(w * .08f, h * .65f)
            lineTo(w * .17f, h * .65f); lineTo(w * .17f, h * .48f); lineTo(w * .27f, h * .48f); lineTo(w * .27f, h * .68f)
            lineTo(w * .36f, h * .68f); lineTo(w * .36f, h * .57f); lineTo(w * .47f, h * .57f); lineTo(w * .47f, h * .43f)
            lineTo(w * .57f, h * .43f); lineTo(w * .57f, h * .67f); lineTo(w * .68f, h * .67f); lineTo(w * .68f, h * .51f)
            lineTo(w * .79f, h * .51f); lineTo(w * .79f, h * .64f); lineTo(w * .9f, h * .64f); lineTo(w * .9f, h * .55f)
            lineTo(w, h * .55f); lineTo(w, h); lineTo(0f, h); close()
        }
        canvas.drawPath(skyline, paint)
        paint.color = 0xDD09182B.toInt()
        canvas.drawRect(0f, h * .78f, w, h, paint)
    }
    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) { paint.colorFilter = colorFilter }
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
