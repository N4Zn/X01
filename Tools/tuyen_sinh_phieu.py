"""Phiếu kết quả Tuyển sinh lớp 1 theo TỪNG CÂU (HTML 1 file/bé, ảnh nhúng base64).

    python -I -X utf8 Tools/tuyen_sinh_phieu.py <log.json> [--name "Tên bé"] [--out thư_mục]

Log phải là file phiên `*_TuyenSinhLop1.json` (K02 đẩy lên Drive). Trường `shown`/`pickSlot` (đáp án đúng thứ tự trên sàn,
ô bé chạm) chỉ có ở log mới; log cũ vẫn ra phiếu nhưng câu hình chỉ có chữ, không vẽ lại đáp án.
Mẫu duyệt: docs/tuyen-sinh-lop1.md (mục Phiếu kết quả).
"""
import argparse, base64, html, io, json, os, sys
from PIL import Image

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'Assets', 'Game', 'Resources', 'TuyenSinh')
DATA = json.load(open(os.path.join(ROOT, 'questions.json'), encoding='utf-8'))
QS = {q['id']: q for q in DATA['questions'] + DATA['bank'] if 'options' in q}
PICTURE = ('Mix', 'Quy luật', 'Trái phải')
U6 = [(-185, 515), (-155, 405), (-68, 320), (68, 320), (155, 405), (185, 515)]
COLOR = {'do': 'đỏ', 'vang': 'vàng', 'xanh': 'xanh', 'tim': 'tím', 'duong': 'xanh dương', 'la': 'xanh lá'}
SHAPE = {'tron': 'hình tròn', 'vuong': 'hình vuông', 'tamgiac': 'hình tam giác'}
THING = {'ga': 'gà', 'tao': 'táo', 'meo': 'mèo', 'cho': 'chó', 'tho': 'thỏ', 'vit': 'vịt', 'bong': 'bóng', 'xe': 'xe'}
_cache = {}


def b64(name, box):
    k = (name, box)
    if k not in _cache:
        im = Image.open(os.path.join(ROOT, 'images', name + '.png')).convert('RGBA')
        im.thumbnail(box, Image.LANCZOS)
        buf = io.BytesIO(); im.save(buf, 'PNG', optimize=True)
        _cache[k] = 'data:image/png;base64,' + base64.b64encode(buf.getvalue()).decode()
    return _cache[k]


def exists(name): return os.path.exists(os.path.join(ROOT, 'images', name + '.png'))


def pretty(group, raw):
    """Chữ mô tả 1 đáp án (raw = chuỗi log: tên hoặc ảnh)."""
    p = raw.split('_')
    try:
        if group == 'Màu': return 'màu ' + COLOR[p[-1]]
        if group == 'Hình': return SHAPE[p[0]]
        if group == 'To nhỏ': return 'con %s %s' % (THING.get(p[0], p[0]), 'to' if p[-1] == 'to' else 'nhỏ')
        if group == 'Trái phải': return 'con %s bên %s' % (THING.get(p[0], p[0]), 'trái' if p[-1] == 'trai' else 'phải')
        if group == 'Chữ cái': return 'chữ ' + raw
    except (KeyError, IndexError):
        pass
    return raw


def prompt_img(q, height=96):
    items = [p for p in q.get('prompt', []) if p['img'] not in ('speaker', 'panel', '?', 'cay')]
    if not items: return ''
    c = Image.new('RGBA', (700, 700), (0, 0, 0, 0))
    for p in items:
        t = Image.open(os.path.join(ROOT, 'images', p['img'] + '.png')).convert('RGBA').resize((round(p['w']), round(p['h'])), Image.LANCZOS)
        c.alpha_composite(t, (round(350 + p['x'] - p['w'] / 2), round(p['y'] - p['h'] / 2)))
    c = c.crop(c.getbbox()); c.thumbnail((620, 200), Image.LANCZOS)
    buf = io.BytesIO(); c.save(buf, 'PNG', optimize=True)
    return '<br><img class="qp%s" src="data:image/png;base64,%s">' % (' big' if q['group'] in ('Quy luật', 'Mix') else '', base64.b64encode(buf.getvalue()).decode())


def option_cells(q, shown, pick):
    """Vẽ lại đáp án đúng thứ tự trên sàn; viền xanh = đúng, đỏ = bé chọn."""
    correct_key = shown_key(q, q['options'][q['correct']])
    keys = shown.split('|')
    def cls(k, slot): return ('right ' if k == correct_key else '') + ('pick ' if slot == pick else '')
    if q.get('layout') == 'u6':
        items = []
        for slot, k in enumerate(keys[:6]):
            img, _, size = k.partition('@'); size = float(size or 60)
            x, y = U6[slot]; cx, cy = (x + 240) * .5, (y - 290) * .5 + 25
            items.append('<span class="o m %s" style="left:%.0fpx;top:%.0fpx"><img src="%s" style="width:%.0fpx;height:%.0fpx"></span>'
                         % (cls(k, slot), cx - 25, cy - 25, b64(img, (80, 80)), size * .5, size * .5))
        return '<div class="map">' + ''.join(items) + '<i class="mid"></i><b class="lb l">trái</b><b class="lb r">phải</b></div>'
    cells = []
    for slot, k in enumerate(keys):
        img = k.partition('@')[0]
        cells.append('<span class="o %s"><img src="%s"></span>' % (cls(k, slot), b64(img, (80, 80))))
    if q['group'] == 'Trái phải': cells.insert(1, '<img class="mid2" src="%s">' % b64('cay', (80, 80)))
    return ''.join(cells)


def shown_key(q, o):
    if o.get('text'): return 't:' + o['text']
    return o['img'] + ('@%d' % round(o['size']) if o.get('size', 0) > 0 else '')


def row(n, e):
    qid = e.get('questionId', '')
    q = QS.get(qid)
    group = q['group'] if q else ('Chữ cái' if qid.startswith('chu_') else '')
    picked = e.get('answer', ''); right = e.get('correctAnswer', '')
    ok = bool(e['correct']); none = picked.startswith('(không')
    st = 'bad' if none else ('ok' if ok else 'wrong')
    say = '🔊 “%s”' % html.escape(e.get('question', ''))
    shown = e.get('shown', '')
    if q and group in PICTURE and shown:
        qcell = say + prompt_img(q)
        acell = option_cells(q, shown, e.get('pickSlot', -1)) + ('<div class="mut">Bé không chọn</div>' if none else '')
    elif q and group in PICTURE:   # log cũ, không có thứ tự đáp án: chỉ chữ
        qcell = say + prompt_img(q)
        acell = 'Bé chọn: <b>%s</b>' % html.escape(picked) + ('' if ok else ' <span class="mut">· đúng: %s</span>' % html.escape(right))
    else:
        qcell = say + (prompt_img(q) if q else '')
        if group == 'Đếm' or not group:
            pk, rt = picked, right
        else:
            pk, rt = pretty(group, picked), pretty(group, right)
        if none: acell = '<span class="mut">Không trả lời</span> · đúng: <b>%s</b>' % html.escape(rt)
        else: acell = 'Bé chọn: <b>%s</b>' % html.escape(pk) + ('' if ok else ' <span class="mut">· đúng: %s</span>' % html.escape(rt))
    badge = {'ok': '✓', 'wrong': '✗', 'bad': '–'}[st]
    return group, ok, '<tr class="%s"><td class="n">%d</td><td><span class="g">%s</span></td><td>%s</td><td>%s</td><td class="r %s">%s</td><td class="s">%.1fs</td></tr>' % (
        st, n, html.escape(group), qcell, acell, st, badge, e.get('answerTimeSec', 0))


CSS = """:root{--ink:#241f33;--dim:#7a7488;--line:#e3ded4;--ok:#2f9d6b;--bad:#d64f5f}
*{box-sizing:border-box}body{margin:0;background:#ece8df;color:var(--ink);font:13px/1.4 system-ui,"Segoe UI",sans-serif;padding:16px}
.page{width:794px;max-width:100%;margin:0 auto;background:#fff;border-radius:10px;padding:22px 26px}
@media print{body{background:#fff;padding:0}.page{width:auto;padding:0}tr{break-inside:avoid}}
.top{display:flex;align-items:center;border-bottom:2px solid var(--ink);padding-bottom:10px}h1{font-size:18px;margin:0}.sub{color:var(--dim);font-size:12px}
.score{margin-left:auto;text-align:center;background:#f3efe6;border-radius:10px;padding:6px 16px}.score b{font-size:26px}.score small{display:block;color:var(--dim);font-size:11px}
.meta{display:grid;grid-template-columns:repeat(3,1fr);gap:6px;margin:10px 0}.meta div{background:#f7f4ee;border-radius:6px;padding:4px 9px}.meta small{color:var(--dim);display:block;font-size:10px}
.chips{display:flex;gap:6px;flex-wrap:wrap;margin-bottom:10px}.chip{border:1px solid var(--line);border-radius:14px;padding:2px 10px;font-size:12px}.chip span{font-weight:700;margin-left:6px}
table{width:100%;border-collapse:collapse}th{text-align:left;font-size:11px;color:var(--dim);border-bottom:2px solid var(--ink);padding:4px 6px}
td{border-bottom:1px solid var(--line);padding:5px 6px;vertical-align:middle}tr.wrong td:first-child{box-shadow:inset 3px 0 var(--bad)}tr.ok td:first-child{box-shadow:inset 3px 0 var(--ok)}
.n{width:26px;color:var(--dim)}.g{background:#efe9f7;border-radius:9px;padding:0 8px;font-size:11px;white-space:nowrap}.s{width:44px;color:var(--dim);text-align:right}
.r{width:30px;text-align:center;font-weight:800;font-size:16px}.r.ok{color:var(--ok)}.r.wrong{color:var(--bad)}.r.bad{color:#999}.mut{color:var(--dim)}
.qp{height:46px;margin-top:3px;background:#f1f7ea;border-radius:5px;padding:2px}.qp.big{height:96px}
.o{display:inline-block;width:46px;height:46px;border:2px solid var(--line);border-radius:7px;margin-right:4px;background:#fafafa;padding:2px;vertical-align:middle}.o img{width:100%;height:100%;object-fit:contain}
.o.right{border-color:var(--ok);background:#e8f8ee}.o.pick{border-color:var(--bad);background:#fdeaed}.o.pick.right{border-color:var(--ok);background:#e8f8ee;box-shadow:0 0 0 2px var(--ok)}
.map{position:relative;width:240px;height:165px;background:#f1f7ea;border-radius:8px}.map .o.m{position:absolute;margin:0;width:50px;height:50px;display:flex;align-items:center;justify-content:center}.map .o.m img{width:auto;height:auto;max-width:none}
.mid{position:absolute;left:119px;top:6px;bottom:6px;border-left:2px dashed #b9c9a6}.lb{position:absolute;top:2px;font-size:10px;color:var(--dim);font-weight:400}.lb.l{left:6px}.lb.r{right:6px}.mid2{height:40px;vertical-align:middle;margin:0 6px}
.legend{display:flex;gap:14px;font-size:11px;color:var(--dim);margin:8px 0 0;flex-wrap:wrap}"""


def phieu(name, entries):
    rows, groups = [], {}
    for n, e in enumerate(entries, 1):
        g, ok, r = row(n, e)
        rows.append(r); groups.setdefault(g, []).append(ok)
    total = sum(1 for e in entries if e['correct'])
    chips = ''.join('<div class="chip"><b>%s</b><span>%d/%d</span></div>' % (html.escape(g), sum(v), len(v)) for g, v in groups.items())
    day = entries[0]['time'][:10] if entries else ''
    return ('<!DOCTYPE html><html lang="vi"><head><meta charset="utf-8"><title>Phiếu kết quả - %s</title><style>%s</style></head><body><main class="page">'
            '<div class="top"><div><h1>Phiếu kết quả kiểm tra đầu vào lớp 1</h1><div class="sub">Từng câu: lời đọc, bé chọn, đáp án đúng</div></div>'
            '<div class="score"><b>%d/%d</b><small>câu đúng</small></div></div>'
            '<div class="meta"><div><small>Họ tên</small>%s</div><div><small>Ngày thi</small>%s</div><div><small>Bên đứng</small>%s</div></div>'
            '<div class="chips">%s</div><table><thead><tr><th>#</th><th>Nhóm</th><th style="width:42%%">Câu hỏi</th><th>Bé chọn / đáp án</th><th></th><th>Giây</th></tr></thead><tbody>%s</tbody></table>'
            '<div class="legend"><span>hình đáp án vẽ đúng thứ tự trên sàn, trái → phải</span><span>viền xanh = đáp án đúng · viền đỏ = bé chọn sai</span></div>'
            '</main></body></html>') % (html.escape(name), CSS, total, len(entries), html.escape(name), day,
                                       'Đội xanh (nửa trái)' if entries and entries[0]['slot'] == 'left' else 'Đội đỏ (nửa phải)', chips, ''.join(rows))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('log'); ap.add_argument('--name'); ap.add_argument('--out', default='.')
    a = ap.parse_args()
    data = json.load(open(a.log, encoding='utf-8-sig'))
    rounds = [e for e in data['entries'] if e.get('eventType') == 'round']
    names = list(dict.fromkeys(e['name'] for e in rounds))
    if a.name: names = [n for n in names if n == a.name]
    os.makedirs(a.out, exist_ok=True)
    stem = os.path.splitext(os.path.basename(a.log))[0]
    for n in names:
        mine = [e for e in rounds if e['name'] == n]
        path = os.path.join(a.out, '%s_%s.html' % (stem, n.replace(' ', '_').replace('/', '-')))
        open(path, 'w', encoding='utf-8').write(phieu(n, mine))
        print(path, '%d/%d' % (sum(1 for e in mine if e['correct']), len(mine)))


if __name__ == '__main__':
    main()
