package com.music.bitchord.playback

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln

/**
 * Reads and formats equaliser profiles in Equalizer APO / Peace parametric EQ
 * and GraphicEQ formats.
 */
object ParametricEqText {
    internal const val MAX_PROFILE_CHARS = 256 * 1024
    private const val EXPORT_Q = 1.41f

    internal fun acceptsText(text: CharSequence): Boolean =
        text.length <= MAX_PROFILE_CHARS && text.isNotBlank() && '\u0000' !in text

    private fun bandType(index: Int): String = when (index) {
        0 -> "LSC"
        EqLayout.MANUAL_BANDS_HZ.lastIndex -> "HSC"
        else -> "PK"
    }

    private fun Float.limitedGain(): Float = coerceIn(-EqLayout.MANUAL_RANGE_DB, EqLayout.MANUAL_RANGE_DB)

    private val PREAMP = Regex("""^\s*Preamp:\s*([-+]?\d+(?:\.\d+)?)\s*dB""", RegexOption.IGNORE_CASE)
    private val FILTER = Regex(
        """^\s*Filter\s*\d*\s*:\s*(ON|OFF)\s+([A-Z]+)\s+Fc\s+([-+]?\d+(?:\.\d+)?)\s*Hz""" +
        """(?:\s+Gain\s+(\S+?)\s*dB)?(?:\s+Q\s+(\S+))?""",
        RegexOption.IGNORE_CASE,
    )
    private val GRAPHIC_EQ = Regex("""^\s*GraphicEQ:\s*(.*)$""", RegexOption.IGNORE_CASE)
    private val WHITESPACE = Regex("""\s+""")

    data class FilterEntry(
        val type: String,
        val frequencyHz: Float,
        val gainDb: Float,
        val q: Float,
        val enabled: Boolean,
    )

    data class ParsedProfile(
        val preampDb: Float,
        val filters: List<FilterEntry>,
        val bands: List<Float>,
    )

    /**
     * Parses text in Equalizer APO, Peace, or GraphicEQ format into 7-band gains
     * matching [EqLayout.MANUAL_BANDS_HZ].
     */
    fun parse(text: String): ParsedProfile? {
        if (!acceptsText(text)) return null
        val standardBands = EqLayout.MANUAL_BANDS_HZ
        var preamp = 0f
        val filters = mutableListOf<FilterEntry>()
        val graphicEqPairs = mutableListOf<Pair<Float, Float>>()

        for (line in text.removePrefix("\uFEFF").lineSequence()) {
            PREAMP.find(line)?.let { preamp = it.groupValues[1].toFloatOrNull()?.takeIf(Float::isFinite) ?: return null }
            val graphicMatch = GRAPHIC_EQ.find(line)
            if (graphicMatch != null) {
                val tokens = graphicMatch.groupValues[1].splitToSequence(';')
                for (token in tokens) {
                    val parts = token.trim().split(WHITESPACE, limit = 3)
                    if (parts.size >= 2) {
                        val freq = parts[0].toFloatOrNull()
                        val gain = parts[1].toFloatOrNull()
                        if (freq != null && freq.isFinite() && freq > 0 && gain != null && gain.isFinite()) {
                            graphicEqPairs.add(freq to gain)
                        }
                    }
                }
                continue
            }
            val match = FILTER.find(line) ?: continue
            val enabled = match.groupValues[1].equals("ON", ignoreCase = true)
            val type = match.groupValues[2]
            val fc = match.groupValues[3].toFloatOrNull()?.takeIf { it.isFinite() && it > 0 } ?: return null
            val gain = match.groupValues[4].ifEmpty { "0" }.toFloatOrNull()?.takeIf(Float::isFinite) ?: return null
            val q = match.groupValues[5].ifEmpty { EXPORT_Q.toString() }.toFloatOrNull()
                ?.takeIf { it.isFinite() && it > 0 } ?: return null
            filters += FilterEntry(
                type = type,
                frequencyHz = fc,
                gainDb = gain,
                q = q,
                enabled = enabled,
            )
        }

        val resultBands = FloatArray(standardBands.size) { 0f }

        if (graphicEqPairs.isNotEmpty()) {
            for (i in standardBands.indices) {
                val targetHz = standardBands[i]
                val nearest = graphicEqPairs.minByOrNull { abs(it.first - targetHz) }
                if (nearest != null) {
                    resultBands[i] = nearest.second.limitedGain()
                }
            }
            return ParsedProfile(preamp, filters, resultBands.toList())
        }

        if (filters.isEmpty()) return null

        // Plonker exports the seven slider positions directly. Applying the
        // response approximation again would mix in the neighbouring bands.
        if (filters.size == standardBands.size && filters.indices.all { i ->
                val f = filters[i]
                f.enabled && f.frequencyHz == standardBands[i] && f.q == EXPORT_Q &&
                    f.type.equals(bandType(i), ignoreCase = true)
            }
        ) {
            return ParsedProfile(preamp, filters, filters.map { it.gainDb.limitedGain() })
        }

        for (i in standardBands.indices) {
            val targetHz = standardBands[i]
            var netGain = 0.0
            for (f in filters) {
                if (!f.enabled) continue
                val distRatio = abs(ln(targetHz.toDouble() / f.frequencyHz.toDouble()))
                val bandwidth = 1.0 / (f.q.coerceAtLeast(0.1f) * 1.5)
                val weight = exp(-0.5 * (distRatio / bandwidth) * (distRatio / bandwidth))
                netGain += f.gainDb * weight
            }
            resultBands[i] = netGain.toFloat().limitedGain()
        }

        return ParsedProfile(preamp, filters, resultBands.toList())
    }

    /**
     * Formats the current 7-band manual equaliser gains into standard Equalizer APO syntax.
     */
    fun format(bands: List<Float>): String = buildString {
        appendLine("Preamp: 0.0 dB")
        EqLayout.MANUAL_BANDS_HZ.forEachIndexed { index, hz ->
            val gain = bands.getOrNull(index)?.takeIf(Float::isFinite)?.limitedGain() ?: 0f
            val db = gain.toString().toBigDecimal().toPlainString()
            appendLine("Filter ${index + 1}: ON ${bandType(index)} Fc ${hz.toInt()} Hz Gain $db dB Q $EXPORT_Q")
        }
    }
}
