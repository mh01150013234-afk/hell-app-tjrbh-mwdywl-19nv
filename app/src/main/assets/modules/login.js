Hell.registerModule({
  id: 'login',
  render: function (root) {
    var user = Hell.store('user', null);
    if (user) {
      var box = Hell.el('div', 'card');
      box.appendChild(Hell.el('div', 'h2', 'أهلاً ' + Hell.esc(user.name)));
      if (user.email) box.appendChild(Hell.el('p', 'muted', Hell.esc(user.email)));
      var out = Hell.el('button', 'btn ghost', 'تسجيل خروج');
      out.onclick = function () { Hell.save('user', null); Hell.refresh(); };
      box.appendChild(out);
      root.appendChild(box);
      return;
    }
    var card = Hell.el('div', 'card');
    card.appendChild(Hell.el('h2', 'h2', 'تسجيل الدخول'));
    var name = Hell.el('input');
    name.placeholder = 'الاسم';
    var email = Hell.el('input');
    email.placeholder = 'الإيميل (اختياري)';
    email.type = 'email';
    var pass = Hell.el('input');
    pass.placeholder = 'كلمة السر';
    pass.type = 'password';
    var btn = Hell.el('button', 'btn', 'دخول');
    btn.onclick = function () {
      if (!name.value.trim() || !pass.value) { Hell.toast('اكتب الاسم وكلمة السر'); return; }
      Hell.save('user', { name: name.value.trim(), email: email.value.trim() });
      Hell.toast('تم الدخول');
      Hell.refresh();
    };
    card.appendChild(name);
    card.appendChild(email);
    card.appendChild(pass);
    card.appendChild(btn);
    card.appendChild(Hell.el('p', 'muted', 'الحساب محلي على الجهاز، بيتحفظ على التليفون نفسه.'));
    root.appendChild(card);
  }
});
