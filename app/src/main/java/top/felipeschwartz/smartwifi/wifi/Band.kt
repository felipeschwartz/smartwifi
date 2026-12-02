package top.felipeschwartz.smartwifi.wifi

/** Banda do Wi-Fi, deduzida da frequência em MHz. */
enum class Band(val label: String) {
    GHZ_24("2,4 GHz"),
    GHZ_5("5 GHz"),
    GHZ_6("6 GHz"),
    UNKNOWN("?");

    companion object {
        fun fromFrequency(mhz: Int): Band = when (mhz) {
            in 2400..2500 -> GHZ_24
            in 4900..5900 -> GHZ_5
            in 5925..7125 -> GHZ_6
            else -> UNKNOWN
        }
    }
}
