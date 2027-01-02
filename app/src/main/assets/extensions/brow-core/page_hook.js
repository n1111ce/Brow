// Brow Page-World Media Binding Hook (v2)
// Tracks exact object-identity bindings between fetched HTTP(S) media URLs, HTTP range/status/MIME
// facts, container box headers (MP4/fMP4/WebM/MPEG-TS), track-typed SourceBuffers (video vs audio),
// and <video> elements.
(function () {
  if (window.__browMediaHookInstalled) return;
  window.__browMediaHookInstalled = true;

  // 0. Synchronous Chrome JS environment compatibility shim when Chrome UA mode is active on this session
  try {
    const ua = (typeof navigator !== "undefined" && navigator.userAgent) ? navigator.userAgent : "";
    if (ua.indexOf("Chrome/") !== -1 && ua.indexOf("Firefox/") === -1) {
      const isMobile = ua.indexOf("Mobile") !== -1 || ua.indexOf("Android") !== -1;
      const isWindows = ua.indexOf("Windows") !== -1;
      const platformName = isMobile ? "Android" : (isWindows ? "Windows" : "Linux");
      const navPlatformValue = isMobile ? "Linux armv81" : (isWindows ? "Win32" : "Linux x86_64");
      const navProto = Object.getPrototypeOf(navigator);
      if (navProto) {
        Object.defineProperty(navProto, "vendor", {
          configurable: true,
          enumerable: true,
          get: function () { return "Google Inc."; }
        });
        Object.defineProperty(navProto, "productSub", {
          configurable: true,
          enumerable: true,
          get: function () { return "20030107"; }
        });
        Object.defineProperty(navProto, "platform", {
          configurable: true,
          enumerable: true,
          get: function () { return navPlatformValue; }
        });
        try { delete navProto.oscpu; } catch (e) {}
        try { delete navProto.buildID; } catch (e) {}
        try { delete navProto.taintEnabled; } catch (e) {}
        if (!("userAgentData" in navigator)) {
          const brands = [
            { brand: "Chromium", version: "134" },
            { brand: "Not:A-Brand", version: "24" },
            { brand: "Google Chrome", version: "134" }
          ];
          const uaData = {
            brands: brands,
            mobile: isMobile,
            platform: platformName,
            toJSON: function () {
              return { brands: brands, mobile: isMobile, platform: platformName };
            },
            getHighEntropyValues: function (hints) {
              const out = {
                brands: brands,
                mobile: isMobile,
                platform: platformName
              };
              if (Array.isArray(hints)) {
                if (hints.indexOf("architecture") !== -1) out.architecture = isMobile ? "arm" : "x86";
                if (hints.indexOf("bitness") !== -1) out.bitness = "64";
                if (hints.indexOf("model") !== -1) out.model = isMobile ? "K" : "";
                if (hints.indexOf("platformVersion") !== -1) out.platformVersion = isMobile ? "14.0.0" : (isWindows ? "15.0.0" : "6.8.0");
                if (hints.indexOf("uaFullVersion") !== -1) out.uaFullVersion = "134.0.0.0";
                if (hints.indexOf("fullVersionList") !== -1) {
                  out.fullVersionList = [
                    { brand: "Chromium", version: "134.0.0.0" },
                    { brand: "Not:A-Brand", version: "24.0.0.0" },
                    { brand: "Google Chrome", version: "134.0.0.0" }
                  ];
                }
              }
              return Promise.resolve(out);
            }
          };
          Object.defineProperty(navProto, "userAgentData", {
            configurable: true,
            enumerable: true,
            get: function () { return uaData; }
          });
        }
      }
      try { delete window.InstallTrigger; } catch (e) {}
      try { delete window.netscape; } catch (e) {}
      if (window.Window && window.Window.prototype) {
        try { delete window.Window.prototype.InstallTrigger; } catch (e) {}
        try { delete window.Window.prototype.mozInnerScreenX; } catch (e) {}
        try { delete window.Window.prototype.mozInnerScreenY; } catch (e) {}
        try { delete window.Window.prototype.mozPaintCount; } catch (e) {}
      }
      const stripMozStyle = function (proto) {
        if (!proto) return;
        try {
          const names = Object.getOwnPropertyNames(proto);
          for (let i = 0; i < names.length; i++) {
            const n = names[i];
            if (n.indexOf("Moz") === 0 || n.indexOf("moz") === 0 || n.indexOf("-moz-") === 0) {
              try { delete proto[n]; } catch (e) {}
            }
          }
        } catch (e) {}
      };
      stripMozStyle(window.CSS2Properties && window.CSS2Properties.prototype);
      stripMozStyle(window.CSSStyleDeclaration && window.CSSStyleDeclaration.prototype);
      if (typeof window.chrome === "undefined") {
        Object.defineProperty(window, "chrome", {
          configurable: true,
          enumerable: true,
          writable: true,
          value: {
            app: {
              isInstalled: false,
              InstallState: { DISABLED: "disabled", INSTALLED: "installed", NOT_INSTALLED: "not_installed" },
              RunningState: { CANNOT_RUN: "cannot_run", READY_TO_RUN: "ready_to_run", RUNNING: "running" }
            },
            runtime: {},
            csi: function () { return {}; },
            loadTimes: function () { return {}; }
          }
        });
      }
    }
  } catch (e) {}

  const responseToMeta = new WeakMap();     // Response -> SourceMeta
  const streamToMeta = new WeakMap();       // ReadableStream -> SourceMeta
  const readerToMeta = new WeakMap();       // ReadableStreamDefaultReader -> SourceMeta
  const blobToMeta = new WeakMap();         // Blob -> SourceMeta
  const bufferToMeta = new WeakMap();       // ArrayBuffer -> SourceMeta
  const xhrToInfo = new WeakMap();          // XMLHttpRequest -> { reqUrl, hadRangeHeader }
  const sbToState = new WeakMap();          // SourceBuffer -> SbState
  const msToSourceBuffers = new WeakMap();  // MediaSource -> Set<SourceBuffer>
  const blobUrlToMeta = new Map();          // "blob:..." -> SourceMeta
  const blobUrlToMediaSource = new Map();   // "blob:..." -> MediaSource

  const RANGE_QUERY_KEYS = ["range", "bytestart", "byteend", "bytes"];

  function normalizeHttpUrl(raw) {
    if (!raw || typeof raw !== "string") return "";
    const trimmed = raw.trim();
    if (!trimmed) return "";
    try {
      const abs = new URL(trimmed, location.href).href;
      if (abs.startsWith("http://") || abs.startsWith("https://")) return abs;
    } catch (e) {}
    return "";
  }

  function hasRangeQueryParam(urlStr) {
    try {
      const u = new URL(urlStr);
      for (let i = 0; i < RANGE_QUERY_KEYS.length; i++) {
        if (u.searchParams.has(RANGE_QUERY_KEYS[i])) return true;
      }
    } catch (e) {}
    return false;
  }

  function stripRangeParams(urlStr) {
    try {
      const u = new URL(urlStr);
      let changed = false;
      for (let i = 0; i < RANGE_QUERY_KEYS.length; i++) {
        const k = RANGE_QUERY_KEYS[i];
        if (u.searchParams.has(k)) {
          u.searchParams.delete(k);
          changed = true;
        }
      }
      return changed ? u.href : urlStr;
    } catch (e) {
      return urlStr;
    }
  }

  function hasRangeHeaderInInit(input, init) {
    try {
      if (input && typeof Headers !== "undefined" && input.headers instanceof Headers) {
        if (input.headers.has("range")) return true;
      }
      const hdrs = init && init.headers;
      if (!hdrs) return false;
      if (typeof Headers !== "undefined" && hdrs instanceof Headers) {
        return hdrs.has("range");
      }
      if (Array.isArray(hdrs)) {
        for (let i = 0; i < hdrs.length; i++) {
          if (hdrs[i] && String(hdrs[i][0] || "").toLowerCase() === "range") return true;
        }
        return false;
      }
      if (typeof hdrs === "object") {
        const keys = Object.keys(hdrs);
        for (let i = 0; i < keys.length; i++) {
          if (keys[i].toLowerCase() === "range") return true;
        }
      }
    } catch (e) {}
    return false;
  }

  function decodeEfgHasAudio(urlStr) {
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

  function isAudioOnlyMeta(meta) {
    if (!meta) return false;
    const ct = (meta.contentType || "").toLowerCase();
    if (ct.startsWith("audio/")) return true;
    const u = (meta.rawUrl || "").toLowerCase();
    if (/(\.m4a|\.aac|\.mp3|\.ogg|\.opus|\.wav)(\?|$|#)/i.test(u)) return true;
    if (/[?&](mime|mime_type)=audio/i.test(u)) return true;
    if (/(?:\/|_|-)(audio|sound)(?:\/|_|-|\d|\.)/i.test(u)) return true;
    if (decodeEfgHasAudio(meta.rawUrl || "")) return true;
    return false;
  }

  function isExplicitMultiFileSegmentUrl(urlStr) {
    const lower = (urlStr || "").toLowerCase();
    if (/[?&](mime|mime_type)=(video|audio)/i.test(lower)) return false;
    return (
      /(\.ts|\.m4s|\.f4f|\.cmfv|\.cmfa|\.vtt)(\?|$|#)/i.test(lower) ||
      /(?:\/|_|-)(init|header|seg|segment|chunk|frag|fragment|part|slice|media_)\d*\.(mp4|m4v|m4a|aac|webm)(\?|$|#)/i.test(lower) ||
      /\/(seg|chunk|frag)[-_]?\d+/i.test(lower) ||
      /[?&](sq|seg|segment|part)=\d+/i.test(lower)
    );
  }

  function trimMap(map, maxSize) {
    if (map.size <= maxSize) return;
    const firstKey = map.keys().next().value;
    if (firstKey !== undefined) map.delete(firstKey);
  }

  // Authoritative videoCleanUrl -> audioCleanUrl mapping extracted from ISO/IEC 23009-1
  // inline MPEG-DASH <MPD> XML payloads embedded in SPA JSON/GraphQL/API responses or <script> tags.
  const inlineDashVideoToAudio = new Map();

  function parseInlineMpdXml(mpdXml) {
    try {
      if (!mpdXml || mpdXml.indexOf("<MPD") === -1) return;
      const doc = new DOMParser().parseFromString(mpdXml, "text/xml");
      if (!doc || doc.getElementsByTagName("parsererror").length > 0) return;
      const periods = doc.getElementsByTagName("Period");
      const containers = periods && periods.length > 0 ? Array.from(periods) : [doc.documentElement];
      for (let pi = 0; pi < containers.length; pi++) {
        const periodEl = containers[pi];
        if (!periodEl) continue;
        const adaptSets = periodEl.getElementsByTagName("AdaptationSet");
        const videoUrls = [];
        let bestAudioUrl = "";
        let bestAudioBw = -1;

        for (let ai = 0; ai < adaptSets.length; ai++) {
          const aset = adaptSets[ai];
          const aMime = (aset.getAttribute("mimeType") || "").toLowerCase();
          const aContent = (aset.getAttribute("contentType") || "").toLowerCase();
          const aCodecs = (aset.getAttribute("codecs") || "").toLowerCase();
          const reps = aset.getElementsByTagName("Representation");

          for (let ri = 0; ri < reps.length; ri++) {
            const rep = reps[ri];
            const rMime = (rep.getAttribute("mimeType") || aMime).toLowerCase();
            const rCodecs = (rep.getAttribute("codecs") || aCodecs).toLowerCase();
            const rWidth = parseInt(rep.getAttribute("width") || aset.getAttribute("width") || "0", 10) || 0;
            const rHeight = parseInt(rep.getAttribute("height") || aset.getAttribute("height") || "0", 10) || 0;
            const rBw = parseInt(rep.getAttribute("bandwidth") || "0", 10) || 0;
            const hasSamplingRate = !!(rep.getAttribute("audioSamplingRate") || aset.getAttribute("audioSamplingRate"));

            const baseEl = rep.getElementsByTagName("BaseURL")[0] || aset.getElementsByTagName("BaseURL")[0];
            const rawBase = baseEl && baseEl.textContent ? baseEl.textContent.trim() : "";
            const normUrl = normalizeHttpUrl(rawBase);
            if (!normUrl) continue;
            const clean = stripRangeParams(normUrl);

            const isAudio =
              rMime.startsWith("audio/") ||
              aContent === "audio" ||
              hasSamplingRate ||
              (rWidth === 0 && rHeight === 0 && /(mp4a|opus|vorbis|flac|ac-3|ec-3)/.test(rCodecs));
            const isVideo =
              !isAudio &&
              (rMime.startsWith("video/") || aContent === "video" || rWidth > 0 || rHeight > 0);

            if (isAudio) {
              if (rBw >= bestAudioBw) {
                bestAudioBw = rBw;
                bestAudioUrl = clean;
              }
            } else if (isVideo) {
              videoUrls.push(clean);
            }
          }
        }

        if (bestAudioUrl && videoUrls.length > 0) {
          for (let vi = 0; vi < videoUrls.length; vi++) {
            const vClean = videoUrls[vi];
            if (vClean && vClean !== bestAudioUrl) {
              inlineDashVideoToAudio.set(vClean, bestAudioUrl);
              trimMap(inlineDashVideoToAudio, 500);
            }
          }
        }
      }
    } catch (e) {}
  }

  function scanTextForInlineMpd(rawText) {
    try {
      if (!rawText || typeof rawText !== "string" || rawText.length < 40) return;
      const hasRawMpd = rawText.indexOf("<MPD") !== -1;
      const hasEscMpd = !hasRawMpd && (rawText.indexOf("\\u003cMPD") !== -1 || rawText.indexOf("\\u003CMPD") !== -1);
      if (!hasRawMpd && !hasEscMpd) return;

      // Fast path: raw XML response (e.g. direct .mpd fetch)
      const trimmed = rawText.trimStart();
      if (trimmed.startsWith("<?xml") || trimmed.startsWith("<MPD")) {
        parseInlineMpdXml(trimmed);
        return;
      }

      // Embedded inside JSON / HTML script payload: match each JSON-encoded or raw <MPD...MPD> block
      let normalized = rawText;
      if (hasEscMpd) {
        normalized = normalized
          .replace(/\\u003[cC]/g, "<")
          .replace(/\\u003[eE]/g, ">")
          .replace(/\\u0026/g, "&");
      }
      const mpdRegex = /<MPD[\s\S]{20,60000}?<\/MPD>/g;
      let match;
      let count = 0;
      while ((match = mpdRegex.exec(normalized)) !== null && count < 40) {
        count++;
        let xml = match[0];
        if (xml.indexOf('\\"') !== -1 || xml.indexOf("\\/") !== -1 || xml.indexOf("\\n") !== -1) {
          xml = xml
            .replace(/\\"/g, '"')
            .replace(/\\\//g, "/")
            .replace(/\\n/g, "\n")
            .replace(/\\r/g, "")
            .replace(/\\t/g, " ")
            .replace(/\\u0026/g, "&")
            .replace(/\\u003[cC]/g, "<")
            .replace(/\\u003[eE]/g, ">");
        }
        parseInlineMpdXml(xml);
      }
    } catch (e) {}
  }

  function scanJsonObjectForInlineMpd(obj, depth) {
    if (!obj || depth > 10) return;
    if (typeof obj === "string") {
      if (obj.indexOf("<MPD") !== -1 || obj.indexOf("\\u003cMPD") !== -1) {
        scanTextForInlineMpd(obj);
      }
      return;
    }
    if (Array.isArray(obj)) {
      const lim = Math.min(obj.length, 80);
      for (let i = 0; i < lim; i++) {
        scanJsonObjectForInlineMpd(obj[i], depth + 1);
      }
      return;
    }
    if (typeof obj === "object") {
      const keys = Object.keys(obj);
      const lim = Math.min(keys.length, 60);
      for (let i = 0; i < lim; i++) {
        scanJsonObjectForInlineMpd(obj[keys[i]], depth + 1);
      }
    }
  }

  // Scan initial SSR <script> payloads once after DOM parse
  function scanInitialScriptsForInlineMpd() {
    try {
      const scripts = document.querySelectorAll("script");
      for (let i = 0; i < scripts.length; i++) {
        const txt = scripts[i] && scripts[i].textContent;
        if (txt && (txt.indexOf("<MPD") !== -1 || txt.indexOf("\\u003cMPD") !== -1)) {
          scanTextForInlineMpd(txt);
        }
      }
    } catch (e) {}
  }
  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", scanInitialScriptsForInlineMpd, { once: true });
  } else {
    setTimeout(scanInitialScriptsForInlineMpd, 0);
  }

  function toUint8View(data) {
    if (!data) return null;
    if (data instanceof Uint8Array) return data;
    if (data instanceof ArrayBuffer) return new Uint8Array(data);
    if (ArrayBuffer.isView(data) && data.buffer) {
      return new Uint8Array(data.buffer, data.byteOffset || 0, data.byteLength);
    }
    return null;
  }

  // Inspect actual container magic bytes / ISO-BMFF boxes to distinguish init segments,
  // media fragments (.m4s / .ts / WebM clusters), and standalone containers with media payload.
  function inspectBufferKind(data) {
    const u8 = toUint8View(data);
    if (!u8 || u8.byteLength < 8) return "unknown";
    const len = u8.byteLength;

    // 1. MPEG-TS (0x47 sync byte at 0 and 188)
    if (u8[0] === 0x47 && (len < 189 || u8[188] === 0x47)) {
      return "mpegts_segment";
    }

    // 2. WebM / Matroska
    if (u8[0] === 0x1F && u8[1] === 0x43 && u8[2] === 0xB6 && u8[3] === 0x75) {
      return "webm_media_segment";
    }
    if (u8[0] === 0x1A && u8[1] === 0x45 && u8[2] === 0xDF && u8[3] === 0xA3) {
      let hasCluster = false;
      const scanLim = Math.min(len - 4, 16384);
      for (let i = 4; i <= scanLim; i++) {
        if (u8[i] === 0x1F && u8[i + 1] === 0x43 && u8[i + 2] === 0xB6 && u8[i + 3] === 0x75) {
          hasCluster = true;
          break;
        }
      }
      if (!hasCluster && len < 16384) return "webm_init_segment";
      return "container_with_media";
    }

    // 3. ISO-BMFF (MP4 / fMP4) top-level box walk
    let offset = 0;
    let hasFtyp = false;
    let hasMoov = false;
    let hasStyp = false;
    let hasMoof = false;
    let hasMdat = false;
    let mdatPayload = 0;
    let boxesParsed = 0;

    while (offset + 8 <= len && boxesParsed < 16) {
      const size32 =
        ((u8[offset] << 24) >>> 0) +
        ((u8[offset + 1] << 16) | (u8[offset + 2] << 8) | u8[offset + 3]);
      const c0 = u8[offset + 4];
      const c1 = u8[offset + 5];
      const c2 = u8[offset + 6];
      const c3 = u8[offset + 7];
      if (
        c0 < 0x20 || c0 > 0x7E ||
        c1 < 0x20 || c1 > 0x7E ||
        c2 < 0x20 || c2 > 0x7E ||
        c3 < 0x20 || c3 > 0x7E
      ) {
        break;
      }
      const type = String.fromCharCode(c0, c1, c2, c3);
      boxesParsed++;
      let boxSize = size32;
      let headerSize = 8;
      if (size32 === 1) {
        if (offset + 16 > len) break;
        const hi =
          ((u8[offset + 8] << 24) >>> 0) +
          ((u8[offset + 9] << 16) | (u8[offset + 10] << 8) | u8[offset + 11]);
        const lo =
          ((u8[offset + 12] << 24) >>> 0) +
          ((u8[offset + 13] << 16) | (u8[offset + 14] << 8) | u8[offset + 15]);
        boxSize = hi * 4294967296 + lo;
        headerSize = 16;
      } else if (size32 === 0) {
        boxSize = len - offset;
      }

      if (type === "ftyp") hasFtyp = true;
      else if (type === "moov") hasMoov = true;
      else if (type === "styp") hasStyp = true;
      else if (type === "moof") hasMoof = true;
      else if (type === "mdat") {
        hasMdat = true;
        mdatPayload += Math.max(0, boxSize - headerSize);
      }

      if (boxSize < headerSize) break;
      offset += boxSize;
    }

    if ((hasStyp || hasMoof) && !hasFtyp) return "fmp4_media_segment";
    if (hasFtyp && hasMoov && (!hasMdat || mdatPayload <= 256)) return "fmp4_init_segment";
    if (hasFtyp && hasMdat && mdatPayload > 256) return "container_with_media";
    return "unknown";
  }

  function makeMeta(rawUrl, hadRangeHeader, isPartial206, contentType) {
    if (!rawUrl) return null;
    return {
      rawUrl: rawUrl,
      cleanUrl: stripRangeParams(rawUrl),
      hadRangeRequest: !!(hadRangeHeader || hasRangeQueryParam(rawUrl)),
      isPartial206: !!isPartial206,
      contentType: contentType || ""
    };
  }

  // 1. Hook window.fetch -> capture exact URL, Range header usage, 206 status, and Content-Type
  try {
    const origFetch = window.fetch;
    if (typeof origFetch === "function") {
      window.fetch = function (input, init) {
        let reqUrl = "";
        let hadRangeHdr = false;
        try {
          if (typeof input === "string") {
            reqUrl = normalizeHttpUrl(input);
          } else if (input && typeof input.url === "string") {
            reqUrl = normalizeHttpUrl(input.url);
          }
          hadRangeHdr = hasRangeHeaderInInit(input, init);
        } catch (e) {}
        const p = origFetch.apply(this, arguments);
        if (p && typeof p.then === "function") {
          p.then((resp) => {
            try {
              if (!resp) return;
              const finalUrl = normalizeHttpUrl(resp.url) || reqUrl;
              if (!finalUrl) return;
              const is206 =
                resp.status === 206 ||
                !!(resp.headers && typeof resp.headers.get === "function" && resp.headers.get("content-range"));
              const ct =
                (resp.headers && typeof resp.headers.get === "function" && resp.headers.get("content-type")) || "";
              const meta = makeMeta(finalUrl, hadRangeHdr, is206, ct);
              if (meta) responseToMeta.set(resp, meta);
            } catch (e) {}
          }).catch(() => {});
        }
        return p;
      };
    }
  } catch (e) {}

  // 2. Hook Response.prototype.blob / arrayBuffer / clone / body
  try {
    if (typeof Response !== "undefined" && Response.prototype) {
      function getRespMeta(resp) {
        const existing = responseToMeta.get(resp);
        if (existing) return existing;
        const u = normalizeHttpUrl(resp && resp.url);
        if (!u) return null;
        const ct = (resp.headers && typeof resp.headers.get === "function" && resp.headers.get("content-type")) || "";
        return makeMeta(u, false, resp.status === 206, ct);
      }

      const origBlob = Response.prototype.blob;
      if (typeof origBlob === "function") {
        Response.prototype.blob = function () {
          const meta = getRespMeta(this);
          const p = origBlob.apply(this, arguments);
          if (meta && p && typeof p.then === "function") {
            p.then((b) => {
              try { if (b) blobToMeta.set(b, meta); } catch (e) {}
            }).catch(() => {});
          }
          return p;
        };
      }

      const origAb = Response.prototype.arrayBuffer;
      if (typeof origAb === "function") {
        Response.prototype.arrayBuffer = function () {
          const meta = getRespMeta(this);
          const p = origAb.apply(this, arguments);
          if (meta && p && typeof p.then === "function") {
            p.then((ab) => {
              try { if (ab) bufferToMeta.set(ab, meta); } catch (e) {}
            }).catch(() => {});
          }
          return p;
        };
      }

      const origBytes = Response.prototype.bytes;
      if (typeof origBytes === "function") {
        Response.prototype.bytes = function () {
          const meta = getRespMeta(this);
          const p = origBytes.apply(this, arguments);
          if (meta && p && typeof p.then === "function") {
            p.then((u8) => {
              try {
                if (u8 && u8.buffer) bufferToMeta.set(u8.buffer, meta);
              } catch (e) {}
            }).catch(() => {});
          }
          return p;
        };
      }

      const origText = Response.prototype.text;
      if (typeof origText === "function") {
        Response.prototype.text = function () {
          const p = origText.apply(this, arguments);
          if (p && typeof p.then === "function") {
            p.then((txt) => {
              try { scanTextForInlineMpd(txt); } catch (e) {}
            }).catch(() => {});
          }
          return p;
        };
      }

      const origJson = Response.prototype.json;
      if (typeof origJson === "function") {
        Response.prototype.json = function () {
          const p = origJson.apply(this, arguments);
          if (p && typeof p.then === "function") {
            p.then((obj) => {
              try { scanJsonObjectForInlineMpd(obj, 0); } catch (e) {}
            }).catch(() => {});
          }
          return p;
        };
      }

      const origClone = Response.prototype.clone;
      if (typeof origClone === "function") {
        Response.prototype.clone = function () {
          const cloned = origClone.apply(this, arguments);
          try {
            const meta = getRespMeta(this);
            if (meta && cloned) responseToMeta.set(cloned, meta);
          } catch (e) {}
          return cloned;
        };
      }

      const bodyDesc = Object.getOwnPropertyDescriptor(Response.prototype, "body");
      if (bodyDesc && typeof bodyDesc.get === "function") {
        Object.defineProperty(Response.prototype, "body", {
          configurable: true,
          enumerable: bodyDesc.enumerable,
          get: function () {
            const stream = bodyDesc.get.call(this);
            try {
              const meta = getRespMeta(this);
              if (meta && stream) streamToMeta.set(stream, meta);
            } catch (e) {}
            return stream;
          }
        });
      }
    }
  } catch (e) {}

  // 3. Hook ReadableStream & Reader
  try {
    if (typeof ReadableStream !== "undefined" && ReadableStream.prototype) {
      const origGetReader = ReadableStream.prototype.getReader;
      if (typeof origGetReader === "function") {
        ReadableStream.prototype.getReader = function () {
          const reader = origGetReader.apply(this, arguments);
          try {
            const meta = streamToMeta.get(this);
            if (meta && reader) readerToMeta.set(reader, meta);
          } catch (e) {}
          return reader;
        };
      }
    }
    if (typeof ReadableStreamDefaultReader !== "undefined" && ReadableStreamDefaultReader.prototype) {
      const origRead = ReadableStreamDefaultReader.prototype.read;
      if (typeof origRead === "function") {
        ReadableStreamDefaultReader.prototype.read = function () {
          const meta = readerToMeta.get(this);
          const p = origRead.apply(this, arguments);
          if (meta && p && typeof p.then === "function") {
            p.then((res) => {
              try {
                if (res && res.value && res.value.buffer) {
                  bufferToMeta.set(res.value.buffer, meta);
                }
              } catch (e) {}
            }).catch(() => {});
          }
          return p;
        };
      }
    }
  } catch (e) {}

  // 4. Hook XMLHttpRequest (open, setRequestHeader, response)
  try {
    if (typeof XMLHttpRequest !== "undefined" && XMLHttpRequest.prototype) {
      const origOpen = XMLHttpRequest.prototype.open;
      if (typeof origOpen === "function") {
        XMLHttpRequest.prototype.open = function (method, url) {
          try {
            xhrToInfo.set(this, { reqUrl: normalizeHttpUrl(url), hadRangeHeader: false });
          } catch (e) {}
          return origOpen.apply(this, arguments);
        };
      }
      const origSetHdr = XMLHttpRequest.prototype.setRequestHeader;
      if (typeof origSetHdr === "function") {
        XMLHttpRequest.prototype.setRequestHeader = function (name, value) {
          try {
            if (name && String(name).toLowerCase() === "range") {
              const info = xhrToInfo.get(this);
              if (info) info.hadRangeHeader = true;
            }
          } catch (e) {}
          return origSetHdr.apply(this, arguments);
        };
      }
      const respDesc = Object.getOwnPropertyDescriptor(XMLHttpRequest.prototype, "response");
      if (respDesc && typeof respDesc.get === "function") {
        Object.defineProperty(XMLHttpRequest.prototype, "response", {
          configurable: true,
          enumerable: respDesc.enumerable,
          get: function () {
            const val = respDesc.get.call(this);
            try {
              if (typeof val === "string") {
                scanTextForInlineMpd(val);
              } else if (val && typeof val === "object") {
                const info = xhrToInfo.get(this);
                const finalUrl = normalizeHttpUrl(this.responseURL) || (info && info.reqUrl) || "";
                if (finalUrl) {
                  const is206 =
                    this.status === 206 ||
                    !!(typeof this.getResponseHeader === "function" && this.getResponseHeader("Content-Range"));
                  const ct =
                    (typeof this.getResponseHeader === "function" && this.getResponseHeader("Content-Type")) || "";
                  const meta = makeMeta(finalUrl, info && info.hadRangeHeader, is206, ct);
                  if (meta) {
                    if (val instanceof Blob) blobToMeta.set(val, meta);
                    else if (val instanceof ArrayBuffer) bufferToMeta.set(val, meta);
                  }
                }
                if (!(val instanceof Blob) && !(val instanceof ArrayBuffer) && this.responseType === "json") {
                  scanJsonObjectForInlineMpd(val, 0);
                }
              }
            } catch (e) {}
            return val;
          }
        });
      }
      const respTextDesc = Object.getOwnPropertyDescriptor(XMLHttpRequest.prototype, "responseText");
      if (respTextDesc && typeof respTextDesc.get === "function") {
        Object.defineProperty(XMLHttpRequest.prototype, "responseText", {
          configurable: true,
          enumerable: respTextDesc.enumerable,
          get: function () {
            const txt = respTextDesc.get.call(this);
            try {
              if (typeof txt === "string") scanTextForInlineMpd(txt);
            } catch (e) {}
            return txt;
          }
        });
      }
    }
  } catch (e) {}

  // 4b. Hook FileReader.prototype.readAsArrayBuffer so Blob -> FileReader -> ArrayBuffer keeps SourceMeta
  try {
    if (typeof FileReader !== "undefined" && FileReader.prototype) {
      const frToMeta = new WeakMap();
      const origReadAb = FileReader.prototype.readAsArrayBuffer;
      if (typeof origReadAb === "function") {
        FileReader.prototype.readAsArrayBuffer = function (blob) {
          try {
            const meta = blob ? blobToMeta.get(blob) : null;
            if (meta) frToMeta.set(this, meta);
          } catch (e) {}
          return origReadAb.apply(this, arguments);
        };
      }
      const frResultDesc = Object.getOwnPropertyDescriptor(FileReader.prototype, "result");
      if (frResultDesc && typeof frResultDesc.get === "function") {
        Object.defineProperty(FileReader.prototype, "result", {
          configurable: true,
          enumerable: frResultDesc.enumerable,
          get: function () {
            const val = frResultDesc.get.call(this);
            try {
              if (val instanceof ArrayBuffer) {
                const meta = frToMeta.get(this);
                if (meta && !bufferToMeta.has(val)) bufferToMeta.set(val, meta);
              }
            } catch (e) {}
            return val;
          }
        });
      }
    }
  } catch (e) {}

  // 5. Propagate SourceMeta across ArrayBuffer.slice, Uint8Array.{set,slice}, Blob.arrayBuffer, and new Blob(parts)
  try {
    const origSlice = ArrayBuffer.prototype.slice;
    if (typeof origSlice === "function") {
      ArrayBuffer.prototype.slice = function () {
        const sliced = origSlice.apply(this, arguments);
        try {
          const meta = bufferToMeta.get(this);
          if (meta && sliced) bufferToMeta.set(sliced, meta);
        } catch (e) {}
        return sliced;
      };
    }
  } catch (e) {}

  try {
    if (typeof Uint8Array !== "undefined" && Uint8Array.prototype) {
      const origU8Set = Uint8Array.prototype.set;
      if (typeof origU8Set === "function") {
        Uint8Array.prototype.set = function (src) {
          try {
            if (src && typeof src === "object" && this.buffer) {
              const meta = bufferToMeta.get(src) || (src.buffer ? bufferToMeta.get(src.buffer) : null);
              if (meta && !bufferToMeta.has(this.buffer)) {
                bufferToMeta.set(this.buffer, meta);
              }
            }
          } catch (e) {}
          return origU8Set.apply(this, arguments);
        };
      }
      const origU8Slice = Uint8Array.prototype.slice;
      if (typeof origU8Slice === "function") {
        Uint8Array.prototype.slice = function () {
          const sliced = origU8Slice.apply(this, arguments);
          try {
            const meta = this.buffer ? bufferToMeta.get(this.buffer) : null;
            if (meta && sliced && sliced.buffer) {
              bufferToMeta.set(sliced.buffer, meta);
            }
          } catch (e) {}
          return sliced;
        };
      }
    }
  } catch (e) {}

  try {
    if (typeof Blob !== "undefined" && Blob.prototype) {
      const origBlobAb = Blob.prototype.arrayBuffer;
      if (typeof origBlobAb === "function") {
        Blob.prototype.arrayBuffer = function () {
          const meta = blobToMeta.get(this);
          const p = origBlobAb.apply(this, arguments);
          if (meta && p && typeof p.then === "function") {
            p.then((ab) => {
              try { if (ab) bufferToMeta.set(ab, meta); } catch (e) {}
            }).catch(() => {});
          }
          return p;
        };
      }
      const OrigBlob = window.Blob;
      window.Blob = function (parts, options) {
        const b = arguments.length >= 2 ? new OrigBlob(parts, options) : new OrigBlob(parts);
        try {
          if (Array.isArray(parts)) {
            for (let i = 0; i < parts.length; i++) {
              const part = parts[i];
              if (!part || typeof part !== "object") continue;
              const meta =
                blobToMeta.get(part) ||
                bufferToMeta.get(part) ||
                (part.buffer ? bufferToMeta.get(part.buffer) : null);
              if (meta) {
                blobToMeta.set(b, meta);
                break;
              }
            }
          }
        } catch (e) {}
        return b;
      };
      window.Blob.prototype = OrigBlob.prototype;
      Object.setPrototypeOf(window.Blob, OrigBlob);
    }
  } catch (e) {}

  // 6. Hook URL.createObjectURL -> map blob: URL to exact SourceMeta or MediaSource
  try {
    if (typeof URL !== "undefined" && typeof URL.createObjectURL === "function") {
      const origCreateObjectURL = URL.createObjectURL;
      URL.createObjectURL = function (obj) {
        const blobUrl = origCreateObjectURL.apply(this, arguments);
        try {
          if (blobUrl && obj && typeof obj === "object") {
            if (typeof MediaSource !== "undefined" && obj instanceof MediaSource) {
              blobUrlToMediaSource.set(blobUrl, obj);
              trimMap(blobUrlToMediaSource, 120);
            } else {
              const meta = blobToMeta.get(obj);
              if (meta) {
                blobUrlToMeta.set(blobUrl, meta);
                trimMap(blobUrlToMeta, 120);
              }
            }
          }
        } catch (e) {}
        return blobUrl;
      };
    }
  } catch (e) {}

  // 7. Hook MediaSource.prototype.addSourceBuffer & SourceBuffer.prototype.{appendBuffer, remove}
  function classifySourceBufferRole(mimeType) {
    const lower = String(mimeType || "").toLowerCase();
    if (lower.startsWith("audio/")) return "audio";
    if (lower.startsWith("video/")) {
      const hasAudioCodec = /(mp4a|opus|vorbis|ac-3|ec-3|flac)/.test(lower);
      return hasAudioCodec ? "muxed" : "video";
    }
    return "unknown";
  }

  try {
    if (typeof MediaSource !== "undefined" && MediaSource.prototype) {
      const origAddSB = MediaSource.prototype.addSourceBuffer;
      if (typeof origAddSB === "function") {
        MediaSource.prototype.addSourceBuffer = function (mimeType) {
          const sb = origAddSB.apply(this, arguments);
          try {
            if (sb) {
              const role = classifySourceBufferRole(mimeType);
              sbToState.set(sb, {
                ms: this,
                role: role,
                mimeType: String(mimeType || ""),
                entries: [],
                pendingReset: false
              });
              let set = msToSourceBuffers.get(this);
              if (!set) {
                set = new Set();
                msToSourceBuffers.set(this, set);
              }
              set.add(sb);
            }
          } catch (e) {}
          return sb;
        };
      }
      const origRemoveSB = MediaSource.prototype.removeSourceBuffer;
      if (typeof origRemoveSB === "function") {
        MediaSource.prototype.removeSourceBuffer = function (sb) {
          try {
            const set = msToSourceBuffers.get(this);
            if (set && sb) set.delete(sb);
          } catch (e) {}
          return origRemoveSB.apply(this, arguments);
        };
      }
    }

    if (typeof SourceBuffer !== "undefined" && SourceBuffer.prototype) {
      const origRemove = SourceBuffer.prototype.remove;
      if (typeof origRemove === "function") {
        SourceBuffer.prototype.remove = function (start, end) {
          try {
            const st = sbToState.get(this);
            if (st && typeof start === "number" && start <= 0.5) {
              st.pendingReset = true;
            }
          } catch (e) {}
          return origRemove.apply(this, arguments);
        };
      }

      const origAppend = SourceBuffer.prototype.appendBuffer;
      if (typeof origAppend === "function") {
        SourceBuffer.prototype.appendBuffer = function (data) {
          try {
            const st = sbToState.get(this);
            if (st && data && typeof data === "object") {
              const meta =
                bufferToMeta.get(data) ||
                (data.buffer ? bufferToMeta.get(data.buffer) : null);
              const bufferKind = inspectBufferKind(data);

              // If the SourceBuffer was cleared from 0 and a brand-new stream/init arrives, drop stale clip entries
              if (
                st.pendingReset &&
                (bufferKind === "fmp4_init_segment" ||
                  bufferKind === "webm_init_segment" ||
                  bufferKind === "container_with_media")
              ) {
                const lastClean = st.entries.length > 0 ? st.entries[st.entries.length - 1].cleanUrl : "";
                if (!meta || meta.cleanUrl !== lastClean) {
                  st.entries = [];
                }
                st.pendingReset = false;
              }

              if (meta && meta.rawUrl) {
                st.entries.push({
                  rawUrl: meta.rawUrl,
                  cleanUrl: meta.cleanUrl,
                  hadRangeRequest: meta.hadRangeRequest,
                  isPartial206: meta.isPartial206,
                  contentType: meta.contentType,
                  bufferKind: bufferKind,
                  byteLength: data.byteLength || 0
                });
                if (st.entries.length > 160) {
                  st.entries.splice(0, st.entries.length - 160);
                }
              }
            }
          } catch (e) {}
          return origAppend.apply(this, arguments);
        };
      }
    }
  } catch (e) {}

  // Analyze recorded entries for a single logical track (video or audio) and determine whether
  // it is a Single-File Progressive/Byte-Ranged Track vs a Multi-File Segmented Stream.
  function analyzeTrackEntries(entries) {
    const result = { directUrl: "", rawDirectUrl: "", segmentUrls: [] };
    if (!entries || entries.length === 0) return result;

    // Group by cleanUrl in chronological order
    const cleanOrder = [];
    const byClean = new Map();
    for (let i = 0; i < entries.length; i++) {
      const e = entries[i];
      if (!e || !e.cleanUrl) continue;
      let grp = byClean.get(e.cleanUrl);
      if (!grp) {
        grp = {
          cleanUrl: e.cleanUrl,
          latestRawUrl: e.rawUrl,
          rawUrls: [],
          anyRange: false,
          anyContainerMedia: false,
          onlyInitOrSegmentKinds: true,
          explicitSegmentName: isExplicitMultiFileSegmentUrl(e.cleanUrl)
        };
        byClean.set(e.cleanUrl, grp);
        cleanOrder.push(grp);
      }
      grp.latestRawUrl = e.rawUrl;
      if (grp.rawUrls.indexOf(e.rawUrl) === -1 && grp.rawUrls.length < 40) {
        grp.rawUrls.push(e.rawUrl);
      }
      if (e.hadRangeRequest || e.isPartial206) grp.anyRange = true;
      if (e.bufferKind === "container_with_media") grp.anyContainerMedia = true;
      if (
        e.bufferKind !== "fmp4_init_segment" &&
        e.bufferKind !== "fmp4_media_segment" &&
        e.bufferKind !== "mpegts_segment" &&
        e.bufferKind !== "webm_init_segment" &&
        e.bufferKind !== "webm_media_segment"
      ) {
        grp.onlyInitOrSegmentKinds = false;
      }
    }

    if (cleanOrder.length === 0) return result;

    // Case 1: Byte-ranged single-file track (e.g. Instagram/FB Reels, YouTube, Reddit/Vimeo single-file DASH)
    // Even if recycled across clips without sb.remove(), the LATEST byte-ranged non-segment cleanUrl is the active clip's full track!
    for (let i = cleanOrder.length - 1; i >= 0; i--) {
      const g = cleanOrder[i];
      if (g.anyRange && !g.explicitSegmentName) {
        result.directUrl = g.cleanUrl;
        result.rawDirectUrl = g.latestRawUrl;
        return result;
      }
    }

    // Case 2: Single progressive/complete container file (1 cleanUrl, or the latest non-segment container
    // appended onto a recycled MediaSource without Range headers — common for short HTTP 200 audio tracks).
    if (cleanOrder.length === 1) {
      const only = cleanOrder[0];
      if (!only.explicitSegmentName && (only.anyContainerMedia || !only.onlyInitOrSegmentKinds || entries.length === 1)) {
        result.directUrl = only.cleanUrl;
        result.rawDirectUrl = only.latestRawUrl;
        return result;
      }
    } else {
      const latestGrp = cleanOrder[cleanOrder.length - 1];
      if (latestGrp && !latestGrp.explicitSegmentName && latestGrp.anyContainerMedia) {
        result.directUrl = latestGrp.cleanUrl;
        result.rawDirectUrl = latestGrp.latestRawUrl;
        return result;
      }
    }

    // Case 3: Multi-file segmented stream (HLS / DASH / JSON-segmented fMP4 or MPEG-TS)
    // Collect ordered raw segment URLs for the latest clip generation (resetting at the latest init segment!)
    let startIdx = 0;
    for (let i = entries.length - 1; i >= 1; i--) {
      const bk = entries[i].bufferKind;
      if (bk === "fmp4_init_segment" || bk === "webm_init_segment") {
        startIdx = i;
        break;
      }
    }
    for (let i = startIdx; i < entries.length; i++) {
      const u = entries[i].rawUrl;
      if (u && result.segmentUrls.indexOf(u) === -1 && result.segmentUrls.length < 160) {
        result.segmentUrls.push(u);
      }
    }
    return result;
  }

  function resolveAudioFromMediaElement(audioEl) {
    const out = { directUrl: "", segmentUrls: [] };
    if (!audioEl) return out;
    try {
      const aSrc = audioEl.currentSrc || audioEl.src || "";
      if (aSrc.startsWith("http://") || aSrc.startsWith("https://")) {
        out.directUrl = stripRangeParams(aSrc);
        return out;
      }
      if (aSrc.startsWith("blob:") && blobUrlToMeta.has(aSrc)) {
        const meta = blobUrlToMeta.get(aSrc);
        if (meta && meta.cleanUrl && !isExplicitMultiFileSegmentUrl(meta.cleanUrl)) {
          out.directUrl = meta.cleanUrl;
          return out;
        }
      }
      const ams =
        (aSrc.startsWith("blob:") ? blobUrlToMediaSource.get(aSrc) : null) ||
        (typeof MediaSource !== "undefined" && audioEl.srcObject instanceof MediaSource ? audioEl.srcObject : null);
      if (ams) {
        const sbs = msToSourceBuffers.get(ams);
        const aEntries = [];
        if (sbs) {
          sbs.forEach((sb) => {
            const st = sbToState.get(sb);
            if (!st || !st.entries.length) return;
            for (let i = 0; i < st.entries.length; i++) {
              aEntries.push(st.entries[i]);
            }
          });
        }
        const aAnalysis = analyzeTrackEntries(aEntries);
        out.directUrl = aAnalysis.directUrl;
        out.segmentUrls = aAnalysis.segmentUrls;
      }
    } catch (e) {}
    return out;
  }

  function findSyncedAudioElementForVideo(video) {
    try {
      const audios = document.querySelectorAll("audio");
      if (!audios || !audios.length) return null;
      const vDur = (typeof video.duration === "number" && isFinite(video.duration) && video.duration > 0) ? video.duration : 0;
      const vPlaying = !video.paused && !video.ended;
      let best = null;
      let bestScore = -1;
      for (let i = 0; i < audios.length; i++) {
        const a = audios[i];
        const aSrc = a.currentSrc || a.src || "";
        if (!aSrc && !(a.srcObject instanceof MediaSource)) continue;
        let score = 0;
        // Check shared ancestor within 5 levels (same feed card/player container)
        let p = video.parentElement;
        for (let depth = 0; depth < 5 && p && p !== document.body; depth++) {
          if (p.contains(a)) {
            score += 500 - depth * 40;
            break;
          }
          p = p.parentElement;
        }
        if (vPlaying && !a.paused && !a.ended) score += 200;
        if (vDur > 0 && typeof a.duration === "number" && isFinite(a.duration) && a.duration > 0) {
          const diff = Math.abs(a.duration - vDur);
          if (diff <= 1.5) score += 250;
          else if (diff <= 3.0) score += 100;
          else score -= 200;
        }
        if (score > bestScore && score >= 150) {
          bestScore = score;
          best = a;
        }
      }
      return best;
    } catch (e) {
      return null;
    }
  }

  // 8. Synchronous query bridge from content.js via CustomEvent on the exact <video> element
  document.addEventListener("__brow_resolve_video__", (ev) => {
    const video = ev.target;
    if (!video || video.tagName !== "VIDEO") return;
    try {
      const src = video.currentSrc || video.src || "";
      let directVideoUrl = "";
      let directAudioUrl = "";
      let videoSegmentUrls = [];
      let audioSegmentUrls = [];
      let isVideoOnly = false;

      // Case A: Direct Blob created from fetch/XHR -> URL.createObjectURL(blob)
      if (src.startsWith("blob:") && blobUrlToMeta.has(src)) {
        const meta = blobUrlToMeta.get(src);
        if (meta && !isAudioOnlyMeta(meta) && !isExplicitMultiFileSegmentUrl(meta.cleanUrl)) {
          directVideoUrl = meta.cleanUrl;
        }
      }

      // Case B: MediaSource attached via URL.createObjectURL(ms) or video.srcObject
      const ms =
        (src.startsWith("blob:") ? blobUrlToMediaSource.get(src) : null) ||
        (typeof MediaSource !== "undefined" && video.srcObject instanceof MediaSource ? video.srcObject : null);

      if (ms) {
        const sbs = msToSourceBuffers.get(ms);
        const videoEntries = [];
        const audioEntries = [];
        let sawVideoOnlySb = false;
        let sawMuxedSb = false;
        if (sbs) {
          sbs.forEach((sb) => {
            const st = sbToState.get(sb);
            if (!st) return;
            if (st.role === "video") sawVideoOnlySb = true;
            if (st.role === "muxed") sawMuxedSb = true;
            if (!st.entries.length) return;
            for (let i = 0; i < st.entries.length; i++) {
              const entry = st.entries[i];
              if (st.role === "audio" || isAudioOnlyMeta(entry)) {
                audioEntries.push(entry);
              } else {
                videoEntries.push(entry);
              }
            }
          });
        }

        if (sawVideoOnlySb && !sawMuxedSb) {
          isVideoOnly = true;
        }

        const vAnalysis = analyzeTrackEntries(videoEntries);
        const aAnalysis = analyzeTrackEntries(audioEntries);

        if (vAnalysis.directUrl) {
          directVideoUrl = vAnalysis.directUrl;
        }
        if (aAnalysis.directUrl && aAnalysis.directUrl !== directVideoUrl) {
          directAudioUrl = aAnalysis.directUrl;
        }
        videoSegmentUrls = vAnalysis.segmentUrls;
        audioSegmentUrls = aAnalysis.segmentUrls;
      }

      // Case C: Live JS player attached directly to this <video> (e.g. hls.js instance)
      if (!directVideoUrl) {
        const hlsInst = video.hls || video._hls || video.hlsPlayer;
        const hlsUrl = hlsInst && (hlsInst.url || (hlsInst.config && hlsInst.config.url));
        if (typeof hlsUrl === "string" && hlsUrl.startsWith("http")) {
          directVideoUrl = hlsUrl;
        }
      }

      // Case D: Authoritative inline MPEG-DASH <MPD> video->audio pairing (works even when muted
      // and before the browser ever requests the audio track, and immune to recycled MediaSources!)
      const lookupVideoUrl = directVideoUrl || (src.startsWith("http") ? stripRangeParams(src) : "");
      if (lookupVideoUrl) {
        const mpdAudio = inlineDashVideoToAudio.get(lookupVideoUrl);
        if (mpdAudio && mpdAudio !== lookupVideoUrl) {
          directAudioUrl = mpdAudio;
          audioSegmentUrls = [];
        }
      }

      // Case E: Separate synced <audio> element paired with this <video>
      if (!directAudioUrl && audioSegmentUrls.length === 0) {
        const syncedAudio = findSyncedAudioElementForVideo(video);
        if (syncedAudio) {
          const resolvedA = resolveAudioFromMediaElement(syncedAudio);
          if (resolvedA.directUrl && resolvedA.directUrl !== directVideoUrl) {
            directAudioUrl = resolvedA.directUrl;
          }
          if (resolvedA.segmentUrls && resolvedA.segmentUrls.length > 0) {
            audioSegmentUrls = resolvedA.segmentUrls;
          }
        }
      }

      video.setAttribute(
        "data-brow-resolved-media",
        JSON.stringify({
          directUrl: directVideoUrl,
          audioUrl: directAudioUrl,
          segmentUrls: videoSegmentUrls,
          audioSegmentUrls: audioSegmentUrls,
          isVideoOnly: isVideoOnly
        })
      );
    } catch (e) {}
  }, true);
})();
