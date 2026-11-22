package com.yogi.sky

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Right ascension and declination in degrees (RA 0..360). [dist] in AU (or km for the Moon). */
class Eq(val ra: Double, val dec: Double, val dist: Double = 0.0)

/** Altitude above the horizon and azimuth from north through east, in degrees. */
class Horiz(val alt: Double, val az: Double)

/**
 * Astronomy maths. Accuracy is a few arc-minutes for the Sun and planets (JPL Keplerian elements,
 * valid 1800–2050) and about 0.3° for the Moon. That is far better than the eye needs.
 */
object Astro {
    const val RAD = PI / 180.0

    fun jd(millis: Long): Double = millis / 86_400_000.0 + 2440587.5
    fun millis(jd: Double): Long = ((jd - 2440587.5) * 86_400_000.0).toLong()
    fun norm(x: Double): Double = ((x % 360.0) + 360.0) % 360.0

    /** Greenwich mean sidereal time, degrees. */
    fun gmst(jd: Double): Double {
        val t = (jd - 2451545.0) / 36525.0
        return norm(280.46061837 + 360.98564736629 * (jd - 2451545.0) + 0.000387933 * t * t)
    }

    fun obliquity(jd: Double): Double = 23.439291 - 0.0130042 * (jd - 2451545.0) / 36525.0

    fun eclToEq(lam: Double, bet: Double, eps: Double, dist: Double = 0.0): Eq {
        val l = lam * RAD
        val b = bet * RAD
        val e = eps * RAD
        val x = cos(b) * cos(l)
        val y = cos(e) * cos(b) * sin(l) - sin(e) * sin(b)
        val z = sin(e) * cos(b) * sin(l) + cos(e) * sin(b)
        return Eq(norm(atan2(y, x) / RAD), asin(z.coerceIn(-1.0, 1.0)) / RAD, dist)
    }

    fun horiz(eq: Eq, jd: Double, lat: Double, lon: Double): Horiz {
        val h = (gmst(jd) + lon - eq.ra) * RAD
        val d = eq.dec * RAD
        val p = lat * RAD
        val sinAlt = sin(p) * sin(d) + cos(p) * cos(d) * cos(h)
        val alt = asin(sinAlt.coerceIn(-1.0, 1.0))
        val az = atan2(-cos(d) * sin(h), sin(d) * cos(p) - cos(d) * sin(p) * cos(h))
        return Horiz(alt / RAD, norm(az / RAD))
    }

    // ---------------- Sun

    fun sunLon(jd: Double): Double {
        val d = jd - 2451545.0
        val l = norm(280.460 + 0.9856474 * d)
        val g = norm(357.528 + 0.9856003 * d) * RAD
        return norm(l + 1.915 * sin(g) + 0.020 * sin(2 * g))
    }

    fun sun(jd: Double): Eq {
        val d = jd - 2451545.0
        val g = norm(357.528 + 0.9856003 * d) * RAD
        val r = 1.00014 - 0.01671 * cos(g) - 0.00014 * cos(2 * g)
        return eclToEq(sunLon(jd), 0.0, obliquity(jd), r)
    }

    // ---------------- Moon (short series)

    /** Ecliptic longitude, latitude (degrees) and distance (km). */
    fun moonEcl(jd: Double): Triple<Double, Double, Double> {
        val t = (jd - 2451545.0) / 36525.0
        fun s(a: Double) = sin(norm(a) * RAD)
        fun c(a: Double) = cos(norm(a) * RAD)
        val lam = 218.32 + 481267.881 * t +
            6.29 * s(135.0 + 477198.87 * t) - 1.27 * s(259.3 - 413335.36 * t) +
            0.66 * s(235.7 + 890534.22 * t) + 0.21 * s(269.9 + 954397.74 * t) -
            0.19 * s(357.5 + 35999.05 * t) - 0.11 * s(186.5 + 966404.03 * t)
        val bet = 5.13 * s(93.3 + 483202.02 * t) + 0.28 * s(228.2 + 960400.89 * t) -
            0.28 * s(318.3 + 6003.15 * t) - 0.17 * s(217.6 - 407332.21 * t)
        val par = 0.9508 + 0.0518 * c(134.9 + 477198.85 * t) + 0.0095 * c(259.2 - 413335.38 * t) +
            0.0078 * c(235.7 + 890534.23 * t) + 0.0028 * c(269.9 + 954397.70 * t)
        val dist = 6378.14 / sin(par * RAD)
        return Triple(norm(lam), bet, dist)
    }

    fun moon(jd: Double): Eq {
        val (l, b, d) = moonEcl(jd)
        return eclToEq(l, b, obliquity(jd), d)
    }

    /** 0..1 lit, waxing?, age in days, phase name. */
    class Phase(val lit: Double, val waxing: Boolean, val age: Double, val name: String, val emoji: String)

    fun moonPhase(jd: Double): Phase {
        val (ml, mb, _) = moonEcl(jd)
        val sl = sunLon(jd)
        val diff = norm(ml - sl)
        val e = Math.acos((cos(mb * RAD) * cos((ml - sl) * RAD)).coerceIn(-1.0, 1.0))
        val lit = (1 - cos(e)) / 2
        val (name, emoji) = when {
            diff < 8 || diff > 352 -> "New Moon" to "🌑"
            diff < 82 -> "Waxing crescent" to "🌒"
            diff < 98 -> "First quarter" to "🌓"
            diff < 172 -> "Waxing gibbous" to "🌔"
            diff < 188 -> "Full Moon" to "🌕"
            diff < 262 -> "Waning gibbous" to "🌖"
            diff < 278 -> "Last quarter" to "🌗"
            else -> "Waning crescent" to "🌘"
        }
        return Phase(lit, diff < 180, diff / 360.0 * 29.530588, name, emoji)
    }

    // ---------------- planets (JPL "Approximate Positions of the Planets", 1800–2050)

    class Elements(
        val a: Double, val e: Double, val i: Double, val l: Double, val w: Double, val o: Double,
        val da: Double, val de: Double, val di: Double, val dl: Double, val dw: Double, val dO: Double
    )

    val MERCURY = Elements(0.38709927, 0.20563593, 7.00497902, 252.25032350, 77.45779628, 48.33076593,
        0.00000037, 0.00001906, -0.00594749, 149472.67411175, 0.16047689, -0.12534081)
    val VENUS = Elements(0.72333566, 0.00677672, 3.39467605, 181.97909950, 131.60246718, 76.67984255,
        0.00000390, -0.00004107, -0.00078890, 58517.81538729, 0.00268329, -0.27769418)
    val EARTH = Elements(1.00000261, 0.01671123, -0.00001531, 100.46457166, 102.93768193, 0.0,
        0.00000562, -0.00004392, -0.01294668, 35999.37244981, 0.32327364, 0.0)
    val MARS = Elements(1.52371034, 0.09339410, 1.84969142, -4.55343205, -23.94362959, 49.55953891,
        0.00001847, 0.00007882, -0.00813131, 19140.30268499, 0.44441088, -0.29257343)
    val JUPITER = Elements(5.20288700, 0.04838624, 1.30439695, 34.39644051, 14.72847983, 100.47390909,
        -0.00011607, -0.00013253, -0.00183714, 3034.74612775, 0.21252668, 0.20469106)
    val SATURN = Elements(9.53667594, 0.05386179, 2.48599187, 49.95424423, 92.59887831, 113.66242448,
        -0.00125060, -0.00050991, 0.00193609, 1222.49362201, -0.41897216, -0.28867794)
    val URANUS = Elements(19.18916464, 0.04725744, 0.77263783, 313.23810451, 170.95427630, 74.01692503,
        -0.00196176, -0.00004397, -0.00242939, 428.48202785, 0.40805281, 0.04240589)
    val NEPTUNE = Elements(30.06992276, 0.00859048, 1.77004347, -55.12002969, 44.96476227, 131.78422574,
        0.00026291, 0.00005105, 0.00035372, 218.45945325, -0.32241464, -0.00508664)

    /** Heliocentric ecliptic x, y, z in AU. */
    fun helio(p: Elements, jd: Double): DoubleArray {
        val t = (jd - 2451545.0) / 36525.0
        val a = p.a + p.da * t
        val e = p.e + p.de * t
        val i = (p.i + p.di * t) * RAD
        val l = p.l + p.dl * t
        val w = p.w + p.dw * t
        val o = p.o + p.dO * t
        val om = (w - o) * RAD
        val node = o * RAD
        var m = norm(l - w)
        if (m > 180) m -= 360
        val mr = m * RAD
        var ea = mr + e * sin(mr)
        for (k in 0 until 8) {
            val d = (ea - e * sin(ea) - mr) / (1 - e * cos(ea))
            ea -= d
            if (abs(d) < 1e-10) break
        }
        val xp = a * (cos(ea) - e)
        val yp = a * sqrt(1 - e * e) * sin(ea)
        val x = (cos(om) * cos(node) - sin(om) * sin(node) * cos(i)) * xp + (-sin(om) * cos(node) - cos(om) * sin(node) * cos(i)) * yp
        val y = (cos(om) * sin(node) + sin(om) * cos(node) * cos(i)) * xp + (-sin(om) * sin(node) + cos(om) * cos(node) * cos(i)) * yp
        val z = (sin(om) * sin(i)) * xp + (cos(om) * sin(i)) * yp
        return doubleArrayOf(x, y, z)
    }

    fun planet(p: Elements, jd: Double): Eq {
        val pl = helio(p, jd)
        val ea = helio(EARTH, jd)
        val x = pl[0] - ea[0]
        val y = pl[1] - ea[1]
        val z = pl[2] - ea[2]
        val dist = sqrt(x * x + y * y + z * z)
        val lam = atan2(y, x) / RAD
        val bet = atan2(z, sqrt(x * x + y * y)) / RAD
        return eclToEq(lam, bet, 23.43928, dist)
    }

    /** Sun–planet distance (AU), for the brightness estimate. */
    fun sunDist(p: Elements, jd: Double): Double {
        val h = helio(p, jd)
        return sqrt(h[0] * h[0] + h[1] * h[1] + h[2] * h[2])
    }

    // ---------------- rising and setting

    /**
     * Next rise and set within 24 h after [jd0] for a body whose position is [pos].
     * [h0] = altitude that counts as "on the horizon" (−0.83° Sun, +0.13° Moon, −0.57° stars/planets).
     */
    fun riseSet(jd0: Double, lat: Double, lon: Double, h0: Double, topoMoon: Boolean, pos: (Double) -> Eq): Pair<Double?, Double?> {
        fun alt(j: Double): Double {
            var a = horiz(pos(j), j, lat, lon).alt
            if (topoMoon) a -= 0.95 * cos(a * RAD)
            return a - h0
        }
        var rise: Double? = null
        var set: Double? = null
        val step = 10.0 / 1440.0
        var j = jd0
        var prev = alt(j)
        while (j < jd0 + 1.0 && (rise == null || set == null)) {
            val nj = j + step
            val cur = alt(nj)
            if (prev < 0 && cur >= 0 && rise == null) rise = j + step * (-prev / (cur - prev))
            if (prev >= 0 && cur < 0 && set == null) set = j + step * (prev / (prev - cur))
            prev = cur
            j = nj
        }
        return rise to set
    }

    /** When the Sun next crosses [deg] going down (e.g. −18 = full darkness). */
    fun sunCross(jd0: Double, lat: Double, lon: Double, deg: Double): Double? =
        riseSet(jd0, lat, lon, deg, false) { sun(it) }.second

    fun compass(az: Double): String =
        arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")[(((az + 22.5) % 360) / 45).toInt().coerceIn(0, 7)]

    fun compassLong(az: Double): String =
        arrayOf("north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west")[(((az + 22.5) % 360) / 45).toInt().coerceIn(0, 7)]
}
