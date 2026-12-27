(function () {
  // Generic click-hijack guard, injected at document start into every frame.
  //
  // Popunder ad scripts sometimes lay an empty, fully transparent element over
  // the whole viewport at the maximum z-index, so the next tap is swallowed
  // and turned into an ad click. That blocks real controls, including embedded
  // video players that live in cross-origin iframes. There is no site-specific
  // selector here: an element is only removed when it is an empty transparent
  // sheet covering the viewport at an extreme z-index.
  if (window.__lemonaryTapGuard) return;
  window.__lemonaryTapGuard = true;

  var MIN_Z = 10000;
  var MEDIA_OR_CONTROLS = 'img,video,canvas,svg,picture,iframe,button,a,input,select,textarea,[role="dialog"],[role="alertdialog"],[role="button"],[aria-label]';

  function transparent(color) {
    if (!color || color === 'transparent') return true;
    var m = /^rgba?\(([^)]+)\)$/.exec(color);
    if (!m) return false;
    var parts = m[1].split(',');
    if (parts.length < 4) return true;
    return parseFloat(parts[3]) <= 0.01;
  }

  function isRootOrBody(el) {
    return !el || el === document.documentElement || el === document.body;
  }

  function noContent(el) {
    return !(el.textContent || '').trim() && !el.querySelector(MEDIA_OR_CONTROLS);
  }

  function looksLikeHijack(el) {
    if (!el || el.nodeType !== 1 || isRootOrBody(el)) return false;
    var tag = el.tagName;
    if (tag === 'HTML' || tag === 'BODY' || tag === 'DIALOG') return false;
    if (el.getAttribute('role') === 'dialog' || el.getAttribute('role') === 'alertdialog') return false;
    if (el.closest('[role="dialog"], [role="alertdialog"], dialog')) return false;
    var s = getComputedStyle(el);
    if (s.display === 'none' || s.visibility === 'hidden') return false;
    if (s.pointerEvents === 'none') return false;
    if (s.position !== 'absolute' && s.position !== 'fixed') return false;
    var z = parseInt(s.zIndex, 10);
    if (!(z >= MIN_Z)) return false;
    if (!transparent(s.backgroundColor) || s.backgroundImage !== 'none') return false;
    if (noContent(el)) {
      var r = el.getBoundingClientRect();
      var vw = window.innerWidth || document.documentElement.clientWidth || 0;
      var vh = window.innerHeight || document.documentElement.clientHeight || 0;
      if (vw >= 40 && vh >= 40 && r.width >= vw * 0.8 && r.height >= vh * 0.8) return true;
    }
    return false;
  }

  function absorbWrapper(el) {
    // Climb from the intercepting sheet to an empty transparent wrapper around
    // it (the ad script's own container), so removing it cannot leave half a
    // wrapper behind for the script to reuse.
    var top = el;
    var p = el.parentElement;
    while (p && !isRootOrBody(p)) {
      var s = getComputedStyle(p);
      if ((s.position === 'absolute' || s.position === 'fixed') &&
          parseInt(s.zIndex, 10) >= MIN_Z &&
          transparent(s.backgroundColor) &&
          s.backgroundImage === 'none' &&
          noContent(p)) {
        top = p;
        p = p.parentElement;
      } else {
        break;
      }
    }
    return top;
  }

  function sweep(root) {
    if (!root || root.nodeType !== 1) return;
    if (looksLikeHijack(root)) {
      absorbWrapper(root).remove();
      return;
    }
    var divs = root.querySelectorAll('div');
    for (var i = 0; i < divs.length; i++) {
      var el = divs[i];
      if (el.isConnected && looksLikeHijack(el)) absorbWrapper(el).remove();
    }
  }

  var queue = [];
  var scheduled = false;
  function flush() {
    scheduled = false;
    var pending = queue;
    queue = [];
    for (var i = 0; i < pending.length; i++) {
      var n = pending[i];
      if (n && n.isConnected) sweep(n);
    }
  }
  function schedule(node) {
    queue.push(node);
    if (scheduled) return;
    scheduled = true;
    if (window.requestAnimationFrame) window.requestAnimationFrame(flush);
    else setTimeout(flush, 16);
  }

  function start() {
    var root = document.documentElement;
    if (!root) return;
    sweep(root);
    var observer = new MutationObserver(function (mutations) {
      for (var i = 0; i < mutations.length; i++) {
        var added = mutations[i].addedNodes;
        for (var j = 0; j < added.length; j++) {
          if (added[j].nodeType === 1) schedule(added[j]);
        }
      }
    });
    observer.observe(root, { childList: true, subtree: true });
  }

  if (document.documentElement) start();
  else document.addEventListener('DOMContentLoaded', start, { once: true });

  // ---------------------------------------------------- media pause bridge
  // The hidden warm browser keeps its page loaded. Native calls the top
  // frame's __lemonaryPauseMedia() when the browser closes; each frame pauses
  // its own <video>/<audio> and forwards the message to every child iframe,
  // including iframes inside open shadow roots. Without this, a cross-origin
  // player kept playing after the browser was closed.
  function pauseLocalMedia() {
    var media = document.querySelectorAll('video, audio');
    for (var i = 0; i < media.length; i++) {
      try { if (!media[i].paused) media[i].pause(); } catch (e) {}
    }
  }

  function forwardPause(node) {
    if (!node || node.nodeType !== 1) return;
    var tag = node.tagName;
    if (tag === 'IFRAME' || tag === 'FRAME') {
      try {
        if (node.contentWindow) node.contentWindow.postMessage({ __lemonary: 'pause-media' }, '*');
      } catch (e) {}
      return;
    }
    if (node.shadowRoot) {
      var shadowKids = node.shadowRoot.children;
      for (var s = 0; s < shadowKids.length; s++) forwardPause(shadowKids[s]);
    }
    var kids = node.children;
    if (kids) {
      for (var i = 0; i < kids.length; i++) forwardPause(kids[i]);
    }
  }

  function broadcastPause() {
    pauseLocalMedia();
    if (document.documentElement) forwardPause(document.documentElement);
  }

  window.__lemonaryPauseMedia = broadcastPause;
  window.addEventListener('message', function (event) {
    var data = event && event.data;
    if (data && typeof data === 'object' && data.__lemonary === 'pause-media') {
      broadcastPause();
    }
  });

  // ------------------------------------------------- media playback bridge
  // Tells the visible browser's native bridge whether this frame currently
  // has media playing, so it can keep the screen on outside fullscreen. Hidden
  // sync workers have no bridge object, so this is a harmless no-op there.
  var frameKey = 'f' + Math.random().toString(36).slice(2) + Date.now();
  var lastSent = null;
  function anyPlayingLocal() {
    var media = document.querySelectorAll('video, audio');
    for (var i = 0; i < media.length; i++) {
      var m = media[i];
      try {
        if (!m.paused && !m.ended) return true;
      } catch (e) {}
    }
    return false;
  }
  function reportPlayback(force) {
    if (!window.LemonaryPlayback) return;
    var playing = anyPlayingLocal();
    if (!force && playing === lastSent) return;
    lastSent = playing;
    try {
      if (window.LemonaryPlayback.setPlaying) window.LemonaryPlayback.setPlaying(frameKey, playing);
    } catch (e) {}
  }
  var mediaEvents = ['play', 'playing', 'pause', 'ended', 'emptied', 'abort', 'waiting', 'stalled', 'canplay'];
  for (var e = 0; e < mediaEvents.length; e++) {
    document.addEventListener(mediaEvents[e], function () { setTimeout(function () { reportPlayback(false); }, 0); }, true);
  }
  setInterval(function () { reportPlayback(false); }, 1500);
  function stopReporting() {
    lastSent = false;
    try {
      if (window.LemonaryPlayback && window.LemonaryPlayback.setPlaying) {
        window.LemonaryPlayback.setPlaying(frameKey, false);
      }
    } catch (e) {}
  }
  window.addEventListener('pagehide', stopReporting);
  window.addEventListener('beforeunload', stopReporting);
})();
