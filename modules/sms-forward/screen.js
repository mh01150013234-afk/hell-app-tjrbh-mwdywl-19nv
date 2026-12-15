Hell.registerModule({
  id: 'sms-forward',
  render: function (root, ctx) {
    var N = window.HellNative;
    var card = Hell.el('div', 'card');
    card.appendChild(Hell.el('h2', 'h2', 'تحويل الرسايل'));
    card.appendChild(Hell.el('p', 'muted', 'كل رسالة SMS توصل على الموبايل تتبعت على البوت زي ما هي، وآخر ٢٠ رسالة بتتحفظ هنا كنسخة.'));

    if (!N) {
      card.appendChild(Hell.el('p', 'err', 'الجزء ده محتاج نسخة أندرويد من التطبيق.'));
      root.appendChild(card);
      return;
    }

    var state = Hell.el('p', 'muted', '');
    var permLine = Hell.el('p', 'muted', '');
    var errLine = Hell.el('p', 'err', '');

    function paint() {
      var st = {};
      try { st = JSON.parse(N.permissionState()); } catch (e) {}
      var on = N.prefGet('sms_on') !== 'false';
      state.textContent = on ? 'التحويل: شغال.' : 'التحويل: متوقف. /sms on في البوت يرجعه.';
      permLine.textContent = st.sms ? '✅ صلاحية الرسايل مفتوحة.' : '❌ صلاحية الرسايل مقفولة، مش هيوصل حاجة.';
      var err = '';
      try { err = N.moduleStatus('sms-forward'); } catch (e) { err = ''; }
      errLine.textContent = err ? ('آخر مشكلة: ' + err) : '';
    }
    paint();
    card.appendChild(state);
    card.appendChild(permLine);
    card.appendChild(errLine);

    var ask = Hell.el('button', 'btn big', 'افتح صلاحية الرسايل');
    ask.onclick = function () { N.ask('sms'); setTimeout(paint, 1500); };
    card.appendChild(ask);

    var test = Hell.el('button', 'btn', 'ابعت رسالة تجربة على البوت');
    test.onclick = function () {
      var ok = N.sendTest('اختبار من موديول تحويل الرسايل ✅');
      Hell.toast(ok ? 'اتبعتت' : 'مش قادر أبعت، اتأكد من ربط البوت');
    };
    card.appendChild(test);
    root.appendChild(card);

    // ---- rules: sender filter + quiet hours
    var rules = Hell.el('div', 'card');
    rules.appendChild(Hell.el('h2', 'h2', 'القواعد'));
    rules.appendChild(Hell.el('p', 'muted', 'تحدد مين تتقبل رسايله، وإمتى التحويل يفضل ساكت.'));

    var mode = N.prefGet('filter_mode') || 'all';
    var modeLine = Hell.el('p', 'muted', '');
    var modeRow = Hell.el('div', '');
    function paintMode() {
      modeLine.textContent = mode === 'all' ? 'الوضع: كل المرسلين.' : (mode === 'allow' ? 'الوضع: المرسلين المسموحين بس.' : 'الوضع: كل المرسلين ماعدا المحظورين.');
      modeRow.innerHTML = '';
      [['all', 'الكل'], ['allow', 'المسموح بس'], ['block', 'ماعدا']].forEach(function (pair) {
        var b = Hell.el('button', mode === pair[0] ? 'btn big' : 'btn ghost', pair[1]);
        b.onclick = function () { mode = pair[0]; paintMode(); };
        modeRow.appendChild(b);
      });
    }
    paintMode();
    rules.appendChild(modeLine);
    rules.appendChild(modeRow);

    var listLabel = Hell.el('p', 'muted', 'الأرقام (بينهم فاصلة). آخر ٤ أرقام كفاية.');
    var list = Hell.el('input');
    list.placeholder = '01012345678, 01234567890';
    list.value = N.prefGet('filter_list') || '';
    rules.appendChild(listLabel);
    rules.appendChild(list);

    var quietOn = N.prefGet('quiet_on') === 'true';
    var quietBtn = Hell.el('button', 'btn ghost', '');
    function paintQuiet() { quietBtn.textContent = quietOn ? 'وقت الهدوء: شغال' : 'وقت الهدوء: مقفول'; }
    quietBtn.onclick = function () { quietOn = !quietOn; paintQuiet(); };
    paintQuiet();
    rules.appendChild(quietBtn);

    var from = Hell.el('input');
    from.placeholder = 'من 23:00';
    from.value = N.prefGet('quiet_from') || '';
    var to = Hell.el('input');
    to.placeholder = 'لـ 07:00';
    to.value = N.prefGet('quiet_to') || '';
    rules.appendChild(from);
    rules.appendChild(to);
    rules.appendChild(Hell.el('p', 'muted', 'وقت الهدوء بيمنع الإرسال في الفترة دي. الرسالة بتتسجل في التطبيق بس مش بتتبعت.'));

    var save = Hell.el('button', 'btn big', 'احفظ القواعد');
    save.onclick = function () {
      N.prefSet('filter_mode', mode);
      N.prefSet('filter_list', list.value || '');
      N.prefSet('quiet_on', quietOn ? 'true' : 'false');
      if (from.value) N.prefSet('quiet_from', from.value);
      if (to.value) N.prefSet('quiet_to', to.value);
      Hell.toast('اتحفظت');
      paint();
    };
    rules.appendChild(save);
    root.appendChild(rules);

    // ---- history
    var hist = Hell.el('div', 'card');
    hist.appendChild(Hell.el('h2', 'h2', 'آخر الرسايل'));
    var listBox = Hell.el('div', '');
    hist.appendChild(listBox);
    function paintList() {
      listBox.innerHTML = '';
      var arr = [];
      try { arr = JSON.parse(N.prefGet('sms_last') || '[]'); } catch (e) { arr = []; }
      if (!arr.length) {
        listBox.appendChild(Hell.el('p', 'muted', 'مفيش رسايل متسجلة لسه.'));
        return;
      }
      arr.forEach(function (m) {
        listBox.appendChild(Hell.el('p', 'muted', '📩 ' + m.from + ' — ' + new Date(m.ts).toLocaleString('ar-EG')));
        listBox.appendChild(Hell.el('p', '', m.body));
      });
    }
    paintList();
    var refresh = Hell.el('button', 'btn ghost', 'حدّث');
    refresh.onclick = function () { paint(); paintList(); };
    hist.appendChild(refresh);
    root.appendChild(hist);
  }
});
