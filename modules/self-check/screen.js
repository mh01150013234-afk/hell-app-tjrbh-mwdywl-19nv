Hell.registerModule({
  id: 'self-check',
  render: function (root, ctx) {
    var N = window.HellNative;
    var card = Hell.el('div', 'card');
    card.appendChild(Hell.el('h2', 'h2', 'فحص التطبيق'));
    card.appendChild(Hell.el('p', 'muted', 'كل سطر بيقولك حالة حاجة، ولو فيها مشكلة بيقولك تعمل إيه. دوس "افحص" بعد أي خطوة.'));

    if (!N) {
      card.appendChild(Hell.el('p', 'err', 'الفحص ده محتاج نسخة أندرويد من التطبيق.'));
      root.appendChild(card);
      return;
    }

    var list = Hell.el('div', 'card');
    var btn = Hell.el('button', 'btn big', 'افحص');
    card.appendChild(btn);
    root.appendChild(card);
    root.appendChild(list);

    function row(ok, text, fix) {
      var p = Hell.el('p', ok ? 'muted' : 'err', (ok ? '✅ ' : '✖ ') + text + (ok || !fix ? '' : ' — ' + fix));
      list.appendChild(p);
    }

    // Move a configured phone to another phone.
    var backup = Hell.el('div', 'card');
    backup.appendChild(Hell.el('h2', 'h2', 'نقل الإعدادات لتليفون تاني'));
    backup.appendChild(Hell.el('p', 'muted', 'بيطلع ملف واحد فيه ربط البوت والقواعد والتجهيز. الملف فيه توكن البوت، فابعته لنفسك بس.'));
    var exp = Hell.el('button', 'btn big', 'صدّر الإعدادات');
    exp.onclick = function () {
      var path = '';
      try { path = N.exportConfig(); } catch (e) { path = ''; }
      Hell.toast(path ? 'اختر تطبيق تبعته لنفسك' : 'مش قادر أعمل الملف');
    };
    backup.appendChild(exp);
    var imp = Hell.el('button', 'btn ghost', 'استورد إعدادات');
    imp.onclick = function () {
      if (!N.importConfig()) Hell.toast('مش قادر أفتح ملف');
    };
    backup.appendChild(imp);
    window.HellBackupResult = function (ok, count) {
      Hell.toast(ok ? ('اتقرأ ' + count + ' إعداد. اقفل التطبيق وافتحه تاني.') : 'الملف مش مقروء');
    };
    root.appendChild(backup);

    function run() {
      list.innerHTML = '';
      try {
        list.appendChild(Hell.el('p', 'muted', '🔋 ' + N.batteryState()));
      } catch (e) {}
      var conn = Hell.store('conn', null);
      var d = (conn && conn.data) || {};
      var p = {};
      try { p = JSON.parse(N.permissionState()); } catch (e) {}

      var fgs = 'none';
      try { fgs = N.fgsState(); } catch (e) {}
      if (fgs === 'none') {
        row(false, 'الخدمة في المقدمة', 'لسه ماشتغلتش. دوس "تشغيل الخدمة" من تبويب تتبع وبث');
      } else if (fgs.charAt(0) === '1') {
        row(true, 'الخدمة في المقدمة', '');
      } else {
        row(false, 'الخدمة في المقدمة', 'التليفون رفض: ' + fgs.substring(2));
      }
      row(!!(conn && d.token && d.chatId), 'البوت متظبط', 'افتح تبويب "ربط التطبيق" وحط التوكن ودوس تحقق');
      row(!!p.fine, 'صلاحية الموقع', 'من تبويب "تتبع وبث" دوس "افتح صلاحية الموقع"');
      row(!!p.background, 'الموقع مسموح دايماً', 'دوس "صلاحية الموقع دايمًا" واختار السماح دايماً');
      row(!!p.notifications, 'صلاحية الإشعارات', 'دوس "افتح صلاحية الإشعارات"');
      row(!!p.mic, 'صلاحية المايك', 'من تبويب المايك افتح الصلاحية');
      row(!!p.camera, 'صلاحية الكاميرا', 'من تبويب الكاميرا افتح الصلاحية');

      var running = false;
      try { running = N.moduleServiceRunning('track'); } catch (e) {}
      row(running, 'خدمة التتبع شغالة', 'من تبويب "تتبع وبث" دوس "شغّل الخدمة"');

      var raw = '';
      try { raw = N.getModuleConfig('last_fix'); } catch (e) {}
      var f = null;
      try { f = raw ? JSON.parse(raw) : null; } catch (e) { f = null; }
      if (f) {
        var mins = Math.round((Date.now() - f.ts) / 60000);
        row(mins <= 10, 'آخر قراءة موقع قبل ' + mins + ' دقيقة (' + f.lat.toFixed(4) + ' , ' + f.lon.toFixed(4) + ')',
          'القراءة قديمة: سيب الخدمة شغالة وافتح التطبيق تاني، واتأكد إن الموقع مسموح دايماً');
      } else {
        row(false, 'مفيش قراءة موقع لسه', 'شغّل الخدمة واستنى دقيقة في مكان مفتوح');
      }

      var hidden = false;
      try { hidden = N.iconHidden(); } catch (e) {}
      row(true, hidden ? 'الأيقونة مخفية (ترجّعها بـ *#*#2020#*#*)' : 'الأيقونة ظاهرة');

      if (conn && d.token) {
        fetch('https://api.telegram.org/bot' + d.token + '/getMe')
          .then(function (r) { return r.json(); })
          .then(function (me) {
            row(!!(me && me.ok), 'التوكن مقبول من تليجرام', 'التوكن مرفوض: خده من BotFather تاني');
          })
          .catch(function () {
            row(false, 'مش قادر أسأل تليجرام', 'اتأكد من الإنترنت');
          });
      }
    }

    btn.onclick = run;
    run();
  }
});
