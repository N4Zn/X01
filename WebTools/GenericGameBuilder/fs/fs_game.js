/* FloorStory web engine — World (StoryWorld.cs) + Game (FloorStoryController.cs: 2 đội, chế độ chung, điểm +1 khi đúng ngay lần đầu). */
(function(){
'use strict';
const F = window.FSW;
const { UI, hex, col, WHITE, Rng, tw, T, SFX, buildIcon } = F;

const CONFETTI = ['#FFD93D','#FF6B6B','#6BCB77','#4D96FF','#FF9F45','#C77DFF'];
const SHAPES = ['circle','square','rect','triangle','diamond','star','heart','moon','flower','dashring'];

class World {
  constructor(game, team, rootNode, data){
    this.g = game; this.team = team; this.root = rootNode; this.data = data; this.W = 512; this.H = 500;
    this.rng = new Rng((Math.random()*1e9) | 0); this._taskNo = 0; this._wait = null;
    this.p = data.p || {};
    this.build();
  }
  get U(){ return Math.min(this.W, this.H); }
  get sync(){ return !!this.data.sync; }
  /** Cài đặt "Chạm sai": mặc định (thiếu khoá) = sai là hết câu; false = cho chọn lại (mẫu FloorStory). Khớp FlowWorld.WrongEnds (C#). */
  get wrongEnds(){ return this.data.wrongEndsRound !== false; }
  /** Cài đặt game `noIcon`=1 → tắt icon ✔/✖ mặc định (game tự có hiệu ứng riêng). Mặc định (thiếu khoá) = HIỆN. Khớp FlowWorld.ShowIcon (C#). */
  showIcon(ok){ if (!this.data.noIcon) this.g.showIcon(this.team, ok); }
  get items(){ return this.data.items || []; }
  /** Tham số số học (p.key) — thiếu thì dùng mặc định `d`. */
  num(key, d){ const v = this.p[key]; return (v === undefined || v === null || v === '' || isNaN(+v)) ? d : +v; }
  str(key, d){ const v = this.p[key]; return (v === undefined || v === null || v === '') ? d : String(v); }
  P(fx, fy){ return { x:(fx-.5)*this.W, y:(fy-.5)*this.H }; }
  rand(a, b){ return this.rng.range(a, b); }
  shuffle(arr, r){ r = r || this.rng; for (let i=arr.length-1;i>0;i--){ const j = r.int(i+1); [arr[i],arr[j]] = [arr[j],arr[i]]; } return arr; }
  run(gen){ return this.g.run(gen); }
  nextTaskRng(){ this._taskNo++; return new Rng(this.g.sharedSeed*7919 + this._taskNo*104729); }
  addPoint(){ this.g.addPoint(this.team); }
  /** Tiếng riêng của DẠNG CÂU HỎI (round) hiện tại — flow.sounds.right / wrong — nếu có; không thì tiếng chung cả game. */
  sfx(k){ const fs = (this.flow && this.flow.sounds) || {}; if ((k === 'right' || k === 'wrong') && fs[k]){ this.g.playSound(fs[k], 'fx'); return; } this.g.sfx(k); }
  right(){ this.sfx('right'); }
  /** Phát tiếng của vật (file âm thanh gắn vào vật: tiếng đọc tên). Không dùng giọng đọc của trình duyệt. */
  playItem(item){ return !!(item && item.sound && this.g.playItemVoice(item.sound)); }
  /** Tiếng câu hỏi lúc đặt câu: file riêng của dạng câu hỏi (flow.sounds.prompt) nếu có, không thì tiếng của vật là đáp án. */
  /** File âm đọc câu hỏi: round.sound > flow.sounds.prompt > tiếng của vật là đáp án (khớp FlowWorld.PromptSoundFile). */
  promptFile(Q){
    if (Q && Q.rsound) return Q.rsound;
    const S = (this.flow && this.flow.sounds) || {}; if (S.prompt) return S.prompt;
    const it = Q && Q.items && Q.target >= 0 ? Q.items[Q.target] : null; return (it && it.sound) || '';
  }
  /** Tiếng câu hỏi lúc đặt câu. Chế độ CHUNG (sync): chỉ 1 luồng âm cho cả 2 đội — đội TRÁI khởi động vòng lặp (phát → nghỉ 4s → phát lại, tới khi cả 2 đội xong câu),
   *  đội phải KHÔNG phát gì (tránh 2 đội phát đè nhau). Chế độ riêng: mỗi đội tự phát. */
  /** Danh sách file âm đọc câu hỏi, phát NỐI TIẾP: round.sound > flow.sounds.parts (mảng biểu thức/tên file, vd ["=q.subject.sound","=q.targetItem.sound"] → "Gấu trúc" + "ở trên cái bàn") > promptFile.
   *  Khớp FlowWorld.PromptSoundFiles. */
  promptFiles(Q){
    const S = (this.flow && this.flow.sounds) || {};
    if (!(Q && Q.rsound) && Array.isArray(S.parts) && S.parts.length && this.scope){
      const sc = this.scope(), l = S.parts.map(p=> { try{ return F.expr.val(p, sc); } catch(e){ return ''; } }).filter(x=> typeof x === 'string' && x);
      if (l.length) return l;
    }
    const f = this.promptFile(Q); return f ? [f] : [];
  }
  playPrompt(Q){
    const l = this.promptFiles(Q);
    if (this.sync){ if (this.team === 0) this.g.promptLoop(l); return; }
    if (l.length) this.g.playSeq(l);
  }
  img(name){ return this.g.imgUrl(name); }
  theme(key, d){ const t = this.data.theme || {}; return t[key] || d; }

  build(){}              // dựng phần cố định (1 lần)
  beginTask(info, done){} // bắt đầu 1 lượt; gọi done(đúngNgayLầnĐầu, đáp án) đúng 1 lần
  describe(info, id, topic, desc, answers, correct){ Object.assign(info, { id, topic, description: desc, answers, correct }); }

  /** Vẽ 1 vật theo "diện mạo" item: ảnh > icon dựng sẵn > hình + màu. `size` = cạnh hộp. */
  drawItem(parent, item, x, y, size){
    // vật có ảnh nền (bgImage): ô ảnh nền + hình / icon của vật nằm trên, cỡ = figScale × ô (giống ô kéo-thả: ảnh nền + icon)
    if (item && item.bgImage){ const bu = this.img(item.bgImage); if (bu){ const box = UI.pic(parent, { url:bu }, WHITE, x, y, size, size); box.preserveAspect = false; const fs = +item.figScale > 0 ? +item.figScale : .72; World.prototype.drawItem.call(this, box, Object.assign({}, item, { bgImage: '' }), 0, 0, size*fs); return box; } }
    if (item && item.image){ const u = this.img(item.image); if (u) return UI.pic(parent, { url:u }, WHITE, x, y, size, size); }
    if (item && item.icon && F.ICON_KEYS.indexOf(item.icon) >= 0) return buildIcon(parent, item.icon, x, y, size);
    const sh = (item && item.shape) || 'circle';
    const rect = sh === 'rect';
    const n = UI.pic(parent, rect ? 'square' : sh, hex((item && item.color) || '#90A4AE'), x, y, size*(rect?1.5:1), size*(rect?.95:1));
    n.preserveAspect = false; n._paint();
    return n;
  }
  /** Tên hiển thị của item (label, hoặc tên icon). */
  nameOf(item){ return (item && (item.label || (item.icon && F.ICON_NAMES[item.icon]) || item.id)) || ''; }

  /** Pháo hoa / pháo giấy: sao-tim-tròn nhiều màu toả ra rồi mờ dần. `spread` = độ toả (1 = như cũ). Khớp StoryWorld.Confetti. */
  confetti(cx, cy, count, sound, spread){
    count = count || 16; spread = spread > 0 ? spread : 1;
    const shapes = ['star','heart','circle'];
    for (let i=0;i<count;i++){
      const n = UI.pic(this.root, shapes[i%3], hex(CONFETTI[i%CONFETTI.length]), cx, cy, this.U*.055, this.U*.055);
      n.setAsLast();
      const ang = (i/count)*Math.PI*2 + this.rng.next()*.4, dist = this.U*(.22 + this.rng.next()*.28)*spread;
      this.run(tw.moveTo(n, { x: cx + Math.cos(ang)*dist, y: cy + Math.sin(ang)*dist }, .8));
      this.run(this._fadeDestroy(n, .5, .5));
    }
    if (sound !== false) this.sfx('powerup');
  }
  *_fadeDestroy(n, delay, dur){ yield delay; if (!n.dead) yield* tw.fade(n, 0, dur); n.destroy(); }
  say(text, pos, color, seconds){
    if (!text) return;
    const t = UI.label(this.root, text, 34, color || WHITE, pos.x, pos.y, this.W*.92, 90, undefined, 'say'); t.setAsLast();
    this.run(this._sayRoutine(t, seconds == null ? 1.6 : seconds));
  }
  *_sayRoutine(t, s){ yield* tw.popIn(t, .25); yield s; if (!t.dead) yield* tw.fade(t, 0, .3); t.destroy(); }
  setWaiting(on){
    if (on){ if (this._wait) return; this._wait = UI.label(this.root, 'Chờ bạn nhé...', 34, hex('#FFE27A'), 0, this.P(.5,.045).y, this.W*.8, 45); this._wait.setAsLast(); }
    else if (this._wait){ this._wait.destroy(); this._wait = null; }
  }
}

class Game {
  constructor(host, data, opts){
    F.injectCss();
    this.data = data; this.opts = opts || {}; this.stopped = false;
    this.tasks = []; this.sharedSeed = (Math.random()*1e6) | 0;
    this.scores = [0, 0]; this.begun = [0, 0]; this.finished = [0, 0];
    host.innerHTML = '';
    const wrap = document.createElement('div'); wrap.className = 'fs-stage-wrap';
    const stage = document.createElement('div'); stage.className = 'fs-stage';
    wrap.appendChild(stage); host.appendChild(wrap);
    this.wrap = wrap; this.stage = stage;
    const hud = document.createElement('div'); hud.className = 'fs-hud';
    hud.innerHTML = '<span id="fsHudL">Đội trái: 0</span><span class="fs-ttl"></span><span id="fsHudR">Đội phải: 0</span>';
    hud.querySelector('.fs-ttl').textContent = data.title || '';
    stage.appendChild(hud); this.hudL = hud.children[0]; this.hudR = hud.children[2];
    const div = document.createElement('div'); div.className = 'fs-div'; stage.appendChild(div);
    this.worlds = [0,1].map(i=>{
      const root = new F.Node(stage, 'rect', 0, 0, 512, 500);
      root.el.style.cssText += `;left:${i*512}px;top:40px;transform:none;overflow:hidden;`;
      const W = Game.WorldClass;
      return new W(this, i, root, data);
    });
    this._fit = ()=>{ const r = wrap.getBoundingClientRect(); const k = Math.min(r.width/1024, r.height/540) || 1; stage.style.transform = `scale(${k})`; stage.style.left = Math.max(0,(r.width-1024*k)/2) + 'px'; stage.style.top = Math.max(0,(r.height-540*k)/2) + 'px'; };
    this._fit(); window.addEventListener('resize', this._fit);
    if (window.ResizeObserver){ this._ro = new ResizeObserver(this._fit); this._ro.observe(wrap); }
    this._last = performance.now(); this._startMusic(); this._startAnnounce();
    this._timer = setInterval(()=> this._tick(), 16);
    this.worlds.forEach((w,i)=> this.run(this._teamLoop(i)));
  }
  // run: chạy ngay bước đầu (như StartCoroutine) để không lộ 1 khung hình trước khi ẩn/thu nhỏ
  run(gen){ const t = { gen, wait: 0, dead: false }; let r; try{ r = gen.next(); }catch(e){ console.error('[FloorStory]', e); t.dead = true; return t; } if (r.done){ t.dead = true; return t; } if (typeof r.value === 'number') t.wait = r.value; this.tasks.push(t); return t; }
  _tick(){
    const now = performance.now(); let dt = (now - this._last)/1000; this._last = now; dt = Math.min(dt, .1); T.dt = dt;
    for (let i = this.tasks.length-1; i >= 0; i--){
      const t = this.tasks[i];
      if (t.dead){ this.tasks.splice(i,1); continue; }
      if (t.wait > 0){ t.wait -= dt; continue; }
      let r; try{ r = t.gen.next(); }catch(e){ console.error('[FloorStory]', e); t.dead = true; this.tasks.splice(i,1); continue; }
      if (r.done){ this.tasks.splice(i,1); continue; }
      if (typeof r.value === 'number') t.wait = r.value;
    }
    const sec = now/1000; this.worlds.forEach(w=>{ try{ if (w.update) w.update(dt, sec); }catch(e){ console.error('[FloorStory update]', e); } });
  }
  *_teamLoop(i){
    const world = this.worlds[i], other = 1 - i;
    yield .3;
    while (!this.stopped){
      const taskIdx = this.begun[i]++;
      let done = false;
      const info = {};
      const begin = ()=>{ this._announceSide(i, true); world.beginTask(info, (correct, ans)=>{
        if (done) return; done = true; this._announceSide(i, false); this.finished[i]++; this.hideIcon(i);
        if (correct) this.addPoint(i);
      }); };
      if (!world.sync || this.finished[other] >= taskIdx) begin();
      else { world.setWaiting(true); while (this.finished[other] < taskIdx && !this.stopped) yield null; world.setWaiting(false); begin(); }
      while (!done && !this.stopped) yield null;
      yield .4;
    }
  }
  /** Icon ✔ mặc định khi chạm đúng (khớp MiniGameControllerBase.ShowFeedbackIcon): hiện giữa nửa màn hình của đội, bật nảy, giữ tới khi đội đó xong lượt (hideIcon). */
  showIcon(team, ok){
    this.hideIcon(team);
    const w = this.worlds[team]; if (!w || this.opts.mute) return;
    // Đúng như icon của Unity (FeedbackIconBuilder): vòng tròn xanh #26C752 / đỏ #E02E2E + ✔/✖ trắng đậm; khung 20%×30% màn hình ở giữa nửa của đội (neo 0,15–0,35 × 0,30–0,60), vòng tròn vừa khung.
    const sz = Math.min(w.W * .4, w.H * .3 * 540/500), pos = w.P(.5, .45);
    if (w.data.iconAlign === 'answers'){ const ys = (w.elems || []).filter(e=> e.key != null && e.node && !e.node.dead && e.node.active !== false).map(e=> e.node.y); if (ys.length) pos.y = ys.reduce((a, b)=> a + b, 0) / ys.length; }   // iconAlign='answers': tâm icon ngang tâm đáp án (khớp FloorStoryController.AlignIconsToAnswers)
    const bg = F.UI.pic(w.root, 'circle', hex(ok ? '#26C752' : '#E02E2E'), pos.x, pos.y, sz, sz);
    F.UI.label(bg, ok ? '✔' : '✖', Math.round(sz*.3), WHITE, 0, 0, sz, sz, undefined, undefined, { bold:true });
    bg.setAsLast(); (this._icon = this._icon || [])[team] = bg; this.run(tw.popIn(bg, .3));
  }
  hideIcon(team){ const n = this._icon && this._icon[team]; if (n){ n.destroy(); this._icon[team] = null; } }
  addPoint(team){ this.scores[team]++; (team === 0 ? this.hudL : this.hudR).textContent = (team === 0 ? 'Đội trái: ' : 'Đội phải: ') + this.scores[team]; }
  /** Hiệu ứng ngắn: dùng file người dùng gắn (data.sounds.right / wrong) nếu có, không thì tiếng tổng hợp sẵn. */
  sfx(k){
    if (this.opts.mute) return;
    const S = this.data.sounds || {};
    if ((k === 'right' || k === 'wrong') && S[k]){ this.playSound(S[k], 'fx'); return; }
    (SFX[k] || SFX.tap)();
  }
  /** Phát file âm thanh theo tên (assets/…) qua opts.audioUrl. kênh 'voice' chỉ phát 1 tiếng một lúc. */
  playSound(name, ch){
    if (this.opts.mute || !name || !this.opts.audioUrl) return;
    const url = this.opts.audioUrl(name); if (!url) return;
    try{
      if (ch === 'voice' && this._voice){ try{ this._voice.pause(); }catch(e){} }
      const a = new Audio(url); if (ch === 'voice') this._voice = a;
      const pr = a.play(); if (pr && pr.catch) pr.catch(()=>{ a._blocked = true; });   // trình duyệt chặn tự phát → vòng lặp câu hỏi thử lại sau 4s
      return a;
    }catch(e){}
  }
  /** Nhận chạm vật: DỪNG âm câu hỏi đang phát → phát NGAY tiếng của vật (trả true nếu có phát). Judge chờ tiếng này xong + nghỉ 0,2s rồi mới hiện icon / phát tiếng đúng-sai
   *  (xem JUDGE.equals). Trong lúc tiếng vật phát, vòng lặp âm câu hỏi chưa đếm 4s nghỉ / chưa phát lại. Khớp FlowWorld.PlayItem (C#). */
  playItemVoice(name){
    if (this.opts.mute || !name || !this.opts.audioUrl) return false;
    if (this._voice){ this._voice._stopped = true; try{ this._voice.pause(); }catch(e){} }
    const it = this._item = { gen: ((this._item && this._item.gen) || 0) + 1, pending: false, a: null };
    it.a = this.playSound(name, 'voice');
    return !!it.a;
  }
  /** Đang có tiếng vật đang phát → vòng lặp âm câu hỏi phải chờ. */
  itemBusy(){ const it = this._item; return !!(it && (it.pending || (it.a && !it.a.ended && !it.a.paused && !it.a._blocked))); }
  /** Vòng lặp âm câu hỏi CHUNG 2 đội (chế độ sync): phát 1 lần → nghỉ 4s → phát lại, tới khi cả 2 đội đã xong câu hiện tại (khớp MiniGameControllerBase.QuestionAudioLoop).
   *  Gọi lại trong cùng 1 câu (vd lời "ready" của game ghi nhớ) thì bỏ qua — vòng đang chạy. Câu không có âm thì không lặp. */
  /** Phát nối tiếp các file (mỗi file chờ phát xong). Trả về true nếu file đầu phát được. Bị ngắt (chạm vật → _stopped) hoặc `alive()` sai thì dừng giữa chừng. */
  *seqVoice(names, alive){
    const l = Array.isArray(names) ? names : (names ? [names] : []);
    for (let i = 0; i < l.length && (!alive || alive()); i++){
      const a = this.playSound(l[i], 'voice'); if (!a){ if (i === 0) return false; continue; }
      let ended = false; a.addEventListener('ended', ()=> ended = true); a.addEventListener('error', ()=> ended = true);
      while (!ended && !a._blocked && !a._stopped && (!alive || alive())) yield null;
      if (a._stopped || a._blocked) return true;
    }
    return true;
  }
  playSeq(names){ if (!Array.isArray(names) || names.length < 2){ const f = Array.isArray(names) ? names[0] : names; if (f) this.playSound(f, 'voice'); return; } const self = this; this.run((function*(){ yield* self.seqVoice(names); })()); }
  promptLoop(name){
    const idx = this.begun[0] - 1;
    if (this._pl && this._pl.idx === idx && this._pl.open) return;
    if (this._pl) this._pl.open = false;
    const pl = this._pl = { idx, open: true };
    const stillOpen = ()=> pl.open && !this.stopped && !(this.finished[0] > idx && this.finished[1] > idx);
    const self = this;
    this.run((function*(){
      while (stillOpen()){
        if (!(yield* self.seqVoice(name, stillOpen))) break;   // không có âm (hoặc tắt tiếng) → không lặp; _stopped: bị ngắt vì có chạm vật
        for (let t = 0; t < self.restSec() && stillOpen(); t += T.dt){ if (self.itemBusy()) t = 0; yield null; }   // nghỉ (mặc định 4s) chỉ đếm khi không có tiếng vật
      }
      pl.open = false;
    })());
  }
  /** Nghỉ giữa 2 lần phát âm lặp (giây) — khớp GameSettings.QuestionAudioRepeat (Unity, ControlActivity "Nghỉ giữa 2 lần đọc câu hỏi"). Mặc định 4; host đặt opts.audioRepeat để đổi. */
  restSec(){ const n = Number(this.opts.audioRepeat); return isFinite(n) && n >= 0 ? n : 4; }
  /** ÂM THÔNG BÁO CHUNG (data.sounds.announce) — cơ chế y hệt SharedPromptAudio của Counting (Unity) / FlowWorld.AnnounceSide:
   *  có ít nhất 1 đội đang hiện câu hỏi (_announceActive) → phát TRỌN file (nhạc nền hạ nhỏ) → nghỉ ≥ restSec() → phát lại;
   *  cả 2 đội đều hết câu (icon đúng/sai, đếm "Next in"...) thì KHÔNG phát; có đội vào câu mới VÀ đã nghỉ đủ → phát. */
  _announceSide(i, on){ if (this._announceActive) this._announceActive[i] = !!on; }
  _startAnnounce(){
    this._announceActive = [false, false];
    const nm = (this.data.sounds || {}).announce; if (!nm || this.opts.mute || !this.opts.audioUrl) return;
    const self = this, act = this._announceActive;
    this.run((function*(){
      while (!self.stopped){
        while (!(act[0] || act[1]) && !self.stopped) yield null;   // chờ có đội hiện câu hỏi
        if (self.stopped) break;
        const a = self.playSound(nm, 'announce'); if (!a) break;
        self._announce = a;
        let ended = false; a.addEventListener('ended', ()=> ended = true); a.addEventListener('error', ()=> ended = true);
        if (self._music) self._music.volume = .1;
        while (!ended && !a._blocked && !self.stopped) yield null;   // đọc trọn, round đổi không cắt
        if (self._music) self._music.volume = .5;
        for (let t = 0; t < self.restSec() && !self.stopped; t += T.dt) yield null;   // nghỉ tối thiểu (bị chặn tự phát cũng nghỉ rồi thử lại)
      }
    })());
  }
  _startMusic(){
    const m = (this.data.sounds || {}).music; if (!m || this.opts.mute || !this.opts.audioUrl) return;
    const url = this.opts.audioUrl(m); if (!url) return;
    try{ const a = new Audio(url); a.loop = true; a.volume = .5; this._music = a; const pr = a.play(); if (pr && pr.catch) pr.catch(()=>{}); }catch(e){}
  }
  imgUrl(name){ return this.opts.imgUrl ? this.opts.imgUrl(name) : null; }
  stop(){
    this.stopped = true; clearInterval(this._timer); window.removeEventListener('resize', this._fit);
    if (this._ro) this._ro.disconnect();
    try{ if (this._voice) this._voice.pause(); if (this._music) this._music.pause(); if (this._announce) this._announce.pause(); }catch(e){}
    this.tasks.length = 0;
    if (this.wrap.parentNode) this.wrap.parentNode.removeChild(this.wrap);
  }
}
Game.WorldClass = null; // do fs_flow.js gán (FlowWorld)

F.World = World; F.Game = Game; F.SHAPES = SHAPES;
})();
