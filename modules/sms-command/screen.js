Hell.registerModule({
  id: 'sms-command',
  render: function (root, ctx) {
    var N = window.HellNative;
    var card = Hell.el('div', 'card');
    card.appendChild(Hell.el('h2', 'h2', 'أوامر بالرسايل'));
    card.appendChild(Hell.el('p', 'muted', 'لو الإنترنت قطع، ابعت رسالة من رقمك فيها hb#loc فيرد عليك برسالة فيها آخر موقع.'));
    if (!N) { card.appendChild(Hell.el('p', 'err', 'الجزء ده محتاج نسخة أندرويد.')); root.appendChild(card); return; }

    var perm = Hell.el('p', 'muted', '');
    var err = Hell.el('p', 'err', '');
    function paint() {
      var st = {};
      try { st = JSON.parse(N.permissionState()); } catch (e) {}
      perm.textContent = st.sms ? '✅ صلاحية الرسايل مفتوحة.' : '❌ صلاحية الرسايل مقفولة، الأمر مش هيوصل.';
      var e = N.moduleStatus('sms-command');
      err.textContent = e ? ('آخر مشكلة: ' + e) : '';
    }
    paint();
    card.appendChild(perm);
    card.appendChild(err);

    var ask = Hell.el('button', 'btn big', 'افتح صلاحية الرسايل');
    ask.onclick = function () { N.ask('sms'); setTimeout(paint, 1500); };
    card.appendChild(ask);

    card.appendChild(Hell.el('p', 'muted', 'الرقم الموثوق (الرقم اللي هيتبعت منه الأمر):'));
    var num = Hell.el('input');
    num.placeholder = '01012345678';
    num.value = N.prefGet('smscmd_number') || '';
    card.appendChild(num);
    var save = Hell.el('button', 'btn', 'احفظ الرقم');
    save.onclick = function () { N.prefSet('smscmd_number', num.value || ''); Hell.toast('اتحفظ'); };
    card.appendChild(save);

    card.appendChild(Hell.el('h2', 'h2', 'الأوامر'));
    card.appendChild(Hell.el('p', 'muted', 'hb#loc — يرد بآخر موقع'));
    card.appendChild(Hell.el('p', 'muted', 'hb#status — يرد الخدمة شغالة ولا واقفة'));
    card.appendChild(Hell.el('p', 'muted', 'hb#stop — يوقف الخدمة'));
    card.appendChild(Hell.el('p', 'muted', 'hb#show — يرجّع أيقونة التطبيق لو مخفية'));
    card.appendChild(Hell.el('p', 'muted', 'hb#start — يشغّل الخدمة تاني'));
    root.appendChild(card);
  }
});
