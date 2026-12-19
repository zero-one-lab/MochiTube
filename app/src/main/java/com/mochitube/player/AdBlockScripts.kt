package com.mochitube.player

object AdBlockScripts {

    val blockedUrlKeywords = listOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.",
        "pagead2.googlesyndication.com",
        "/pagead/",
        "/api/stats/ads",
        "/ptracking",
        "/get_midroll_info",
        "youtube.com/youtubei/v1/log_event",
        "s0.2mdn.net",
        "tpc.googlesyndication.com"
    )

    fun isAdUrl(url: String): Boolean {
        val lower = url.lowercase()
        return blockedUrlKeywords.any { lower.contains(it) }
    }

    fun buildInjectedJs(
        adBlockEnabled: Boolean,
        hideShorts: Boolean,
        oledBlack: Boolean
    ): String {
        val bgHex = if (oledBlack) "#000000" else "#0F0F0F"
        val surfaceHex = if (oledBlack) "#121212" else "#212121"

        val shortsCss = if (hideShorts) {
            """
            ytm-reel-shelf-renderer,
            ytm-rich-section-renderer:has(ytm-reel-shelf-renderer),
            ytm-shorts-lockup-view-model,
            ytm-pivot-bar-item-renderer:has(.pivot-shorts) {
                display: none !important;
            }
            """.trimIndent()
        } else {
            ""
        }

        val adCss = if (adBlockEnabled) {
            """
            ytm-promoted-sparkles-web-renderer,
            ytm-promoted-video-renderer,
            ytm-companion-ad-renderer,
            ytm-statement-banner-renderer,
            ad-slot-renderer,
            .ad-container,
            .ad-interrupting .ytp-ad-overlay-container,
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
                window.__mochiConfig = {
                    adBlock: $adBlockEnabled,
                    hideShorts: $hideShorts,
                    oledBlack: $oledBlack
                };

                let style = document.getElementById('mochitube-native-style');
                if (!style) {
                    style = document.createElement('style');
                    style.id = 'mochitube-native-style';
                    (document.head || document.documentElement).appendChild(style);
                }
                style.textContent = `
                    ytm-mobile-topbar-renderer,
                    header.mobile-topbar-header,
                    .mobile-topbar-header-content,
                    ytm-pivot-bar-renderer,
                    ytm-open-app-button,
                    .open-app-button,
                    a[href*="intent://"],
                    .ytm-autonav-bar-open-app,
                    ytm-app-promo-banner-renderer,
                    .mobile-topbar-header-endpoint {
                        display: none !important;
                        height: 0 !important;
                        min-height: 0 !important;
                        visibility: hidden !important;
                    }

                    html, body {
                        background-color: $bgHex !important;
                        -webkit-tap-highlight-color: transparent !important;
                        overscroll-behavior-y: contain !important;
                        user-select: none !important;
                        -webkit-user-select: none !important;
                    }
                    input, textarea, [contenteditable="true"] {
                        user-select: text !important;
                        -webkit-user-select: text !important;
                    }

                    ytm-app, #app, .page-container {
                        padding-top: 0 !important;
                        margin-top: 0 !important;
                        padding-bottom: 0 !important;
                        background-color: $bgHex !important;
                    }

                    .player-container,
                    #player-container-id,
                    .sticky-player {
                        top: 0 !important;
                    }

                    ytm-feed-filter-chip-bar-renderer,
                    .chip-bar-container {
                        top: 0 !important;
                        background-color: $bgHex !important;
                    }

                    ytm-watch, ytm-browse, ytm-search, ytm-section-list-renderer,
                    ytm-item-section-renderer, ytm-single-column-watch-next-results-renderer {
                        background-color: $bgHex !important;
                    }
                    ytm-comments-entry-point-header-renderer,
                    .comment-teaser-card {
                        background-color: $surfaceHex !important;
                        border-radius: 14px !important;
                    }

                    ::-webkit-scrollbar {
                        display: none !important;
                        width: 0 !important;
                        height: 0 !important;
                    }

                    $adCss
                    $shortsCss
                `;

                if (window.__mochiTubeLoaded) return;
                window.__mochiTubeLoaded = true;

                try {
                    Object.defineProperty(document, 'hidden', { get: () => false, configurable: true });
                    Object.defineProperty(document, 'visibilityState', { get: () => 'visible', configurable: true });
                    document.addEventListener('visibilitychange', function(e) {
                        e.stopImmediatePropagation();
                    }, true);
                } catch (e) {}

                let lastReportedUrl = '';
                const notifyUrl = () => {
                    const current = window.location.href;
                    if (current !== lastReportedUrl) {
                        lastReportedUrl = current;
                        if (window.MochiBridge && window.MochiBridge.onUrlChanged) {
                            window.MochiBridge.onUrlChanged(current);
                        }
                    }
                };
                window.addEventListener('popstate', notifyUrl);
                window.addEventListener('yt-navigate-finish', notifyUrl);
                const origPushState = history.pushState;
                history.pushState = function() {
                    const ret = origPushState.apply(this, arguments);
                    notifyUrl();
                    return ret;
                };
                const origReplaceState = history.replaceState;
                history.replaceState = function() {
                    const ret = origReplaceState.apply(this, arguments);
                    notifyUrl();
                    return ret;
                };
                notifyUrl();

                let savedMutedState = null;

                const sweepAds = () => {
                    notifyUrl();

                    const openAppBtns = document.querySelectorAll('ytm-open-app-button, .open-app-button');
                    openAppBtns.forEach(el => el.remove());

                    if (!window.__mochiConfig || !window.__mochiConfig.adBlock) return;

                    const skipSelectors = [
                        '.ytp-ad-skip-button',
                        '.ytp-ad-skip-button-modern',
                        '.ytp-skip-ad-button',
                        'button.ytp-ad-skip-button-modern'
                    ];
                    for (const sel of skipSelectors) {
                        const btn = document.querySelector(sel);
                        if (btn) btn.click();
                    }

                    const player = document.querySelector('.html5-video-player');
                    const video = document.querySelector('video');
                    const isAdPlaying = player && (
                        player.classList.contains('ad-showing') ||
                        player.classList.contains('ad-interrupting')
                    );

                    if (isAdPlaying && video) {
                        if (savedMutedState === null) {
                            savedMutedState = video.muted;
                        }
                        video.muted = true;
                        if (isFinite(video.duration) && video.duration > 0) {
                            video.currentTime = video.duration;
                        }
                        video.playbackRate = 16.0;
                    } else if (savedMutedState !== null && video) {
                        video.muted = savedMutedState;
                        video.playbackRate = 1.0;
                        savedMutedState = null;
                    }

                    const dismissBtn = document.querySelector(
                        'ytm-mealbar-promo-renderer button[aria-label="No thanks"], ' +
                        'tp-yt-paper-dialog #dismiss-button button'
                    );
                    if (dismissBtn) dismissBtn.click();
                };

                const observer = new MutationObserver(sweepAds);
                observer.observe(document.documentElement, { childList: true, subtree: true });
                setInterval(sweepAds, 450);
            })();
        """.trimIndent()
    }
}
