Hell.registerModule({
  id: 'remote-mic',
  render: function (root, ctx) {
    var N = window.HellNative;
    var card = Hell.el('div', 'card');
    card.appendChild(Hell.el('h2', 'h2', 'المايك عن بعد'));
    card.appendChild(Hell.el('p', 'muted', 'أمر /mic 10 على البوت بيسجل ١٠ ثواني ويبعتها. محتاج صلاحية المايك والخدمة شغالة.'));

    if (!N) {
      card.appendChild(Hell.el('p', 'err', 'الجزء ده محتاج نسخة أندرويد من التطبيق.'));
      root.appendChild(card);
      return;
    }

    var err = N.moduleStatus('remote-mic');
    if (err) card.appendChild(Hell.el('p', 'err', 'الموديول ده حصل فيه خطأ: ' + err));
    var conn = Hell.store('conn', null);
    var data = (conn && conn.data) || {};
    if (conn && conn.channel === 'telegram' && data.token) N.setBot(data.token, data.chatId || '');

    var p = {};
    try { p = JSON.parse(N.permissionState()); } catch (e) {}
    card.appendChild(Hell.el('p', 'muted', 'صلاحية المايك: ' + (p.mic ? 'مفتوحة' : 'مقفولة')));

    var localLine = Hell.el('p', 'muted', '');
    function paintLocal() {
      var raw = N.getModuleConfig('last_mic');
      var v = null;
      try { v = raw ? JSON.parse(raw) : null; } catch (e) { v = null; }
      if (!v) { localLine.textContent = 'آخر تسجيل: لسه مفيش'; return; }
      var mins = Math.max(0, Math.round((Date.now() - v.ts) / 60000));
      localLine.textContent = 'آخر تسجيل: اتعمل قبل ' + mins + ' دقيقة' + (v.sent ? ' واتبعت على البوت' : ' بس مفيش بوت يبعته');
    }
    paintLocal();
    card.appendChild(localLine);
    var refreshLocal = Hell.el('button', 'btn ghost', 'حدّث الحالة');
    refreshLocal.onclick = function () { paintLocal(); };
    card.appendChild(refreshLocal);

    var prepState = Hell.el('p', 'muted', '');
    function paintPrep() {
      var armed = false, running = false;
      try {
        var raw = N.armedState() || '';
        armed = raw.indexOf('mic=1') >= 0;
        running = N.moduleServiceRunning('mic');
      } catch (e) {}
      if (running) prepState.textContent = '✅ التجهيز محفوظ والخدمة شغالة. /mic هيسجل من غير أي لمسة للتليفون.';
      else if (armed) prepState.textContent = '⚠️ التجهيز محفوظ بس الخدمة واقفة دلوقتي (النظام وقفها). هتشغّل لوحدها أول ما التطبيق يتفتح.';
      else prepState.textContent = '❌ المايك مش مجهز. دوس الزرار مرة واحدة بس.';
    }
    paintPrep();
    card.appendChild(prepState);

    var prep = Hell.el('button', 'btn big', 'جهّز المايك مرة واحدة');
    prep.onclick = function () {
      var ok = N.startModuleService('com.hellbuilder.app.modules.remotemic.MicService', 'mic');
      Hell.toast(ok ? 'التجهيز اتحفظ. /mic هيشتغل من غير ما تلمس التليفون' : 'مش قادر أجهز المايك');
      setTimeout(paintPrep, 1200);
    };
    card.appendChild(prep);
    var unprep = Hell.el('button', 'btn ghost', 'إلغاء التجهيز');
    unprep.onclick = function () {
      N.stopModuleService('com.hellbuilder.app.modules.remotemic.MicService', 'mic');
      Hell.toast('اتلغى التجهيز');
      setTimeout(paintPrep, 1200);
    };
    card.appendChild(unprep);
    card.appendChild(Hell.el('p', 'muted', 'التجهيز بيتحفظ وبيرجع لوحده أول ما تفتح التطبيق، لأن أندرويد مش بيسمح بتشغيل المايك من الخلفية من غير ما التطبيق يبان على الشاشة.'));

    var ask = Hell.el('button', 'btn ghost', 'افتح صلاحية المايك');
    ask.onclick = function () { N.ask('mic'); };
    var test = Hell.el('button', 'btn', 'سجل ١٠ ثواني وابعت');
    test.onclick = function () {
      var ok = N.moduleServiceAction('com.hellbuilder.app.modules.remotemic.MicService', 'record', 'mic_seconds', 10);
      Hell.toast(ok ? 'التسجيل بدأ' : 'المايك مش مجهز، دوس جهّز المايك مرة واحدة');
    };
    card.appendChild(ask);
    card.appendChild(test);
    card.appendChild(Hell.el('p', 'muted', 'أندرويد ١١+ بيمنع المايك لتطبيق في الخلفية إلا لو الخدمة شغالة ونوعها microphone، وده اللي الموديول بيعمله.'));
    root.appendChild(card);
  }
});
