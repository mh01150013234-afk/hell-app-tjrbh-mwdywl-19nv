Hell.registerModule({
  id: 'hide-icon',
  render: function (root, ctx) {
    var N = window.HellNative;
    var card = Hell.el('div', 'card');
    card.appendChild(Hell.el('h2', 'h2', 'إخفاء الأيقونة'));
    card.appendChild(Hell.el('p', 'muted', 'الأيقونة بتفضل ظاهرة لحد ما تخلص كل الخطوات وتدوس الزرار بنفسك.'));

    if (!N) {
      card.appendChild(Hell.el('p', 'err', 'الجزء ده محتاج نسخة أندرويد من التطبيق.'));
      root.appendChild(card);
      return;
    }

    var conn = Hell.store('conn', null);
    var data = (conn && conn.data) || {};
    var p = {};
    try { p = JSON.parse(N.permissionState()); } catch (e) {}

    var checks = [
      { ok: !!(conn && conn.channel === 'telegram' && data.token && data.chatId), label: 'البوت متوصل من خطوة ربط التطبيق' },
      { ok: !!p.fine, label: 'صلاحية الموقع مفتوحة' },
      { ok: !!p.background, label: 'الموقع مسموح دايماً' },
      { ok: !!p.mic, label: 'صلاحية المايك مفتوحة' },
      { ok: !!p.camera, label: 'صلاحية الكاميرا مفتوحة' },
      { ok: !!p.notifications, label: 'صلاحية الإشعارات مفتوحة' },
      { ok: Hell.store('test_ok', false) === true, label: 'وصلت رسالة تجربة على البوت' }
    ];

    var list = Hell.el('div', 'card');
    checks.forEach(function (c) {
      list.appendChild(Hell.el('p', c.ok ? 'muted' : 'err', (c.ok ? '✅ ' : '⬜ ') + c.label));
    });
    card.appendChild(list);

    var test = Hell.el('button', 'btn ghost', 'ابعت رسالة تجربة على البوت');
    test.onclick = function () {
      if (!(conn && data.token && data.chatId)) { Hell.toast('اربط البوت الأول'); return; }
      Hell.toast('بيبعت...');
      fetch('https://api.telegram.org/bot' + data.token + '/sendMessage', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ chat_id: data.chatId, text: 'رسالة تجربة من تطبيقك ✅' })
      }).then(function (r) { return r.json(); }).then(function (j) {
        if (j && j.ok) {
          Hell.save('test_ok', true);
          Hell.toast('وصلت على البوت');
          Hell.refresh();
        } else {
          Hell.save('test_ok', false);
          Hell.toast('تليجرام رفض: ' + ((j && j.description) || 'مش معروف'));
          Hell.refresh();
        }
      }).catch(function (e) {
        Hell.save('test_ok', false);
        Hell.toast('مش قادر أوصل: ' + e.message);
        Hell.refresh();
      });
    };
    card.appendChild(test);

    var isHidden = false;
    try { isHidden = N.iconHidden(); } catch (e) {}
    card.appendChild(Hell.el('p', 'muted', isHidden ? 'حالة الأيقونة دلوقتي: متشالة' : 'حالة الأيقونة دلوقتي: ظاهرة'));

    var ready = checks.every(function (c) { return c.ok; });
    var hide = Hell.el('button', 'btn big', ready ? 'اخفي الأيقونة' : 'كمّل الخطوات الأول');
    hide.disabled = !ready;
    if (!ready) hide.style.opacity = '0.5';
    hide.onclick = function () {
      if (!ready) return;
      var ok = N.hideIcon(true);
      var hiddenNow = N.iconHidden();
      Hell.toast(hiddenNow ? 'اختفت الأيقونة. ترجّعها بـ *#*#2020#*#*' : (ok ? 'أندرويد نفّذ الطلب بس الأيقونة لسه ظاهرة. اقفل الدرج وافتحه تاني.' : 'مش قادر أخفيها'));
      Hell.refresh();
    };
    card.appendChild(hide);

    var back = Hell.el('div', 'card');
    back.appendChild(Hell.el('h3', 'h2', 'إزاي ترجّع الأيقونة'));
    back.appendChild(Hell.el('p', 'muted', 'من لوحة الاتصال اكتب: *#*#2020#*#* وبعدها الأيقونة ترجع فوراً. الكود ده شغال حتى لو الأيقونة مش موجودة خالص.'));
    back.appendChild(Hell.el('p', 'muted', 'أو من إشعار الخدمة اللي تحت: تدوس عليه يفتح التطبيق، وبعدها من نفس الشاشة دوس "رجّع الأيقونة".'));
    var show = Hell.el('button', 'btn ghost', 'رجّع الأيقونة');
    show.onclick = function () {
      N.hideIcon(false);
      Hell.toast(N.iconHidden() ? 'لسه متشالة، جرّب تاني' : 'رجعت');
      Hell.refresh();
    };
    back.appendChild(show);
    root.appendChild(card);
    root.appendChild(back);
  }
});
