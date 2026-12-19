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

    val injectedJs: String = """
        (function() {
            if (window.__mochiTubeLoaded) return;
            window.__mochiTubeLoaded = true;

            // 1. Keep page visibility always "visible" for background playback
            try {
                Object.defineProperty(document, 'hidden', { get: () => false, configurable: true });
                Object.defineProperty(document, 'visibilityState', { get: () => 'visible', configurable: true });
                document.addEventListener('visibilitychange', function(e) {
                    e.stopImmediatePropagation();
                }, true);
            } catch (e) {}

            // 2. Hide visual ad elements via CSS
            const style = document.createElement('style');
            style.textContent = `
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
            `;
            (document.head || document.documentElement).appendChild(style);

            // 3. Auto-skip video ads & dismiss promo popups
            let savedMutedState = null;

            const sweepAds = () => {
                // Click skip button immediately if available
                const skipSelectors = [
                    '.ytp-ad-skip-button',
                    '.ytp-ad-skip-button-modern',
                    '.ytp-skip-ad-button',
                    'button.ytp-ad-skip-button-modern'
                ];
                for (const sel of skipSelectors) {
                    const btn = document.querySelector(sel);
                    if (btn) {
                        btn.click();
                    }
                }

                // Fast-forward unskippable ad video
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

                // Dismiss "Continue watching?" / Premium upsell dialogs
                const dismissBtn = document.querySelector(
                    'ytm-mealbar-promo-renderer button[aria-label="No thanks"], ' +
                    'tp-yt-paper-dialog #dismiss-button button'
                );
                if (dismissBtn) dismissBtn.click();
            };

            const observer = new MutationObserver(sweepAds);
            observer.observe(document.documentElement, { childList: true, subtree: true });
            setInterval(sweepAds, 400);
        })();
    """.trimIndent()
}
