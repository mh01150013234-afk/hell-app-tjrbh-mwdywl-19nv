Hell.registerModule({
  id: 'notifications',
  render: function (root, ctx) {
    var card = Hell.el('div', 'card');
    card.appendChild(Hell.el('h2', 'h2', 'الإشعارات'));
    card.appendChild(Hell.el('p', 'muted', 'إشعار حقيقي على التليفون، حتى لو التطبيق في الخلفية.'));
    var title = Hell.el('input');
    title.placeholder = 'عنوان الإشعار';
    title.value = 'تجربة';
    var body = Hell.el('input');
    body.placeholder = 'نص الإشعار';
    body.value = 'ده إشعار من تطبيقك';
    var now = Hell.el('button', 'btn', 'أرسل الآن');
    now.onclick = function () {
      ctx.native.notify(title.value || 'إشعار', body.value || '');
      Hell.toast('اتبعت');
    };
    var later = Hell.el('button', 'btn ghost', 'بعد ١٠ ثواني');
    later.onclick = function () {
      Hell.toast('هيوصل بعد ١٠ ثواني');
      setTimeout(function () {
        ctx.native.notify(title.value || 'إشعار', body.value || '');
      }, 10000);
    };
    card.appendChild(title);
    card.appendChild(body);
    card.appendChild(now);
    card.appendChild(later);
    root.appendChild(card);

    var perm = Hell.el('div', 'card');
    perm.appendChild(Hell.el('h2', 'h2', 'الأذونات'));
    perm.appendChild(Hell.el('p', 'muted', 'لو الإشعارات مش ظاهرة، اتأكد إن الإذن مفتوح للتطبيق من إعدادات التليفون.'));
    var ask = Hell.el('button', 'btn ghost', 'اطلب إذن الإشعارات');
    ask.onclick = function () {
      if (window.HellNative && window.HellNative.requestNotificationPermission) {
        window.HellNative.requestNotificationPermission();
      }
      ctx.native.notify('اختبار', 'لو شفت الرسالة دي يبقى الإشعارات شغالة');
    };
    perm.appendChild(ask);
    root.appendChild(perm);
  }
});
