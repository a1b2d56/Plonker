package com.music.bitchord.data.sources

/** Keep decoder reports and the catalogue's free-text codec hints consistent. */
object DolbyAudio {
    private val joc = Regex("""(?<![a-z0-9])(?:dolby[ _-]*)?atmos(?![a-z0-9])|(?<![a-z0-9])(?:e[ _-]?a?c[ _-]?3[ _-]*)?joc(?![a-z0-9])""", RegexOption.IGNORE_CASE)
    private val digitalPlus = Regex("""(?<![a-z0-9])(?:e[ _-]?a?c[ _-]?3|dolby[ _-]*digital[ _-]*(?:plus|\+)|dd\+)(?![a-z0-9])""", RegexOption.IGNORE_CASE)
    private val ac4 = Regex("""(?<![a-z0-9])ac-?4(?![a-z0-9])""", RegexOption.IGNORE_CASE)

    /** The base ec-3 codec alone carries no evidence of joint object coding. */
    fun codecIn(label: String): String? = when {
        ac4.containsMatchIn(label) -> "ac4"
        joc.containsMatchIn(label) -> "eac3-joc"
        digitalPlus.containsMatchIn(label) -> "eac3"
        else -> null
    }

    fun codec(value: String?): String? =
        when (value?.substringBefore(';')?.substringAfterLast('/')?.trim()?.lowercase()) {
            "eac3-joc", "ec3-joc", "ec-3-joc", "e-ac-3-joc", "eac3_joc", "ec3_joc", "dolby-atmos" -> "eac3-joc"
            "eac3", "ec3", "ec-3", "e-ac-3" -> "eac3"
            "ac4", "ac-4" -> "ac4"
            else -> null
        }

    fun isImmersive(value: String?): Boolean = when (codec(value)) {
        "eac3-joc", "ac4" -> true
        else -> false
    }
}
