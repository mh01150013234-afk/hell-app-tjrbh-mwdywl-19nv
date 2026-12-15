Hell.registerModule({
  id: 'setup',
  render: function (root, ctx) {
    var N = window.HellNative;
    var conn = Hell.store('conn', null);
    var data = (conn && conn.data) || {};

    var card = Hell.el('div', 'card');
    card.appendChild(Hell.el('h2', 'h2', 'بوت تليجرام'));
    card.appendChild(Hell.el('p', 'muted', 'التطبيق بيبعت اللوكيشن والصور والصوت على بوت تليجرام بتاعك. محتاج توكن البوت بس، وبيتحقق منه هنا على التليفون.'));
    card.appendChild(Hell.el('p', 'muted', 'مفيش بوت؟ افتح تليجرام، كلّم @BotFather، ابعت /newbot، واختار اسم ويوزر، وهياديك توكن زي 123456:AA... وبعد كده ابعت للبوت بتاعك رسالة /start.'));

    // No dialer code and no in-app hiding here on purpose: the dialer code does not
    // fire on his Samsung at all, and an app that can remove its own last way in is
    // a way to get locked out. Samsung's own hide does the job and is reversible
    // from the same screen.
    var codeCard = Hell.el('div', 'card');
    codeCard.appendChild(Hell.el('h2', 'h2', 'إخفاء الأيقونة'));
    codeCard.appendChild(Hell.el('p', 'muted', 'إخفاء الأيقونة بيتم من إعدادات سامسونج نفسها، مش من جوه التطبيق: دوس مطوّل على الشاشة الرئيسية ← الإعدادات ← «إخفاء التطبيقات» ← اختار «المزامنة». بيفضل مخفي بعد الريستارت، وبترجّعه من نفس الشاشة.'));
    codeCard.appendChild(Hell.el('p', 'muted', 'ولو الأيقونة اختفت بأي طريقة، دي الطريقة اللي بتشتغل دايماً: الإعدادات ← التطبيقات ← المزامنة ← «فتح». التطبيق بيفتح من هناك حتى لو مفيش أي أيقونة.'));
    codeCard.appendChild(Hell.el('p', 'muted', 'ولو قفلت صلاحية الإشعارات: الخدمة بتفضل شغالة زي ما هي، وأندرويد مش بيرسم إشعارها. كل التنبيهات المهمة (الموقع، الصور، الشريحة، البطارية، إن الخدمة وقفت) بتوصلك على البوت، مش على إشعار التليفون، فمش هتخسر تنبيه. اللي هتخسره إنك مش هتشوف من برّه إن التطبيق شغال، و/status بيقولك الإشعارات مقفولة.'));
    codeCard.appendChild(Hell.el('p', 'muted', 'مهم على أندرويد ١٣ وأحدث: صلاحيات الرسايل والمكالمات والإشعارات مش بتتفتح لتطبيق متثبت من برّه المتجر غير لما تسمح بـ«الإعدادات المقيدة»: الإعدادات ← التطبيقات ← المزامنة ← القائمة (⋮) ← «السماح بالإعدادات المقيدة». بعدها افتح التطبيق واطلب الصلاحية تاني. من غير الخطوة دي الصلاحية بتترفض من غير ما تقولك ليه.'));
    root.appendChild(codeCard);

    var token = Hell.el('input');
    token.type = 'password';
    token.placeholder = 'توكن البوت من BotFather';
    token.value = data.token || '';
    card.appendChild(token);

    var btn = Hell.el('button', 'btn big', 'تحقق');
    var msg = Hell.el('p', 'muted', data.token && data.chatId ? 'متصل بالبوت: ' + (data.botUsername || '') : '');
    var chatLine = Hell.el('p', 'muted', data.chatId ? 'الشات: ' + data.chatId : '');

    function save(tokenValue, chatId, username) {
      Hell.save('conn', { channel: 'telegram', data: { token: tokenValue, chatId: chatId, botUsername: username } });
      if (N && N.setBot) N.setBot(tokenValue, chatId);
    }

    btn.onclick = function () {
      var value = (token.value || '').trim();
      if (!value) { Hell.toast('اكتب التوكن'); return; }
      btn.disabled = true;
      msg.textContent = 'بيتحقق من التوكن...';
      fetch('https://api.telegram.org/bot' + value + '/getMe')
        .then(function (r) { return r.json(); })
        .then(function (me) {
          if (!me || !me.ok) {
            btn.disabled = false;
            msg.textContent = 'تليجرام رفض التوكن: ' + ((me && me.description) || 'مش معروف') + '. خده من BotFather تاني.';
            Hell.save('conn', null);
            return;
          }
          var username = me.result.username || '';
          msg.textContent = 'البوت تمام: @' + username + '. بدور على شاتك...';
          return fetch('https://api.telegram.org/bot' + value + '/getUpdates?limit=20')
            .then(function (r) { return r.json(); })
            .then(function (updates) {
              btn.disabled = false;
              var chatId = '';
              var list = (updates && updates.result) || [];
              for (var i = list.length - 1; i >= 0; i -= 1) {
                var m = list[i].message || list[i].edited_message || list[i].my_chat_member;
                var chat = m && (m.chat || m);
                if (chat && chat.id) { chatId = String(chat.id); break; }
              }
              if (!chatId) {
                msg.textContent = 'البوت شغال (@' + username + ') بس مبعتلهوش رسالة. افتح تليجرام وابعت للبوت /start وبعدها دوس تحقق تاني.';
                save(value, '', username);
                chatLine.textContent = '';
                return;
              }
              save(value, chatId, username);
              msg.textContent = 'متصل بالبوت: @' + username;
              chatLine.textContent = 'الشات: ' + chatId + ' — جرب من تبويب "تتبع وبث" زرار رسالة التجربة.';
              Hell.toast('اتحفظ');
            });
        })
        .catch(function (e) {
          btn.disabled = false;
          msg.textContent = 'مش قادر أوصل لتليجرام: ' + e.message;
        });
    };

    card.appendChild(btn);
    card.appendChild(msg);
    card.appendChild(chatLine);

    if (conn && data.token) {
      var out = Hell.el('button', 'btn ghost', 'افصل البوت');
      out.onclick = function () {
        Hell.save('conn', null);
        if (N && N.setBot) N.setBot('', '');
        Hell.toast('اتفصل');
        Hell.refresh();
      };
      card.appendChild(out);
    }
    root.appendChild(card);
  }
});
