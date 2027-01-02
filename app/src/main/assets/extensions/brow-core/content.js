// Brow Content Script: Cosmetic ad hiding, Multi-Resolution Player Extractor, and Privacy-Preserving Debug Site Anonymizer
(function () {
  // Only hide unambiguous ad slots (never override page viewport/overflow CSS)
  const style = document.createElement("style");
  style.textContent = `
    ins.adsbygoogle,
    [id^="google_ads_"],
    [id^="div-gpt-ad"],
    .adsbygoogle,
    iframe[src*="doubleclick.net"],
    iframe[src*="googlesyndication.com"],
    iframe[src*="exoclick.com"],
    iframe[src*="popads.net"] {
      display: none !important;
      visibility: hidden !important;
      height: 0 !important;
      max-height: 0 !important;
    }
  `;
  (document.head || document.documentElement).appendChild(style);

  const reported = new Map(); // url -> qualityLabel

  function normalizeQuality(raw) {
    if (!raw) return null;
    const s = String(raw).trim();
    const m = s.match(/(2160|1440|1080|720|540|480|360|240|144)p?/i);
    if (m) return m[1] + "p";
    if (/4k|uhd/i.test(s)) return "2160p";
    if (/fhd|full\s*hd/i.test(s)) return "1080p";
    if (/^hd$/i.test(s)) return "720p";
    if (/^sd$/i.test(s)) return "480p";
    return s.length <= 16 ? s : null;
  }

  function inferQualityFromUrl(url) {
    const m = url.match(/(?:^|[_\-/.\?=])(2160|1440|1080|720|540|480|360|240)p?(?:[_\-/.\?&#]|$)/i);
    return m ? m[1] + "p" : null;
  }

  function isUsableThumbnail(url) {
    if (!url || typeof url !== "string") return false;
    const lower = url.toLowerCase();
    if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false;
    if (/(placeholder|no[-_]?thumb|no[-_]?image|broken|error[-_]?tv|offline|blank\.|spacer\.|1x1\.|default[-_]?poster)/i.test(lower)) {
      return false;
    }
    return true;
  }

  function getPageThumbnail() {
    const videos = document.querySelectorAll("video[poster]");
    for (let i = 0; i < videos.length; i++) {
      const p = videos[i].getAttribute("poster");
      if (p) {
        try {
          const abs = new URL(p, location.href).href;
          if (isUsableThumbnail(abs)) return abs;
        } catch (e) {}
      }
    }
    const og =
      document.querySelector('meta[property="og:image"]')?.getAttribute("content") ||
      document.querySelector('meta[name="twitter:image"]')?.getAttribute("content");
    if (og) {
      try {
        const abs = new URL(og, location.href).href;
        if (isUsableThumbnail(abs)) return abs;
      } catch (e) {}
    }
    return "";
  }

  let lastSentThumb = "";
  function syncPageThumbnail() {
    const thumb = getPageThumbnail();
    if (thumb && thumb !== lastSentThumb) {
      lastSentThumb = thumb;
      try {
        browser.runtime.sendMessage({ type: "pageThumbnail", url: thumb });
      } catch (e) {}
    }
    return thumb;
  }

  function isLikelyDummyVideoUrl(urlStr) {
    if (!urlStr) return true;
    return /(?:\/|_|-|\b)(nosleep|wakelock|wake[-_]?lock|blank|dummy|empty|silent|pixel|1x1|spacer)\.(mp4|webm|m4v)(\?|$|#)/i.test(urlStr);
  }

  function isDummyKeepAwakeVideoElement(vid) {
    if (!vid || vid.tagName !== "VIDEO") return false;
    try {
      if (vid.srcObject) return true;
      if (vid.readyState >= 1) {
        if ((vid.videoWidth > 0 && vid.videoWidth <= 64) || (vid.videoHeight > 0 && vid.videoHeight <= 64)) {
          return true;
        }
        if (vid.loop && isFinite(vid.duration) && vid.duration > 0 && vid.duration < 1.8) {
          return true;
        }
      }
      const r = vid.getBoundingClientRect();
      if (r.width > 0 && r.width <= 16 && r.height > 0 && r.height <= 16) {
        return true;
      }
    } catch (e) {}
    return false;
  }

  function reportVideo(url, qualityLabel) {
    if (!url || typeof url !== "string") return;
    let absUrl = url.trim();
    if (absUrl.startsWith("//")) absUrl = location.protocol + absUrl;
    if (!absUrl.startsWith("http://") && !absUrl.startsWith("https://")) return;
    if (isLikelyDummyVideoUrl(absUrl)) return;
    if (!/\.(mp4|webm|mkv|mov|m4v|avi|flv|3gp|m3u8|mpd)(\?|$|#)/i.test(absUrl) && !absUrl.includes("/hls/")) {
      return;
    }
    const q = normalizeQuality(qualityLabel) || inferQualityFromUrl(absUrl);
    if (reported.has(absUrl) && (!q || reported.get(absUrl) === q)) return;
    reported.set(absUrl, q || "");
    const thumb = syncPageThumbnail();
    try {
      browser.runtime.sendMessage({
        type: "domVideo",
        url: absUrl,
        qualityLabel: q || "",
        thumbnailUrl: thumb || ""
      });
    } catch (e) {}
  }

  function inspectJsObjectForSources(obj, depth = 0) {
    if (!obj || depth > 3) return;
    try {
      if (Array.isArray(obj)) {
        for (let i = 0; i < Math.min(obj.length, 30); i++) {
          const item = obj[i];
          if (item && typeof item === "object") {
            const u = item.src || item.file || item.url || item.videoUrl || item.hls;
            const q = item.label || item.quality || item.res || item.resolution || item.size || item.height;
            if (typeof u === "string") reportVideo(u, q);
          }
        }
        return;
      }
      if (typeof obj === "object") {
        const keys = Object.keys(obj);
        for (let i = 0; i < Math.min(keys.length, 60); i++) {
          const k = keys[i];
          const val = obj[k];
          if (typeof val === "string" && (val.includes(".mp4") || val.includes(".m3u8") || val.includes(".webm"))) {
            const qHint = /(2160|1440|1080|720|540|480|360|240|hd|sd)/i.test(k) ? k : null;
            reportVideo(val, qHint);
          } else if (val && typeof val === "object" && /(source|qualit|level|video|media|stream|playlist|file)/i.test(k)) {
            inspectJsObjectForSources(val, depth + 1);
          }
        }
      }
    } catch (e) {}
  }

  function scanJsPlayerApis() {
    try {
      const win = window.wrappedJSObject || window;
      // Video.js
      if (win.videojs && typeof win.videojs.getAllPlayers === "function") {
        const players = win.videojs.getAllPlayers();
        if (players) {
          for (let i = 0; i < players.length; i++) {
            const p = players[i];
            if (p && typeof p.currentSources === "function") {
              inspectJsObjectForSources(p.currentSources(), 0);
            }
          }
        }
      }
      // JWPlayer
      if (typeof win.jwplayer === "function") {
        const jw = win.jwplayer();
        if (jw && typeof jw.getPlaylistItem === "function") {
          const item = jw.getPlaylistItem();
          if (item && item.sources) inspectJsObjectForSources(item.sources, 0);
        }
      }
      // Common global player config objects (flashvars, playerConfig, videoConfig, etc.)
      const globalKeys = ["flashvars", "playerConfig", "videoConfig", "player_config", "mediaDefinitions"];
      for (const gk of globalKeys) {
        if (win[gk]) inspectJsObjectForSources(win[gk], 0);
      }
      // Also scan any flashvars_* globals
      for (const k of Object.keys(win)) {
        if (k.startsWith("flashvars_") && win[k]) {
          inspectJsObjectForSources(win[k], 0);
        }
      }
    } catch (e) {}
  }

  function scanVideoSources() {
    syncPageThumbnail();

    // 1. Standard <video> and <source> elements
    document.querySelectorAll("video, video source").forEach((el) => {
      const ownerVid = el.tagName === "VIDEO" ? el : el.closest("video");
      if (ownerVid && isDummyKeepAwakeVideoElement(ownerVid)) return;
      const src = el.currentSrc || el.src || el.getAttribute("src");
      const q =
        el.getAttribute("label") ||
        el.getAttribute("data-res") ||
        el.getAttribute("data-quality") ||
        el.getAttribute("size") ||
        el.getAttribute("title") ||
        el.getAttribute("res");
      if (src) reportVideo(src, q);
    });

    // 2. Player UI quality switcher elements (data-src, data-url, data-file, href)
    document
      .querySelectorAll("[data-quality], [data-res], [data-resolution], [data-label], [data-src], [data-file]")
      .forEach((el) => {
        const candidateUrl =
          el.getAttribute("data-src") ||
          el.getAttribute("data-url") ||
          el.getAttribute("data-file") ||
          el.getAttribute("href");
        if (!candidateUrl) return;
        const q =
          el.getAttribute("data-quality") ||
          el.getAttribute("data-res") ||
          el.getAttribute("data-resolution") ||
          el.getAttribute("data-label") ||
          el.textContent;
        reportVideo(candidateUrl, q);
      });

    // 3. Live JS Player APIs (Video.js, JWPlayer, flashvars, playerConfig)
    scanJsPlayerApis();

    // 4. Inline <script> configs: both source objects AND key:url pairs (e.g. "720p": "https://...mp4")
    document.querySelectorAll("script:not([src])").forEach((script) => {
      const text = script.textContent || "";
      if (text.length < 20 || text.length > 350000) return;
      if (!/(\.mp4|\.m3u8|\.webm)/i.test(text)) return;

      // Pattern A: object blocks { ... url ... label/quality ... }
      const objRegex = /\{[^{}]{10,450}?(https?:\\?\/\\?\/[^"'\s\\]+\.(?:mp4|m3u8|webm)[^"'\s]*)[^{}]{0,220}?\}/gi;
      let m;
      let count = 0;
      while ((m = objRegex.exec(text)) !== null && count < 30) {
        count++;
        const block = m[0];
        const rawUrl = m[1].replace(/\\\//g, "/");
        const qMatch = block.match(/(?:label|quality|res|resolution|size|height)["']?\s*[:=]\s*["']?([^"',}\s]+)/i);
        reportVideo(rawUrl, qMatch ? qMatch[1] : null);
      }

      // Pattern B: direct key-value mappings like "720p":"https://..." or video_alt_url:"https://..."
      const kvRegex = /["']?([a-z0-9_]{2,24})["']?\s*[:=]\s*["'](https?:\\?\/\\?\/[^"'\s]+\.(?:mp4|m3u8|webm)[^"'\s]*)["']/gi;
      let km;
      let kCount = 0;
      while ((km = kvRegex.exec(text)) !== null && kCount < 30) {
        kCount++;
        const keyName = km[1];
        const rawUrl = km[2].replace(/\\\//g, "/");
        const qHint = /(2160|1440|1080|720|540|480|360|240|hd|sd)/i.test(keyName) ? keyName : null;
        reportVideo(rawUrl, qHint);
      }
    });
  }

  scanVideoSources();
  let scanTimer = null;
  const observer = new MutationObserver(() => {
    if (scanTimer) return;
    scanTimer = setTimeout(() => {
      scanTimer = null;
      scanVideoSources();
    }, 600);
  });
  observer.observe(document.documentElement, { childList: true, subtree: true });

  // Privacy-Preserving Debug Site Anonymizer
  // Scrubs ALL site names, URLs, domains, text, IDs, class names, and JS variables.
  function buildAnonymizedDebugReport() {
    const isTop = window === window.top;
    const classMap = new Map();
    const idMap = new Map();
    let clsSeq = 1;
    let idSeq = 1;

    function anonClass(name) {
      if (!classMap.has(name)) classMap.set(name, "c" + clsSeq++);
      return classMap.get(name);
    }

    function anonId(name) {
      if (!idMap.has(name)) idMap.set(name, "id" + idSeq++);
      return idMap.get(name);
    }

    function anonUrl(raw) {
      if (!raw) return "";
      const s = String(raw).trim();
      if (s.startsWith("data:")) return "[DATA_URI]";
      if (s.startsWith("blob:")) return "[BLOB_URI]";
      if (s.startsWith("javascript:")) return "[JS_URI]";
      if (s.startsWith("#")) return "[ANCHOR]";
      const schemeMatch = s.match(/^([a-z][a-z0-9+.-]{1,18}):/i);
      if (schemeMatch) {
        const sch = schemeMatch[1].toLowerCase();
        if (sch !== "http" && sch !== "https") {
          return `[SCHEME:${sch}]`;
        }
      }
      if (/play\.google\.com\/store\/apps\/details/i.test(s) || /market:\/\//i.test(s)) {
        return "[PLAY_STORE_APP_LINK]";
      }
      try {
        const u = new URL(s, location.href);
        const originType = u.origin === location.origin ? "SAME_ORIGIN" : "CROSS_ORIGIN";
        const extMatch = u.pathname.match(/\.([a-z0-9]{2,5})$/i);
        const ext = extMatch ? "." + extMatch[1].toLowerCase() : "";
        return `[URL:${originType}${ext ? ":" + ext : ""}]`;
      } catch (e) {
        return "[URL:REL]";
      }
    }

    // 0. Anonymized Engine, Fingerprint & Media Capability Telemetry
    const pageWin = window.wrappedJSObject || window;
    const pNav = pageWin.navigator || navigator;
    const ua = String((pNav && pNav.userAgent) || "");
    const uaKind =
      ua.indexOf("Chrome/") !== -1 && ua.indexOf("Firefox/") === -1
        ? (ua.indexOf("Mobile") !== -1 || ua.indexOf("Android") !== -1 ? "CHROME_MOBILE" : "CHROME_DESKTOP")
        : (ua.indexOf("Mobile") !== -1 || ua.indexOf("Android") !== -1 ? "FIREFOX_MOBILE" : "FIREFOX_DESKTOP");

    let engineLine = "";
    let codecLine = "";
    let probedApisLine = "None";
    let videoDiagnosticsLine = "None";
    let specialLinksLine = "None";
    try {
      const docStyle = (document.documentElement && document.documentElement.style) || {};
      const evalLen = pageWin.eval ? String(pageWin.eval.toString()).length : -1;
      engineLine = [
        `uaKind=${uaKind}`,
        `shim=${!!pageWin.__browChromeShimApplied}`,
        `winChrome=${typeof pageWin.chrome !== "undefined"}`,
        `vendor="${pNav.vendor || ""}"`,
        `platform="${pNav.platform || ""}"`,
        `productSub="${pNav.productSub || ""}"`,
        `pdfViewer=${!!pNav.pdfViewerEnabled}`,
        `uaData=${"userAgentData" in pNav}`,
        `oscpuInNav=${"oscpu" in pNav}`,
        `buildIdInNav=${"buildID" in pNav}`,
        `installTriggerInWin=${"InstallTrigger" in pageWin}`,
        `mozInnerInWin=${"mozInnerScreenX" in pageWin}`,
        `mozAppearanceInStyle=${("MozAppearance" in docStyle) || ("mozAppearance" in docStyle)}`,
        `webkitTempStorage=${"webkitTemporaryStorage" in pNav}`,
        `webkitFS=${typeof pageWin.webkitRequestFileSystem === "function"}`,
        `navConn=${"connection" in pNav}`,
        `evalLen=${evalLen}`,
        `swCtrl=${!!(navigator.serviceWorker && navigator.serviceWorker.controller)}`
      ].join(", ");
    } catch (e) {
      engineLine = "probe_error";
    }

    try {
      const testVid = document.createElement("video");
      const MS = pageWin.MediaSource || window.MediaSource;
      const msCheck = (m) => (MS && typeof MS.isTypeSupported === "function" ? MS.isTypeSupported(m) : false);
      codecLine = [
        `hls="${testVid.canPlayType("application/vnd.apple.mpegurl")}"`,
        `mp4Avc="${testVid.canPlayType('video/mp4; codecs="avc1.42E01E, mp4a.40.2"')}"`,
        `mp4Hvc1="${testVid.canPlayType('video/mp4; codecs="hvc1.1.6.L93.B0"')}"`,
        `mp4Hev1="${testVid.canPlayType('video/mp4; codecs="hev1.1.6.L93.B0"')}"`,
        `mkv="${testVid.canPlayType("video/x-matroska")}"`,
        `webmVp9="${testVid.canPlayType('video/webm; codecs="vp9"')}"`,
        `mseAvc=${msCheck('video/mp4; codecs="avc1.42E01E, mp4a.40.2"')}`,
        `mseHvc1=${msCheck('video/mp4; codecs="hvc1.1.6.L93.B0"')}`,
        `mseVp9=${msCheck('video/webm; codecs="vp9"')}`
      ].join(", ");
    } catch (e) {
      codecLine = "codec_probe_error";
    }

    try {
      const rawProbes = pageWin.__browMediaProbes;
      if (rawProbes && typeof rawProbes.length === "number" && rawProbes.length > 0) {
        const items = [];
        for (let i = 0; i < Math.min(rawProbes.length, 45); i++) {
          items.push(String(rawProbes[i]));
        }
        probedApisLine = items.join(" | ");
      }
    } catch (e) {}

    try {
      const vids = Array.from(document.querySelectorAll("video"));
      if (vids.length > 0) {
        videoDiagnosticsLine = vids.slice(0, 8).map((v, idx) => {
          const r = v.getBoundingClientRect();
          const errCode = v.error ? v.error.code : 0;
          const srcKind = anonUrl(v.currentSrc || v.src || "");
          return `v${idx}(${Math.round(r.width)}x${Math.round(r.height)}, intrinsic=${v.videoWidth}x${v.videoHeight}, ready=${v.readyState}, net=${v.networkState}, err=${errCode}, src=${srcKind || "NONE"})`;
        }).join(" ; ");
      }
    } catch (e) {}

    try {
      const specialSet = new Set();
      document.querySelectorAll("a[href]").forEach((a) => {
        const rawHref = a.getAttribute("href") || "";
        const tag = anonUrl(rawHref);
        if (
          tag.startsWith("[SCHEME:") ||
          tag === "[PLAY_STORE_APP_LINK]" ||
          tag.endsWith(":.apk]") ||
          tag.endsWith(":.m3u8]") ||
          tag.endsWith(":.mp4]") ||
          tag.endsWith(":.mkv]")
        ) {
          specialSet.add(tag);
        }
      });
      const bodySample = (document.body && document.body.innerText) ? document.body.innerText.slice(0, 12000) : "";
      const gateTextHit = !!(bodySample && EXTERNAL_PLAYER_TEXT_RE.test(bodySample));
      specialLinksLine = `gateTextMatched=${gateTextHit}, specialAnchors=${specialSet.size ? Array.from(specialSet).join(", ") : "None"}`;
    } catch (e) {}

    // 1. Viewport, Stylesheets, and Horizontal Overflow Telemetry
    const vw = window.innerWidth;
    const vh = window.innerHeight;
    const docSw = document.documentElement ? document.documentElement.scrollWidth : 0;
    const docCw = document.documentElement ? document.documentElement.clientWidth : 0;
    const viewportMeta = document.querySelector('meta[name="viewport"]')?.getAttribute("content") || "NONE";

    let totalSheets = 0;
    let accessibleSheets = 0;
    let totalRules = 0;
    let blockedOrCrossOriginSheets = 0;
    const linkStylesheets = document.querySelectorAll('link[rel~="stylesheet"]').length;
    try {
      totalSheets = document.styleSheets.length;
      for (const sheet of document.styleSheets) {
        try {
          totalRules += sheet.cssRules ? sheet.cssRules.length : 0;
          accessibleSheets++;
        } catch (e) {
          blockedOrCrossOriginSheets++;
        }
      }
    } catch (e) {}

    // Find elements overflowing viewport width
    const overflowElements = [];
    if (isTop) {
      document.querySelectorAll("*").forEach((el) => {
        if (overflowElements.length >= 12) return;
        const rect = el.getBoundingClientRect();
        if (rect.width > vw + 2) {
          const cs = getComputedStyle(el);
          overflowElements.push(
            `<${el.tagName.toLowerCase()} cls="${Array.from(el.classList).slice(0, 3).map(anonClass).join(" ")}"> ` +
            `rectW=${Math.round(rect.width)}px vw=${vw}px pos=${cs.position} display=${cs.display} overflowX=${cs.overflowX}`
          );
        }
      });
    }

    // 2. Structural Anonymized DOM Snapshot (deep depth=30 so nested SPA hero/player trees are never truncated)
    let nodeBudget = isTop ? 850 : 320;
    const maxDepth = 30;
    const SKIP_TAGS = new Set(["SCRIPT", "NOSCRIPT", "SVG", "PATH", "STYLE"]);

    function serializeNode(node, depth) {
      if (!node || nodeBudget <= 0 || depth > maxDepth) return "";
      if (node.nodeType === Node.TEXT_NODE) {
        const t = (node.textContent || "").trim();
        if (!t) return "";
        return `[T:${t.length}c]`;
      }
      if (node.nodeType !== Node.ELEMENT_NODE) return "";

      const tag = node.tagName;
      if (SKIP_TAGS.has(tag)) {
        return `<${tag.toLowerCase()} /* scrubbed */ />`;
      }

      nodeBudget--;
      const attrs = [];
      if (node.id) attrs.push(`id="${anonId(node.id)}"`);
      if (node.classList && node.classList.length > 0) {
        const mapped = Array.from(node.classList).slice(0, 5).map(anonClass).join(" ");
        attrs.push(`class="${mapped}"`);
      }
      if (tag === "META" && node.getAttribute("name")?.toLowerCase() === "viewport") {
        attrs.push(`name="viewport" content="${node.getAttribute("content") || ""}"`);
      }
      if (tag === "LINK") {
        const rel = node.getAttribute("rel");
        if (rel) attrs.push(`rel="${rel.replace(/[^a-z\s-]/gi, "")}"`);
        if (node.getAttribute("href")) attrs.push(`href="${anonUrl(node.getAttribute("href"))}"`);
      }
      if (tag === "A" && node.getAttribute("href")) {
        attrs.push(`href="${anonUrl(node.getAttribute("href"))}"`);
      }
      if ((tag === "IMG" || tag === "VIDEO" || tag === "SOURCE" || tag === "IFRAME") && node.getAttribute("src")) {
        attrs.push(`src="${anonUrl(node.getAttribute("src"))}"`);
      }
      if (tag === "INPUT" && node.getAttribute("type")) {
        attrs.push(`type="${node.getAttribute("type")}"`);
      }

      // Attach concise computed layout info for visible elements
      try {
        const rect = node.getBoundingClientRect();
        const cs = getComputedStyle(node);
        if (cs.display === "none" || cs.visibility === "hidden") {
          attrs.push(`style-hint="hidden"`);
        } else if (rect.width > 0 || rect.height > 0) {
          const hints = [];
          if (cs.position !== "static") hints.push(`pos:${cs.position}`);
          if (cs.display !== "block" && cs.display !== "inline") hints.push(`d:${cs.display}`);
          if (rect.width > vw + 2) hints.push(`OVERFLOW:${Math.round(rect.width)}px`);
          if ((rect.height > vh * 0.45 && depth > 1) || tag === "IFRAME" || tag === "VIDEO") {
            hints.push(`sz:${Math.round(rect.width)}x${Math.round(rect.height)}px`);
          }
          if (hints.length > 0) attrs.push(`layout="${hints.join(";")}"`);
        }
      } catch (e) {}

      const indent = "  ".repeat(Math.min(depth, 18));
      const openTag = `<${tag.toLowerCase()}${attrs.length ? " " + attrs.join(" ") : ""}>`;
      const children = [];
      if (node.shadowRoot) {
        for (const sChild of node.shadowRoot.childNodes) {
          if (nodeBudget <= 0) break;
          const s = serializeNode(sChild, depth + 1);
          if (s) children.push(s);
        }
      }
      for (const child of node.childNodes) {
        if (nodeBudget <= 0) break;
        const s = serializeNode(child, depth + 1);
        if (s) children.push(s);
      }
      if (children.length === 0) return `${indent}${openTag}</${tag.toLowerCase()}>`;
      if (children.length === 1 && children[0].startsWith("[T:")) {
        return `${indent}${openTag}${children[0]}</${tag.toLowerCase()}>`;
      }
      return `${indent}${openTag}\n${children.join("\n")}\n${indent}</${tag.toLowerCase()}>`;
    }

    const lines = [
      isTop ? "=== BROW SANITIZED SITE DEBUG SNAPSHOT (TOP_FRAME) ===" : "=== BROW SANITIZED SUBFRAME SNAPSHOT (IFRAME) ===",
      `Viewport: ${vw}x${vh} | DPR: ${window.devicePixelRatio} | scrollWidth: ${docSw} | clientWidth: ${docCw}`,
      `Viewport Meta: ${viewportMeta}`,
      `Stylesheets: <link> count=${linkStylesheets}, document.styleSheets=${totalSheets}, accessible=${accessibleSheets} (${totalRules} rules), crossOrigin=${blockedOrCrossOriginSheets}`,
      `Media Elements: video=${document.querySelectorAll("video").length}, source=${document.querySelectorAll("source").length}, iframe=${document.querySelectorAll("iframe").length}`,
      `Engine State: ${engineLine}`,
      `Codec Matrix: ${codecLine}`,
      `Page Probed Media APIs: ${probedApisLine}`,
      `Video Elements Detail: ${videoDiagnosticsLine}`,
      `Gate & Link Signals: ${specialLinksLine}`,
      ...(isTop
        ? [
            "",
            "--- Overflowing Elements (> viewport width) ---",
            ...(overflowElements.length ? overflowElements : ["None"])
          ]
        : []),
      "",
      "--- Anonymized DOM Structure ---",
      serializeNode(document.body || document.documentElement, 0)
    ];

    return lines.join("\n");
  }

  // =========================================================================
  // 1. Disable Infinite Scroll (Restore Classic 1, 2, 3... Pagination)
  // =========================================================================
  let disableInfiniteScroll = true;
  let infiniteScrollGuardInjected = false;

  function injectInfiniteScrollPageGuard() {
    if (infiniteScrollGuardInjected || window !== window.top) return;
    infiniteScrollGuardInjected = true;
    try {
      const s = document.createElement("script");
      s.textContent = `(function(){
        if (window.__browNoInfScrollInstalled) return;
        window.__browNoInfScrollInstalled = true;
        window.__browDisableInfiniteScroll = true;
        const SENTINEL_RE = /(infinite[-_]?scroll|auto[-_]?pag|endless|load[-_]?more[-_]?trigger|pagination[-_]?sentinel|next[-_]?page[-_]?trigger|scroll[-_]?loader|ias[-_]?trigger)/i;
        const origObserve = window.IntersectionObserver && IntersectionObserver.prototype.observe;
        if (origObserve) {
          IntersectionObserver.prototype.observe = function(target) {
            try {
              if (window.__browDisableInfiniteScroll && target && target.nodeType === 1) {
                const sig = ((target.id || "") + " " + (typeof target.className === "string" ? target.className : "") + " " + (target.getAttribute("data-infinite-scroll") || "")).trim();
                if (SENTINEL_RE.test(sig)) return;
              }
            } catch (e) {}
            return origObserve.call(this, target);
          };
        }
      })();`;
      (document.head || document.documentElement).appendChild(s);
      s.remove();
    } catch (e) {}
  }

  function setPageInfiniteScrollFlag(disabled) {
    disableInfiniteScroll = disabled;
    try {
      const win = window.wrappedJSObject || window;
      win.__browDisableInfiniteScroll = disabled;
    } catch (e) {}
    if (disabled) {
      injectInfiniteScrollPageGuard();
      restoreHiddenPagination();
    }
  }

  function looksLikePagination(el) {
    if (!el || el.nodeType !== 1) return false;
    const links = el.querySelectorAll("a[href]");
    if (links.length < 2 || links.length > 40) return false;
    let numericCount = 0;
    let pageHrefCount = 0;
    for (let i = 0; i < links.length; i++) {
      const txt = (links[i].textContent || "").trim();
      const href = links[i].getAttribute("href") || "";
      if (/^\d{1,4}$/.test(txt)) numericCount++;
      if (/([?&](page|p|pg|offset)=|\/page\/\d+)/i.test(href)) pageHrefCount++;
    }
    return numericCount >= 2 || pageHrefCount >= 2;
  }

  function restoreHiddenPagination() {
    if (!disableInfiniteScroll || window !== window.top) return;
    try {
      const candidates = document.querySelectorAll(
        'nav, .pagination, .pager, .paginator, .page-numbers, .nav-links, .pages, [role="navigation"], [aria-label*="page" i], [aria-label*="pagination" i]'
      );
      candidates.forEach((el) => {
        if (!looksLikePagination(el)) return;
        const cs = window.getComputedStyle(el);
        if (cs.display === "none" || cs.visibility === "hidden" || cs.opacity === "0") {
          el.style.setProperty("display", "flex", "important");
          el.style.setProperty("flex-wrap", "wrap", "important");
          el.style.setProperty("visibility", "visible", "important");
          el.style.setProperty("opacity", "1", "important");
        }
      });
    } catch (e) {}
  }

  // =========================================================================
  // 2. Hovering Download Button on Paused Video Players
  // =========================================================================
  const videoButtons = new Map(); // HTMLVideoElement -> HTMLButtonElement
  let rafReposition = 0;

  // Track initial load timestamp for every <video> (do NOT overwrite on loop 'playing' events!)
  ["loadstart", "loadedmetadata"].forEach((evtName) => {
    document.addEventListener(evtName, (ev) => {
      const t = ev.target;
      if (t && t.tagName === "VIDEO") {
        if (evtName === "loadstart" || !t._browActivatedAt) {
          t._browActivatedAt = Date.now();
        }
      }
    }, true);
  });

  function resolveHookedVideoMedia(video) {
    const empty = { directUrl: "", audioUrl: "", segmentUrls: [], audioSegmentUrls: [], isVideoOnly: false };
    if (!video || video.tagName !== "VIDEO") return empty;
    try {
      video.removeAttribute("data-brow-resolved-media");
      video.dispatchEvent(new CustomEvent("__brow_resolve_video__", { bubbles: true }));
      const raw = video.getAttribute("data-brow-resolved-media");
      video.removeAttribute("data-brow-resolved-media");
      if (!raw) return empty;
      const parsed = JSON.parse(raw);
      return {
        directUrl: (parsed && typeof parsed.directUrl === "string") ? parsed.directUrl : "",
        audioUrl: (parsed && typeof parsed.audioUrl === "string") ? parsed.audioUrl : "",
        segmentUrls: (parsed && Array.isArray(parsed.segmentUrls)) ? parsed.segmentUrls : [],
        audioSegmentUrls: (parsed && Array.isArray(parsed.audioSegmentUrls)) ? parsed.audioSegmentUrls : [],
        isVideoOnly: !!(parsed && parsed.isVideoOnly)
      };
    } catch (e) {
      return empty;
    }
  }

  function resolveDirectVideoSrc(video) {
    const candidates = [];
    if (video.currentSrc) candidates.push(video.currentSrc);
    if (video.src) candidates.push(video.src);
    video.querySelectorAll("source").forEach((s) => {
      const u = s.src || s.getAttribute("src");
      if (u) candidates.push(u);
    });
    // Only inspect data-* attributes if they explicitly point to a media/stream URL (never generic page links)
    const dataAttrs = ["data-video-url", "data-mp4", "data-hls", "data-stream", "data-src"];
    let node = video;
    for (let depth = 0; depth < 3 && node; depth++) {
      for (const attr of dataAttrs) {
        const val = node.getAttribute && node.getAttribute(attr);
        if (val && /\.(m3u8|mpd|mp4|mkv|webm|mov|m4v|avi|flv|3gp)(\?|$|#)|[?&](mime|mime_type)=video/i.test(val)) {
          candidates.push(val);
        }
      }
      node = node.parentElement;
    }
    for (const raw of candidates) {
      if (!raw) continue;
      let abs = raw.trim();
      if (abs.startsWith("//")) abs = location.protocol + abs;
      if (abs.startsWith("http://") || abs.startsWith("https://")) {
        return abs;
      }
    }
    return "";
  }

  function resolveVideoCardHref(video) {
    try {
      let node = video;
      for (let depth = 0; depth < 6 && node; depth++) {
        if (node.tagName === "A" && node.href && node.href.startsWith("http")) {
          return node.href;
        }
        const vidId = node.getAttribute && (
          node.getAttribute("data-video-id") ||
          node.getAttribute("data-id") ||
          node.getAttribute("data-item-id")
        );
        if (vidId && vidId.trim().length >= 5) {
          return vidId.trim();
        }
        const link = node.querySelector && node.querySelector("a[href*='/video'], a[href*='/watch'], a[href*='/reel'], a[href*='/shorts'], a[href*='/status'], a[href]");
        if (link && link.href && link.href.startsWith("http")) {
          return link.href;
        }
        node = node.parentElement;
      }
    } catch (e) {}
    return "";
  }

  function resolvePerfHintUrl(video) {
    try {
      const entries = performance.getEntriesByType("resource") || [];
      for (let i = entries.length - 1; i >= Math.max(0, entries.length - 80); i--) {
        const u = entries[i] && entries[i].name;
        if (!u || !u.startsWith("http")) continue;
        const lower = u.toLowerCase();
        if (/(\.ts|\.m4s|\.m4a|\.cmfv|\.cmfa)(\?|$|#)/i.test(lower)) continue;
        if (/\.(m3u8|mpd|mp4|mkv|webm|mov|m4v|avi|flv|3gp)(\?|$|#)/i.test(lower)) {
          return u;
        }
      }
    } catch (e) {}
    return "";
  }

  function resolveVideoTitle(video) {
    try {
      const direct = video.getAttribute("title") || video.getAttribute("aria-label") || "";
      if (direct.trim()) return direct.trim().slice(0, 80);
      let node = video.parentElement;
      for (let depth = 0; depth < 4 && node; depth++) {
        const heading = node.querySelector("h1, h2, h3, h4, .title, [class*='title']");
        if (heading && heading.textContent && heading.textContent.trim().length > 2) {
          return heading.textContent.trim().slice(0, 80);
        }
        node = node.parentElement;
      }
      return (document.title || "video").trim().slice(0, 80);
    } catch (e) {
      return "video";
    }
  }

  function resolveVideoPoster(video) {
    try {
      const p = video.getAttribute("poster");
      if (p) return new URL(p, location.href).href;
      let node = video.parentElement;
      for (let depth = 0; depth < 4 && node; depth++) {
        const imgs = node.querySelectorAll ? node.querySelectorAll("img") : [];
        for (let i = 0; i < imgs.length; i++) {
          const img = imgs[i];
          const src = img.currentSrc || img.src || img.getAttribute("data-src") || "";
          if (!src || src.startsWith("data:")) continue;
          const r = img.getBoundingClientRect();
          if ((r.width >= 90 && r.height >= 90) || (img.naturalWidth >= 150 && img.naturalHeight >= 150)) {
            return new URL(src, location.href).href;
          }
        }
        node = node.parentElement;
      }
    } catch (e) {}
    return "";
  }

  function formatHeightAsQuality(h) {
    if (!h || !isFinite(h) || h <= 0) return "";
    if (h >= 2100) return "2160p";
    if (h >= 1400 && h <= 1480) return "1440p";
    if (h >= 1060 && h <= 1100) return "1080p";
    if (h >= 700 && h <= 740) return "720p";
    if (h >= 520 && h <= 560) return "540p";
    if (h >= 460 && h <= 500) return "480p";
    if (h >= 340 && h <= 380) return "360p";
    if (h >= 220 && h <= 260) return "240p";
    return Math.round(h) + "p";
  }

  function resolveVideoResolution(video) {
    try {
      if (video && video.videoHeight && video.videoHeight > 0) {
        return formatHeightAsQuality(video.videoHeight);
      }
      const src = resolveDirectVideoSrc(video);
      if (src) {
        const fromReported = reported.get(src);
        if (fromReported) return fromReported;
        const inferred = inferQualityFromUrl(src);
        if (inferred) return inferred;
      }
      const attrQ =
        video.getAttribute("data-quality") ||
        video.getAttribute("data-res") ||
        video.getAttribute("label");
      if (attrQ) return normalizeQuality(attrQ) || "";
    } catch (e) {}
    return "";
  }

  const dismissedHoverVideos = new WeakSet();
  let activeRevealedVideo = null;
  let lastPopupVideo = null;
  let lastPlaylistVideo = null;
  let trimPreviewState = null;

  function findVideoAtPoint(x, y, targetEl) {
    try {
      if (targetEl && targetEl.tagName === "VIDEO") return targetEl;
      if (targetEl && typeof targetEl.closest === "function") {
        const closestVid = targetEl.closest("video");
        if (closestVid) return closestVid;
      }
      const videos = document.querySelectorAll("video");
      let best = null;
      let bestScore = -1e9;
      for (let i = 0; i < videos.length; i++) {
        const v = videos[i];
        const r = v.getBoundingClientRect();
        if (r.width < 100 || r.height < 60) continue;
        if (x < r.left || x > r.right || y < r.top || y > r.bottom) continue;
        try {
          const cs = window.getComputedStyle(v);
          if (cs.display === "none" || cs.visibility === "hidden" || parseFloat(cs.opacity || "1") < 0.05) {
            continue;
          }
        } catch (e) {}
        let score = 0;
        if (!v.paused && !v.ended && v.currentTime > 0) score += 1000;
        else if (!v.paused && !v.ended) score += 500;
        if (v.readyState >= 2) score += 200;
        const area = Math.min(r.width * r.height, 2000000);
        score += Math.floor(area / 10000);
        if (score > bestScore) {
          bestScore = score;
          best = v;
        }
      }
      return best;
    } catch (e) {}
    return null;
  }

  function hidePillsForVideo(video, wrap) {
    if (video && activeRevealedVideo === video) {
      activeRevealedVideo = null;
    }
    const el = wrap || (video ? videoButtons.get(video) : null);
    if (el) {
      el.style.display = "none";
      el.style.transform = "translateX(0px)";
      el.style.opacity = "1";
    }
  }

  function revealPillsForVideo(video) {
    if (!video) return;
    dismissedHoverVideos.delete(video);
    if (activeRevealedVideo && activeRevealedVideo !== video) {
      hidePillsForVideo(activeRevealedVideo);
    }
    activeRevealedVideo = video;
    for (const [vid, btn] of videoButtons.entries()) {
      if (vid !== video && btn) {
        btn.style.display = "none";
      }
    }
    scheduleButtonUpdate();
  }

  function updateSavePillLabel(dlBtn, video) {
    if (!dlBtn || dlBtn.dataset.browSaving === "1") return;
    const labelSpan = dlBtn.querySelector("span");
    if (!labelSpan) return;
    const res = resolveVideoResolution(video);
    const nextText = res ? ("Save · " + res) : "Save";
    if (labelSpan.textContent !== nextText) {
      labelSpan.textContent = nextText;
    }
  }

  function createHoverDownloadButton(video) {
    const wrap = document.createElement("div");
    wrap.className = "brow-hover-dl-wrap";
    wrap.style.cssText = [
      "position:fixed !important",
      "z-index:2147483647 !important",
      "display:none",
      "align-items:center",
      "gap:6px",
      "pointer-events:auto !important",
      "margin:0",
      "padding:0",
      "touch-action:pan-y",
      "will-change:transform,opacity",
      "transition:transform 0.18s ease-out, opacity 0.18s ease-out"
    ].join(";");

    let swipeStartX = 0;
    let swipeStartY = 0;
    let swipeDx = 0;
    let swipeActive = false;
    let suppressClickUntil = 0;

    wrap.addEventListener("touchstart", (e) => {
      if (!e.touches || e.touches.length !== 1) return;
      swipeStartX = e.touches[0].clientX;
      swipeStartY = e.touches[0].clientY;
      swipeDx = 0;
      swipeActive = false;
      wrap.style.transition = "none";
    }, { capture: true, passive: true });

    wrap.addEventListener("touchmove", (e) => {
      if (!e.touches || e.touches.length !== 1) return;
      const dx = e.touches[0].clientX - swipeStartX;
      const dy = e.touches[0].clientY - swipeStartY;
      if (!swipeActive && Math.abs(dx) > 10 && Math.abs(dx) > Math.abs(dy) * 1.2) {
        swipeActive = true;
      }
      if (swipeActive) {
        swipeDx = dx;
        const opacity = Math.max(0.15, 1 - Math.abs(dx) / 110);
        wrap.style.transform = `translateX(${dx}px)`;
        wrap.style.opacity = String(opacity);
        e.stopPropagation();
      }
    }, { capture: true, passive: true });

    const finishSwipe = () => {
      if (!swipeActive) {
        wrap.style.transition = "transform 0.18s ease-out, opacity 0.18s ease-out";
        wrap.style.transform = "translateX(0px)";
        wrap.style.opacity = "1";
        return;
      }
      suppressClickUntil = Date.now() + 350;
      wrap.style.transition = "transform 0.18s ease-out, opacity 0.18s ease-out";
      if (Math.abs(swipeDx) >= 42) {
        const dir = swipeDx >= 0 ? 1 : -1;
        dismissedHoverVideos.add(video);
        if (activeRevealedVideo === video) activeRevealedVideo = null;
        wrap.style.transform = `translateX(${dir * 130}px)`;
        wrap.style.opacity = "0";
        setTimeout(() => {
          wrap.style.display = "none";
          wrap.style.transform = "translateX(0px)";
          wrap.style.opacity = "1";
        }, 190);
      } else {
        wrap.style.transform = "translateX(0px)";
        wrap.style.opacity = "1";
      }
      swipeActive = false;
      swipeDx = 0;
    };

    wrap.addEventListener("touchend", finishSwipe, { capture: true, passive: true });
    wrap.addEventListener("touchcancel", finishSwipe, { capture: true, passive: true });

    const baseBtnCss = [
      "display:inline-flex",
      "align-items:center",
      "justify-content:center",
      "padding:5px 9px",
      "border-radius:999px",
      "background:rgba(15,15,18,0.84)",
      "color:#F4F4F6",
      "border:1px solid rgba(255,255,255,0.22)",
      "box-shadow:0 6px 18px rgba(0,0,0,0.42)",
      "cursor:pointer",
      "pointer-events:auto !important",
      "backdrop-filter:blur(10px)",
      "-webkit-backdrop-filter:blur(10px)",
      "line-height:1",
      "margin:0",
      "touch-action:pan-y"
    ].join(";");

    // 1. Popup (Floating Draggable Player) button
    const popupBtn = document.createElement("button");
    popupBtn.type = "button";
    popupBtn.className = "brow-hover-popup-btn";
    popupBtn.setAttribute("aria-label", "Open popup video");
    popupBtn.innerHTML =
      '<svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="#F4F4F6" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" style="display:block;flex-shrink:0"><rect x="2" y="3" width="20" height="14" rx="2"/><rect x="12" y="10" width="8" height="5" rx="1" fill="#F4F4F6"/></svg>' +
      '<span style="margin-left:4px;font-family:system-ui,-apple-system,sans-serif;font-size:11.5px;font-weight:600;letter-spacing:-0.1px;white-space:nowrap">Popup</span>';
    popupBtn.style.cssText = baseBtnCss;

    const triggerPopup = (ev) => {
      ev.preventDefault();
      ev.stopPropagation();
      ev.stopImmediatePropagation();
      if (Date.now() < suppressClickUntil) return;
      lastPopupVideo = video;
      try { video.pause(); } catch (e) {}
      const hooked = resolveHookedVideoMedia(video);
      const url = resolveDirectVideoSrc(video) || hooked.directUrl;
      const isBlob = !url && (
        (video.currentSrc || "").startsWith("blob:") ||
        (video.src || "").startsWith("blob:") ||
        video.readyState >= 1
      );
      const title = resolveVideoTitle(video);
      const currentTimeMs = Math.max(0, Math.floor((video.currentTime || 0) * 1000));
      hidePillsForVideo(video, wrap);
      try {
        browser.runtime.sendMessage({
          type: "popupVideoRequest",
          url: url,
          boundVideoUrl: hooked.directUrl,
          boundAudioUrl: hooked.audioUrl,
          boundSegmentUrls: hooked.segmentUrls,
          boundAudioSegmentUrls: hooked.audioSegmentUrls,
          boundVideoIsVideoOnly: !!(hooked.isVideoOnly && !resolveDirectVideoSrc(video)),
          isBlob: isBlob,
          title: title,
          pageUrl: location.href,
          startPositionMs: currentTimeMs
        });
      } catch (e) {}
    };

    popupBtn.addEventListener("click", triggerPopup, true);
    popupBtn.addEventListener("pointerdown", (e) => { e.stopPropagation(); }, true);

    // 2. Add to Playlist button
    const playlistBtn = document.createElement("button");
    playlistBtn.type = "button";
    playlistBtn.className = "brow-hover-playlist-btn";
    playlistBtn.setAttribute("aria-label", "Add to playlist");
    playlistBtn.innerHTML =
      '<svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="#F4F4F6" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" style="display:block;flex-shrink:0"><line x1="3" y1="6" x2="15" y2="6"/><line x1="3" y1="12" x2="15" y2="12"/><line x1="3" y1="18" x2="11" y2="18"/><line x1="18" y1="14" x2="18" y2="20"/><line x1="15" y1="17" x2="21" y2="17"/></svg>' +
      '<span style="margin-left:4px;font-family:system-ui,-apple-system,sans-serif;font-size:11.5px;font-weight:600;letter-spacing:-0.1px;white-space:nowrap">Add to playlist</span>';
    playlistBtn.style.cssText = baseBtnCss;

    const triggerAddToPlaylist = (ev) => {
      ev.preventDefault();
      ev.stopPropagation();
      ev.stopImmediatePropagation();
      if (Date.now() < suppressClickUntil) return;
      const hooked = resolveHookedVideoMedia(video);
      const directDomUrl = resolveDirectVideoSrc(video);
      const url = directDomUrl || hooked.directUrl;
      const isBlob = !url && (
        (video.currentSrc || "").startsWith("blob:") ||
        (video.src || "").startsWith("blob:") ||
        video.readyState >= 1
      );
      const poster = resolveVideoPoster(video);
      const title = resolveVideoTitle(video);
      const qualityLabel = resolveVideoResolution(video);
      const itemHref = resolveVideoCardHref(video);
      const videoActivatedAt = video._browActivatedAt || Date.now();
      const perfHintUrl = url ? "" : resolvePerfHintUrl(video);
      const durationMs = (typeof video.duration === "number" && isFinite(video.duration) && video.duration > 0)
        ? Math.round(video.duration * 1000)
        : 0;
      lastPlaylistVideo = video;
      hidePillsForVideo(video, wrap);
      try {
        browser.runtime.sendMessage({
          type: "addToPlaylistRequest",
          url: url,
          boundVideoUrl: hooked.directUrl,
          boundAudioUrl: hooked.audioUrl,
          boundSegmentUrls: hooked.segmentUrls,
          boundAudioSegmentUrls: hooked.audioSegmentUrls,
          boundVideoIsVideoOnly: !!(hooked.isVideoOnly && !directDomUrl),
          isBlob: isBlob,
          poster: poster,
          title: title,
          qualityLabel: qualityLabel || "",
          durationMs: durationMs,
          itemHref: itemHref,
          videoActivatedAt: videoActivatedAt,
          perfHintUrl: perfHintUrl,
          pageUrl: location.href
        });
      } catch (e) {}
    };

    playlistBtn.addEventListener("click", triggerAddToPlaylist, true);
    playlistBtn.addEventListener("pointerdown", (e) => { e.stopPropagation(); }, true);

    // 3. Save (Download) button
    const dlBtn = document.createElement("button");
    dlBtn.type = "button";
    dlBtn.className = "brow-hover-dl-btn";
    dlBtn.setAttribute("aria-label", "Save video");
    const initRes = resolveVideoResolution(video);
    dlBtn.innerHTML =
      '<svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="#F4F4F6" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round" style="display:block;flex-shrink:0"><path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><polyline points="7 10 12 15 17 10"/><line x1="12" y1="15" x2="12" y2="3"/></svg>' +
      '<span style="margin-left:4px;font-family:system-ui,-apple-system,sans-serif;font-size:11.5px;font-weight:600;letter-spacing:-0.1px;white-space:nowrap">' +
      (initRes ? ("Save · " + initRes) : "Save") +
      '</span>';
    dlBtn.style.cssText = baseBtnCss;

    const triggerDownload = (ev) => {
      ev.preventDefault();
      ev.stopPropagation();
      ev.stopImmediatePropagation();
      if (Date.now() < suppressClickUntil) return;
      const hooked = resolveHookedVideoMedia(video);
      const directDomUrl = resolveDirectVideoSrc(video);
      const url = directDomUrl || hooked.directUrl;
      const isBlob = !url && (
        (video.currentSrc || "").startsWith("blob:") ||
        (video.src || "").startsWith("blob:") ||
        video.readyState >= 1
      );
      const poster = resolveVideoPoster(video);
      const title = resolveVideoTitle(video);
      const qualityLabel = resolveVideoResolution(video);
      const itemHref = resolveVideoCardHref(video);
      const videoActivatedAt = video._browActivatedAt || Date.now();
      const perfHintUrl = url ? "" : resolvePerfHintUrl(video);
      hidePillsForVideo(video, wrap);
      try {
        browser.runtime.sendMessage({
          type: "directVideoDownload",
          url: url,
          boundVideoUrl: hooked.directUrl,
          boundAudioUrl: hooked.audioUrl,
          boundSegmentUrls: hooked.segmentUrls,
          boundAudioSegmentUrls: hooked.audioSegmentUrls,
          boundVideoIsVideoOnly: !!(hooked.isVideoOnly && !directDomUrl),
          isBlob: isBlob,
          poster: poster,
          title: title,
          qualityLabel: qualityLabel || "",
          itemHref: itemHref,
          videoActivatedAt: videoActivatedAt,
          perfHintUrl: perfHintUrl,
          pageUrl: location.href
        });
      } catch (e) {}
    };

    dlBtn.addEventListener("click", triggerDownload, true);
    dlBtn.addEventListener("pointerdown", (e) => { e.stopPropagation(); }, true);

    wrap.appendChild(popupBtn);
    wrap.appendChild(playlistBtn);
    wrap.appendChild(dlBtn);
    (document.body || document.documentElement).appendChild(wrap);
    return wrap;
  }

  function updateHoverDownloadButtons() {
    rafReposition = 0;
    const vw = window.innerWidth || document.documentElement.clientWidth || 0;
    const vh = window.innerHeight || document.documentElement.clientHeight || 0;
    const inFullscreen = !!(document.fullscreenElement || document.webkitFullscreenElement);

    // Clean up detached videos
    for (const [vid, btn] of Array.from(videoButtons.entries())) {
      if (!vid.isConnected) {
        try { btn.remove(); } catch (e) {}
        videoButtons.delete(vid);
        if (activeRevealedVideo === vid) activeRevealedVideo = null;
      }
    }

    const videos = document.querySelectorAll("video");
    videos.forEach((vid) => {
      let btn = videoButtons.get(vid);
      const hasMedia = !!(vid.currentSrc || vid.src || vid.querySelector("source") || vid.readyState >= 1 || vid.currentTime > 0);
      if (inFullscreen || !hasMedia || vid !== activeRevealedVideo || dismissedHoverVideos.has(vid)) {
        if (btn) btn.style.display = "none";
        return;
      }

      const rect = vid.getBoundingClientRect();
      const visible =
        rect.width >= 120 &&
        rect.height >= 80 &&
        rect.bottom > 40 &&
        rect.top < vh - 20 &&
        rect.right > 40 &&
        rect.left < vw - 40;

      if (!visible) {
        if (btn) btn.style.display = "none";
        if (activeRevealedVideo === vid) activeRevealedVideo = null;
        return;
      }

      if (!btn) {
        btn = createHoverDownloadButton(vid);
        videoButtons.set(vid, btn);
      }

      const dlBtn = btn.querySelector(".brow-hover-dl-btn");
      if (dlBtn) updateSavePillLabel(dlBtn, vid);

      // Position pills INSIDE the video frame (top-right corner with clean inset)
      const inset = 8;
      btn.style.display = "inline-flex";
      const btnW = btn.offsetWidth || 168;
      const btnH = btn.offsetHeight || 30;

      let topPx = rect.top + inset;
      if (topPx < inset && rect.bottom - btnH - inset >= inset) {
        topPx = inset;
      }
      if (topPx < rect.top + 2 || topPx + btnH > rect.bottom - 2 || topPx + btnH < 0 || topPx > vh) {
        btn.style.display = "none";
        return;
      }

      const minLeft = Math.max(inset, rect.left + inset);
      const maxLeft = Math.min(vw - btnW - inset, rect.right - btnW - inset);
      const leftPx = maxLeft >= minLeft ? maxLeft : minLeft;
      btn.style.top = topPx + "px";
      btn.style.left = leftPx + "px";
    });
  }

  function scheduleButtonUpdate() {
    if (rafReposition) return;
    rafReposition = window.requestAnimationFrame(updateHoverDownloadButtons);
  }

  // Long-press on any <video> (or player overlay covering a <video>) reveals its pills
  (function setupVideoLongPressReveal() {
    let vidLpTimer = null;
    let vidLpX = 0;
    let vidLpY = 0;
    let vidLpTarget = null;

    function cancelVideoLongPress() {
      if (vidLpTimer) {
        clearTimeout(vidLpTimer);
        vidLpTimer = null;
      }
      vidLpTarget = null;
    }

    document.addEventListener("touchstart", (e) => {
      cancelVideoLongPress();
      if (!e.touches || e.touches.length !== 1) return;
      if (e.target && typeof e.target.closest === "function" && e.target.closest(".brow-hover-dl-wrap")) return;
      const t = e.touches[0];
      const video = findVideoAtPoint(t.clientX, t.clientY, e.target);
      if (!video) return;
      vidLpX = t.clientX;
      vidLpY = t.clientY;
      vidLpTarget = video;
      vidLpTimer = setTimeout(() => {
        const target = vidLpTarget;
        vidLpTimer = null;
        vidLpTarget = null;
        if (target && target.isConnected) {
          revealPillsForVideo(target);
        }
      }, 420);
    }, { capture: true, passive: true });

    document.addEventListener("touchmove", (e) => {
      if (!vidLpTimer || !e.touches || e.touches.length !== 1) {
        cancelVideoLongPress();
        return;
      }
      const dx = Math.abs(e.touches[0].clientX - vidLpX);
      const dy = Math.abs(e.touches[0].clientY - vidLpY);
      if (dx > 12 || dy > 12) {
        cancelVideoLongPress();
      }
    }, { capture: true, passive: true });

    document.addEventListener("touchend", cancelVideoLongPress, { capture: true, passive: true });
    document.addEventListener("touchcancel", cancelVideoLongPress, { capture: true, passive: true });
    window.addEventListener("scroll", cancelVideoLongPress, { capture: true, passive: true });

    // Also intercept contextmenu on videos (e.g. long-press or right-click) to reveal pills cleanly
    document.addEventListener("contextmenu", (e) => {
      if (e.target && typeof e.target.closest === "function" && e.target.closest(".brow-hover-dl-wrap")) return;
      const video = findVideoAtPoint(e.clientX, e.clientY, e.target);
      if (video) {
        e.preventDefault();
        revealPillsForVideo(video);
      }
    }, true);
  })();

  const fallbackOverlayVideos = new WeakSet();
  function showInlineBuiltInPlayerFallback(vid, streamUrl) {
    if (!vid || !streamUrl || fallbackOverlayVideos.has(vid)) return;
    const rect = vid.getBoundingClientRect();
    if (rect.width < 110 || rect.height < 70) return;
    fallbackOverlayVideos.add(vid);
    try {
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "brow-hover-dl-wrap";
      btn.textContent = "▶ Play in Built-in Player";
      btn.style.cssText = [
        "position:fixed !important",
        "z-index:2147483647 !important",
        "padding:9px 16px",
        "border-radius:999px",
        "background:rgba(15,15,18,0.92)",
        "color:#F4F4F6",
        "border:1px solid rgba(56,189,248,0.65)",
        "box-shadow:0 8px 24px rgba(0,0,0,0.55)",
        "font-family:system-ui,-apple-system,sans-serif",
        "font-size:13px",
        "font-weight:600",
        "cursor:pointer",
        "pointer-events:auto !important"
      ].join(";");
      const place = () => {
        if (!vid.isConnected) {
          try { btn.remove(); } catch (e) {}
          return;
        }
        const r = vid.getBoundingClientRect();
        if (r.width < 80 || r.height < 50 || r.bottom < 0 || r.top > window.innerHeight) {
          btn.style.display = "none";
          return;
        }
        btn.style.display = "inline-flex";
        const bw = btn.offsetWidth || 180;
        const bh = btn.offsetHeight || 36;
        btn.style.left = Math.max(8, Math.round(r.left + (r.width - bw) / 2)) + "px";
        btn.style.top = Math.max(8, Math.round(r.top + (r.height - bh) / 2)) + "px";
      };
      btn.addEventListener("click", (ev) => {
        ev.preventDefault();
        ev.stopPropagation();
        try { btn.remove(); } catch (e) {}
        browser.runtime.sendMessage({
          type: "popupVideoRequest",
          url: streamUrl,
          title: resolveVideoTitle(vid),
          pageUrl: location.href,
          startPositionMs: 0,
          startExpanded: true
        });
      }, true);
      (document.body || document.documentElement).appendChild(btn);
      place();
      vid.addEventListener("playing", () => {
        try { btn.remove(); } catch (e) {}
      }, { once: true });
      window.addEventListener("scroll", place, { passive: true, capture: true });
      window.addEventListener("resize", place, { passive: true });
    } catch (e) {}
  }

  // Capture-phase media events fire for all <video> and <source> elements in this frame
  let lastPlayNotifyMs = 0;
  ["pause", "play", "playing", "loadedmetadata", "loadeddata", "resize", "emptied", "ended", "error"].forEach((evtName) => {
    document.addEventListener(evtName, (e) => {
      const target = e.target;
      if (!target) return;
      if (evtName === "error" && (target.tagName === "VIDEO" || target.tagName === "SOURCE")) {
        const vid = target.tagName === "VIDEO" ? target : target.closest("video");
        if (vid && vid.isConnected && !isDummyKeepAwakeVideoElement(vid)) {
          const direct = resolveDirectVideoSrc(vid);
          if (direct) {
            reportVideo(direct, null);
            revealPillsForVideo(vid);
            if (/\.(m3u8|mpd|mkv|avi|flv)(\?|$|#)/i.test(direct)) {
              showInlineBuiltInPlayerFallback(vid, direct);
            }
          }
        }
        return;
      }
      if (target.tagName === "VIDEO") {
        scheduleButtonUpdate();
        if (evtName === "loadedmetadata" || evtName === "loadeddata" || evtName === "playing") {
          syncPageThumbnail();
        }
        if (evtName === "playing") {
          const now = Date.now();
          if (now - lastPlayNotifyMs > 400) {
            lastPlayNotifyMs = now;
            try {
              browser.runtime.sendMessage({ type: "pageVideoPlaying" });
            } catch (err) {}
          }
        }
      }
    }, true);
  });

  // Detect "open in another app / download a video player / browser not supported" gates when running on Firefox UA
  const reportedGateUrls = new Set();
  const EXTERNAL_PLAYER_LINK_RE =
    /^(vlc:\/\/|mxplayer:\/\/|playit:\/\/|nplayer-https?:\/\/|potplayer:\/\/|kmplayer:\/\/)|^intent:\/\/.*(video|vlc|mxtech|playit|kmplayer|mpegurl|matroska)|play\.google\.com\/store\/apps\/details\?[^"']*id=(org\.videolan\.vlc|com\.mxtech\.videoplayer|com\.playit\.videoplayer|com\.kmplayer|com\.brouken\.player|video\.player)/i;
  const EXTERNAL_PLAYER_TEXT_RE =
    /(?:download|install|open\s+(?:the\s+|this\s+)?videos?\s+in|watch\s+(?:it\s+|them\s+|this\s+video\s+)?in)\s+(?:a\s+|an\s+|another\s+|our\s+|the\s+)?(?:different\s+app|another\s+app|android\s+app|external\s+(?:app|player)|video\s+player|media\s+player|mx\s*player|vlc\s*player|playit\s*app)|(?:your\s+browser\s+(?:is\s+not|isn't|does\s+not|doesn't)\s+support(?:ed)?\s+(?:this\s+)?video|please\s+use\s+(?:google\s+)?chrome|(?:switch|open)\s+(?:this\s+video\s+|to\s+|in\s+)(?:google\s+)?chrome)/i;

  function scanForExternalPlayerGate() {
    try {
      const ua = (navigator && navigator.userAgent) || "";
      if (ua.indexOf("Chrome/") !== -1 && ua.indexOf("Firefox/") === -1) return;
      const keyUrl = window === window.top ? location.href : (document.referrer || location.href);
      if (!keyUrl || !keyUrl.startsWith("http") || reportedGateUrls.has(keyUrl)) return;
      if (window !== window.top && (window.innerWidth < 180 || window.innerHeight < 100)) return;

      let gateReason = "";
      const links = document.querySelectorAll("a[href]");
      for (let i = 0; i < Math.min(links.length, 160); i++) {
        const a = links[i];
        const href = a.getAttribute("href") || "";
        if (!href || !EXTERNAL_PLAYER_LINK_RE.test(href)) continue;
        const r = a.getBoundingClientRect();
        if (r.width >= 20 && r.height >= 14) {
          gateReason = "Site asks for an external video player app";
          break;
        }
      }

      if (!gateReason && document.body) {
        const textSample = (document.body.innerText || "").slice(0, 12000);
        if (textSample && EXTERNAL_PLAYER_TEXT_RE.test(textSample)) {
          gateReason = "Site asks to open in another app or video player";
        }
      }

      if (gateReason) {
        reportedGateUrls.add(keyUrl);
        browser.runtime.sendMessage({
          type: "externalPlayerGateDetected",
          pageUrl: window === window.top ? location.href : "",
          reason: gateReason
        });
      }
    } catch (e) {}
  }

  let gateScanTimer = null;
  function scheduleGateScan() {
    if (gateScanTimer) return;
    gateScanTimer = setTimeout(() => {
      gateScanTimer = null;
      scanForExternalPlayerGate();
    }, 900);
  }

  document.addEventListener("fullscreenchange", scheduleButtonUpdate, true);
  document.addEventListener("webkitfullscreenchange", scheduleButtonUpdate, true);
  window.addEventListener("scroll", scheduleButtonUpdate, { passive: true, capture: true });
  window.addEventListener("resize", scheduleButtonUpdate, { passive: true });
  setTimeout(scheduleButtonUpdate, 700);
  setTimeout(restoreHiddenPagination, 800);
  setTimeout(scanForExternalPlayerGate, 1100);

  // Also refresh buttons, thumbnails, gate checks & pagination on DOM or poster attribute mutations
  const uiObserver = new MutationObserver(() => {
    scheduleButtonUpdate();
    syncPageThumbnail();
    scheduleGateScan();
    if (disableInfiniteScroll) restoreHiddenPagination();
  });
  uiObserver.observe(document.documentElement, {
    childList: true,
    subtree: true,
    attributes: true,
    attributeFilter: ["poster"]
  });

  // =========================================================================
  // 3. Long-Press on Blank Space -> Page Context Menu ("Request desktop version" / "Chrome Video Mode")
  // =========================================================================
  if (window === window.top) {
    let lpTimer = null;
    let lpStartX = 0;
    let lpStartY = 0;

    function isInteractiveOrMediaTarget(el) {
      if (!el || el.nodeType !== 1) return false;
      try {
        if (el.closest(".brow-hover-dl-wrap")) return true;
        // Only exclude elements for which GeckoView natively fires onContextMenu (a[href], img)
        // or real form/button controls; do NOT exclude generic [role='button'] wrapper divs!
        if (el.closest("a[href], img, video, audio, input, textarea, select, button, [contenteditable='true']")) {
          return true;
        }
      } catch (e) {}
      return false;
    }

    function cancelBlankLongPress() {
      if (lpTimer) {
        clearTimeout(lpTimer);
        lpTimer = null;
      }
    }

    document.addEventListener("touchstart", (e) => {
      cancelBlankLongPress();
      if (!e.touches || e.touches.length !== 1) return;
      if (isInteractiveOrMediaTarget(e.target)) return;
      // Never trigger blank-space menu when long-pressing over a video player
      if (findVideoAtPoint(e.touches[0].clientX, e.touches[0].clientY, e.target)) return;
      lpStartX = e.touches[0].clientX;
      lpStartY = e.touches[0].clientY;
      lpTimer = setTimeout(() => {
        lpTimer = null;
        try {
          const sel = window.getSelection ? String(window.getSelection()).trim() : "";
          if (sel.length > 0) return;
          browser.runtime.sendMessage({
            type: "blankContextMenu",
            pageUrl: location.href,
            pageTitle: document.title || ""
          });
        } catch (err) {}
      }, 500);
    }, { capture: true, passive: true });

    document.addEventListener("touchmove", (e) => {
      if (!lpTimer || !e.touches || e.touches.length !== 1) {
        cancelBlankLongPress();
        return;
      }
      const dx = Math.abs(e.touches[0].clientX - lpStartX);
      const dy = Math.abs(e.touches[0].clientY - lpStartY);
      if (dx > 18 || dy > 18) {
        cancelBlankLongPress();
      }
    }, { capture: true, passive: true });

    document.addEventListener("touchend", cancelBlankLongPress, { capture: true, passive: true });
    document.addEventListener("touchcancel", cancelBlankLongPress, { capture: true, passive: true });
    window.addEventListener("scroll", cancelBlankLongPress, { capture: true, passive: true });
  }

  function applySeekToVideo(video, targetSec) {
    if (!video || !isFinite(targetSec) || targetSec < 0) return;
    try {
      const doSeek = () => {
        try {
          const dur = video.duration;
          const clamped = (isFinite(dur) && dur > 0) ? Math.min(targetSec, Math.max(0, dur - 0.25)) : targetSec;
          video.currentTime = clamped;
        } catch (e) {}
      };
      if (video.readyState >= 1) {
        doSeek();
      } else {
        video.addEventListener("loadedmetadata", doSeek, { once: true });
      }
    } catch (e) {}
  }

  function stopTrimPreview(clearVideoRef) {
    if (trimPreviewState) {
      const st = trimPreviewState;
      trimPreviewState = null;
      try {
        if (st.intervalId) clearInterval(st.intervalId);
      } catch (e) {}
      try {
        if (st.video) {
          st.video.removeEventListener("timeupdate", st.onEnforce);
          st.video.removeEventListener("ended", st.onEnded);
          if (typeof st.originalMuted === "boolean") st.video.muted = st.originalMuted;
          if (typeof st.originalLoop === "boolean") st.video.loop = st.originalLoop;
          if (typeof st.originalTransform === "string") st.video.style.transform = st.originalTransform;
          if (typeof st.originalTransformOrigin === "string") st.video.style.transformOrigin = st.originalTransformOrigin;
        }
      } catch (e) {}
    }
    if (clearVideoRef) {
      lastPlaylistVideo = null;
    }
  }

  function applyTrimPreview(msg) {
    if (!msg || !msg.active) {
      stopTrimPreview(true);
      return;
    }

    let targetVideo = (lastPlaylistVideo && lastPlaylistVideo.isConnected) ? lastPlaylistVideo : null;
    if (!targetVideo && msg.pageUrl && location.href === msg.pageUrl) {
      const videos = Array.from(document.querySelectorAll("video"));
      targetVideo =
        videos.find((v) => !v.paused && v.readyState >= 1) ||
        videos.find((v) => v.readyState >= 1 || v.currentSrc || v.src) ||
        null;
    }
    if (!targetVideo) return;

    const trimStartMs = Math.max(0, typeof msg.trimStartMs === "number" ? msg.trimStartMs : 0);
    const trimEndMs = Math.max(0, typeof msg.trimEndMs === "number" ? msg.trimEndMs : 0);
    const muteInExport = !!msg.muteInExport;
    const rawRot = typeof msg.rotationDegrees === "number" ? Math.round(msg.rotationDegrees) : 0;
    const rotationDegrees = ((rawRot % 360) + 360) % 360;

    // If switching to a different video element, cleanly teardown the old one first
    if (trimPreviewState && trimPreviewState.video !== targetVideo) {
      stopTrimPreview(false);
    }

    const startSec = trimStartMs / 1000;
    const hasFiniteDuration = typeof targetVideo.duration === "number" && isFinite(targetVideo.duration) && targetVideo.duration > 0;
    const endSec = hasFiniteDuration
      ? Math.max(startSec + 0.25, targetVideo.duration - (trimEndMs / 1000))
      : Infinity;

    if (!trimPreviewState) {
      const originalMuted = !!targetVideo.muted;
      const originalLoop = !!targetVideo.loop;
      const originalTransform = targetVideo.style.transform || "";
      const originalTransformOrigin = targetVideo.style.transformOrigin || "";

      const enforceBounds = () => {
        const st = trimPreviewState;
        if (!st || !st.video || !st.video.isConnected) {
          stopTrimPreview(false);
          return;
        }
        const v = st.video;
        if (v.seeking) return;
        const dur = (typeof v.duration === "number" && isFinite(v.duration) && v.duration > 0) ? v.duration : 0;
        const lo = st.startSec;
        const hi = dur > 0 ? Math.max(lo + 0.25, dur - st.endCutSec) : Infinity;
        const cur = v.currentTime || 0;
        if (cur < lo - 0.05 || (isFinite(hi) && cur >= hi - 0.04)) {
          try {
            v.currentTime = lo;
            if (v.paused || v.ended) {
              v.play().catch(() => {});
            }
          } catch (e) {}
        }
      };

      const onEnded = () => {
        const st = trimPreviewState;
        if (!st || !st.video) return;
        try {
          st.video.currentTime = st.startSec;
          st.video.play().catch(() => {});
        } catch (e) {}
      };

      targetVideo.addEventListener("timeupdate", enforceBounds);
      targetVideo.addEventListener("ended", onEnded);
      const intervalId = setInterval(enforceBounds, 50);

      trimPreviewState = {
        video: targetVideo,
        startSec: startSec,
        endCutSec: trimEndMs / 1000,
        lastStartMs: -1,
        lastEndMs: -1,
        originalMuted: originalMuted,
        originalLoop: originalLoop,
        originalTransform: originalTransform,
        originalTransformOrigin: originalTransformOrigin,
        intervalId: intervalId,
        onEnforce: enforceBounds,
        onEnded: onEnded
      };
    }

    const st = trimPreviewState;
    const prevStartMs = st.lastStartMs;
    const prevEndMs = st.lastEndMs;
    st.startSec = startSec;
    st.endCutSec = trimEndMs / 1000;
    st.lastStartMs = trimStartMs;
    st.lastEndMs = trimEndMs;

    try {
      // Live mute preview mirrors the Sound On / Muted toggle
      targetVideo.muted = muteInExport ? true : st.originalMuted;
      // Ensure continuous repeat while testing trim cuts
      targetVideo.loop = true;
      // Live clockwise rotation preview
      if (rotationDegrees !== 0) {
        targetVideo.style.transformOrigin = "center center";
        let scale = 1;
        if (rotationDegrees === 90 || rotationDegrees === 270) {
          const w = targetVideo.offsetWidth || targetVideo.clientWidth || 0;
          const h = targetVideo.offsetHeight || targetVideo.clientHeight || 0;
          if (w > 0 && h > 0) {
            scale = Math.min(w / h, h / w);
          }
        }
        targetVideo.style.transform = scale !== 1
          ? `rotate(${rotationDegrees}deg) scale(${scale.toFixed(4)})`
          : `rotate(${rotationDegrees}deg)`;
      } else {
        targetVideo.style.transform = st.originalTransform || "";
        targetVideo.style.transformOrigin = st.originalTransformOrigin || "";
      }
    } catch (e) {}

    // Smart seek feedback when the user adjusts start or end handles:
    // - Changing start jumps right to startSec so you see the exact start frame
    // - Changing end jumps to ~1.5s before endSec so you watch the end cut loop back to startSec
    try {
      if (prevStartMs !== -1 && trimStartMs !== prevStartMs) {
        targetVideo.currentTime = startSec;
        if (targetVideo.paused) targetVideo.play().catch(() => {});
      } else if (prevEndMs !== -1 && trimEndMs !== prevEndMs && isFinite(endSec)) {
        const previewLead = Math.max(startSec, endSec - 1.5);
        targetVideo.currentTime = previewLead;
        if (targetVideo.paused) targetVideo.play().catch(() => {});
      } else {
        const cur = targetVideo.currentTime || 0;
        if (cur < startSec - 0.05 || (isFinite(endSec) && cur >= endSec - 0.04)) {
          targetVideo.currentTime = startSec;
        }
        if (targetVideo.paused) targetVideo.play().catch(() => {});
      }
    } catch (e) {}
  }

  // =========================================================================
  // 4. Real-Time Top-Frame URL Sync & Universal Video Fullscreen Detection
  // =========================================================================
  if (window === window.top) {
    let lastReportedHref = "";
    const syncTopUrl = () => {
      try {
        if (document.hidden) return;
        const href = location.href || "";
        if ((href.startsWith("http://") || href.startsWith("https://")) && href !== lastReportedHref) {
          lastReportedHref = href;
          browser.runtime.sendMessage({
            type: "pageUrlChanged",
            url: href,
            title: document.title || ""
          });
        }
      } catch (e) {}
    };
    syncTopUrl();
    window.addEventListener("pageshow", syncTopUrl, true);
    window.addEventListener("popstate", syncTopUrl, true);
    window.addEventListener("hashchange", syncTopUrl, true);
    document.addEventListener("click", () => {
      setTimeout(syncTopUrl, 180);
      setTimeout(syncTopUrl, 700);
    }, true);
    setInterval(syncTopUrl, 600);
  }

  // Only top-frame tracks explicit CSS pseudo-fullscreen fallbacks (e.g. Video.js/JWPlayer/Plyr).
  // Real DOM fullscreen (including inside nested iframes) is handled natively per-tab by GeckoView ContentDelegate.onFullScreen.
  let lastReportedCssFullscreen = false;
  let suppressCssFullscreenUntilCleared = false;

  const detectCssVideoFullscreen = () => {
    if (window !== window.top) return false;
    try {
      const vw = window.innerWidth || document.documentElement.clientWidth || 0;
      const vh = window.innerHeight || document.documentElement.clientHeight || 0;
      if (vw < 200 || vh < 200) return false;
      const knownFsEl = document.querySelector(
        ".vjs-fullscreen, .jw-flag-fullscreen, .plyr--fullscreen-fallback, .fp-fullscreen"
      );
      if (knownFsEl) {
        const r = knownFsEl.getBoundingClientRect();
        if (r.width >= vw * 0.9 && r.height >= vh * 0.85) return true;
      }
    } catch (e) {}
    return false;
  };

  const syncFullscreenState = () => {
    if (window !== window.top) return;
    try {
      const domFs = !!(document.fullscreenElement || document.webkitFullscreenElement);
      const rawCssFs = domFs ? false : detectCssVideoFullscreen();
      if (!rawCssFs) {
        suppressCssFullscreenUntilCleared = false;
      }
      const nextCssFs = !domFs && rawCssFs && !suppressCssFullscreenUntilCleared;
      if (nextCssFs !== lastReportedCssFullscreen) {
        lastReportedCssFullscreen = nextCssFs;
        browser.runtime.sendMessage({
          type: "pageFullscreenChange",
          fullScreen: nextCssFs,
          pageUrl: location.href || ""
        });
      }
    } catch (e) {}
  };

  if (window === window.top) {
    document.addEventListener("fullscreenchange", () => {
      const domFs = !!(document.fullscreenElement || document.webkitFullscreenElement);
      if (!domFs) {
        suppressCssFullscreenUntilCleared = true;
        if (lastReportedCssFullscreen) {
          lastReportedCssFullscreen = false;
        }
        try {
          browser.runtime.sendMessage({
            type: "pageFullscreenChange",
            fullScreen: false,
            pageUrl: location.href || ""
          });
        } catch (e) {}
      }
    }, true);
    document.addEventListener("webkitfullscreenchange", () => {
      const domFs = !!(document.fullscreenElement || document.webkitFullscreenElement);
      if (!domFs) {
        suppressCssFullscreenUntilCleared = true;
        if (lastReportedCssFullscreen) {
          lastReportedCssFullscreen = false;
        }
        try {
          browser.runtime.sendMessage({
            type: "pageFullscreenChange",
            fullScreen: false,
            pageUrl: location.href || ""
          });
        } catch (e) {}
      }
    }, true);
    setInterval(syncFullscreenState, 650);
  }
  window.addEventListener("pagehide", () => {
    stopTrimPreview(true);
    if (window === window.top && lastReportedCssFullscreen) {
      lastReportedCssFullscreen = false;
      try {
        browser.runtime.sendMessage({
          type: "pageFullscreenChange",
          fullScreen: false,
          pageUrl: location.href || ""
        });
      } catch (e) {}
    }
  });

  // Connect every frame to background.js so pauseAllMedia, seekVideoPosition, trimPreviewUpdate & exitPageFullscreen reach nested iframes too;
  // only top frame responds to debugSite requests.
  try {
    const cPort = browser.runtime.connect({ name: "browContent" });
    cPort.onMessage.addListener((msg) => {
      if (!msg) return;
      if (msg.type === "contentConfig") {
        if (typeof msg.disableInfiniteScroll === "boolean") {
          setPageInfiniteScrollFlag(msg.disableInfiniteScroll);
        }
      } else if (msg.type === "pauseAllMedia") {
        const shouldMute = msg.mute !== false;
        try {
          document.querySelectorAll("video, audio").forEach((m) => {
            try {
              m.pause();
              if (shouldMute && !m.muted) {
                m.dataset.browAutoMuted = "1";
                m.muted = true;
              }
            } catch (e) {}
          });
        } catch (e) {}
      } else if (msg.type === "unmuteAutoMutedMedia") {
        try {
          document.querySelectorAll("video, audio").forEach((m) => {
            try {
              if (m.dataset && m.dataset.browAutoMuted === "1") {
                m.muted = false;
                delete m.dataset.browAutoMuted;
              }
            } catch (e) {}
          });
        } catch (e) {}
      } else if (msg.type === "seekVideoPosition") {
        const posMs = typeof msg.positionMs === "number" ? msg.positionMs : -1;
        if (posMs < 0) return;
        const targetSec = posMs / 1000;
        let targetVideo = (lastPopupVideo && lastPopupVideo.isConnected) ? lastPopupVideo : null;
        if (!targetVideo) {
          const videos = Array.from(document.querySelectorAll("video"));
          if (msg.videoUrl) {
            targetVideo = videos.find((v) => {
              const s = resolveDirectVideoSrc(v);
              return s && s === msg.videoUrl;
            }) || null;
          }
          if (!targetVideo && msg.pageUrl && location.href === msg.pageUrl) {
            targetVideo = videos.find((v) => v.readyState >= 1 || v.currentSrc || v.src) || videos[0] || null;
          }
        }
        if (targetVideo) {
          applySeekToVideo(targetVideo, targetSec);
        }
      } else if (msg.type === "trimPreviewUpdate") {
        applyTrimPreview(msg);
      } else if (msg.type === "exitPageFullscreen") {
        try {
          if (document.fullscreenElement && document.exitFullscreen) {
            document.exitFullscreen().catch(() => {});
          } else if (document.webkitFullscreenElement && document.webkitExitFullscreen) {
            document.webkitExitFullscreen();
          }
        } catch (e) {}
        lastReportedCssFullscreen = false;
        suppressCssFullscreenUntilCleared = true;
      } else if (msg.type === "clearSessionCache") {
        try {
          if (window.sessionStorage) window.sessionStorage.clear();
        } catch (e) {}
      } else if (msg.type === "debugSite") {
        if (window === window.top || (window.innerWidth >= 40 && window.innerHeight >= 30)) {
          const report = buildAnonymizedDebugReport();
          cPort.postMessage({
            type: "debugSiteResult",
            debugReqId: msg.debugReqId || "",
            report: report
          });
        }
      }
    });
  } catch (e) {}
})();
