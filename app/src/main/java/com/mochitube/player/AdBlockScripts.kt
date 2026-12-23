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
        val cardColor = theme.cardHex(appearanceMode)
        val accentHex = theme.accentHex(isLight)
        val onAccentHex = if (isLight) "#FFFFFF" else if (theme.onAccentDark) "#111114" else "#FFFFFF"
        val borderColor = if (isLight) "rgba(0,0,0,0.08)" else "rgba(255,255,255,0.08)"
        val colorScheme = if (isLight) "light" else "dark"
        val primaryTextHex = if (isLight) "#14141C" else "#F4F4F8"
        val secondaryTextHex = if (isLight) "#5E5E70" else "#A4A4B4"
        val subtleLayerHex = if (isLight) "rgba(0,0,0,0.06)" else "rgba(255,255,255,0.09)"
        val outlineHex = if (isLight) "rgba(0,0,0,0.12)" else "rgba(255,255,255,0.14)"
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
                    :root {
                        --ytm-mobile-topbar-height: 0px !important;
                        color-scheme: $colorScheme;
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
                        border-bottom: none !important;
                    }
                    ytm-related-chip-cloud-renderer,
                    .related-chips-slot-wrapper,
                    ytm-chip-cloud-renderer,
                    .chip-cloud-renderer {
                        position: static !important;
                        top: auto !important;
                        z-index: auto !important;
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
                    ytm-feed-filter-chip-bar-renderer::after {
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
                    html body .mochi-owner-pill {
                        width: auto !important;
                        max-width: 100% !important;
                        white-space: nowrap !important;
                    }
                    html body .mochi-owner-pill.mochi-owner-pill::after {
                        content: attr(data-mochi-name) !important;
                        color: #FFFFFF !important;
                        font-size: 12px !important;
                        font-weight: 500 !important;
                        line-height: 16px !important;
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
                // Nhớ vị trí đang xem trước khi trang xem bị chuyển hướng, để quay lại phát tiếp đúng chỗ
                var rememberPosition = function() {
                    try {
                        var vid = new URL(location.href).searchParams.get('v');
                        var v = document.querySelector('video');
                        if (vid && v && v.currentTime > 5) {
                            window.__mochiResume = { vid: vid, t: v.currentTime, at: Date.now() };
                            window.__mochiReadySentFor = '';
                        }
                    } catch (e) {}
                };
                var rawPush = history.pushState;
                history.pushState = function() {
                    var target = arguments.length >= 3 ? arguments[2] : '';
                    if (window.__mochiIsPlayer && target && isBrowseTarget(String(target))) {
                        try {
                            var absUrl = new URL(String(target), location.href).href;
                            if (window.MochiBridge && window.MochiBridge.onPlayerEscapedToBrowse) {
                                rememberPosition();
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
                                rememberPosition();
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
                var tone = function(color) {
                    var m = /rgba?\(([^)]+)\)/.exec(color || '');
                    if (!m) return null;
                    var p = m[1].split(/[\s,\/]+/).map(parseFloat);
                    return { a: p.length > 3 ? p[3] : 1 };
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
                var fixComments = function() {
                    if (!window.__mochiIsPlayer || !document.querySelector('ytm-comment-thread-renderer, ytm-comment-renderer, ytm-engagement-panel-section-list-renderer')) return;
                    var btns = document.querySelectorAll('button[aria-label]:not([data-mochi-cm])');
                    var name = null;
                    for (var i = 0; i < btns.length; i++) {
                        var b = btns[i];
                        if (b.offsetHeight < 60) continue;
                        var label = b.getAttribute('aria-label') || '';
                        var needName = label.charAt(0) !== '@', done = true;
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
                    fixComments();
                };

                lightweightTick();
                setInterval(lightweightTick, 2200);
            })();
        """.trimIndent()
    }
}
