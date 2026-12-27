package np.bajra.patro.text

import java.time.LocalDate

/**
 * All user-visible text, in Nepali and English. Kept in code (not resources) so the
 * in-app language switch takes effect immediately on every API level without
 * recreating activities with a different locale configuration.
 */
class L10n(val nepali: Boolean) {

    fun digits(n: Int): String = digits(n.toString())

    fun digits(s: String): String {
        if (!nepali) return s
        val b = StringBuilder(s.length)
        for (c in s) b.append(if (c in '0'..'9') NE_DIGITS[c - '0'] else c)
        return b.toString()
    }

    fun bsMonth(m: Int) = (if (nepali) BS_MONTHS_NE else BS_MONTHS_EN)[m - 1]
    fun adMonthShort(m: Int) = (if (nepali) AD_MONTHS_NE else AD_MONTHS_EN_SHORT)[m - 1]
    fun adMonth(m: Int) = (if (nepali) AD_MONTHS_NE else AD_MONTHS_EN)[m - 1]
    fun weekday(w: Int) = (if (nepali) WEEKDAYS_NE else WEEKDAYS_EN)[w]
    fun weekdayShort(w: Int) = (if (nepali) WEEKDAYS_NE_SHORT else WEEKDAYS_EN_SHORT)[w]
    fun tithi(t: Int) = (if (nepali) TITHI_NE else TITHI_EN)[t - 1]
    fun paksha(t: Int) = if (t <= 15) (if (nepali) "शुक्ल पक्ष" else "Shukla Paksha") else (if (nepali) "कृष्ण पक्ष" else "Krishna Paksha")

    fun bsDate(y: Int, m: Int, d: Int) = if (nepali) "${digits(y)} ${bsMonth(m)} ${digits(d)}" else "${bsMonth(m)} $d, $y"
    fun adDate(a: LocalDate) = if (nepali) "${digits(a.year)} ${adMonth(a.monthValue)} ${digits(a.dayOfMonth)}" else "${adMonth(a.monthValue)} ${a.dayOfMonth}, ${a.year}"
    fun adDateShort(a: LocalDate) = if (nepali) "${adMonthShort(a.monthValue)} ${digits(a.dayOfMonth)}, ${digits(a.year)}" else "${adMonthShort(a.monthValue)} ${a.dayOfMonth}, ${a.year}"

    fun eventName(ne: String, en: String) = if (nepali) ne.ifEmpty { en } else en.ifEmpty { ne }
    fun note(ne: String?, en: String?) = if (nepali) ne ?: en else en ?: ne

    // UI strings: (Nepali, English)
    fun s(ne: String, en: String) = if (nepali) ne else en

    /** "Today", "Tomorrow", "in 3 days", "3 days ago". */
    fun relativeDay(n: Long): String = when (n) {
        0L -> today
        1L -> s("भोलि", "Tomorrow")
        -1L -> s("हिजो", "Yesterday")
        else -> if (n > 0) s("${digits(n.toString())} दिनपछि", "in $n days") else s("${digits((-n).toString())} दिनअघि", "${-n} days ago")
    }

    val nextHoliday get() = s("अर्को बिदा", "Next holiday")
    fun eventsIn(m: Int) = s("${bsMonth(m)}का कार्यक्रम", "Events in ${bsMonth(m)}")
    val today get() = s("आज", "Today")
    val goTo get() = s("मिति खोज्नुहोस्", "Go to date")
    val settings get() = s("सेटिङ", "Settings")
    val provisional get() = s("अनुमानित", "provisional")
    val provisionalLong get() = s("यो वर्षको पात्रो आधिकारिक रूपमा प्रकाशित भएको छैन।", "This year's calendar is not officially published yet.")
    val calculated get() = s("गणना गरिएको", "calculated")
    val holiday get() = s("बिदा", "Holiday")
    val noEvents get() = s("यस महिनामा कुनै कार्यक्रम छैन", "No events this month")
    val outOfRange get() = s("यो मिति समर्थित दायराभन्दा बाहिर छ", "This date is outside the supported range")
    val bs get() = s("वि.सं.", "BS")
    val ad get() = s("ई.सं.", "AD")
    val year get() = s("वर्ष", "Year")
    val month get() = s("महिना", "Month")
    val day get() = s("गते", "Day")
    val go get() = s("जानुहोस्", "Go")
    val cancel get() = s("रद्द", "Cancel")
    val close get() = s("बन्द", "Close")
    val save get() = s("सेभ", "Save")
    val delete get() = s("मेटाउनुहोस्", "Delete")
    val hide get() = s("लुकाउनुहोस्", "Hide")
    val edit get() = s("सम्पादन", "Edit")
    val addEvent get() = s("कार्यक्रम थप्नुहोस्", "Add event")
    val setTithi get() = s("तिथि परिवर्तन", "Override tithi")
    val clearTithi get() = s("मेरो तिथि परिवर्तन हटाउनुहोस्", "Remove my tithi change")
    val tithiLabel get() = s("तिथि", "Tithi")
    val source get() = s("स्रोत", "Source")
    val builtIn get() = s("एपसँगै आएको", "Built-in")
    val userEdit get() = s("तपाईंको सम्पादन", "Your edit")
    val nameNe get() = s("नाम (नेपाली)", "Name (Nepali)")
    val nameEn get() = s("नाम (अंग्रेजी)", "Name (English)")
    val note get() = s("टिप्पणी", "Note")
    val isHoliday get() = s("सार्वजनिक बिदा", "Public holiday")
    val hiddenItems get() = s("लुकाइएका", "Hidden")
    val unhide get() = s("देखाउनुहोस्", "Show again")
    val notSaved get() = s("सेभ गर्न सकिएन", "Could not save")
    val revert get() = s("मूल रूपमा फर्काउनुहोस्", "Restore original")
    val date get() = s("मिति (वि.सं. वर्ष-महिना-गते)", "BS date (year-month-day)")
    val badDate get() = s("मिति मिलेन", "This date does not exist")
    val nameRequired get() = s("नाम आवश्यक छ", "A name is required")

    companion object {
        val NE_DIGITS = charArrayOf('०', '१', '२', '३', '४', '५', '६', '७', '८', '९')
        val BS_MONTHS_NE = arrayOf("बैशाख", "जेठ", "असार", "साउन", "भदौ", "असोज", "कात्तिक", "मंसिर", "पुष", "माघ", "फागुन", "चैत")
        val BS_MONTHS_EN = arrayOf("Baisakh", "Jestha", "Asar", "Shrawan", "Bhadra", "Asoj", "Kartik", "Mangsir", "Poush", "Magh", "Falgun", "Chaitra")
        val AD_MONTHS_EN = arrayOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
        val AD_MONTHS_EN_SHORT = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        val AD_MONTHS_NE = arrayOf("जनवरी", "फेब्रुअरी", "मार्च", "अप्रिल", "मे", "जुन", "जुलाई", "अगस्ट", "सेप्टेम्बर", "अक्टोबर", "नोभेम्बर", "डिसेम्बर")
        val WEEKDAYS_NE = arrayOf("आइतबार", "सोमबार", "मङ्गलबार", "बुधबार", "बिहीबार", "शुक्रबार", "शनिबार")
        val WEEKDAYS_NE_SHORT = arrayOf("आइत", "सोम", "मङ्गल", "बुध", "बिही", "शुक्र", "शनि")
        val WEEKDAYS_EN = arrayOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
        val WEEKDAYS_EN_SHORT = arrayOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
        val TITHI_NE = arrayOf(
            "प्रतिपदा", "द्वितीया", "तृतीया", "चतुर्थी", "पञ्चमी", "षष्ठी", "सप्तमी", "अष्टमी", "नवमी", "दशमी",
            "एकादशी", "द्वादशी", "त्रयोदशी", "चतुर्दशी", "पूर्णिमा",
            "प्रतिपदा", "द्वितीया", "तृतीया", "चतुर्थी", "पञ्चमी", "षष्ठी", "सप्तमी", "अष्टमी", "नवमी", "दशमी",
            "एकादशी", "द्वादशी", "त्रयोदशी", "चतुर्दशी", "औंसी",
        )
        val TITHI_EN = arrayOf(
            "Pratipada", "Dwitiya", "Tritiya", "Chaturthi", "Panchami", "Shashthi", "Saptami", "Ashtami", "Navami", "Dashami",
            "Ekadashi", "Dwadashi", "Trayodashi", "Chaturdashi", "Purnima",
            "Pratipada", "Dwitiya", "Tritiya", "Chaturthi", "Panchami", "Shashthi", "Saptami", "Ashtami", "Navami", "Dashami",
            "Ekadashi", "Dwadashi", "Trayodashi", "Chaturdashi", "Aunsi",
        )
    }
}
