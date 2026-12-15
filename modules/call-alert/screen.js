Hell.registerModule({
  id: 'call-alert',
  render: function (root, ctx) {
    var N = window.HellNative;
    var card = Hell.el('div', 'card');
    card.appendChild(Hell.el('h2', 'h2', 'تنبيه المكالمات'));
    card.appendChild(Hell.el('p', 'muted', 'لما مكالمة تفوتك، البوت بيقولك مين اتصل. /calls بيعرض آخر المكالمات.'));

    if (!N) {
      card.appendChild(Hell.el('p', 'err', 'الجزء ده محتاج نسخة أندرويد من التطبيق.'));
      root.appendChild(card);
      return;
    }

    var permLine = Hell.el('p', 'muted', '');
    var stateLine = Hell.el('p', 'muted', '');
    var errLine = Hell.el('p', 'err', '');
    function paint() {
      var st = {};
      try { st = JSON.parse(N.permissionState()); } catch (e) {}
      permLine.textContent = (st.phone ? '✅ صلاحية المكالمات مفتوحة.' : '❌ صلاحية المكالمات مقفولة.') + ' ' +
        (st.contacts ? '✅ الأسماء مفتوحة.' : '❌ من غير صلاحية الأسماء هيوصلك الرقم بس.');
      var on = N.prefGet('call_on') !== 'false';
      stateLine.textContent = on ? 'التنبيه: شغال.' : 'التنبيه: متوقف. /calls on يرجعه.';
      var err = '';
      try { err = N.moduleStatus('call-alert'); } catch (e) { err = ''; }
      errLine.textContent = err ? ('آخر مشكلة: ' + err) : '';
    }
    paint();
    card.appendChild(permLine);
    card.appendChild(stateLine);
    card.appendChild(errLine);

    var ask = Hell.el('button', 'btn big', 'افتح صلاحية المكالمات');
    ask.onclick = function () { N.ask('phone'); setTimeout(paint, 1500); };
    card.appendChild(ask);
    var askContacts = Hell.el('button', 'btn ghost', 'افتح صلاحية الأسماء');
    askContacts.onclick = function () { N.ask('contacts'); setTimeout(paint, 1500); };
    card.appendChild(askContacts);
    var refresh = Hell.el('button', 'btn ghost', 'حدّث الحالة');
    refresh.onclick = paint;
    card.appendChild(refresh);
    card.appendChild(Hell.el('p', 'muted', 'القواعد (الأرقام المسموحة ووقت الهدوء) بتتظبط من تبويب "تحويل الرسايل" وبتسري على المكالمات كمان.'));
    root.appendChild(card);

    var hist = Hell.el('div', 'card');
    hist.appendChild(Hell.el('h2', 'h2', 'آخر المكالمات'));
    var box = Hell.el('div', '');
    var arr = [];
    try { arr = JSON.parse(N.prefGet('call_last') || '[]'); } catch (e) { arr = []; }
    if (!arr.length) box.appendChild(Hell.el('p', 'muted', 'مفيش مكالمات متسجلة لسه.'));
    arr.forEach(function (c) {
      box.appendChild(Hell.el('p', 'muted', '📞 ' + c.who + ' — ' + c.type + ' — ' + new Date(c.ts).toLocaleString('ar-EG')));
    });
    hist.appendChild(box);
    root.appendChild(hist);
  }
});
