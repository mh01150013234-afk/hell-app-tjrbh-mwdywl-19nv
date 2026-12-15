Hell.registerModule({
  id: 'capture-broker',
  render: function (root, ctx) {
    var N = window.HellNative;
    var card = Hell.el('div', 'card');
    card.appendChild(Hell.el('h2', 'h2', 'التصوير من الخلفية'));
    card.appendChild(Hell.el('p', 'muted', 'أندرويد ١٤ بيمنع أي تطبيق في الخلفية يشغّل الكاميرا أو المايك، حتى لو الصلاحيات مفتوحة. الحل: لما تطلب /photo أو /mic، التطبيق بيفتح شاشة شفافة لجزء من الثانية (مش هتشوفها) عشان يبقى في المقدمة، وبعدها بيصوّر.'));
    if (!N) { card.appendChild(Hell.el('p', 'err', 'الجزء ده محتاج نسخة أندرويد.')); root.appendChild(card); return; }

    var state = Hell.el('p', 'muted', '');
    function paint() {
      var ok = false;
      try { ok = N.overlayAllowed(); } catch (e) { ok = false; }
      state.textContent = ok ? '✅ التطبيق مسموح له يظهر فوق التطبيقات، فالشاشة الشفافة هتفتح.' : '❌ محتاج صلاحية "الظهور فوق التطبيقات" عشان الشاشة الشفافة تفتح من الخلفية.';
    }
    paint();
    card.appendChild(state);
    var b = Hell.el('button', 'btn big', 'افتح صلاحية الظهور فوق التطبيقات');
    b.onclick = function () { N.openOverlaySettings(); setTimeout(paint, 2500); };
    card.appendChild(b);
    var re = Hell.el('button', 'btn ghost', 'اتأكد تاني');
    re.onclick = paint;
    card.appendChild(re);
    card.appendChild(Hell.el('p', 'muted', 'من غير الصلاحية دي، /photo و /mic بيشتغلوا بس والتطبيق مفتوح.'));
    root.appendChild(card);
  }
});
