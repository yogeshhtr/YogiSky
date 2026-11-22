package com.yogi.sky

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity(), SensorEventListener {
    private val h = Handler(Looper.getMainLooper())
    private lateinit var content: FrameLayout
    private val nav = ArrayList<Pair<TextView, TextView>>()
    private var current = 0
    lateinit var sky: SkyView
    private var sm: SensorManager? = null
    private var rv: Sensor? = null
    private val m = FloatArray(9)
    private var skyHeader: TextView? = null
    private var infoCard: LinearLayout? = null
    private var targetBar: TextView? = null

    private val tick = object : Runnable {
        override fun run() {
            Sky.update()
            if (current == 0) {
                sky.invalidate()
                updateHeader()
            }
            h.postDelayed(this, 1000)
        }
    }

    private val back = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            if (current != 0) show(0) else {
                isEnabled = false
                onBackPressedDispatcher.onBackPressed()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Sky.init(this)
        Sky.update()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        sky = SkyView(this)
        sky.red = Sky.pref("red", false)
        sky.lines = Sky.pref("lines", true)
        sm = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        rv = sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        sky.manual = rv == null || Sky.pref("manual", false)
        sky.onFocus = { showInfo(it) }
        sky.onTapBody = {
            showInfo(it)
            details(it)
        }
        updateDeclination()

        val root = vbox()
        root.setBackgroundColor(C.BG)
        content = FrameLayout(this)
        root.addView(content, LinearLayout.LayoutParams(MATCH, 0, 1f))
        val bar = hbox()
        bar.setBackgroundColor(C.CARD)
        bar.setPadding(0, dp(6), 0, dp(6))
        listOf("🔭" to "Sky", "🌙" to "Tonight", "✨" to "Explore").forEachIndexed { i, (icon, name) ->
            val item = vbox()
            item.gravity = Gravity.CENTER
            item.background = ripple(C.CARD, 14f)
            item.setOnClickListener { show(i) }
            val ic = label(icon, 20f)
            ic.gravity = Gravity.CENTER
            val tx = label(name, 11f, C.SUB, true)
            tx.gravity = Gravity.CENTER
            item.addView(ic)
            item.addView(tx)
            bar.addView(item, LinearLayout.LayoutParams(0, WRAP, 1f))
            nav.add(ic to tx)
        }
        root.addView(bar, LinearLayout.LayoutParams(MATCH, WRAP))
        setContentView(root)
        onBackPressedDispatcher.addCallback(this, back)
        show(0)
        askLocation()
    }

    override fun onResume() {
        super.onResume()
        back.isEnabled = true
        rv?.let { sm?.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        h.removeCallbacks(tick)
        h.post(tick)
    }

    override fun onPause() {
        sm?.unregisterListener(this)
        h.removeCallbacks(tick)
        super.onPause()
    }

    override fun onSensorChanged(e: SensorEvent) {
        if (e.sensor.type != Sensor.TYPE_ROTATION_VECTOR) return
        try {
            SensorManager.getRotationMatrixFromVector(m, e.values)
            if (current == 0) sky.setRotation(m)
        } catch (_: Exception) {
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    fun show(i: Int) {
        current = i
        content.removeAllViews()
        (sky.parent as? android.view.ViewGroup)?.removeView(sky)
        val v: View = when (i) {
            0 -> skyTab()
            1 -> tonightTab()
            else -> exploreTab()
        }
        content.addView(v, FrameLayout.LayoutParams(MATCH, MATCH))
        nav.forEachIndexed { j, (ic, tx) ->
            tx.setTextColor(if (j == i) C.ACCENT else C.SUB)
            ic.alpha = if (j == i) 1f else 0.5f
        }
    }

    // ===================================================================== 🔭 SKY

    private fun skyTab(): View {
        val f = FrameLayout(this)
        f.addView(sky, FrameLayout.LayoutParams(MATCH, MATCH))

        val top = vbox()
        top.setPadding(dp(12), dp(10), dp(12), 0)
        val head = label("", 13f, Color.WHITE, true)
        head.setShadowLayer(4f, 0f, 0f, Color.BLACK)
        head.setOnClickListener { choosePlace() }
        skyHeader = head
        top.addView(head)
        val r1 = hbox()
        r1.setPadding(0, dp(6), 0, 0)
        if (rv != null) {
            r1.addView(chip(if (sky.manual) "✋ Drag" else "📱 Point", !sky.manual) {
                sky.manual = !sky.manual
                Sky.setPref("manual", sky.manual)
                show(0)
            })
        }
        r1.addView(chip("✦ Lines", sky.lines) {
            sky.lines = !sky.lines
            Sky.setPref("lines", sky.lines)
            show(0)
        })
        r1.addView(chip("🔴 Night", sky.red) {
            sky.red = !sky.red
            Sky.setPref("red", sky.red)
            show(0)
        })
        top.addView(hscroll(r1))
        val r2 = hbox()
        r2.addView(chip("−1 h", false) { travel(-60) })
        r2.addView(chip(if (Sky.offsetMin == 0L) "● Now" else "Now", Sky.offsetMin == 0L) { travel(0) })
        r2.addView(chip("+1 h", false) { travel(60) })
        r2.addView(chip("+1 day", false) { travel(24 * 60) })
        top.addView(hscroll(r2))
        f.addView(top, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.TOP))

        val tb = label("", 14f, 0xFF1A1200.toInt(), true)
        tb.background = rounded(C.ACCENT2, dpf(16f))
        tb.setPadding(dp(14), dp(8), dp(14), dp(8))
        tb.setOnClickListener {
            sky.target = null
            updateTarget()
            sky.invalidate()
        }
        targetBar = tb
        f.addView(tb, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER_HORIZONTAL or Gravity.TOP).apply { topMargin = dp(132) })
        updateTarget()

        val card = vbox()
        card.background = rounded(0xE60E1630.toInt(), dpf(20f))
        card.setPadding(dp(16), dp(12), dp(16), dp(12))
        infoCard = card
        f.addView(card, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM).apply { setMargins(dp(10), 0, dp(10), dp(10)) })
        showInfo(null)
        updateHeader()

        if (!sky.manual && Sky.pref("hint_point", true)) {
            Sky.setPref("hint_point", false)
            toast("Hold the phone up to the sky and move it around")
        }
        return f
    }

    private fun travel(min: Long) {
        Sky.offsetMin = if (min == 0L) 0L else Sky.offsetMin + min
        Sky.update()
        show(0)
    }

    private val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val dayFmt = SimpleDateFormat("EEE d MMM, HH:mm", Locale.getDefault())

    private fun updateHeader() {
        val t = Sky.now()
        val time = if (Sky.offsetMin == 0L) "Now ${timeFmt.format(Date(t))}" else "⏱ " + dayFmt.format(Date(t))
        skyHeader?.text = "📍 ${Sky.place}  ·  $time"
    }

    private fun updateTarget() {
        val t = sky.target
        val tb = targetBar ?: return
        if (t == null) {
            tb.visibility = View.GONE
        } else {
            tb.visibility = View.VISIBLE
            tb.text = "🎯 ${t.name}" + (if (t.alt < 0) " (below horizon)" else "") + "   ✕"
        }
    }

    private fun where(b: Body): String =
        if (b.alt >= 0) "↑ ${b.alt.roundToInt()}° high · ${Astro.compass(b.az)}" else "Below the horizon (${Astro.compass(b.az)})"

    private fun showInfo(b: Body?) {
        val card = infoCard ?: return
        card.removeAllViews()
        if (b == null) {
            card.addView(label("Point the circle at a bright dot, or tap it", 14f, C.TEXT, true))
            val p = Sky.planets.filter { it.alt > 5 && it.mag < 2 }.sortedBy { it.mag }
            card.addView(label(
                if (p.isEmpty()) "No bright planets are up right now. Check the Tonight tab."
                else "Up now: " + p.joinToString(", ") { "${it.name} (${Astro.compass(it.az)})" },
                12f, C.SUB).lin(t = dp(4)))
            return
        }
        val row = hbox()
        row.addView(label(b.icon, 22f).lin(WRAP, WRAP, r = dp(10)))
        val mid = vbox()
        mid.addView(label(b.name, 18f, C.TEXT, true))
        mid.addView(label(b.kindName + "  ·  " + where(b), 12f, C.SUB))
        row.addView(mid.lin(0, WRAP, 1f))
        row.addView(label("ⓘ", 20f, C.ACCENT).apply { setOnClickListener { details(b) } })
        card.addView(row)
        if (b.fact.isNotEmpty()) card.addView(label(b.fact, 13f, C.TEXT).apply { maxLines = 2 }.lin(t = dp(6)))
    }

    /** Full information + rise/set + "find it". */
    fun details(b: Body) {
        val body = vbox()
        body.addView(label("${b.icon}  ${b.kindName}", 14f, C.SUB))
        body.addView(label(where(b), 15f, C.TEXT, true).lin(t = dp(6)))
        if (b.kind == 3) {
            val ph = Sky.phase
            body.addView(resultRow("Phase", "${ph.emoji} ${ph.name}"))
            body.addView(resultRow("Lit", "${(ph.lit * 100).roundToInt()} %"))
            body.addView(resultRow("Age", String.format(Locale.US, "%.1f days", ph.age)))
        }
        if (b.kind != 4) {
            body.addView(resultRow("Brightness", String.format(Locale.US, "magnitude %.1f", b.mag)))
            val dist = when (b.kind) {
                1 -> String.format(Locale.US, "%.2f AU · %.0f light-minutes", b.eq.dist, b.eq.dist * 8.317)
                else -> b.distance
            }
            if (dist.isNotEmpty()) body.addView(resultRow("Distance", dist))
            val (r, s) = Sky.riseSet(b)
            body.addView(resultRow("Rises", r?.let { timeFmt.format(Date(it)) } ?: if (b.alt > 0) "stays up" else "—"))
            body.addView(resultRow("Sets", s?.let { timeFmt.format(Date(it)) } ?: if (b.alt > 0) "stays up" else "—"))
        }
        if (b.fact.isNotEmpty()) body.addView(label(b.fact, 14f, C.TEXT).lin(t = dp(8)))
        var dlg: AlertDialog? = null
        body.addView(pill("🎯  Find it in the sky") {
            dlg?.dismiss()
            sky.lookAt(b)
            show(0)
        }.lin(t = dp(12)))
        dlg = sheet("${b.icon} ${b.name}", body)
    }

    // ===================================================================== 🌙 TONIGHT

    private fun tonightTab(): View {
        Sky.update()
        val (sv, col) = page()
        col.addView(header("Tonight", "📍 ${Sky.place} · " + SimpleDateFormat("EEEE d MMMM", Locale.getDefault()).format(Date(Sky.now()))))
        col.getChildAt(0).setOnClickListener { choosePlace() }

        // Moon
        val ph = Sky.phase
        val mc = card()
        val mr = hbox()
        val mv = object : View(this) {
            override fun onDraw(c: Canvas) {
                MoonDraw.draw(c, width / 2f, height / 2f, width / 2f - dp(4), ph, false)
            }
        }
        mr.addView(mv, LinearLayout.LayoutParams(dp(84), dp(84)).apply { rightMargin = dp(16) })
        val mi = vbox()
        mi.addView(label(ph.name, 19f, C.TEXT, true))
        mi.addView(label("${(ph.lit * 100).roundToInt()} % lit · ${String.format(Locale.US, "%.1f", ph.age)} days old", 13f, C.SUB))
        val (mrise, mset) = Sky.riseSet(Sky.moon)
        mi.addView(label("Rises ${mrise?.let { timeFmt.format(Date(it)) } ?: "—"} · sets ${mset?.let { timeFmt.format(Date(it)) } ?: "—"}", 13f, C.SUB))
        mi.addView(label(where(Sky.moon), 13f, C.ACCENT2, true))
        mr.addView(mi.lin(0, WRAP, 1f))
        mc.addView(mr)
        mc.setOnClickListener { details(Sky.moon) }
        col.addView(mc)

        // Sun and darkness
        val sc = card()
        val (srise, sset) = Sky.riseSet(Sky.sun)
        sc.addView(label("☀️  Sun", 16f, C.TEXT, true))
        sc.addView(resultRow("Sunset", sset?.let { timeFmt.format(Date(it)) } ?: "—"))
        Astro.sunCross(Sky.jd, Sky.lat, Sky.lon, -18.0)?.let {
            sc.addView(resultRow("Fully dark from", timeFmt.format(Date(Astro.millis(it))), C.ACCENT))
        }
        sc.addView(resultRow("Sunrise", srise?.let { timeFmt.format(Date(it)) } ?: "—"))
        col.addView(sc)

        // planets
        col.addView(section("PLANETS"))
        val darkJd = Astro.sunCross(Sky.jd, Sky.lat, Sky.lon, -12.0) ?: Sky.jd
        val pc = card()
        for (p in Sky.planets.sortedBy { it.mag }) {
            val hz = Astro.horiz(Sky.posFn(p)(darkJd), darkJd, Sky.lat, Sky.lon)
            val (r, s) = Sky.riseSet(p)
            val line1 = when {
                p.alt > 0 -> "Up now · ${p.alt.roundToInt()}° in the ${Astro.compassLong(p.az)}"
                r != null -> "Rises at ${timeFmt.format(Date(r))} in the ${Astro.compassLong(Astro.horiz(Sky.posFn(p)(Astro.jd(r)), Astro.jd(r), Sky.lat, Sky.lon).az)}"
                else -> "Below the horizon"
            }
            val good = hz.alt > 10 && p.mag < 3
            val row = hbox()
            row.background = ripple(C.CARD, 12f)
            row.setPadding(0, dp(8), 0, dp(8))
            row.addView(label(p.icon, 22f, p.color).lin(dp(36), WRAP))
            val mid = vbox()
            mid.addView(label(p.name + if (good) "  ✅ good tonight" else "", 15f, C.TEXT, true))
            mid.addView(label(line1 + (s?.let { " · sets ${timeFmt.format(Date(it))}" } ?: ""), 12f, C.SUB))
            if (p.mag >= 5) mid.addView(label("Needs binoculars", 11f, C.SUB))
            row.addView(mid.lin(0, WRAP, 1f))
            row.addView(label("›", 20f, C.SUB))
            row.setOnClickListener { details(p) }
            pc.addView(row)
        }
        col.addView(pc)

        // bright stars up now
        col.addView(section("BRIGHT STARS UP NOW"))
        val stc = card()
        val up = Catalog.stars.filter { it.alt > 15 }.sortedBy { it.mag }.take(6)
        if (up.isEmpty()) stc.addView(label("It is daytime or the sky near you is empty right now.", 13f, C.SUB))
        for (s in up) {
            val row = hbox()
            row.setPadding(0, dp(6), 0, dp(6))
            row.background = ripple(C.CARD, 12f)
            row.addView(label("⭐", 16f).lin(dp(32), WRAP))
            row.addView(label(s.name, 15f, C.TEXT, true).lin(0, WRAP, 1f))
            row.addView(label("${s.alt.roundToInt()}° ${Astro.compass(s.az)}", 13f, C.SUB))
            row.setOnClickListener { details(s) }
            stc.addView(row)
        }
        col.addView(stc)

        val tip = card(0xFF141D3D.toInt())
        tip.addView(label("💡 For the best view", 14f, C.TEXT, true))
        tip.addView(label("Give your eyes 15 minutes in the dark, and switch on 🔴 Night mode: red light keeps your night vision. " +
            "Planets shine steadily; stars twinkle.", 13f, C.SUB).lin(t = dp(4)))
        col.addView(tip)
        return sv
    }

    // ===================================================================== ✨ EXPLORE

    private fun exploreTab(): View {
        Sky.update()
        val (sv, col) = page()
        col.addView(header("Explore", "Planets, constellations and the brightest stars"))
        val search = input("🔍  Search: Jupiter, Orion, Sirius…")
        col.addView(search.lin(l = dp(16), r = dp(16)))
        val list = vbox()
        col.addView(list)
        fun fill(q: String) {
            list.removeAllViews()
            val ql = q.trim().lowercase()
            val groups = listOf(
                "SOLAR SYSTEM" to Sky.solar,
                "CONSTELLATIONS" to Catalog.constellations,
                "STARS" to Catalog.stars.sortedBy { it.mag }
            )
            for ((title, items) in groups) {
                val found = items.filter { ql.isEmpty() || it.name.lowercase().contains(ql) || it.con.lowercase().contains(ql) }
                if (found.isEmpty()) continue
                list.addView(section(title))
                val c = card()
                for (b in found) {
                    val row = hbox()
                    row.setPadding(0, dp(7), 0, dp(7))
                    row.background = ripple(C.CARD, 12f)
                    row.addView(label(b.icon, 18f, if (b.kind == 1) b.color else C.TEXT).lin(dp(34), WRAP))
                    val mid = vbox()
                    mid.addView(label(b.name, 15f, C.TEXT, true))
                    mid.addView(label(if (b.kind == 0) b.con else b.kindName, 12f, C.SUB))
                    row.addView(mid.lin(0, WRAP, 1f))
                    row.addView(label(if (b.alt >= 0) "↑ ${b.alt.roundToInt()}°" else "set", 13f, if (b.alt >= 0) C.GREEN else C.SUB, true))
                    row.setOnClickListener { details(b) }
                    c.addView(row)
                }
                list.addView(c)
            }
        }
        search.doAfterTextChanged { fill(it?.toString() ?: "") }
        fill("")
        return sv
    }

    // ===================================================================== location

    private val cities = listOf(
        Triple("Kathmandu", 27.7172, 85.3240), Triple("Pokhara", 28.2096, 83.9856), Triple("Biratnagar", 26.4525, 87.2718),
        Triple("Bhairahawa", 27.5047, 83.4500), Triple("Nepalgunj", 28.0500, 81.6167), Triple("Delhi", 28.6139, 77.2090),
        Triple("Dubai", 25.2048, 55.2708), Triple("Doha", 25.2854, 51.5310), Triple("Kuala Lumpur", 3.1390, 101.6869),
        Triple("Seoul", 37.5665, 126.9780), Triple("Tokyo", 35.6762, 139.6503), Triple("Sydney", -33.8688, 151.2093),
        Triple("London", 51.5074, -0.1278), Triple("New York", 40.7128, -74.0060)
    )

    private fun choosePlace() {
        val names = listOf("📍 Use my location") + cities.map { it.first }
        AlertDialog.Builder(this)
            .setTitle("Where are you?")
            .setItems(names.toTypedArray()) { _, i ->
                if (i == 0) askLocation(force = true) else {
                    val c = cities[i - 1]
                    Sky.setPlace(c.first, c.second, c.third)
                    afterPlace()
                }
            }
            .show()
    }

    private fun afterPlace() {
        updateDeclination()
        Sky.update()
        show(current)
    }

    private fun updateDeclination() {
        sky.declination = try {
            GeomagneticField(Sky.lat.toFloat(), Sky.lon.toFloat(), 1000f, System.currentTimeMillis()).declination.toDouble()
        } catch (_: Exception) {
            0.0
        }
    }

    private fun askLocation(force: Boolean = false) {
        val ok = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (ok) {
            useLocation()
            return
        }
        if (force || !Sky.pref("asked_loc", false)) {
            Sky.setPref("asked_loc", true)
            requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), 9)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 9 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) useLocation()
        else if (requestCode == 9) toast("Using ${Sky.place}. Tap 📍 to choose your city.")
    }

    private fun useLocation() {
        val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
        var best: Location? = null
        for (p in listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER)) {
            val l = (try { lm.getLastKnownLocation(p) } catch (_: Exception) { null }) ?: continue
            if (best == null || l.time > best.time) best = l
        }
        val b = best
        if (b != null) {
            setFrom(b)
            return
        }
        // nothing cached: ask once for a fresh fix
        try {
            val provider = if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) LocationManager.NETWORK_PROVIDER else LocationManager.GPS_PROVIDER
            val l = object : LocationListener {
                override fun onLocationChanged(loc: Location) {
                    lm.removeUpdates(this)
                    setFrom(loc)
                }
                @Deprecated("Deprecated in Java")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                override fun onProviderEnabled(provider: String) {}
                override fun onProviderDisabled(provider: String) {}
            }
            lm.requestLocationUpdates(provider, 0L, 0f, l, Looper.getMainLooper())
        } catch (_: Exception) {
        }
    }

    private fun setFrom(l: Location) {
        Sky.setPlace("My location", l.latitude, l.longitude)
        afterPlace()
    }
}
