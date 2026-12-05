/* KANTA-owned, bounded host filter. No remote rules or code are loaded. */
const blocked = new Set([
  "doubleclick.net", "googlesyndication.com", "googleadservices.com",
  "adservice.google.com", "pagead2.googlesyndication.com",
  "imasdk.googleapis.com"
]);
function blockedHost(host) {
  host = (host || "").toLowerCase().replace(/\.$/, "");
  for (const suffix of blocked) if (host === suffix || host.endsWith("." + suffix)) return true;
  return false;
}
function onBeforeRequest(details) {
  try { if (blockedHost(new URL(details.url).hostname)) return { cancel: true }; }
  catch (_) {}
  return {};
}
browser.webRequest.onBeforeRequest.addListener(onBeforeRequest, { urls: ["<all_urls>"] }, ["blocking"]);
