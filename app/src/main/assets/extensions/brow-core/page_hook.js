// Brow Page-World Media Binding Hook
// Tracks exact object-identity bindings between fetched HTTP(S) media URLs,
// Blobs/ArrayBuffers/ReadableStreams, MediaSource/SourceBuffer instances, and <video> elements.
// Runs in the page JS realm (loaded via moz-extension:// at document_start) so there are zero
// Xray compartment errors and zero CSP issues.
(function () {
  if (window.__browMediaHookInstalled) return;
  window.__browMediaHookInstalled = true;

  const responseToUrl = new WeakMap();      // Response -> string
  const streamToUrl = new WeakMap();        // ReadableStream -> string
  const readerToUrl = new WeakMap();        // ReadableStreamDefaultReader -> string
  const blobToUrl = new WeakMap();          // Blob -> string
  const bufferToUrl = new WeakMap();        // ArrayBuffer -> string
  const sourceBufferToMs = new WeakMap();   // SourceBuffer -> MediaSource
  const mediaSourceToUrls = new WeakMap();  // MediaSource -> string[]
  const blobUrlToSourceUrl = new Map();     // "blob:..." -> string
  const blobUrlToMediaSource = new Map();   // "blob:..." -> MediaSource
  const xhrToUrl = new WeakMap();           // XMLHttpRequest -> string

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

  function recordMediaSourceUrl(ms, url) {
    if (!ms || !url) return;
    let list = mediaSourceToUrls.get(ms);
    if (!list) {
      list = [];
      mediaSourceToUrls.set(ms, list);
    }
    if (list.indexOf(url) === -1) {
      list.push(url);
      if (list.length > 40) list.shift();
    }
  }

  function trimMap(map, maxSize) {
    if (map.size <= maxSize) return;
    const firstKey = map.keys().next().value;
    if (firstKey !== undefined) map.delete(firstKey);
  }

  // 1. Hook window.fetch -> tag Response with exact final/request URL
  try {
    const origFetch = window.fetch;
    if (typeof origFetch === "function") {
      window.fetch = function (input, init) {
        let reqUrl = "";
        try {
          if (typeof input === "string") {
            reqUrl = normalizeHttpUrl(input);
          } else if (input && typeof input.url === "string") {
            reqUrl = normalizeHttpUrl(input.url);
          }
        } catch (e) {}
        const p = origFetch.apply(this, arguments);
        if (p && typeof p.then === "function") {
          p.then((resp) => {
            try {
              if (resp) {
                const finalUrl = normalizeHttpUrl(resp.url) || reqUrl;
                if (finalUrl) responseToUrl.set(resp, finalUrl);
              }
            } catch (e) {}
          }).catch(() => {});
        }
        return p;
      };
    }
  } catch (e) {}

  // 2. Hook Response.prototype.blob / arrayBuffer / clone / body (ReadableStream)
  try {
    if (typeof Response !== "undefined" && Response.prototype) {
      const origBlob = Response.prototype.blob;
      if (typeof origBlob === "function") {
        Response.prototype.blob = function () {
          const url = responseToUrl.get(this) || normalizeHttpUrl(this.url);
          const p = origBlob.apply(this, arguments);
          if (url && p && typeof p.then === "function") {
            p.then((b) => {
              try { if (b) blobToUrl.set(b, url); } catch (e) {}
            }).catch(() => {});
          }
          return p;
        };
      }

      const origAb = Response.prototype.arrayBuffer;
      if (typeof origAb === "function") {
        Response.prototype.arrayBuffer = function () {
          const url = responseToUrl.get(this) || normalizeHttpUrl(this.url);
          const p = origAb.apply(this, arguments);
          if (url && p && typeof p.then === "function") {
            p.then((ab) => {
              try { if (ab) bufferToUrl.set(ab, url); } catch (e) {}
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
            const url = responseToUrl.get(this) || normalizeHttpUrl(this.url);
            if (url && cloned) responseToUrl.set(cloned, url);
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
              const url = responseToUrl.get(this) || normalizeHttpUrl(this.url);
              if (url && stream) streamToUrl.set(stream, url);
            } catch (e) {}
            return stream;
          }
        });
      }
    }
  } catch (e) {}

  // 3. Hook ReadableStream.prototype.getReader & ReadableStreamDefaultReader.prototype.read
  try {
    if (typeof ReadableStream !== "undefined" && ReadableStream.prototype) {
      const origGetReader = ReadableStream.prototype.getReader;
      if (typeof origGetReader === "function") {
        ReadableStream.prototype.getReader = function () {
          const reader = origGetReader.apply(this, arguments);
          try {
            const url = streamToUrl.get(this);
            if (url && reader) readerToUrl.set(reader, url);
          } catch (e) {}
          return reader;
        };
      }
    }
    if (typeof ReadableStreamDefaultReader !== "undefined" && ReadableStreamDefaultReader.prototype) {
      const origRead = ReadableStreamDefaultReader.prototype.read;
      if (typeof origRead === "function") {
        ReadableStreamDefaultReader.prototype.read = function () {
          const url = readerToUrl.get(this);
          const p = origRead.apply(this, arguments);
          if (url && p && typeof p.then === "function") {
            p.then((res) => {
              try {
                if (res && res.value && res.value.buffer) {
                  bufferToUrl.set(res.value.buffer, url);
                }
              } catch (e) {}
            }).catch(() => {});
          }
          return p;
        };
      }
    }
  } catch (e) {}

  // 4. Hook XMLHttpRequest.prototype.open & response getter
  try {
    if (typeof XMLHttpRequest !== "undefined" && XMLHttpRequest.prototype) {
      const origOpen = XMLHttpRequest.prototype.open;
      if (typeof origOpen === "function") {
        XMLHttpRequest.prototype.open = function (method, url) {
          try {
            const abs = normalizeHttpUrl(url);
            if (abs) xhrToUrl.set(this, abs);
          } catch (e) {}
          return origOpen.apply(this, arguments);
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
              if (val && typeof val === "object") {
                const url = normalizeHttpUrl(this.responseURL) || xhrToUrl.get(this);
                if (url) {
                  if (val instanceof Blob) {
                    blobToUrl.set(val, url);
                  } else if (val instanceof ArrayBuffer) {
                    bufferToUrl.set(val, url);
                  }
                }
              }
            } catch (e) {}
            return val;
          }
        });
      }
    }
  } catch (e) {}

  // 5. Propagate URL through ArrayBuffer.prototype.slice, Blob.prototype.arrayBuffer, and new Blob(parts)
  try {
    const origSlice = ArrayBuffer.prototype.slice;
    if (typeof origSlice === "function") {
      ArrayBuffer.prototype.slice = function () {
        const sliced = origSlice.apply(this, arguments);
        try {
          const url = bufferToUrl.get(this);
          if (url && sliced) bufferToUrl.set(sliced, url);
        } catch (e) {}
        return sliced;
      };
    }
  } catch (e) {}

  try {
    if (typeof Blob !== "undefined" && Blob.prototype) {
      const origBlobAb = Blob.prototype.arrayBuffer;
      if (typeof origBlobAb === "function") {
        Blob.prototype.arrayBuffer = function () {
          const url = blobToUrl.get(this);
          const p = origBlobAb.apply(this, arguments);
          if (url && p && typeof p.then === "function") {
            p.then((ab) => {
              try { if (ab) bufferToUrl.set(ab, url); } catch (e) {}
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
              const u =
                blobToUrl.get(part) ||
                bufferToUrl.get(part) ||
                (part.buffer ? bufferToUrl.get(part.buffer) : "");
              if (u) {
                blobToUrl.set(b, u);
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

  // 6. Hook URL.createObjectURL -> map blob: URL to exact source URL or MediaSource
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
              const srcUrl = blobToUrl.get(obj);
              if (srcUrl) {
                blobUrlToSourceUrl.set(blobUrl, srcUrl);
                trimMap(blobUrlToSourceUrl, 120);
              }
            }
          }
        } catch (e) {}
        return blobUrl;
      };
    }
  } catch (e) {}

  // 7. Hook MediaSource.prototype.addSourceBuffer & SourceBuffer.prototype.appendBuffer
  try {
    if (typeof MediaSource !== "undefined" && MediaSource.prototype) {
      const origAddSB = MediaSource.prototype.addSourceBuffer;
      if (typeof origAddSB === "function") {
        MediaSource.prototype.addSourceBuffer = function () {
          const sb = origAddSB.apply(this, arguments);
          try {
            if (sb) sourceBufferToMs.set(sb, this);
          } catch (e) {}
          return sb;
        };
      }
    }
    if (typeof SourceBuffer !== "undefined" && SourceBuffer.prototype) {
      const origAppend = SourceBuffer.prototype.appendBuffer;
      if (typeof origAppend === "function") {
        SourceBuffer.prototype.appendBuffer = function (data) {
          try {
            const ms = sourceBufferToMs.get(this);
            if (ms && data && typeof data === "object") {
              const url =
                bufferToUrl.get(data) ||
                (data.buffer ? bufferToUrl.get(data.buffer) : "");
              if (url) {
                recordMediaSourceUrl(ms, url);
              }
            }
          } catch (e) {}
          return origAppend.apply(this, arguments);
        };
      }
    }
  } catch (e) {}

  // 8. Synchronous query bridge from content.js via CustomEvent on the exact <video> element
  function stripRangeParams(urlStr) {
    try {
      const u = new URL(urlStr);
      let changed = false;
      for (const p of ["range", "bytestart", "byteend"]) {
        if (u.searchParams.has(p)) {
          u.searchParams.delete(p);
          changed = true;
        }
      }
      return changed ? u.href : urlStr;
    } catch (e) {
      return urlStr;
    }
  }

  function isSegmentUrl(u) {
    const lower = (u || "").toLowerCase();
    return /(\.ts|\.m4s|\.m4a|\.aac|\.cmfv|\.cmfa|\.vtt)(\?|$|#)/i.test(lower);
  }

  function isAudioOnlyUrl(u) {
    const lower = (u || "").toLowerCase();
    return /(\.m4a|\.aac|\.mp3|\.ogg|\.opus)(\?|$|#)/i.test(lower) ||
      /[?&](mime|mime_type)=audio/i.test(lower) ||
      /[/_-](audio|sound)[/_.-]/i.test(lower);
  }

  document.addEventListener("__brow_resolve_video__", (ev) => {
    const video = ev.target;
    if (!video || video.tagName !== "VIDEO") return;
    try {
      const src = video.currentSrc || video.src || "";
      let directUrl = "";
      const segmentUrls = [];

      // Case A: Direct Blob created from fetch/XHR -> URL.createObjectURL(blob)
      if (src.startsWith("blob:") && blobUrlToSourceUrl.has(src)) {
        directUrl = stripRangeParams(blobUrlToSourceUrl.get(src));
      }

      // Case B: MediaSource attached via URL.createObjectURL(ms) or video.srcObject
      const ms = (src.startsWith("blob:") ? blobUrlToMediaSource.get(src) : null) ||
        (typeof MediaSource !== "undefined" && video.srcObject instanceof MediaSource ? video.srcObject : null);

      if (ms) {
        const urls = mediaSourceToUrls.get(ms) || [];
        for (let i = urls.length - 1; i >= 0; i--) {
          const rawU = urls[i];
          if (!rawU || isAudioOnlyUrl(rawU)) continue;
          const cleanU = stripRangeParams(rawU);
          if (isSegmentUrl(cleanU)) {
            if (segmentUrls.indexOf(cleanU) === -1 && segmentUrls.length < 8) {
              segmentUrls.push(cleanU);
            }
          } else if (!directUrl) {
            directUrl = cleanU;
          }
        }
      }

      // Case C: Live JS player attached directly to this <video> (e.g. hls.js instance)
      if (!directUrl) {
        const hlsInst = video.hls || video._hls || video.hlsPlayer;
        const hlsUrl = hlsInst && (hlsInst.url || (hlsInst.config && hlsInst.config.url));
        if (typeof hlsUrl === "string" && hlsUrl.startsWith("http")) {
          directUrl = hlsUrl;
        }
      }

      video.setAttribute(
        "data-brow-resolved-media",
        JSON.stringify({ directUrl: directUrl, segmentUrls: segmentUrls })
      );
    } catch (e) {}
  }, true);
})();
