Hell.registerModule({
  id: 'profile',
  render: function (root, ctx) {
    var p = Hell.store('profile', { name: '', bio: '', avatar: '' });
    var card = Hell.el('div', 'card');
    card.appendChild(Hell.el('h2', 'h2', 'الملف الشخصي'));
    var avatarWrap = Hell.el('div', 'row');
    var avatar = Hell.el('img', 'thumb');
    avatar.style.width = '84px';
    avatar.style.height = '84px';
    avatar.style.flex = '0 0 84px';
    if (p.avatar) avatar.src = p.avatar;
    var change = Hell.el('button', 'btn small ghost', 'تغيير الصورة');
    change.onclick = function () {
      ctx.native.pickImage(function (data) {
        if (!data) return;
        p.avatar = data;
        Hell.save('profile', p);
        Hell.refresh();
      });
    };
    avatarWrap.appendChild(avatar);
    avatarWrap.appendChild(change);
    card.appendChild(avatarWrap);

    var name = Hell.el('input');
    name.placeholder = 'الاسم';
    name.value = p.name || '';
    var bio = Hell.el('textarea');
    bio.placeholder = 'نبذة';
    bio.value = p.bio || '';
    var saveBtn = Hell.el('button', 'btn', 'حفظ');
    saveBtn.onclick = function () {
      p.name = name.value.trim();
      p.bio = bio.value.trim();
      Hell.save('profile', p);
      Hell.toast('اتحفظ');
      Hell.refresh();
    };
    card.appendChild(name);
    card.appendChild(bio);
    card.appendChild(saveBtn);
    root.appendChild(card);

    var share = Hell.el('button', 'btn ghost', 'شارك الملف');
    share.onclick = function () {
      ctx.native.share((p.name || 'ملفي') + '\n' + (p.bio || ''));
    };
    root.appendChild(share);
  }
});
