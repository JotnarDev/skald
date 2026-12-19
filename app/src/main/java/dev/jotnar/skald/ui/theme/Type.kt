package dev.jotnar.skald.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.jotnar.skald.R

// Google Sans Flex (SIL OFL 1.1), fuente variable. Titulares con ROND (terminaciones redondeadas,
// como el wordmark); texto corrido sin redondeo.
private fun gsf(weight: Int, rond: Float) = Font(
    R.font.google_sans_flex,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(
        FontVariation.weight(weight),
        FontVariation.Setting("ROND", rond),
    ),
)

val GoogleSans = FontFamily(gsf(400, 0f), gsf(500, 0f), gsf(550, 0f), gsf(600, 0f), gsf(650, 0f), gsf(700, 0f), gsf(750, 0f), gsf(800, 0f), gsf(850, 0f))
val GoogleSansRounded = FontFamily(gsf(400, 100f), gsf(500, 100f), gsf(550, 100f), gsf(600, 100f), gsf(650, 100f), gsf(700, 100f))

private val base = Typography()

private fun TextStyle.rounded(w: Int) = copy(fontFamily = GoogleSansRounded, fontWeight = FontWeight(w))
private fun TextStyle.plain() = copy(fontFamily = GoogleSans)

val SkaldTypography = Typography(
    displayLarge = base.displayLarge.rounded(600),
    displayMedium = base.displayMedium.rounded(600),
    displaySmall = base.displaySmall.rounded(600),
    headlineLarge = base.headlineLarge.rounded(600),
    headlineMedium = base.headlineMedium.rounded(600),
    headlineSmall = base.headlineSmall.rounded(600),
    titleLarge = base.titleLarge.rounded(600),
    titleMedium = base.titleMedium.plain().copy(fontWeight = FontWeight.Medium),
    titleSmall = base.titleSmall.plain().copy(fontWeight = FontWeight.Medium),
    bodyLarge = base.bodyLarge.plain(),
    bodyMedium = base.bodyMedium.plain(),
    bodySmall = base.bodySmall.plain(),
    labelLarge = base.labelLarge.plain().copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
    labelMedium = base.labelMedium.plain(),
    labelSmall = base.labelSmall.plain(),
)
