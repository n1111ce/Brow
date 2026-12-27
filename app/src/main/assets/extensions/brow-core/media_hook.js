// Brow document_start injector: loads page_hook.js in the page JS realm before site player bundles run.
(function () {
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
