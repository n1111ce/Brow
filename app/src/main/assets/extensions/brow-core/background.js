// Brow Core WebExtension: Ad Blocker + Video/HLS Sniffer + VPN Kill Switch

let port = null;
let adBlockEnabled = true;
let killSwitchActive = false;
let vpnConnected = true;
let disableInfiniteScroll = true;
let chromeCompatMode = false;
let desktopMode = false;
let chromeDomains = [];
let desktopDomains = [];
let blockedCount = 0;
let customBlockedDomains = [];

const CHROME_MOBILE_UA =
  "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36";
const CHROME_DESKTOP_UA =
  "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36";
const CHROME_SEC_CH_UA = '"Chromium";v="134", "Not:A-Brand";v="24", "Google Chrome";v="134"';

// Track captured request headers and response Content-Types for media downloads & popup player
const recentHeaders = new Map();
const recentOriginHeaders = new Map(); // origin -> latest captured media/XHR request headers
const pendingBrowserFetches = new Map(); // fetchToken -> { headers, referer }
const recentContentTypes = new Map();
const seenMedia = new Set();
const frameLatestMedia = new Map(); // "${tabId}:${frameId}" -> mediaObj
const tabLatestMedia = new Map();   // tabId -> mediaObj
const tabRecentMedia = new Map();   // tabId -> Array<mediaObj> (newest first)
const tabRecentAudio = new Map();   // tabId -> Array<audioObj> (newest first)
const tabTopUrls = new Map();       // tabId -> top-level main_frame URL
const globalRecentMedia = [];       // Fallback for Service Worker requests (tabId === -1)
const globalRecentAudio = [];       // Fallback audio tracks for Service Worker / cross-tab requests

function normalizeDomainHost(rawHost) {
  return String(rawHost || "")
    .trim()
    .toLowerCase()
    .replace(/^(www\.|m\.|mobile\.)/, "");
}

function extractNormalizedHost(urlStr) {
  if (!urlStr || typeof urlStr !== "string") return "";
  try {
    return normalizeDomainHost(new URL(urlStr).hostname);
  } catch (e) {
    return "";
  }
}

function extractUrlOrigin(urlStr) {
  if (!urlStr || typeof urlStr !== "string") return "";
  try {
    const o = new URL(urlStr).origin;
    return o && o !== "null" ? o : "";
  } catch (e) {
    return "";
  }
}

function hostMatchesList(host, list) {
  if (!host || !Array.isArray(list) || list.length === 0) return false;
  for (let i = 0; i < list.length; i++) {
    const d = list[i];
    if (host === d || host.endsWith("." + d)) return true;
  }
  return false;
}

function isChromeExcludedUrl(urlStr) {
  if (!urlStr) return true;
  if (urlStr.includes("/cdn-cgi/challenge-platform/")) return true;
  const host = extractNormalizedHost(urlStr);
  if (!host) return true;
  return (
    host === "mozilla.org" ||
    host.endsWith(".mozilla.org") ||
    host === "mozilla.net" ||
    host.endsWith(".mozilla.net") ||
    host === "firefox.com" ||
    host.endsWith(".firefox.com") ||
    host === "accounts.google.com" ||
    host.endsWith(".accounts.google.com") ||
    host === "challenges.cloudflare.com" ||
    host.endsWith(".challenges.cloudflare.com")
  );
}

function resolveTopAncestorUrl(details) {
  if (!details) return "";
  if (details.type === "main_frame" && details.url) return details.url;
  if (Array.isArray(details.frameAncestors) && details.frameAncestors.length > 0) {
    const topAnc = details.frameAncestors[details.frameAncestors.length - 1];
    if (topAnc && topAnc.url) return topAnc.url;
  }
  const tabId = typeof details.tabId === "number" ? details.tabId : -1;
  if (tabId >= 0 && tabTopUrls.has(tabId)) {
    return tabTopUrls.get(tabId) || "";
  }
  return details.documentUrl || details.originUrl || details.url || "";
}

function resolveChromeHeaderProfile(details) {
  const reqUrl = (details && details.url) || "";
  if (isChromeExcludedUrl(reqUrl)) return null;

  const topUrl = resolveTopAncestorUrl(details);
  if (isChromeExcludedUrl(topUrl)) return null;

  const topHost = extractNormalizedHost(topUrl);
  const docHost = extractNormalizedHost((details && details.documentUrl) || "");
  const reqHost = extractNormalizedHost(reqUrl);
  const explicitMatch =
    hostMatchesList(topHost, chromeDomains) ||
    hostMatchesList(docHost, chromeDomains) ||
    hostMatchesList(reqHost, chromeDomains);

  if (!explicitMatch) {
    if (!chromeCompatMode) return null;
    if (
      topHost === "google.com" ||
      topHost.endsWith(".google.com") ||
      topHost === "youtube.com" ||
      topHost.endsWith(".youtube.com")
    ) {
      return null;
    }
  }

  const useDesktop = desktopMode || hostMatchesList(topHost, desktopDomains) || hostMatchesList(docHost, desktopDomains);
  return {
    userAgent: useDesktop ? CHROME_DESKTOP_UA : CHROME_MOBILE_UA,
    secChUa: CHROME_SEC_CH_UA,
    secChUaMobile: useDesktop ? "?0" : "?1",
    secChUaPlatform: useDesktop ? '"Linux"' : '"Android"',
    useDesktop: useDesktop
  };
}

const acceptChOrigins = new Set();
let registeredChromeScript = null;
let chromeScriptSyncSeq = 0;

async function syncDynamicChromeContentScript() {
  if (!browser.contentScripts || typeof browser.contentScripts.register !== "function") return;
  const seq = ++chromeScriptSyncSeq;
  const cfgPayload = {
    chromeCompatMode: !!chromeCompatMode,
    desktopMode: !!desktopMode,
    chromeDomains: chromeDomains.slice(),
    desktopDomains: desktopDomains.slice()
  };
  const code =
    "(function(){try{var c=" +
    JSON.stringify(cfgPayload) +
    ";window.__browChromeCfg=c;if(typeof window.__browApplyChromeCfg==='function'){window.__browApplyChromeCfg(c);}}catch(e){}})();";
  try {
    const nextReg = await browser.contentScripts.register({
      matches: ["<all_urls>"],
      js: [{ code: code }],
      runAt: "document_start",
      allFrames: true,
      matchAboutBlank: true
    });
    if (seq !== chromeScriptSyncSeq) {
      try { await nextReg.unregister(); } catch (e) {}
      return;
    }
    const prev = registeredChromeScript;
    registeredChromeScript = nextReg;
    if (prev) {
      try { await prev.unregister(); } catch (e) {}
    }
  } catch (e) {}
}

syncDynamicChromeContentScript();

let pendingDebugSession = null;

function triggerMultiFrameDebugSite() {
  if (contentPorts.size === 0 && !activeContentPort) {
    postToNative({ type: "debugSiteResult", report: "No active web page open to debug." });
    return;
  }
  const activeTabId =
    activeContentPort &&
    activeContentPort.sender &&
    activeContentPort.sender.tab &&
    typeof activeContentPort.sender.tab.id === "number"
      ? activeContentPort.sender.tab.id
      : -1;

  const targetPorts = [];
  contentPorts.forEach((p) => {
    const pTabId =
      p && p.sender && p.sender.tab && typeof p.sender.tab.id === "number"
        ? p.sender.tab.id
        : -1;
    if (activeTabId < 0 || pTabId === activeTabId) {
      targetPorts.push(p);
    }
  });
  if (targetPorts.length === 0 && activeContentPort) {
    targetPorts.push(activeContentPort);
  }

  const debugReqId = "dbg_" + Date.now() + "_" + Math.random().toString(36).slice(2, 7);
  if (pendingDebugSession && pendingDebugSession.timer) {
    clearTimeout(pendingDebugSession.timer);
  }
  const session = {
    reqId: debugReqId,
    expected: targetPorts.length,
    results: [],
    done: false,
    timer: null
  };
  const finalize = () => {
    if (session.done) return;
    session.done = true;
    if (session.timer) clearTimeout(session.timer);
    if (pendingDebugSession === session) pendingDebugSession = null;
    if (session.results.length === 0) {
      postToNative({ type: "debugSiteResult", report: "No active web page open to debug." });
      return;
    }
    session.results.sort((a, b) => {
      if (a.isTopFrame !== b.isTopFrame) return a.isTopFrame ? -1 : 1;
      return (a.frameId || 0) - (b.frameId || 0);
    });
    const combined = session.results.map((r) => r.report).join("\n\n========================================\n\n");
    postToNative({ type: "debugSiteResult", report: combined });
  };
  session.finalize = finalize;
  session.timer = setTimeout(finalize, 650);
  pendingDebugSession = session;

  let sentCount = 0;
  for (const p of targetPorts) {
    try {
      p.postMessage({ type: "debugSite", debugReqId: debugReqId });
      sentCount++;
    } catch (e) {}
  }
  session.expected = sentCount;
  if (sentCount === 0) {
    finalize();
  }
}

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
        let chromeCfgChanged = false;
        if (typeof msg.adBlockEnabled === "boolean") adBlockEnabled = msg.adBlockEnabled;
        if (typeof msg.killSwitchActive === "boolean") killSwitchActive = msg.killSwitchActive;
        if (typeof msg.vpnConnected === "boolean") vpnConnected = msg.vpnConnected;
        if (typeof msg.chromeCompatMode === "boolean" && msg.chromeCompatMode !== chromeCompatMode) {
          chromeCompatMode = msg.chromeCompatMode;
          chromeCfgChanged = true;
        }
        if (typeof msg.desktopMode === "boolean" && msg.desktopMode !== desktopMode) {
          desktopMode = msg.desktopMode;
          chromeCfgChanged = true;
        }
        if (Array.isArray(msg.chromeDomains)) {
          chromeDomains = msg.chromeDomains.map((d) => normalizeDomainHost(d)).filter(Boolean);
          chromeCfgChanged = true;
        }
        if (Array.isArray(msg.desktopDomains)) {
          desktopDomains = msg.desktopDomains.map((d) => normalizeDomainHost(d)).filter(Boolean);
          chromeCfgChanged = true;
        }
        if (chromeCfgChanged) {
          syncDynamicChromeContentScript();
        }
        if (typeof msg.disableInfiniteScroll === "boolean") {
          disableInfiniteScroll = msg.disableInfiniteScroll;
          broadcastContentConfig();
        }
        if (Array.isArray(msg.customBlockedDomains)) {
          customBlockedDomains = msg.customBlockedDomains.map((d) => String(d).toLowerCase());
        }
      } else if (msg.type === "clearTabSessionCache") {
        contentPorts.forEach((p) => {
          try {
            p.postMessage({ type: "clearSessionCache" });
          } catch (e) {}
        });
      } else if (msg.type === "resetMedia") {
        seenMedia.clear();
        frameLatestMedia.clear();
        tabLatestMedia.clear();
        tabRecentMedia.clear();
        tabRecentAudio.clear();
        globalRecentAudio.length = 0;
      } else if (msg.type === "debugSite") {
        triggerMultiFrameDebugSite();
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
      } else if (msg.type === "seekVideoPosition") {
        contentPorts.forEach((p) => {
          try {
            p.postMessage({
              type: "seekVideoPosition",
              positionMs: msg.positionMs,
              videoUrl: msg.videoUrl || "",
              pageUrl: msg.pageUrl || ""
            });
          } catch (e) {}
        });
      } else if (msg.type === "trimPreviewUpdate") {
        contentPorts.forEach((p) => {
          try {
            p.postMessage({
              type: "trimPreviewUpdate",
              active: !!msg.active,
              trimStartMs: typeof msg.trimStartMs === "number" ? msg.trimStartMs : 0,
              trimEndMs: typeof msg.trimEndMs === "number" ? msg.trimEndMs : 0,
              muteInExport: !!msg.muteInExport,
              rotationDegrees: typeof msg.rotationDegrees === "number" ? msg.rotationDegrees : 0,
              pageUrl: msg.pageUrl || ""
            });
          } catch (e) {}
        });
      } else if (msg.type === "exitPageFullscreen") {
        contentPorts.forEach((p) => {
          try {
            p.postMessage({ type: "exitPageFullscreen" });
          } catch (e) {}
        });
      } else if (msg.type === "browserFetch" && msg.reqId && msg.url) {
        handleBrowserFetch(
          msg.reqId,
          msg.url,
          msg.referer || "",
          !!msg.asBase64,
          msg.range || "",
          (msg.headers && typeof msg.headers === "object") ? msg.headers : {}
        );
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

function findCapturedHeadersForUrl(urlStr) {
  if (!urlStr) return {};
  const exact = recentHeaders.get(urlStr);
  if (exact) return exact;
  const clean = stripRangeQueryParams(urlStr);
  if (clean !== urlStr && recentHeaders.has(clean)) {
    return recentHeaders.get(clean);
  }
  const origin = extractUrlOrigin(urlStr);
  if (origin && recentOriginHeaders.has(origin)) {
    return recentOriginHeaders.get(origin);
  }
  return {};
}

function mergeFetchHeaders(url, referer, callerHeaders) {
  const merged = {};
  const setCi = (name, val) => {
    if (!name || !val) return;
    const lower = name.toLowerCase();
    for (const existing of Object.keys(merged)) {
      if (existing.toLowerCase() === lower) {
        merged[existing] = String(val);
        return;
      }
    }
    merged[name] = String(val);
  };
  const hasCi = (name) => {
    const lower = name.toLowerCase();
    return Object.keys(merged).some((k) => k.toLowerCase() === lower);
  };

  // 1. Base headers captured from live browser requests to this URL / CDN origin
  const captured = findCapturedHeadersForUrl(url);
  for (const k of Object.keys(captured)) {
    setCi(k, captured[k]);
  }
  // 2. Caller-provided headers from DetectedMedia (fill any missing headers, and honor explicit Referer/UA)
  if (callerHeaders && typeof callerHeaders === "object") {
    for (const k of Object.keys(callerHeaders)) {
      const lower = k.toLowerCase();
      // Prefer live captured Cookie/Origin if present; otherwise apply caller header
      if ((lower === "cookie" || lower === "origin") && hasCi(lower)) continue;
      setCi(k, callerHeaders[k]);
    }
  }
  if (referer && (referer.startsWith("http://") || referer.startsWith("https://")) && !hasCi("referer")) {
    setCi("Referer", referer);
  }
  return merged;
}

async function handleBrowserFetch(reqId, url, referer, asBase64, rangeHeader, callerHeaders) {
  const fetchToken = reqId + "_" + Math.random().toString(36).slice(2, 10);
  const mergedHeaders = mergeFetchHeaders(url, referer, callerHeaders);
  pendingBrowserFetches.set(fetchToken, {
    headers: mergedHeaders,
    referer: referer || ""
  });
  try {
    const reqHdrs = {
      "X-Brow-Fetch-Token": fetchToken
    };
    if (rangeHeader) {
      reqHdrs["Range"] = rangeHeader;
    }
    const opts = {
      method: "GET",
      credentials: "include",
      cache: "no-store",
      headers: reqHdrs
    };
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
  } finally {
    pendingBrowserFetches.delete(fetchToken);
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

function stripRangeQueryParams(urlStr) {
  try {
    const u = new URL(urlStr);
    let changed = false;
    for (const p of ["range", "bytestart", "byteend", "bytes"]) {
      if (u.searchParams.has(p)) {
        u.searchParams.delete(p);
        changed = true;
      }
    }
    return changed ? u.toString() : urlStr;
  } catch (e) {
    return urlStr;
  }
}

function decodeEfgIsAudioOnly(urlStr) {
  try {
    const u = new URL(urlStr);
    const efg = u.searchParams.get("efg");
    if (!efg) return false;
    const norm = efg.replace(/-/g, "+").replace(/_/g, "/");
    const pad = norm.length % 4 === 0 ? norm : norm + "=".repeat(4 - (norm.length % 4));
    const decoded = atob(pad).toLowerCase();
    return decoded.indexOf("audio") !== -1 && decoded.indexOf("video") === -1;
  } catch (e) {
    return false;
  }
}

function isAudioOnlyMediaUrl(urlStr, contentType = "") {
  const lowerUrl = (urlStr || "").toLowerCase();
  const lowerCt = (contentType || "").toLowerCase();
  if (lowerCt.startsWith("audio/")) return true;
  if (/(\.m4a|\.aac|\.mp3|\.ogg|\.opus|\.wav)(\?|$|#)/i.test(lowerUrl)) return true;
  if (/[?&](mime|mime_type)=audio/i.test(lowerUrl)) return true;
  if (/(?:\/|_|-)(audio|sound)(?:\/|_|-|\d|\.)/i.test(lowerUrl)) return true;
  if (decodeEfgIsAudioOnly(urlStr || "")) return true;
  return false;
}

function isMediaSegmentUrl(urlStr) {
  const lower = (urlStr || "").toLowerCase();
  // Allow full video/audio URLs that carry mime=video or mime=audio (e.g. videoplayback?mime=audio/mp4&range=...)
  if (/[?&](mime|mime_type)=(video|audio)/i.test(lower)) return false;
  return (
    /(\.ts|\.m4s|\.f4f|\.cmfv|\.cmfa)(\?|$|#)/i.test(lower) ||
    /(\/|_|-)(init|header|seg|segment|chunk|frag|fragment|part|slice|media_)\d*\.(mp4|m4v|m4a|aac|webm)(\?|$|#)/i.test(lower) ||
    /\/(seg|chunk|frag)[-_]?\d+/i.test(lower) && /\.(mp4|m4v|m4a|aac|webm)(\?|$|#)/i.test(lower) ||
    /[?&](sq|seg|segment|part)=\d+/i.test(lower) && !/\.m3u8(\?|$|#)/i.test(lower)
  );
}

function isLikelyPreviewClipUrl(urlStr) {
  const lower = (urlStr || "").toLowerCase();
  return /(\/|_|-)(preview|previews|teaser|thumb|thumbs|thumbnail|sprite|trailer|hover|mini|short_clip|nosleep|wakelock|blank|dummy|empty|silent|pixel|spacer|bumper)(\/|_|-|\.)/i.test(lower);
}

function classifyMediaUrl(urlStr, contentType, resourceType = "", effectiveSize = -1, hasContentRange = false) {
  const lowerUrl = (urlStr || "").toLowerCase();
  const lowerCt = (contentType || "").toLowerCase();

  // Never treat audio-only tracks or individual streaming chunks / init segments as standalone downloadable videos
  if (isAudioOnlyMediaUrl(urlStr, contentType) || isMediaSegmentUrl(lowerUrl)) {
    return null;
  }

  if (
    lowerCt.includes("mpegurl") ||
    lowerCt.includes("x-mpegurl") ||
    /\.m3u8(\?|$|#)/i.test(lowerUrl) ||
    (lowerUrl.includes("/hls/") && lowerUrl.includes("playlist"))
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
    /\.(mp4|webm|mkv|mov|m4v)(\?|$|#)/i.test(lowerUrl) ||
    /[?&](mime|mime_type)=video/i.test(lowerUrl)
  ) {
    return "VIDEO";
  }

  // Extensionless / octet-stream media requested directly by a <video> element or byte-ranged video CDN
  if (
    (resourceType === "media" && !lowerCt.startsWith("audio/") && !lowerCt.startsWith("image/") && !lowerCt.startsWith("text/")) ||
    ((lowerCt.includes("octet-stream") || lowerCt === "") && hasContentRange && effectiveSize >= 250 * 1024)
  ) {
    return "VIDEO";
  }

  return null;
}

const tabThumbnails = new Map(); // tabId -> thumbnailUrl

function isAudioOnlyPlaylist(urlStr) {
  return isAudioOnlyMediaUrl(urlStr, "") || /(\/audio[\/_\-.]|[_\-.]audio[_\-.]|audio\.m3u8|\/a\d+\.m3u8)/i.test(urlStr || "");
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

function mediaPriorityScore(rec) {
  if (!rec || !rec.url) return 0;
  if (isAudioOnlyPlaylist(rec.url) || isMediaSegmentUrl(rec.url)) return 1;
  if (rec.kind === "HLS") {
    if (isLikelyMasterPlaylist(rec.url)) return 100;
    if (isLikelyChildVariantPlaylist(rec.url)) return 80;
    return 90;
  }
  if (rec.kind === "DASH") return 88;
  // Direct VIDEO
  if (isLikelyPreviewClipUrl(rec.url)) return 15;
  const sz = typeof rec.sizeBytes === "number" ? rec.sizeBytes : -1;
  if (sz >= 5 * 1024 * 1024) return 85;       // >= 5 MB full video
  if (sz >= 1500 * 1024) return 70;           // >= 1.5 MB video
  if (sz >= 100 * 1024) return 50;            // >= 100 KB short reel/clip
  if (sz > 0 && sz < 100 * 1024) return 10;   // < 100 KB tiny teaser/beacon
  return 55;                                   // Unknown size direct video
}

function shouldReplaceStoredMedia(prev, next) {
  if (!prev) return true;
  if (isAudioOnlyPlaylist(next.url) || isMediaSegmentUrl(next.url)) return false;

  if (prev.kind === "HLS" && next.kind === "HLS" && sameMediaOriginAndDir(prev.url, next.url)) {
    const prevMaster = isLikelyMasterPlaylist(prev.url);
    const nextMaster = isLikelyMasterPlaylist(next.url);
    if (nextMaster && !prevMaster) return true;
    if (prevMaster && !nextMaster) return false;
    if (isLikelyChildVariantPlaylist(next.url)) return false;
  }

  const nextScore = mediaPriorityScore(next);
  // Only block tiny teasers/beacons (< 100 KB) from overwriting a real video/stream.
  if (nextScore <= 20) {
    return false;
  }
  return true;
}

const GENERIC_ID_TOKENS = new Set([
  "https", "http", "video", "videos", "watch", "shorts", "reels", "poster",
  "thumb", "thumbs", "thumbnail", "thumbnails", "image", "images", "media",
  "stream", "master", "playlist", "index", "public", "static", "assets",
  "content", "upload", "uploads", "storage", "default", "preview", "mobile"
]);

function extractIdTokens(str) {
  if (!str || typeof str !== "string") return [];
  const raw = str.toLowerCase().match(/[a-z0-9_-]{6,}/g) || [];
  const out = [];
  for (const tok of raw) {
    if (GENERIC_ID_TOKENS.has(tok)) continue;
    // Prefer tokens with digits or high entropy (>= 7 chars)
    if (/\d/.test(tok) || tok.length >= 8) {
      out.push(tok);
    }
  }
  return out;
}

function recordTabRecentMedia(tabId, frameId, mediaRecord) {
  if (!mediaRecord || !mediaRecord.url) return;
  if (isAudioOnlyPlaylist(mediaRecord.url) || isMediaSegmentUrl(mediaRecord.url)) return;
  if (mediaPriorityScore(mediaRecord) <= 20) return;

  const recWithFrame = Object.assign({}, mediaRecord, { frameId: frameId });

  // Always keep a generous rolling list (200 entries) so 100+ video doomscroll sessions never evict active clips
  const gIdx = globalRecentMedia.findIndex((item) => item.url === mediaRecord.url);
  if (gIdx >= 0) globalRecentMedia.splice(gIdx, 1);
  globalRecentMedia.unshift(recWithFrame);
  if (globalRecentMedia.length > 200) globalRecentMedia.length = 200;

  if (tabId < 0) return;
  const list = tabRecentMedia.get(tabId) || [];
  const existingIdx = list.findIndex((item) => item.url === mediaRecord.url);
  if (existingIdx >= 0) {
    list.splice(existingIdx, 1);
  }
  list.unshift(recWithFrame);
  if (list.length > 200) list.length = 200;
  tabRecentMedia.set(tabId, list);
}

function recordTabRecentAudio(tabId, frameId, audioRecord) {
  if (!audioRecord || !audioRecord.url) return;
  const recWithFrame = Object.assign({}, audioRecord, {
    frameId: frameId,
    detectedAt: audioRecord.detectedAt || Date.now()
  });

  const gIdx = globalRecentAudio.findIndex((item) => item.url === audioRecord.url);
  if (gIdx >= 0) globalRecentAudio.splice(gIdx, 1);
  globalRecentAudio.unshift(recWithFrame);
  if (globalRecentAudio.length > 200) globalRecentAudio.length = 200;

  if (tabId < 0) return;
  const list = tabRecentAudio.get(tabId) || [];
  const existingIdx = list.findIndex((item) => item.url === audioRecord.url);
  if (existingIdx >= 0) list.splice(existingIdx, 1);
  list.unshift(recWithFrame);
  if (list.length > 200) list.length = 200;
  tabRecentAudio.set(tabId, list);
}

// When page_hook.js identifies a video-only MSE SourceBuffer with no audio track captured yet
// (e.g. muted autoplay or fast scrolling), prefer a matching captured DASH (.mpd) or master HLS (.m3u8)
// manifest so the native downloader gets the authoritative audio track directly from the manifest.
function findMatchingManifestForVideoOnlyTrack(tabId, frameId, videoUrl, msg) {
  if (!videoUrl || typeof videoUrl !== "string") return null;
  const seen = new Set();
  const manifests = [];
  const tabList = (tabId >= 0 ? tabRecentMedia.get(tabId) : null) || [];
  const addIfManifest = (c) => {
    if (!c || !c.url || seen.has(c.url)) return;
    if (c.kind === "DASH" || (c.kind === "HLS" && !isAudioOnlyPlaylist(c.url) && !isLikelyChildVariantPlaylist(c.url))) {
      seen.add(c.url);
      manifests.push(c);
    }
  };
  for (const c of tabList) addIfManifest(c);
  for (const c of globalRecentMedia) addIfManifest(c);
  if (manifests.length === 0) return null;

  const vPrefixes = extractUrlDirPrefixes(videoUrl).map((p) => p.toLowerCase());
  const vTokens = new Set(extractIdTokens(videoUrl));
  const hintTokens = new Set([
    ...extractIdTokens((msg && msg.poster) || ""),
    ...extractIdTokens((msg && msg.itemHref) || ""),
    ...extractIdTokens((msg && msg.pageUrl) || "")
  ]);
  const vDepth = getUrlPathDepth(videoUrl);

  let best = null;
  let bestScore = 0;
  for (const rec of manifests) {
    const lowerUrl = rec.url.toLowerCase();
    let score = 0;
    for (let pi = 0; pi < vPrefixes.length; pi++) {
      if (lowerUrl.startsWith(vPrefixes[pi])) {
        score += (pi === 0 ? 4500 : 3000);
        if (getUrlPathDepth(rec.url) <= vDepth) score += 200;
        break;
      }
    }
    let tokHits = 0;
    for (const tok of vTokens) {
      if (lowerUrl.includes(tok)) {
        tokHits++;
        if (tokHits >= 2) break;
      }
    }
    if (tokHits > 0) score += tokHits * 2000;
    for (const tok of hintTokens) {
      if (lowerUrl.includes(tok)) {
        score += 1000;
        break;
      }
    }
    if (rec.frameId === frameId) score += 40;
    if (rec.kind === "DASH") score += 80;
    if (rec.kind === "HLS" && isLikelyMasterPlaylist(rec.url)) score += 100;

    if (score >= 1000 && score > bestScore) {
      bestScore = score;
      best = rec;
    }
  }
  return best;
}

function correlateAudioForVideo(tabId, frameId, videoUrl, msg, videoDetectedAt = 0) {
  if (!videoUrl || typeof videoUrl !== "string") return "";
  const seen = new Set();
  const pool = [];
  const tabList = (tabId >= 0 ? tabRecentAudio.get(tabId) : null) || [];
  for (const a of tabList) {
    if (a && a.url && a.url !== videoUrl && !seen.has(a.url)) {
      seen.add(a.url);
      pool.push(a);
    }
  }
  for (const a of globalRecentAudio) {
    if (a && a.url && a.url !== videoUrl && !seen.has(a.url)) {
      seen.add(a.url);
      pool.push(a);
    }
  }
  if (pool.length === 0) return "";

  const videoPrefixes = extractUrlDirPrefixes(videoUrl).map((p) => p.toLowerCase());
  const videoHost = (() => {
    try { return new URL(videoUrl).hostname.toLowerCase(); } catch (e) { return ""; }
  })();
  const videoTokens = new Set(extractIdTokens(videoUrl));
  const hintTokens = new Set([
    ...extractIdTokens((msg && msg.poster) || ""),
    ...extractIdTokens((msg && msg.itemHref) || ""),
    ...extractIdTokens((msg && msg.pageUrl) || "")
  ]);
  const refTime =
    (videoDetectedAt > 0 ? videoDetectedAt : 0) ||
    (msg && typeof msg.videoActivatedAt === "number" && msg.videoActivatedAt > 0 ? msg.videoActivatedAt : 0);

  let bestUrl = "";
  let bestScore = 0;

  for (const rec of pool) {
    const lowerUrl = rec.url.toLowerCase();
    let score = 0;

    // 1. Same CDN directory prefix (strongest structural match, e.g. /<id>/DASH_720.mp4 <-> /<id>/DASH_AUDIO_128.mp4)
    for (let pi = 0; pi < videoPrefixes.length; pi++) {
      if (lowerUrl.startsWith(videoPrefixes[pi])) {
        score += (pi === 0 ? 4000 : 2500);
        break;
      }
    }

    // 2. Shared high-entropy media ID token between video URL and audio URL
    let tokenHits = 0;
    for (const tok of videoTokens) {
      if (lowerUrl.includes(tok)) {
        tokenHits++;
        if (tokenHits >= 2) break;
      }
    }
    if (tokenHits > 0) {
      score += tokenHits * 1800;
    }

    // 3. Shared poster / card / page ID token
    for (const tok of hintTokens) {
      if (lowerUrl.includes(tok)) {
        score += 900;
        break;
      }
    }

    // 4. Same CDN host + same frame + tight simultaneous fetch window (e.g. split MSE video+audio fetched together)
    const audioHost = (() => {
      try { return new URL(rec.url).hostname.toLowerCase(); } catch (e) { return ""; }
    })();
    if (videoHost && audioHost && videoHost === audioHost) {
      score += 150;
      if (rec.frameId === frameId && refTime > 0 && rec.detectedAt > 0) {
        const deltaMs = Math.abs(rec.detectedAt - refTime);
        if (deltaMs <= 2500) {
          score += 800 - Math.floor(deltaMs / 10);
        } else if (deltaMs <= 5000) {
          score += 350 - Math.floor((deltaMs - 2500) / 10);
        }
      }
    }

    // Require strong structural or simultaneous same-host correlation (never attach random unrelated audio)
    if (score >= 700 && score > bestScore) {
      bestScore = score;
      bestUrl = rec.url;
    }
  }
  return bestUrl;
}

function extractUrlDirPrefixes(urlStr) {
  const prefixes = [];
  try {
    const u = new URL(urlStr);
    const parts = u.pathname.split("/").filter(Boolean);
    // Drop filename (last segment) and collect parent directory prefixes (deepest first)
    for (let len = parts.length - 1; len >= 1; len--) {
      prefixes.push(u.origin + "/" + parts.slice(0, len).join("/") + "/");
      if (prefixes.length >= 3) break;
    }
  } catch (e) {}
  return prefixes;
}

function getUrlPathDepth(urlStr) {
  try {
    return new URL(urlStr).pathname.split("/").filter(Boolean).length;
  } catch (e) {
    return 99;
  }
}

function resolveBestStreamForVideo(tabId, frameId, msg) {
  const cleanBoundAudio =
    (msg && msg.boundAudioUrl && msg.boundAudioUrl.startsWith("http"))
      ? stripRangeQueryParams(msg.boundAudioUrl)
      : "";
  const boundSegs = (msg && Array.isArray(msg.boundSegmentUrls)) ? msg.boundSegmentUrls : [];
  const boundAudioSegs = (msg && Array.isArray(msg.boundAudioSegmentUrls)) ? msg.boundAudioSegmentUrls : [];

  // 0. Exact object-identity bound single-file video URL from page_hook.js (100% immune to feed preloading)
  if (msg && msg.boundVideoUrl && msg.boundVideoUrl.startsWith("http")) {
    const cleanBound = stripRangeQueryParams(msg.boundVideoUrl);
    if (!isAudioOnlyMediaUrl(cleanBound, recentContentTypes.get(cleanBound) || "")) {
      const ct = recentContentTypes.get(cleanBound) || recentContentTypes.get(msg.boundVideoUrl) || "";
      const hdrs = recentHeaders.get(cleanBound) || recentHeaders.get(msg.boundVideoUrl) || {};
      const resolvedKind = classifyMediaUrl(cleanBound, ct) || "VIDEO";
      let resolvedAudio = cleanBoundAudio && cleanBoundAudio !== cleanBound ? cleanBoundAudio : "";
      if (!resolvedAudio && boundAudioSegs.length === 0 && resolvedKind === "VIDEO") {
        if (msg.boundVideoIsVideoOnly) {
          const manifest = findMatchingManifestForVideoOnlyTrack(tabId, frameId, cleanBound, msg);
          if (manifest && manifest.url) {
            return manifest;
          }
        }
        resolvedAudio = correlateAudioForVideo(tabId, frameId, cleanBound, msg);
      }
      return {
        url: cleanBound,
        audioUrl: resolvedAudio,
        audioSegmentUrls: boundAudioSegs,
        kind: resolvedKind,
        contentType: ct,
        sizeBytes: -1,
        pageUrl: msg.pageUrl || hdrs.Referer || hdrs.referer || "",
        headers: hdrs,
        qualityLabel: msg.qualityLabel || "",
        thumbnailUrl: msg.poster || ""
      };
    }
  }

  const tabCandidates = (tabId >= 0 ? tabRecentMedia.get(tabId) : null) || [];
  // Combine tab candidates + any Service Worker / cross-tab entries in globalRecentMedia without duplicates
  const seenCandidateUrls = new Set();
  const candidates = [];
  for (const c of tabCandidates) {
    if (c && c.url && !seenCandidateUrls.has(c.url) && !isAudioOnlyMediaUrl(c.url, c.contentType)) {
      seenCandidateUrls.add(c.url);
      candidates.push(c);
    }
  }
  for (const c of globalRecentMedia) {
    if (c && c.url && !seenCandidateUrls.has(c.url) && !isAudioOnlyMediaUrl(c.url, c.contentType)) {
      seenCandidateUrls.add(c.url);
      candidates.push(c);
    }
  }

  // Extract exact directory prefixes & ID tokens from the MSE segments actually feeding THIS <video>
  const boundPrefixes = [];
  const boundPrefixSet = new Set();
  const boundSegTokens = new Set();
  let minSegDepth = 99;
  for (const segUrl of boundSegs) {
    const d = getUrlPathDepth(segUrl);
    if (d < minSegDepth) minSegDepth = d;
    for (const p of extractUrlDirPrefixes(segUrl)) {
      const lp = p.toLowerCase();
      if (!boundPrefixSet.has(lp)) {
        boundPrefixSet.add(lp);
        boundPrefixes.push(lp);
      }
    }
    for (const t of extractIdTokens(segUrl)) boundSegTokens.add(t);
  }

  if (candidates.length === 0) {
    if (boundSegs.length >= 2) {
      const firstSeg = boundSegs[0];
      const hdrs = recentHeaders.get(firstSeg) || {};
      return {
        url: firstSeg,
        audioUrl: cleanBoundAudio,
        videoSegmentUrls: boundSegs,
        audioSegmentUrls: boundAudioSegs,
        kind: "VIDEO",
        contentType: recentContentTypes.get(firstSeg) || "",
        sizeBytes: -1,
        pageUrl: msg.pageUrl || hdrs.Referer || hdrs.referer || "",
        headers: hdrs,
        qualityLabel: msg.qualityLabel || "",
        thumbnailUrl: msg.poster || ""
      };
    }
    const fallback =
      (tabId >= 0 ? frameLatestMedia.get(`${tabId}:${frameId}`) : null) ||
      (tabId >= 0 ? tabLatestMedia.get(tabId) : null);
    if (fallback && fallback.url && !isAudioOnlyMediaUrl(fallback.url, fallback.contentType)) return fallback;
    if (msg && msg.perfHintUrl && msg.perfHintUrl.startsWith("http") && !isAudioOnlyMediaUrl(msg.perfHintUrl, "")) {
      const ct = recentContentTypes.get(msg.perfHintUrl) || "";
      return {
        url: msg.perfHintUrl,
        audioUrl: cleanBoundAudio,
        kind: classifyMediaUrl(msg.perfHintUrl, ct) || "VIDEO",
        contentType: ct,
        sizeBytes: -1,
        pageUrl: msg.pageUrl || "",
        headers: recentHeaders.get(msg.perfHintUrl) || {},
        qualityLabel: msg.qualityLabel || "",
        thumbnailUrl: msg.poster || ""
      };
    }
    return null;
  }

  const hintTokens = new Set([
    ...extractIdTokens(msg.poster || ""),
    ...extractIdTokens(msg.itemHref || ""),
    ...extractIdTokens(msg.pageUrl || "")
  ]);
  const activatedAt = typeof msg.videoActivatedAt === "number" && msg.videoActivatedAt > 0
    ? msg.videoActivatedAt
    : 0;

  let best = candidates[0];
  let bestScore = -1e9;
  let bestMatchedSegments = false;

  for (let i = 0; i < candidates.length; i++) {
    const rec = candidates[i];
    const lowerUrl = (rec.url || "").toLowerCase();
    let score = 0;
    let matchedSegs = false;

    // 1. Exact MSE SourceBuffer segment -> manifest correlation (strongest possible signal!)
    if (boundPrefixes.length > 0) {
      for (const pref of boundPrefixes) {
        if (lowerUrl.startsWith(pref)) {
          score += 5000;
          matchedSegs = true;
          // Prefer parent-directory master playlist over deeper child variant playlist (e.g. /video123/master.m3u8 > /video123/1080p/index.m3u8)
          if ((rec.kind === "HLS" || rec.kind === "DASH") && getUrlPathDepth(rec.url) < minSegDepth) {
            score += 220;
          }
          break;
        }
      }
    }
    if (boundSegTokens.size > 0) {
      let segTokenHits = 0;
      for (const tok of boundSegTokens) {
        if (lowerUrl.includes(tok)) {
          segTokenHits++;
          if (segTokenHits >= 2) break;
        }
      }
      if (segTokenHits > 0) {
        score += segTokenHits * 2200;
        matchedSegs = true;
      }
    }

    // 2. Exact ID token match between poster/card/page URL and stream URL
    if (hintTokens.size > 0) {
      for (const tok of hintTokens) {
        if (lowerUrl.includes(tok)) {
          score += 1000;
          break;
        }
      }
    }

    // 3. Same frame bonus
    if (rec.frameId === frameId) {
      score += 40;
    }

    // 4. Master HLS / DASH preference over child variant playlists
    if (rec.kind === "HLS" && isLikelyMasterPlaylist(rec.url)) {
      score += 120;
    } else if (rec.kind === "HLS" && isLikelyChildVariantPlaylist(rec.url)) {
      score -= 40;
    } else if (rec.kind === "DASH") {
      score += 100;
    }

    // 5. Timestamp proximity to when THIS specific <video> started loading (loadstart)
    if (activatedAt > 0 && rec.detectedAt > 0) {
      const deltaMs = Math.abs(rec.detectedAt - activatedAt);
      if (deltaMs <= 4000) {
        score += 250 - Math.floor(deltaMs / 40);
      } else if (deltaMs <= 15000) {
        score += 120 - Math.floor((deltaMs - 4000) / 150);
      }
    }

    // 6. Small recency tie-breaker (only breaks ties when no exact binding matched)
    score += Math.max(0, 20 - Math.floor(i / 4));

    if (score > bestScore) {
      bestScore = score;
      best = rec;
      bestMatchedSegments = matchedSegs;
    }
  }

  // If page_hook captured multi-segment MSE buffers for THIS <video>, and NO manifest in candidates
  // matched those segments (e.g. site embedded segment URLs in GraphQL/JSON without .m3u8/.mpd),
  // NEVER return an unrelated video from candidates — return the exact MSE segment streams!
  if (boundSegs.length >= 2 && !bestMatchedSegments && bestScore < 1000) {
    const firstSeg = boundSegs[0];
    const hdrs = recentHeaders.get(firstSeg) || {};
    return {
      url: firstSeg,
      audioUrl: cleanBoundAudio,
      videoSegmentUrls: boundSegs,
      audioSegmentUrls: boundAudioSegs,
      kind: "VIDEO",
      contentType: recentContentTypes.get(firstSeg) || "",
      sizeBytes: -1,
      pageUrl: msg.pageUrl || hdrs.Referer || hdrs.referer || "",
      headers: hdrs,
      qualityLabel: msg.qualityLabel || "",
      thumbnailUrl: msg.poster || ""
    };
  }

  if (best) {
    let resolvedAudio = best.audioUrl || (cleanBoundAudio && best.url !== cleanBoundAudio ? cleanBoundAudio : "");
    const resolvedAudioSegs = (Array.isArray(best.audioSegmentUrls) && best.audioSegmentUrls.length > 0)
      ? best.audioSegmentUrls
      : boundAudioSegs;
    const isMasterManifest =
      (best.kind === "HLS" && isLikelyMasterPlaylist(best.url)) ||
      best.kind === "DASH";
    if (!resolvedAudio && resolvedAudioSegs.length === 0 && !isMasterManifest) {
      resolvedAudio = correlateAudioForVideo(tabId, frameId, best.url, msg, best.detectedAt || 0);
    }
    if (resolvedAudio !== (best.audioUrl || "") || resolvedAudioSegs.length > 0) {
      return Object.assign({}, best, {
        audioUrl: resolvedAudio,
        audioSegmentUrls: resolvedAudioSegs
      });
    }
  }
  return best;
}

function reportMedia(urlStr, kind, contentType, sizeBytes, pageUrl, forceUpdateHeaders = false, qualityLabel = "", thumbnailUrl = "", tabId = -1, frameId = 0) {
  if (!urlStr || !urlStr.startsWith("http")) return;
  if (isMediaSegmentUrl(urlStr)) return;
  // Filter out tiny beacons (< 100 KB) and obvious hover previews under 1 MB
  if (kind === "VIDEO") {
    if (sizeBytes > 0 && sizeBytes < 100 * 1024) return;
    if (isLikelyPreviewClipUrl(urlStr) && (sizeBytes < 0 || sizeBytes < 1024 * 1024)) return;
  }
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
  if (!isAudioOnlyPlaylist(urlStr)) {
    recordTabRecentMedia(tabId, frameId, mediaRecord);
    if (tabId >= 0) {
      const frameKey = `${tabId}:${frameId}`;
      if (shouldReplaceStoredMedia(frameLatestMedia.get(frameKey), mediaRecord)) {
        frameLatestMedia.set(frameKey, mediaRecord);
      }
      if (shouldReplaceStoredMedia(tabLatestMedia.get(tabId), mediaRecord)) {
        tabLatestMedia.set(tabId, mediaRecord);
      }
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
        tabTopUrls.set(details.tabId, url);
        tabThumbnails.delete(details.tabId);
        tabLatestMedia.delete(details.tabId);
        tabRecentMedia.delete(details.tabId);
        tabRecentAudio.delete(details.tabId);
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

// 2. Apply Chrome Compatibility headers (User-Agent + Sec-CH-UA Client Hints) when enabled,
//    rewrite internal browserFetch headers (stripping moz-extension:// Origin and injecting exact
//    Referer, Origin, Cookie, Authorization, and User-Agent), and capture live media headers!
browser.webRequest.onBeforeSendHeaders.addListener(
  (details) => {
    const url = details.url || "";
    let headersModified = false;
    let reqHeaders = details.requestHeaders ? details.requestHeaders.slice() : [];

    // Check if this request was initiated by handleBrowserFetch (downloader / popup player bridge)
    let fetchToken = "";
    for (let i = 0; i < reqHeaders.length; i++) {
      if (reqHeaders[i].name.toLowerCase() === "x-brow-fetch-token") {
        fetchToken = reqHeaders[i].value || "";
        reqHeaders.splice(i, 1);
        headersModified = true;
        break;
      }
    }

    if (fetchToken) {
      const ctx = pendingBrowserFetches.get(fetchToken);
      const inject = (ctx && ctx.headers) ? ctx.headers : findCapturedHeadersForUrl(url);

      // Strip Origin: moz-extension://... which causes immediate HTTP 403 on video CDNs
      reqHeaders = reqHeaders.filter((h) => {
        const lower = h.name.toLowerCase();
        if (lower === "origin" && String(h.value || "").startsWith("moz-extension://")) {
          headersModified = true;
          return false;
        }
        return true;
      });

      const upsertHeader = (name, value) => {
        if (!value) return;
        const lower = name.toLowerCase();
        for (let i = 0; i < reqHeaders.length; i++) {
          if (reqHeaders[i].name.toLowerCase() === lower) {
            if (lower === "cookie" && reqHeaders[i].value && reqHeaders[i].value !== value) {
              // Merge extension jar cookies with captured partitioned first-party cookies
              const existingNames = new Set(
                reqHeaders[i].value.split(";").map((c) => c.trim().split("=")[0]).filter(Boolean)
              );
              const extras = String(value)
                .split(";")
                .map((c) => c.trim())
                .filter((c) => {
                  const k = c.split("=")[0];
                  return k && !existingNames.has(k);
                });
              if (extras.length > 0) {
                reqHeaders[i] = { name: reqHeaders[i].name, value: reqHeaders[i].value + "; " + extras.join("; ") };
                headersModified = true;
              }
            } else if (reqHeaders[i].value !== value) {
              reqHeaders[i] = { name: reqHeaders[i].name, value: value };
              headersModified = true;
            }
            return;
          }
        }
        reqHeaders.push({ name: name, value: value });
        headersModified = true;
      };

      for (const k of Object.keys(inject)) {
        const lower = k.toLowerCase();
        if (
          lower === "referer" ||
          lower === "origin" ||
          lower === "cookie" ||
          lower === "user-agent" ||
          lower === "authorization" ||
          lower === "accept" ||
          lower.startsWith("sec-ch-ua")
        ) {
          upsertHeader(k, inject[k]);
        }
      }

      // If no Origin was captured but Referer is cross-origin to the CDN URL, synthesize Origin from Referer
      // ONLY when the CDN is cross-origin (matching browser XHR/fetch CORS behavior expected by HLS CDNs)
      const hasOriginNow = reqHeaders.some((h) => h.name.toLowerCase() === "origin");
      const refHeader = reqHeaders.find((h) => h.name.toLowerCase() === "referer");
      if (!hasOriginNow && refHeader && refHeader.value) {
        const refOrigin = extractUrlOrigin(refHeader.value);
        const targetOrigin = extractUrlOrigin(url);
        if (refOrigin && targetOrigin && refOrigin !== targetOrigin) {
          upsertHeader("Origin", refOrigin);
        }
      }

      return headersModified ? { requestHeaders: reqHeaders } : {};
    }

    const chromeProfile = resolveChromeHeaderProfile(details);
    if (chromeProfile && reqHeaders.length > 0) {
      let hasUa = false;
      let hasChUa = false;
      let hasChMobile = false;
      let hasChPlatform = false;
      for (let i = 0; i < reqHeaders.length; i++) {
        const lowerName = reqHeaders[i].name.toLowerCase();
        if (lowerName === "user-agent") {
          reqHeaders[i] = { name: reqHeaders[i].name, value: chromeProfile.userAgent };
          hasUa = true;
        } else if (lowerName === "sec-ch-ua") {
          reqHeaders[i] = { name: reqHeaders[i].name, value: chromeProfile.secChUa };
          hasChUa = true;
        } else if (lowerName === "sec-ch-ua-mobile") {
          reqHeaders[i] = { name: reqHeaders[i].name, value: chromeProfile.secChUaMobile };
          hasChMobile = true;
        } else if (lowerName === "sec-ch-ua-platform") {
          reqHeaders[i] = { name: reqHeaders[i].name, value: chromeProfile.secChUaPlatform };
          hasChPlatform = true;
        }
      }
      if (!hasUa) reqHeaders.push({ name: "User-Agent", value: chromeProfile.userAgent });
      if (!hasChUa) reqHeaders.push({ name: "Sec-CH-UA", value: chromeProfile.secChUa });
      if (!hasChMobile) reqHeaders.push({ name: "Sec-CH-UA-Mobile", value: chromeProfile.secChUaMobile });
      if (!hasChPlatform) reqHeaders.push({ name: "Sec-CH-UA-Platform", value: chromeProfile.secChUaPlatform });
      const reqOriginForCh = extractUrlOrigin(url);
      if (reqOriginForCh && acceptChOrigins.has(reqOriginForCh)) {
        const fullList = '"Chromium";v="134.0.0.0", "Not:A-Brand";v="24.0.0.0", "Google Chrome";v="134.0.0.0"';
        const extraCh = {
          "Sec-CH-UA-Full-Version-List": fullList,
          "Sec-CH-UA-Full-Version": '"134.0.0.0"',
          "Sec-CH-UA-Platform-Version": chromeProfile.useDesktop ? '"6.8.0"' : '"14.0.0"',
          "Sec-CH-UA-Model": chromeProfile.useDesktop ? '""' : '"K"',
          "Sec-CH-UA-Arch": chromeProfile.useDesktop ? '"x86"' : '"arm"',
          "Sec-CH-UA-Bitness": '"64"'
        };
        for (const hk of Object.keys(extraCh)) {
          if (!reqHeaders.some((h) => h.name.toLowerCase() === hk.toLowerCase())) {
            reqHeaders.push({ name: hk, value: extraCh[hk] });
          }
        }
      }
      headersModified = true;
    }

    const kind = classifyMediaUrl(url, "");
    const isAudioReq = isAudioOnlyMediaUrl(url, "");
    if (kind || isAudioReq || details.type === "media" || details.type === "xmlhttprequest" || details.type === "other") {
      const captured = {};
      for (const h of reqHeaders) {
        const name = h.name.toLowerCase();
        if (
          name === "referer" ||
          name === "user-agent" ||
          name === "cookie" ||
          name === "origin" ||
          name === "authorization" ||
          name === "accept" ||
          name.startsWith("sec-ch-ua")
        ) {
          captured[h.name] = h.value;
        }
      }
      if (Object.keys(captured).length > 0) {
        recentHeaders.set(url, captured);
        const cleanReqUrl = stripRangeQueryParams(url);
        if (cleanReqUrl !== url) {
          recentHeaders.set(cleanReqUrl, captured);
        }
        while (recentHeaders.size > 1200) {
          const firstKey = recentHeaders.keys().next().value;
          recentHeaders.delete(firstKey);
        }
        const reqOrigin = extractUrlOrigin(url);
        if (reqOrigin && (kind || isAudioReq || isMediaSegmentUrl(url))) {
          const prevOriginHdrs = recentOriginHeaders.get(reqOrigin) || {};
          recentOriginHeaders.set(reqOrigin, Object.assign({}, prevOriginHdrs, captured));
          while (recentOriginHeaders.size > 200) {
            const firstOrigin = recentOriginHeaders.keys().next().value;
            recentOriginHeaders.delete(firstOrigin);
          }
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
    return headersModified ? { requestHeaders: reqHeaders } : {};
  },
  { urls: ["<all_urls>"] },
  ["blocking", "requestHeaders"]
);

// 3. Detect media from HTTP response headers (Content-Type, Content-Length & Content-Range)
browser.webRequest.onHeadersReceived.addListener(
  (details) => {
    const url = details.url || "";
    let contentType = "";
    let contentLength = -1;
    let totalRangeSize = -1;
    for (const h of details.responseHeaders || []) {
      const name = h.name.toLowerCase();
      if (name === "content-type") contentType = h.value || "";
      if (name === "content-length") contentLength = parseInt(h.value || "-1", 10);
      if (name === "content-range") {
        // e.g. "bytes 0-314572/45123456" -> extract total size 45123456
        const m = String(h.value || "").match(/\/(\d+)\s*$/);
        if (m) totalRangeSize = parseInt(m[1], 10);
      }
      if (name === "accept-ch" && h.value) {
        const chOrigin = extractUrlOrigin(url);
        if (chOrigin) {
          acceptChOrigins.add(chOrigin);
          if (acceptChOrigins.size > 150) {
            acceptChOrigins.delete(acceptChOrigins.values().next().value);
          }
        }
      }
    }
    const effectiveSize = totalRangeSize > 0 ? totalRangeSize : contentLength;
    const hasContentRange = totalRangeSize > 0;
    const cleanUrl = stripRangeQueryParams(url);
    if (contentType) {
      recentContentTypes.set(url, contentType);
      if (cleanUrl !== url) recentContentTypes.set(cleanUrl, contentType);
      if (recentContentTypes.size > 800) {
        const firstKey = recentContentTypes.keys().next().value;
        recentContentTypes.delete(firstKey);
      }
    }
    if (cleanUrl !== url && recentHeaders.has(url) && !recentHeaders.has(cleanUrl)) {
      recentHeaders.set(cleanUrl, recentHeaders.get(url));
    }
    const tabIdNum = typeof details.tabId === "number" ? details.tabId : -1;
    const frameIdNum = typeof details.frameId === "number" ? details.frameId : 0;

    // Track split audio-only streams and audio HLS playlists so they can be paired with split video-only tracks
    const isAudioPl = /\.m3u8(\?|$|#)/i.test(cleanUrl) && isAudioOnlyPlaylist(cleanUrl);
    if (isAudioPl || (isAudioOnlyMediaUrl(cleanUrl, contentType) && !isMediaSegmentUrl(cleanUrl))) {
      if (isAudioPl || effectiveSize < 0 || effectiveSize >= 4 * 1024) {
        recordTabRecentAudio(tabIdNum, frameIdNum, {
          url: cleanUrl,
          contentType: contentType,
          sizeBytes: effectiveSize,
          detectedAt: Date.now()
        });
      }
    }

    const kind = classifyMediaUrl(cleanUrl, contentType, details.type || "", effectiveSize, hasContentRange);
    if (kind) {
      // Ignore tiny beacons (< 100 KB total) unless HLS/DASH
      if (kind === "VIDEO" && effectiveSize > 0 && effectiveSize < 100 * 1024) {
        return {};
      }
      reportMedia(
        cleanUrl,
        kind,
        contentType,
        effectiveSize,
        details.documentUrl || details.originUrl || "",
        true,
        "",
        "",
        tabIdNum,
        frameIdNum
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
        const frameId = (cPort.sender && typeof cPort.sender.frameId === "number") ? cPort.sender.frameId : 0;
        const isTopFrame = frameId === 0;
        if (pendingDebugSession && (!msg.debugReqId || msg.debugReqId === pendingDebugSession.reqId)) {
          pendingDebugSession.results.push({
            frameId: frameId,
            isTopFrame: isTopFrame,
            report: msg.report
          });
          if (pendingDebugSession.results.length >= pendingDebugSession.expected) {
            pendingDebugSession.finalize();
          }
        } else if (isTopFrame) {
          postToNative({ type: "debugSiteResult", report: msg.report });
        }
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

  const isActiveTab = !sender || !sender.tab || sender.tab.active !== false;

  if (msg.type === "pageUrlChanged" && msg.url && isTopFrame && isActiveTab) {
    postToNative({
      type: "pageUrlChanged",
      url: msg.url,
      title: msg.title || ""
    });
  } else if (msg.type === "pageFullscreenChange" && isTopFrame && isActiveTab) {
    postToNative({
      type: "pageFullscreenChange",
      fullScreen: !!msg.fullScreen,
      pageUrl: msg.pageUrl || senderUrl || ""
    });
  } else if (msg.type === "pageThumbnail" && msg.url && tabId >= 0) {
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
  } else if (msg.type === "directVideoDownload" || msg.type === "addToPlaylistRequest") {
    const isPlaylist = msg.type === "addToPlaylistRequest";
    const nativeType = isPlaylist ? "addToPlaylistRequest" : "directDownloadRequest";
    const notFoundType = isPlaylist ? "addToPlaylistNotFound" : "directDownloadNotFound";
    const rawDirect = (msg.url && (msg.url.startsWith("http://") || msg.url.startsWith("https://"))) ? msg.url : "";
    const cleanDirect = rawDirect ? stripRangeQueryParams(rawDirect) : "";
    const directCt = cleanDirect ? (recentContentTypes.get(cleanDirect) || recentContentTypes.get(rawDirect) || "") : "";
    const validDirect = cleanDirect && !isAudioOnlyMediaUrl(cleanDirect, directCt) && !isMediaSegmentUrl(cleanDirect)
      ? cleanDirect
      : "";
    const cleanAudio =
      (msg.boundAudioUrl && (msg.boundAudioUrl.startsWith("http://") || msg.boundAudioUrl.startsWith("https://")))
        ? stripRangeQueryParams(msg.boundAudioUrl)
        : "";
    const resolvedThumb = msg.poster || (tabId >= 0 ? tabThumbnails.get(tabId) : "") || "";
    const durationMs = (typeof msg.durationMs === "number" && isFinite(msg.durationMs) && msg.durationMs > 0)
      ? Math.round(msg.durationMs)
      : 0;
    if (validDirect) {
      const kind = classifyMediaUrl(validDirect, directCt) || "VIDEO";
      const hdrs = recentHeaders.get(validDirect) || recentHeaders.get(rawDirect) || {};
      const boundAudioSegs = Array.isArray(msg.boundAudioSegmentUrls) ? msg.boundAudioSegmentUrls : [];
      let resolvedAudio = cleanAudio && cleanAudio !== validDirect ? cleanAudio : "";
      if (!resolvedAudio && boundAudioSegs.length === 0 && kind === "VIDEO") {
        if (msg.boundVideoIsVideoOnly) {
          const manifest = findMatchingManifestForVideoOnlyTrack(tabId, frameId, validDirect, msg);
          if (manifest && manifest.url) {
            postToNative({
              type: nativeType,
              url: manifest.url,
              audioUrl: manifest.audioUrl || "",
              videoSegmentUrls: manifest.videoSegmentUrls || [],
              audioSegmentUrls: manifest.audioSegmentUrls || [],
              kind: manifest.kind || "HLS",
              contentType: manifest.contentType || "",
              sizeBytes: manifest.sizeBytes || -1,
              durationMs: durationMs,
              pageUrl: msg.pageUrl || manifest.pageUrl || senderUrl || "",
              headers: manifest.headers || hdrs || {},
              qualityLabel: msg.qualityLabel || manifest.qualityLabel || "",
              thumbnailUrl: resolvedThumb || manifest.thumbnailUrl || "",
              title: msg.title || ""
            });
            return;
          }
        }
        resolvedAudio = correlateAudioForVideo(tabId, frameId, validDirect, msg);
      }
      postToNative({
        type: nativeType,
        url: validDirect,
        audioUrl: resolvedAudio,
        audioSegmentUrls: boundAudioSegs,
        kind: kind,
        contentType: directCt,
        sizeBytes: -1,
        durationMs: durationMs,
        pageUrl: msg.pageUrl || senderUrl || hdrs.Referer || "",
        headers: hdrs,
        qualityLabel: msg.qualityLabel || "",
        thumbnailUrl: resolvedThumb,
        title: msg.title || ""
      });
    } else {
      // Blob/MSE player: correlate the specific video element against exact bound tracks or recent captured manifests
      const matched = resolveBestStreamForVideo(tabId, frameId, msg);
      if (matched && matched.url) {
        postToNative({
          type: nativeType,
          url: matched.url,
          audioUrl: matched.audioUrl || "",
          videoSegmentUrls: matched.videoSegmentUrls || [],
          audioSegmentUrls: matched.audioSegmentUrls || [],
          kind: matched.kind || "HLS",
          contentType: matched.contentType || "",
          sizeBytes: matched.sizeBytes || -1,
          durationMs: durationMs,
          pageUrl: msg.pageUrl || matched.pageUrl || senderUrl || "",
          headers: matched.headers || {},
          qualityLabel: msg.qualityLabel || matched.qualityLabel || "",
          thumbnailUrl: resolvedThumb || matched.thumbnailUrl || "",
          title: msg.title || ""
        });
      } else {
        postToNative({
          type: notFoundType,
          title: msg.title || ""
        });
      }
    }
  } else if (msg.type === "popupVideoRequest") {
    const directUrl = (msg.url && (msg.url.startsWith("http://") || msg.url.startsWith("https://"))) ? msg.url : "";
    const startMs = typeof msg.startPositionMs === "number" ? msg.startPositionMs : 0;
    const startExpanded = !!msg.startExpanded;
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
        startPositionMs: startMs,
        startExpanded: startExpanded
      });
    } else {
      const matched = resolveBestStreamForVideo(tabId, frameId, msg);
      if (matched && matched.url) {
        postToNative({
          type: "popupVideoPlayer",
          url: matched.url,
          kind: matched.kind || "HLS",
          pageUrl: matched.pageUrl || msg.pageUrl || senderUrl || "",
          headers: matched.headers || {},
          title: msg.title || "Video",
          startPositionMs: startMs,
          startExpanded: startExpanded
        });
      } else {
        postToNative({
          type: "popupVideoNotFound",
          title: msg.title || "Video"
        });
      }
    }
  } else if (msg.type === "externalPlayerGateDetected") {
    if (isActiveTab) {
      postToNative({
        type: "externalPlayerGateDetected",
        pageUrl: msg.pageUrl || (tabId >= 0 ? tabTopUrls.get(tabId) : "") || senderUrl || "",
        reason: msg.reason || "Site requested another app or video player"
      });
    }
  } else if (msg.type === "pageVideoPlaying") {
    postToNative({ type: "pageVideoPlaying" });
  } else if (msg.type === "blankContextMenu") {
    postToNative({
      type: "blankContextMenu",
      pageUrl: msg.pageUrl || senderUrl || "",
      pageTitle: msg.pageTitle || ""
    });
  }
});
