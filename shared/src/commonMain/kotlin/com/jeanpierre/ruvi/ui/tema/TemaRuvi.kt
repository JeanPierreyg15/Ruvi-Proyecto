package com.jeanpierre.ruvi.ui.tema

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal object Espacio {
    val minimo = 4.dp
    val corto = 8.dp
    val normal = 16.dp
    val amplio = 24.dp
}

private val Claro = lightColorScheme(
    primary = Color(0xFF005652),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFBCEDE6),
    onPrimaryContainer = Color(0xFF003B38),
    secondary = Color(0xFF355B6C),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD2EAF4),
    onSecondaryContainer = Color(0xFF143543),
    tertiary = Color(0xFF804913),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDDB8),
    onTertiaryContainer = Color(0xFF492500),
    background = Color(0xFFF7FAF9),
    onBackground = Color(0xFF132623),
    surface = Color(0xFFF7FAF9),
    onSurface = Color(0xFF132623),
    surfaceVariant = Color(0xFFE3EBE9),
    onSurfaceVariant = Color(0xFF354E49),
    outline = Color(0xFF58706B),
    outlineVariant = Color(0xFFBACCC8),
    surfaceTint = Color(0xFF005652),
    surfaceContainer = Color(0xFFE9F1EF),
    surfaceContainerHigh = Color(0xFFE1EBE8),
    surfaceContainerHighest = Color(0xFFD8E5E1)
)

private val Oscuro = darkColorScheme(
    primary = Color(0xFF8CE0D5),
    onPrimary = Color(0xFF003733),
    primaryContainer = Color(0xFF14504B),
    onPrimaryContainer = Color(0xFFBAF6EE),
    secondary = Color(0xFFAED0DF),
    onSecondary = Color(0xFF143543),
    secondaryContainer = Color(0xFF254859),
    onSecondaryContainer = Color(0xFFD2EAF4),
    tertiary = Color(0xFFFFB879),
    onTertiary = Color(0xFF492500),
    tertiaryContainer = Color(0xFF61340B),
    onTertiaryContainer = Color(0xFFFFDDB8),
    background = Color(0xFF101B19),
    onBackground = Color(0xFFE7F4F1),
    surface = Color(0xFF101B19),
    onSurface = Color(0xFFE7F4F1),
    surfaceVariant = Color(0xFF263C37),
    onSurfaceVariant = Color(0xFFC3D7D3),
    outline = Color(0xFF9BB6B0),
    outlineVariant = Color(0xFF46615B),
    surfaceTint = Color(0xFF8CE0D5),
    surfaceContainer = Color(0xFF1B2A27),
    surfaceContainerHigh = Color(0xFF22332F),
    surfaceContainerHighest = Color(0xFF293D38)
)

private val Tipografia = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold,
        fontSize = 36.sp, lineHeight = 42.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold,
        fontSize = 28.sp, lineHeight = 34.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold,
        fontSize = 24.sp, lineHeight = 30.sp
    ),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp)
)

private val Formas = Shapes(
    extraSmall = RoundedCornerShape(Espacio.minimo),
    small = RoundedCornerShape(Espacio.corto),
    medium = RoundedCornerShape(Espacio.normal),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(Espacio.amplio)
)

@Composable
internal fun TemaRuvi(oscuro: Boolean, contenido: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (oscuro) Oscuro else Claro,
        typography = Tipografia,
        shapes = Formas
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            contenido()
        }
    }
}
