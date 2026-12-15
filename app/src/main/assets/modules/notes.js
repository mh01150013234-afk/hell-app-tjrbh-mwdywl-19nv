Hell.registerModule({
  id: 'notes',
  render: function (root) {
    var notes = Hell.store('notes', []);
    var card = Hell.el('div', 'card');
    card.appendChild(Hell.el('h2', 'h2', 'المفكرة'));
    var input = Hell.el('textarea');
    input.placeholder = 'اكتب ملاحظة';
    var add = Hell.el('button', 'btn', 'أضف');
    add.onclick = function () {
      var v = input.value.trim();
      if (!v) return;
      notes.unshift({ text: v, at: Date.now() });
      Hell.save('notes', notes);
      Hell.refresh();
    };
    card.appendChild(input);
    card.appendChild(add);
    root.appendChild(card);

    if (!notes.length) {
      root.appendChild(Hell.el('div', 'card', 'مفيش ملاحظات لسه.'));
      return;
    }
    var list = Hell.el('ul', 'plain');
    notes.forEach(function (n, i) {
      var li = Hell.el('li');
      li.appendChild(Hell.el('span', null, Hell.esc(n.text)));
      var del = Hell.el('button', 'btn small ghost', 'حذف');
      del.onclick = function () {
        notes.splice(i, 1);
        Hell.save('notes', notes);
        Hell.refresh();
      };
      li.appendChild(del);
      list.appendChild(li);
    });
    var box = Hell.el('div', 'card');
    box.appendChild(list);
    root.appendChild(box);
  }
});
