/**
 * EduXplore — CỔNG XEM BÁO CÁO (dự án Apps Script RIÊNG, nhỏ, chỉ đọc).
 *
 * Cập nhật: 2026-10-22. KHÔNG cùng dự án với DriveUpload.gs/Aggregate.gs: link công khai của cổng này chỉ đọc được
 * 2 file trong EduXplore_Logs/_report/ (report.json + dashboard.html), không có đường nào tới log thô hay ghi/xoá.
 *
 * Link xem:  https://script.google.com/macros/s/<ID>/exec?t=<VIEW_TOKEN>
 * Nhúng Google Sites: Nhúng → Theo URL → dán link trên. Đổi VIEW_TOKEN = thu hồi link cũ.
 *
 * CÀI ĐẶT (1 lần):
 *  1. script.google.com → Dự án mới → dán file này.
 *  2. Project Settings → Script properties → thêm VIEW_TOKEN = chuỗi dài ngẫu nhiên (≥ 20 ký tự, khác SECRET).
 *     Chọn khoảng thời gian (từ/đến ngày bất kỳ): thêm 2 Script properties
 *       AGG_URL = URL /exec của dự án tổng hợp (X01_GameLog)   AGG_KEY = SECRET của dự án đó
 *     → getRange() gọi ?action=report&from&to ở dự án đó (tính chính xác theo công thức, không nhân đôi code tính điểm).
 *  3. appsscript.json: "oauthScopes": ["https://www.googleapis.com/auth/drive.readonly", "https://www.googleapis.com/auth/script.external_request"]
 *     và "webapp": { "executeAs": "USER_DEPLOYING", "access": "ANYONE_ANONYMOUS" }.
 *  4. Chạy authorize() một lần → cấp quyền. Deploy → New deployment → Web app → Execute as: Me; Who has access: Anyone.
 *     Đổi code sau này: Deploy → Manage deployments → bút chì → New version.
 */

var ROOT_NAME = 'EduXplore_Logs';
var DATA_MARK = '/*EDUX_DATA*/null';
var TOKEN_MARK = '/*EDUX_TOKEN*/""';

function doGet(e) {
  var t = (e && e.parameter && e.parameter.t) || '';
  var tok = PropertiesService.getScriptProperties().getProperty('VIEW_TOKEN');
  if (!tok || t !== tok) return HtmlService.createHtmlOutput('Không có quyền truy cập.').setTitle('EduXplore');
  try {
    var dir = reportDir_();
    if (e.parameter.page === 'live') return livePage_(dir, t);   // ?t=<VIEW_TOKEN>&page=live — Tuyển sinh trực tiếp
    var html = readText_(dir, 'dashboard.html');
    var json = readText_(dir, 'report.json');
    if (html.indexOf(DATA_MARK) < 0) throw new Error('dashboard.html thiếu chỗ đặt dữ liệu');
    var data = json.replace(/<\//g, '<\\/');            // không để dữ liệu tự đóng thẻ <script>
    html = html.split(DATA_MARK).join(data);             // split/join: không bị ký tự đặc biệt của replace()
    html = html.split(TOKEN_MARK).join(JSON.stringify(t)); // trang dùng token này để gọi getRange()
    return HtmlService.createHtmlOutput(html)
      .setTitle('Báo cáo kết quả học tập · EduXplore')
      .addMetaTag('viewport', 'width=device-width, initial-scale=1')
      .setXFrameOptionsMode(HtmlService.XFrameOptionsMode.ALLOWALL);   // cho phép nhúng iframe (Google Sites)
  } catch (err) {
    return HtmlService.createHtmlOutput('Chưa có báo cáo (' + String(err.message || err) + ').').setTitle('EduXplore');
  }
}

function reportDir_() {
  var r = DriveApp.getFoldersByName(ROOT_NAME);
  if (!r.hasNext()) throw new Error('thiếu thư mục ' + ROOT_NAME);
  var d = r.next().getFoldersByName('_report');
  if (!d.hasNext()) throw new Error('thiếu thư mục _report');
  return d.next();
}

function readText_(dir, name) {
  var it = dir.getFilesByName(name);
  if (!it.hasNext()) throw new Error('thiếu ' + name);
  return it.next().getBlob().getDataAsString('UTF-8');
}

/**
 * Trang gọi (google.script.run) để xem báo cáo của khoảng ngày bất kỳ. Trả chuỗi JSON.
 * Phải có đúng VIEW_TOKEN; chỉ chuyển tiếp 2 ngày (yyyy-MM-dd) tới dự án tổng hợp, không nhận tham số nào khác.
 */
function getRange(t, from, to) {
  var tok = PropertiesService.getScriptProperties().getProperty('VIEW_TOKEN');
  if (!tok || t !== tok) throw new Error('Không có quyền truy cập');
  var ok = /^\d{4}-\d{2}-\d{2}$/;
  if (!ok.test(from) || !ok.test(to)) throw new Error('Ngày không hợp lệ');
  var props = PropertiesService.getScriptProperties();
  var url = props.getProperty('AGG_URL'), key = props.getProperty('AGG_KEY');
  if (!url || !key) throw new Error('Chưa cấu hình AGG_URL / AGG_KEY');
  var q = url + (url.indexOf('?') < 0 ? '?' : '&') + 'action=report&from=' + from + '&to=' + to + '&key=' + encodeURIComponent(key);
  var r = UrlFetchApp.fetch(q, { muteHttpExceptions: true, followRedirects: true });
  var body = r.getContentText();
  if (r.getResponseCode() !== 200) throw new Error('Máy chủ tổng hợp trả lỗi ' + r.getResponseCode());
  var j;
  try { j = JSON.parse(body); } catch (e) { throw new Error('Phản hồi không hợp lệ'); }
  if (j.ok === false) throw new Error(j.error || 'Lỗi tính báo cáo');
  return body;
}

/** Chạy 1 lần để cấp quyền đọc Drive (và gọi ngoài). */
function authorize() { reportDir_(); UrlFetchApp.fetch('https://www.google.com', { muteHttpExceptions: true }); }

/* ── Tuyển sinh lớp 1 — XEM TRỰC TIẾP ─────────────────────────────────────────────────────────────
 * Trang = _report/live.html (Tools/build_tuyensinh_live.py + push_to_drive.py --only live), mở bằng ?t=<VIEW_TOKEN>&page=live.
 * Trang gọi getLive() mỗi 10 giây: đọc các file phiên *_TuyenSinhLop1.json của ngày chọn ở MỌI máy
 * (EduXplore_Logs/<máy>/<yyyy-MM-dd>/) rồi trả các dòng round. K02 đẩy file sau mỗi câu (SheetsSyncManager, 15–30 giây),
 * nên độ trễ ~15–40 giây. Chưa chạy trên Apps Script thật.
 */
function livePage_(dir, t) {
  var html = readText_(dir, 'live.html');
  html = html.split(TOKEN_MARK).join(JSON.stringify(t));
  return HtmlService.createHtmlOutput(html)
    .setTitle('Kết quả Tuyển sinh lớp 1 · trực tiếp')
    .addMetaTag('viewport', 'width=device-width, initial-scale=1')
    .setXFrameOptionsMode(HtmlService.XFrameOptionsMode.ALLOWALL);
}

var LIVE_FIELDS = ['time', 'name', 'className', 'slot', 'round', 'questionId', 'question', 'answer', 'correctAnswer', 'correct', 'answerTimeSec', 'realSec', 'shown', 'pickSlot', 'correctSlot', 'boot', 'mono'];
var LIVE_FROM = '2026-12-11';   // log có boot/mono (giờ thật khi đồng hồ máy sai) bắt đầu từ ngày này

/** Trả chuỗi JSON {days:[yyyy-MM-dd...], sessions:[{file, mtime(ms), base, link, anchor, suspect, entries:[round...]}]} của ngày `date` (rỗng = hôm nay).
 *  Thư mục ngày trước 2026-09-01 hoặc sau hôm nay là do đồng hồ máy sai (mất mạng): ngày thật của file lấy theo giờ Drive (lúc upload),
 *  chỉ nhận file mới từ LIVE_FROM trở đi. Trang tự tính lại giờ từng dòng bằng anchor / link.
 *  CACHE (CacheService, 6 giờ): kết quả đã đọc của TỪNG file, khoá = id file + giờ sửa cuối. File đã xong không đổi nên lần xem sau chỉ tốn
 *  việc liệt kê file; file đang chơi đổi giờ sửa mỗi lần upload nên tự đọc lại. Danh sách ngày cache 2 phút. */
function getLive(t, date) {
  var tok = PropertiesService.getScriptProperties().getProperty('VIEW_TOKEN');
  if (!tok || t !== tok) throw new Error('Không có quyền truy cập');
  var tz = Session.getScriptTimeZone();
  var today = Utilities.formatDate(new Date(), tz, 'yyyy-MM-dd');
  if (!date) date = today;
  if (!/^\d{4}-\d{2}-\d{2}$/.test(date)) throw new Error('Ngày không hợp lệ');
  var cache = CacheService.getScriptCache();
  var cachedDays = cache.get('lv2:days');
  var days = {}, daysFresh = !cachedDays, cands = [];
  if (cachedDays) { try { JSON.parse(cachedDays).forEach(function (d) { days[d] = true; }); } catch (e) { daysFresh = true; } }
  var root = DriveApp.getFoldersByName(ROOT_NAME);
  if (!root.hasNext()) throw new Error('thiếu thư mục ' + ROOT_NAME);
  var devs = root.next().getFolders();
  while (devs.hasNext()) {
    var dev = devs.next();
    if (dev.getName().charAt(0) === '_') continue;          // _report, _state, _Old...
    var ds = dev.getFolders();
    while (ds.hasNext()) {
      var df = ds.next(), dn = df.getName();
      if (!/^\d{4}-\d{2}-\d{2}$/.test(dn)) continue;
      var suspect = dn < '2026-09-01' || dn > today;
      if (!suspect && dn !== date && !daysFresh) continue;   // đã có danh sách ngày trong cache
      var fs = df.searchFiles("title contains 'TuyenSinhLop1'");
      if (!suspect && dn !== date) { if (fs.hasNext()) days[dn] = true; continue; }   // ngày khác: chỉ liệt kê nếu có log Tuyển sinh
      while (fs.hasNext()) {
        var f = fs.next();
        var upd = f.getLastUpdated();
        var fday = suspect ? Utilities.formatDate(upd, tz, 'yyyy-MM-dd') : dn;
        if (suspect && fday < LIVE_FROM) continue;
        days[fday] = true;
        if (fday !== date) continue;
        cands.push({ dev: dev.getName(), f: f, suspect: suspect, mtime: upd.getTime(), key: 'lv2:' + f.getId() + ':' + upd.getTime() });
      }
    }
  }
  var sessions = [], hit = cands.length ? cache.getAll(cands.map(function (c) { return c.key; })) : {};
  for (var c = 0; c < cands.length; c++) {
    var v = hit[cands[c].key], ses;
    if (v !== undefined && v !== null) ses = JSON.parse(v);
    else {
      ses = liveSession_(cands[c]);
      if (ses !== undefined) { try { cache.put(cands[c].key, JSON.stringify(ses), 21600); } catch (e) {} }   // undefined = file đang ghi dở: không cache
    }
    if (ses) sessions.push(ses);
  }
  days[today] = true;
  if (daysFresh) { try { cache.put('lv2:days', JSON.stringify(Object.keys(days)), 120); } catch (e) {} }
  var list = Object.keys(days).sort().slice(-30);
  return JSON.stringify({ days: list, sessions: sessions });
}

/** Đọc 1 file log Tuyển sinh thành phiên gọn. null = bỏ qua (không có dòng round / log cũ không có boot); undefined = file đang ghi dở. */
function liveSession_(c) {
  var entries;
  try { entries = JSON.parse(c.f.getBlob().getDataAsString('UTF-8')).entries || []; } catch (err) { return undefined; }
  if (c.suspect && !(entries.length && entries[0].boot)) return null;   // log cũ không có boot: không xác định được giờ, bỏ qua
  var baseSec = 5, link = null, anchor = null, rounds = [];
  for (var i = 0; i < entries.length; i++) {
    var et = entries[i].eventType;
    if (et === 'config') { baseSec = entries[i].baseSec; continue; }
    if (et === 'link') { link = { seq: entries[i].seq, prevFile: entries[i].prevFile, prevSeq: entries[i].prevSeq, prevTime: entries[i].prevTime, prevBoot: entries[i].prevBoot, clockTrusted: entries[i].clockTrusted, boot: entries[i].boot }; continue; }
    if (et === 'anchor') { if (!anchor) anchor = { boot: entries[i].boot, serverMs: entries[i].serverMs, mono: entries[i].mono }; continue; }
    if (et !== 'round') continue;
    var o = {};
    for (var k = 0; k < LIVE_FIELDS.length; k++) o[LIVE_FIELDS[k]] = entries[i][LIVE_FIELDS[k]];
    rounds.push(o);
  }
  if (!rounds.length) return null;
  return { file: c.dev + '/' + c.f.getName(), mtime: c.mtime, base: baseSec, link: link, anchor: anchor, suspect: c.suspect, entries: rounds };
}
