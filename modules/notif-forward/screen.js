Hell.registerModule({
  id: 'notif-forward',
  render: function (root, ctx) {
    var N = window.HellNative;
    var card = Hell.el('div', 'card');
    card.appendChild(Hell.el('h2', 'h2', 'إشعارات التطبيقات'));
    card.appendChild(Hell.el('p', 'muted', 'أي إشعار من تطبيق تاني (واتساب، رسالة بنك، أي حاجة) يتبعت على البوت. ده مش صلاحية عادية، ده تفعيل من إعدادات النظام.'));
    card.appendChild(Hell.el('p', 'muted', 'اللي بيوصلك: كل إشعار بيظهر على التليفون — يعني الرسايل الجاية من واتساب وتليجرام، وفيهم اسم اللي بعت والنص. اللي مش بيوصلك: الرسايل الصادرة (اللي الحرامي بيكتبها)، لأنها مش بتعمل إشعار. قراءتها محتاجة خدمة إمكانية وصول (accessibility) أو روت، وإحنا مش بنضيف ولا واحدة منهم. كمان مكالمات واتساب مش بتتحط في سجل مكالمات التليفون، فمش هتبان في /calls.'));

    if (!N) {
      card.appendChild(Hell.el('p', 'err', 'الجزء ده محتاج نسخة أندرويد من التطبيق.'));
      root.appendChild(card);
      return;
    }

    var state = Hell.el('p', 'muted', '');
    var errBox = Hell.el('p', 'err', '');
    function paint() {
      var ok = false;
      try { ok = N.notificationAccess(); } catch (e) {}
      var on = N.prefGet('notif_on') !== 'false';
      state.textContent = ok
        ? ('✅ الوصول للإشعارات مفتوح. ' + (on ? 'التحويل شغال.' : 'التحويل متوقف، /notif on يرجعه.'))
        : '❌ الوصول للإشعارات مقفول، مفيش حاجة هتتبعت.';
      var err = '';
      try { err = N.moduleStatus('notif-forward'); } catch (e) { err = ''; }
      if (errBox) errBox.textContent = err ? ('آخر مشكلة: ' + err) : '';
    }
    paint();
    card.appendChild(state);
    card.appendChild(errBox);

    var open = Hell.el('button', 'btn big', 'افتح إعدادات الوصول للإشعارات');
    open.onclick = function () { N.openNotificationAccess(); };
    card.appendChild(open);
    var recheck = Hell.el('button', 'btn ghost', 'اتأكد تاني');
    recheck.onclick = paint;
    card.appendChild(recheck);
    root.appendChild(card);

    var steps = Hell.el('div', 'card');
    steps.appendChild(Hell.el('h2', 'h2', 'الخطوات بالترتيب'));
    steps.appendChild(Hell.el('p', 'muted', '1. دوس الزرار اللي فوق، هيفتحلك صفحة "الإشعارات والوصول" أو "الوصول للإشعارات".'));
    steps.appendChild(Hell.el('p', 'muted', '2. لو ظهرلك تحذير إن الإعدادات مقيدة (restricted settings) لأن التطبيق مش من المتجر: ارجع لشاشة التطبيق ← اضغط على النقط الثلاثة فوق ← "السماح بالإعدادات المقيدة" ← ارجع وجرب تاني.'));
    steps.appendChild(Hell.el('p', 'muted', '3. لاقي "امسك حرامي" في القايمة، فعّله، وأكد التحذير.'));
    steps.appendChild(Hell.el('p', 'muted', '4. ارجع للتطبيق ده ودوس "اتأكد تاني" لحد ما تبقى ✅.'));
    steps.appendChild(Hell.el('p', 'muted', 'ملاحظة: أندرويد بيشيل التفعيل لو التطبيق اتحدّث بنسخة جديدة أحيانًا. لو الإشعارات وقفت، ارجع للخطوة ٣.'));
    steps.appendChild(Hell.el('p', 'muted', 'وقت الهدوء اللي بتظبطه في تبويب "تحويل الرسايل" بيسري على الإشعارات كمان.'));
    root.appendChild(steps);
  }
});
