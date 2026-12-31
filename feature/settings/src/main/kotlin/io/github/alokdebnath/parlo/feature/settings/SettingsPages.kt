package io.github.alokdebnath.parlo.feature.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alokdebnath.parlo.core.designsystem.component.AppIconChoice
import io.github.alokdebnath.parlo.core.designsystem.component.BottomAction
import io.github.alokdebnath.parlo.core.designsystem.component.BottomActionBar
import io.github.alokdebnath.parlo.core.designsystem.component.DeviceCanBlur
import io.github.alokdebnath.parlo.core.designsystem.component.IllustratedChoice
import io.github.alokdebnath.parlo.core.designsystem.component.LargeHeaderList
import io.github.alokdebnath.parlo.core.designsystem.component.LauncherNamesChoice
import io.github.alokdebnath.parlo.core.designsystem.component.LocalSystemBlurAllowed
import io.github.alokdebnath.parlo.core.designsystem.component.ParloBackButton
import io.github.alokdebnath.parlo.core.designsystem.component.SwitchRow
import io.github.alokdebnath.parlo.core.designsystem.component.cardGroup
import io.github.alokdebnath.parlo.core.designsystem.component.cardItem
import io.github.alokdebnath.parlo.core.designsystem.component.skeletonCard
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloSpacing
import io.github.alokdebnath.parlo.core.model.CallDisplay
import io.github.alokdebnath.parlo.core.model.DarkMode
import io.github.alokdebnath.parlo.core.model.ThemeStyle

@Composable
fun SettingsPageScreen(
    page: SettingsPage,
    navigator: SettingsNavigator,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    when (page) {
        SettingsPage.BlockNumbers -> BlockNumbersPage(navigator, viewModel)
        SettingsPage.CallDisplay -> CallDisplayPage(navigator, viewModel)
        SettingsPage.CallAlerts -> CallAlertsPage(navigator, viewModel)
        SettingsPage.Answering -> AnsweringPage(navigator, viewModel)
        SettingsPage.QuickDecline -> QuickDeclinePage(navigator, viewModel)
        SettingsPage.Contacts -> ContactSettingsPage(navigator, viewModel)
        SettingsPage.Appearance -> AppearancePage(navigator, viewModel)
        SettingsPage.CallHistory -> CallHistoryPage(navigator)
        SettingsPage.Backup -> BackupPage(navigator, viewModel)
        SettingsPage.About -> AboutPage(navigator)
        SettingsPage.Licence -> LegalTextPage(R.string.feature_settings_licence, "legal/LICENSE", navigator)
        SettingsPage.Notices -> LegalTextPage(R.string.feature_settings_notices, "legal/NOTICE.md", navigator)
    }
}

@Composable
internal fun Page(
    title: Int,
    navigator: SettingsNavigator,
    loaded: Boolean = true,
    bottomActions: List<BottomAction> = emptyList(),
    content: LazyListScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        LargeHeaderList(title = stringResource(title), navigationIcon = { ParloBackButton(navigator::back) }) {
            // Placeholders until the saved settings are read, so switches never flip from defaults.
            if (loaded) content() else skeletonCard("loading", rows = 3)
            item(key = "bottom") { Spacer(Modifier.height(32.dp)) }
        }
        // The page's own actions sit at the bottom, within reach of the thumb, as on One UI.
        if (bottomActions.isNotEmpty()) BottomActionBar(visible = loaded, actions = bottomActions)
    }
}

@Composable
internal fun AppearancePage(navigator: SettingsNavigator, viewModel: SettingsViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val look by viewModel.launcherLook.collectAsStateWithLifecycle()
    val systemBlur = LocalSystemBlurAllowed.current
    val resources = LocalResources.current
    Page(R.string.feature_settings_appearance, navigator, loaded = state.loaded) {
        cardItem("theme") {
            IllustratedChoice(
                options = ThemeStyle.entries,
                selected = state.appearance.themeStyle,
                onSelect = { style -> viewModel.updateAppearance { it.copy(themeStyle = style) } },
                label = { style -> stringResource(style.label()) },
                description = resources.getString(R.string.feature_settings_theme),
            ) { style -> ThemeStylePreview(style) }
        }
        cardItem("dark") {
            IllustratedChoice(
                options = DarkMode.entries,
                selected = state.appearance.darkMode,
                onSelect = { mode -> viewModel.updateAppearance { it.copy(darkMode = mode) } },
                label = { mode -> stringResource(mode.label()) },
                description = resources.getString(R.string.feature_settings_dark_mode),
            ) { mode -> DarkModePreview(mode) }
        }
        cardGroup(
            "blur",
            rows = listOf {
                // Before Android 12 there is no blur to turn on. While Android has turned blur off
                // (battery saver, or the developer option), the switch keeps the user's choice and a note says
                // why it rests.
                Column {
                    SwitchRow(
                        stringResource(R.string.feature_settings_blur),
                        state.appearance.blurEffects && DeviceCanBlur,
                        { on -> viewModel.updateAppearance { it.copy(blurEffects = on) } },
                        subtitle = stringResource(
                            pick(
                                DeviceCanBlur,
                                R.string.feature_settings_blur_summary,
                                R.string.feature_settings_blur_unsupported,
                            ),
                        ),
                        enabled = DeviceCanBlur,
                    )
                    AnimatedVisibility(
                        visible = DeviceCanBlur && !systemBlur && state.appearance.blurEffects,
                        enter = expandVertically(ParloMotion.standard()) + fadeIn(ParloMotion.standard()),
                        exit = shrinkVertically(ParloMotion.standard()) + fadeOut(ParloMotion.standard()),
                    ) {
                        Text(
                            stringResource(R.string.feature_settings_blur_paused),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(horizontal = ParloSpacing.rowInset)
                                .padding(bottom = 14.dp),
                        )
                    }
                }
            },
        )
        cardGroup(
            "messages",
            rows = listOf {
                SwitchRow(
                    stringResource(R.string.feature_settings_separate_messages),
                    state.appearance.separateMessages,
                    { on -> viewModel.updateAppearance { it.copy(separateMessages = on) } },
                    subtitle = stringResource(R.string.feature_settings_separate_messages_summary),
                )
            },
        )
        cardItem("icon") {
            AppIconChoice(
                selected = look.icon,
                onSelect = { icon -> viewModel.selectLauncherLook { it.copy(icon = icon) } },
            )
        }
        cardItem("names") {
            LauncherNamesChoice(
                selected = look.names,
                onSelect = { names -> viewModel.selectLauncherLook { it.copy(names = names) } },
                icon = look.icon,
            )
        }
    }
}

internal fun ThemeStyle.label() = when (this) {
    ThemeStyle.Classic -> R.string.feature_settings_theme_classic
    ThemeStyle.Adaptive -> R.string.feature_settings_theme_adaptive
}

internal fun DarkMode.label() = when (this) {
    DarkMode.System -> R.string.feature_settings_dark_system
    DarkMode.Light -> R.string.feature_settings_dark_light
    DarkMode.Dark -> R.string.feature_settings_dark_dark
}

internal fun pick(condition: Boolean, whenTrue: Int, whenFalse: Int) = if (condition) whenTrue else whenFalse
