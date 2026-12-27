window.__lemonarySearch = function (query) {
  function visible(el) {
    if (!el) return false;
    try {
      var r = el.getBoundingClientRect();
      if (!r || r.width <= 0 || r.height <= 0) return false;
      var s = window.getComputedStyle ? window.getComputedStyle(el) : null;
      if (s && (s.visibility === 'hidden' || s.display === 'none' || s.opacity === '0')) return false;
      return true;
    } catch (e) { return false; }
  }

  function roots() {
    var out = [document];
    function walk(root) {
      try {
        var all = root.querySelectorAll ? root.querySelectorAll('*') : [];
        for (var i = 0; i < all.length; i++) {
          var sr = all[i].shadowRoot;
          if (sr) { out.push(sr); walk(sr); }
        }
      } catch (e) {}
    }
    walk(document);
    return out;
  }

  function attrText(el) {
    var cls = '';
    try { cls = typeof el.className === 'string' ? el.className : (el.getAttribute('class') || ''); } catch (e) {}
    return ((el.getAttribute && el.getAttribute('name')) || '') + ' ' +
      ((el.getAttribute && el.getAttribute('id')) || '') + ' ' + (el.id || '') + ' ' +
      ((el.getAttribute && el.getAttribute('placeholder')) || '') + ' ' +
      ((el.getAttribute && el.getAttribute('aria-label')) || '') + ' ' +
      ((el.getAttribute && el.getAttribute('title')) || '') + ' ' + cls;
  }

  function searchLike(el) {
    return /search|query|keyword|find|title|\bq\b/i.test(attrText(el));
  }

  function textInput(el) {
    if (!el || (el.tagName !== 'INPUT' && el.tagName !== 'TEXTAREA')) return false;
    if (el.disabled || el.readOnly) return false;
    var type = (el.getAttribute('type') || 'text').toLowerCase();
    if (el.tagName === 'INPUT' && /^(hidden|password|email|checkbox|radio|file|submit|button|image|reset|number|date|tel|url)$/.test(type)) return false;
    return true;
  }

  function findInput() {
    var best = null;
    var bestScore = -1;
    var rs = roots();
    for (var r = 0; r < rs.length; r++) {
      var inputs = [];
      try { inputs = rs[r].querySelectorAll('input,textarea'); } catch (e) {}
      for (var i = 0; i < inputs.length; i++) {
        var el = inputs[i];
        if (!textInput(el) || !visible(el)) continue;
        var attrs = attrText(el);
        if (/newsletter|subscribe|login|password|comment|review|coupon|promo/i.test(attrs)) continue;
        var score = 0;
        var type = (el.getAttribute('type') || '').toLowerCase();
        if (type === 'search') score += 100;
        if (searchLike(el)) score += 40;
        try {
          var form = el.form || (el.closest ? el.closest('form') : null);
          if (form) {
            var ftext = ((form.getAttribute('action') || '') + ' ' + (form.getAttribute('role') || '') + ' ' +
              (form.getAttribute('class') || '') + ' ' + (form.id || '')).toLowerCase();
            if (/search|query|find/.test(ftext)) score += 35;
          }
          if (el.getAttribute('enterkeyhint') === 'search') score += 20;
          var rect = el.getBoundingClientRect();
          if (rect.top < window.innerHeight * 0.5) score += 5;
        } catch (e) {}
        if (el.form) score += 4;
        if (score > bestScore) { bestScore = score; best = el; }
      }
    }
    if (best && bestScore >= 40) return best;
    // A lone visible text field on the page is likely a search box.
    var fallback = null;
    var count = 0;
    for (var r2 = 0; r2 < rs.length; r2++) {
      var list = [];
      try { list = rs[r2].querySelectorAll('input'); } catch (e) {}
      for (var j = 0; j < list.length; j++) {
        var cand = list[j];
        if (!textInput(cand) || !visible(cand)) continue;
        if (/newsletter|subscribe|login|password|comment|review|coupon|promo/i.test(attrText(cand))) continue;
        fallback = cand; count++;
      }
    }
    return count === 1 ? fallback : null;
  }

  function setValue(el, value) {
    try {
      var proto = el.tagName === 'TEXTAREA' ? window.HTMLTextAreaElement.prototype : window.HTMLInputElement.prototype;
      var desc = Object.getOwnPropertyDescriptor(proto, 'value');
      if (desc && desc.set) desc.set.call(el, value); else el.value = value;
    } catch (e) { try { el.value = value; } catch (e2) {} }
  }

  function fire(el, type) {
    try { el.dispatchEvent(new Event(type, { bubbles: true, cancelable: true })); } catch (e) {}
  }

  function key(el, type) {
    try {
      var ev = new KeyboardEvent(type, { key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true, cancelable: true });
      el.dispatchEvent(ev);
    } catch (e) {}
  }

  function findSubmitButton(form) {
    if (!form) return null;
    try {
      var buttons = form.querySelectorAll('button,input[type="submit"],input[type="image"]');
      for (var i = 0; i < buttons.length; i++) {
        var b = buttons[i];
        if (!visible(b)) continue;
        var t = (b.getAttribute('type') || '').toLowerCase();
        var label = ((b.innerText || '') + ' ' + (b.getAttribute('aria-label') || '') + ' ' + (b.getAttribute('title') || '')).trim();
        if (/clear|close|cancel|remove|delete/i.test(label)) continue;
        if (t === 'submit' || t === 'image' || /search|go|find/i.test(label)) return b;
      }
    } catch (e) {}
    return null;
  }

  function findViewAll() {
    var best = null;
    var bestScore = -1;
    var rs = roots();
    for (var r = 0; r < rs.length; r++) {
      var els = [];
      try { els = rs[r].querySelectorAll('a,button,[role="button"]'); } catch (e) {}
      for (var i = 0; i < els.length; i++) {
        var el = els[i];
        if (!visible(el)) continue;
        var text = ((el.innerText || '') + ' ' + (el.getAttribute('aria-label') || '') + ' ' +
          (el.getAttribute('title') || '')).trim();
        if (!/view all results|see all results|all results|search results/i.test(text)) continue;
        var score = el.tagName === 'A' ? 10 : 5;
        try {
          var rect = el.getBoundingClientRect();
          if (rect.top < window.innerHeight * 0.6) score += 3;
        } catch (e) {}
        if (score > bestScore) { bestScore = score; best = el; }
      }
    }
    return best;
  }

  function clickSearchButtonNear(input) {
    var node = input.parentElement;
    for (var depth = 0; depth < 3 && node; depth++, node = node.parentElement) {
      var buttons = [];
      try { buttons = node.querySelectorAll('button,[role="button"],input[type="submit"],input[type="image"],a'); } catch (e) {}
      for (var i = 0; i < buttons.length; i++) {
        var b = buttons[i];
        if (!visible(b)) continue;
        if (b === input) continue;
        var label = ((b.innerText || '') + ' ' + (b.getAttribute('aria-label') || '') + ' ' + (b.getAttribute('title') || '')).trim();
        if (/clear|close|cancel|remove|delete/i.test(label)) continue;
        if (searchLike(b) || b.type === 'submit') {
          try { b.click(); return true; } catch (e) {}
        }
      }
    }
    return false;
  }

  function submitInput(input) {
    var form = input.form || (input.closest ? input.closest('form') : null);
    var same = false;
    try {
      same = input.__lemonaryTypedQuery === query ||
        String(input.value || '').trim().toLowerCase() === query.trim().toLowerCase();
    } catch (e) {}
    if (!same) {
      try { input.focus(); } catch (e) {}
      setValue(input, query);
      fire(input, 'input');
      fire(input, 'change');
      fire(input, 'keyup');
      try { input.__lemonaryTypedQuery = query; input.__lemonarySearchTries = 1; } catch (e) {}
      // Let suggestion dropdowns open first; the next pass clicks a
      // "View all results" link or submits the form.
      return 'typed';
    }
    var tries = 1;
    try {
      tries = (input.__lemonarySearchTries || 1) + 1;
      input.__lemonarySearchTries = tries;
    } catch (e) {}
    var viewAll = findViewAll();
    if (viewAll) {
      try {
        viewAll.click();
        var navigating = viewAll.tagName === 'A' && !!(viewAll.getAttribute('href'));
        return { status: 'submitted', found: true, navigating: navigating };
      } catch (e) {}
    }
    if (form) {
      var button = findSubmitButton(form);
      if (button) {
        try { button.click(); return 'submitted'; } catch (e) {}
      }
    }
    // Give suggestion dropdowns a few passes to appear before falling back
    // to pressing Enter or submitting the form.
    if (tries < 4) return 'typed';
    if (form) {
      try {
        if (typeof form.requestSubmit === 'function') { form.requestSubmit(); return 'submitted'; }
        form.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
        return 'submitted';
      } catch (e) {}
    }
    if (clickSearchButtonNear(input)) return 'submitted';
    key(input, 'keydown');
    key(input, 'keypress');
    key(input, 'keyup');
    return 'submitted';
  }

  function findToggle() {
    var rs = roots();
    var best = null;
    var bestScore = -1;
    for (var r = 0; r < rs.length; r++) {
      var els = [];
      try { els = rs[r].querySelectorAll('button,[role="button"],a,[aria-label],[title]'); } catch (e) {}
      for (var i = 0; i < els.length; i++) {
        var el = els[i];
        if (!visible(el)) continue;
        var text = attrText(el);
        if (!/search|magnify|glass|find/i.test(text)) continue;
        var score = 1;
        if (el.tagName === 'BUTTON' || el.getAttribute('role') === 'button') score += 5;
        if (el.tagName === 'A') score += 2;
        try {
          var rect = el.getBoundingClientRect();
          if (rect.top < window.innerHeight * 0.35) score += 3;
        } catch (e) {}
        if (score > bestScore) { bestScore = score; best = el; }
      }
    }
    return best;
  }

  var input = findInput();
  if (input) {
    var result = submitInput(input);
    if (typeof result === 'string') return JSON.stringify({ status: result, found: true });
    result.found = true;
    return JSON.stringify(result);
  }
  var toggle = findToggle();
  if (toggle) {
    try { toggle.click(); } catch (e) {}
    return JSON.stringify({ status: 'clicked', found: false });
  }
  return JSON.stringify({ status: 'notFound', found: false });
};
