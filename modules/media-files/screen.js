// الملفات والمعرض — الشغل كله في الشات. الشاشة دي بتفتح الصلاحيتين وتقول حالتهم.
Hell.registerModule({
  id: 'media-files',
  render: function (root, ctx) {
    var N = window.HellNative;
    var card = Hell.el('div', 'card');
    card.appendChild(Hell.el('h2', 'h2', 'الملفات والمعرض'));
    card.appendChild(Hell.el('p', 'muted', 'الشغل هنا كله من الشات، مش من التطبيق. الشاشة دي بس عشان الصلاحيات.'));
    var list = Hell.el('div', 'muted');
    list.innerHTML =
      '<p><b>/gallery</b> — يبعت آخر صور المعرض كصور، الأحدث الأول، ومعاها زر «التالي».</p>' +
      '<p><b>/files</b> — الفولدرات كأزرار. تدوس فولدر يتفتح، تدوس ملف يتبعت. فيه زر «فوق» وزر «المعرض».</p>';
    card.appendChild(list);

    if (!N) {
      card.appendChild(Hell.el('p', 'err', 'الجزء ده محتاج نسخة أندرويد.'));
      root.appendChild(card);
      return;
    }

    var photosState = Hell.el('p', 'muted', '');
    var allState = Hell.el('p', 'muted', '');
    function paint() {
      var okPhotos = false, okAll = false;
      try { okPhotos = N.photosGranted ? N.photosGranted() : false; } catch (e) {}
      try { okAll = N.allFilesGranted ? N.allFilesGranted() : false; } catch (e) {}
      photosState.textContent = okPhotos ? '✅ صلاحية الصور مفتوحة.' : '⚠️ صلاحية الصور مش مفتوحة، /gallery هيرجع فاضي.';
      photosState.className = okPhotos ? 'muted' : 'err';
      allState.textContent = okAll ? '✅ صلاحية «كل الملفات» مفتوحة.' : '⚠️ صلاحية «كل الملفات» مش مفتوحة، /files مش هيقرا الفولدرات.';
      allState.className = okAll ? 'muted' : 'err';
    }

    card.appendChild(Hell.el('p', 'muted', 'صلاحية الصور — لازم تكون مفتوحة عشان /gallery يقرا المعرض.'));
    var b1 = Hell.el('button', 'btn', 'افتح صلاحية الصور');
    b1.onclick = function () { try { N.ask('photos'); } catch (e) {} };
    card.appendChild(b1);
    card.appendChild(photosState);

    card.appendChild(Hell.el('p', 'muted', 'صلاحية «كل الملفات» — لازم تكون مفتوحة عشان /files يقرا الفولدرات.'));
    var b2 = Hell.el('button', 'btn', 'افتح إعداد «كل الملفات»');
    b2.onclick = function () { try { N.openAllFiles(); } catch (e) {} };
    card.appendChild(b2);
    card.appendChild(allState);

    paint();
    // Coming back from a settings page does not reload this screen, so look again
    // when the page becomes visible.
    document.addEventListener('visibilitychange', function () {
      if (!document.hidden) paint();
    });

    root.appendChild(card);
  }
});
