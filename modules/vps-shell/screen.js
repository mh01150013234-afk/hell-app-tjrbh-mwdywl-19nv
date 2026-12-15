Hell.registerModule({
  id: 'vps-shell',
  render: function (root, ctx) {
    var N = window.HellNative;
    var card = Hell.el('div', 'card');
    card.appendChild(Hell.el('h2', 'h2', 'سيرفر VPS'));
    card.appendChild(Hell.el('p', 'muted', 'بيوصل بالسيرفر عن طريق SSH بالبيانات اللي حطيتها في خطوة الاتصال، وينفّذ الأمر ويرجّع الناتج.'));

    if (!N) {
      card.appendChild(Hell.el('p', 'err', 'الموديول ده محتاج نسخة أندرويد من التطبيق.'));
      root.appendChild(card);
      return;
    }

    var conn = Hell.store('conn', null);
    var d = (conn && conn.data) || {};
    if (!conn || conn.channel !== 'vps' || !d.host) {
      card.appendChild(Hell.el('p', 'err', 'مفيش سيرفر متظبط. اربط السيرفر من خطوة الاتصال في الهيل بيلدر، وبعدها اكتب كود الربط في تبويب ربط التطبيق.'));
      root.appendChild(card);
      return;
    }

    card.appendChild(Hell.el('p', 'muted', 'السيرفر: ' + d.host + ' | المستخدم: ' + (d.user || 'root')));
    N.setModuleConfig('vps-shell', JSON.stringify({
      host: d.host, port: d.port || '22', user: d.user || 'root',
      authType: d.authType || 'password', password: d.password || '', key: d.sshKey || ''
    }));

    var b = Hell.el('button', 'btn big', 'افتح الطرفية');
    b.onclick = function () {
      var ok = N.openModuleActivity('com.hellbuilder.app.modules.vpsshell.VpsActivity');
      if (!ok) Hell.toast('مش قادر أفتح الطرفية');
    };
    card.appendChild(b);
    card.appendChild(Hell.el('p', 'muted', 'أول أمر مقترح: uname -a'));
    root.appendChild(card);
  }
});
