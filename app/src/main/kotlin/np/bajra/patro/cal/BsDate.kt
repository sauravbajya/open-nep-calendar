package np.bajra.patro.cal

/**
 * A Bikram Sambat date packed into one Int (yyyymmdd) so it can be stored in
 * arrays and passed around without allocation. Month is 1..12 (Baisakh = 1).
 */
@JvmInline
value class BsDate(val packed: Int) {
    constructor(year: Int, month: Int, day: Int) : this(year * 10000 + month * 100 + day)

    val year: Int get() = packed / 10000
    val month: Int get() = (packed / 100) % 100
    val day: Int get() = packed % 100

    /** ISO-like key used in data files: "2083-01-01". */
    fun key(): String = buildString(10) {
        append(year); append('-')
        if (month < 10) append('0'); append(month); append('-')
        if (day < 10) append('0'); append(day)
    }

    override fun toString(): String = key()

    companion object {
        /** Parses "yyyy-mm-dd"; returns null on malformed input (no range check against the table). */
        fun parse(s: String): BsDate? {
            if (s.length != 10 || s[4] != '-' || s[7] != '-') return null
            val y = s.substring(0, 4).toIntOrNull() ?: return null
            val m = s.substring(5, 7).toIntOrNull() ?: return null
            val d = s.substring(8, 10).toIntOrNull() ?: return null
            if (m !in 1..12 || d !in 1..32) return null
            return BsDate(y, m, d)
        }
    }
}
