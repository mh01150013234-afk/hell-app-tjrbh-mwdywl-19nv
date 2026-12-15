// موديول تجريبي: الغرض منه إثبات إن هيل بيلدر بياخد موديول جديد ويحطه في مكانه.
Hell.registerModule({
  id: 'ping-demo',
  render: function (root, ctx) {
    var card = Hell.el('div', 'card');
    card.appendChild(Hell.el('h2', 'h2', 'موديول تجريبي'));
    card.appendChild(Hell.el('p', 'muted', 'الشاشة دي موجودة عشان نتأكد إن الموديول الجديد بيظهر في الشريط وبيتحمّل صح. الأمر /ping بيرد بسطر ثابت.'));
    var out = Hell.el('p', 'muted', '');
    var b = Hell.el('button', 'btn', 'جرّب الشاشة');
    b.onclick = function () { out.textContent = 'الشاشة شغالة. لو وصلتك الرسالة دي يبقى الملف اتحمّل.'; };
    card.appendChild(b);
    card.appendChild(out);
    root.appendChild(card);
  }
});
