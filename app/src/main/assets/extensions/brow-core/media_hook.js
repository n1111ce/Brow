// Brow document_start injector: synchronously patches Chrome/platform identity, strips Gecko CSS/Window
// fingerprints, provides Chromium API shims, and records anonymized codec/DRM capability probes in the
// page JS realm BEFORE any inline <head> script runs (immune to CSP and async script load races).
(function () {
  const CHROME_MOBILE_UA =
    "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36";
  const CHROME_DESKTOP_UA =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36";

  function normHost(raw) {
    return String(raw || "")
      .trim()
      .toLowerCase()
      .replace(/^(www\.|m\.|mobile\.)/, "");
  }

  function extractHost(urlStr) {
    if (!urlStr || typeof urlStr !== "string") return "";
    try {
      return normHost(new URL(urlStr).hostname);
    } catch (e) {
      return "";
    }
  }

  function hostInList(host, list) {
    if (!host || !Array.isArray(list)) return false;
    for (let i = 0; i < list.length; i++) {
      const d = list[i];
      if (host === d || host.endsWith("." + d)) return true;
    }
    return false;
  }

  function isExcludedHost(host, href) {
    if (!host) return false;
    if (href && String(href).indexOf("/cdn-cgi/challenge-platform/") !== -1) return true;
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

  function resolveForcedChromeUaFromCfg(targetWin) {
    try {
      const cfg = window.__browChromeCfg || (targetWin && targetWin.__browChromeCfg);
      if (!cfg) return null;
      const href = (targetWin.location && targetWin.location.href) || location.href || "";
      const selfHost = normHost((targetWin.location && targetWin.location.hostname) || location.hostname || "");
      const refHost = extractHost((targetWin.document && targetWin.document.referrer) || document.referrer || "");
      if (isExcludedHost(selfHost, href) || isExcludedHost(refHost, "")) return null;

      const explicit =
        hostInList(selfHost, cfg.chromeDomains) ||
        hostInList(refHost, cfg.chromeDomains);

      if (!explicit) {
        if (!cfg.chromeCompatMode) return null;
        const checkHost = refHost || selfHost;
        if (
          checkHost === "google.com" ||
          checkHost.endsWith(".google.com") ||
          checkHost === "youtube.com" ||
          checkHost.endsWith(".youtube.com")
        ) {
          return null;
        }
      }

      const useDesktop =
        !!cfg.desktopMode ||
        hostInList(selfHost, cfg.desktopDomains) ||
        hostInList(refHost, cfg.desktopDomains);
      return useDesktop ? CHROME_DESKTOP_UA : CHROME_MOBILE_UA;
    } catch (e) {
      return null;
    }
  }

  function installMediaProbeRecorder(targetWin, isChromeActive, expFn) {
    try {
      if (targetWin.__browMediaProbeInstalled) return;
      try {
        targetWin.Object.defineProperty(targetWin, "__browMediaProbeInstalled", {
          value: true,
          configurable: true,
          enumerable: false,
          writable: false
        });
      } catch (e) {
        targetWin.__browMediaProbeInstalled = true;
      }

      const probes = new targetWin.Array();
      try {
        targetWin.Object.defineProperty(targetWin, "__browMediaProbes", {
          value: probes,
          configurable: true,
          enumerable: false,
          writable: false
        });
      } catch (e) {
        targetWin.__browMediaProbes = probes;
      }

      const recordProbe = function (tag, query, result) {
        try {
          if (probes.length >= 45) return;
          const cleanQuery = String(query || "")
            .replace(/https?:\/\/[^\s"'<>]+/gi, "[URL]")
            .slice(0, 110);
          const entry = tag + "(" + cleanQuery + ")=>" + String(result);
          for (let i = 0; i < probes.length; i++) {
            if (probes[i] === entry) return;
          }
          probes.push(entry);
        } catch (e) {}
      };

      // 1. HTMLMediaElement.prototype.canPlayType
      const mediaProto = targetWin.HTMLMediaElement && targetWin.HTMLMediaElement.prototype;
      if (mediaProto && typeof mediaProto.canPlayType === "function") {
        const origCanPlay = mediaProto.canPlayType;
        mediaProto.canPlayType = expFn(function (mime) {
          let res = origCanPlay.apply(this, arguments);
          const lower = String(mime || "").trim().toLowerCase();
          if (
            isChromeActive &&
            !res &&
            (lower.indexOf("application/vnd.apple.mpegurl") === 0 ||
              lower.indexOf("application/x-mpegurl") === 0 ||
              lower.indexOf("audio/mpegurl") === 0)
          ) {
            res = "maybe";
          }
          recordProbe("canPlayType", mime, res || "''");
          return res;
        }, targetWin);
      }

      // 2. MediaSource.isTypeSupported
      if (targetWin.MediaSource && typeof targetWin.MediaSource.isTypeSupported === "function") {
        const origIsSup = targetWin.MediaSource.isTypeSupported.bind(targetWin.MediaSource);
        targetWin.MediaSource.isTypeSupported = expFn(function (mime) {
          const res = origIsSup(mime);
          recordProbe("MSE.isTypeSupported", mime, res);
          return res;
        }, targetWin);
      }

      // 3. navigator.requestMediaKeySystemAccess (EME / Widevine)
      const navProto = targetWin.Navigator && targetWin.Navigator.prototype;
      if (navProto && typeof navProto.requestMediaKeySystemAccess === "function") {
        const origEme = navProto.requestMediaKeySystemAccess;
        navProto.requestMediaKeySystemAccess = expFn(function (keySystem, configs) {
          const p = origEme.apply(this, arguments);
          if (p && typeof p.then === "function") {
            p.then(
              expFn(function () { recordProbe("EME", keySystem, "OK"); }, targetWin),
              expFn(function (err) {
                recordProbe("EME", keySystem, "ERR:" + ((err && err.name) || "rejected"));
              }, targetWin)
            );
          }
          return p;
        }, targetWin);
      }
    } catch (e) {}
  }

  function applyChromeRealmPatchToWindow(targetWin) {
    if (!targetWin) return;
    try {
      const expFn = typeof exportFunction === "function"
        ? function (fn, scope) { return exportFunction(fn, scope || targetWin); }
        : function (fn) { return fn; };
      const cloneObj = typeof cloneInto === "function"
        ? function (obj, scope, opts) { return cloneInto(obj, scope || targetWin, opts || {}); }
        : function (obj) { return obj; };

      const nav = targetWin.navigator;
      let ua = (nav && nav.userAgent) ? String(nav.userAgent) : "";
      let forcedUa = null;
      if (ua.indexOf("Chrome/") === -1 || ua.indexOf("Firefox/") !== -1) {
        forcedUa = resolveForcedChromeUaFromCfg(targetWin);
        if (forcedUa) {
          ua = forcedUa;
        }
      }

      const isChromeActive = ua.indexOf("Chrome/") !== -1 && ua.indexOf("Firefox/") === -1;
      installMediaProbeRecorder(targetWin, isChromeActive, expFn);

      if (!isChromeActive) return;
      if (targetWin.__browChromeShimApplied) return;
      try {
        targetWin.Object.defineProperty(targetWin, "__browChromeShimApplied", {
          value: true,
          configurable: true,
          enumerable: false,
          writable: false
        });
      } catch (e) {
        targetWin.__browChromeShimApplied = true;
      }

      const isMobile = ua.indexOf("Mobile") !== -1 || ua.indexOf("Android") !== -1;
      const isWindows = ua.indexOf("Windows") !== -1;
      const uaPlatformName = isMobile ? "Android" : (isWindows ? "Windows" : "Linux");
      const navPlatformValue = isMobile ? "Linux armv81" : (isWindows ? "Win32" : "Linux x86_64");
      const appVersionValue = ua.replace(/^Mozilla\//, "");

      const navProto = targetWin.Navigator && targetWin.Navigator.prototype
        ? targetWin.Navigator.prototype
        : targetWin.Object.getPrototypeOf(nav);

      if (navProto) {
        const defineNavGetter = function (prop, value) {
          try {
            const desc = cloneObj({
              configurable: true,
              enumerable: true
            }, targetWin);
            desc.get = expFn(function () { return value; }, targetWin);
            targetWin.Object.defineProperty(navProto, prop, desc);
          } catch (e) {}
        };

        if (forcedUa) {
          defineNavGetter("userAgent", forcedUa);
        }
        defineNavGetter("appVersion", appVersionValue);
        defineNavGetter("vendor", "Google Inc.");
        defineNavGetter("productSub", "20030107");
        defineNavGetter("platform", navPlatformValue);
        defineNavGetter("pdfViewerEnabled", !isMobile);
        if (!isMobile && isWindows) {
          defineNavGetter("maxTouchPoints", 0);
        }

        // Remove Firefox-exclusive Navigator properties
        const geckoNavProps = ["oscpu", "buildID", "taintEnabled"];
        for (let i = 0; i < geckoNavProps.length; i++) {
          const p = geckoNavProps[i];
          try {
            delete navProto[p];
          } catch (e) {}
          if (p in nav) {
            try {
              const hideDesc = cloneObj({ configurable: true, enumerable: false }, targetWin);
              hideDesc.get = expFn(function () { return undefined; }, targetWin);
              targetWin.Object.defineProperty(navProto, p, hideDesc);
            } catch (e2) {}
          }
        }

        // Chromium StorageQuota shims (navigator.webkitTemporaryStorage & webkitPersistentStorage)
        if (!("webkitTemporaryStorage" in nav)) {
          try {
            const makeQuotaObj = function () {
              const qObj = new targetWin.Object();
              qObj.queryUsageAndQuota = expFn(function (usageCb) {
                if (typeof usageCb === "function") {
                  targetWin.setTimeout(expFn(function () {
                    try { usageCb(0, 2147483648); } catch (e) {}
                  }, targetWin), 0);
                }
              }, targetWin);
              qObj.requestQuota = expFn(function (grantedBytes, quotaCb) {
                if (typeof quotaCb === "function") {
                  targetWin.setTimeout(expFn(function () {
                    try { quotaCb(grantedBytes); } catch (e) {}
                  }, targetWin), 0);
                }
              }, targetWin);
              return qObj;
            };
            const tempStorage = makeQuotaObj();
            const persStorage = makeQuotaObj();
            defineNavGetter("webkitTemporaryStorage", tempStorage);
            defineNavGetter("webkitPersistentStorage", persStorage);
          } catch (e) {}
        }

        // Chromium NetworkInformation shim (navigator.connection)
        if (!("connection" in nav)) {
          try {
            const connObj = cloneObj({
              effectiveType: "4g",
              rtt: 50,
              downlink: 10,
              saveData: false,
              onchange: null
            }, targetWin);
            connObj.addEventListener = expFn(function () {}, targetWin);
            connObj.removeEventListener = expFn(function () {}, targetWin);
            connObj.dispatchEvent = expFn(function () { return true; }, targetWin);
            defineNavGetter("connection", connObj);
          } catch (e) {}
        }

        // NavigatorUAData (navigator.userAgentData) matching Chrome 134
        if (!("userAgentData" in nav)) {
          try {
            const brands = cloneObj([
              { brand: "Chromium", version: "134" },
              { brand: "Not:A-Brand", version: "24" },
              { brand: "Google Chrome", version: "134" }
            ], targetWin);
            const fullBrands = cloneObj([
              { brand: "Chromium", version: "134.0.0.0" },
              { brand: "Not:A-Brand", version: "24.0.0.0" },
              { brand: "Google Chrome", version: "134.0.0.0" }
            ], targetWin);

            const uaData = new targetWin.Object();
            uaData.brands = brands;
            uaData.mobile = isMobile;
            uaData.platform = uaPlatformName;
            uaData.toJSON = expFn(function () {
              return cloneObj({
                brands: [
                  { brand: "Chromium", version: "134" },
                  { brand: "Not:A-Brand", version: "24" },
                  { brand: "Google Chrome", version: "134" }
                ],
                mobile: isMobile,
                platform: uaPlatformName
              }, targetWin);
            }, targetWin);
            uaData.getHighEntropyValues = expFn(function (hints) {
              const base = {
                brands: [
                  { brand: "Chromium", version: "134" },
                  { brand: "Not:A-Brand", version: "24" },
                  { brand: "Google Chrome", version: "134" }
                ],
                mobile: isMobile,
                platform: uaPlatformName
              };
              try {
                if (hints && typeof hints.length === "number") {
                  for (let i = 0; i < hints.length; i++) {
                    const h = String(hints[i] || "");
                    if (h === "architecture") base.architecture = isMobile ? "arm" : "x86";
                    else if (h === "bitness") base.bitness = "64";
                    else if (h === "model") base.model = isMobile ? "K" : "";
                    else if (h === "platformVersion") base.platformVersion = isMobile ? "14.0.0" : (isWindows ? "15.0.0" : "6.8.0");
                    else if (h === "uaFullVersion") base.uaFullVersion = "134.0.0.0";
                    else if (h === "fullVersionList") base.fullVersionList = fullBrands;
                    else if (h === "wow64") base.wow64 = false;
                  }
                }
              } catch (e) {}
              return targetWin.Promise.resolve(cloneObj(base, targetWin));
            }, targetWin);

            defineNavGetter("userAgentData", uaData);
          } catch (e) {}
        }
      }

      // Remove Firefox-exclusive Window & Window.prototype globals (mozInnerScreenX, InstallTrigger, netscape)
      const winProto = targetWin.Window && targetWin.Window.prototype;
      const geckoWinProps = [
        "InstallTrigger",
        "mozInnerScreenX",
        "mozInnerScreenY",
        "mozPaintCount",
        "netscape",
        "sidebar"
      ];
      for (let i = 0; i < geckoWinProps.length; i++) {
        const wp = geckoWinProps[i];
        try { delete targetWin[wp]; } catch (e) {}
        if (winProto) {
          try { delete winProto[wp]; } catch (e) {}
        }
      }

      // Remove Moz* / -moz-* properties from CSS2Properties.prototype & CSSStyleDeclaration.prototype
      // so "'MozAppearance' in document.documentElement.style" evaluates to false just like Blink/Chrome!
      const stripMozCssProps = function (proto) {
        if (!proto) return;
        try {
          const names = targetWin.Object.getOwnPropertyNames(proto);
          for (let i = 0; i < names.length; i++) {
            const n = names[i];
            if (
              n.indexOf("Moz") === 0 ||
              n.indexOf("moz") === 0 ||
              n.indexOf("-moz-") === 0
            ) {
              try { delete proto[n]; } catch (e) {}
            }
          }
        } catch (e) {}
      };
      stripMozCssProps(targetWin.CSS2Properties && targetWin.CSS2Properties.prototype);
      stripMozCssProps(targetWin.CSSStyleDeclaration && targetWin.CSSStyleDeclaration.prototype);

      // Provide window.chrome & webkitRequestFileSystem expected by Chromium engine whitelists
      if (typeof targetWin.chrome === "undefined") {
        try {
          const chromeObj = cloneObj({
            app: {
              isInstalled: false,
              InstallState: { DISABLED: "disabled", INSTALLED: "installed", NOT_INSTALLED: "not_installed" },
              RunningState: { CANNOT_RUN: "cannot_run", READY_TO_RUN: "ready_to_run", RUNNING: "running" }
            },
            runtime: {}
          }, targetWin);
          chromeObj.csi = expFn(function () { return new targetWin.Object(); }, targetWin);
          chromeObj.loadTimes = expFn(function () { return new targetWin.Object(); }, targetWin);
          const chromeDesc = cloneObj({
            configurable: true,
            enumerable: true,
            writable: true
          }, targetWin);
          chromeDesc.value = chromeObj;
          targetWin.Object.defineProperty(targetWin, "chrome", chromeDesc);
        } catch (e) {}
      }

      if (typeof targetWin.webkitRequestFileSystem === "undefined") {
        try {
          targetWin.TEMPORARY = 0;
          targetWin.PERSISTENT = 1;
          targetWin.webkitRequestFileSystem = expFn(function (type, size, successCb, errorCb) {
            if (typeof successCb === "function") {
              const fs = cloneObj({ name: "temporary", root: { isFile: false, isDirectory: true, name: "", fullPath: "/" } }, targetWin);
              targetWin.setTimeout(expFn(function () {
                try { successCb(fs); } catch (e) {}
              }, targetWin), 0);
            } else if (typeof errorCb === "function") {
              targetWin.setTimeout(expFn(function () {
                try { errorCb(new targetWin.Object()); } catch (e) {}
              }, targetWin), 0);
            }
          }, targetWin);
        } catch (e) {}
      }

      // Match V8 eval.toString().length === 33 ("function eval() { [native code] }")
      try {
        if (targetWin.eval) {
          targetWin.eval.toString = expFn(function () {
            return "function eval() { [native code] }";
          }, targetWin);
        }
      } catch (e) {}

      // Hide -moz- CSS feature probes in CSS.supports
      try {
        if (targetWin.CSS && typeof targetWin.CSS.supports === "function") {
          const origSupports = targetWin.CSS.supports.bind(targetWin.CSS);
          targetWin.CSS.supports = expFn(function (a, b) {
            const s1 = String(a || "").toLowerCase();
            const s2 = arguments.length > 1 ? String(b || "").toLowerCase() : "";
            if (s1.indexOf("-moz-") !== -1 || s2.indexOf("-moz-") !== -1) {
              return false;
            }
            return arguments.length > 1 ? origSupports(a, b) : origSupports(a);
          }, targetWin);
        }
      } catch (e) {}

      // Patch newly inserted same-origin / about:blank iframes synchronously when contentWindow is read
      try {
        const iframeProto = targetWin.HTMLIFrameElement && targetWin.HTMLIFrameElement.prototype;
        if (iframeProto) {
          const cwDesc = targetWin.Object.getOwnPropertyDescriptor(iframeProto, "contentWindow");
          if (cwDesc && typeof cwDesc.get === "function") {
            const origGet = cwDesc.get;
            const newDesc = cloneObj({
              configurable: true,
              enumerable: cwDesc.enumerable
            }, targetWin);
            newDesc.get = expFn(function () {
              const childWin = origGet.call(this);
              try {
                if (childWin) applyChromeRealmPatchToWindow(childWin);
              } catch (e) {}
              return childWin;
            }, targetWin);
            targetWin.Object.defineProperty(iframeProto, "contentWindow", newDesc);
          }
        }
      } catch (e) {}
    } catch (e) {}
  }

  // 1. Apply synchronous Xray/wrappedJSObject patch BEFORE any page script runs (works even under strict CSP)
  window.__browApplyChromeCfg = function (cfg) {
    try {
      window.__browChromeCfg = cfg;
      applyChromeRealmPatchToWindow(window.wrappedJSObject || window);
    } catch (e) {}
  };
  try {
    const pageWin = window.wrappedJSObject || window;
    applyChromeRealmPatchToWindow(pageWin);
  } catch (e) {}

  // 2. Inject page_hook.js for MSE SourceBuffer / fetch / XHR stream binding
  try {
    const url = browser.runtime.getURL("page_hook.js");
    const script = document.createElement("script");
    script.src = url;
    script.async = false;
    script.onload = function () {
      try { script.remove(); } catch (e) {}
    };
    (document.head || document.documentElement).appendChild(script);
  } catch (e) {}
})();
