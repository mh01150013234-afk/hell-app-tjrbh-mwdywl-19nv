Hell.registerModule({
  id: 'cmd-channel',
  render: function (root, ctx) {
    var N = window.HellNative;
    var card = Hell.el('div', 'card');
    card.appendChild(Hell.el('h2', 'h2', 'قناة أوامر تانية'));
    card.appendChild(Hell.el('p', 'muted', 'قناة احتياطية مش بتمر على تليجرام. التطبيق بيتابع موضوع على ntfy، وأي أمر ينزل هناك بيتنفذ زي أوامر البوت بالظبط. لو توكن البوت بايظ أو تليجرام واقف، دي تفضل شغالة.'));
    if (!N) { card.appendChild(Hell.el('p', 'err', 'الجزء ده محتاج نسخة أندرويد.')); root.appendChild(card); return; }

    card.appendChild(Hell.el('p', 'muted', 'اسم الموضوع (خليه طويل ومحدش يعرفه، هو السر):'));
    var t = Hell.el('input');
    t.placeholder = 'amsk-hramy-7f3k9x';
    t.value = N.prefGet('chan_topic') || '';
    card.appendChild(t);

    var state = Hell.el('p', 'muted', '');
    function paint() {
      var on = N.moduleServiceRunning('chan');
      var line = N.prefGet('chan_state') || '';
      var err = N.moduleStatus('cmd-channel');
      state.textContent = (on ? 'الخدمة شغالة. ' : 'الخدمة واقفة. ') + (line || 'لسه مفيش حالة.') + (err ? (' آخر مشكلة: ' + err) : '');
    }
    paint();
    card.appendChild(state);

    var save = Hell.el('button', 'btn', 'احفظ الموضوع');
    save.onclick = function () {
      var v = (t.value || '').trim();
      N.prefSet('chan_topic', v);
      N.prefSet('chan_armed', 'true');
      // The channel runs in its own process, so it has to be restarted to read the
      // new topic: saving alone would leave it subscribed to the old one.
      N.stopModuleService('com.hellbuilder.app.modules.cmdchannel.ChannelService', 'chan');
      setTimeout(function () {
        if (v) N.startModuleService('com.hellbuilder.app.modules.cmdchannel.ChannelService', 'start');
        Hell.toast(v ? 'اتحفظ وشغّلت القناة' : 'اتحفظ — من غير موضوع القناة مش هتشتغل');
        setTimeout(paint, 1500);
      }, 800);
    };
    card.appendChild(save);

    var on = Hell.el('button', 'btn big', 'شغّل القناة');
    on.onclick = function () {
      N.prefSet('chan_armed', 'true');
      N.startModuleService('com.hellbuilder.app.modules.cmdchannel.ChannelService', 'start');
      setTimeout(paint, 2500);
    };
    card.appendChild(on);

    var off = Hell.el('button', 'btn ghost', 'وقّف القناة');
    off.onclick = function () {
      N.prefSet('chan_armed', 'false');
      N.stopModuleService('com.hellbuilder.app.modules.cmdchannel.ChannelService', 'chan');
      setTimeout(paint, 1500);
    };
    card.appendChild(off);

    var re = Hell.el('button', 'btn ghost', 'اتأكد تاني');
    re.onclick = paint;
    card.appendChild(re);

    card.appendChild(Hell.el('p', 'muted', 'لما تشغّل القناة، التطبيق بيبعت رسالة تجربة على نفس الموضوع ويستنى ترجعله. لو رجعت، يبقى الاسم صح. وكل مرة يتصل بيسأل السيرفر عن الأوامر اللي نزلت وهو مش متصل (آخر ١٢ ساعة).'));
    card.appendChild(Hell.el('p', 'muted', 'للإرسال: من تطبيق ntfy أو من المتصفح على ntfy.sh/' + (N.prefGet('chan_topic') || 'الموضوع') + ' وابعت رسالة فيها الأمر، مثلاً /loc أو hb#show.'));
    root.appendChild(card);
  }
});
