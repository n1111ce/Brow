// Brow Core WebExtension: Ad Blocker + Video/HLS Sniffer + VPN Kill Switch

let port = null;
let adBlockEnabled = true;
let killSwitchActive = false;
let vpnConnected = true;
let disableInfiniteScroll = true;
let blockedCount = 0;
let customBlockedDomains = [];

// Track captured request headers and response Content-Types for media downloads & popup player
const recentHeaders = new Map();
const recentContentTypes = new Map();
const seenMedia = new Set();
const frameLatestMedia = new Map(); // "${tabId}:${frameId}" -> mediaObj
const tabLatestMedia = new Map();   // tabId -> mediaObj

function broadcastContentConfig() {
  contentPorts.forEach((p) => {
    try {
      p.postMessage({ type: "contentConfig", disableInfiniteScroll: disableInfiniteScroll });
    } catch (e) {}
  });
}

function connectNative() {
  try {
    port = browser.runtime.connectNative("browCore");
    port.onMessage.addListener((msg) => {
      if (!msg) return;
      if (msg.type === "config") {
        if (typeof msg.adBlockEnabled === "boolean") adBlockEnabled = msg.adBlockEnabled;
        if (typeof msg.killSwitchActive === "boolean") killSwitchActive = msg.killSwitchActive;
        if (typeof msg.vpnConnected === "boolean") vpnConnected = msg.vpnConnected;
        if (typeof msg.disableInfiniteScroll === "boolean") {
          disableInfiniteScroll = msg.disableInfiniteScroll;
          broadcastContentConfig();
        }
        if (Array.isArray(msg.customBlockedDomains)) {
          customBlockedDomains = msg.customBlockedDomains.map((d) => String(d).toLowerCase());
        }
      } else if (msg.type === "resetMedia") {
        seenMedia.clear();
        frameLatestMedia.clear();
        tabLatestMedia.clear();
      } else if (msg.type === "debugSite") {
        if (activeContentPort) {
          try {
            activeContentPort.postMessage({ type: "debugSite" });
          } catch (e) {
            postToNative({ type: "debugSiteResult", report: "No active web page open to debug." });
          }
        } else {
          postToNative({ type: "debugSiteResult", report: "No active web page open to debug." });
        }
      } else if (msg.type === "pauseAllMedia") {
        const shouldMute = msg.mute !== false;
        contentPorts.forEach((p) => {
          try {
            p.postMessage({ type: "pauseAllMedia", mute: shouldMute });
          } catch (e) {}
        });
      } else if (msg.type === "unmuteAutoMutedMedia") {
        contentPorts.forEach((p) => {
          try {
            p.postMessage({ type: "unmuteAutoMutedMedia" });
          } catch (e) {}
        });
      } else if (msg.type === "browserFetch" && msg.reqId && msg.url) {
        handleBrowserFetch(msg.reqId, msg.url, msg.referer || "", !!msg.asBase64, msg.range || "");
      }
    });
    port.onDisconnect.addListener(() => {
      port = null;
      setTimeout(connectNative, 1500);
    });
    postToNative({ type: "ready" });
  } catch (e) {
    setTimeout(connectNative, 2000);
  }
}

function arrayBufferToBase64(buffer) {
  const bytes = new Uint8Array(buffer);
  const chunkSize = 0x8000;
  const chunks = [];
  for (let i = 0; i < bytes.length; i += chunkSize) {
    chunks.push(String.fromCharCode.apply(null, bytes.subarray(i, i + chunkSize)));
  }
  return btoa(chunks.join(""));
}

async function handleBrowserFetch(reqId, url, referer, asBase64, rangeHeader) {
  try {
    const opts = {
      method: "GET",
      credentials: "include",
      cache: "no-store"
    };
    if (referer && (referer.startsWith("http://") || referer.startsWith("https://"))) {
      opts.referrer = referer;
    }
    if (rangeHeader) {
      opts.headers = { Range: rangeHeader };
    }
    const resp = await fetch(url, opts);
    if (!resp.ok) {
      postToNative({
        type: "browserFetchResult",
        reqId: reqId,
        ok: false,
        status: resp.status,
        error: "HTTP " + resp.status
      });
      return;
    }
    if (asBase64) {
      const buf = await resp.arrayBuffer();
      postToNative({
        type: "browserFetchResult",
        reqId: reqId,
        ok: true,
        status: resp.status,
        data: arrayBufferToBase64(buf)
      });
    } else {
      const text = await resp.text();
      postToNative({
        type: "browserFetchResult",
        reqId: reqId,
        ok: true,
        status: resp.status,
        data: text
      });
    }
  } catch (e) {
    postToNative({
      type: "browserFetchResult",
      reqId: reqId,
      ok: false,
      status: 0,
      error: (e && e.message) ? e.message : "Browser fetch failed"
    });
  }
}

function postToNative(payload) {
  if (!port) return;
  try {
    port.postMessage(payload);
  } catch (e) {
    // Port disconnected; will reconnect
  }
}

connectNative();

// Curated ad, tracker, and popunder domains
const AD_DOMAINS = [
  "doubleclick.net",
  "googlesyndication.com",
  "googleadservices.com",
  "googletagservices.com",
  "googletagmanager.com",
  "google-analytics.com",
  "adservice.google.com",
  "ads.youtube.com",
  "pagead2.googlesyndication.com",
  "tpc.googlesyndication.com",
  "taboola.com",
  "outbrain.com",
  "criteo.com",
  "criteo.net",
  "pubmatic.com",
  "rubiconproject.com",
  "openx.net",
  "adnxs.com",
  "adsrvr.org",
  "casalemedia.com",
  "indexww.com",
  "amazon-adsystem.com",
  "advertising.com",
  "adroll.com",
  "scorecardresearch.com",
  "quantserve.com",
  "moatads.com",
  "doubleverify.com",
  "adsafeprotected.com",
  "popads.net",
  "popcash.net",
  "propellerads.com",
  "propellerclick.com",
  "exoclick.com",
  "exosrv.com",
  "juicyads.com",
  "trafficjunky.net",
  "trafficfactory.biz",
  "adsterra.com",
  "highperformanceformat.com",
  "profitablegatetocontent.com",
  "mgid.com",
  "revcontent.com",
  "zedo.com",
  "bidswitch.net",
  "smartadserver.com",
  "yieldmo.com",
  "sharethrough.com",
  "triplelift.com",
  "33across.com",
  "gumgum.com",
  "teads.tv",
  "spotxchange.com",
  "springserve.com",
  "imasdk.googleapis.com",
  "connect.facebook.net",
  "pixel.facebook.com",
  "analytics.tiktok.com",
  "ads.twitter.com",
  "ads-api.twitter.com",
  "bat.bing.com",
  "hotjar.com",
  "fullstory.com",
  "mixpanel.com",
  "segment.io",
  "amplitude.com",
  "branch.io",
  "appsflyer.com",
  "adjust.com",
  "onesignal.com",
  "pushwoosh.com",
  "adcolony.com",
  "applovin.com",
  "unityads.unity3d.com",
  "vungle.com",
  "inmobi.com",
  "chartboost.com",
  "mopub.com",
  "flurry.com",
  "tapjoy.com",
  "smaato.net",
  "startappservice.com"
];

const AD_URL_PATTERNS = [
  /\/pagead\//i,
  /\/adserver\//i,
  /\/ads\/(banner|popup|popunder|vast|vpaid)/i,
  /\/popunder\./i,
  /\/vast\.xml/i,
  /doubleclick\.net\/gampad/i,
  /\/prebid\./i,
  /\/adsbygoogle\.js/i,
  /\/gpt\.js/i
];

function isAdRequest(urlStr, resourceType) {
  try {
    const u = new URL(urlStr);
    const host = u.hostname.toLowerCase();

    // User-trained ad domains: block ALL requests including main_frame redirects & popups
    for (let i = 0; i < customBlockedDomains.length; i++) {
      const d = customBlockedDomains[i];
      if (host === d || host.endsWith("." + d)) {
        return true;
      }
    }

    if (!adBlockEnabled) return false;
    if (resourceType === "main_frame" || resourceType === "stylesheet" || resourceType === "font") {
      return false;
    }
    for (let i = 0; i < AD_DOMAINS.length; i++) {
      const d = AD_DOMAINS[i];
      if (host === d || host.endsWith("." + d)) {
        return true;
      }
    }
    for (let i = 0; i < AD_URL_PATTERNS.length; i++) {
      if (AD_URL_PATTERNS[i].test(urlStr)) {
        return true;
      }
    }
  } catch (e) {
    return false;
  }
  return false;
}

function classifyMediaUrl(urlStr, contentType) {
  const lowerUrl = (urlStr || "").toLowerCase();
  const lowerCt = (contentType || "").toLowerCase();

  // Ignore small segments or images
  if (lowerUrl.includes(".ts?") || lowerUrl.endsWith(".ts") || lowerUrl.endsWith(".m4s")) {
    return null;
  }

  if (
    lowerCt.includes("mpegurl") ||
    lowerCt.includes("x-mpegurl") ||
    /\.m3u8(\?|$|#)/i.test(lowerUrl) ||
    lowerUrl.includes("/hls/") && lowerUrl.includes("playlist")
  ) {
    return "HLS";
  }

  if (
    lowerCt.includes("dash+xml") ||
    /\.mpd(\?|$|#)/i.test(lowerUrl)
  ) {
    return "DASH";
  }

  if (
    lowerCt.startsWith("video/") ||
    /\.(mp4|webm|mkv|mov|m4v)(\?|$|#)/i.test(lowerUrl)
  ) {
    return "VIDEO";
  }

  return null;
}

const tabThumbnails = new Map(); // tabId -> thumbnailUrl

function isAudioOnlyPlaylist(urlStr) {
  return /(\/audio[\/_\-.]|[_\-.]audio[_\-.]|audio\.m3u8|\/a\d+\.m3u8)/i.test(urlStr || "");
}

function isLikelyMasterPlaylist(urlStr) {
  return /(master|manifest|playlist|main|index_master)\.m3u8/i.test(urlStr || "");
}

function isLikelyChildVariantPlaylist(urlStr) {
  return /(chunklist|media_|video_|prog_index|_(2160|1440|1080|720|540|480|360|240)p?\.m3u8|\/(2160|1440|1080|720|540|480|360|240)p?\/)/i.test(urlStr || "");
}

function sameMediaOriginAndDir(urlA, urlB) {
  try {
    const a = new URL(urlA);
    const b = new URL(urlB);
    if (a.hostname !== b.hostname) return false;
    const dirA = a.pathname.substring(0, a.pathname.lastIndexOf("/") + 1);
    const dirB = b.pathname.substring(0, b.pathname.lastIndexOf("/") + 1);
    return dirA === dirB || b.pathname.startsWith(dirA) || a.pathname.startsWith(dirB);
  } catch (e) {
    return false;
  }
}

function shouldReplaceStoredMedia(prev, next) {
  if (!prev) return true;
  // Never replace a playable video/HLS stream with an audio-only sub-playlist
  if (isAudioOnlyPlaylist(next.url)) return false;

  if (prev.kind === "HLS" && next.kind === "HLS" && sameMediaOriginAndDir(prev.url, next.url)) {
    const prevMaster = isLikelyMasterPlaylist(prev.url);
    const nextMaster = isLikelyMasterPlaylist(next.url);
    if (nextMaster && !prevMaster) return true;
    if (prevMaster && !nextMaster) return false;
    // In HLS (RFC 8216), the master playlist is always fetched FIRST and child video-only
    // variant playlists are fetched right after. Keep the first playlist for this same stream!
    if (isLikelyChildVariantPlaylist(next.url)) return false;
    if (next.detectedAt - prev.detectedAt < 15000) return false;
  }
  return true;
}

function reportMedia(urlStr, kind, contentType, sizeBytes, pageUrl, forceUpdateHeaders = false, qualityLabel = "", thumbnailUrl = "", tabId = -1, frameId = 0) {
  if (!urlStr || !urlStr.startsWith("http")) return;
  const hdrs = recentHeaders.get(urlStr) || {};
  const resolvedPageUrl = pageUrl || hdrs.Referer || hdrs.referer || "";
  const matchedThumb = thumbnailUrl || (tabId >= 0 ? tabThumbnails.get(tabId) : "") || "";
  const mediaRecord = {
    url: urlStr,
    kind: kind,
    contentType: contentType || "",
    sizeBytes: sizeBytes || -1,
    pageUrl: resolvedPageUrl,
    headers: hdrs,
    qualityLabel: qualityLabel || "",
    thumbnailUrl: matchedThumb,
    detectedAt: Date.now()
  };
  if (tabId >= 0 && !isAudioOnlyPlaylist(urlStr)) {
    const frameKey = `${tabId}:${frameId}`;
    if (shouldReplaceStoredMedia(frameLatestMedia.get(frameKey), mediaRecord)) {
      frameLatestMedia.set(frameKey, mediaRecord);
    }
    if (shouldReplaceStoredMedia(tabLatestMedia.get(tabId), mediaRecord)) {
      tabLatestMedia.set(tabId, mediaRecord);
    }
  }

  const alreadySeen = seenMedia.has(urlStr);
  if (alreadySeen && !forceUpdateHeaders) return;
  seenMedia.add(urlStr);
  if (seenMedia.size > 200) {
    const first = seenMedia.values().next().value;
    seenMedia.delete(first);
  }
  postToNative({
    type: "mediaDetected",
    url: urlStr,
    kind: kind,
    contentType: contentType || "",
    sizeBytes: sizeBytes || -1,
    pageUrl: resolvedPageUrl,
    headers: hdrs,
    qualityLabel: qualityLabel || "",
    thumbnailUrl: matchedThumb
  });
}

// 1. Ad Blocker + Top-Level Reset (Kill Switch is enforced natively in Kotlin)
browser.webRequest.onBeforeRequest.addListener(
  (details) => {
    const url = details.url || "";
    if (!url.startsWith("http://") && !url.startsWith("https://")) {
      return {};
    }

    // Built-in Ad Blocker
    if (isAdRequest(url, details.type)) {
      blockedCount++;
      postToNative({ type: "adBlocked", count: blockedCount, url: url });
      return { cancel: true };
    }

    // Reset per-page media cache on top-level navigation
    if (details.type === "main_frame") {
      seenMedia.clear();
      if (typeof details.tabId === "number" && details.tabId >= 0) {
        tabThumbnails.delete(details.tabId);
        tabLatestMedia.delete(details.tabId);
        for (const k of Array.from(frameLatestMedia.keys())) {
          if (k.startsWith(details.tabId + ":")) frameLatestMedia.delete(k);
        }
      }
    }

    return {};
  },
  { urls: ["<all_urls>"] },
  ["blocking"]
);

// 2. Capture exact browser request headers (Referer, Cookie, User-Agent, Origin, Authorization)
//    and report HLS/DASH right here so headers are guaranteed populated (prevents HTTP 403!)
browser.webRequest.onBeforeSendHeaders.addListener(
  (details) => {
    const url = details.url || "";
    const kind = classifyMediaUrl(url, "");
    if (kind || details.type === "media" || details.type === "xmlhttprequest" || details.type === "other") {
      const captured = {};
      for (const h of details.requestHeaders || []) {
        const name = h.name.toLowerCase();
        if (
          name === "referer" ||
          name === "user-agent" ||
          name === "cookie" ||
          name === "origin" ||
          name === "authorization" ||
          name === "accept"
        ) {
          captured[h.name] = h.value;
        }
      }
      if (Object.keys(captured).length > 0) {
        recentHeaders.set(url, captured);
        if (recentHeaders.size > 300) {
          const firstKey = recentHeaders.keys().next().value;
          recentHeaders.delete(firstKey);
        }
      }
      if (kind === "HLS" || kind === "DASH") {
        reportMedia(
          url,
          kind,
          "",
          -1,
          details.documentUrl || details.originUrl || "",
          true,
          "",
          "",
          typeof details.tabId === "number" ? details.tabId : -1,
          typeof details.frameId === "number" ? details.frameId : 0
        );
      }
    }
    return {};
  },
  { urls: ["<all_urls>"] },
  ["requestHeaders"]
);

// 3. Detect media from HTTP response headers (Content-Type & Content-Length)
browser.webRequest.onHeadersReceived.addListener(
  (details) => {
    const url = details.url || "";
    let contentType = "";
    let contentLength = -1;
    for (const h of details.responseHeaders || []) {
      const name = h.name.toLowerCase();
      if (name === "content-type") contentType = h.value || "";
      if (name === "content-length") contentLength = parseInt(h.value || "-1", 10);
    }
    if (contentType) {
      recentContentTypes.set(url, contentType);
      if (recentContentTypes.size > 300) {
        const firstKey = recentContentTypes.keys().next().value;
        recentContentTypes.delete(firstKey);
      }
    }
    const kind = classifyMediaUrl(url, contentType);
    if (kind) {
      // Ignore tiny video beacons (< 40 KB) unless HLS/DASH
      if (kind === "VIDEO" && contentLength > 0 && contentLength < 40000) {
        return {};
      }
      reportMedia(
        url,
        kind,
        contentType,
        contentLength,
        details.documentUrl || details.originUrl || "",
        true,
        "",
        "",
        typeof details.tabId === "number" ? details.tabId : -1,
        typeof details.frameId === "number" ? details.frameId : 0
      );
    }
    return {};
  },
  { urls: ["<all_urls>"] },
  ["responseHeaders"]
);

let activeContentPort = null;
const contentPorts = new Set();

browser.runtime.onConnect.addListener((cPort) => {
  if (cPort.name === "browContent") {
    contentPorts.add(cPort);
    if (!cPort.sender || cPort.sender.frameId === 0) {
      activeContentPort = cPort;
    }
    try {
      cPort.postMessage({ type: "contentConfig", disableInfiniteScroll: disableInfiniteScroll });
    } catch (e) {}
    cPort.onMessage.addListener((msg) => {
      if (msg && msg.type === "debugSiteResult" && msg.report) {
        postToNative({ type: "debugSiteResult", report: msg.report });
      }
    });
    cPort.onDisconnect.addListener(() => {
      contentPorts.delete(cPort);
      if (activeContentPort === cPort) activeContentPort = null;
    });
  }
});

// 4. Listen for <video>, player quality sources, page thumbnails, and floating direct downloads from content.js
browser.runtime.onMessage.addListener((msg, sender) => {
  if (!msg) return;
  const senderUrl = (sender && sender.url) || "";
  const tabId = (sender && sender.tab && typeof sender.tab.id === "number") ? sender.tab.id : -1;
  const frameId = (sender && typeof sender.frameId === "number") ? sender.frameId : 0;
  const isTopFrame = !sender || frameId === 0;

  if (msg.type === "pageThumbnail" && msg.url && tabId >= 0) {
    // Always accept the newest valid thumbnail so stale/failed placeholders are replaced immediately
    if (isTopFrame || tabThumbnails.get(tabId) !== msg.url) {
      tabThumbnails.set(tabId, msg.url);
      postToNative({ type: "pageThumbnail", url: msg.url, pageUrl: senderUrl });
    }
  } else if (msg.type === "domVideo" && msg.url) {
    if (msg.thumbnailUrl && tabId >= 0 && (isTopFrame || !tabThumbnails.has(tabId))) {
      tabThumbnails.set(tabId, msg.thumbnailUrl);
    }
    const kind = classifyMediaUrl(msg.url, recentContentTypes.get(msg.url) || "") || "VIDEO";
    reportMedia(
      msg.url,
      kind,
      recentContentTypes.get(msg.url) || "",
      -1,
      senderUrl,
      true,
      msg.qualityLabel || "",
      msg.thumbnailUrl || (tabId >= 0 ? tabThumbnails.get(tabId) : "") || "",
      tabId,
      frameId
    );
  } else if (msg.type === "directVideoDownload") {
    const directUrl = (msg.url && (msg.url.startsWith("http://") || msg.url.startsWith("https://"))) ? msg.url : "";
    const resolvedThumb = msg.poster || (tabId >= 0 ? tabThumbnails.get(tabId) : "") || "";
    if (directUrl) {
      const ct = recentContentTypes.get(directUrl) || "";
      const kind = classifyMediaUrl(directUrl, ct) || "VIDEO";
      const hdrs = recentHeaders.get(directUrl) || {};
      postToNative({
        type: "directDownloadRequest",
        url: directUrl,
        kind: kind,
        contentType: ct,
        sizeBytes: -1,
        pageUrl: msg.pageUrl || senderUrl || hdrs.Referer || "",
        headers: hdrs,
        qualityLabel: msg.qualityLabel || "",
        thumbnailUrl: resolvedThumb,
        title: msg.title || ""
      });
    } else {
      // Blob/MSE player: resolve the exact stream captured in this frame (or tab fallback)
      const matched =
        (tabId >= 0 ? frameLatestMedia.get(`${tabId}:${frameId}`) : null) ||
        (tabId >= 0 ? tabLatestMedia.get(tabId) : null);
      if (matched && matched.url) {
        postToNative({
          type: "directDownloadRequest",
          url: matched.url,
          kind: matched.kind || "HLS",
          contentType: matched.contentType || "",
          sizeBytes: matched.sizeBytes || -1,
          pageUrl: matched.pageUrl || msg.pageUrl || senderUrl || "",
          headers: matched.headers || {},
          qualityLabel: matched.qualityLabel || "",
          thumbnailUrl: resolvedThumb || matched.thumbnailUrl || "",
          title: msg.title || ""
        });
      } else {
        postToNative({
          type: "directDownloadNotFound",
          title: msg.title || ""
        });
      }
    }
  } else if (msg.type === "popupVideoRequest") {
    const directUrl = (msg.url && (msg.url.startsWith("http://") || msg.url.startsWith("https://"))) ? msg.url : "";
    const startMs = typeof msg.startPositionMs === "number" ? msg.startPositionMs : 0;
    if (directUrl) {
      const ct = recentContentTypes.get(directUrl) || "";
      const kind = classifyMediaUrl(directUrl, ct) || "VIDEO";
      const hdrs = recentHeaders.get(directUrl) || {};
      postToNative({
        type: "popupVideoPlayer",
        url: directUrl,
        kind: kind,
        pageUrl: msg.pageUrl || senderUrl || hdrs.Referer || "",
        headers: hdrs,
        title: msg.title || "Video",
        startPositionMs: startMs
      });
    } else {
      const matched =
        (tabId >= 0 ? frameLatestMedia.get(`${tabId}:${frameId}`) : null) ||
        (tabId >= 0 ? tabLatestMedia.get(tabId) : null);
      if (matched && matched.url) {
        postToNative({
          type: "popupVideoPlayer",
          url: matched.url,
          kind: matched.kind || "HLS",
          pageUrl: matched.pageUrl || msg.pageUrl || senderUrl || "",
          headers: matched.headers || {},
          title: msg.title || "Video",
          startPositionMs: startMs
        });
      } else {
        postToNative({
          type: "popupVideoNotFound",
          title: msg.title || "Video"
        });
      }
    }
  } else if (msg.type === "pageVideoPlaying") {
    postToNative({ type: "pageVideoPlaying" });
  }
});
