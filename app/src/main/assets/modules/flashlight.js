Hell.registerModule({
  id: 'flashlight',
  render: function (root, ctx) {
    var on = false;
    var blink = null;

    function setTorch(v) {
      if (window.HellNative && window.HellNative.setTorch) {
        return window.HellNative.setTorch(v) !== false;
      }
      return true;
    }

    var card = Hell.el('div', 'card');
    card.appendChild(Hell.el('h2', 'h2', 'الكشاف'));
    var status = Hell.el('p', 'muted', 'الفلاش مقفول.');
    var toggle = Hell.el('button', 'btn big', '🔦 تشغيل الفلاش');
    var sos = Hell.el('button', 'btn ghost', 'وميض SOS');

    function paint() {
      toggle.textContent = on ? '🔦 إطفاء الفلاش' : '🔦 تشغيل الفلاش';
      status.textContent = on ? 'الفلاش شغال.' : 'الفلاش مقفول.';
    }

    toggle.onclick = function () {
      var next = !on;
      if (!setTorch(next)) {
        Hell.toast('الفلاش مش متاح على الجهاز ده');
        return;
      }
      on = next;
      paint();
    };

    sos.onclick = function () {
      if (blink) {
        clearInterval(blink);
        blink = null;
        setTorch(false);
        on = false;
        paint();
        Hell.toast('الوميض وقف');
        return;
      }
      Hell.toast('وميض SOS شغال — دوس تاني عشان توقف');
      var lit = false;
      blink = setInterval(function () {
        lit = !lit;
        setTorch(lit);
      }, 250);
    };

    card.appendChild(status);
    card.appendChild(toggle);
    card.appendChild(sos);
    root.appendChild(card);

    var note = Hell.el('div', 'card');
    note.appendChild(Hell.el('p', 'muted', 'الموديول ده مستخرج من تطبيق مفتوح المصدر: cyb3rko/flashdim (رخصة Apache-2.0) — فكرة التحكم في الفلاش ووميض SOS. الكود مكتوب من جديد لشكل Hell Builder.'));
    root.appendChild(note);

    this.destroy = function () {
      if (blink) {
        clearInterval(blink);
        blink = null;
      }
      setTorch(false);
    };
  }
});
