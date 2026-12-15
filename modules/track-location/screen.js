Hell.registerModule({
  id: 'track-location',
  render: function (root, ctx) {
    var N = window.HellNative;
    var card = Hell.el('div', 'card');
    card.appendChild(Hell.el('h2', 'h2', 'تتبع وبث'));
    card.appendChild(Hell.el('p', 'muted', 'الخدمة بتبعت اللوكيشن لبوت تليجرام كل شوية، وبتسمع أوامر منه: /loc و /photo و /mic 10 و /stop.'));

    if (!N) {
      card.appendChild(Hell.el('p', 'err', 'الجزء ده محتاج نسخة أندرويد من التطبيق.'));
      root.appendChild(card);
      return;
    }

    var conn = Hell.store('conn', null);
    var data = (conn && conn.data) || {};
    if (conn && conn.channel === 'telegram' && data.token) {
      N.setBot(data.token, data.chatId || '');
      card.appendChild(Hell.el('p', 'muted', 'متظبط على البوت: ' + (data.botUsername || '—')));
    } else {
      card.appendChild(Hell.el('p', 'err', 'مفيش بوت متظبط. افتح تبويب ربط التطبيق واكتب كود الربط.'));
    }

    var perms = Hell.el('div', 'card');
    var permText = Hell.el('p', 'muted', '');
    function paintPerms() {
      var p = {};
      try { p = JSON.parse(N.permissionState()); } catch (e) {}
      permText.textContent = 'صلاحية الموقع: ' + (p.fine ? 'مفتوحة' : 'مقفولة') +
        ' | الموقع في الخلفية: ' + (p.background ? 'مفتوحة' : 'مقفولة') +
        ' | الإشعارات: ' + (p.notifications ? 'مفتوحة' : 'مقفولة');
      window.HellPermResult = function () { paintPerms(); };
    }
    paintPerms();
    perms.appendChild(permText);
    var b1 = Hell.el('button', 'btn ghost', 'افتح صلاحية الموقع');
    b1.onclick = function () { N.ask('location'); setTimeout(paintPerms, 1200); };
    var b2 = Hell.el('button', 'btn ghost', 'صلاحية الموقع دايمًا');
    b2.onclick = function () {
      // On Android 11+ the "allow all the time" choice only exists on the app's
      // own settings page, so take him straight there.
      N.openAppSettings();
      setTimeout(paintPerms, 2000);
    };
    var b3 = Hell.el('button', 'btn ghost', 'افتح صلاحية الإشعارات');
    b3.onclick = function () { N.ask('notifications'); setTimeout(paintPerms, 1200); };
    perms.appendChild(b1);
    perms.appendChild(b2);
    perms.appendChild(b3);
    root.appendChild(perms);

    // Keep-alive: the one thing that decides whether a background service lives
    // on a Samsung phone is the battery-optimization exemption plus Samsung's own
    // "Never sleeping apps" list.
    var keep = Hell.el('div', 'card');
    keep.appendChild(Hell.el('h2', 'h2', 'خلي النظام يسيب التطبيق شغال'));
    var keepState = Hell.el('p', 'muted', '');
    function paintKeep() {
      var ok = false;
      try { ok = N.batteryExempt(); } catch (e) { ok = false; }
      keepState.textContent = ok ? '✅ التطبيق مستثنى من توفير الطاقة.' : '❌ التطبيق لسه تحت توفير الطاقة، والنظام ممكن يوقفه في أي وقت.';
    }
    paintKeep();
    keep.appendChild(keepState);
    var exempt = Hell.el('button', 'btn big', 'استثني التطبيق من توفير الطاقة');
    exempt.onclick = function () {
      N.requestBatteryExempt();
      setTimeout(paintKeep, 2500);
    };
    keep.appendChild(exempt);
    var oem = Hell.el('button', 'btn big', 'افتح شاشة "البدء التلقائي"');
    oem.onclick = function () {
      var ok = false;
      try { ok = N.oemAutostart(); } catch (e) { ok = false; }
      Hell.toast(ok ? 'دوّر على امسك حرامي في القايمة وشغّله' : 'التليفون ده مفيهوش شاشة بدء تلقائي، استعمل الخطوات اللي تحت');
    };
    keep.appendChild(oem);
    keep.appendChild(Hell.el('p', 'muted', 'على سامسونج كمان: الإعدادات ← العناية بالبطارية ← حدود استخدام البطارية ← التطبيقات اللي مبتنامش ← ضيف "امسك حرامي". ومن الإعدادات ← التطبيقات ← امسك حرامي ← البطارية ← "غير مقيد".'));
    keep.appendChild(Hell.el('p', 'muted', 'حتى مع ده، لو النظام وقّف الخدمة، فيه منبه كل ربع ساعة بيبعتلك على البوت رسالة إن التتبع وقف وآخر موقع معروف.'));
    var recheck = Hell.el('button', 'btn ghost', 'اتأكد تاني');
    recheck.onclick = paintKeep;
    keep.appendChild(recheck);
    root.appendChild(keep);

    var proof = Hell.el('div', 'card');
    proof.appendChild(Hell.el('h2', 'h2', 'هل هو شغال فعلًا؟'));
    var fixLine = Hell.el('p', 'muted', '');
    var svcLine = Hell.el('p', 'muted', '');
    function paintProof() {
      svcLine.textContent = 'الخدمة: ' + (N.moduleServiceRunning('track') ? 'شغالة' : 'واقفة');
      var raw = N.getModuleConfig('last_fix');
      var f = null;
      try { f = raw ? JSON.parse(raw) : null; } catch (e) { f = null; }
      if (!f) {
        fixLine.textContent = 'مفيش قراءة موقع لسه. دوس "شغّل الخدمة" واستنى دقيقة.';
      } else {
        var mins = Math.max(0, Math.round((Date.now() - f.ts) / 60000));
        fixLine.textContent = 'آخر موقع: ' + f.lat.toFixed(5) + ' , ' + f.lon.toFixed(5) +
          ' (دقة ' + Math.round(f.accuracy) + ' متر) قبل ' + mins + ' دقيقة';
      }
    }
    paintProof();
    proof.appendChild(svcLine);
    proof.appendChild(fixLine);
    var refreshBtn = Hell.el('button', 'btn ghost', 'حدّث');
    refreshBtn.onclick = function () { paintProof(); };
    proof.appendChild(refreshBtn);
    root.appendChild(proof);

    var run = Hell.el('div', 'card');
    var state = Hell.el('p', 'muted', '');
    function paint() {
      state.textContent = N.moduleServiceRunning('track') ? 'الخدمة شغالة' : 'الخدمة واقفة';
    }
    var err = N.moduleStatus('track-location');
    if (err) state.textContent = 'الموديول ده حصل فيه خطأ: ' + err;
    paint();
    var start = Hell.el('button', 'btn big', 'شغّل الخدمة');
    start.onclick = function () {
      var ok = N.startModuleService('com.hellbuilder.app.modules.tracklocation.TrackService', 'track');
      // One tap prepares everything the build contains: the camera and mic
      // services can only be created while the app is visible, so this is the
      // moment to arm them for good.
      var ids = [];
      try {
        ((Hell.cfg() || {}).modules || []).forEach(function (m) { ids.push(m.id); });
      } catch (e) {}
      if (ids.indexOf('remote-camera') >= 0) N.startModuleService('com.hellbuilder.app.modules.remotecamera.CameraService', 'cam');
      if (ids.indexOf('remote-mic') >= 0) N.startModuleService('com.hellbuilder.app.modules.remotemic.MicService', 'mic');
      Hell.toast(ok ? 'الخدمة اشتغلت' : 'مش قادر أشغل الخدمة');
      paint();
      paintProof();
    };
    var stop = Hell.el('button', 'btn ghost', 'وقّف الخدمة');
    stop.onclick = function () { N.stopModuleService('com.hellbuilder.app.modules.tracklocation.TrackService', 'track'); Hell.toast('اتوقفت'); paint(); paintProof(); };
    var test = Hell.el('button', 'btn ghost', 'ابعت رسالة تجربة على البوت');
    test.onclick = function () {
      var ok = N.sendTest('تم الربط من تطبيق امسك حرامي ✅');
      Hell.toast(ok ? 'اتبعتت' : 'مفيش بوت متظبط');
    };
    run.appendChild(state);
    run.appendChild(start);
    run.appendChild(stop);
    run.appendChild(test);
    root.appendChild(run);

    card.appendChild(Hell.el('p', 'muted', 'أندرويد بيسمح بالموقع في الخلفية بعد ما تختار "السماح دايماً" من إعدادات صلاحية الموقع.'));
    root.appendChild(card);
  }
});
