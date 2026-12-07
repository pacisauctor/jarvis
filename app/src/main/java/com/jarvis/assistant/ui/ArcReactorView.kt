package com.jarvis.assistant.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import kotlin.math.min
import kotlin.math.sin

/**
 * Status orb: a plain disc that breathes when ready, sends out rings while listening and has a
 * thin spinning arc while working.
 */
class ArcReactorView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    /** STARTING: switched on, still loading (the orb warms up from grey to white with a sweeping arc). */
    enum class Mode { OFF, STARTING, IDLE, LISTENING, WORKING }

    var mode: Mode = Mode.OFF
        set(value) {
            if (value != field) { previous = field; modeSince = System.currentTimeMillis() }
            field = value
            invalidate()
        }

    private var previous: Mode = Mode.OFF
    private var modeSince = System.currentTimeMillis()

    /** Disable for screenshots/tests so a single static frame is drawn. */
    var animate = true

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val arc = RectF()
    private val startTime = System.currentTimeMillis()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val t = if (animate) (System.currentTimeMillis() - startTime) / 1000f else 0.4f
        val cx = width / 2f
        val cy = height / 2f
        val r = min(width, height) / 2f
        val core = r * 0.5f

        val since = if (animate) (System.currentTimeMillis() - modeSince) / 1000f else 1f
        val off = Color.rgb(58, 58, 62)
        val on = Color.rgb(242, 242, 242)
        // While starting, the orb warms up over about 1.5 s, then keeps a soft pulse until Jarvis is ready.
        val warm = if (mode == Mode.STARTING) (since / 1.5f).coerceIn(0f, 1f) * (0.75f + 0.25f * sin(t * 4f)) else 0f
        val color = when (mode) {
            Mode.OFF -> off
            Mode.STARTING -> blend(off, on, warm)
            Mode.WORKING -> Color.rgb(217, 164, 74)
            else -> on
        }

        when (mode) {
            Mode.STARTING -> {
                // A faint track and an arc that sweeps around faster and faster as it grows.
                ring.strokeWidth = r * 0.03f
                val ar = core + r * 0.18f
                arc.set(cx - ar, cy - ar, cx + ar, cy + ar)
                ring.color = withAlpha(on, 30)
                canvas.drawCircle(cx, cy, ar, ring)
                ring.color = withAlpha(on, 200)
                val sweep = 40f + 220f * (since / 2f).coerceIn(0f, 1f)
                canvas.drawArc(arc, t * 300f, sweep, false, ring)
            }
            Mode.LISTENING -> {
                // Two rings expanding outwards and fading.
                ring.strokeWidth = r * 0.02f
                for (i in 0 until 2) {
                    val p = ((t * 0.8f + i * 0.5f) % 1f)
                    ring.color = withAlpha(color, (110 * (1 - p)).toInt())
                    canvas.drawCircle(cx, cy, core + (r * 0.95f - core) * p, ring)
                }
            }
            Mode.WORKING -> {
                ring.strokeWidth = r * 0.03f
                ring.color = withAlpha(color, 40)
                val ar = core + r * 0.18f
                canvas.drawCircle(cx, cy, ar, ring)
                ring.color = color
                arc.set(cx - ar, cy - ar, cx + ar, cy + ar)
                canvas.drawArc(arc, t * 240f, 80f, false, ring)
            }
            else -> {}
        }

        // Ready after starting: one bright ring flashes outwards, so the moment it comes on is visible.
        if (mode == Mode.IDLE && previous == Mode.STARTING && since < 0.7f) {
            val p = since / 0.7f
            ring.strokeWidth = r * 0.04f * (1 - p) + 1f
            ring.color = withAlpha(on, (220 * (1 - p)).toInt())
            canvas.drawCircle(cx, cy, core + (r * 0.98f - core) * p, ring)
        }

        val breathe = when (mode) {
            Mode.IDLE -> 1f + 0.03f * sin(t * 1.6f)
            Mode.STARTING -> 0.92f + 0.08f * warm
            else -> 1f
        }
        fill.color = color
        canvas.drawCircle(cx, cy, core * breathe, fill)

        if (animate && mode != Mode.OFF && isAttachedToWindow) postInvalidateOnAnimation()
    }

    private fun blend(a: Int, b: Int, f: Float): Int {
        fun ch(x: Int, y: Int) = (x + (y - x) * f).toInt()
        return Color.rgb(ch(Color.red(a), Color.red(b)), ch(Color.green(a), Color.green(b)), ch(Color.blue(a), Color.blue(b)))
    }

    private fun withAlpha(c: Int, a: Int) = Color.argb(a.coerceIn(0, 255), Color.red(c), Color.green(c), Color.blue(c))
}
