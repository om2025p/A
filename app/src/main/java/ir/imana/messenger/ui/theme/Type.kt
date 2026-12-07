package ir.imana.messenger.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import ir.imana.messenger.R

val Vazir = FontFamily(
    Font(R.font.vazirmatn_regular, FontWeight.Normal),
    Font(R.font.vazirmatn_medium, FontWeight.Medium),
    Font(R.font.vazirmatn_bold, FontWeight.Bold),
)

private fun base(size: Int, weight: FontWeight, lineHeight: Int) = TextStyle(
    fontFamily = Vazir,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
)

val ImanaTypography = Typography(
    displaySmall = base(28, FontWeight.Bold, 40),
    headlineMedium = base(24, FontWeight.Bold, 34),
    headlineSmall = base(20, FontWeight.Bold, 30),
    titleLarge = base(18, FontWeight.Bold, 28),
    titleMedium = base(16, FontWeight.Medium, 26),
    titleSmall = base(14, FontWeight.Medium, 22),
    bodyLarge = base(16, FontWeight.Normal, 28),
    bodyMedium = base(14, FontWeight.Normal, 24),
    bodySmall = base(12, FontWeight.Normal, 20),
    labelLarge = base(14, FontWeight.Medium, 20),
    labelMedium = base(12, FontWeight.Medium, 18),
    labelSmall = base(11, FontWeight.Normal, 16),
)
