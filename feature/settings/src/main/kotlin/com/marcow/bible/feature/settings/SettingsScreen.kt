package com.marcow.bible.feature.settings

import android.content.Context
import android.content.pm.PackageManager.PackageInfoFlags
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.marcow.bible.core.designsystem.R
import com.marcow.bible.core.designsystem.components.AppButton
import com.marcow.bible.core.designsystem.components.AppChoice
import com.marcow.bible.core.designsystem.components.AppControlSurface
import com.marcow.bible.core.designsystem.components.AppGlyphButton
import com.marcow.bible.core.designsystem.components.AppGlyphView
import com.marcow.bible.core.designsystem.components.AppSegmented
import com.marcow.bible.core.designsystem.icons.AppGlyph
import com.marcow.bible.core.designsystem.theme.appColors
import com.marcow.bible.core.model.AppLocale
import com.marcow.bible.core.model.AppSettings
import com.marcow.bible.core.model.NavBarStyle
import com.marcow.bible.core.model.ThemeMode

/**
 * The app settings page, ported from `AiSettingsPage` + `_AppearanceSettings` in
 * `legacy/flutter/lib/ai_chat_page.dart`.
 *
 * Layout is kept in the Flutter order and with the Flutter gaps (8 below a label, 22 between
 * controls, 16 between the two visibility rows, 24 above the version) so the two builds stay
 * recognisable side by side. What is missing from the Flutter page — the OpenRouter block, the
 * danger zone, the model id field — belongs to the AI feature and arrives with it (Phase 4).
 *
 * One callback per control, so each write says which setting it changes and nothing else.
 */
@Suppress("LongParameterList")
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onThemeModeChange: (ThemeMode) -> Unit,
    onNavbarStyleChange: (NavBarStyle) -> Unit,
    onLocaleChange: (AppLocale) -> Unit,
    onShowNavbarChange: (Boolean) -> Unit,
    onShowDevotionChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    aiSettings: AiSettingsState? = null,
    onOpenRouterSignIn: () -> Unit = {},
    onOpenRouterSignOut: () -> Unit = {},
    onSaveModel: (String) -> Unit = {},
    onClearConversation: () -> Unit = {},
) {
    val colors = appColors
    // The window is edge to edge, so the two insets `SafeArea(bottom: false)` used to provide are
    // applied by hand: the status bar pushes the top bar down, the navigation bar extends the
    // scroll container instead of the page (Flutter padded the list with it).
    val statusBarInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navigationBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(modifier = Modifier.fillMaxSize().background(colors.canvas)) {
        SettingsTopBar(onBack = onBack, modifier = Modifier.padding(top = statusBarInset))
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 12.dp, top = 22.dp, end = 12.dp, bottom = navigationBarInset + 24.dp),
        ) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .widthIn(max = 680.dp)
                    .fillMaxWidth(),
            ) {
                SettingsSection(title = stringResource(R.string.appearance)) {
                    AppSegmented(
                        choices = appearanceChoices(),
                        // Flutter resolved an absent `app_theme_mode` to a concrete brightness before it
                        // ever drew this control, so it always had one of the two lit. `SYSTEM` is the
                        // native stand-in for that state — it is what `LegacyPrefsImporter` stores when a
                        // Flutter user had neither `app_theme_mode` nor `appearance_dark` — so what is
                        // shown as selected is the brightness it resolves to, same as Flutter showed.
                        selected = resolvedThemeMode(settings.themeMode),
                        onChanged = onThemeModeChange,
                    )
                    Spacer(Modifier.height(18.dp))
                    SettingsLabel(stringResource(R.string.navbar_style))
                    Spacer(Modifier.height(8.dp))
                    AppSegmented(
                        choices = navbarStyleChoices(),
                        selected = settings.navbarStyle,
                        onChanged = onNavbarStyleChange,
                    )
                    Spacer(Modifier.height(18.dp))
                    SettingsLabel(stringResource(R.string.app_language))
                    Spacer(Modifier.height(8.dp))
                    AppSegmented(
                        choices = localeChoices(),
                        selected = settings.locale,
                        onChanged = onLocaleChange,
                    )
                }
                Spacer(Modifier.height(24.dp))
                SettingsSection(title = stringResource(R.string.layout_section)) {
                    SettingsLabel(stringResource(R.string.navbar_visibility))
                    Spacer(Modifier.height(8.dp))
                    AppSegmented(
                        choices = visibilityChoices(),
                        selected = settings.showNavbar,
                        onChanged = onShowNavbarChange,
                    )
                    Spacer(Modifier.height(16.dp))
                    SettingsLabel(stringResource(R.string.devotion_visibility))
                    Spacer(Modifier.height(8.dp))
                    AppSegmented(
                        choices = visibilityChoices(),
                        selected = settings.showDevotion,
                        onChanged = onShowDevotionChange,
                    )
                }
                Spacer(Modifier.height(22.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.app_version),
                        color = colors.faint,
                        fontSize = 12.sp,
                    )
                    Text(
                        text = appVersionName(),
                        color = colors.muted,
                        fontSize = 12.sp,
                    )
                }
                if (aiSettings != null) {
                    Spacer(Modifier.height(28.dp))
                    OpenRouterSettings(
                        state = aiSettings,
                        onSignIn = onOpenRouterSignIn,
                        onSignOut = onOpenRouterSignOut,
                        onSaveModel = onSaveModel,
                    )
                    Spacer(Modifier.height(28.dp))
                    DangerZoneSettings(
                        enabled = aiSettings.hasConversation,
                        onClearConversation = onClearConversation,
                    )
                }
            }
        }
    }
}

/** `_SettingsLabel` in the Flutter page: a small muted heading above every control. */
@Composable
private fun SettingsLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        color = appColors.muted,
        fontSize = 10.sp,
        // Compose otherwise inherits the much taller body line height from the theme; Flutter's
        // 10 px label only takes its own font metrics. Keeping the two apart is what made every
        // settings section drift further down the page.
        lineHeight = 12.sp,
        fontWeight = FontWeight.W600,
    )
}

/** One softly grouped settings section, giving related controls a clear visual boundary. */
@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    val colors = appColors
    val shape = RoundedCornerShape(20.dp)
    SettingsLabel(title, modifier = Modifier.padding(start = 2.dp))
    Spacer(Modifier.height(8.dp))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface.copy(alpha = 0.72f), shape)
            .border(1.dp, colors.line.copy(alpha = 0.82f), shape)
            .padding(14.dp),
    ) {
        content()
    }
}

/** The `SafeArea` + bordered row Flutter wrapped the page in, with its back button. */
@Composable
private fun SettingsTopBar(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val colors = appColors
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .heightIn(min = 58.dp)
                .padding(start = 10.dp, top = 5.dp, end = 12.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppGlyphButton(
                glyph = AppGlyph.BACK,
                label = stringResource(R.string.back),
                onClick = onBack,
                fill = colors.surfaceRaised.copy(alpha = 0.72f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.settings),
                color = colors.ink,
                fontSize = 18.sp,
                fontWeight = FontWeight.W600,
            )
        }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(colors.line))
    }
}

@Composable
private fun OpenRouterSettings(
    state: AiSettingsState,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onSaveModel: (String) -> Unit,
) {
    val colors = appColors
    var model by remember(state.modelId) { mutableStateOf(state.modelId) }

    SettingsSection(title = stringResource(R.string.open_router_connection)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .background(colors.surface, RoundedCornerShape(14.dp))
                .border(1.dp, colors.line, RoundedCornerShape(14.dp))
                .padding(horizontal = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppGlyphView(
                glyph = if (state.signedIn) AppGlyph.CHECK else AppGlyph.LOGIN,
                color = colors.ink,
                size = 17.dp,
            )
            Spacer(Modifier.width(9.dp))
            Text(
                text = stringResource(if (state.signedIn) R.string.connected_securely else R.string.not_signed_in),
                color = colors.ink,
                fontSize = 12.sp,
                modifier = Modifier.weight(1f),
            )
            SmallAction(
                label = stringResource(if (state.signedIn) R.string.logout else R.string.login),
                onClick = if (state.signedIn) onSignOut else onSignIn,
            )
        }
        if (!state.signedIn && state.authError != null) {
            Spacer(Modifier.height(9.dp))
            ErrorPanel(state.authError)
        }
        Spacer(Modifier.height(22.dp))
        SettingsLabel(stringResource(R.string.model_id))
        Spacer(Modifier.height(8.dp))
        AppControlSurface(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            color = colors.surfaceRaised.copy(alpha = 0.72f),
            horizontalPadding = 13.dp,
            verticalPadding = 5.dp,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicTextField(
                    value = model,
                    onValueChange = { model = it },
                    singleLine = true,
                    textStyle = TextStyle(color = colors.ink, fontSize = 14.sp, lineHeight = 20.sp),
                    modifier = Modifier.weight(1f),
                ) { innerTextField ->
                    Box {
                        if (model.isEmpty()) {
                            Text(
                                text = "openrouter/free",
                                color = colors.muted,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        innerTextField()
                    }
                }
                Spacer(Modifier.width(8.dp))
                AppGlyphButton(
                    glyph = AppGlyph.SAVE,
                    label = stringResource(R.string.save_model),
                    onClick = { onSaveModel(model) },
                    size = 40.dp,
                    glyphSize = 19.dp,
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = stringResource(R.string.model_helper),
            color = colors.faint,
            fontSize = 11.sp,
            lineHeight = 16.sp,
        )
    }
}

@Composable
private fun SmallAction(label: String, onClick: () -> Unit) {
    AppButton(
        onClick = onClick,
        color = appColors.surfaceRaised.copy(alpha = 0.68f),
        horizontalPadding = 11.dp,
        verticalPadding = 7.dp,
    ) {
        Box(modifier = Modifier.heightIn(min = 18.dp), contentAlignment = Alignment.Center) {
            Text(text = label, color = appColors.ink, fontSize = 11.sp, maxLines = 1)
        }
    }
}

@Composable
private fun ErrorPanel(message: String) {
    val colors = appColors
    Text(
        text = message,
        color = colors.danger,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.dangerSurface, RoundedCornerShape(14.dp))
            .border(1.dp, colors.danger.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .padding(11.dp),
    )
}

@Composable
private fun DangerZoneSettings(enabled: Boolean, onClearConversation: () -> Unit) {
    val colors = appColors
    var confirming by remember { mutableStateOf(false) }

    SettingsLabel(stringResource(R.string.clear_conversation))
    Spacer(Modifier.height(8.dp))
    AppControlSurface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.surfaceRaised.copy(alpha = 0.55f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled) { confirming = true }
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.clear_conversation),
                    color = if (enabled) colors.danger else colors.muted,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.W600,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.clear_conversation_body),
                    color = colors.faint,
                    fontSize = 11.sp,
                )
            }
            AppGlyphView(
                glyph = AppGlyph.DELETE,
                color = if (enabled) colors.danger else colors.faint,
                size = 18.dp,
            )
        }
    }

    if (confirming) {
        Dialog(onDismissRequest = { confirming = false }) {
            AppControlSurface(
                color = colors.surface,
                shape = RoundedCornerShape(28.dp),
                padding = 22.dp,
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.clear_conversation_question),
                        color = colors.ink,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.W600,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.clear_conversation_body),
                        color = colors.muted,
                        fontSize = 13.sp,
                    )
                    Spacer(Modifier.height(18.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        SmallAction(label = stringResource(R.string.cancel), onClick = { confirming = false })
                        Spacer(Modifier.width(8.dp))
                        SmallAction(
                            label = stringResource(R.string.clear),
                            onClick = {
                                confirming = false
                                onClearConversation()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun appearanceChoices(): List<AppChoice<ThemeMode>> = listOf(
    AppChoice(ThemeMode.LIGHT, stringResource(R.string.light)),
    AppChoice(ThemeMode.DARK, stringResource(R.string.dark)),
)

@Composable
private fun navbarStyleChoices(): List<AppChoice<NavBarStyle>> = listOf(
    AppChoice(NavBarStyle.MATERIAL, stringResource(R.string.navbar_style_solid)),
    AppChoice(NavBarStyle.MATERIAL_BLUR, stringResource(R.string.navbar_style_blur)),
)

/**
 * Flutter hardcoded `'中文'` and `'English'` here, so the second option stays Latin even in a
 * Chinese UI.
 */
@Composable
private fun localeChoices(): List<AppChoice<AppLocale>> = listOf(
    AppChoice(AppLocale.ZH_HANT, stringResource(R.string.chinese)),
    AppChoice(AppLocale.EN, "English"),
)

@Composable
private fun visibilityChoices(): List<AppChoice<Boolean>> = listOf(
    AppChoice(true, stringResource(R.string.option_show)),
    AppChoice(false, stringResource(R.string.option_hide)),
)

@Composable
private fun resolvedThemeMode(themeMode: ThemeMode): ThemeMode = resolveThemeMode(themeMode, isSystemInDarkTheme())

/**
 * The brightness [themeMode] means on this device, which is what the appearance control shows as
 * selected: a `SYSTEM` theme lights the segment matching the platform, the way Flutter's resolved
 * theme did.
 */
internal fun resolveThemeMode(themeMode: ThemeMode, isSystemDark: Boolean): ThemeMode = when (themeMode) {
    ThemeMode.SYSTEM -> if (isSystemDark) ThemeMode.DARK else ThemeMode.LIGHT
    ThemeMode.LIGHT -> ThemeMode.LIGHT
    ThemeMode.DARK -> ThemeMode.DARK
}

/**
 * `versionName` of the installed package. The Flutter page printed a hardcoded `1.6.1` that had
 * already drifted from `pubspec.yaml`, so the real one is read instead — a library module cannot
 * see the app's `BuildConfig`, but it can always ask the package manager.
 */
@Composable
private fun appVersionName(): String {
    val context = LocalContext.current
    return remember(context) { installedVersionName(context) } ?: UNKNOWN_VERSION
}

/** `getPackageInfo(pkg, flags)` replaced the `int` flag overload in API 33. */
private fun installedVersionName(context: Context): String? = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.packageManager.getPackageInfo(context.packageName, PackageInfoFlags.of(0L)).versionName
    } else {
        legacyVersionName(context)
    }
}.getOrNull()

@Suppress("DEPRECATION")
private fun legacyVersionName(context: Context): String? =
    context.packageManager.getPackageInfo(context.packageName, 0).versionName

/** Shown when the platform cannot report the version, which should not happen. */
private const val UNKNOWN_VERSION = "—"
