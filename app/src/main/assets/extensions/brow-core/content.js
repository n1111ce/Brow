// Cosmetic ad hiding + DOM <video> scanner
(function () {
  const style = document.createElement("style");
  style.textContent = `
    html, body {
      overflow-x: clip !important;
      max-width: 100% !important;
    }
    ins.adsbygoogle,
    [id^="google_ads_"],
    [id^="div-gpt-ad"],
    .adsbygoogle,
    .ad-container,
    .ad-banner,
    .ad-slot,
    .advertisement,
    [data-ad-slot],
    [data-ad-client],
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

  const reported = new Set();

  function scanVideos() {
    const videos = document.querySelectorAll("video, video source");
    videos.forEach((el) => {
      const src = el.currentSrc || el.src || el.getAttribute("src");
      if (src && src.startsWith("http") && !reported.has(src)) {
        reported.add(src);
        try {
          browser.runtime.sendMessage({ type: "domVideo", url: src });
        } catch (e) {}
      }
    });
  }

  scanVideos();
  const observer = new MutationObserver(() => scanVideos());
  observer.observe(document.documentElement, { childList: true, subtree: true });
})();
