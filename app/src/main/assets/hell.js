window.HellCallbacks = window.HellCallbacks || {};
(function () {
  var modules = [];
  var active = 0;

  function cfg() {
    return window.HELL_CONFIG || { appName: 'تطبيقي', accent: '#7C4DFF', modules: [], settings: {} };
  }

  function bridge() { return window.HellNative || null; }

  function store(key, fallback) {
    try {
      var raw = localStorage.getItem('hell_' + key);
      return raw === null ? fallback : JSON.parse(raw);
    } catch (e) { return fallback; }
  }

  function save(key, value) {
    try { localStorage.setItem('hell_' + key, JSON.stringify(value)); } catch (e) {}
  }

  function el(tag, cls, html) {
    var node = document.createElement(tag);
    if (cls) node.className = cls;
    if (html !== undefined && html !== null) node.innerHTML = html;
    return node;
  }

  function esc(s) {
    return String(s === null || s === undefined ? '' : s).replace(/[&<>"']/g, function (c) {
      return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c];
    });
  }

  function toast(msg) {
    var t = el('div', 'toast', esc(msg));
    document.body.appendChild(t);
    setTimeout(function () { if (t.parentNode) t.parentNode.removeChild(t); }, 2600);
  }

  function fileInput(cb, camera) {
    var inp = el('input');
    inp.type = 'file';
    inp.accept = 'image/*';
    if (camera) inp.setAttribute('capture', 'environment');
    inp.style.display = 'none';
    document.body.appendChild(inp);
    inp.onchange = function () {
      var f = inp.files && inp.files[0];
      if (!f) { cb(null); return; }
      var reader = new FileReader();
      reader.onload = function () { cb(String(reader.result)); };
      reader.readAsDataURL(f);
    };
    inp.click();
  }

  function nativeCall(method, cb) {
    var name = 'cb' + Date.now() + Math.floor(Math.random() * 100000);
    window.HellCallbacks[name] = function (data) {
      delete window.HellCallbacks[name];
      cb(data);
    };
    bridge()[method](name);
  }

  var native = {
    get available() { return !!bridge(); },
    pickImage: function (cb) {
      if (bridge()) nativeCall('pickImage', cb); else fileInput(cb, false);
    },
    takePhoto: function (cb) {
      if (bridge()) nativeCall('takePhoto', cb); else fileInput(cb, true);
    },
    notify: function (title, body) {
      if (bridge()) {
        bridge().requestNotificationPermission();
        bridge().notify(title, body);
        return true;
      }
      if (window.Notification) {
        if (Notification.permission === 'granted') { new Notification(title, { body: body }); return true; }
        if (Notification.permission !== 'denied') {
          Notification.requestPermission().then(function (p) {
            if (p === 'granted') new Notification(title, { body: body });
          });
          return true;
        }
      }
      toast(title + ' — ' + body);
      return false;
    },
    toast: function (m) { if (bridge()) bridge().toast(m); else toast(m); },
    vibrate: function (ms) {
      if (bridge()) bridge().vibrate(ms);
      else if (navigator.vibrate) navigator.vibrate(ms);
    },
    share: function (text) {
      if (bridge()) bridge().share(text);
      else if (navigator.share) navigator.share({ text: text });
      else toast('المشاركة مش متاحة هنا');
    },
    openUrl: function (url) {
      if (bridge()) bridge().openUrl(url);
      else window.open(url, '_blank');
    }
  };


  var failedModules = {};

  function renderModuleError(page, m, e) {
    var box = el('div', 'card');
    box.appendChild(el('h2', 'h2', 'الميزة دي مش شغالة دلوقتي'));
    box.appendChild(el('p', 'muted', 'موديول "' + esc(m.title || m.id) + '" حصل فيه خطأ، والتطبيق باقي شغال عادي.'));
    var detail = el('pre', 'err', esc(String((e && e.message) || e)));
    detail.style.whiteSpace = 'pre-wrap';
    detail.style.fontSize = '12px';
    box.appendChild(detail);
    var retry = el('button', 'btn ghost', 'حاول تاني');
    retry.onclick = function () { show(active); };
    box.appendChild(retry);
    page.appendChild(box);
  }

  function showGlobalError(msg) {
    var bar = document.getElementById('hellErrorBar');
    if (!bar) {
      bar = el('div', 'toast');
      bar.id = 'hellErrorBar';
      bar.style.bottom = '120px';
      document.body.appendChild(bar);
    }
    bar.textContent = 'حصل خطأ في التطبيق، بس باقي الميزات شغالة.';
    bar.style.display = 'block';
    clearTimeout(bar.__t);
    bar.__t = setTimeout(function () { bar.style.display = 'none'; }, 4000);
    try { window.__hellErrors = (window.__hellErrors || []).concat([String(msg)]).slice(-20); } catch (err) {}
  }

  function registerModule(m) { modules.push(m); }

  function show(i) {
    var list = window.__hellList || [];
    var m = list[i];
    if (!m) return;
    if (window.__hellActive && window.__hellActive.destroy) {
      try { window.__hellActive.destroy(); } catch (e) { showGlobalError('destroy: ' + ((e && e.message) || e)); }
    }
    window.__hellActive = m;
    active = i;
    var tabs = document.querySelectorAll('#tabbar .tab');
    for (var t = 0; t < tabs.length; t++) tabs[t].classList.toggle('active', t === i);
    // The strip scrolls horizontally, so the tab that was just opened has to be
    // brought into view or it stays off-screen on the side it was opened from.
    if (tabs[i] && tabs[i].scrollIntoView) {
      try { tabs[i].scrollIntoView({ block: 'nearest', inline: 'nearest' }); } catch (e) {}
    }
    var screen = document.getElementById('screen');
    if (!screen) return;
    screen.innerHTML = '';
    var page = el('div', 'page');
    screen.appendChild(page);
    try {
      m.render(page, { config: cfg(), native: native, module: m });
      delete failedModules[m.id];
    } catch (e) {
      failedModules[m.id] = String((e && e.message) || e);
      renderModuleError(page, m, e);
    }
    screen.scrollTop = 0;
  }

  function refresh() { show(active); }

  function openAbout() {
    var c = cfg();
    var screen = document.getElementById('screen');
    screen.innerHTML = '';
    var page = el('div', 'page');
    page.appendChild(el('h2', 'h2', esc(c.appName || '')));
    page.appendChild(el('p', 'muted', 'اتبنى بـ Hell Builder'));
    var bad = Object.keys(failedModules);
    if (bad.length) {
      page.appendChild(el('p', 'err', 'موديولات فيها مشاكل: ' + bad.join('، ')));
    }
    var ul = el('ul', 'plain');
    (c.modules || []).forEach(function (m) {
      ul.appendChild(el('li', null, esc((m.icon || '') + ' ' + (m.title || m.id))));
    });
    page.appendChild(ul);
    var back = el('button', 'btn ghost', 'رجوع');
    back.onclick = function () { show(active); };
    page.appendChild(back);
    screen.appendChild(page);
  }

  // If the native side is missing a method a screen needs, say which one by
  // name instead of throwing "is not a function" inside a module.
  function checkBridge() {
    var b = window.HellNative;
    if (!b) return;
    var need = ['setBot', 'startModuleService', 'stopModuleService', 'moduleServiceRunning',
      'moduleStatus', 'setModuleConfig', 'getModuleConfig', 'permissionState', 'ask',
      'sendTest', 'hideIcon', 'iconHidden', 'openModuleActivity', 'moduleServiceAction', 'batteryExempt', 'requestBatteryExempt', 'armedState', 'prefGet', 'prefSet', 'notificationAccess', 'openNotificationAccess', 'batteryState', 'openAppSettings', 'exportConfig', 'importConfig', 'backupPath',
      'notify', 'toast', 'vibrate', 'share', 'openUrl', 'pickImage', 'takePhoto'];
    var missing = [];
    for (var i = 0; i < need.length; i++) {
      if (typeof b[need[i]] !== 'function') missing.push(need[i]);
    }
    if (missing.length) showGlobalError('الجسر ناقص: ' + missing.join('، '));
  }

  function start() {
    checkBridge();
    var c = cfg();
    document.documentElement.style.setProperty('--accent', c.accent || '#7C4DFF');
    var title = document.getElementById('appTitle');
    if (title) title.textContent = c.appName || 'تطبيقي';
    var entries = c.modules || [];
    var list = [];
    entries.forEach(function (entry) {
      for (var i = 0; i < modules.length; i++) {
        if (modules[i].id === entry.id) {
          list.push({
            id: modules[i].id,
            title: entry.title || modules[i].title || modules[i].id,
            icon: entry.icon || modules[i].icon || '.',
            render: modules[i].render
          });
          return;
        }
      }
    });
    var screen = document.getElementById('screen');
    if (!list.length) {
      if (screen) screen.appendChild(el('div', 'card', 'مفيش موديولات مفعّلة في التطبيق ده.'));
      return;
    }
    window.__hellList = list;
    var nav = document.getElementById('tabbar');
    nav.innerHTML = '';
    list.forEach(function (m, i) {
      var b = el('button', 'tab');
      b.appendChild(el('span', 'tab-ico', esc(m.icon || '•')));
      b.appendChild(el('span', 'tab-lbl', esc(m.title || m.id)));
      b.onclick = function () { show(i); };
      nav.appendChild(b);
    });
    var about = document.getElementById('aboutBtn');
    if (about) about.onclick = openAbout;
    show(0);
  }

  window.onerror = function (msg, src, line) {
    showGlobalError(msg + ' @' + (src || '') + ':' + (line || 0));
    return false;
  };
  window.addEventListener('unhandledrejection', function (ev) {
    showGlobalError((ev && ev.reason && ev.reason.message) || 'promise error');
  });

  window.Hell = {
    registerModule: registerModule,
    start: start,
    show: show,
    refresh: refresh,
    store: store,
    conn: function () { return store('conn', null); },
    failed: function () { return failedModules; },
    save: save,
    el: el,
    esc: esc,
    toast: toast,
    native: native,
    cfg: cfg
  };
})();
