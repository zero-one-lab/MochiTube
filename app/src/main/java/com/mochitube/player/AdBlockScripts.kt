package com.mochitube.player

object AdBlockScripts {

    private val adUrlPatterns = listOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.",
        "pagead2.googlesyndication.com",
        "/pagead/",
        "/api/stats/ads",
        "/ptracking",
        "/get_midroll_info",
        "s0.2mdn.net",
        "tpc.googlesyndication.com"
    )

    fun isAdUrl(url: String): Boolean {
        for (i in adUrlPatterns.indices) {
            if (url.contains(adUrlPatterns[i], ignoreCase = true)) return true
        }
        return false
    }

    fun buildInjectedJs(
        adBlockEnabled: Boolean,
        hideShorts: Boolean,
        appearanceMode: AppearanceMode = AppearanceMode.DARK,
        theme: AppTheme = AppPrefs.THEMES.first()
    ): String {
        val isLight = appearanceMode == AppearanceMode.LIGHT
        val bgColor = theme.surfaceHex(appearanceMode)
        val cardColor = theme.cardHex(appearanceMode)
        val accentHex = theme.accentHex(isLight)
        val onAccentHex = if (isLight) "#FFFFFF" else if (theme.onAccentDark) "#111114" else "#FFFFFF"
        val borderColor = if (isLight) "rgba(0,0,0,0.08)" else "rgba(255,255,255,0.08)"
        val dividerColor = if (isLight) "rgba(0,0,0,0.06)" else "rgba(255,255,255,0.06)"
        val colorScheme = if (isLight) "light" else "dark"
        val chipTextColor = if (isLight) "#14141C" else "#F4F4F6"

        val shortsRule = if (hideShorts) {
            """
            ytm-reel-shelf-renderer,
            ytm-shorts-lockup-view-model,
            ytm-shorts-lockup-view-model-v2,
            grid-shelf-view-model {
                display: none !important;
            }
            """.trimIndent()
        } else {
            ""
        }

        val adRule = if (adBlockEnabled) {
            """
            ytm-promoted-sparkles-web-renderer,
            ytm-promoted-video-renderer,
            ytm-companion-ad-renderer,
            ytm-statement-banner-renderer,
            ad-slot-renderer,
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

        return """
            (function() {
                window.__mochiCfg = {
                    adBlock: $adBlockEnabled,
                    hideShorts: $hideShorts
                };

                var css = document.getElementById('mochi-core-css');
                if (!css) {
                    css = document.createElement('style');
                    css.id = 'mochi-core-css';
                    (document.head || document.documentElement).appendChild(css);
                }
                css.textContent = `
                    ytm-mobile-topbar-renderer,
                    header.mobile-topbar-header,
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
                    :root, html, body, ytm-app, ytm-watch {
                        --ytm-mobile-topbar-height: 0px !important;
                        color-scheme: $colorScheme !important;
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
                    .player-container, #player-container-id, .sticky-player,
                    ytm-feed-filter-chip-bar-renderer, .chip-bar-container {
                        top: 0 !important;
                    }
                    ytm-feed-filter-chip-bar-renderer, .chip-bar-container {
                        background-color: $bgColor !important;
                        border-bottom: 1px solid $dividerColor !important;
                    }
                    ytm-chip-cloud-chip-renderer .chip-container,
                    chip-shape button {
                        border-radius: 999px !important;
                        background-color: $cardColor !important;
                        color: $chipTextColor !important;
                        border: 1px solid $borderColor !important;
                    }
                    ytm-chip-cloud-chip-renderer[chip-style="STYLE_HOME_FILTER"][selected] .chip-container,
                    ytm-chip-cloud-chip-renderer[aria-selected="true"] .chip-container,
                    chip-shape[aria-selected="true"] button,
                    button.ytChipShapeActive {
                        background-color: $accentHex !important;
                        color: $onAccentHex !important;
                        border-color: transparent !important;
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
                    ::-webkit-scrollbar { display: none !important; }
                    $adRule
                    $shortsRule
                `;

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
                var rawPush = history.pushState;
                history.pushState = function() {
                    var r = rawPush.apply(this, arguments);
                    syncUrl();
                    return r;
                };
                var rawReplace = history.replaceState;
                history.replaceState = function() {
                    var r = rawReplace.apply(this, arguments);
                    syncUrl();
                    return r;
                };
                syncUrl();

                var prevMuted = null;
                var lightweightTick = function() {
                    if (window.__mochiViewHidden && !window.__mochiInBg && !window.__mochiInPip) return;
                    syncUrl();
                    var cfg = window.__mochiCfg;
                    if (!cfg) return;

                    if (cfg.adBlock) {
                        var player = document.getElementById('movie_player') || document.querySelector('.html5-video-player');
                        var isAd = player && (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting'));
                        var v = document.querySelector('video');
                        if (isAd && v) {
                            var skipBtn = document.querySelector('.ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button');
                            if (skipBtn) skipBtn.click();
                            if (prevMuted === null) prevMuted = v.muted;
                            v.muted = true;
                            if (isFinite(v.duration) && v.duration > 0) v.currentTime = v.duration;
                            v.playbackRate = 16.0;
                        } else if (prevMuted !== null && v) {
                            v.muted = prevMuted;
                            v.playbackRate = 1.0;
                            prevMuted = null;
                        }
                    }

                    if (window.__mochiInBg || window.__mochiInPip) return;

                    if (cfg.hideShorts && location.pathname.indexOf('/watch') !== 0) {
                        var links = document.querySelectorAll('a[href*="/shorts/"]:not([data-mochi-chk])');
                        for (var i = 0; i < links.length; i++) {
                            links[i].setAttribute('data-mochi-chk', '1');
                            var card = links[i].closest('ytm-reel-shelf-renderer, ytm-rich-section-renderer, ytm-video-with-context-renderer, ytm-compact-video-renderer');
                            if (card && card.style.display !== 'none') card.style.display = 'none';
                        }
                    }
                };

                setInterval(lightweightTick, 1200);
            })();
        """.trimIndent()
    }
}
