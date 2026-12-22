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

  function getPageThumbnail() {
    const v = document.querySelector("video[poster]");
    if (v && v.getAttribute("poster")) {
      try {
        return new URL(v.getAttribute("poster"), location.href).href;
      } catch (e) {}
    }
    const og =
      document.querySelector('meta[property="og:image"]')?.getAttribute("content") ||
      document.querySelector('meta[name="twitter:image"]')?.getAttribute("content");
    if (og) {
      try {
        return new URL(og, location.href).href;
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

  function reportVideo(url, qualityLabel) {
    if (!url || typeof url !== "string") return;
    let absUrl = url.trim();
    if (absUrl.startsWith("//")) absUrl = location.protocol + absUrl;
    if (!absUrl.startsWith("http://") && !absUrl.startsWith("https://")) return;
    if (!/\.(mp4|webm|mkv|mov|m4v|m3u8|mpd)(\?|$|#)/i.test(absUrl) && !absUrl.includes("/hls/")) {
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
      if (s.startsWith("javascript:")) return "[JS_URI]";
      if (s.startsWith("#")) return "[ANCHOR]";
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

    // 1. Viewport, Stylesheets, and Horizontal Overflow Telemetry
    const vw = window.innerWidth;
    const vh = window.innerHeight;
    const docSw = document.documentElement.scrollWidth;
    const docCw = document.documentElement.clientWidth;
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

    // 2. Structural Anonymized DOM Snapshot (max depth & node cap for readability)
    let nodeBudget = 450;
    const SKIP_TAGS = new Set(["SCRIPT", "NOSCRIPT", "SVG", "PATH", "STYLE"]);

    function serializeNode(node, depth) {
      if (nodeBudget <= 0 || depth > 14) return "";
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
          if (rect.height > vh * 0.5 && depth > 1) hints.push(`h:${Math.round(rect.height)}px`);
          if (hints.length > 0) attrs.push(`layout="${hints.join(";")}"`);
        }
      } catch (e) {}

      const indent = "  ".repeat(depth);
      const openTag = `<${tag.toLowerCase()}${attrs.length ? " " + attrs.join(" ") : ""}>`;
      const children = [];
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
      "=== BROW SANITIZED SITE DEBUG SNAPSHOT ===",
      `Viewport: ${vw}x${vh} | DPR: ${window.devicePixelRatio} | scrollWidth: ${docSw} | clientWidth: ${docCw}`,
      `Viewport Meta: ${viewportMeta}`,
      `Stylesheets: <link> count=${linkStylesheets}, document.styleSheets=${totalSheets}, accessible=${accessibleSheets} (${totalRules} rules), crossOrigin=${blockedOrCrossOriginSheets}`,
      `Media Elements: video=${document.querySelectorAll("video").length}, source=${document.querySelectorAll("source").length}, iframe=${document.querySelectorAll("iframe").length}`,
      "",
      "--- Overflowing Elements (> viewport width) ---",
      ...(overflowElements.length ? overflowElements : ["None"]),
      "",
      "--- Anonymized DOM Structure ---",
      serializeNode(document.body || document.documentElement, 0)
    ];

    return lines.join("\n");
  }

  // Connect every frame to background.js so pauseAllMedia stops video/audio in nested iframes too;
  // only top frame responds to debugSite requests.
  try {
    const cPort = browser.runtime.connect({ name: "browContent" });
    cPort.onMessage.addListener((msg) => {
      if (!msg) return;
      if (msg.type === "pauseAllMedia") {
        try {
          document.querySelectorAll("video, audio").forEach((m) => {
            try {
              m.pause();
              m.muted = true;
            } catch (e) {}
          });
        } catch (e) {}
      } else if (msg.type === "debugSite" && window === window.top) {
        const report = buildAnonymizedDebugReport();
        cPort.postMessage({ type: "debugSiteResult", report: report });
      }
    });
  } catch (e) {}
})();
