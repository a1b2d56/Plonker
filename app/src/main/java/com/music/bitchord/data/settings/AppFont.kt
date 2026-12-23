package com.music.bitchord.data.settings

/**
 * In-app typeface choice. [SF_PRO_DISPLAY] preserves the default Apple-matched
 * weight-shifted scale; [SF_PRO_LEGACY] uses unshifted weights including Heavy.
 */
enum class AppFont(
    val id: String,
    val displayName: String,
) {
    SF_PRO_DISPLAY("sf_pro_display", "SF Pro Display"),
    SF_PRO_LEGACY("sf_pro_legacy", "SF Pro Display (Unshifted)"),
    SYSTEM("system", "System Default"),
    INTER("inter", "Inter"),
    PLUS_JAKARTA_SANS("plus_jakarta_sans", "Plus Jakarta Sans"),
    DM_SANS("dm_sans", "DM Sans"),
    MANROPE("manrope", "Manrope"),
    OUTFIT("outfit", "Outfit"),
    SPACE_GROTESK("space_grotesk", "Space Grotesk"),
    RED_HAT_DISPLAY("red_hat_display", "Red Hat Display"),
    RUBIK("rubik", "Rubik"),
    WORK_SANS("work_sans", "Work Sans"),
    IBM_PLEX_SANS("ibm_plex_sans", "IBM Plex Sans"),
    MONTSERRAT("montserrat", "Montserrat"),
    NUNITO("nunito", "Nunito"),
    QUICKSAND("quicksand", "Quicksand"),
    ;

    companion object {
        fun fromId(raw: String?): AppFont =
            if (raw.isNullOrBlank()) SF_PRO_DISPLAY
            else entries.firstOrNull { it.id == raw } ?: SF_PRO_DISPLAY
    }
}
