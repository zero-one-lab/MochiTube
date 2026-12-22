package com.mochitube.player

object AdBlockScripts {

    private val adUrlPatterns = listOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.",
        "pagead2.googlesyndication.com",
        "/pagead/",
        "/pcs/activeview",
        "/api/stats/ads",
        "/api/stats/atr",
        "/ad_data_204",
        "/ptracking",
        "/get_midroll_info",
        "s0.2mdn.net",
        "tpc.googlesyndication.com"
    )

    private val historyUrlPatterns = listOf(
        "/api/stats/watchtime",
        "/api/stats/playback",
        "/api/stats/qoe",
        "/youtubei/v1/history",
        "/youtubei/v1/log_event",
        "s.youtube.com/api/stats"
    )

    fun isAdUrl(url: String): Boolean {
        for (i in adUrlPatterns.indices) {
            if (url.contains(adUrlPatterns[i], ignoreCase = true)) return true
        }
        return false
    }

    fun isHistoryUrl(url: String): Boolean {
        for (i in historyUrlPatterns.indices) {
            if (url.contains(historyUrlPatterns[i], ignoreCase = true)) return true
        }
        return false
    }

    fun buildInjectedJs(
        adBlockEnabled: Boolean,
        hideShorts: Boolean,
        appearanceMode: AppearanceMode = AppearanceMode.DARK,
        theme: AppTheme = AppPrefs.THEMES.first(),
        browseTopPadDp: Int = 0,
        hideEndScreen: Boolean = true
    ): String {
        val isLight = appearanceMode == AppearanceMode.LIGHT
        val bgColor = theme.surfaceHex(appearanceMode)
        val cardColor = theme.cardHex(appearanceMode)
        val accentHex = theme.accentHex(isLight)
        val onAccentHex = if (isLight) "#FFFFFF" else if (theme.onAccentDark) "#111114" else "#FFFFFF"
        val borderColor = if (isLight) "rgba(0,0,0,0.08)" else "rgba(255,255,255,0.08)"
        val colorScheme = if (isLight) "light" else "dark"
        val chipTextColor = if (isLight) "#14141C" else "#F4F4F6"
        val primaryTextHex = if (isLight) "#14141C" else "#F4F4F8"
        val secondaryTextHex = if (isLight) "#5E5E70" else "#A4A4B4"
        val subtleLayerHex = if (isLight) "rgba(0,0,0,0.06)" else "rgba(255,255,255,0.09)"
        val outlineHex = if (isLight) "rgba(0,0,0,0.12)" else "rgba(255,255,255,0.14)"
        val lightForceRules = if (isLight) {
            """
            html body ytm-slim-video-metadata-section-renderer,
            html body ytm-slim-video-action-bar-renderer,
            html body ytm-playlist-panel-renderer,
            html body .playlist-entrypoint-background,
            html body ytm-bottom-sheet-renderer,
            html body bottom-sheet-layout,
            html body .bottom-sheet-container,
            html body yt-sheet-view-model,
            html body yt-contextual-sheet-layout,
            html body yt-list-view-model,
            html body tp-yt-paper-dialog,
            html body yt-dialog-view-model,
            html body yt-confirm-dialog-renderer,
            html body ytm-confirm-dialog-renderer,
            html body .dialog {
                background-color: $cardColor !important;
                background-image: none !important;
                color: #14141C !important;
            }
            html body yt-sheet-view-model *,
            html body yt-contextual-sheet-layout *,
            html body yt-list-view-model *,
            html body yt-list-item-view-model,
            html body yt-list-item-view-model *,
            html body ytm-bottom-sheet-renderer *,
            html body bottom-sheet-layout * {
                color: #14141C !important;
            }
            html body yt-list-item-view-model .yt-core-attributed-string--link-inherit-color,
            html body yt-list-item-view-model .secondary-text,
            html body yt-list-item-view-model [class*="subtitle"] {
                color: #5E5E70 !important;
            }
            html body .dialog-container {
                background-color: transparent !important;
                background-image: none !important;
            }
            html body yt-dialog-view-model *,
            html body yt-confirm-dialog-renderer *,
            html body ytm-confirm-dialog-renderer *,
            html body .dialog * {
                color: #14141C !important;
            }
            html body yt-dialog-view-model button,
            html body yt-confirm-dialog-renderer button,
            html body .dialog button {
                background-color: rgba(0,0,0,0.06) !important;
                color: #14141C !important;
            }
            html body ytm-engagement-panel,
            html body ytm-engagement-panel-section-list-renderer,
            html body .engagement-panel-container,
            html body .engagement-panel-content,
            html body .engagement-panel-section-list-header,
            html body ytm-engagement-panel-title-header-renderer,
            html body ytm-video-description-header-renderer,
            html body ytm-structured-description-content-renderer,
            html body ytm-expandable-video-description-body-renderer,
            html body ytm-expandable-video-description-body-renderer > *,
            html body ytm-video-description-music-section-renderer,
            html body ytm-video-description-infocards-section-renderer,
            html body .structured-description-body,
            html body ytm-video-description-music-section-renderer ytm-horizontal-card-list-renderer,
            html body ytm-video-attribute-view-model,
            html body yt-video-attribute-view-model,
            html body .ytm-expandable-video-description-body-main,
            html body .video-description-box {
                background-color: $bgColor !important;
                background-image: none !important;
                color: #14141C !important;
            }
            html body ytm-engagement-panel-section-list-renderer > *,
            html body ytm-engagement-panel-section-list-renderer [class*="header"],
            html body ytm-engagement-panel-section-list-renderer [class*="content"],
            html body ytm-engagement-panel-section-list-renderer [class*="body"],
            html body ytm-engagement-panel-section-list-renderer [class*="panel"],
            html body ytm-engagement-panel-section-list-renderer [class*="container"],
            html body ytm-playlist-panel-renderer > *,
            html body ytm-playlist-panel-renderer [class*="header"],
            html body ytm-playlist-panel-renderer [class*="bar"] {
                background-color: $bgColor !important;
                background-image: none !important;
            }
            html body .slim-video-information-show-more,
            html body ytm-slim-video-information-renderer .secondary-text,
            html body ytm-slim-video-metadata-section-renderer a {
                color: #3A3A4A !important;
                opacity: 1 !important;
            }
            html body ytm-browse, html body ytm-search,
            html body ytm-single-column-watch-next-results-renderer,
            html body ytm-engagement-panel, html body ytm-engagement-panel *,
            html body ytm-engagement-panel-section-list-renderer,
            html body ytm-engagement-panel-section-list-renderer *,
            html body ytm-engagement-panel-title-header-renderer,
            html body ytm-watch-metadata, html body ytm-watch-metadata *,
            html body ytm-slim-video-metadata-section-renderer, html body ytm-slim-video-metadata-section-renderer *,
            html body ytm-slim-video-information-renderer, html body ytm-slim-video-information-renderer *,
            html body ytm-slim-video-action-bar-renderer, html body ytm-slim-video-action-bar-renderer *,
            html body ytm-slim-owner-renderer, html body ytm-slim-owner-renderer *,
            html body ytm-playlist-panel-renderer, html body ytm-playlist-panel-renderer *,
            html body ytm-comment-renderer, html body ytm-comment-renderer *,
            html body ytm-comment-view-model, html body ytm-comment-view-model *,
            html body comment-view-model, html body comment-view-model *,
            html body ytm-comment-thread-renderer, html body ytm-comment-thread-renderer *,
            html body ytm-shelf-header-renderer, html body ytm-shelf-header-renderer *,
            html body yt-shelf-header-layout, html body yt-shelf-header-layout *,
            html body yt-section-header-view-model, html body yt-section-header-view-model *,
            html body yt-page-header-view-model, html body yt-page-header-view-model *,
            html body ytm-browse button, html body ytm-browse button *,
            html body ytm-browse a, html body ytm-browse a *,
            html body ytm-browse span, html body ytm-browse p,
            html body ytm-browse h1, html body ytm-browse h2, html body ytm-browse h3, html body ytm-browse h4,
            html body ytm-browse h3 *, html body ytm-browse h4 *,
            html body ytm-browse yt-lockup-metadata-view-model, html body ytm-browse yt-lockup-metadata-view-model *,
            html body ytm-search h3, html body ytm-search h3 *, html body ytm-search a, html body ytm-search a *,
            html body ytm-search yt-lockup-metadata-view-model *,
            html body ytm-single-column-watch-next-results-renderer h1,
            html body ytm-single-column-watch-next-results-renderer h2,
            html body ytm-single-column-watch-next-results-renderer h3,
            html body ytm-single-column-watch-next-results-renderer h3 *,
            html body ytm-single-column-watch-next-results-renderer a,
            html body ytm-single-column-watch-next-results-renderer a *,
            html body ytm-single-column-watch-next-results-renderer yt-lockup-metadata-view-model *,
            html body .media-item-headline, html body .media-item-headline *,
            html body .compact-media-item-headline, html body .compact-media-item-headline *,
            html body .slim-video-information-title, html body .slim-video-information-title *,
            html body yt-formatted-string, html body .yt-core-attributed-string {
                color: #14141C !important;
            }
            html body ytm-browse yt-content-metadata-view-model,
            html body ytm-browse yt-content-metadata-view-model *,
            html body ytm-search yt-content-metadata-view-model *,
            html body ytm-single-column-watch-next-results-renderer yt-content-metadata-view-model *,
            html body .media-item-metadata, html body .media-item-metadata *,
            html body .compact-media-item-metadata-content, html body .compact-media-item-metadata-content *,
            html body .ytm-badge-and-byline-item-byline,
            html body ytm-badge-and-byline-renderer, html body ytm-badge-and-byline-renderer *,
            html body .subhead, html body .secondary-text,
            html body .factoid-label {
                color: #3F3F50 !important;
                opacity: 1 !important;
            }
            html body ytm-slim-video-metadata-section-renderer yt-formatted-string,
            html body ytm-slim-video-metadata-section-renderer .yt-core-attributed-string,
            html body ytm-slim-video-information-renderer span,
            html body ytm-watch-metadata span {
                opacity: 1 !important;
            }
            html body :is(#mochi-boost, yt-touch-feedback-shape) *,
            html body :is(#mochi-boost, .yt-spec-touch-feedback-shape__fill, .yt-spec-touch-feedback-shape__stroke, .ytSpecTouchFeedbackShapeFill, .ytSpecTouchFeedbackShapeStroke) {
                opacity: 0 !important;
            }
            html body :is(#mochi-boost, chip-shape) button > div {
                background-color: transparent !important;
                background-image: none !important;
            }
            html body :is(#mochi-boost, chip-shape) button[aria-selected="true"] {
                background-color: $accentHex !important;
                border-color: transparent !important;
            }
            html body :is(#mochi-boost, chip-shape) button[aria-selected="true"],
            html body :is(#mochi-boost, chip-shape) button[aria-selected="true"] * {
                color: $onAccentHex !important;
            }
            html body ytm-browse c3-icon, html body ytm-browse yt-icon, html body ytm-browse svg,
            html body ytm-search c3-icon, html body ytm-search yt-icon, html body ytm-search svg,
            html body ytm-single-column-watch-next-results-renderer c3-icon,
            html body ytm-single-column-watch-next-results-renderer yt-icon,
            html body ytm-single-column-watch-next-results-renderer svg,
            html body ytm-slim-video-action-bar-renderer svg,
            html body like-button-view-model svg,
            html body dislike-button-view-model svg,
            html body toggle-button-view-model svg,
            html body ytm-engagement-panel svg,
            html body ytm-engagement-panel-section-list-renderer c3-icon,
            html body ytm-engagement-panel-section-list-renderer yt-icon,
            html body ytm-engagement-panel-section-list-renderer svg,
            html body ytm-menu-renderer svg, html body .menu-button svg {
                color: #14141C !important;
            }
            html body ytm-slim-video-action-bar-renderer path:not([fill="none"]),
            html body like-button-view-model path:not([fill="none"]),
            html body dislike-button-view-model path:not([fill="none"]),
            html body toggle-button-view-model path:not([fill="none"]),
            html body ytm-engagement-panel path:not([fill="none"]),
            html body ytm-menu-renderer path:not([fill="none"]) {
                fill: #14141C !important;
            }
            html body like-button-view-model path[stroke],
            html body like-button-view-model g[stroke],
            html body dislike-button-view-model path[stroke],
            html body ytm-slim-video-action-bar-renderer path[stroke],
            html body toggle-button-view-model path[stroke] {
                stroke: #14141C !important;
            }
            html body ytm-creator-heart-renderer,
            html body creator-heart-view-model,
            html body [class*="creator-heart"],
            html body button[aria-label*="trái tim" i],
            html body button[aria-label*="thả tim" i],
            html body button[aria-label*="Hearted by" i],
            html body ytm-comment-view-model button[disabled],
            html body comment-view-model button[disabled],
            html body ytm-comment-renderer button[disabled],
            html body ytm-creator-heart-renderer *,
            html body creator-heart-view-model *,
            html body [class*="creator-heart"] * {
                opacity: 1 !important;
                filter: none !important;
                background-color: transparent !important;
            }
            html body ytm-creator-heart-renderer img,
            html body creator-heart-view-model img,
            html body [class*="creator-heart"] img {
                opacity: 1 !important;
                filter: none !important;
            }
            html body ytm-creator-heart-renderer svg path,
            html body creator-heart-view-model svg path,
            html body [class*="creator-heart"] svg path,
            html body :is(#mochi-boost, .mochi-heart) svg path,
            html body .creator-heart-icon path {
                fill: #FF0033 !important;
                stroke: #FFFFFF !important;
                stroke-width: 1.2px !important;
            }
            html body ytm-engagement-panel .yt-spec-button-shape-next,
            html body ytm-engagement-panel-section-list-renderer .yt-spec-button-shape-next,
            html body .engagement-panel-container .yt-spec-button-shape-next {
                background-color: $cardColor !important;
                background-image: none !important;
                border: 1px solid rgba(0,0,0,0.10) !important;
                color: #14141C !important;
            }
            html body :is(#mochi-boost, ytm-comment-thread-renderer, ytm-comment-renderer, ytm-comment-view-model, comment-view-model, ytm-comment-replies-renderer) button,
            html body :is(#mochi-boost, ytm-comment-thread-renderer, ytm-comment-renderer, ytm-comment-view-model, comment-view-model, ytm-comment-replies-renderer) .yt-spec-button-shape-next {
                background-color: transparent !important;
                background-image: none !important;
                border-color: transparent !important;
                box-shadow: none !important;
            }
            html body ytm-engagement-panel button *,
            html body ytm-engagement-panel-section-list-renderer button *,
            html body .engagement-panel-container button *,
            html body ytm-engagement-panel a.yt-spec-button-shape-next *,
            html body ytm-engagement-panel .yt-spec-button-shape-next *,
            html body ytm-engagement-panel .yt-spec-button-shape-next--filled *,
            html body ytm-engagement-panel-section-list-renderer .yt-spec-button-shape-next * {
                color: #14141C !important;
            }
            html body ytm-engagement-panel button.icon-button,
            html body ytm-engagement-panel-section-list-renderer button.icon-button,
            html body ytm-engagement-panel .yt-spec-button-shape-next--icon-button,
            html body ytm-engagement-panel .yt-spec-button-shape-next--icon-only-default,
            html body ytm-engagement-panel ytm-menu-renderer button,
            html body ytm-engagement-panel-section-list-renderer ytm-menu-renderer button,
            html body ytm-engagement-panel ytm-comment-view-model button,
            html body ytm-engagement-panel comment-view-model button,
            html body ytm-engagement-panel ytm-comment-renderer button,
            html body ytm-engagement-panel-title-header-renderer button {
                background-color: transparent !important;
                border: none !important;
            }
            html body ytm-menu-renderer,
            html body .media-item-menu,
            html body .compact-media-item-menu,
            html body ytm-menu-renderer button,
            html body ytm-menu-renderer .icon-button,
            html body ytm-video-card-renderer ytm-menu-renderer,
            html body ytm-video-card-renderer .menu-button,
            html body yt-lockup-metadata-view-model .menu-button,
            html body [class*="menu-button"],
            html body [class*="menu-button"] button,
            html body .yt-spec-button-shape-next--icon-button,
            html body .yt-spec-button-shape-next--icon-only-default,
            html body .details ytm-menu-renderer,
            html body .details .menu-button {
                background-color: transparent !important;
                background-image: none !important;
                border: none !important;
                box-shadow: none !important;
            }
            html body .yt-spec-button-shape-next--mono.yt-spec-button-shape-next--tonal,
            html body .yt-spec-button-shape-next--mono.yt-spec-button-shape-next--outline,
            html body ytm-browse yt-subscribe-button-view-model button,
            html body ytm-browse ytm-subscribe-button-renderer button,
            html body ytm-watch yt-subscribe-button-view-model button,
            html body ytm-watch ytm-subscribe-button-renderer button,
            html body ytm-slim-video-action-bar-renderer button,
            html body ytm-slim-video-action-bar-renderer .yt-spec-button-shape-next--mono.yt-spec-button-shape-next--filled {
                background-color: rgba(0,0,0,0.06) !important;
                background-image: none !important;
                border: 1px solid rgba(0,0,0,0.08) !important;
                color: #14141C !important;
            }
            html body .yt-spec-button-shape-next--mono.yt-spec-button-shape-next--tonal *,
            html body .yt-spec-button-shape-next--mono.yt-spec-button-shape-next--outline *,
            html body ytm-browse yt-subscribe-button-view-model button *,
            html body ytm-browse ytm-subscribe-button-renderer button *,
            html body ytm-watch yt-subscribe-button-view-model button *,
            html body ytm-watch ytm-subscribe-button-renderer button *,
            html body ytm-slim-video-action-bar-renderer button * {
                color: #14141C !important;
            }
            html body ytm-browse button[aria-label*="Menu" i],
            html body ytm-browse button[aria-label*="Tùy chọn" i],
            html body ytm-browse button[aria-label*="Thao tác" i],
            html body ytm-browse button[aria-label*="Tác vụ" i],
            html body ytm-browse button[aria-label*="Action" i],
            html body ytm-browse ytm-menu-renderer button,
            html body ytm-browse .menu-button,
            html body ytm-browse [class*="menu-button"] button,
            html body ytm-browse .yt-spec-button-shape-next--icon-button,
            html body ytm-browse .yt-spec-button-shape-next--icon-only-default,
            html body ytm-browse yt-lockup-metadata-view-model button-view-model button,
            html body ytm-browse yt-lockup-metadata-view-model yt-button-view-model button,
            html body ytm-browse ytm-video-with-context-renderer ytm-menu-renderer button,
            html body ytm-browse ytm-compact-video-renderer ytm-menu-renderer button {
                background-color: transparent !important;
                background-image: none !important;
                border: none !important;
                box-shadow: none !important;
            }
            html body ytm-browse chip-shape button,
            html body ytm-browse button.ytChipShapeButtonReset,
            html body ytm-browse ytm-chip-cloud-chip-renderer .chip-container,
            html body ytm-browse yt-chip-cloud-chip-renderer .chip-container {
                background-color: $cardColor !important;
                background-image: none !important;
                color: #14141C !important;
                border: 1px solid rgba(0,0,0,0.08) !important;
            }
            html body ytm-browse chip-shape button *,
            html body ytm-browse button.ytChipShapeButtonReset *,
            html body ytm-browse ytm-chip-cloud-chip-renderer .chip-container *,
            html body ytm-browse yt-chip-cloud-chip-renderer .chip-container * {
                color: #14141C !important;
            }
            html body ytm-browse chip-shape[aria-selected="true"] button,
            html body ytm-browse button.ytChipShapeActive,
            html body ytm-browse ytm-chip-cloud-chip-renderer[selected] .chip-container,
            html body ytm-browse ytm-chip-cloud-chip-renderer[aria-selected="true"] .chip-container,
            html body ytm-browse yt-chip-cloud-chip-renderer[selected] .chip-container {
                background-color: $accentHex !important;
                border-color: transparent !important;
                color: $onAccentHex !important;
            }
            html body ytm-browse chip-shape[aria-selected="true"] button *,
            html body ytm-browse button.ytChipShapeActive *,
            html body ytm-browse ytm-chip-cloud-chip-renderer[selected] .chip-container *,
            html body ytm-browse ytm-chip-cloud-chip-renderer[aria-selected="true"] .chip-container *,
            html body ytm-browse yt-chip-cloud-chip-renderer[selected] .chip-container * {
                color: $onAccentHex !important;
                fill: $onAccentHex !important;
            }
            html body button.mochi-vote-btn,
            html body button.mochi-other-btn,
            html body ytm-slim-video-action-bar-renderer button.mochi-vote-btn,
            html body ytm-slim-video-action-bar-renderer button.mochi-other-btn {
                background-color: rgba(0,0,0,0.06) !important;
                background-image: none !important;
                border: none !important;
                color: #14141C !important;
            }
            html body button.mochi-vote-btn *,
            html body button.mochi-other-btn * {
                color: #14141C !important;
            }
            html body yt-thumbnail-view-model badge-shape,
            html body yt-thumbnail-view-model badge-shape *,
            html body yt-collection-thumbnail-view-model badge-shape,
            html body yt-collection-thumbnail-view-model badge-shape *,
            html body yt-collection-thumbnail-view-model *,
            html body yt-thumbnail-bottom-overlay-view-model *,
            html body yt-thumbnail-badge-view-model,
            html body yt-thumbnail-badge-view-model *,
            html body ytm-thumbnail-cover badge-shape,
            html body ytm-thumbnail-cover badge-shape *,
            html body .media-item-thumbnail-container badge-shape,
            html body .media-item-thumbnail-container badge-shape *,
            html body yt-thumbnail-view-model *, html body yt-thumbnail-view-model svg,
            html body ytm-thumbnail-cover *, html body ytm-thumbnail-cover svg,
            html body .media-item-thumbnail-container *,
            html body ytm-thumbnail-overlay-time-status-renderer,
            html body ytm-thumbnail-overlay-time-status-renderer *,
            html body thumbnail-overlay-badge-view-model,
            html body thumbnail-overlay-badge-view-model *,
            html body yt-thumbnail-overlay-badge-view-model,
            html body yt-thumbnail-overlay-badge-view-model *,
            html body .yt-badge-shape--thumbnail-default,
            html body .yt-badge-shape--thumbnail-default *,
            html body .badge-shape-wiz--thumbnail-default,
            html body .badge-shape-wiz--thumbnail-default *,
            html body .yt-badge-shape--thumbnail-badge,
            html body .yt-badge-shape--thumbnail-badge *,
            html body .yt-badge-shape--overlay,
            html body .yt-badge-shape--overlay *,
            html body ytm-media-item-thumbnail-overlay *, html body ytm-media-item-thumbnail-overlay svg,
            html body .ytm-inline-player-controls *, html body .ytm-inline-player-controls svg,
            html body .inline-player-overlay *, html body .inline-player-overlay svg,
            html body ytm-thumbnail-overlay-toggle-button-renderer *, html body ytm-thumbnail-overlay-toggle-button-renderer svg,
            html body #player-container-id *, html body #player-container-id svg,
            html body .player-container *, html body .player-container svg {
                color: #FFFFFF !important;
            }
            html body .yt-badge-shape--thumbnail-default,
            html body .badge-shape-wiz--thumbnail-default,
            html body .yt-badge-shape--thumbnail-badge,
            html body .yt-badge-shape--overlay,
            html body ytm-thumbnail-overlay-time-status-renderer,
            html body thumbnail-overlay-badge-view-model badge-shape,
            html body yt-thumbnail-overlay-badge-view-model badge-shape,
            html body yt-thumbnail-badge-view-model badge-shape {
                background-color: rgba(0,0,0,0.78) !important;
                color: #FFFFFF !important;
            }
            html body ytm-browse a yt-thumbnail-view-model *,
            html body ytm-browse a yt-collection-thumbnail-view-model *,
            html body ytm-browse a yt-thumbnail-overlay-badge-view-model *,
            html body ytm-browse a thumbnail-overlay-badge-view-model *,
            html body ytm-browse a yt-thumbnail-badge-view-model *,
            html body ytm-browse a yt-thumbnail-bottom-overlay-view-model *,
            html body ytm-browse a ytm-thumbnail-overlay-time-status-renderer,
            html body ytm-browse a ytm-thumbnail-overlay-time-status-renderer *,
            html body ytm-browse a badge-shape,
            html body ytm-browse a badge-shape *,
            html body ytm-browse a [class*="badge-shape"],
            html body ytm-browse a [class*="badge-shape"] *,
            html body ytm-browse a [class*="BadgeShape"],
            html body ytm-browse a [class*="BadgeShape"] *,
            html body ytm-search a yt-thumbnail-view-model *,
            html body ytm-search a yt-collection-thumbnail-view-model *,
            html body ytm-search a badge-shape *,
            html body ytm-search a [class*="BadgeShape"] *,
            html body ytm-watch a yt-thumbnail-view-model *,
            html body ytm-watch a badge-shape *,
            html body ytm-watch a [class*="BadgeShape"] *,
            html body ytm-browse yt-thumbnail-view-model span,
            html body ytm-browse yt-collection-thumbnail-view-model span,
            html body ytm-browse ytm-thumbnail-overlay-time-status-renderer span,
            html body ytm-browse thumbnail-overlay-badge-view-model span,
            html body ytm-browse yt-thumbnail-overlay-badge-view-model span,
            html body ytm-browse yt-thumbnail-badge-view-model span,
            html body ytm-browse .yt-badge-shape__text,
            html body ytm-search .yt-badge-shape__text,
            html body ytm-watch .yt-badge-shape__text,
            html body ytm-browse .badge-shape-wiz__text,
            html body ytm-search .badge-shape-wiz__text,
            html body ytm-watch .badge-shape-wiz__text,
            html body ytm-browse [class*="BadgeShapeText"],
            html body ytm-search [class*="BadgeShapeText"],
            html body ytm-watch [class*="BadgeShapeText"] {
                color: #FFFFFF !important;
                fill: #FFFFFF !important;
            }
            html body :is(#mochi-boost, yt-collection-thumbnail-view-model, yt-thumbnail-view-model, ytm-thumbnail-cover, [class*="thumbnail-overlay"], [class*="ThumbnailOverlay"], [class*="thumbnail-container"], [class*="ThumbnailContainer"]) *:not(path) {
                color: #FFFFFF !important;
            }
            html body :is(#mochi-boost#mochi-boost, ytm-bottom-sheet-renderer, bottom-sheet-layout, .bottom-sheet-container, yt-sheet-view-model, yt-contextual-sheet-layout, yt-list-view-model, yt-list-item-view-model, tp-yt-paper-dialog, .mochi-light-sheet),
            html body :is(#mochi-boost#mochi-boost, ytm-bottom-sheet-renderer, bottom-sheet-layout, .bottom-sheet-container, yt-sheet-view-model, yt-contextual-sheet-layout, yt-list-view-model, yt-list-item-view-model, tp-yt-paper-dialog, .mochi-light-sheet) * {
                color: #14141C !important;
            }
            html body :is(#mochi-boost#mochi-boost, .mochi-light-sheet, .mochi-sheet-part) {
                background-color: $cardColor !important;
                background-image: none !important;
                border-color: transparent !important;
                box-shadow: none !important;
            }
            html body :is(#mochi-boost, ytm-bottom-sheet-renderer, bottom-sheet-layout, .bottom-sheet-container, yt-sheet-view-model, yt-contextual-sheet-layout, yt-list-view-model, .mochi-light-sheet) *,
            html body :is(#mochi-boost, ytm-bottom-sheet-renderer, bottom-sheet-layout, .bottom-sheet-container, yt-sheet-view-model, yt-contextual-sheet-layout, yt-list-view-model, .mochi-light-sheet) *::before,
            html body :is(#mochi-boost, ytm-bottom-sheet-renderer, bottom-sheet-layout, .bottom-sheet-container, yt-sheet-view-model, yt-contextual-sheet-layout, yt-list-view-model, .mochi-light-sheet) *::after {
                border-top-color: transparent !important;
                border-bottom-color: transparent !important;
            }
            html body .mochi-toggle-inv.mochi-toggle-inv {
                filter: invert(1) !important;
            }
            html body :is(#mochi-boost#mochi-boost, .mochi-sheet-grab) {
                background-color: rgba(0,0,0,0.22) !important;
            }
            html body .mochi-lightened.mochi-lightened.mochi-lightened {
                background-color: $bgColor !important;
                background-image: none !important;
                color: #14141C !important;
            }
            html body .mochi-lightened-card.mochi-lightened-card.mochi-lightened-card {
                background-color: $cardColor !important;
                background-image: none !important;
                border: 1px solid rgba(0,0,0,0.10) !important;
                color: #14141C !important;
            }
            html body ytm-reel-player-overlay-renderer yt-subscribe-button-view-model button,
            html body ytm-reel-player-overlay-renderer yt-subscribe-button-view-model button * {
                color: #14141C !important;
            }
            html body #player-container-id .yt-spec-button-shape-next--filled,
            html body #player-container-id .yt-spec-button-shape-next--filled * {
                color: #14141C !important;
            }
            html body #player-container-id .yt-spec-button-shape-next--tonal,
            html body #player-container-id .yt-spec-button-shape-next--tonal *,
            html body #player-container-id .player-controls-overlay *,
            html body #player-container-id .ytp-chrome-bottom *,
            html body #player-container-id .ytp-chrome-top *,
            html body #player-container-id .icon-button,
            html body #player-container-id .icon-button * {
                color: #FFFFFF !important;
            }
            html body ytm-browse [role="tab"],
            html body ytm-browse [role="tab"] *,
            html body yt-tab-shape,
            html body yt-tab-shape *,
            html body .yt-tab-shape-wiz__tab,
            html body .yt-tab-shape-wiz__tab * {
                color: #5E5E70 !important;
                opacity: 1 !important;
            }
            html body ytm-browse [role="tab"][aria-selected="true"],
            html body ytm-browse [role="tab"][aria-selected="true"] *,
            html body yt-tab-shape[aria-selected="true"],
            html body yt-tab-shape[aria-selected="true"] *,
            html body .yt-tab-shape-wiz__tab--tab-selected,
            html body .yt-tab-shape-wiz__tab--tab-selected * {
                color: #14141C !important;
                font-weight: 700 !important;
                opacity: 1 !important;
            }
            html body .yt-tab-shape-wiz__tab-bar--tab-bar-selected,
            html body .ytTabGroupShapeSlider,
            html body yt-tab-group-shape [class*="slider"],
            html body yt-tab-group-shape [class*="tab-bar--selected"] {
                background-color: $accentHex !important;
                border-color: $accentHex !important;
            }
            html body .yt-spec-avatar-shape__live-badge,
            html body .yt-spec-avatar-shape__live-badge *,
            html body [class*="badge-shape--live"],
            html body [class*="badge-shape--live"] *,
            html body [class*="live-badge"],
            html body [class*="live-badge"] *,
            html body .badge-style-type-live-now,
            html body .badge-style-type-live-now * {
                color: #FFFFFF !important;
                fill: #FFFFFF !important;
            }
            html body ytm-chip-cloud-chip-renderer[chip-style="STYLE_HOME_FILTER"][selected] .chip-container *,
            html body ytm-chip-cloud-chip-renderer[aria-selected="true"] .chip-container *,
            html body chip-shape[aria-selected="true"] button *,
            html body button.ytChipShapeActive * {
                color: $onAccentHex !important;
                fill: $onAccentHex !important;
            }
            """.trimIndent()
        } else {
            ""
        }

        // YouTube đang chuyển sang bộ biến màu --yt-sys-color-baseline--*. Ghi đè cả bộ mới
        // để các thành phần mới không giữ bảng màu tối khi app ở giao diện sáng.
        val lightVarsRule = if (isLight) {
            """
            :root, html, body, ytm-app, [dark], [darker-dark-theme] {
                --yt-sys-color-baseline--base-background: $bgColor !important;
                --yt-sys-color-baseline--raised-background: $cardColor !important;
                --yt-sys-color-baseline--menu-background: $cardColor !important;
                --yt-sys-color-baseline--additive-background: $subtleLayerHex !important;
                --yt-sys-color-baseline--text-primary: $primaryTextHex !important;
                --yt-sys-color-baseline--text-secondary: $secondaryTextHex !important;
                --yt-sys-color-baseline--outline: $outlineHex !important;
            }
            """.trimIndent()
        } else {
            ""
        }

        val shortsRule = if (hideShorts) {
            """
            ytm-reel-shelf-renderer,
            ytm-shorts-lockup-view-model,
            ytm-shorts-lockup-view-model-v2 {
                display: none !important;
            }
            """.trimIndent()
        } else {
            ""
        }

        val adRule = if (adBlockEnabled) {
            """
            ytm-promoted-sparkles-web-renderer,
            ytm-promoted-sparkles-text-search-renderer,
            ytm-promoted-video-renderer,
            ytm-promoted-item-renderer,
            ytm-companion-ad-renderer,
            ytm-companion-slot,
            ytm-statement-banner-renderer,
            ytm-banner-promo-renderer,
            ytm-display-ad-renderer,
            ytm-feed-ad-unit-renderer,
            ytm-in-feed-ad-layout-renderer,
            ytm-ad-slot-renderer,
            ytm-search-pyv-renderer,
            ytm-brand-video-singleton-renderer,
            ytm-video-display-full-buttoned-ad-renderer,
            ytm-product-carousel-ad-renderer,
            ad-slot-renderer,
            ad-badge-view-model,
            .ad-container,
            .ytp-ad-module,
            .ytp-ad-overlay-slot,
            ytm-mealbar-promo-renderer {
                display: none !important;
            }
            """.trimIndent()
        } else {
            ""
        }

        val endScreenRule = if (hideEndScreen) {
            """
            .ytp-ce-element, .ytm-ce-element, .ytp-endscreen-content, .ytp-ce-covering-overlay,
            .ytp-ce-element-shadow, .ytp-ce-covering-image, .ytp-ce-expanding-image,
            .ytp-cards-teaser, .ytp-cards-button, .iv-branding,
            ytm-product-carousel-renderer, ytm-merch-shelf-renderer, ytm-shopping-carousel-renderer,
            .ytp-suggested-action, .ytp-suggested-action-badge,
            ytm-slim-video-action-bar-renderer button[aria-label*="Thanks" i],
            ytm-slim-video-action-bar-renderer button[aria-label*="Cảm ơn" i] {
                display: none !important;
                opacity: 0 !important;
                pointer-events: none !important;
            }
            """.trimIndent()
        } else {
            ""
        }

        return """
            (function() {
                window.__mochiCfg = {
                    adBlock: $adBlockEnabled,
                    hideShorts: $hideShorts,
                    hideEndScreen: $hideEndScreen,
                    light: $isLight
                };
                try {
                    if ($isLight) {
                        document.documentElement.removeAttribute('dark');
                        document.documentElement.removeAttribute('darker-dark-theme');
                        if (document.body) document.body.removeAttribute('dark');
                    } else {
                        document.documentElement.setAttribute('dark', '');
                    }
                } catch (e) {}

                var css = document.getElementById('mochi-core-css');
                if (!css) {
                    css = document.createElement('style');
                    css.id = 'mochi-core-css';
                }
                var cssHost = document.head || document.documentElement;
                if (css.parentNode !== cssHost) cssHost.appendChild(css);
                var cssText = `
                    ytm-mobile-topbar-renderer,
                    #header-bar,
                    .mobile-topbar-header,
                    .mobile-topbar-header-content,
                    ytm-pivot-bar-renderer,
                    ytm-open-app-button,
                    .open-app-button,
                    .ytm-autonav-bar-open-app,
                    ytm-app-promo-banner-renderer,
                    #cinematics,
                    ytm-cinematic-container-renderer,
                    .ytm-cinematic-container {
                        display: none !important;
                    }
                    :root, html, html[dark], body, ytm-app, ytm-watch {
                        --ytm-mobile-topbar-height: 0px !important;
                        color-scheme: $colorScheme !important;
                        --yt-spec-base-background: $bgColor !important;
                        --yt-spec-raised-background: $cardColor !important;
                        --yt-spec-menu-background: $cardColor !important;
                        --yt-spec-general-background-a: $bgColor !important;
                        --yt-spec-general-background-b: $cardColor !important;
                        --yt-spec-text-primary: $primaryTextHex !important;
                        --yt-spec-text-secondary: $secondaryTextHex !important;
                        --yt-spec-icon-active-other: $primaryTextHex !important;
                        --yt-spec-icon-inactive: $secondaryTextHex !important;
                        --yt-spec-brand-icon-inactive: $secondaryTextHex !important;
                        --yt-spec-badge-chip-background: $subtleLayerHex !important;
                        --yt-spec-10-percent-layer: $subtleLayerHex !important;
                        --yt-spec-outline: $outlineHex !important;
                    }
                    html, body, ytm-app, #app, .page-container,
                    ytm-watch, ytm-browse, ytm-search,
                    ytm-section-list-renderer, ytm-item-section-renderer,
                    ytm-single-column-watch-next-results-renderer,
                    ytm-engagement-panel, ytm-engagement-panel-section-list-renderer,
                    .engagement-panel-container {
                        background-color: $bgColor !important;
                    }
                    html, body {
                        overscroll-behavior-y: contain !important;
                        -webkit-tap-highlight-color: transparent !important;
                    }
                    ytm-app, #app, .page-container {
                        padding-top: 0 !important;
                        margin-top: 0 !important;
                        padding-bottom: 0 !important;
                    }
                    ytm-browse, ytm-search {
                        padding-top: var(--mochi-browse-top-pad, ${browseTopPadDp}px) !important;
                    }
                    .player-container, #player-container-id, .sticky-player {
                        top: 0 !important;
                        z-index: 30 !important;
                    }
                    ytm-feed-filter-chip-bar-renderer,
                    .feed-filter-chip-bar-renderer {
                        position: relative !important;
                        top: auto !important;
                        width: 100% !important;
                        margin-left: 0 !important;
                        margin-right: 0 !important;
                        padding-left: 0 !important;
                        padding-right: 0 !important;
                        box-sizing: border-box !important;
                        background-color: $bgColor !important;
                        border-bottom: none !important;
                    }
                    ytm-related-chip-cloud-renderer,
                    .related-chips-slot-wrapper,
                    ytm-chip-cloud-renderer,
                    .chip-cloud-renderer {
                        position: static !important;
                        top: auto !important;
                        z-index: auto !important;
                        background-color: $bgColor !important;
                        border-bottom: none !important;
                    }
                    .chip-bar-container,
                    .chip-bar-wrapper {
                        position: relative !important;
                        top: auto !important;
                        width: 100% !important;
                        margin-left: 0 !important;
                        margin-right: 0 !important;
                        padding-left: 0 !important;
                        padding-right: 0 !important;
                        background-color: transparent !important;
                        border-bottom: none !important;
                    }
                    ytm-feed-filter-chip-bar-renderer::before,
                    ytm-feed-filter-chip-bar-renderer::after,
                    ytm-feed-filter-chip-bar-renderer [class*="fade"],
                    ytm-feed-filter-chip-bar-renderer [class*="scrim"],
                    ytm-feed-filter-chip-bar-renderer [class*="gradient"] {
                        display: none !important;
                        background: transparent !important;
                    }
                    .chip-bar-spacer,
                    .chip-bar-placeholder,
                    .feed-filter-chip-bar-placeholder,
                    ytm-feed-filter-chip-bar-renderer + ytm-rich-grid-renderer,
                    ytm-feed-filter-chip-bar-renderer + ytm-section-list-renderer {
                        margin-top: 0 !important;
                        padding-top: 0 !important;
                    }
                    ytm-chip-cloud-chip-renderer .chip-container,
                    chip-shape button {
                        border-radius: 999px !important;
                        background-color: $cardColor !important;
                        color: $chipTextColor !important;
                        border: 1px solid $borderColor !important;
                    }
                    ytm-chip-cloud-chip-renderer .chip-container *,
                    chip-shape button * {
                        color: $chipTextColor !important;
                    }
                    ytm-chip-cloud-chip-renderer[chip-style="STYLE_HOME_FILTER"][selected] .chip-container,
                    ytm-chip-cloud-chip-renderer[aria-selected="true"] .chip-container,
                    chip-shape[aria-selected="true"] button,
                    button.ytChipShapeActive {
                        background-color: $accentHex !important;
                        color: $onAccentHex !important;
                        border-color: transparent !important;
                    }
                    ytm-chip-cloud-chip-renderer[chip-style="STYLE_HOME_FILTER"][selected] .chip-container *,
                    ytm-chip-cloud-chip-renderer[aria-selected="true"] .chip-container *,
                    chip-shape[aria-selected="true"] button *,
                    button.ytChipShapeActive * {
                        color: $onAccentHex !important;
                    }
                    ytm-video-with-context-renderer .media-item-thumbnail-container,
                    ytm-video-with-context-renderer ytm-thumbnail-cover,
                    ytm-rich-item-renderer .media-item-thumbnail-container,
                    ytm-compact-video-renderer .compact-media-item-image {
                        border-radius: 14px !important;
                        overflow: hidden !important;
                    }
                    ytm-video-with-context-renderer .media-item-thumbnail-container {
                        margin: 0 10px !important;
                    }
                    ytm-comments-entry-point-header-renderer, .comment-teaser-card {
                        background-color: $cardColor !important;
                        border: 1px solid $borderColor !important;
                        border-radius: 16px !important;
                    }
                    .ytp-play-progress,
                    .ytp-swatch-background-color {
                        background-color: $accentHex !important;
                    }
                    .mochi-watch-action-row {
                        display: flex !important;
                        flex-wrap: nowrap !important;
                        align-items: center !important;
                        max-width: 100% !important;
                        overflow: visible !important;
                    }
                    .mochi-watch-action-row > :not(.mochi-actions-bar):not(.mochi-actions-bar-wrap) {
                        flex-shrink: 0 !important;
                    }
                    .mochi-actions-bar-wrap {
                        flex: 1 1 0 !important;
                        min-width: 0 !important;
                        overflow-x: auto !important;
                        overflow-y: hidden !important;
                        -webkit-overflow-scrolling: touch !important;
                        touch-action: pan-x pan-y !important;
                        margin-left: 8px !important;
                    }
                    .mochi-actions-bar-wrap .mochi-actions-bar {
                        display: inline-flex !important;
                        flex: 0 0 auto !important;
                        width: max-content !important;
                        overflow: visible !important;
                        margin: 0 !important;
                    }
                    .mochi-actions-bar {
                        flex: 1 1 0 !important;
                        min-width: 0 !important;
                        display: flex !important;
                        align-items: center !important;
                        justify-content: flex-start !important;
                        flex-wrap: nowrap !important;
                        gap: 0 !important;
                        overflow-x: auto !important;
                        overflow-y: hidden !important;
                        -webkit-overflow-scrolling: touch !important;
                        touch-action: pan-x pan-y !important;
                        padding: 0 4px 0 2px !important;
                        margin: 0 0 0 8px !important;
                        background: transparent !important;
                        border: none !important;
                        box-sizing: border-box !important;
                    }
                    .mochi-like-wrap,
                    .mochi-dislike-wrap {
                        display: inline-flex !important;
                        align-items: center !important;
                        width: auto !important;
                        min-width: auto !important;
                        max-width: none !important;
                        margin: 0 !important;
                        padding: 0 !important;
                        flex-shrink: 0 !important;
                        overflow: visible !important;
                        background: transparent !important;
                        border: none !important;
                    }
                    .mochi-like-wrap > *,
                    .mochi-dislike-wrap > * {
                        display: inline-flex !important;
                        align-items: center !important;
                        width: auto !important;
                        min-width: auto !important;
                        max-width: none !important;
                        margin: 0 !important;
                        padding: 0 !important;
                        overflow: visible !important;
                    }
                    .mochi-vote-btn {
                        display: inline-flex !important;
                        align-items: center !important;
                        justify-content: center !important;
                        width: auto !important;
                        min-width: auto !important;
                        max-width: none !important;
                        height: 36px !important;
                        gap: 5px !important;
                        margin: 0 !important;
                        background-color: $subtleLayerHex !important;
                        border: none !important;
                        flex-shrink: 0 !important;
                        overflow: visible !important;
                        position: relative !important;
                        box-sizing: border-box !important;
                    }
                    .mochi-like-half {
                        border-radius: 18px 0 0 18px !important;
                        padding: 0 10px 0 11px !important;
                    }
                    .mochi-like-half::after {
                        content: "" !important;
                        position: absolute !important;
                        right: 0 !important;
                        top: 9px !important;
                        bottom: 9px !important;
                        width: 1px !important;
                        background-color: $outlineHex !important;
                    }
                    .mochi-dislike-half {
                        border-radius: 0 18px 18px 0 !important;
                        padding: 0 11px 0 9px !important;
                    }
                    .mochi-vote-count,
                    .mochi-dislike-count {
                        font-size: 12.5px !important;
                        font-weight: 600 !important;
                        letter-spacing: -0.01em !important;
                        line-height: 1 !important;
                        color: $primaryTextHex !important;
                        white-space: nowrap !important;
                        display: inline-block !important;
                        margin: 0 !important;
                        padding: 0 !important;
                    }
                    .mochi-other-action {
                        display: inline-flex !important;
                        align-items: center !important;
                        margin: 0 0 0 6px !important;
                        padding: 0 !important;
                        flex-shrink: 0 !important;
                        width: auto !important;
                    }
                    .mochi-other-btn {
                        display: inline-flex !important;
                        align-items: center !important;
                        justify-content: center !important;
                        height: 36px !important;
                        min-width: 38px !important;
                        padding: 0 9px !important;
                        border-radius: 18px !important;
                        background-color: $subtleLayerHex !important;
                        border: none !important;
                        margin: 0 !important;
                        box-sizing: border-box !important;
                    }
                    .mochi-sb-muted {
                        opacity: 0 !important;
                        visibility: hidden !important;
                    }
                    #mochi-hd-scrub-wrap {
                        position: absolute !important;
                        inset: 0 !important;
                        pointer-events: none !important;
                        z-index: 9998 !important;
                        background: rgba(0, 0, 0, 0.34) !important;
                        display: none !important;
                    }
                    #mochi-hd-scrub-wrap.mochi-scrub-on {
                        display: block !important;
                    }
                    #mochi-hd-scrub-card {
                        position: absolute !important;
                        bottom: 52px !important;
                        width: 184px !important;
                        height: 104px !important;
                        border-radius: 12px !important;
                        border: 1.5px solid rgba(255, 255, 255, 0.32) !important;
                        box-shadow: 0 10px 26px rgba(0, 0, 0, 0.72) !important;
                        background-color: #111 !important;
                        background-repeat: no-repeat !important;
                        overflow: hidden !important;
                        image-rendering: -webkit-optimize-contrast !important;
                        will-change: left, background-position !important;
                    }
                    #mochi-hd-scrub-time {
                        position: absolute !important;
                        left: 50% !important;
                        bottom: 6px !important;
                        transform: translateX(-50%) !important;
                        padding: 2px 8px !important;
                        border-radius: 999px !important;
                        background: rgba(0, 0, 0, 0.78) !important;
                        color: #FFFFFF !important;
                        font-size: 11.5px !important;
                        font-weight: 700 !important;
                        line-height: 1.25 !important;
                        letter-spacing: 0.02em !important;
                        white-space: nowrap !important;
                    }
                    #mochi-livechat-card {
                        display: flex !important;
                        align-items: center !important;
                        justify-content: space-between !important;
                        margin: 10px 12px 6px 12px !important;
                        padding: 11px 14px !important;
                        border-radius: 14px !important;
                        background-color: $cardColor !important;
                        border: 1px solid $borderColor !important;
                        color: $primaryTextHex !important;
                        cursor: pointer !important;
                        box-sizing: border-box !important;
                    }
                    #mochi-livechat-card .mlc-left {
                        display: flex !important;
                        align-items: center !important;
                        gap: 8px !important;
                        min-width: 0 !important;
                    }
                    #mochi-livechat-card .mlc-dot {
                        width: 8px !important;
                        height: 8px !important;
                        border-radius: 999px !important;
                        background-color: #FF2E4C !important;
                        flex-shrink: 0 !important;
                    }
                    #mochi-livechat-card .mlc-title {
                        font-size: 13.5px !important;
                        font-weight: 700 !important;
                        color: $primaryTextHex !important;
                        white-space: nowrap !important;
                    }
                    #mochi-livechat-card .mlc-sub {
                        font-size: 12px !important;
                        color: $secondaryTextHex !important;
                        white-space: nowrap !important;
                    }
                    #mochi-livechat-card .mlc-btn {
                        padding: 5px 11px !important;
                        border-radius: 999px !important;
                        background-color: $accentHex !important;
                        color: $onAccentHex !important;
                        font-size: 12px !important;
                        font-weight: 700 !important;
                        flex-shrink: 0 !important;
                    }
                    $lightVarsRule
                    $lightForceRules
                    html body .mochi-owner-pill {
                        width: auto !important;
                        max-width: 100% !important;
                        white-space: nowrap !important;
                    }
                    html body :is(#mochi-boost#mochi-boost, .mochi-owner-pill)::after {
                        content: attr(data-mochi-name) !important;
                        color: #FFFFFF !important;
                        font-size: 12px !important;
                        font-weight: 500 !important;
                        line-height: 16px !important;
                    }
                    html body .mochi-menu-clear.mochi-menu-clear.mochi-menu-clear.mochi-menu-clear,
                    html body .mochi-menu-clear.mochi-menu-clear.mochi-menu-clear.mochi-menu-clear::before,
                    html body .mochi-menu-clear.mochi-menu-clear.mochi-menu-clear.mochi-menu-clear::after {
                        background-color: transparent !important;
                        background-image: none !important;
                        border-color: transparent !important;
                        box-shadow: none !important;
                    }
                    ::-webkit-scrollbar { display: none !important; }
                    $adRule
                    $shortsRule
                    $endScreenRule
                `;
                if (css.textContent !== cssText) css.textContent = cssText;

                if (window.__mochiCoreReady) return;
                window.__mochiCoreReady = true;

                try {
                    Object.defineProperty(document, 'hidden', { get: function() { return false; }, configurable: true });
                    Object.defineProperty(document, 'visibilityState', { get: function() { return 'visible'; }, configurable: true });
                    ['visibilitychange', 'webkitvisibilitychange', 'pagehide'].forEach(function(ev) {
                        window.addEventListener(ev, function(e) { e.stopImmediatePropagation(); }, true);
                        document.addEventListener(ev, function(e) { e.stopImmediatePropagation(); }, true);
                    });
                } catch (e) {}

                var lastHref = '';
                var syncUrl = function() {
                    var href = location.href;
                    if (href !== lastHref) {
                        lastHref = href;
                        if (window.MochiBridge && window.MochiBridge.onUrlChanged) {
                            window.MochiBridge.onUrlChanged(href);
                        }
                    }
                };
                window.addEventListener('popstate', syncUrl);
                window.addEventListener('yt-navigate-finish', syncUrl);
                var isBrowseTarget = function(u) {
                    if (!u) return false;
                    try {
                        var pu = new URL(u, location.href);
                        var p = pu.pathname || '';
                        // /results không có từ khóa chỉ là trang làm nóng player, không phải trang duyệt
                        if (p.indexOf('/results') === 0 && !pu.searchParams.get('search_query') && !pu.searchParams.get('q')) return false;
                        if (p.indexOf('/watch') === 0 || p.indexOf('/live/') === 0) return false;
                        return p.indexOf('/@') === 0 || p.indexOf('/channel/') === 0 || p.indexOf('/c/') === 0 || p.indexOf('/user/') === 0 || p.indexOf('/results') === 0 || p.indexOf('/feed/') === 0 || p.indexOf('/playlist') === 0 || p.indexOf('/shorts') === 0;
                    } catch (e) { return false; }
                };
                var rawPush = history.pushState;
                history.pushState = function() {
                    var target = arguments.length >= 3 ? arguments[2] : '';
                    if (window.__mochiIsPlayer && target && isBrowseTarget(String(target))) {
                        try {
                            var absUrl = new URL(String(target), location.href).href;
                            if (window.MochiBridge && window.MochiBridge.onPlayerEscapedToBrowse) {
                                var r0 = rawPush.apply(this, arguments);
                                window.MochiBridge.onPlayerEscapedToBrowse(absUrl);
                                return r0;
                            }
                        } catch (e) {}
                    }
                    var r = rawPush.apply(this, arguments);
                    syncUrl();
                    return r;
                };
                var rawReplace = history.replaceState;
                history.replaceState = function() {
                    var target = arguments.length >= 3 ? arguments[2] : '';
                    if (window.__mochiIsPlayer && target && isBrowseTarget(String(target))) {
                        try {
                            var absUrl = new URL(String(target), location.href).href;
                            if (window.MochiBridge && window.MochiBridge.onPlayerEscapedToBrowse) {
                                var r1 = rawReplace.apply(this, arguments);
                                window.MochiBridge.onPlayerEscapedToBrowse(absUrl);
                                return r1;
                            }
                        } catch (e) {}
                    }
                    var r = rawReplace.apply(this, arguments);
                    syncUrl();
                    return r;
                };
                syncUrl();

                var prevMuted = null;
                var adLabelRe = /^(được tài trợ|quảng cáo|sponsored|스폰서|광고)(\s*[·•\-:]|\s*${'$'})/i;
                var hideFeedAds = function() {
                    var adNodes = document.querySelectorAll('ytm-ad-slot-renderer:not([data-mochi-ad]), ad-slot-renderer:not([data-mochi-ad]), ytm-in-feed-ad-layout-renderer:not([data-mochi-ad]), ytm-promoted-sparkles-web-renderer:not([data-mochi-ad]), ytm-display-ad-renderer:not([data-mochi-ad]), ad-badge-view-model:not([data-mochi-ad]), a[href*="/pagead/"]:not([data-mochi-ad]), a[href*="googleadservices.com"]:not([data-mochi-ad]), a[href*="doubleclick.net"]:not([data-mochi-ad])');
                    for (var i = 0; i < adNodes.length; i++) {
                        adNodes[i].setAttribute('data-mochi-ad', '1');
                        var wrap = adNodes[i].closest('ytm-rich-item-renderer, ytm-ad-slot-renderer, ad-slot-renderer, ytm-in-feed-ad-layout-renderer, ytm-video-with-context-renderer, ytm-compact-video-renderer') || adNodes[i];
                        if (wrap && wrap.style.display !== 'none') wrap.style.display = 'none';
                    }
                    var badges = document.querySelectorAll('.yt-badge-shape__text:not([data-mochi-adchk]), .badge-style-type-ad:not([data-mochi-adchk]), .ad-simple-attributed-string:not([data-mochi-adchk])');
                    for (var j = 0; j < badges.length; j++) {
                        badges[j].setAttribute('data-mochi-adchk', '1');
                        var txt = (badges[j].textContent || '').trim();
                        if (adLabelRe.test(txt)) {
                            var card = badges[j].closest('ytm-rich-item-renderer, ytm-ad-slot-renderer, ad-slot-renderer, ytm-in-feed-ad-layout-renderer, ytm-video-with-context-renderer, ytm-compact-video-renderer');
                            if (card && card.style.display !== 'none') card.style.display = 'none';
                        }
                    }
                };
                var fixChipGap = function() {
                    if (location.pathname.indexOf('/watch') === 0) return;
                    var chipBar = document.querySelector('ytm-feed-filter-chip-bar-renderer');
                    if (!chipBar) return;
                    if (!chipBar.__mochiFullBleed) {
                        chipBar.__mochiFullBleed = true;
                        var cp = chipBar.parentElement;
                        for (var k = 0; k < 3 && cp && cp !== document.body; k++) {
                            if (cp.offsetHeight > 0 && cp.offsetHeight < 96) {
                                cp.style.setProperty('padding-left', '0', 'important');
                                cp.style.setProperty('padding-right', '0', 'important');
                                cp.style.setProperty('margin-left', '0', 'important');
                                cp.style.setProperty('margin-right', '0', 'important');
                            }
                            cp = cp.parentElement;
                        }
                    }
                    if (chipBar.__mochiGapDoneFor === location.href) return;
                    var browseRoot = chipBar.closest('ytm-browse');
                    if (!browseRoot) return;
                    var cards = browseRoot.querySelectorAll('ytm-rich-item-renderer, ytm-video-with-context-renderer');
                    var firstCard = null;
                    for (var ci = 0; ci < cards.length; ci++) {
                        if (cards[ci].offsetHeight > 60) { firstCard = cards[ci]; break; }
                    }
                    if (!firstCard || chipBar.offsetHeight <= 20) return;
                    var gap = Math.round(firstCard.getBoundingClientRect().top - chipBar.getBoundingClientRect().bottom);
                    if (gap > 16) {
                        var scan = chipBar;
                        for (var s = 0; s < 3 && scan && scan !== browseRoot; s++) {
                            var nxt = scan.nextElementSibling;
                            if (nxt && !nxt.contains(firstCard) && nxt.offsetHeight >= 20 && nxt.offsetHeight <= 80 && !nxt.querySelector('img,video,a,button') && (nxt.textContent || '').trim() === '') {
                                nxt.style.setProperty('height', '0px', 'important');
                                nxt.style.setProperty('min-height', '0px', 'important');
                                nxt.style.setProperty('padding', '0px', 'important');
                                nxt.style.setProperty('margin', '0px', 'important');
                            }
                            scan = scan.parentElement;
                        }
                        gap = Math.round(firstCard.getBoundingClientRect().top - chipBar.getBoundingClientRect().bottom);
                        if (gap > 16) {
                            var fc = firstCard;
                            for (var u = 0; u < 5 && fc && fc !== browseRoot && fc !== document.body; u++) {
                                if (fc.contains(chipBar)) break;
                                var fcs = getComputedStyle(fc);
                                if ((parseFloat(fcs.paddingTop) || 0) >= 20) fc.style.setProperty('padding-top', '4px', 'important');
                                if ((parseFloat(fcs.marginTop) || 0) >= 20) fc.style.setProperty('margin-top', '0px', 'important');
                                fc = fc.parentElement;
                            }
                        }
                        gap = Math.round(firstCard.getBoundingClientRect().top - chipBar.getBoundingClientRect().bottom);
                        if (gap > 18 && gap < 90) {
                            var cbWrap = chipBar.parentElement && chipBar.parentElement.offsetHeight > chipBar.offsetHeight + 18 && chipBar.parentElement.offsetHeight < 120 && !chipBar.parentElement.contains(firstCard)
                                ? chipBar.parentElement : chipBar;
                            cbWrap.style.setProperty('margin-bottom', (-Math.min(gap - 8, 64)) + 'px', 'important');
                        }
                    }
                    chipBar.__mochiGapDoneFor = location.href;
                };
                // Xóa ô nền phía sau nút 3 chấm / nút chỉ có icon trong danh sách video.
                var menuSkip = 'chip-shape, ytm-chip-cloud-chip-renderer, [class*="chip-bar"], [class*="thumbnail" i], yt-thumbnail-view-model, ytm-engagement-panel, ytm-engagement-panel-section-list-renderer, #player-container-id, ytm-slim-video-action-bar-renderer, .mochi-watch-action-row';
                var clearMenuBoxes = function() {
                    var btns = document.querySelectorAll(':is(ytm-browse, ytm-search, ytm-item-section-renderer) button:not([data-mochi-mb])');
                    var marks = [], clears = [];
                    for (var i = 0; i < btns.length; i++) {
                        var b = btns[i];
                        if (b.offsetWidth === 0) continue;
                        marks.push(b);
                        if (b.closest(menuSkip)) continue;
                        var el = b;
                        for (var d = 0; d < 4 && el && el !== document.body; d++) {
                            if (el.offsetWidth > 64 || (el.textContent || '').trim() !== '' || el.querySelector('img')) break;
                            clears.push(el);
                            el = el.parentElement;
                        }
                    }
                    for (var m = 0; m < marks.length; m++) marks[m].setAttribute('data-mochi-mb', '1');
                    for (var c = 0; c < clears.length; c++) clears[c].classList.add('mochi-menu-clear');
                };

                // Giao diện sáng: dò các mảng nền tối còn sót theo lưới điểm trên màn hình.
                // Mỗi phần tử chỉ tính style một lần cho đến khi class của nó thay đổi.
                var surfaceSeen = new WeakMap();
                var lastSurfaceScan = 0;
                var surfaceSkip = '#player-container-id, .player-container, #movie_player, [class*="thumbnail" i], yt-thumbnail-view-model, yt-collection-thumbnail-view-model, ytm-thumbnail-cover, [class*="badge" i], [class*="reel" i], [class*="shorts" i], [class*="toast" i], [class*="snackbar" i]';
                var surfaceSelfSkip = 'html, body, img, video, canvas, iframe, svg, svg *, [class*="scrim" i], [class*="backdrop" i], [class*="overlay" i]';
                var isDarkNeutral = function(color) {
                    var m = /rgba?\(([^)]+)\)/.exec(color || '');
                    if (!m) return false;
                    var p = m[1].split(/[\s,\/]+/).map(parseFloat);
                    var a = p.length > 3 ? p[3] : 1;
                    var hi = Math.max(p[0], p[1], p[2]), lo = Math.min(p[0], p[1], p[2]);
                    return a > 0.6 && hi <= 64 && hi - lo <= 14;
                };
                var lightenDarkSurfaces = function(force) {
                    var cfg = window.__mochiCfg;
                    if (!cfg || !cfg.light || document.fullscreenElement) return;
                    if (window.__mochiInMini || location.pathname.indexOf('/shorts') === 0) return;
                    var now = Date.now();
                    if (!force && now - lastSurfaceScan < 700) return;
                    lastSurfaceScan = now;
                    var vw = window.innerWidth, vh = window.innerHeight, found = [];
                    var xs = [0.08, 0.5, 0.94];
                    for (var y = 12; y < vh; y += 36) {
                        for (var xi = 0; xi < xs.length; xi++) {
                            var stack = document.elementsFromPoint(vw * xs[xi], y);
                            for (var i = 0; i < stack.length; i++) {
                                var el = stack[i];
                                var key = el.getAttribute('class') || '';
                                if (surfaceSeen.get(el) === key) continue;
                                surfaceSeen.set(el, key);
                                if (el.matches(surfaceSelfSkip) || el.closest(surfaceSkip)) continue;
                                var cs = getComputedStyle(el);
                                var bigDark = isDarkNeutral(cs.backgroundColor) && el.offsetWidth >= vw * 0.4 && el.offsetHeight >= 28;
                                var darkFade = cs.backgroundImage.indexOf('gradient') !== -1 && isDarkNeutral(cs.backgroundImage);
                                if (bigDark || darkFade) found.push([el, bigDark && parseFloat(cs.borderTopLeftRadius) >= 12]);
                            }
                        }
                    }
                    for (var f = 0; f < found.length; f++) {
                        found[f][0].classList.add(found[f][1] ? 'mochi-lightened-card' : 'mochi-lightened');
                    }
                };

                // Bảng cài đặt / bảng chọn ở giao diện sáng. YouTube có thể vẽ bảng bằng bảng màu tối
                // (nhất là khi toàn màn hình), nên chuẩn hóa nền, viền, công tắc theo màu thực tế.
                var sheetTags = 'ytm-bottom-sheet-renderer, bottom-sheet-layout, .bottom-sheet-container, yt-sheet-view-model, yt-contextual-sheet-layout, yt-list-view-model, .mochi-light-sheet';
                var tone = function(color) {
                    var m = /rgba?\(([^)]+)\)/.exec(color || '');
                    if (!m) return null;
                    var p = m[1].split(/[\s,\/]+/).map(parseFloat);
                    var hi = Math.max(p[0], p[1], p[2]), lo = Math.min(p[0], p[1], p[2]);
                    return { a: p.length > 3 ? p[3] : 1, hi: hi, lo: lo, gray: hi - lo <= 14 };
                };
                var isDarkKnob = function(cs, w) {
                    var t = tone(cs.backgroundColor);
                    return !!t && t.a > 0.8 && t.gray && t.hi <= 45 && w >= 10 && w <= 30 && (parseFloat(cs.borderTopLeftRadius) || 0) > 0;
                };
                var hasDarkKnob = function(el) {
                    var kids = el.querySelectorAll('*');
                    for (var i = 0; i < kids.length && i < 12; i++) {
                        var r = kids[i].getBoundingClientRect(), kc = getComputedStyle(kids[i]);
                        if (Math.abs(r.width - r.height) <= 3 && isDarkKnob(kc, r.width)) return true;
                        if (kids[i].tagName.toLowerCase() === 'circle') {
                            var ft = tone(kc.fill);
                            if (ft && ft.gray && ft.hi <= 45 && r.width >= 10) return true;
                        }
                    }
                    var nodes = [el].concat(Array.prototype.slice.call(kids, 0, 6));
                    for (var n = 0; n < nodes.length; n++) {
                        var pseudo = ['::before', '::after'];
                        for (var q = 0; q < 2; q++) {
                            var pc = getComputedStyle(nodes[n], pseudo[q]);
                            if (pc.content !== 'none' && isDarkKnob(pc, parseFloat(pc.width) || 0)) return true;
                        }
                    }
                    return false;
                };
                var fixSheets = function() {
                    var cfg = window.__mochiCfg;
                    if (!cfg || !cfg.light || window.__mochiInMini) return;
                    var vw = window.innerWidth, vh = window.innerHeight;
                    var root = window.__mochiIsPlayer ? (document.fullscreenElement || document.getElementById('player-container-id')) : null;
                    if (root) {
                        [0.4, 0.6, 0.8, 0.92].forEach(function(fy) {
                            document.elementsFromPoint(vw * 0.5, vh * fy).forEach(function(el) {
                                if (!root.contains(el) || el === root || el.closest('.mochi-light-sheet') || el.matches('img, video, canvas, svg, svg *, #movie_player, .html5-video-player')) return;
                                if (el.offsetWidth < vw * 0.3 || el.offsetHeight < 60 || el.querySelector('video') || !(el.textContent || '').trim()) return;
                                var t = tone(getComputedStyle(el).backgroundColor);
                                if (t && t.a > 0.9 && t.gray && (t.lo >= 225 || (t.hi >= 24 && t.hi <= 70))) el.classList.add('mochi-light-sheet');
                            });
                        });
                    }
                    var list = document.querySelectorAll(sheetTags);
                    for (var s = 0; s < list.length; s++) {
                        var sheet = list[s], sw = sheet.offsetWidth;
                        if (!sw || sheet.offsetHeight < 40 || (sheet.parentElement && sheet.parentElement.closest(sheetTags))) continue;
                        var up = sheet.parentElement;
                        for (var d = 0; d < 3 && up && up !== document.body && up !== root; d++, up = up.parentElement) {
                            if (Math.abs(up.offsetWidth - sw) > 24 || up.querySelector('video')) break;
                            var ut = tone(getComputedStyle(up).backgroundColor);
                            if (ut && ut.a > 0.9 && ut.gray && ut.hi <= 70) up.classList.add('mochi-sheet-part');
                        }
                        var all = sheet.querySelectorAll('*'), parts = [], grabs = [], toggles = [];
                        for (var i = 0; i < all.length && i < 700; i++) {
                            var el = all[i], w = el.offsetWidth, h = el.offsetHeight;
                            if (!w || !h) continue;
                            if (w >= 28 && w <= 64 && h >= 14 && h <= 36 && w > h * 1.3 && !(el.textContent || '').trim()) {
                                if (!(toggles.length && toggles[toggles.length - 1][0].contains(el))) toggles.push([el, hasDarkKnob(el)]);
                                continue;
                            }
                            var isGrab = h <= 6 && w >= 24 && w <= 64;
                            if (!isGrab && w < sw * 0.5) continue;
                            var t = tone(getComputedStyle(el).backgroundColor);
                            if (!t || t.a === 0 || !t.gray) continue;
                            if (isGrab) grabs.push(el);
                            else if (t.a > 0.9 && t.hi <= 70) parts.push(el);
                        }
                        parts.forEach(function(e) { e.classList.add('mochi-sheet-part'); });
                        grabs.forEach(function(e) { e.classList.add('mochi-sheet-grab'); });
                        toggles.forEach(function(p) { p[0].classList.toggle('mochi-toggle-inv', p[1]); });
                    }
                };

                // Kênh không có tên dạng @ (vd. /c/TenKenh): YouTube trả về tên rỗng trong bình luận,
                // chỉ còn "@ đã ghim" và một chấm xanh. Điền lại bằng tên kênh của video.
                var ownerName = function() {
                    try {
                        var vid = new URL(location.href).searchParams.get('v');
                        var mp = document.getElementById('movie_player');
                        var resp = mp && typeof mp.getPlayerResponse === 'function' ? mp.getPlayerResponse() : window.ytInitialPlayerResponse;
                        var vd = resp && resp.videoDetails;
                        if (vd && vd.author && (!vid || vd.videoId === vid)) return vd.author;
                    } catch (e) {}
                    var nameEl = document.querySelector('.slim-owner-channel-name, ytm-slim-owner-renderer h3');
                    return nameEl ? (nameEl.textContent || '').trim() : '';
                };
                var heartRe = /(thả tim|trái tim|loved by|hearted by|하트)/i;
                var fixComments = function() {
                    if (!window.__mochiIsPlayer) return;
                    var btns = document.querySelectorAll('button[aria-label]:not([data-mochi-cm])');
                    var name = null;
                    for (var i = 0; i < btns.length; i++) {
                        var b = btns[i];
                        if (b.offsetHeight < 60) continue;
                        var label = b.getAttribute('aria-label') || '';
                        var needName = label.charAt(0) !== '@', done = true;
                        if (heartRe.test(label)) {
                            var im = b.querySelector('img');
                            for (var h = im && im.parentElement, d = 0; h && h !== b && d < 5 && h.offsetWidth <= 56; d++, h = h.parentElement) {
                                if (h.querySelector('svg')) { h.classList.add('mochi-heart'); break; }
                            }
                        }
                        if (needName) {
                            var nodes = b.querySelectorAll('*'), pill = null;
                            for (var n = 0; n < nodes.length && n < 60; n++) {
                                var el = nodes[n];
                                if (el.offsetWidth < 4 || el.offsetWidth > 30 || el.offsetHeight < 10 || el.offsetHeight > 30) continue;
                                if ((el.textContent || '').trim() || el.querySelector('img, svg') || el.closest('svg') || el.tagName === 'IMG') continue;
                                var t = tone(getComputedStyle(el).backgroundColor);
                                if (t && t.a > 0.05) { pill = el; break; }
                            }
                            if (pill) {
                                if (name === null) name = ownerName();
                                if (name) {
                                    pill.setAttribute('data-mochi-name', name);
                                    pill.classList.add('mochi-owner-pill');
                                    var tw = document.createTreeWalker(b, NodeFilter.SHOW_TEXT), tn;
                                    while ((tn = tw.nextNode())) {
                                        if (tn.data.length < 40 && /(^|\s)@(?=\s|${'$'})/.test(tn.data)) {
                                            tn.data = tn.data.replace(/(^|\s)@(?=\s|${'$'})/, function(all, sp) { return sp + name; });
                                            break;
                                        }
                                    }
                                } else {
                                    done = false;
                                }
                            }
                        }
                        if (done) b.setAttribute('data-mochi-cm', '1');
                    }
                };
                document.addEventListener('click', function() {
                    setTimeout(fixSheets, 60);
                    setTimeout(fixSheets, 350);
                }, true);

                // YouTube có thể tự gắn lại thuộc tính dark sau khi khởi động xong.
                try {
                    var darkResets = 0;
                    var dropDark = function() {
                        if (!window.__mochiCfg || !window.__mochiCfg.light || darkResets > 200) return;
                        ['dark', 'darker-dark-theme'].forEach(function(attr) {
                            [document.documentElement, document.body].forEach(function(node) {
                                if (node && node.hasAttribute(attr)) { darkResets++; node.removeAttribute(attr); }
                            });
                        });
                    };
                    var darkMo = new MutationObserver(dropDark);
                    var darkOpts = { attributes: true, attributeFilter: ['dark', 'darker-dark-theme'] };
                    darkMo.observe(document.documentElement, darkOpts);
                    if (document.body) darkMo.observe(document.body, darkOpts);
                    dropDark();
                } catch (e) {}

                var skipVideoAd = function() {
                    var cfg = window.__mochiCfg;
                    if (!cfg || !cfg.adBlock) return;
                    var player = document.getElementById('movie_player') || document.querySelector('.html5-video-player');
                    var isAd = player && (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting'));
                    var v = document.querySelector('video');
                    if (isAd && v) {
                        var skipBtn = document.querySelector('.ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button, button[aria-label*="Skip"], button[aria-label*="Bỏ qua"], button[aria-label*="건너뛰기"]');
                        if (skipBtn) skipBtn.click();
                        if (prevMuted === null) prevMuted = v.muted;
                        v.muted = true;
                        if (isFinite(v.duration) && v.duration > 0) v.currentTime = v.duration;
                        v.playbackRate = 16.0;
                    } else if (prevMuted !== null && v) {
                        v.muted = prevMuted;
                        v.playbackRate = window.__mochiDefaultSpeed || 1.0;
                        prevMuted = null;
                    }
                };
                var stillWatchingRe = /(vẫn đang xem|continue watching|video paused|video đã tạm dừng|계속 시청)/i;
                var dismissStillWatching = function() {
                    var dlgs = document.querySelectorAll('yt-confirm-dialog-renderer, ytm-confirm-dialog-renderer, tp-yt-paper-dialog, yt-dialog-view-model');
                    for (var d = 0; d < dlgs.length; d++) {
                        var el = dlgs[d];
                        if (!el || el.offsetHeight === 0) continue;
                        var txt = (el.textContent || '');
                        if (stillWatchingRe.test(txt)) {
                            var okBtn = el.querySelector('#confirm-button button, button[aria-label*="Có" i], button[aria-label*="Yes" i], button[aria-label*="Tiếp tục" i], button[aria-label*="Continue" i], yt-button-renderer:last-of-type button, button:last-of-type');
                            if (okBtn) { try { okBtn.click(); } catch (e) {} }
                            var v = document.querySelector('video');
                            if (v && v.paused && !window.__mochiManualPause) { v.play().catch(function(){}); }
                        }
                    }
                };
                var bindPlayerAdObserver = function() {
                    var mp = document.getElementById('movie_player') || document.querySelector('.html5-video-player');
                    if (!mp || mp.__mochiAdObs) return;
                    mp.__mochiAdObs = true;
                    try {
                        var pObs = new MutationObserver(function() {
                            if (window.__mochiCfg && window.__mochiCfg.adBlock) skipVideoAd();
                        });
                        pObs.observe(mp, { attributes: true, attributeFilter: ['class'] });
                    } catch (e) {}
                };
                try {
                    var adMoTimer = 0;
                    var adMo = new MutationObserver(function() {
                        if (window.__mochiViewHidden && !window.__mochiInBg && !window.__mochiInPip) return;
                        if (adMoTimer) return;
                        adMoTimer = setTimeout(function() {
                            adMoTimer = 0;
                            if (window.__mochiCfg && window.__mochiCfg.adBlock) {
                                bindPlayerAdObserver();
                                skipVideoAd();
                                if (!window.__mochiInBg && !window.__mochiInPip) hideFeedAds();
                            }
                            if (!window.__mochiInBg && !window.__mochiInPip) {
                                fixChipGap();
                                clearMenuBoxes();
                                lightenDarkSurfaces(false);
                                fixSheets();
                                fixComments();
                            }
                        }, 120);
                    });
                    if (document.body) adMo.observe(document.body, { childList: true, subtree: true });
                } catch (e) {}
                bindPlayerAdObserver();

                var lightweightTick = function() {
                    if (window.__mochiViewHidden && !window.__mochiInBg && !window.__mochiInPip) return;
                    syncUrl();
                    var cfg = window.__mochiCfg;
                    if (!cfg) return;

                    if (cfg.adBlock) {
                        skipVideoAd();
                        if (!window.__mochiInBg && !window.__mochiInPip) hideFeedAds();
                    }
                    if (location.pathname.indexOf('/watch') === 0) dismissStillWatching();

                    if (window.__mochiInBg || window.__mochiInPip) return;

                    if (cfg.hideShorts && location.pathname.indexOf('/watch') !== 0) {
                        var links = document.querySelectorAll('a[href*="/shorts/"]:not([data-mochi-chk])');
                        for (var i = 0; i < links.length; i++) {
                            links[i].setAttribute('data-mochi-chk', '1');
                            var card = links[i].closest('grid-shelf-view-model, ytm-reel-shelf-renderer, ytm-shorts-lockup-view-model, ytm-shorts-lockup-view-model-v2, ytm-video-with-context-renderer, ytm-compact-video-renderer');
                            if (card && card.style.display !== 'none') card.style.display = 'none';
                        }
                        var shelfHdrs = document.querySelectorAll('ytm-shelf-header-renderer:not([data-mochi-sh]), yt-shelf-header-layout:not([data-mochi-sh]), yt-section-header-view-model:not([data-mochi-sh])');
                        for (var s = 0; s < shelfHdrs.length; s++) {
                            shelfHdrs[s].setAttribute('data-mochi-sh', '1');
                            var st = (shelfHdrs[s].textContent || '').trim();
                            if (/^shorts$/i.test(st)) {
                                var shWrap = shelfHdrs[s].closest('grid-shelf-view-model, ytm-reel-shelf-renderer, ytm-rich-section-renderer') || shelfHdrs[s];
                                if (shWrap && shWrap.style.display !== 'none') shWrap.style.display = 'none';
                            }
                        }
                    }
                    fixChipGap();
                    clearMenuBoxes();
                    lightenDarkSurfaces(true);
                    fixSheets();
                    fixComments();
                };

                lightweightTick();
                setInterval(lightweightTick, 2200);
            })();
        """.trimIndent()
    }
}
