/*
 * Injected before any page script runs. It keeps a small, bounded copy of JSON
 * responses the site's own client fetches, so the feed extractor can use the
 * data the page is rendering instead of guessing from markup.
 *
 * Nothing is sent anywhere; the buffer lives only in this page's JS context.
 */
(function () {
  if (window.__lemonaryHooked) return;
  window.__lemonaryHooked = true;
  window.__lemonaryCaptured = [];

  function keep(url, text) {
    try {
      if (typeof text !== 'string' || text.length < 2 || text.length > 1800000) return;
      var trimmed = text.trim();
      if (trimmed.charAt(0) !== '{' && trimmed.charAt(0) !== '[') return;
      var data = JSON.parse(trimmed);
      var serialized = JSON.stringify(data);
      if (serialized.length > 1800000) return;
      var list = window.__lemonaryCaptured;
      if (!Array.isArray(list)) { list = window.__lemonaryCaptured = []; }
      list.push({ url: String(url || ''), data: data });
      if (list.length > 14) list.shift();
    } catch (e) {}
  }

  try {
    var originalFetch = window.fetch;
    if (typeof originalFetch === 'function') {
      window.fetch = function (input, init) {
        var url = '';
        try {
          url = typeof input === 'string' ? input : (input && input.url) || '';
        } catch (e) {}
        var promise = originalFetch.apply(this, arguments);
        try {
          promise.then(function (response) {
            try {
              var type = (response.headers.get('content-type') || '').toLowerCase();
              if (type.indexOf('json') >= 0) {
                response.clone().text().then(function (text) { keep(url, text); }).catch(function () {});
              }
            } catch (e) {}
          }).catch(function () {});
        } catch (e) {}
        return promise;
      };
    }
  } catch (e) {}

  try {
    var open = XMLHttpRequest.prototype.open;
    var send = XMLHttpRequest.prototype.send;
    XMLHttpRequest.prototype.open = function (method, url) {
      try { this.__lemonaryUrl = url; } catch (e) {}
      return open.apply(this, arguments);
    };
    XMLHttpRequest.prototype.send = function () {
      var xhr = this;
      try {
        xhr.addEventListener('load', function () {
          try {
            var type = (xhr.getResponseHeader('content-type') || '').toLowerCase();
            var responseType = xhr.responseType;
            if (type.indexOf('json') < 0 && responseType !== 'json') return;
            if (responseType === 'json') {
              keep(xhr.__lemonaryUrl, JSON.stringify(xhr.response));
            } else if (responseType === '' || responseType === 'text') {
              keep(xhr.__lemonaryUrl, xhr.responseText);
            }
          } catch (e) {}
        });
      } catch (e) {}
      return send.apply(this, arguments);
    };
  } catch (e) {}
})();
