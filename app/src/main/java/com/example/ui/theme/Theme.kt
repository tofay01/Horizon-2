package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.i18n.stringsFor

private val SouqnaDarkColorScheme = darkColorScheme(
    primary = MintEmerald,
    onPrimary = OnMintEmerald,
    primaryContainer = MintContainer,
    onPrimaryContainer = EmeraldContainer,
    secondary = WarmPeach,
    onSecondary = OnTerracottaContainer,
    secondaryContainer = Color(0xFF5A2A18),
    onSecondaryContainer = TerracottaContainer,
    tertiary = AmberGold,
    onTertiary = OnAmberContainer,
    background = ForestNight,
    onBackground = WarmSandText,
    surface = PineSurface,
    onSurface = WarmSandText,
    surfaceVariant = PineSurfaceHigh,
    onSurfaceVariant = MutedSageText,
    outline = OutlinePine,
)

private val SouqnaLightColorScheme = lightColorScheme(
    primary = EmeraldDeep,
    onPrimary = Color.White,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = OnEmeraldContainer,
    secondary = Terracotta,
    onSecondary = Color.White,
    secondaryContainer = TerracottaContainer,
    onSecondaryContainer = OnTerracottaContainer,
    tertiary = AmberGold,
    onTertiary = OnAmberContainer,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = OnAmberContainer,
    background = SandCream,
    onBackground = SlateInk,
    surface = IvoryCard,
    onSurface = SlateInk,
    surfaceVariant = SandSurfaceVariant,
    onSurfaceVariant = SlateMuted,
    outline = OutlineSand,
)

val SouqnaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun SouqnaTheme(
    language: AppLanguage = AppLanguage.FRENCH,
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> SouqnaDarkColorScheme
        else -> SouqnaLightColorScheme
    }

    val layoutDirection = if (language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(
        LocalLayoutDirection provides layoutDirection,
        LocalAppLanguage provides language,
        LocalAppStrings provides stringsFor(language),
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SouqnaTypography,
            shapes = SouqnaShapes,
            content = content,
        )
    }
}
