Hell.registerModule({
  id: 'gallery',
  render: function (root, ctx) {
    var images = Hell.store('gallery', []);
    var card = Hell.el('div', 'card');
    card.appendChild(Hell.el('h2', 'h2', 'المعرض'));
    card.appendChild(Hell.el('p', 'muted', 'صورك بتتحفظ على الجهاز. آخر ' + images.length + ' صورة.'));
    var row = Hell.el('div', 'row');
    var cam = Hell.el('button', 'btn small', '📷 كاميرا');
    var pick = Hell.el('button', 'btn small ghost', '🖼️ من المعرض');
    function add(data) {
      if (!data) { Hell.toast('مفيش صورة'); return; }
      images.unshift(data);
      if (images.length > 12) images = images.slice(0, 12);
      Hell.save('gallery', images);
      Hell.refresh();
    }
    cam.onclick = function () { ctx.native.takePhoto(add); };
    pick.onclick = function () { ctx.native.pickImage(add); };
    row.appendChild(cam);
    row.appendChild(pick);
    card.appendChild(row);
    root.appendChild(card);

    if (!images.length) {
      root.appendChild(Hell.el('div', 'card', 'لسه مفيش صور. صوّر أو اختار صورة من المعرض.'));
      return;
    }
    var grid = Hell.el('div', 'grid');
    images.forEach(function (src, i) {
      var img = Hell.el('img', 'thumb');
      img.src = src;
      img.onclick = function () {
        if (confirm('تحذف الصورة دي؟')) {
          images.splice(i, 1);
          Hell.save('gallery', images);
          Hell.refresh();
        }
      };
      grid.appendChild(img);
    });
    root.appendChild(grid);
    root.appendChild(Hell.el('p', 'muted', 'دوس على صورة عشان تحذفها.'));
  }
});
