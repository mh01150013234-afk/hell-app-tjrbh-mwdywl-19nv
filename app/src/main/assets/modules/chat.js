Hell.registerModule({
  id: 'chat',
  render: function (root) {
    var conn = Hell.conn();
    var provisioned = conn && conn.channel === 'telegram' ? { token: (conn.data || {}).token || '', chatId: (conn.data || {}).chatId || '' } : null;
    var settings = provisioned || Hell.store('chat_cfg', { token: '', chatId: '' });
    var messages = Hell.store('chat_msgs', []);

    var head = Hell.el('div', 'card');
    head.appendChild(Hell.el('h2', 'h2', 'شات البوت'));
    head.appendChild(Hell.el('p', 'muted', 'بيشتغل مع بوت تليجرام: حط توكن البوت ومعرّف الشات. من غيرهم بيشتغل وضع تجربة محلي.'));
    var token = Hell.el('input');
    token.placeholder = 'توكن بوت تليجرام';
    token.value = settings.token || '';
    var chatId = Hell.el('input');
    chatId.placeholder = 'chat id';
    chatId.value = settings.chatId || '';
    if (provisioned) {
      token.disabled = true;
      chatId.disabled = true;
      head.appendChild(Hell.el('p', 'muted', 'الشات متظبط من الهيل بيلدر، مش محتاج تكتب توكن هنا.'));
    }
    var saveBtn = Hell.el('button', 'btn ghost', 'حفظ الإعدادات');
    saveBtn.onclick = function () {
      Hell.save('chat_cfg', { token: token.value.trim(), chatId: chatId.value.trim() });
      Hell.toast('اتحفظت');
      Hell.refresh();
    };
    head.appendChild(token);
    head.appendChild(chatId);
    head.appendChild(saveBtn);
    root.appendChild(head);

    var list = Hell.el('div', 'chat-list');
    messages.forEach(function (m) {
      list.appendChild(Hell.el('div', 'bubble ' + (m.me ? 'me' : 'them'), Hell.esc(m.text)));
    });
    root.appendChild(list);

    var row = Hell.el('div', 'row');
    var input = Hell.el('input');
    input.placeholder = 'اكتب رسالة';
    var send = Hell.el('button', 'btn small', 'إرسال');
    function push(m) {
      messages.push(m);
      if (messages.length > 60) messages = messages.slice(-60);
      Hell.save('chat_msgs', messages);
      Hell.refresh();
    }
    send.onclick = function () {
      var text = input.value.trim();
      if (!text) return;
      var cfg = Hell.store('chat_cfg', { token: '', chatId: '' });
      push({ me: true, text: text });
      if (!cfg.token || !cfg.chatId) {
        setTimeout(function () { push({ me: false, text: 'وضع تجربة: ' + text }); }, 500);
        return;
      }
      fetch('https://api.telegram.org/bot' + cfg.token + '/sendMessage', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ chat_id: cfg.chatId, text: text })
      }).then(function (r) { return r.json(); }).then(function (j) {
        if (!j.ok) push({ me: false, text: 'خطأ من تليجرام: ' + (j.description || 'مش معروف') });
        else push({ me: false, text: 'اتبعتت ✓' });
      }).catch(function (e) {
        push({ me: false, text: 'مش قادر أوصل: ' + e.message });
      });
    };
    row.appendChild(input);
    row.appendChild(send);
    root.appendChild(row);
  }
});
