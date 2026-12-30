package com.music.bitchord.wear.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Typography
import com.music.bitchord.wear.R

/** A Latin subset on the watch. Android falls back to system fonts for other scripts. */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private val WearInter = FontFamily(
    listOf(400, 500, 600, 700).map { weight ->
        Font(
            R.font.inter,
            FontWeight(weight),
            variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
        )
    },
)

/** The phone's AccentRed: Love, and nothing much else. */
val AccentRed = Color(0xFFFA2D48)

/** Secondary text on the mesh and on black: the phone's onSurfaceVariant. */
val Secondary = Color(0xFF8E8E93)

/** Grouped cells on black, iOS's secondarySystemBackground in dark. */
val Cell = Color(0xFF1C1C1E)

object WearType {
    val title = TextStyle(fontFamily = WearInter, fontWeight = FontWeight.W600, fontSize = 15.sp, letterSpacing = (-0.2).sp)
    val subtitle = TextStyle(fontFamily = WearInter, fontWeight = FontWeight.W400, fontSize = 13.sp, letterSpacing = (-0.1).sp)
    val header = TextStyle(fontFamily = WearInter, fontWeight = FontWeight.W700, fontSize = 17.sp, letterSpacing = (-0.3).sp)
    val row = TextStyle(fontFamily = WearInter, fontWeight = FontWeight.W500, fontSize = 14.sp, letterSpacing = (-0.15).sp)
    val rowSub = TextStyle(fontFamily = WearInter, fontWeight = FontWeight.W400, fontSize = 12.sp)
    val button = TextStyle(fontFamily = WearInter, fontWeight = FontWeight.W600, fontSize = 14.sp)
    val caption = TextStyle(fontFamily = WearInter, fontWeight = FontWeight.W500, fontSize = 11.sp, letterSpacing = 0.2.sp)
}

@Composable
fun BitChordWearTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ColorScheme(
            primary = Color.White,
            onPrimary = Color.Black,
            background = Color.Black,
            onBackground = Color.White,
            onSurface = Color.White,
            onSurfaceVariant = Secondary,
            surfaceContainer = Cell,
        ),
        typography = Typography(defaultFontFamily = WearInter),
        content = content,
    )
}
