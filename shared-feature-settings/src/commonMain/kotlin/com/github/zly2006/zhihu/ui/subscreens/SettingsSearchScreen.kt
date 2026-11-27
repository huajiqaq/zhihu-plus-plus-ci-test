/*
 * Zhihu++ - Free & Ad-Free Zhihu client for all platforms.
 * Copyright (C) 2024-2026, zly2006 <i@zly2006.me>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation (version 3 only).
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.github.zly2006.zhihu.ui.subscreens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.github.zly2006.zhihu.data.AIGC_MARKING_ENABLED_PREFERENCE_KEY
import com.github.zly2006.zhihu.i18n.APP_LANGUAGE_KEY
import com.github.zly2006.zhihu.i18n.AppLocale
import com.github.zly2006.zhihu.i18n.SettingsStrings
import com.github.zly2006.zhihu.markdown.isTiqianMarkdownRendererAvailable
import com.github.zly2006.zhihu.navigation.Account
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.Notification
import com.github.zly2006.zhihu.notification.NotificationType
import com.github.zly2006.zhihu.platform.SettingsStore
import com.github.zly2006.zhihu.platform.defaultAnswerSwitchMode
import com.github.zly2006.zhihu.platform.isAnswerSwipeSupported
import com.github.zly2006.zhihu.platform.isPageTurnSupported
import com.github.zly2006.zhihu.platform.platformName
import com.github.zly2006.zhihu.platform.rememberSettingsStore
import com.github.zly2006.zhihu.reading.READING_PREFERENCES_KEY
import com.github.zly2006.zhihu.reading.ReadingPublishedTimeMode
import com.github.zly2006.zhihu.reading.ReadingTemplateField
import com.github.zly2006.zhihu.reading.isReadingPlayerSupported
import com.github.zly2006.zhihu.reading.loadReadingPreferences
import com.github.zly2006.zhihu.theme.AMOLED_THEME_PREFERENCE_KEY
import com.github.zly2006.zhihu.theme.LocalAppTheme
import com.github.zly2006.zhihu.theme.MIUIX_STYLE_PREFERENCE_KEY
import com.github.zly2006.zhihu.theme.THEME_COLOR_SPEC_PREFERENCE_KEY
import com.github.zly2006.zhihu.theme.THEME_PALETTE_STYLE_PREFERENCE_KEY
import com.github.zly2006.zhihu.theme.THEME_STYLE_PREFERENCE_KEY
import com.github.zly2006.zhihu.theme.ThemeMode
import com.github.zly2006.zhihu.theme.ThemeStyle
import com.github.zly2006.zhihu.theme.miuixThemeAvailable
import com.github.zly2006.zhihu.ui.ANSWER_DOUBLE_TAP_ACTION_PREFERENCE_KEY
import com.github.zly2006.zhihu.ui.ARTICLE_USE_WEBVIEW_PREFERENCE_KEY
import com.github.zly2006.zhihu.ui.AUTO_REFRESH_HOME_ON_STARTUP_PREFERENCE_KEY
import com.github.zly2006.zhihu.ui.components.ANSWER_SWITCH_SENSITIVITY_PREFERENCE_KEY
import com.github.zly2006.zhihu.ui.components.AppCompactTopBar
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppEmptyState
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppScaffold
import com.github.zly2006.zhihu.ui.components.AppSearchField
import com.github.zly2006.zhihu.ui.components.DISABLE_BOTTOM_SHEET_ROUNDED_CORNERS_PREFERENCE_KEY
import com.github.zly2006.zhihu.ui.components.SettingItem
import com.github.zly2006.zhihu.ui.components.SettingItemGroup
import com.github.zly2006.zhihu.ui.components.SettingsContent
import com.github.zly2006.zhihu.ui.components.appGroupedPageBackground
import com.github.zly2006.zhihu.ui.components.pageTurnViewportWithGuide
import com.github.zly2006.zhihu.ui.components.rememberPageTurnTarget
import com.github.zly2006.zhihu.ui.components.settingSkinIsMiuix
import com.github.zly2006.zhihu.ui.isLegacyWebViewSupported
import com.github.zly2006.zhihu.ui.rememberObservedSetting
import com.github.zly2006.zhihu.viewmodel.ANSWER_VOTEUP_THRESHOLD_PREFERENCE_KEY
import com.github.zly2006.zhihu.viewmodel.ARTICLE_FOLLOWERS_THRESHOLD_PREFERENCE_KEY
import com.github.zly2006.zhihu.viewmodel.ARTICLE_VOTEUP_THRESHOLD_PREFERENCE_KEY
import com.github.zly2006.zhihu.viewmodel.QUALITY_FILTER_MODE_PREFERENCE_KEY
import com.github.zly2006.zhihu.viewmodel.QUESTION_ANSWER_THRESHOLD_PREFERENCE_KEY
import com.github.zly2006.zhihu.viewmodel.QUESTION_FOLLOWERS_THRESHOLD_PREFERENCE_KEY
import com.github.zly2006.zhihu.viewmodel.QualityFilterMode
import com.github.zly2006.zhihu.viewmodel.VIDEO_FOLLOWERS_THRESHOLD_PREFERENCE_KEY
import com.github.zly2006.zhihu.viewmodel.VIDEO_VOTE_THRESHOLD_PREFERENCE_KEY

const val SETTINGS_SEARCH_BACK_BUTTON_TAG = "settings_search_back_button"

const val SETTINGS_SEARCH_INPUT_TAG = "settingsSearch.input"
const val SETTINGS_SEARCH_RESULTS_TAG = "settingsSearch.results"

/** 搜索结果依赖的父项。条件不满足时目标行被隐藏或禁用：结果下方写 [hint]，点击跳到 [parent] 并高亮它。 */
private class SettingsSearchRequirement(
    val hint: @Composable () -> String,
    val parent: @Composable () -> NavDestination,
    val isMet: @Composable (SettingsStore) -> Boolean,
)

private enum class SettingsSearchSection(
    val title: () -> String,
) {
    Appearance({ SettingsStrings.appearance }),
    Navigation({ SettingsStrings.navigationInteraction }),
    Reading({ SettingsStrings.readingLayout }),
    Feed({ SettingsStrings.recommendationsFeed }),
    PageTurning({ if (platformName != "Android") SettingsStrings.pageTurning else SettingsStrings.einkPageTurning }),
    Playback({ SettingsStrings.readingPlayback }),
    Filtering({ SettingsStrings.contentFilter }),
    System({ SettingsStrings.systemUpdates }),
    Notifications({ SettingsStrings.notificationSettings }),
    SystemNotifications({ SettingsStrings.systemNotificationSection }),
    AccountSecurity({ SettingsStrings.accountSecurity }),
    About({ SettingsStrings.about }),
    WebDav({ SettingsStrings.webdavSync }),
}

private data class SettingsSearchEntry(
    val id: String,
    val title: String,
    val section: SettingsSearchSection,
    val description: String,
    val destination: NavDestination,
    val keywords: List<String> = emptyList(),
    val requirement: SettingsSearchRequirement? = null,
) {
    fun matches(query: String): Boolean {
        val normalizedTerms = query
            .trim()
            .lowercase()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
        if (normalizedTerms.isEmpty()) return true
        val searchableText = buildString {
            append(title)
            append('\n')
            append(section.title())
            append('\n')
            append(description)
            if (keywords.isNotEmpty()) {
                append('\n')
                append(keywords.joinToString(" "))
            }
        }.lowercase()
        return normalizedTerms.all(searchableText::contains)
    }
}

private val requiresFloatingBottomBar = SettingsSearchRequirement(
    hint = { SettingsStrings.requiresFloatingBar },
    parent = { Account.AppearanceSettings(setting = FLOATING_BOTTOM_BAR_PREFERENCE_KEY) },
    isMet = { settings -> rememberObservedSetting(settings, FLOATING_BOTTOM_BAR_PREFERENCE_KEY) { getBoolean(FLOATING_BOTTOM_BAR_PREFERENCE_KEY, true) }.value },
)
private val requiresMiuixSkin = SettingsSearchRequirement(
    hint = { SettingsStrings.requiresMiuixSkin },
    parent = { Account.AppearanceSettings(setting = THEME_STYLE_PREFERENCE_KEY) },
    isMet = { LocalAppTheme.current.style == ThemeStyle.MIUIX },
)
private val requiresCustomColor = SettingsSearchRequirement(
    hint = { if (LocalAppTheme.current.style == ThemeStyle.MIUIX) SettingsStrings.requiresMaterialSkin else SettingsStrings.requiresCustomColors },
    parent = { Account.AppearanceSettings(setting = if (LocalAppTheme.current.style == ThemeStyle.MIUIX) THEME_STYLE_PREFERENCE_KEY else "dynamicColor") },
    isMet = { !LocalAppTheme.current.snapshot.useDynamicColor && LocalAppTheme.current.style != ThemeStyle.MIUIX },
)
private val requiresDarkMode = SettingsSearchRequirement(
    hint = { SettingsStrings.darkModeOnly },
    parent = { Account.AppearanceSettings(setting = "nightMode") },
    isMet = { LocalAppTheme.current.snapshot.themeMode != ThemeMode.LIGHT },
)
private val requiresTiqianMarkdown = SettingsSearchRequirement(
    hint = { SettingsStrings.requiresTiqian },
    parent = { Account.ReadingSettings(setting = TIQIAN_MARKDOWN_PREFERENCE_KEY) },
    isMet = { settings -> rememberObservedSetting(settings, TIQIAN_MARKDOWN_PREFERENCE_KEY) { getBoolean(TIQIAN_MARKDOWN_PREFERENCE_KEY, false) }.value },
)
private val requiresAnswerSwitch = SettingsSearchRequirement(
    hint = { SettingsStrings.requiresAnswerSwitch },
    parent = { Account.ReadingSettings(setting = "answerSwitchMode") },
    isMet = { settings -> rememberObservedSetting(settings, "answerSwitchMode") { getString("answerSwitchMode", defaultAnswerSwitchMode) }.value != "off" },
)
private val requiresQualityFilter = SettingsSearchRequirement(
    hint = { SettingsStrings.requiresQualityFilter },
    parent = { Account.RecommendSettings(setting = QUALITY_FILTER_MODE_PREFERENCE_KEY) },
    isMet = { settings -> rememberObservedSetting(settings, QUALITY_FILTER_MODE_PREFERENCE_KEY) { getString(QUALITY_FILTER_MODE_PREFERENCE_KEY, QualityFilterMode.RULES.name) }.value != QualityFilterMode.OFF.name },
)
private val requiresTopicBlocking = SettingsSearchRequirement(
    hint = { SettingsStrings.requiresTopicBlocking },
    parent = { Account.RecommendSettings(setting = "enableTopicBlocking") },
    isMet = { settings -> rememberObservedSetting(settings, "enableTopicBlocking") { getBoolean("enableTopicBlocking", true) }.value },
)
private val requiresPublishedAt = SettingsSearchRequirement(
    hint = { SettingsStrings.requiresPublicationTime },
    parent = { Account.ReadingPlaybackSettings(setting = READING_PLAYBACK_FIELD_ORDER_KEY) },
    isMet = { settings -> ReadingTemplateField.PublishedAt in rememberObservedSetting(settings, READING_PREFERENCES_KEY) { loadReadingPreferences(this) }.value.enabledFields },
)
private val requiresRelativeTime = SettingsSearchRequirement(
    hint = { SettingsStrings.requiresRelativeTime },
    parent = { Account.ReadingPlaybackSettings(setting = READING_PLAYBACK_PUBLISHED_TIME_MODE_KEY) },
    isMet = { settings ->
        rememberObservedSetting(settings, READING_PREFERENCES_KEY) { loadReadingPreferences(this) }.value.let {
            ReadingTemplateField.PublishedAt in it.enabledFields && it.publishedTimeMode == ReadingPublishedTimeMode.Relative
        }
    },
)
private val requiresReadingComments = SettingsSearchRequirement(
    hint = { SettingsStrings.requiresReadComments },
    parent = { Account.ReadingPlaybackSettings(setting = READING_PLAYBACK_FIELD_ORDER_KEY) },
    isMet = { settings -> ReadingTemplateField.Comments in rememberObservedSetting(settings, READING_PREFERENCES_KEY) { loadReadingPreferences(this) }.value.enabledFields },
)
private val requiresCommentDetails = SettingsSearchRequirement(
    hint = { SettingsStrings.requiresCommentDetails },
    parent = { Account.ReadingPlaybackSettings(setting = READING_PLAYBACK_COMMENT_COUNT_KEY) },
    isMet = { settings -> rememberObservedSetting(settings, READING_PREFERENCES_KEY) { loadReadingPreferences(this) }.value.shouldLoadComments },
)

/** 对外链接只能高亮设置目录登记的键，不能把任意参数当成设置值写入地址。 */
val linkableSettingsDestinations: Set<NavDestination> by lazy { buildSettingsSearchEntries().mapTo(mutableSetOf()) { it.destination } }

private fun buildSettingsSearchEntries() = buildList {
    add(
        SettingsSearchEntry(
            id = "appearance.appLanguage",
            title = SettingsStrings.appLanguage,
            section = SettingsSearchSection.Appearance,
            description = SettingsStrings.appLanguageDescription,
            destination = Account.AppearanceSettings(setting = APP_LANGUAGE_KEY),
            keywords = listOf("语言", "界面语言", "Language", "English", "中文", "简体中文", "system", "跟随系统", "Simplified Chinese", "system default"),
        ),
    )
    add(SettingsSearchEntry("appearance.bottomSheetCorners", SettingsStrings.squarePopups, SettingsSearchSection.Appearance, SettingsStrings.squarePopupsDescription, Account.AppearanceSettings(setting = DISABLE_BOTTOM_SHEET_ROUNDED_CORNERS_PREFERENCE_KEY), listOf("评论圆角", "popup", "直角")))

    add(SettingsSearchEntry("appearance.nightMode", SettingsStrings.themeMode, SettingsSearchSection.Appearance, SettingsStrings.searchThemeModeDescription, Account.AppearanceSettings(setting = "nightMode"), listOf("夜间模式", "深色模式", "暗色模式", "浅色模式", "跟随系统", "night mode", "dark theme", "light theme", "system default")))
    add(SettingsSearchEntry("appearance.dynamicColor", SettingsStrings.searchDynamicColor, SettingsSearchSection.Appearance, SettingsStrings.searchDynamicColorDescription, Account.AppearanceSettings(setting = "dynamicColor"), listOf("动态颜色", "壁纸取色", "主题色", "Monet", "dynamic color", "wallpaper color", "theme color")))
    add(SettingsSearchEntry("appearance.paletteStyle", SettingsStrings.paletteStyle, SettingsSearchSection.Appearance, SettingsStrings.searchPaletteDescription, Account.AppearanceSettings(setting = THEME_PALETTE_STYLE_PREFERENCE_KEY), listOf("颜色风格", "palette", "expressive")))
    add(SettingsSearchEntry("appearance.colorSpec", SettingsStrings.colorSpecification, SettingsSearchSection.Appearance, SettingsStrings.searchColorSpecDescription, Account.AppearanceSettings(setting = THEME_COLOR_SPEC_PREFERENCE_KEY), listOf("颜色算法", "spec 2025")))
    add(SettingsSearchEntry("appearance.amoled", SettingsStrings.amoledBlack, SettingsSearchSection.Appearance, SettingsStrings.searchAmoledDescription, Account.AppearanceSettings(setting = AMOLED_THEME_PREFERENCE_KEY), listOf("纯黑", "OLED"), requiresDarkMode))
    add(SettingsSearchEntry("appearance.landscapeListDetail", SettingsStrings.landscapeListDetail, SettingsSearchSection.Navigation, landscapeListDetailDescription, Account.NavigationSettings(setting = LANDSCAPE_LIST_DETAIL_PREFERENCE_KEY), listOf("双栏", "分栏", "平板", "横屏")))
    add(SettingsSearchEntry("appearance.fontScale", SettingsStrings.fontSize, SettingsSearchSection.Reading, SettingsStrings.searchFontSizeDescription, Account.ReadingSettings(setting = "fontScale"), listOf("字体大小", "内容字体", "正文字号", "font size", "text size")))
    add(SettingsSearchEntry("appearance.feedCardStyle", SettingsStrings.feedCardStyle, SettingsSearchSection.Appearance, SettingsStrings.searchFeedStyleDescription, Account.AppearanceSettings(setting = FEED_CARD_STYLE_PREFERENCE_KEY), listOf("卡片", "分割线", "分隔线", "列表样式")))
    add(SettingsSearchEntry("appearance.showFeedThumbnail", SettingsStrings.showFeedThumbnails, SettingsSearchSection.Feed, SettingsStrings.searchFeedThumbnailsDescription, Account.FeedSettings(setting = "showFeedThumbnail"), listOf("图片", "封面")))
    add(SettingsSearchEntry("appearance.showRefreshFab", SettingsStrings.showRefreshButton, SettingsSearchSection.Feed, SettingsStrings.showRefreshButtonDescription, Account.FeedSettings(setting = "showRefreshFab"), listOf("刷新按钮", "浮动按钮")))
    if (isLegacyWebViewSupported) {
        add(
            SettingsSearchEntry(
                "appearance.webviewRender",
                SettingsStrings.legacyWebview,
                SettingsSearchSection.Reading,
                SettingsStrings.searchLegacyWebviewDescription,
                Account.ReadingSettings(setting = ARTICLE_USE_WEBVIEW_PREFERENCE_KEY),
            ),
        )
    }
    add(SettingsSearchEntry("appearance.titleAutoHide", SettingsStrings.autoHideAnswerTitle, SettingsSearchSection.Reading, SettingsStrings.searchHideTitleDescription, Account.ReadingSettings(setting = "titleAutoHide"), listOf("标题栏")))
    add(SettingsSearchEntry("appearance.autoHideArticleBottomBar", SettingsStrings.autoHideAnswerToolbar, SettingsSearchSection.Reading, SettingsStrings.searchHideToolbarDescription, Account.ReadingSettings(setting = "autoHideArticleBottomBar")))
    add(SettingsSearchEntry("appearance.buttonSkipAnswer", SettingsStrings.nextAnswerButton, SettingsSearchSection.Reading, SettingsStrings.nextAnswerButtonDescription, Account.ReadingSettings(setting = "buttonSkipAnswer"), listOf("下一个回答")))
    add(SettingsSearchEntry("appearance.pinAnswerDate", SettingsStrings.pinAnswerDate, SettingsSearchSection.Reading, SettingsStrings.searchPinDateDescription, Account.ReadingSettings(setting = "pinAnswerDate")))
    if (isAnswerSwipeSupported) {
        add(SettingsSearchEntry("appearance.answerSwitchMode", SettingsStrings.answerSwitchGesture, SettingsSearchSection.Reading, SettingsStrings.searchAnswerSwitchDescription, Account.ReadingSettings(setting = "answerSwitchMode"), listOf("手势", "上下滑动", "左右滑动", "切换回答")))
    }
    if (isPageTurnSupported) {
        if (platformName == "Android") {
            add(SettingsSearchEntry("appearance.pageTurnVolume", SettingsStrings.volumeKeyPageTurn, SettingsSearchSection.PageTurning, SettingsStrings.searchVolumePageTurnDescription, Account.PageTurnSettings(setting = PREF_VOLUME_KEY_PAGE_TURN), listOf("电纸书", "翻页")))
        }
        add(SettingsSearchEntry("appearance.pageTurnSwitchAnswer", SettingsStrings.pageTurnSwitchAnswer, SettingsSearchSection.PageTurning, SettingsStrings.searchPageTurnAnswerDescription, Account.PageTurnSettings(setting = PREF_PAGE_TURN_SWITCH_ANSWER), listOf("电纸书", "翻页", "上一个回答", "下一个回答")))
        add(SettingsSearchEntry("appearance.pageTurnFab", SettingsStrings.showPageTurnButton, SettingsSearchSection.PageTurning, SettingsStrings.showPageTurnButtonDescription, Account.PageTurnSettings(setting = PREF_SHOW_PAGE_TURN_FAB), listOf("电纸书", "翻页")))
        add(SettingsSearchEntry("appearance.pageTurnDistance", SettingsStrings.pageTurnDistance, SettingsSearchSection.PageTurning, SettingsStrings.searchPageTurnDistanceDescription, Account.PageTurnSettings(setting = PREF_PAGE_TURN_PERCENT), listOf("电纸书", "翻页", "重叠")))
        add(SettingsSearchEntry("appearance.pageTurnGuide", SettingsStrings.showPageTurnGuide, SettingsSearchSection.PageTurning, SettingsStrings.searchPageTurnGuideDescription, Account.PageTurnSettings(setting = PREF_SHOW_PAGE_TURN_GUIDE), listOf("电纸书", "翻页", "引导线")))
        add(SettingsSearchEntry("appearance.contentEndMarker", SettingsStrings.showContentEndMarker, SettingsSearchSection.PageTurning, SettingsStrings.searchContentEndDescription, Account.PageTurnSettings(setting = PREF_SHOW_CONTENT_END_MARKER), listOf("电纸书", "翻页", "阅读结束", "内容末尾")))
    }
    add(SettingsSearchEntry("appearance.answerDoubleTapAction", SettingsStrings.answerDoubleTap, SettingsSearchSection.Reading, SettingsStrings.searchDoubleTapDescription, Account.ReadingSettings(setting = ANSWER_DOUBLE_TAP_ACTION_PREFERENCE_KEY), listOf("双击")))
    add(
        SettingsSearchEntry(
            "appearance.bottomBar",
            SettingsStrings.bottomNavigationBar,
            SettingsSearchSection.Navigation,
            SettingsStrings.searchBottomBarDescription,
            Account.NavigationSettings(setting = APPEARANCE_SETTINGS_BOTTOM_BAR_SECTION_KEY),
            listOf(
                "启动默认页面",
                "底部栏",
                "主页",
                "首页",
                "关注",
                "日报",
                "热榜",
                "历史",
                "浏览历史",
                "收藏",
                "收藏夹",
                "账号",
                "回到顶部",
                "双击刷新",
                "自动隐藏底栏",
            ),
        ),
    )
    add(SettingsSearchEntry("appearance.shareAction", SettingsStrings.shareAction, SettingsSearchSection.Navigation, SettingsStrings.searchShareActionDescription, Account.NavigationSettings(setting = "shareAction"), listOf("复制链接", "分享链接", "分享按钮")))
    add(SettingsSearchEntry("appearance.showSearchHotSearch", SettingsStrings.showHotSearches, SettingsSearchSection.Navigation, SettingsStrings.searchHotSearchesDescription, Account.NavigationSettings(setting = "showSearchHotSearch"), listOf("热搜")))
    add(SettingsSearchEntry("appearance.showSearchHistory", SettingsStrings.recordSearchHistory, SettingsSearchSection.Navigation, SettingsStrings.searchHistoryDescription, Account.NavigationSettings(setting = "showSearchHistory"), listOf("搜索记录", "历史记录", "清除搜索历史")))
    add(SettingsSearchEntry("navigation.pageTransition", SettingsStrings.pageTransition, SettingsSearchSection.Navigation, SettingsStrings.searchPageTransitionDescription, Account.NavigationSettings(setting = PAGE_TRANSITION_PREFERENCE_KEY), listOf("动画", "转场", "侧滑", "AOSP", "返回手势", "预测性返回", "预测式返回", "back gesture", "predictive back")))
    add(SettingsSearchEntry("appearance.appBlur", SettingsStrings.floatingGlass, SettingsSearchSection.Appearance, SettingsStrings.searchFloatingGlassDescription, Account.AppearanceSettings(setting = APP_BLUR_PREFERENCE_KEY), listOf("模糊", "玻璃", "背景")))
    add(SettingsSearchEntry("appearance.floatingBottomBar", SettingsStrings.floatingBottomBar, SettingsSearchSection.Appearance, SettingsStrings.searchFloatingBarDescription, Account.AppearanceSettings(setting = FLOATING_BOTTOM_BAR_PREFERENCE_KEY), listOf("底栏", "浮动", "悬浮", "导航栏")))
    add(SettingsSearchEntry("appearance.floatingBottomBarStyle", SettingsStrings.floatingBottomBarStyle, SettingsSearchSection.Appearance, SettingsStrings.searchFloatingBarStyleDescription, Account.AppearanceSettings(setting = FLOATING_BOTTOM_BAR_STYLE_PREFERENCE_KEY), listOf("Apple", "苹果", "液态玻璃", "底栏样式", "折射"), requiresFloatingBottomBar))
    add(SettingsSearchEntry("reading.contentAndHome", SettingsStrings.typography, SettingsSearchSection.Reading, SettingsStrings.searchTypographyDescription, Account.ReadingSettings(setting = "contentAndHome"), listOf("正文排版", "提椠", "Markdown", "排版恢复默认", "重置排版")))
    if (isTiqianMarkdownRendererAvailable) {
        add(SettingsSearchEntry("reading.tiqianMarkdown", SettingsStrings.tiqianRenderer, SettingsSearchSection.Reading, SettingsStrings.searchTiqianDescription, Account.ReadingSettings(setting = TIQIAN_MARKDOWN_PREFERENCE_KEY), listOf("提椠", "Markdown", "正文渲染", "排版引擎")))
        add(SettingsSearchEntry("reading.tiqianMathFont", SettingsStrings.sansMathFont, SettingsSearchSection.Reading, SettingsStrings.searchMathFontDescription, Account.ReadingSettings(setting = TIQIAN_MATH_FONT_PREFERENCE_KEY), listOf("公式", "数学字体", "Lete", "STIX"), requiresTiqianMarkdown))
    }
    if (isReadingPlayerSupported) {
        add(SettingsSearchEntry("playback.preview", SettingsStrings.readingTemplate, SettingsSearchSection.Playback, SettingsStrings.searchReadingPreviewDescription, Account.ReadingPlaybackSettings(setting = READING_PLAYBACK_TEMPLATE_PREVIEW_KEY), listOf("朗读预览", "模板")))
        add(SettingsSearchEntry("playback.fields", SettingsStrings.readingContent, SettingsSearchSection.Playback, SettingsStrings.searchReadingFieldsDescription, Account.ReadingPlaybackSettings(setting = READING_PLAYBACK_FIELD_ORDER_KEY), listOf("朗读", "标题", "作者", "时间", "顺序")))
        add(SettingsSearchEntry("playback.publishedTimeMode", SettingsStrings.timeFormat, SettingsSearchSection.Playback, SettingsStrings.searchTimeFormatDescription, Account.ReadingPlaybackSettings(setting = READING_PLAYBACK_PUBLISHED_TIME_MODE_KEY), listOf("发布时间", "相对时间", "绝对时间"), requiresPublishedAt))
        add(SettingsSearchEntry("playback.relativeTimePrecision", SettingsStrings.relativeTimePrecision, SettingsSearchSection.Playback, SettingsStrings.searchTimePrecisionDescription, Account.ReadingPlaybackSettings(setting = READING_PLAYBACK_RELATIVE_TIME_PRECISION_KEY), listOf("发布时间", "相对时间", "精度"), requiresRelativeTime))
        add(SettingsSearchEntry("playback.comments", SettingsStrings.readCommentCount, SettingsSearchSection.Playback, SettingsStrings.searchCommentCountDescription, Account.ReadingPlaybackSettings(setting = READING_PLAYBACK_COMMENT_COUNT_KEY), listOf("评论", "朗读"), requiresReadingComments))
        add(SettingsSearchEntry("playback.commentAuthor", SettingsStrings.readCommentAuthor, SettingsSearchSection.Playback, SettingsStrings.searchCommentAuthorDescription, Account.ReadingPlaybackSettings(setting = READING_PLAYBACK_COMMENT_AUTHOR_KEY), listOf("评论", "作者"), requiresCommentDetails))
        add(SettingsSearchEntry("playback.commentOrder", SettingsStrings.commentOrder, SettingsSearchSection.Playback, SettingsStrings.searchCommentOrderDescription, Account.ReadingPlaybackSettings(setting = READING_PLAYBACK_COMMENT_ORDER_KEY), listOf("评论", "排序", "热度"), requiresCommentDetails))
        add(SettingsSearchEntry("playback.queue", SettingsStrings.queueLimit, SettingsSearchSection.Playback, SettingsStrings.searchQueueLimitDescription, Account.ReadingPlaybackSettings(setting = READING_PLAYBACK_QUEUE_LIMIT_KEY), listOf("队列", "连续播放", "朗读")))
        add(SettingsSearchEntry("playback.transition", SettingsStrings.transitionBetweenItems, SettingsSearchSection.Playback, SettingsStrings.searchTransitionDescription, Account.ReadingPlaybackSettings(setting = READING_PLAYBACK_TRANSITION_KEY), listOf("过渡", "条目过渡", "朗读")))
    }

    add(SettingsSearchEntry("recommend.recommendationMode", SettingsStrings.recommendationAlgorithm, SettingsSearchSection.Feed, SettingsStrings.searchRecommendationDescription, Account.FeedSettings(setting = "recommendationMode"), listOf("推荐来源", "Web 推荐", "Android 推荐", "本地推荐", "混合推荐")))
    add(SettingsSearchEntry("recommend.loginForRecommendation", SettingsStrings.recommendationLogin, SettingsSearchSection.Feed, SettingsStrings.searchRecommendationLoginDescription, Account.FeedSettings(setting = "loginForRecommendation")))
    add(SettingsSearchEntry("recommend.qualityFilterMode", SettingsStrings.qualityBlocking, SettingsSearchSection.Filtering, SettingsStrings.searchQualityFilterDescription, Account.RecommendSettings(setting = QUALITY_FILTER_MODE_PREFERENCE_KEY), listOf("低质量", "屏蔽规则", "隐藏", "low quality filter", "blocking rules")))
    add(SettingsSearchEntry("recommend.enableContentFilter", SettingsStrings.smartContentFilter, SettingsSearchSection.Filtering, SettingsStrings.searchSmartFilterDescription, Account.RecommendSettings(setting = "enableContentFilter")))
    add(SettingsSearchEntry("recommend.filterFollowedUserContent", SettingsStrings.filterFollowedUsers, SettingsSearchSection.Filtering, SettingsStrings.searchFollowedUsersDescription, Account.RecommendSettings(setting = "filterFollowedUserContent")))
    add(SettingsSearchEntry("recommend.enableKeywordBlocking", SettingsStrings.enableKeywordBlocking, SettingsSearchSection.Filtering, SettingsStrings.searchKeywordBlockingDescription, Account.RecommendSettings(setting = "enableKeywordBlocking"), listOf("关键词", "屏蔽词", "keyword filter", "blocked words")))
    add(SettingsSearchEntry("recommend.enableUserBlocking", SettingsStrings.enableUserBlocking, SettingsSearchSection.Filtering, SettingsStrings.searchUserBlockingDescription, Account.RecommendSettings(setting = "enableUserBlocking"), listOf("作者屏蔽", "屏蔽用户")))
    add(SettingsSearchEntry("recommend.enableTopicBlocking", SettingsStrings.enableTopicBlocking, SettingsSearchSection.Filtering, SettingsStrings.searchTopicBlockingDescription, Account.RecommendSettings(setting = "enableTopicBlocking"), listOf("话题屏蔽", "屏蔽话题")))
    add(SettingsSearchEntry("recommend.topicBlockingThreshold", SettingsStrings.topicBlockingThreshold, SettingsSearchSection.Filtering, SettingsStrings.searchTopicThresholdDescription, Account.RecommendSettings(setting = "topicBlockingThreshold"), listOf("主题阈值"), requiresTopicBlocking))
    add(SettingsSearchEntry("recommend.blockZhihuAdPlatform", SettingsStrings.blockAdPlatform, SettingsSearchSection.Filtering, SettingsStrings.searchBlockAdsDescription, Account.RecommendSettings(setting = "blockZhihuAdPlatform"), listOf("广告")))
    add(SettingsSearchEntry("recommend.blockZhihuSchool", SettingsStrings.blockZhihuSchool, SettingsSearchSection.Filtering, SettingsStrings.searchBlockSchoolDescription, Account.RecommendSettings(setting = "blockZhihuSchool"), listOf("学堂")))
    add(SettingsSearchEntry("recommend.blockWeChatOfficialAccount", SettingsStrings.blockWechatArticles, SettingsSearchSection.Filtering, SettingsStrings.searchBlockWechatDescription, Account.RecommendSettings(setting = "blockWeChatOfficialAccount"), listOf("微信")))
    add(SettingsSearchEntry("recommend.blockPaidContent", SettingsStrings.blockPaidContent, SettingsSearchSection.Filtering, SettingsStrings.searchBlockPaidDescription, Account.RecommendSettings(setting = "blockPaidContent"), listOf("盐选", "付费")))
    add(SettingsSearchEntry("recommend.reverseBlock", SettingsStrings.reverseBlocking, SettingsSearchSection.Filtering, SettingsStrings.searchReverseBlockingDescription, Account.RecommendSettings(setting = "reverseBlock")))
    add(
        SettingsSearchEntry(
            id = "recommend.blocklist",
            title = SettingsStrings.manageBlocklist,
            section = SettingsSearchSection.Filtering,
            description = SettingsStrings.searchBlocklistDescription,
            destination = Account.RecommendSettings.Blocklist,
            keywords = listOf("黑名单", "屏蔽词", "问题关键词", "回答关键词", "作用范围", "屏蔽用户", "屏蔽话题", "blacklist", "blocklist"),
        ),
    )
    add(
        SettingsSearchEntry(
            id = "recommend.blockedHistory",
            title = SettingsStrings.blockedHistory,
            section = SettingsSearchSection.Filtering,
            description = SettingsStrings.searchBlockedHistoryDescription,
            destination = Account.RecommendSettings.BlockedFeedHistory,
            keywords = listOf("过滤记录"),
        ),
    )

    add(SettingsSearchEntry("system.githubToken", "GitHub Token", SettingsSearchSection.System, SettingsStrings.searchGithubTokenDescription, Account.SystemAndUpdateSettings(setting = "githubToken"), listOf("限速", "更新检查", "令牌")))
    add(SettingsSearchEntry("system.checkNightlyUpdates", SettingsStrings.checkNightlyUpdates, SettingsSearchSection.System, SettingsStrings.searchNightlyDescription, Account.SystemAndUpdateSettings(setting = "checkNightlyUpdates"), listOf("每日构建")))
    add(SettingsSearchEntry("system.allowTelemetry", SettingsStrings.allowTelemetry, SettingsSearchSection.System, SettingsStrings.searchTelemetryDescription, Account.SystemAndUpdateSettings(setting = "allowTelemetry"), listOf("统计", "隐私", "数据收集", "使用数据")))
    add(SettingsSearchEntry("system.aigcMarking", SettingsStrings.aigcMarking, SettingsSearchSection.System, SettingsStrings.searchAigcDescription, Account.SystemAndUpdateSettings(setting = AIGC_MARKING_ENABLED_PREFERENCE_KEY), listOf("AI", "AIGC")))
    add(SettingsSearchEntry("system.reminder", SettingsStrings.usageReminder, SettingsSearchSection.System, SettingsStrings.searchReminderDescription, Account.SystemAndUpdateSettings(setting = CONTINUOUS_USAGE_REMINDER_INTERVAL_MINUTES_KEY), listOf("连续使用", "休息提醒")))
    if (platformName == "macOS") {
        add(
            SettingsSearchEntry(
                "system.macosQuitOnWindowClose",
                SettingsStrings.quitOnWindowClose,
                SettingsSearchSection.System,
                SettingsStrings.searchQuitWindowDescription,
                Account.SystemAndUpdateSettings(setting = MACOS_QUIT_ON_WINDOW_CLOSE_PREFERENCE_KEY),
                listOf("macOS", "退出应用", "关闭窗口", "退出程序"),
            ),
        )
    }

    add(SettingsSearchEntry("notification.autoMarkAsRead", SettingsStrings.autoMarkNotificationsRead, SettingsSearchSection.Notifications, SettingsStrings.searchAutoMarkReadDescription, Notification.NotificationSettings(setting = "autoMarkAsRead"), listOf("已读", "标记已读")))
    add(SettingsSearchEntry("notification.unreadBadge", SettingsStrings.showUnreadBadge, SettingsSearchSection.Notifications, SettingsStrings.searchUnreadBadgeDescription, Notification.NotificationSettings(setting = "unreadBadge"), listOf("角标", "红点", "未读数", "notification badge", "unread count")))
    add(SettingsSearchEntry("notification.resetReadRecords", SettingsStrings.resetReadRecords, SettingsSearchSection.Notifications, SettingsStrings.searchResetReadRecordsDescription, Notification.NotificationSettings(setting = "resetReadRecords"), listOf("已读", "清除已读", "重置", "公告", "作者想法")))
    val systemNotificationSummary = if (platformName == "Android") {
        SettingsStrings.androidSystemNotificationsSummary
    } else {
        SettingsStrings.systemNotificationsUnsupported
    }
    add(SettingsSearchEntry("notification.systemNotifications", SettingsStrings.systemNotifications, SettingsSearchSection.Notifications, systemNotificationSummary, Notification.NotificationSettings(setting = "systemNotifications"), listOf("系统通知", "后台通知", "通知权限", "通知通道", "system notifications", "background notifications", "notification permission", "notification channels")))
    NotificationType.entries.forEach { type ->
        add(SettingsSearchEntry("notification.system.${type.name}", type.displayName, SettingsSearchSection.SystemNotifications, systemNotificationSummary, Notification.NotificationSettings(setting = "systemNotification_${type.name}"), listOf("系统通知", "订阅", "后台通知")))
    }
    add(SettingsSearchEntry("notification.displayInAppNotifications", SettingsStrings.showInAppNotifications, SettingsSearchSection.Notifications, SettingsStrings.searchInAppNotificationsDescription, Notification.NotificationSettings(setting = "displayInAppNotifications"), NotificationType.entries.map { it.displayName }))

    if (miuixThemeAvailable) {
        add(SettingsSearchEntry("appearance.uiThemeStyle", SettingsStrings.interfaceSkin, SettingsSearchSection.Appearance, SettingsStrings.searchInterfaceSkinDescription, Account.AppearanceSettings(setting = THEME_STYLE_PREFERENCE_KEY), listOf("皮肤", "Miuix", "HyperOS", "Material", "M3E")))
        add(SettingsSearchEntry("appearance.miuixStyle", SettingsStrings.hyperosStyle, SettingsSearchSection.Appearance, SettingsStrings.searchHyperosStyleDescription, Account.AppearanceSettings(setting = MIUIX_STYLE_PREFERENCE_KEY), listOf("Miuix", "OS3", "OS4", "OS 3", "OS 4", "HyperOS3", "HyperOS4", "HyperOS 3", "HyperOS 4", "子风格"), requiresMiuixSkin))
    }
    add(SettingsSearchEntry("appearance.customColor", SettingsStrings.customThemeColor, SettingsSearchSection.Appearance, SettingsStrings.searchCustomColorDescription, Account.AppearanceSettings(setting = APPEARANCE_SETTINGS_CUSTOM_COLOR_KEY), listOf("主题色", "强调色", "颜色", "theme color", "accent color"), requiresCustomColor))
    add(SettingsSearchEntry("appearance.backgroundColor", SettingsStrings.customBackgroundColor, SettingsSearchSection.Appearance, SettingsStrings.searchBackgroundColorDescription, Account.AppearanceSettings(setting = APPEARANCE_SETTINGS_BACKGROUND_COLOR_KEY), listOf("背景色", "背景")))
    add(SettingsSearchEntry("appearance.browserToolbarColor", SettingsStrings.openBrowserThemeColor, SettingsSearchSection.Appearance, SettingsStrings.searchBrowserColorDescription, Account.AppearanceSettings(setting = APPEARANCE_SETTINGS_BROWSER_COLOR_KEY), listOf("浏览器", "工具栏颜色")))
    add(SettingsSearchEntry("appearance.showCreateFab", SettingsStrings.showCreateButton, SettingsSearchSection.Appearance, SettingsStrings.showCreateButtonDescription, Account.AppearanceSettings(setting = "showCreateFab"), listOf("发布", "创作", "加号")))
    add(SettingsSearchEntry("appearance.fabOpacity", SettingsStrings.floatingButtonOpacity, SettingsSearchSection.Appearance, SettingsStrings.searchFloatingOpacityDescription, Account.AppearanceSettings(setting = PREF_FAB_OPACITY), listOf("悬浮按钮", "透明度", "FAB")))
    add(SettingsSearchEntry("navigation.startDestination", SettingsStrings.startupPage, SettingsSearchSection.Navigation, SettingsStrings.searchStartupPageDescription, Account.NavigationSettings(setting = START_DESTINATION_PREFERENCE_KEY), listOf("启动页", "默认页面")))
    add(SettingsSearchEntry("navigation.tapScrollToTop", SettingsStrings.bottomBarTapToTop, SettingsSearchSection.Navigation, SettingsStrings.searchTapToTopDescription, Account.NavigationSettings(setting = "bottomBarTapScrollToTop"), listOf("回到顶部", "双击刷新")))
    add(SettingsSearchEntry("navigation.autoHideBottomBar", SettingsStrings.autoHideBottomBar, SettingsSearchSection.Navigation, SettingsStrings.autoHideBottomBarDescription, Account.NavigationSettings(setting = "autoHideBottomBar"), listOf("隐藏底栏", "自动隐藏")))
    add(SettingsSearchEntry("reading.lineHeight", SettingsStrings.lineHeight, SettingsSearchSection.Reading, SettingsStrings.searchLineHeightDescription, Account.ReadingSettings(setting = PREF_LINE_HEIGHT), listOf("行距", "排版")))
    add(SettingsSearchEntry("reading.blockSpacing", SettingsStrings.paragraphSpacing, SettingsSearchSection.Reading, SettingsStrings.searchParagraphSpacingDescription, Account.ReadingSettings(setting = PREF_BLOCK_SPACING), listOf("段落间距", "排版")))
    if (isAnswerSwipeSupported) {
        add(SettingsSearchEntry("reading.answerSwitchSensitivity", SettingsStrings.answerSwitchSensitivity, SettingsSearchSection.Reading, SettingsStrings.searchAnswerSensitivityDescription, Account.ReadingSettings(setting = ANSWER_SWITCH_SENSITIVITY_PREFERENCE_KEY), listOf("灵敏度", "切换回答", "手势"), requiresAnswerSwitch))
    }
    add(SettingsSearchEntry("recommend.autoRefreshHomeOnStartup", SettingsStrings.autoRefreshHome, SettingsSearchSection.Feed, SettingsStrings.searchAutoRefreshDescription, Account.FeedSettings(setting = AUTO_REFRESH_HOME_ON_STARTUP_PREFERENCE_KEY), listOf("启动刷新", "首页刷新")))
    listOf(
        ANSWER_VOTEUP_THRESHOLD_PREFERENCE_KEY to SettingsStrings.answerMinimumVotes,
        ARTICLE_VOTEUP_THRESHOLD_PREFERENCE_KEY to SettingsStrings.articleMinimumVotes,
        ARTICLE_FOLLOWERS_THRESHOLD_PREFERENCE_KEY to SettingsStrings.articleMinimumFollowers,
        VIDEO_VOTE_THRESHOLD_PREFERENCE_KEY to SettingsStrings.videoMinimumVotes,
        VIDEO_FOLLOWERS_THRESHOLD_PREFERENCE_KEY to SettingsStrings.videoMinimumFollowers,
        QUESTION_ANSWER_THRESHOLD_PREFERENCE_KEY to SettingsStrings.questionMinimumAnswers,
        QUESTION_FOLLOWERS_THRESHOLD_PREFERENCE_KEY to SettingsStrings.questionMinimumFollowers,
    ).forEach { (key, title) ->
        add(SettingsSearchEntry("recommend.threshold.$key", title, SettingsSearchSection.Filtering, SettingsStrings.searchQualityThresholdDescription, Account.RecommendSettings(setting = key), listOf("质量过滤", "阈值", "低质量"), requiresQualityFilter))
    }
    add(SettingsSearchEntry("recommend.clearExposureRecords", SettingsStrings.clearExposureRecords, SettingsSearchSection.Filtering, SettingsStrings.searchClearExposureDescription, Account.RecommendSettings(setting = "clearExposureRecords"), listOf("曝光", "智能过滤", "重置")))
    add(
        SettingsSearchEntry(
            id = "account.identity",
            title = SettingsStrings.accountsIdentities,
            section = SettingsSearchSection.AccountSecurity,
            description = SettingsStrings.searchAccountsDescription,
            destination = Account.IdentityManagement,
            keywords = listOf("切换账号", "身份", "多账号", "移除账号"),
        ),
    )

    add(
        SettingsSearchEntry(
            id = "developer.page",
            title = SettingsStrings.accountLoginMaintenance,
            section = SettingsSearchSection.AccountSecurity,
            description = SettingsStrings.searchAccountToolsDescription,
            destination = Account.AccountTools,
            keywords = listOf("Cookie", "导入 Cookie", "验证登录", "刷新 Token", "刷新Token", "登录维护", "403", "unhuman", "网络诊断", "网络请求诊断", "安全验证", "人工验证"),
        ),
    )
    add(
        SettingsSearchEntry(
            id = "about.webdav",
            title = SettingsStrings.webdavSync,
            section = SettingsSearchSection.About,
            description = SettingsStrings.searchWebdavDescription,
            destination = Account.WebDavSync,
            keywords = listOf("备份", "恢复", "同步", "坚果云"),
        ),
    )
    add(
        SettingsSearchEntry(
            id = "about.webdav.checkConnection",
            title = SettingsStrings.checkConnection,
            section = SettingsSearchSection.WebDav,
            description = SettingsStrings.searchCheckConnectionDescription,
            destination = Account.WebDavSync,
            keywords = listOf("WebDAV", "连接", "坚果云"),
        ),
    )
    add(
        SettingsSearchEntry(
            id = "about.licenses",
            title = SettingsStrings.openSourceLicenses,
            section = SettingsSearchSection.About,
            description = SettingsStrings.searchLicensesDescription,
            destination = Account.OpenSourceLicenses,
            keywords = listOf("许可证"),
        ),
    )
}

@Composable
fun SettingsSearchScreen() {
    val navigator = LocalNavigator.current
    val settings = rememberSettingsStore()
    val queryState = rememberTextFieldState()
    val query = queryState.text.toString()
    val language = AppLocale.current
    val entries = remember(language) { buildSettingsSearchEntries() }
    val groups = remember(query, entries) {
        entries.filter { entry -> entry.matches(query) }.groupBy { it.section }
    }
    val listState = rememberSaveable(query, saver = LazyListState.Saver) { LazyListState() }
    val pageTurnTarget = rememberPageTurnTarget(listState, enabled = true)
    val background = appGroupedPageBackground()

    AppScaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = background,
        topBar = {
            Column(Modifier.background(background)) {
                AppCompactTopBar(
                    title = SettingsStrings.searchSettings,
                    onBack = {
                        queryState.clearText()
                        navigator.onNavigateBack()
                    },
                    backTag = SETTINGS_SEARCH_BACK_BUTTON_TAG,
                    containerColor = background,
                )
                SettingsContent {
                    AppSearchField(
                        state = queryState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppDimens.PageHorizontalPadding, vertical = AppDimens.Space8)
                            .testTag(SETTINGS_SEARCH_INPUT_TAG),
                        placeholder = SettingsStrings.searchSettingsPlaceholder,
                        leadingIcon = {
                            AppIcon(
                                Icons.Default.Search,
                                contentDescription = null,
                                modifier = if (settingSkinIsMiuix()) Modifier else Modifier.width(AppDimens.SearchBarHeightM3e).wrapContentSize(),
                            )
                        },
                    )
                }
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .pageTurnViewportWithGuide(pageTurnTarget)
                .testTag(SETTINGS_SEARCH_RESULTS_TAG),
            state = listState,
            contentPadding = innerPadding,
        ) {
            if (groups.isEmpty()) {
                item {
                    AppEmptyState(
                        title = SettingsStrings.noSettingsFound,
                        description = SettingsStrings.noSettingsFoundDescription,
                        icon = Icons.Default.Search,
                    )
                }
            } else {
                groups.forEach { (section, entries) ->
                    item(key = section) {
                        SettingsContent {
                            SettingItemGroup(title = section.title()) {
                                entries.forEach { entry -> SettingsSearchResult(entry, settings, navigator.onNavigate) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSearchResult(
    entry: SettingsSearchEntry,
    settings: SettingsStore,
    onNavigate: (NavDestination) -> Unit,
) {
    val unmet = entry.requirement?.takeUnless { it.isMet(settings) }
    val destination = unmet?.parent?.invoke() ?: entry.destination
    SettingItem(
        modifier = Modifier.testTag("settingsSearch.result.${entry.id}"),
        title = { Text(entry.title) },
        icon = { AppIcon(Icons.Default.Settings, contentDescription = null) },
        description = {
            Column {
                Text(entry.description)
                if (unmet != null) {
                    Text(text = unmet.hint(), color = MaterialTheme.colorScheme.primary)
                }
            }
        },
        onClick = { onNavigate(destination) },
        endAction = {
            AppIcon(
                Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    )
}
