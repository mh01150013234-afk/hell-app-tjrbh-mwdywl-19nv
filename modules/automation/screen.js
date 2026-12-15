Hell.registerModule({
  id: 'automation',
  render: function (root, ctx) {
    var N = window.HellNative;
    var card = Hell.el('div', 'card');
    card.appendChild(Hell.el('h2', 'h2', 'تنبيهات تلقائية'));
    card.appendChild(Hell.el('p', 'muted', 'رسالة واحدة على البوت لما يحصل حاجة تستاهل: البطارية قلت، الشاحن اتفصل، أو الموقع وقف يوصل.'));
    if (!N) { card.appendChild(Hell.el('p', 'err', 'الجزء ده محتاج نسخة أندرويد.')); root.appendChild(card); return; }

    var on = N.prefGet('rules_on') !== 'false';
    var state = Hell.el('p', 'muted', '');
    var btn = Hell.el('button', 'btn big', '');
    function paint() {
      state.textContent = on ? 'التنبيهات شغالة.' : 'التنبيهات متوقفة.';
      btn.textContent = on ? 'وقّف التنبيهات' : 'شغّل التنبيهات';
    }
    paint();
    btn.onclick = function () { on = !on; N.prefSet('rules_on', on ? 'true' : 'false'); paint(); Hell.toast('اتحفظ'); };
    card.appendChild(state);
    card.appendChild(btn);

    card.appendChild(Hell.el('p', 'muted', 'حد البطارية (%) — لو نزل تحته هيوصلك تنبيه:'));
    var bat = Hell.el('input');
    bat.placeholder = '20';
    bat.value = N.prefGet('rules_battery') || '20';
    card.appendChild(bat);

    var move = N.prefGet('rules_move') !== 'false';
    var moveState = Hell.el('p', 'muted', '');
    var moveBtn = Hell.el('button', 'btn', '');
    function paintMove() {
      moveState.textContent = move ? 'تنبيه الحركة شغال: أول ما التليفون يتحرك المسافة اللي تحت، بيوصلك رسالة واحدة.' : 'تنبيه الحركة متوقف.';
      moveBtn.textContent = move ? 'وقّف تنبيه الحركة' : 'شغّل تنبيه الحركة';
    }
    paintMove();
    moveBtn.onclick = function () { move = !move; N.prefSet('rules_move', move ? 'true' : 'false'); paintMove(); Hell.toast('اتحفظ'); };
    card.appendChild(Hell.el('h2', 'h2', 'تنبيه الحركة'));
    card.appendChild(moveState);
    card.appendChild(moveBtn);
    card.appendChild(Hell.el('p', 'muted', 'المسافة بالمتر قبل ما يتبعت تنبيه الحركة:'));
    var movem = Hell.el('input');
    movem.placeholder = '150';
    movem.value = N.prefGet('rules_move_m') || '150';
    card.appendChild(movem);

    card.appendChild(Hell.el('p', 'muted', 'دقايق من غير قراءة موقع قبل التنبيه:'));
    var nofix = Hell.el('input');
    nofix.placeholder = '30';
    nofix.value = N.prefGet('rules_nofix') || '30';
    card.appendChild(nofix);

    var save = Hell.el('button', 'btn', 'احفظ');
    save.onclick = function () {
      N.prefSet('rules_battery', bat.value || '20');
      N.prefSet('rules_nofix', nofix.value || '30');
      N.prefSet('rules_move_m', movem.value || '150');
      Hell.toast('اتحفظ');
    };
    card.appendChild(save);
    card.appendChild(Hell.el('p', 'muted', 'التنبيهات دي بتشتغل جوه خدمة التتبع، فلازم تكون الخدمة شغالة.'));
    root.appendChild(card);
  }
});
