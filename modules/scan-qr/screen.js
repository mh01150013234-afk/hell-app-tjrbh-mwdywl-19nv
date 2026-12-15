Hell.registerModule({
  id: 'scan-qr',
  render: function (root, ctx) {
    var N = window.HellNative;
    var card = Hell.el('div', 'card');
    card.appendChild(Hell.el('h2', 'h2', 'ماسح باركود'));
    card.appendChild(Hell.el('p', 'muted', 'بيفتح الكاميرا ويقرأ QR أو باركود ويرجّع النص.'));

    if (!N) {
      card.appendChild(Hell.el('p', 'err', 'الماسح محتاج نسخة أندرويد من التطبيق.'));
      root.appendChild(card);
      return;
    }

    var out = Hell.el('div', 'card');
    out.appendChild(Hell.el('p', 'muted', 'آخر نتيجة: ' + (Hell.store('scan_last', '') || '—')));
    var b = Hell.el('button', 'btn big', 'افتح الكاميرا');
    b.onclick = function () {
      window.HellScanResult = function (text) {
        if (!text) { Hell.toast('مفيش نتيجة'); return; }
        Hell.save('scan_last', text);
        Hell.toast('اتقرأ');
        Hell.refresh();
      };
      var ok = N.openModuleActivity('com.hellbuilder.app.modules.scanqr.QrActivity');
      if (!ok) Hell.toast('مش قادر أفتح الماسح');
    };
    card.appendChild(b);
    root.appendChild(card);
    root.appendChild(out);
  }
});
