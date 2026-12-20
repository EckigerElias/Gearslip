// Gearslip sends Tab / Shift+Tab for the knob. Keep one real link per video in
// that sequence so the WebView still handles Enter, history and touch itself.
(() => {
    if (window !== window.top || location.protocol !== 'https:') return;
    if (!['m.youtube.com', 'www.youtube.com', 'youtube.com'].includes(location.hostname)) return;
    if (document.getElementById('gs-video-list')) return;

    const style = document.createElement('style');
    style.id = 'gs-video-list';
    style.textContent = `
        [data-gs-video] {
            --ytd-rich-grid-items-per-row: 1;
            box-sizing: border-box !important;
            grid-column: 1 / -1 !important;
            flex: 0 0 100% !important;
            width: 100% !important;
            max-width: 100% !important;
            margin-inline: 0 !important;
            padding: 6px !important;
            scroll-margin-block: 60px;
        }
        [data-gs-row] {
            --gs-thumb: clamp(88px, 20vw, 144px);
            display: flex !important;
            flex-flow: row nowrap !important;
            align-items: center !important;
            gap: 12px !important;
            height: auto !important;
            min-height: 0 !important;
            padding-block: 4px !important;
            direction: ltr;
        }
        [data-gs-row] > [data-gs-thumb] {
            order: -1;
            flex: 0 0 var(--gs-thumb) !important;
            width: var(--gs-thumb) !important;
            height: calc(var(--gs-thumb) * 9 / 16) !important;
            min-width: 0 !important;
            min-height: 0 !important;
            margin: 0 !important;
            padding: 0 !important;
            position: relative !important;
            overflow: hidden !important;
            border-radius: 8px;
        }
        [data-gs-thumb] :is(yt-image, yt-img-shadow, ytd-thumbnail, .video-thumbnail-container-large,
            .video-thumbnail-bg, .yt-thumbnail-view-model, .yt-core-image-host, img) {
            width: 100% !important;
            height: 100% !important;
            padding: 0 !important;
            object-fit: cover !important;
        }
        [data-gs-row] > [data-gs-details] {
            flex: 1 1 0% !important;
            min-width: 0 !important;
            margin: 0 !important;
            position: static !important;
        }
        [data-gs-details] :is(h3, h4, #video-title, .media-item-headline) {
            display: -webkit-box !important;
            -webkit-box-orient: vertical;
            -webkit-line-clamp: 2;
            overflow: hidden;
            font-size: clamp(15px, 2.4vw, 20px) !important;
            line-height: 1.25 !important;
        }
        [data-gs-video]:focus-within {
            outline: 3px solid white !important;
            outline-offset: -5px !important;
            box-shadow: inset 0 0 0 7px black !important;
            border-radius: 10px;
        }
        [data-gs-video] [data-gs-play]:focus-visible { outline: none !important; }
    `;
    document.head.appendChild(style);

    const cards = [
        'ytm-rich-item-renderer', 'ytm-video-with-context-renderer', 'ytm-media-item',
        'ytm-video-renderer', 'ytm-compact-video-renderer', 'ytm-playlist-video-renderer',
        'ytd-rich-item-renderer', 'ytd-video-renderer', 'ytd-grid-video-renderer',
        'ytd-compact-video-renderer', 'ytd-playlist-video-renderer', 'yt-lockup-view-model'
    ].join(',');
    const links = 'a[href*="/watch?"],a[href*="/shorts/"],a[href*="/live/"]';
    const controls = 'a[href],button,[tabindex],[role="button"]';

    // Mobile and desktop wrap the same two parts in different numbers of containers.
    // Mark the siblings where thumbnail and title diverge without moving YouTube's nodes.
    function compactRow(card, candidates) {
        const image = card.querySelector('img[src*="/vi/"], img[src*="/vi_webp/"], ytd-thumbnail, ' +
            '.video-thumbnail-container-large, .media-item-thumbnail-container, .yt-lockup-view-model__content-image, .yt-thumbnail-view-model') ||
            Array.from(candidates, link => link.querySelector('img')).find(Boolean);
        if (!image) return;
        const title = card.querySelector('#video-title, .media-item-headline, .yt-lockup-metadata-view-model__title, h3, h4') ||
            Array.from(candidates).find(link => !link.contains(image) && link.textContent.trim());
        if (!title || image.contains(title) || title.contains(image)) return;
        let thumb = image;
        while (thumb !== card && !thumb.parentElement.contains(title)) thumb = thumb.parentElement;
        if (thumb === card) return;
        const row = thumb.parentElement;
        let details = title;
        while (details.parentElement !== row) details = details.parentElement;
        row.setAttribute('data-gs-row', '');
        thumb.setAttribute('data-gs-thumb', '');
        details.setAttribute('data-gs-details', '');
    }

    function prepare(card) {
        // A mobile grid cell can wrap another renderer. Only the outer card is a row.
        if (card.parentElement?.closest(cards)) return;
        const candidates = card.querySelectorAll(links);
        // Some variants hide the thumbnail link and leave the title visible.
        const play = Array.from(candidates).find(a => a.getClientRects().length) || candidates[0];
        if (!play || card.closest('dialog,[role="dialog"],#movie_player,ytm-player')) return;
        card.setAttribute('data-gs-video', '');
        compactRow(card, candidates);
        if (card.tabIndex >= 0) card.tabIndex = -1;
        for (const control of card.querySelectorAll(controls)) {
            control.toggleAttribute('data-gs-play', control === play);
            const index = control === play ? 0 : -1;
            if (control.tabIndex !== index) control.tabIndex = index;
        }
    }

    // YouTube replaces and extends the feed without loading another document.
    const pending = new Set();
    let frame = 0;
    function scan(node) {
        if (node.nodeType !== Node.ELEMENT_NODE) return;
        let card = node.closest(cards);
        while (card) {
            pending.add(card);
            card = card.parentElement?.closest(cards);
        }
        node.querySelectorAll(cards).forEach(item => pending.add(item));
        if (pending.size && !frame) frame = requestAnimationFrame(() => {
            frame = 0;
            for (const item of pending) if (item.isConnected) prepare(item);
            pending.clear();
        });
    }
    scan(document.body);
    new MutationObserver(changes => {
        for (const change of changes) {
            if (change.type === 'attributes') scan(change.target);
            else {
                change.addedNodes.forEach(scan);
                // A renderer may remove its thumbnail while retaining the title.
                if (change.removedNodes.length && change.target.closest(cards)) scan(change.target);
            }
        }
    }).observe(document.body, { childList: true, subtree: true, attributes: true, attributeFilter: ['href', 'src'] });

    // Skip unrelated shelves and buttons between videos. At either end let
    // normal traversal reach the site's navigation and Gearslip's toolbar.
    window.addEventListener('keydown', event => {
        if (event.key !== 'Tab' || event.altKey || event.ctrlKey || event.metaKey ||
            !event.target.matches?.('[data-gs-play]')) return;
        const videos = document.querySelectorAll('[data-gs-play]');
        const step = event.shiftKey ? -1 : 1;
        for (let i = Array.prototype.indexOf.call(videos, event.target) + step; videos[i]; i += step) {
            const next = videos[i];
            if (!next.getClientRects().length || next.closest('[hidden],[inert],[aria-hidden="true"]')) continue;
            next.focus({preventScroll: true});
            if (document.activeElement !== next) continue;
            event.preventDefault();
            event.stopImmediatePropagation();
            next.closest('[data-gs-video]').scrollIntoView({block: 'nearest'});
            return;
        }
    }, true);
})();
