package `in`.enterweb.slinger.core.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.enterweb.slinger.core.designsystem.theme.GlassBlurIntensity
import `in`.enterweb.slinger.core.designsystem.theme.LocalGlassBlurEnabled
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.core.designsystem.theme.ThemeMode

/**
 * Foundation glass surface providing layered translucent background and specular top-edge border.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp),
    contentColor: Color = LocalSlingerGlassColors.current.textPrimary,
    borderWidth: Dp = 1.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = LocalSlingerGlassColors.current
    val blurEnabled = LocalGlassBlurEnabled.current
    val surfaceColor = if (blurEnabled) colors.surfaceGlass else colors.surfaceGlass.copy(alpha = 0.96f)
    val borderBrush = Brush.verticalGradient(
        colors = listOf(
            colors.borderSpecular,
            colors.borderHairline,
        )
    )

    Surface(
        modifier = modifier
            .clip(shape)
            .border(borderWidth, borderBrush, shape),
        color = surfaceColor,
        contentColor = contentColor,
        shape = shape,
    ) {
        Box(content = content)
    }
}

/**
 * Production-grade glass card with subtle depth gradient fill and specular highlight.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp),
    onClick: (() -> Unit)? = null,
    borderWidth: Dp = 1.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = LocalSlingerGlassColors.current
    val blurEnabled = LocalGlassBlurEnabled.current
    val cardBrush = Brush.linearGradient(
        colors = listOf(
            if (blurEnabled) colors.cardGradientStart else colors.cardGradientStart.copy(alpha = 0.98f),
            if (blurEnabled) colors.cardGradientEnd else colors.cardGradientEnd.copy(alpha = 0.98f),
        )
    )
    val borderBrush = Brush.verticalGradient(
        colors = listOf(
            colors.borderSpecular,
            colors.borderHairline,
        )
    )

    val clickableModifier = if (onClick != null) {
        modifier.clickable(onClick = onClick)
    } else {
        modifier
    }

    Box(
        modifier = clickableModifier
            .clip(shape)
            .background(cardBrush, shape)
            .border(borderWidth, borderBrush, shape),
        content = content,
    )
}

/**
 * Top App Bar rendered with frosted glass aesthetic and safe insets padding.
 */
@Composable
fun GlassTopAppBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = LocalSlingerGlassColors.current
    val blurEnabled = LocalGlassBlurEnabled.current
    val barColor = if (blurEnabled) colors.surfaceGlass else colors.surfaceGlass.copy(alpha = 0.97f)
    val statusBarsPadding = WindowInsets.statusBars.asPaddingValues()
    val cutoutPadding = WindowInsets.displayCutout.asPaddingValues()
    val topInset = maxOf(statusBarsPadding.calculateTopPadding(), cutoutPadding.calculateTopPadding())

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(barColor)
            .padding(top = topInset),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (navigationIcon != null) {
                navigationIcon()
                Spacer(modifier = Modifier.width(10.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = colors.accentCyan,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                content = actions,
            )
        }
    }
}

/**
 * High-contrast Glass Chip with semantic tinting.
 */
@Composable
fun GlassChip(
    text: String,
    modifier: Modifier = Modifier,
    accentColor: Color = LocalSlingerGlassColors.current.accentCyan,
    icon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
) {
    val colors = LocalSlingerGlassColors.current
    val shape = RoundedCornerShape(8.dp)

    val chipModifier = if (onClick != null) {
        modifier.clickable(onClick = onClick)
    } else {
        modifier
    }

    Box(
        modifier = chipModifier
            .clip(shape)
            .background(colors.surfaceGlassElevated, shape)
            .border(1.dp, accentColor.copy(alpha = 0.5f), shape)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.padding(end = 6.dp),
                )
            }
            Text(
                text = text,
                color = colors.textPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}

/**
 * Glass Button with specular border and high-contrast text.
 */
@Composable
fun GlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accentColor: Color = LocalSlingerGlassColors.current.accentCyan,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = LocalSlingerGlassColors.current
    val shape = RoundedCornerShape(8.dp)

    OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = shape,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = colors.surfaceGlassElevated,
            contentColor = colors.textPrimary,
            disabledContainerColor = colors.surfaceGlass.copy(alpha = 0.5f),
            disabledContentColor = colors.textMuted,
        ),
        border = BorderStroke(1.dp, accentColor.copy(alpha = if (enabled) 0.7f else 0.3f)),
        content = content,
    )
}

/**
 * Appearance Settings Sheet allowing users to toggle between NOC Dark, Daylight White,
 * Follow System, and Glass Blur Intensity.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppearanceSettingsSheet(
    currentTheme: ThemeMode,
    currentBlur: GlassBlurIntensity,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectBlur: (GlassBlurIntensity) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalSlingerGlassColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surfaceGlassElevated,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(20.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Palette,
                        contentDescription = null,
                        tint = colors.accentCyan,
                        modifier = Modifier.padding(end = 10.dp),
                    )
                    Text(
                        text = "APPEARANCE & THEME SETTINGS",
                        color = colors.accentCyan,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    )
                }

                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = colors.textSecondary,
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "COLOR THEME",
                color = colors.textSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            )

            Spacer(modifier = Modifier.height(8.dp))

            ThemeOptionRow(
                title = "NOC Dark Mode",
                subtitle = "Deep Obsidian Glass canvas for low-light server racks & NOCs",
                icon = Icons.Default.DarkMode,
                isSelected = currentTheme == ThemeMode.DARK,
                onClick = { onSelectTheme(ThemeMode.DARK) },
            )

            Spacer(modifier = Modifier.height(8.dp))

            ThemeOptionRow(
                title = "Daylight White Mode",
                subtitle = "Crisp Frosted Alabaster Glass calibrated for bright sunlight & field inspections",
                icon = Icons.Default.LightMode,
                isSelected = currentTheme == ThemeMode.LIGHT,
                onClick = { onSelectTheme(ThemeMode.LIGHT) },
            )

            Spacer(modifier = Modifier.height(8.dp))

            ThemeOptionRow(
                title = "Follow System",
                subtitle = "Automatically align with Android OS day/night schedule",
                icon = Icons.Default.BrightnessAuto,
                isSelected = currentTheme == ThemeMode.SYSTEM,
                onClick = { onSelectTheme(ThemeMode.SYSTEM) },
            )

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "PERFORMANCE & ACCESSIBILITY",
                color = colors.textSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            )

            Spacer(modifier = Modifier.height(8.dp))

            GlassCard(
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Full Glassmorphism Blur",
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = if (currentBlur == GlassBlurIntensity.FULL_GLASS)
                                "GPU frosted translucent blur enabled"
                            else
                                "Reduced transparency for battery conservation",
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                        )
                    }

                    Switch(
                        checked = currentBlur == GlassBlurIntensity.FULL_GLASS,
                        onCheckedChange = { checked ->
                            onSelectBlur(
                                if (checked) GlassBlurIntensity.FULL_GLASS else GlassBlurIntensity.REDUCED_TRANSPARENCY
                            )
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.accentCyan,
                            checkedTrackColor = colors.accentCyan.copy(alpha = 0.3f),
                            uncheckedThumbColor = colors.textSecondary,
                            uncheckedTrackColor = colors.borderHairline,
                        ),
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ThemeOptionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalSlingerGlassColors.current

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = isSelected, onClick = onClick),
        borderWidth = if (isSelected) 1.5.dp else 1.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isSelected) colors.accentCyan else colors.textSecondary,
                modifier = Modifier.padding(end = 12.dp),
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = if (isSelected) colors.accentCyan else colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = subtitle,
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                )
            }

            RadioButton(
                selected = isSelected,
                onClick = onClick,
                colors = RadioButtonDefaults.colors(
                    selectedColor = colors.accentCyan,
                    unselectedColor = colors.textSecondary,
                ),
            )
        }
    }
}
