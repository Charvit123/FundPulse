// Keep the key and values in step with src/lib/theme.ts.
(function () {
  var stored = null;
  try {
    stored = localStorage.getItem('fundpulse-theme');
  } catch {
    // Storage can be blocked. The device setting is used instead.
  }
  var known = stored === 'light' || stored === 'dark';
  var device = matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
  document.documentElement.dataset.theme = known ? stored : device;
})();
