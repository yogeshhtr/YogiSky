package com.yogi.sky

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * The live sky. Uses a rotation matrix (device → world: x east, y north, z up), from the phone's
 * motion sensors, or built from a manual view direction when you drag with a finger.
 */
class SkyView(ctx: Context) : View(ctx) {
    private val rot = FloatArray(9)
    private val tmp = FloatArray(9)
    private var hasSensor = false
    var manual = true
        set(v) {
            field = v
            invalidate()
        }
    var viewAz = 180.0
    var viewAlt = 35.0
    /** Vertical field of view in degrees (pinch to zoom). */
    var fov = 75.0
    /** Compass correction (true north − magnetic north). */
    var declination = 0.0
    var lines = true
    var labels = true
    var red = false
    var target: Body? = null
    var onFocus: ((Body?) -> Unit)? = null
    var onTapBody: ((Body) -> Unit)? = null
    private var focused: Body? = null

    private val d = resources.displayMetrics.density
    private val star = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val horizon = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { setShadowLayer(3f, 0f, 0f, Color.BLACK) }
    private val big = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
    private val path = Path()
    private val pt = FloatArray(2)
    private val oval = RectF()

    init {
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    /** New sensor reading (rotation vector already turned into a matrix). */
    fun setRotation(m: FloatArray) {
        hasSensor = true
        if (manual) return
        for (i in 0..8) rot[i] = rot[i] * 0.78f + m[i] * 0.22f
        invalidate()
    }

    fun sensorAvailable(): Boolean = hasSensor

    /** Points the view at a direction (manual mode) or just sets the target (sensor mode). */
    fun lookAt(b: Body) {
        target = b
        if (manual) {
            viewAz = b.az
            viewAlt = b.alt.coerceIn(-10.0, 85.0)
        }
        invalidate()
    }

    private fun buildManual() {
        val az = viewAz * Astro.RAD
        val al = viewAlt * Astro.RAD
        // forward (where you look)
        val fx = cos(al) * sin(az)
        val fy = cos(al) * cos(az)
        val fz = sin(al)
        // screen up: world up made perpendicular to forward
        var ux = -fz * fx
        var uy = -fz * fy
        var uz = 1 - fz * fz
        val n = sqrt(ux * ux + uy * uy + uz * uz).coerceAtLeast(1e-9)
        ux /= n
        uy /= n
        uz /= n
        // device z = −forward, device y = up, device x = y × z
        val zx = -fx
        val zy = -fy
        val zz = -fz
        val xx = uy * zz - uz * zy
        val xy = uz * zx - ux * zz
        val xz = ux * zy - uy * zx
        rot[0] = xx.toFloat(); rot[1] = ux.toFloat(); rot[2] = zx.toFloat()
        rot[3] = xy.toFloat(); rot[4] = uy.toFloat(); rot[5] = zy.toFloat()
        rot[6] = xz.toFloat(); rot[7] = uz.toFloat(); rot[8] = zz.toFloat()
    }

    /** Altitude/azimuth → screen point; false when behind you or off-screen far away. */
    private fun project(alt: Double, azTrue: Double, out: FloatArray, f: Float): Boolean {
        val az = (if (manual) azTrue else azTrue - declination) * Astro.RAD
        val al = alt * Astro.RAD
        val wx = (cos(al) * sin(az)).toFloat()
        val wy = (cos(al) * cos(az)).toFloat()
        val wz = sin(al).toFloat()
        val dx = rot[0] * wx + rot[3] * wy + rot[6] * wz
        val dy = rot[1] * wx + rot[4] * wy + rot[7] * wz
        val dz = rot[2] * wx + rot[5] * wy + rot[8] * wz
        if (dz > -0.08f) return false
        out[0] = width / 2f + f * dx / -dz
        out[1] = height / 2f - f * dy / -dz
        return out[0] > -width && out[0] < 2 * width && out[1] > -height && out[1] < 2 * height
    }

    private fun deviceVec(alt: Double, azTrue: Double): FloatArray {
        val az = (if (manual) azTrue else azTrue - declination) * Astro.RAD
        val al = alt * Astro.RAD
        val wx = (cos(al) * sin(az)).toFloat()
        val wy = (cos(al) * cos(az)).toFloat()
        val wz = sin(al).toFloat()
        return floatArrayOf(
            rot[0] * wx + rot[3] * wy + rot[6] * wz,
            rot[1] * wx + rot[4] * wy + rot[7] * wz,
            rot[2] * wx + rot[5] * wy + rot[8] * wz
        )
    }

    private fun tint(c: Int): Int = if (!red) c else {
        val l = (Color.red(c) * 0.3 + Color.green(c) * 0.59 + Color.blue(c) * 0.11).toInt()
        Color.argb(Color.alpha(c), l, (l * 0.12).toInt(), (l * 0.08).toInt())
    }

    override fun onDraw(c: Canvas) {
        if (manual) buildManual()
        val f = ((height / 2f) / tan(fov * Astro.RAD / 2)).toFloat()

        // ----- sky colour from the Sun's height
        val sa = Sky.sun.alt
        val bg = when {
            sa > 0 -> Color.rgb(36, 82, 150)
            sa > -6 -> Color.rgb(24, 40, 92)
            sa > -12 -> Color.rgb(12, 20, 52)
            sa > -18 -> Color.rgb(6, 10, 30)
            else -> Color.rgb(2, 4, 14)
        }
        c.drawColor(tint(bg))

        // ----- horizon line
        path.reset()
        var started = false
        var az = 0.0
        val pts = ArrayList<FloatArray>()
        while (az <= 360.0) {
            if (project(0.0, az, pt, f)) pts.add(floatArrayOf(pt[0], pt[1])) else if (pts.isNotEmpty()) pts.add(floatArrayOf(Float.NaN, 0f))
            az += 2.0
        }
        horizon.color = tint(0xAA6FB7A0.toInt())
        horizon.strokeWidth = 2f * d
        for (p in pts) {
            if (p[0].isNaN()) {
                started = false
                continue
            }
            if (!started) {
                path.moveTo(p[0], p[1])
                started = true
            } else path.lineTo(p[0], p[1])
        }
        c.drawPath(path, horizon)

        // compass letters on the horizon
        text.textSize = 15f * d
        text.color = tint(0xFFB4F0D8.toInt())
        text.textAlign = Paint.Align.CENTER
        for ((i, name) in listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW").withIndex()) {
            if (project(0.0, i * 45.0, pt, f)) {
                text.typeface = if (i % 2 == 0) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                c.drawText(name, pt[0], pt[1] - 6f * d, text)
            }
        }

        // ----- constellation lines and names
        if (lines) {
            line.color = tint(0x557F95D6)
            line.strokeWidth = 1.3f * d
            val a = FloatArray(2)
            val b = FloatArray(2)
            for ((name, segs) in Catalog.figures) {
                if (name == "Summer Triangle") {
                    line.pathEffect = DashPathEffect(floatArrayOf(6f * d, 6f * d), 0f)
                } else line.pathEffect = null
                for ((s1, s2) in segs) {
                    val x = Catalog.star(s1) ?: continue
                    val y = Catalog.star(s2) ?: continue
                    if (project(x.alt, x.az, a, f) && project(y.alt, y.az, b, f)) c.drawLine(a[0], a[1], b[0], b[1], line)
                }
            }
            line.pathEffect = null
            if (labels) {
                text.textSize = 12f * d
                text.color = tint(0xAA9FB2EA.toInt())
                text.typeface = Typeface.DEFAULT
                for (con in Catalog.constellations) {
                    if (project(con.alt, con.az, pt, f)) c.drawText(con.name.uppercase(), pt[0], pt[1], text)
                }
            }
        }

        // ----- stars
        val zoom = (75.0 / fov).toFloat().coerceIn(0.6f, 3f)
        text.textAlign = Paint.Align.LEFT
        for (s in Catalog.stars) {
            if (!project(s.alt, s.az, pt, f)) continue
            val r = (max(0.9, 3.6 - s.mag * 0.85) * d * sqrt(zoom.toDouble())).toFloat()
            star.color = tint(s.color)
            if (s.mag < 1.0) {
                glow.color = tint((s.color and 0x00FFFFFF) or 0x33000000)
                c.drawCircle(pt[0], pt[1], r * 2.4f, glow)
            }
            c.drawCircle(pt[0], pt[1], r, star)
            if (labels && (s.mag < 1.6 || (fov < 45 && s.mag < 2.6))) {
                text.textSize = 11f * d
                text.color = tint(0xCCE8ECFF.toInt())
                c.drawText(s.name, pt[0] + r + 4f * d, pt[1] + 4f * d, text)
            }
        }

        // ----- planets
        for (p in Sky.planets) {
            if (!project(p.alt, p.az, pt, f)) continue
            val r = (max(2.5, 4.2 - p.mag * 0.6) * d).toFloat()
            glow.color = tint((p.color and 0x00FFFFFF) or 0x44000000)
            c.drawCircle(pt[0], pt[1], r * 2.2f, glow)
            star.color = tint(p.color)
            c.drawCircle(pt[0], pt[1], r, star)
            text.textSize = 13f * d
            text.typeface = Typeface.DEFAULT_BOLD
            text.color = tint(p.color)
            c.drawText(p.name, pt[0] + r + 5f * d, pt[1] + 4f * d, text)
            text.typeface = Typeface.DEFAULT
        }

        // ----- Sun
        if (project(Sky.sun.alt, Sky.sun.az, pt, f)) {
            val r = (0.27 * f * Astro.RAD).toFloat().coerceAtLeast(9f * d)
            glow.color = tint(0x44FFD86B)
            c.drawCircle(pt[0], pt[1], r * 2.4f, glow)
            star.color = tint(0xFFFFE38A.toInt())
            c.drawCircle(pt[0], pt[1], r, star)
            text.textSize = 13f * d
            text.color = tint(0xFFFFE38A.toInt())
            c.drawText("Sun", pt[0] + r + 5f * d, pt[1] + 4f * d, text)
        }

        // ----- Moon with its real phase
        if (project(Sky.moon.alt, Sky.moon.az, pt, f)) {
            val r = (0.26 * f * Astro.RAD).toFloat().coerceAtLeast(9f * d)
            MoonDraw.draw(c, pt[0], pt[1], r, Sky.phase, red)
            text.textSize = 13f * d
            text.color = tint(0xFFF2F2E8.toInt())
            c.drawText("Moon", pt[0] + r + 5f * d, pt[1] + 4f * d, text)
        }

        // ----- centre ring and the object inside it
        val cx = width / 2f
        val cy = height / 2f
        line.color = tint(0x88FFFFFF.toInt())
        line.strokeWidth = 1.5f * d
        c.drawCircle(cx, cy, 22f * d, line)
        var best: Body? = null
        var bestD = 26f * d
        for (b in Sky.points) {
            if (!project(b.alt, b.az, pt, f)) continue
            val dd = hypot(pt[0] - cx, pt[1] - cy)
            if (dd < bestD) {
                bestD = dd
                best = b
            }
        }
        if (best !== focused) {
            focused = best
            onFocus?.invoke(best)
        }

        // ----- guide arrow to the target
        val t = target
        if (t != null) {
            val onScreen = project(t.alt, t.az, pt, f) && pt[0] in 0f..width.toFloat() && pt[1] in 0f..height.toFloat()
            if (onScreen) {
                line.color = tint(0xFFFFC966.toInt())
                line.strokeWidth = 2.5f * d
                c.drawCircle(pt[0], pt[1], 26f * d, line)
            } else {
                val v = deviceVec(t.alt, t.az)
                var ang = atan2(-v[1].toDouble(), v[0].toDouble())
                if (abs(v[0]) < 1e-4 && abs(v[1]) < 1e-4) ang = -Math.PI / 2
                val rr = min(width, height) * 0.38f
                val ax = cx + (cos(ang) * rr).toFloat()
                val ay = cy + (sin(ang) * rr).toFloat()
                c.save()
                c.translate(ax, ay)
                c.rotate(Math.toDegrees(ang).toFloat())
                path.reset()
                path.moveTo(22f * d, 0f)
                path.lineTo(-10f * d, -14f * d)
                path.lineTo(-4f * d, 0f)
                path.lineTo(-10f * d, 14f * d)
                path.close()
                star.color = tint(0xFFFFC966.toInt())
                c.drawPath(path, star)
                c.restore()
                big.textSize = 14f * d
                big.color = tint(0xFFFFC966.toInt())
                c.drawText(t.name, ax, ay + 34f * d, big)
            }
        }
    }

    // ----- touch: drag to look around (manual), pinch to zoom, tap to identify

    private val scale = ScaleGestureDetector(ctx, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(det: ScaleGestureDetector): Boolean {
            fov = (fov / det.scaleFactor).coerceIn(15.0, 110.0)
            invalidate()
            return true
        }
    })
    private var lx = 0f
    private var ly = 0f
    private var downX = 0f
    private var downY = 0f
    private var moved = false

    override fun onTouchEvent(e: MotionEvent): Boolean {
        scale.onTouchEvent(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lx = e.x
                ly = e.y
                downX = e.x
                downY = e.y
                moved = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (e.pointerCount == 1 && !scale.isInProgress) {
                    val dx = e.x - lx
                    val dy = e.y - ly
                    if (hypot(e.x - downX, e.y - downY) > 12 * d) moved = true
                    if (manual && moved) {
                        val degPerPx = fov / height
                        viewAz = Astro.norm(viewAz - dx * degPerPx)
                        viewAlt = (viewAlt + dy * degPerPx).coerceIn(-89.0, 89.0)
                        invalidate()
                    }
                }
                lx = e.x
                ly = e.y
            }
            MotionEvent.ACTION_UP -> if (!moved && e.pointerCount == 1) tap(e.x, e.y)
        }
        return true
    }

    private fun tap(x: Float, y: Float) {
        val f = ((height / 2f) / tan(fov * Astro.RAD / 2)).toFloat()
        var best: Body? = null
        var bestD = 34f * d
        for (b in Sky.points) {
            if (!project(b.alt, b.az, pt, f)) continue
            val dd = hypot(pt[0] - x, pt[1] - y)
            if (dd < bestD) {
                bestD = dd
                best = b
            }
        }
        best?.let { onTapBody?.invoke(it) }
    }
}

/** Draws the Moon with its lit part (waxing = lit on the right, as seen from the north). */
object MoonDraw {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val r1 = RectF()

    fun draw(c: Canvas, x: Float, y: Float, r: Float, ph: Astro.Phase, red: Boolean) {
        val lit = if (red) 0xFFFF9A8A.toInt() else 0xFFF4F1E0.toInt()
        val dark = if (red) 0xFF2A0A08.toInt() else 0xFF30323C.toInt()
        p.color = dark
        c.drawCircle(x, y, r, p)
        // lit half
        path.reset()
        r1.set(x - r, y - r, x + r, y + r)
        if (ph.waxing) path.arcTo(r1, -90f, 180f) else path.arcTo(r1, 90f, 180f)
        path.close()
        p.color = lit
        c.drawPath(path, p)
        // terminator ellipse
        val k = (2 * ph.lit - 1).toFloat()
        val w = abs(k) * r
        r1.set(x - w, y - r, x + w, y + r)
        p.color = if (k > 0) lit else dark
        c.drawOval(r1, p)
    }
}
