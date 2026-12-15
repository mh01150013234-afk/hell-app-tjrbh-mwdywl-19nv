Hell.registerModule({
  id: 'webpage',
  render: function (root, ctx) {
    var links = Hell.store('links', []);
    var card = Hell.el('div', 'card');
    card.appendChild(Hell.el('h2', 'h2', 'روابط'));
    card.appendChild(Hell.el('p', 'muted', 'افتح أي موقع أو احفظه في التطبيق.'));
    var input = Hell.el('input');
    input.placeholder = 'https://example.com';
    var open = Hell.el('button', 'btn', 'افتح');
    var keep = Hell.el('button', 'btn ghost', 'احفظ الرابط');
    function clean(u) {
      u = (u || '').trim();
      if (!u) return '';
      if (!/^https?:\/\//i.test(u)) u = 'https://' + u;
      return u;
    }
    open.onclick = function () {
      var u = clean(input.value);
      if (!u) { Hell.toast('اكتب رابط'); return; }
      ctx.native.openUrl(u);
    };
    keep.onclick = function () {
      var u = clean(input.value);
      if (!u) { Hell.toast('اكتب رابط'); return; }
      links.unshift(u);
      Hell.save('links', links);
      Hell.refresh();
    };
    card.appendChild(input);
    card.appendChild(open);
    card.appendChild(keep);
    root.appendChild(card);

    if (links.length) {
      var box = Hell.el('div', 'card');
      var ul = Hell.el('ul', 'plain');
      links.forEach(function (u, i) {
        var li = Hell.el('li');
        var a = Hell.el('span', null, Hell.esc(u));
        a.onclick = function () { ctx.native.openUrl(u); };
        li.appendChild(a);
        var del = Hell.el('button', 'btn small ghost', 'حذف');
        del.onclick = function () {
          links.splice(i, 1);
          Hell.save('links', links);
          Hell.refresh();
        };
        li.appendChild(del);
        ul.appendChild(li);
      });
      box.appendChild(ul);
      root.appendChild(box);
    }
  }
});
