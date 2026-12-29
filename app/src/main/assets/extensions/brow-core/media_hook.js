// Brow document_start injector: synchronously patches Chrome/platform identity in the page JS realm
// via wrappedJSObject BEFORE any inline <head> script runs (immune to CSP and async script load races),
// then loads page_hook.js for MSE SourceBuffer stream tracking.
(function () {
  function applyChromeRealmPatchToWindow(targetWin) {
    if (!targetWin) return;
    try {
      const nav = targetWin.navigator;
      const ua = (nav && nav.userAgent) ? String(nav.userAgent) : "";
      if (ua.indexOf("Chrome/") === -1 || ua.indexOf("Firefox/") !== -1) return;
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

      const expFn = typeof exportFunction === "function"
        ? function (fn, scope) { return exportFunction(fn, scope || targetWin); }
        : function (fn) { return fn; };
      const cloneObj = typeof cloneInto === "function"
        ? function (obj, scope, opts) { return cloneInto(obj, scope || targetWin, opts || {}); }
        : function (obj) { return obj; };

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

        defineNavGetter("vendor", "Google Inc.");
        defineNavGetter("productSub", "20030107");
        defineNavGetter("platform", navPlatformValue);
        defineNavGetter("pdfViewerEnabled", true);
        if (!isMobile && isWindows) {
          defineNavGetter("maxTouchPoints", 0);
        }

        // Remove Firefox-exclusive Navigator properties that reveal Gecko/Android ARM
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

        // Provide NavigatorUAData (navigator.userAgentData) matching Chrome 134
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

            const uaDataDesc = cloneObj({ configurable: true, enumerable: true }, targetWin);
            uaDataDesc.get = expFn(function () { return uaData; }, targetWin);
            targetWin.Object.defineProperty(navProto, "userAgentData", uaDataDesc);
          } catch (e) {}
        }
      }

      // Remove Firefox-exclusive Window globals
      const geckoWinProps = ["InstallTrigger", "mozInnerScreenX", "mozInnerScreenY"];
      for (let i = 0; i < geckoWinProps.length; i++) {
        const wp = geckoWinProps[i];
        try {
          delete targetWin[wp];
        } catch (e) {}
      }

      // Provide window.chrome object expected by Chromium checks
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
