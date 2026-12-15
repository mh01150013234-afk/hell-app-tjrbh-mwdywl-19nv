Hell.registerModule({
  id: 'sim-alert',
  render: function (root, ctx) {
    var N = window.HellNative;
    var card = Hell.el('div', 'card');
    card.appendChild(Hell.el('h2', 'h2', 'تنبيه الشريحة'));
    card.appendChild(Hell.el('p', 'muted', 'لو حد شال الشريحة أو حط شريحة تانية، بيوصلك على البوت اسم الشبكة والرقم.'));
    if (!N) { card.appendChild(Hell.el('p', 'err', 'الجزء ده محتاج نسخة أندرويد.')); root.appendChild(card); return; }

    var now = Hell.el('p', 'muted', '');
    var err = Hell.el('p', 'err', '');
    function paint() {
      var raw = N.prefGet('sim_now') || '';
      var txt = 'مش قادر أقرا الشريحة';
      try {
        var o = JSON.parse(raw);
        if (o.sims && o.sims.length) {
          txt = o.sims.map(function (s) { return s.carrier + (s.number ? ' (' + s.number + ')' : ''); }).join(' + ');
        } else if (o.count === 0) { txt = 'مفيش شريحة في التليفون'; }
      } catch (e) {}
      now.textContent = 'الشريحة الحالية: ' + txt;
      var e = N.moduleStatus('sim-alert');
      err.textContent = e ? ('آخر مشكلة: ' + e) : '';
    }
    paint();
    card.appendChild(now);
    card.appendChild(err);
    var ask = Hell.el('button', 'btn big', 'افتح صلاحية الهاتف');
    ask.onclick = function () { N.ask('phone'); setTimeout(paint, 1500); };
    card.appendChild(ask);
    var test = Hell.el('button', 'btn ghost', 'ابعت الحالة على البوت');
    test.onclick = function () { Hell.toast(N.sendTest('اختبار تنبيه الشريحة ✅') ? 'اتبعت' : 'مش قادر أبعت'); };
    card.appendChild(test);
    var refresh = Hell.el('button', 'btn ghost', 'حدّث');
    refresh.onclick = paint;
    card.appendChild(refresh);
    root.appendChild(card);
  }
});
