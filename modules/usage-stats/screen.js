Hell.registerModule({
  id: 'usage-stats',
  render: function (root, ctx) {
    var N = window.HellNative;
    var card = Hell.el('div', 'card');
    card.appendChild(Hell.el('h2', 'h2', 'استخدام التطبيقات'));
    card.appendChild(Hell.el('p', 'muted', 'بيقولك إيه التطبيقات اللي اتفتحت على التليفون، إمتى، ولكام دقيقة — من سجل الاستخدام بتاع أندرويد نفسه. ده اللي بيجاوب على سؤال «مين اتكلم مع مين» من غير ما نقرا محتوى أي رسالة.'));
    if (!N) { card.appendChild(Hell.el('p', 'err', 'الجزء ده محتاج نسخة أندرويد.')); root.appendChild(card); return; }

    var state = Hell.el('p', 'muted', '');
    function paint() {
      var ok = false;
      try { ok = N.usageAccess ? N.usageAccess() : false; } catch (e) {}
      state.textContent = ok ? 'الوصول مفتوح. ابعت /apps على البوت.' : 'الوصول مقفول — لازم تفتحه من إعدادات أندرويد.';
      state.className = ok ? 'muted' : 'err';
    }
    paint();
    card.appendChild(state);

    var open = Hell.el('button', 'btn big', 'افتح إعدادات الوصول للاستخدام');
    open.onclick = function () {
      if (N.openUsageAccess) { N.openUsageAccess(); }
      else { Hell.toast('مش متاح في النسخة دي'); }
      setTimeout(paint, 1500);
    };
    card.appendChild(open);

    var re = Hell.el('button', 'btn ghost', 'اتأكد تاني');
    re.onclick = paint;
    card.appendChild(re);

    card.appendChild(Hell.el('p', 'muted', 'لو الزرار فتح الإعدادات ومفيش حاجة اتغيرت: على أندرويد ١٣ وأحدث لازم الأول تسمح بـ«الإعدادات المقيدة»: الإعدادات ← التطبيقات ← المزامنة ← القائمة (⋮) ← «السماح بالإعدادات المقيدة»، وبعدها ارجع للشاشة دي وافتح الوصول.'));
    card.appendChild(Hell.el('p', 'muted', 'اللي مش بيظهر هنا: محتوى الرسايل نفسها. إحنا بنقول التطبيق اتفتح إمتى ولكام دقيقة، مش بندّعي إننا بنقرا اللي اتكتب.'));
    root.appendChild(card);
  }
});
