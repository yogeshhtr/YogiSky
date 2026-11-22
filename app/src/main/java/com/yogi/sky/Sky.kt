package com.yogi.sky

import android.content.Context
import android.content.SharedPreferences
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Anything drawn in the sky. kind: 0 star · 1 planet · 2 Sun · 3 Moon · 4 constellation (label only). */
class Body(
    val id: String,
    val name: String,
    val kind: Int,
    var mag: Double,
    val color: Int,
    var eq: Eq,
    val con: String = "",
    val distance: String = "",
    val fact: String = ""
) {
    var alt = 0.0
    var az = 0.0
    val icon: String
        get() = when (kind) {
            0 -> "⭐"
            1 -> when (id) {
                "mercury" -> "☿"
                "venus" -> "♀"
                "mars" -> "♂"
                "jupiter" -> "♃"
                "saturn" -> "♄"
                "uranus" -> "⛢"
                else -> "♆"
            }
            2 -> "☀️"
            3 -> "🌙"
            else -> "✨"
        }
    val kindName: String
        get() = when (kind) {
            0 -> "Star · $con"
            1 -> "Planet"
            2 -> "Our star"
            3 -> "Earth's moon"
            else -> "Constellation"
        }
}

object Catalog {
    private val W = 0xFFEAF2FF.toInt()
    private val B = 0xFFB9D2FF.toInt()
    private val Y = 0xFFFFF1C9.toInt()
    private val O = 0xFFFFD2A1.toInt()
    private val R = 0xFFFFB08A.toInt()

    // name | RA h | RA m | Dec ° | mag | colour | constellation | distance (light-years) | fact
    private val raw = listOf(
        "Sirius|6|45.1|-16.72|-1.46|W|Canis Major|8.6|The brightest star of the night sky, and one of our close neighbours.",
        "Canopus|6|24.0|-52.70|-0.74|W|Carina|310|The second-brightest star. From Nepal it skims low over the southern horizon.",
        "Rigil Kentaurus|14|39.6|-60.83|-0.27|Y|Centaurus|4.37|Alpha Centauri: the nearest star system to the Sun.",
        "Arcturus|14|15.7|19.18|-0.05|O|Boötes|37|An orange giant. Follow the arc of the Big Dipper's handle to find it.",
        "Vega|18|36.9|38.78|0.03|W|Lyra|25|A corner of the Summer Triangle. In 12,000 years it will be our pole star.",
        "Capella|5|16.7|46.00|0.08|Y|Auriga|43|Really four stars: two yellow giants and two red dwarfs.",
        "Rigel|5|14.5|-8.20|0.13|B|Orion|860|Orion's blue-white knee, a supergiant about 100,000 times brighter than the Sun.",
        "Procyon|7|39.3|5.22|0.34|W|Canis Minor|11.5|The Little Dog star. It rises just before Sirius.",
        "Achernar|1|37.7|-57.24|0.46|B|Eridanus|139|It spins so fast that it is squashed into an egg shape.",
        "Betelgeuse|5|55.2|7.41|0.50|R|Orion|550|A red supergiant near the end of its life; one day it will explode as a supernova.",
        "Hadar|14|3.8|-60.37|0.61|B|Centaurus|390|The pointer star next to Alpha Centauri.",
        "Altair|19|50.8|8.87|0.77|W|Aquila|16.7|Spins once in about 9 hours. Part of the Summer Triangle.",
        "Acrux|12|26.6|-63.10|0.76|B|Crux|320|The brightest star of the Southern Cross.",
        "Aldebaran|4|35.9|16.51|0.86|O|Taurus|65|The red eye of the Bull, in front of the Hyades cluster.",
        "Antares|16|29.4|-26.43|0.96|R|Scorpius|550|'Rival of Mars': the red heart of the Scorpion, 700 times wider than the Sun.",
        "Spica|13|25.2|-11.16|0.97|B|Virgo|250|Two hot blue stars orbiting each other every four days.",
        "Pollux|7|45.3|28.03|1.14|O|Gemini|34|An orange giant with a known planet.",
        "Fomalhaut|22|57.6|-29.62|1.16|W|Piscis Austrinus|25|The lonely bright star of autumn evenings.",
        "Deneb|20|41.4|45.28|1.25|W|Cygnus|2600|One of the most powerful stars the eye can see; the tail of the Swan.",
        "Mimosa|12|47.7|-59.69|1.25|B|Crux|280|The left arm of the Southern Cross.",
        "Regulus|10|8.4|11.97|1.35|B|Leo|79|The heart of the Lion.",
        "Adhara|6|58.6|-28.97|1.50|B|Canis Major|430|",
        "Castor|7|34.6|31.89|1.58|W|Gemini|51|Six stars in one system.",
        "Shaula|17|33.6|-37.10|1.62|B|Scorpius|570|The Scorpion's sting.",
        "Gacrux|12|31.2|-57.11|1.63|R|Crux|88|The top of the Southern Cross: a red giant.",
        "Bellatrix|5|25.1|6.35|1.64|B|Orion|250|Orion's left shoulder.",
        "Elnath|5|26.3|28.61|1.65|B|Taurus|130|The tip of the Bull's horn.",
        "Miaplacidus|9|13.2|-69.72|1.67|W|Carina|113|",
        "Alnilam|5|36.2|-1.20|1.69|B|Orion|2000|The middle star of Orion's Belt.",
        "Alnair|22|8.2|-46.96|1.73|B|Grus|101|",
        "Alnitak|5|40.8|-1.94|1.77|B|Orion|1200|The left star of the Belt, next to the Horsehead Nebula.",
        "Alioth|12|54.0|55.96|1.77|W|Ursa Major|83|",
        "Dubhe|11|3.7|61.75|1.79|O|Ursa Major|123|With Merak it points to Polaris, the North Star.",
        "Mirfak|3|24.3|49.86|1.79|Y|Perseus|510|",
        "Wezen|7|8.4|-26.39|1.83|Y|Canis Major|1600|",
        "Sargas|17|37.3|-43.00|1.86|Y|Scorpius|300|",
        "Kaus Australis|18|24.2|-34.38|1.85|B|Sagittarius|143|The bottom of the 'Teapot'.",
        "Alkaid|13|47.5|49.31|1.86|B|Ursa Major|104|The end of the Big Dipper's handle.",
        "Menkalinan|5|59.5|44.95|1.90|W|Auriga|81|",
        "Atria|16|48.7|-69.03|1.91|O|Triangulum Australe|391|",
        "Alhena|6|37.7|16.40|1.93|W|Gemini|109|",
        "Peacock|20|25.6|-56.74|1.94|B|Pavo|179|",
        "Polaris|2|31.8|89.26|1.98|Y|Ursa Minor|433|The North Star. It hardly moves, and its height above the horizon equals your latitude.",
        "Mirzam|6|22.7|-17.96|1.98|B|Canis Major|500|'The announcer': it rises just before Sirius.",
        "Alphard|9|27.6|-8.66|1.98|O|Hydra|177|'The solitary one', alone in an empty part of the sky.",
        "Hamal|2|7.2|23.46|2.00|O|Aries|66|",
        "Diphda|0|43.6|-17.99|2.04|O|Cetus|96|",
        "Algieba|10|20.0|19.84|2.08|O|Leo|130|A beautiful double star in a small telescope.",
        "Nunki|18|55.3|-26.30|2.05|B|Sagittarius|228|",
        "Alpheratz|0|8.4|29.09|2.06|B|Andromeda|97|Shared by Andromeda and the Great Square of Pegasus.",
        "Mirach|1|9.7|35.62|2.05|R|Andromeda|197|Two stars up from it lies the Andromeda Galaxy, 2.5 million light-years away.",
        "Saiph|5|47.8|-9.67|2.06|B|Orion|650|Orion's right knee.",
        "Kochab|14|50.7|74.16|2.08|O|Ursa Minor|131|",
        "Rasalhague|17|34.9|12.56|2.08|W|Ophiuchus|49|",
        "Almach|2|3.9|42.33|2.10|O|Andromeda|350|",
        "Algol|3|8.2|40.96|2.12|B|Perseus|90|The 'Demon Star': it dims every 2.87 days as its partner passes in front.",
        "Denebola|11|49.1|14.57|2.14|W|Leo|36|The Lion's tail.",
        "Mizar|13|23.9|54.93|2.23|W|Ursa Major|83|Its faint companion Alcor was an old eyesight test.",
        "Mintaka|5|32.0|-0.30|2.23|B|Orion|1200|The right star of Orion's Belt; it sits almost exactly on the celestial equator.",
        "Sadr|20|22.2|40.26|2.23|Y|Cygnus|1800|The centre of the Northern Cross.",
        "Schedar|0|40.5|56.54|2.24|O|Cassiopeia|228|",
        "Eltanin|17|56.6|51.49|2.24|O|Draco|154|The Dragon's eye.",
        "Caph|0|9.2|59.15|2.28|W|Cassiopeia|55|",
        "Dschubba|16|0.3|-22.62|2.29|B|Scorpius|400|",
        "Larawag|16|50.2|-34.29|2.29|O|Scorpius|64|",
        "Merak|11|1.8|56.38|2.37|W|Ursa Major|79|",
        "Enif|21|44.2|9.88|2.39|O|Pegasus|690|The nose of the winged horse.",
        "Scheat|23|3.8|28.08|2.42|R|Pegasus|196|",
        "Phecda|11|53.8|53.69|2.44|W|Ursa Major|83|",
        "Alderamin|21|18.6|62.59|2.45|W|Cepheus|49|",
        "Navi|0|56.7|60.72|2.47|B|Cassiopeia|550|The middle star of the 'W'.",
        "Aljanah|20|46.2|33.97|2.48|O|Cygnus|72|",
        "Markab|23|4.8|15.21|2.48|W|Pegasus|133|",
        "Menkar|3|2.3|4.09|2.54|R|Cetus|250|",
        "Zosma|11|14.1|20.52|2.56|W|Leo|58|",
        "Unukalhai|15|44.3|6.43|2.63|O|Serpens|74|",
        "Ruchbah|1|25.8|60.24|2.68|W|Cassiopeia|99|",
        "Imai|12|15.1|-58.75|2.79|B|Crux|345|",
        "Algenib|0|13.2|15.18|2.83|B|Pegasus|390|",
        "Fawaris|19|45.0|45.13|2.87|W|Cygnus|165|",
        "Alcyone|3|47.5|24.11|2.87|B|Taurus|440|The brightest of the Pleiades, the Seven Sisters star cluster.",
        "Albireo|19|30.7|27.96|3.05|O|Cygnus|430|In a small telescope, a golden and a blue star side by side.",
        "Megrez|12|15.4|57.03|3.31|W|Ursa Major|81|",
        "Segin|1|54.4|63.67|3.37|B|Cassiopeia|440|",
        "Thuban|14|4.4|64.38|3.65|W|Draco|300|The pole star when the Egyptian pyramids were built."
    )

    val stars: List<Body> = raw.map { line ->
        val p = line.split('|')
        val ra = (p[1].toDouble() + p[2].toDouble() / 60.0) * 15.0
        val col = when (p[5]) { "B" -> B; "Y" -> Y; "O" -> O; "R" -> R; else -> W }
        Body("s:" + p[0], p[0], 0, p[4].toDouble(), col, Eq(ra, p[3].toDouble()), p[6], "${p[7]} light-years", p[8])
    }

    /** Stick figures between named stars. */
    val figures: Map<String, List<Pair<String, String>>> = linkedMapOf(
        "Orion" to listOf("Betelgeuse" to "Bellatrix", "Bellatrix" to "Mintaka", "Betelgeuse" to "Alnitak", "Mintaka" to "Alnilam",
            "Alnilam" to "Alnitak", "Alnitak" to "Saiph", "Mintaka" to "Rigel", "Rigel" to "Saiph"),
        "Big Dipper" to listOf("Dubhe" to "Merak", "Merak" to "Phecda", "Phecda" to "Megrez", "Megrez" to "Dubhe",
            "Megrez" to "Alioth", "Alioth" to "Mizar", "Mizar" to "Alkaid"),
        "Cassiopeia" to listOf("Caph" to "Schedar", "Schedar" to "Navi", "Navi" to "Ruchbah", "Ruchbah" to "Segin"),
        "Southern Cross" to listOf("Acrux" to "Gacrux", "Mimosa" to "Imai"),
        "Cygnus" to listOf("Deneb" to "Sadr", "Sadr" to "Albireo", "Sadr" to "Aljanah", "Sadr" to "Fawaris"),
        "Scorpius" to listOf("Dschubba" to "Antares", "Antares" to "Larawag", "Larawag" to "Sargas", "Sargas" to "Shaula"),
        "Leo" to listOf("Regulus" to "Algieba", "Algieba" to "Zosma", "Zosma" to "Denebola", "Denebola" to "Regulus"),
        "Gemini" to listOf("Castor" to "Pollux", "Pollux" to "Alhena"),
        "Taurus" to listOf("Aldebaran" to "Elnath", "Aldebaran" to "Alcyone"),
        "Canis Major" to listOf("Sirius" to "Mirzam", "Sirius" to "Wezen", "Wezen" to "Adhara"),
        "Pegasus" to listOf("Markab" to "Scheat", "Scheat" to "Alpheratz", "Alpheratz" to "Algenib", "Algenib" to "Markab", "Markab" to "Enif"),
        "Andromeda" to listOf("Alpheratz" to "Mirach", "Mirach" to "Almach"),
        "Perseus" to listOf("Mirfak" to "Algol"),
        "Auriga" to listOf("Capella" to "Menkalinan", "Capella" to "Elnath"),
        "Little Dipper" to listOf("Polaris" to "Kochab"),
        "Summer Triangle" to listOf("Vega" to "Deneb", "Deneb" to "Altair", "Altair" to "Vega")
    )

    private val byName: Map<String, Body> = stars.associateBy { it.name }

    fun star(name: String): Body? = byName[name]

    /** One label per figure, placed at the average direction of its stars. */
    val constellations: List<Body> = figures.map { (name, lines) ->
        val names = lines.flatMap { listOf(it.first, it.second) }.distinct()
        var x = 0.0
        var y = 0.0
        var z = 0.0
        for (n in names) {
            val s = byName[n] ?: continue
            val ra = s.eq.ra * Astro.RAD
            val de = s.eq.dec * Astro.RAD
            x += cos(de) * cos(ra)
            y += cos(de) * sin(ra)
            z += sin(de)
        }
        val r = sqrt(x * x + y * y + z * z).coerceAtLeast(1e-9)
        val eq = Eq(Astro.norm(atan2(y, x) / Astro.RAD), asin(z / r) / Astro.RAD)
        Body("c:$name", name, 4, 9.0, 0xFF7F95D6.toInt(), eq, fact = facts[name] ?: "")
    }

    private val facts: Map<String, String>
        get() = mapOf(
            "Orion" to "The Hunter: three stars in a row make his belt. Easiest in winter evenings.",
            "Big Dipper" to "Seven stars of the Great Bear. The two end stars point to Polaris.",
            "Cassiopeia" to "A big 'W' (or 'M') opposite the Big Dipper around the North Star.",
            "Southern Cross" to "The smallest constellation, low in the south from Nepal in spring.",
            "Cygnus" to "The Swan, also called the Northern Cross, flying along the Milky Way.",
            "Scorpius" to "A real-looking scorpion with red Antares as its heart. Summer evenings.",
            "Leo" to "The Lion: a backwards question mark (the sickle) and a triangle.",
            "Gemini" to "The twins Castor and Pollux, side by side.",
            "Taurus" to "The Bull, with red Aldebaran and the Pleiades cluster.",
            "Canis Major" to "The Great Dog, home of Sirius, the brightest star.",
            "Pegasus" to "The Great Square of the winged horse, in autumn.",
            "Andromeda" to "Home of the Andromeda Galaxy, the farthest thing the naked eye can see.",
            "Perseus" to "The hero, with the blinking 'Demon Star' Algol. Its meteors come every August.",
            "Auriga" to "The Charioteer, a pentagon around bright Capella.",
            "Little Dipper" to "Polaris is the end of its handle.",
            "Summer Triangle" to "Vega, Deneb and Altair: three bright stars high on summer nights."
        )
}

/** Where you are, what time it is, and where everything is right now. */
object Sky {
    private lateinit var sp: SharedPreferences

    var lat = 27.7172
        private set
    var lon = 85.3240
        private set
    var place = "Kathmandu"
        private set
    /** Time travel, in minutes from now. */
    var offsetMin = 0L

    val sun = Body("sun", "Sun", 2, -26.7, 0xFFFFE38A.toInt(), Eq(0.0, 0.0), distance = "8.3 light-minutes",
        fact = "Never look at the Sun directly, and never through binoculars or a telescope.")
    val moon = Body("moon", "Moon", 3, -12.0, 0xFFF2F2E8.toInt(), Eq(0.0, 0.0), distance = "about 384,000 km",
        fact = "The same side always faces us. Its light takes 1.3 seconds to reach your eyes.")

    private val planetData = listOf(
        Triple("mercury", "Mercury", Astro.MERCURY) to Pair(0xFFD6CFC4.toInt(), "Fastest planet: a year lasts 88 days. Look for it low after sunset or before sunrise."),
        Triple("venus", "Venus", Astro.VENUS) to Pair(0xFFFFF5D6.toInt(), "The brightest planet, the 'evening star' or 'morning star'. Its clouds reflect sunlight."),
        Triple("mars", "Mars", Astro.MARS) to Pair(0xFFFF8F66.toInt(), "The red planet. Its colour comes from rusty iron dust."),
        Triple("jupiter", "Jupiter", Astro.JUPITER) to Pair(0xFFFFE8C2.toInt(), "The giant. With binoculars you can see up to four of its moons as tiny dots."),
        Triple("saturn", "Saturn", Astro.SATURN) to Pair(0xFFF5D98B.toInt(), "Even a small telescope shows its rings."),
        Triple("uranus", "Uranus", Astro.URANUS) to Pair(0xFFB8F0F0.toInt(), "An ice giant tipped on its side. Just at the limit of the naked eye in dark skies."),
        Triple("neptune", "Neptune", Astro.NEPTUNE) to Pair(0xFF8FB0FF.toInt(), "The farthest planet; it needs binoculars.")
    )

    val planets: List<Body> = planetData.map { (t, d) ->
        Body(t.first, t.second, 1, 0.0, d.first, Eq(0.0, 0.0), distance = "", fact = d.second)
    }

    val solar: List<Body> get() = listOf(sun, moon) + planets

    /** Everything that is drawn as a point. */
    val points: List<Body> by lazy { listOf(sun, moon) + planets + Catalog.stars }

    var jd = Astro.jd(System.currentTimeMillis())
        private set
    var phase: Astro.Phase = Astro.moonPhase(jd)
        private set

    fun init(ctx: Context) {
        if (::sp.isInitialized) return
        sp = ctx.applicationContext.getSharedPreferences("yogisky", Context.MODE_PRIVATE)
        lat = sp.getFloat("lat", 27.7172f).toDouble()
        lon = sp.getFloat("lon", 85.3240f).toDouble()
        place = sp.getString("place", "Kathmandu") ?: "Kathmandu"
    }

    fun setPlace(name: String, la: Double, lo: Double) {
        lat = la
        lon = lo
        place = name
        sp.edit().putFloat("lat", la.toFloat()).putFloat("lon", lo.toFloat()).putString("place", name).apply()
    }

    fun pref(k: String, d: Boolean): Boolean = if (::sp.isInitialized) sp.getBoolean(k, d) else d
    fun setPref(k: String, v: Boolean) { sp.edit().putBoolean(k, v).apply() }

    fun now(): Long = System.currentTimeMillis() + offsetMin * 60_000L

    /** Moves everything to the current (or time-travelled) moment. */
    fun update() {
        jd = Astro.jd(now())
        sun.eq = Astro.sun(jd)
        moon.eq = Astro.moon(jd)
        phase = Astro.moonPhase(jd)
        moon.mag = -12.7 + 6.0 * (1 - phase.lit)
        for ((i, p) in planets.withIndex()) {
            val el = planetData[i].first.third
            p.eq = Astro.planet(el, jd)
            p.mag = magnitude(p.id, p.eq.dist, Astro.sunDist(el, jd))
        }
        for (b in points) horiz(b)
        for (b in Catalog.constellations) horiz(b)
    }

    private fun horiz(b: Body) {
        val h = Astro.horiz(b.eq, jd, lat, lon)
        b.alt = if (b.kind == 3) h.alt - 0.95 * cos(h.alt * Astro.RAD) else h.alt
        b.az = h.az
    }

    /** Rough brightness from the distances (good enough to size the dots). */
    private fun magnitude(id: String, earth: Double, sun: Double): Double {
        val base = when (id) {
            "mercury" -> -0.4
            "venus" -> -4.4
            "mars" -> -1.5
            "jupiter" -> -9.4
            "saturn" -> -8.9
            "uranus" -> -7.2
            else -> -6.9
        }
        return base + 5 * Math.log10((earth * sun).coerceAtLeast(1e-6))
    }

    fun all(): List<Body> = solar + Catalog.constellations + Catalog.stars

    /** Position function of a body over time (for rise/set). */
    fun posFn(b: Body): (Double) -> Eq = when {
        b === sun -> ({ j: Double -> Astro.sun(j) })
        b === moon -> ({ j: Double -> Astro.moon(j) })
        b.kind == 1 -> {
            val el = planetData[planets.indexOf(b)].first.third
            ({ j: Double -> Astro.planet(el, j) })
        }
        else -> ({ _: Double -> b.eq })
    }

    fun riseSet(b: Body): Pair<Long?, Long?> {
        val h0 = when (b.kind) { 2 -> -0.833; 3 -> 0.125; else -> -0.567 }
        val (r, s) = Astro.riseSet(jd, lat, lon, h0, b.kind == 3, posFn(b))
        return r?.let { Astro.millis(it) } to s?.let { Astro.millis(it) }
    }
}
