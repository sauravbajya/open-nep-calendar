package np.bajra.patro.cal

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/**
 * Offline tithi calculation: tithi = floor((λMoon − λSun) / 12°) + 1, evaluated at
 * sunrise in Kathmandu. Values 1–15 are Shukla Paksha (15 = Purnima), 16–30
 * Krishna Paksha (30 = Aunsi).
 *
 * Moon: Meeus, Astronomical Algorithms ch. 47 (ELP-2000/82 truncated, main
 * longitude terms, ~10" accuracy). Sun: Meeus ch. 25 (~0.01°). The elongation
 * changes ~12°/day, so a 0.01° error moves a tithi boundary by ~1–2 minutes; a
 * result can only differ from a published panchang when a tithi changes within
 * minutes of sunrise, or where the panchang uses a different sunrise definition.
 *
 * Pure functions on primitives: nothing here allocates.
 */
object Tithi {
    const val KTM_LAT = 27.7172
    const val KTM_LON = 85.3240
    private const val NPT_OFFSET_MIN = 345 // Asia/Kathmandu, UTC+05:45, no DST

    private const val D2R = PI / 180.0

    /** Tithi (1..30) at Kathmandu sunrise on the given civil date (epoch day in Nepal local time). */
    fun atSunrise(epochDay: Long): Int {
        val jdUt = sunriseJdUt(epochDay)
        return tithiAt(jdUt)
    }

    /** Tithi (1..30) at the instant given as a Julian Day (UT). */
    fun tithiAt(jdUt: Double): Int {
        val jde = jdUt + deltaTSeconds(jdUt) / 86400.0
        val e = norm360(moonLongitude(jde) - sunLongitude(jde))
        val t = floor(e / 12.0).toInt() + 1
        return if (t > 30) 30 else t
    }

    /** Moon–Sun elongation in degrees [0, 360) at the instant (JD UT). */
    fun elongation(jdUt: Double): Double {
        val jde = jdUt + deltaTSeconds(jdUt) / 86400.0
        return norm360(moonLongitude(jde) - sunLongitude(jde))
    }

    // ---------------------------------------------------------------- sunrise

    /**
     * Julian Day (UT) of apparent sunrise (upper limb, standard refraction, h0 = −0.833°)
     * at Kathmandu on the local civil date [epochDay]. Iterated solar-position method.
     */
    fun sunriseJdUt(epochDay: Long): Double {
        // Local midnight in UT, then start the guess at 06:00 local.
        val jdLocalMidnightUt = epochDay + 2440587.5 - NPT_OFFSET_MIN / 1440.0
        var jd = jdLocalMidnightUt + 0.25
        val h0 = -0.833 * D2R
        val lat = KTM_LAT * D2R
        repeat(4) {
            val t = (jd - 2451545.0) / 36525.0
            val lambda = sunApparentLongitude(t) * D2R
            val eps = obliquity(t) * D2R
            val ra = atan2(cos(eps) * sin(lambda), cos(lambda))
            val dec = asin(sin(eps) * sin(lambda))
            val cosH = (sin(h0) - sin(lat) * sin(dec)) / (cos(lat) * cos(dec))
            val hDeg = acos(cosH.coerceIn(-1.0, 1.0)) / D2R
            // Greenwich mean sidereal time at jd (degrees)
            val gmst = norm360(280.46061837 + 360.98564736629 * (jd - 2451545.0) + 0.000387933 * t * t)
            // Local hour angle now; sunrise is when LHA = -H.
            val lha = norm180(gmst + KTM_LON - ra / D2R)
            val diffDeg = norm180(lha + hDeg) // how far past sunrise we are, in hour-angle degrees
            jd -= diffDeg / 360.98564736629
        }
        return jd
    }

    // ---------------------------------------------------------------- Sun

    private fun sunGeometric(t: Double): Double {
        val l0 = 280.46646 + 36000.76983 * t + 0.0003032 * t * t
        val m = (357.52911 + 35999.05029 * t - 0.0001537 * t * t) * D2R
        val c = (1.914602 - 0.004817 * t - 0.000014 * t * t) * sin(m) +
            (0.019993 - 0.000101 * t) * sin(2 * m) + 0.000289 * sin(3 * m)
        return l0 + c
    }

    private fun sunApparentLongitude(t: Double): Double {
        val omega = (125.04 - 1934.136 * t) * D2R
        return norm360(sunGeometric(t) - 0.00569 - 0.00478 * sin(omega))
    }

    private fun obliquity(t: Double): Double {
        val omega = (125.04 - 1934.136 * t) * D2R
        val e0 = 23.0 + (26.0 + (21.448 - t * (46.815 + t * (0.00059 - t * 0.001813))) / 60.0) / 60.0
        return e0 + 0.00256 * cos(omega)
    }

    /** Apparent geocentric longitude of the Sun (degrees) at JDE. */
    fun sunLongitude(jde: Double): Double = sunApparentLongitude((jde - 2451545.0) / 36525.0)

    // ---------------------------------------------------------------- Moon

    // Meeus table 47.A, longitude terms: D, M, M', F multipliers and Σl coefficient (1e-6 deg).
    private val MD = intArrayOf(0, 2, 2, 0, 0, 0, 2, 2, 2, 2, 0, 1, 0, 2, 0, 0, 4, 0, 4, 2, 2, 1, 1, 2, 2, 4, 2, 0, 2, 2, 1, 2, 0, 0, 2, 2, 2, 4, 0, 3, 2, 4, 0, 2, 2, 2, 4, 0, 4, 1, 2, 0, 1, 3, 4, 2, 0, 1, 2, 2)
    private val MM = intArrayOf(0, 0, 0, 0, 1, 0, 0, -1, 0, -1, 1, 0, 1, 0, 0, 0, 0, 0, 0, 1, 1, 0, 1, -1, 0, 0, 0, 1, 0, -1, 0, -2, 1, 2, -2, 0, 0, -1, 0, 0, 1, -1, 2, 2, 1, -1, 0, 0, -1, 0, 1, 0, 1, 0, 0, -1, 2, 1, 0, 0)
    private val MP = intArrayOf(1, -1, 0, 2, 0, 0, -2, -1, 1, 0, -1, 0, 1, 0, 1, 1, -1, 3, -2, -1, 0, -1, 0, 1, 2, 0, -3, -2, -1, -2, 1, 0, 2, 0, -1, 1, 0, -1, 2, -1, 1, -2, -1, -1, -2, 0, 1, 4, 0, -2, 0, 2, 1, -2, -3, 2, 1, -1, 3, -1)
    private val MF = intArrayOf(0, 0, 0, 0, 0, 2, 0, 0, 0, 0, 0, 0, 0, -2, 2, -2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 2, 0, 0, 0, 0, 0, 0, -2, 2, 0, 2, 0, 0, 0, 0, 0, 0, -2, 0, 0, 0, 0, -2, -2, 0, 0, 0, 0, 0, 0, 0, -2)
    private val ML = intArrayOf(
        6288774, 1274027, 658314, 213618, -185116, -114332, 58793, 57066, 53322, 45758,
        -40923, -34720, -30383, 15327, -12528, 10980, 10675, 10034, 8548, -7888,
        -6766, -5163, 4987, 4036, 3994, 3861, 3665, -2689, -2602, 2390,
        -2348, 2236, -2120, -2069, 2048, -1773, -1595, 1215, -1110, -892,
        -810, 759, -713, -700, 691, 596, 549, 537, 520, -487,
        -399, -381, 351, -340, 330, 327, -323, 299, 294, 0,
    )

    /** Apparent geocentric longitude of the Moon (degrees) at JDE. */
    fun moonLongitude(jde: Double): Double {
        val t = (jde - 2451545.0) / 36525.0
        val t2 = t * t
        val t3 = t2 * t
        val t4 = t3 * t
        val lp = 218.3164477 + 481267.88123421 * t - 0.0015786 * t2 + t3 / 538841.0 - t4 / 65194000.0
        val d = (297.8501921 + 445267.1114034 * t - 0.0018819 * t2 + t3 / 545868.0 - t4 / 113065000.0) * D2R
        val m = (357.5291092 + 35999.0502909 * t - 0.0001536 * t2 + t3 / 24490000.0) * D2R
        val mp = (134.9633964 + 477198.8675055 * t + 0.0087414 * t2 + t3 / 69699.0 - t4 / 14712000.0) * D2R
        val f = (93.2720950 + 483202.0175233 * t - 0.0036539 * t2 - t3 / 3526000.0 + t4 / 863310000.0) * D2R
        val a1 = (119.75 + 131.849 * t) * D2R
        val a2 = (53.09 + 479264.290 * t) * D2R
        val e = 1.0 - 0.002516 * t - 0.0000074 * t2
        val e2 = e * e
        var sl = 0.0
        for (i in ML.indices) {
            val coef = ML[i]
            if (coef == 0) continue
            val arg = MD[i] * d + MM[i] * m + MP[i] * mp + MF[i] * f
            var c = coef.toDouble()
            val am = if (MM[i] < 0) -MM[i] else MM[i]
            if (am == 1) c *= e else if (am == 2) c *= e2
            sl += c * sin(arg)
        }
        sl += 3958.0 * sin(a1) + 1962.0 * sin((lp * D2R) - f) + 318.0 * sin(a2)
        // Nutation in longitude (low precision) for apparent longitude.
        val omega = (125.04452 - 1934.136261 * t) * D2R
        val ls = (280.4665 + 36000.7698 * t) * D2R
        val dpsi = (-17.20 * sin(omega) - 1.32 * sin(2 * ls) - 0.23 * sin(2 * lp * D2R) + 0.21 * sin(2 * omega)) / 3600.0
        return norm360(lp + sl / 1_000_000.0 + dpsi)
    }

    // ---------------------------------------------------------------- ΔT

    /** ΔT = TT − UT in seconds (Espenak & Meeus polynomials, 1941–2150). */
    fun deltaTSeconds(jdUt: Double): Double {
        val y = 2000.0 + (jdUt - 2451544.5) / 365.25
        return when {
            y < 1961 -> { val u = y - 1950; 29.07 + 0.407 * u - u * u / 233 + u * u * u / 2547 }
            y < 1986 -> { val u = y - 1975; 45.45 + 1.067 * u - u * u / 260 - u * u * u / 718 }
            y < 2005 -> { val u = y - 2000; 63.86 + 0.3345 * u - 0.060374 * u * u + 0.0017275 * u * u * u + 0.000651814 * u * u * u * u + 0.00002373599 * u * u * u * u * u }
            y < 2050 -> { val u = y - 2000; 62.92 + 0.32217 * u + 0.005589 * u * u }
            else -> { val u = (y - 1820) / 100; -20 + 32 * u * u - 0.5628 * (2150 - y) }
        }
    }

    private fun norm360(x: Double): Double { val r = x % 360.0; return if (r < 0) r + 360.0 else r }
    private fun norm180(x: Double): Double { val r = norm360(x); return if (r > 180.0) r - 360.0 else r }

    @Suppress("unused")
    private fun tanD(x: Double) = tan(x * D2R)
}
