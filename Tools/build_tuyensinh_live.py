"""Sinh trang xem kết quả Tuyển sinh TRỰC TIẾP: WebTools/TuyenSinhLive/live_src.html + ngân hàng câu/ảnh/công thức → dist/live.html.

    python -I -X utf8 Tools/build_tuyensinh_live.py [--sample <log.json>]

--sample: ghi thêm dist/live_sample.json từ 1 file log phiên thật (xem thử trang ngoài Apps Script: mở dist/live.html qua máy chủ tĩnh).
Đẩy lên Drive (để cổng ReportGateway phục vụ): docs/danh-gia-nang-luc/web/tools/push_to_drive.py --only live (xem docs/tuyen-sinh-lop1.md).
"""
import argparse, base64, datetime, io, json, os, sys
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
PROJ = os.path.normpath(os.path.join(HERE, '..'))
ROOT = os.path.join(PROJ, 'Assets', 'Game', 'Resources', 'TuyenSinh')
PIPE = os.path.join(PROJ, 'docs', 'danh-gia-nang-luc', 'tool', 'pipeline')
OUT = os.path.join(PROJ, 'WebTools', 'TuyenSinhLive')
sys.path.insert(0, PIPE); sys.dont_write_bytecode = True
import gen, class_page, edux_lib as EL

PICTURE = ('Mix', 'Quy luật', 'Trái phải', 'Màu', 'Hình', 'To nhỏ', 'Đếm')   # nhóm vẽ đáp án bằng hình (Đếm: ô số)
GROUPS = ['Màu', 'Hình', 'To nhỏ', 'Đếm', 'Chữ cái', 'Trái phải', 'Mix', 'Quy luật']


def uri(im, fmt='PNG'):
    buf = io.BytesIO(); im.quantize(colors=128, method=Image.FASTOCTREE).save(buf, fmt, optimize=True)   # bảng màu 128: nhỏ hơn ~3 lần, đủ cho hình đơn giản
    return 'data:image/png;base64,' + base64.b64encode(buf.getvalue()).decode()


def thumb(name, box=(160, 160)):
    im = Image.open(os.path.join(ROOT, 'images', name + '.png')).convert('RGBA'); im.thumbnail(box, Image.LANCZOS)
    return uri(im)


def prompt_uri(q):
    items = [p for p in q.get('prompt', []) if p['img'] not in ('speaker', 'panel', '?', 'cay')]
    if not items: return ''
    c = Image.new('RGBA', (700, 700), (0, 0, 0, 0))
    for p in items:
        t = Image.open(os.path.join(ROOT, 'images', p['img'] + '.png')).convert('RGBA').resize((round(p['w']), round(p['h'])), Image.LANCZOS)
        c.alpha_composite(t, (round(350 + p['x'] - p['w'] / 2), round(p['y'] - p['h'] / 2)))
    c = c.crop(c.getbbox()); c.thumbnail((440, 140), Image.LANCZOS)
    return uri(c)


def main():
    ap = argparse.ArgumentParser(); ap.add_argument('--sample'); a = ap.parse_args()
    data = json.load(open(os.path.join(ROOT, 'questions.json'), encoding='utf-8'))
    cfg = json.load(open(os.path.join(PIPE, 'config.json'), encoding='utf-8-sig'))
    q, imgs = {}, set()
    for x in data['questions'] + data['bank']:
        if 'options' not in x: continue
        q[x['id']] = {'g': x['group'], 'p': prompt_uri(x)}
        _it = [p for p in x.get('prompt', []) if p['img'] not in ('speaker', 'panel', '?', 'cay')]
        if _it:   # cỡ hình đề + cỡ ô đáp án trong game (px màn hình) → phiếu vẽ đúng tỉ lệ
            q[x['id']]['pg'] = [round(max(p['x'] + p['w'] / 2 for p in _it) - min(p['x'] - p['w'] / 2 for p in _it)),
                                round(max(p['y'] + p['h'] / 2 for p in _it) - min(p['y'] - p['h'] / 2 for p in _it))]
            q[x['id']]['od'] = x.get('disc') or 100
            q[x['id']]['n'] = len(x['options'])
        if x['group'] == 'Trái phải':   # vật chuẩn ở giữa (cây / ngôi nhà) đúng như trên sàn
            mid = next((d['img'] for d in x.get('prompt', []) if d['img'] not in ('speaker', 'panel', '?')), None)
            if mid: q[x['id']]['mid'] = mid; imgs.add(mid)
        if x['group'] in PICTURE:   # log cũ chưa có `shown`: vẽ theo thứ tự gốc của câu (d = chuỗi TuyenSinhController.Describe ghi vào log)
            u6 = x.get('layout') == 'u6'
            q[x['id']]['c'] = x['correct']
            q[x['id']]['o'] = [{'k': ('t:' + o['text']) if (o.get('text') and not o.get('img')) else o['img'] + ('@%d' % round(o['size']) if o.get('size') else ''),
                                'd': o['text'] if o.get('text') else o['name'] if o.get('name') else o['img'] + ('_nho' if u6 and o.get('size', 99) < 40 else '') + ((' (trái)' if i < 3 else ' (phải)') if u6 else '')}
                               for i, o in enumerate(x['options'])]
        if x['group'] in PICTURE:
            for o in x['options']:
                if o.get('img'): imgs.add(o['img'])
    imgs.add('cay')
    for f in os.listdir(os.path.join(ROOT, 'images')):
        if f.startswith('the_') and f.endswith('.png'): imgs.add(f[:-4])
    letters = data['letters']
    total = sum(1 for x in data['questions'] if x['id'] != 'chu') + len(letters.get('vowels', [])[:letters['count_each']]) + len(letters.get('consonants', [])[:letters['count_each']])
    css = gen.css + class_page.CSS + 'html,body{margin:0;overflow:hidden}.sheet{box-sizing:border-box}.sheet .dtx{display:none}.sheet .brow{padding-top:0;padding-bottom:0;margin:0;min-height:0}.sheet .brow *{line-height:14px}.sheet .drow{padding:3px 0}'
    logo = Image.open(os.path.join(PROJ, 'docs', 'danh-gia-nang-luc', 'mau', 'logo.png')).convert('RGBA'); logo.thumbnail((400, 140), Image.LANCZOS)
    mult = {x['id']: x['mult'] for x in data['questions'] + data.get('bank', []) if x.get('mult')}
    bank = {'m': mult, 'groups': GROUPS, 'total': total, 'q': q, 'img': {n: thumb(n, (96, 96) if n != 'cay' else (96, 96)) for n in sorted(imgs)},
            'cfg': {'formula': cfg['formula'], 'diag': cfg['diag'], 'DIAG': EL.DIAG}, 'css': css, 'logo': uri(logo),
            'built': datetime.datetime.now().strftime('%d/%m %H:%M')}
    src = open(os.path.join(OUT, 'live_src.html'), encoding='utf-8').read()
    assert '/*EDUX_BANK*/null' in src and '/*EDUX_TOKEN*/""' in src
    blob = json.dumps(bank, ensure_ascii=False, separators=(',', ':')).replace('</', '<\/')
    html = src.replace('/*EDUX_BANK*/null', blob)      # TOKEN giữ nguyên: cổng điền lúc phục vụ
    os.makedirs(os.path.join(OUT, 'dist'), exist_ok=True)
    open(os.path.join(OUT, 'dist', 'live.html'), 'w', encoding='utf-8').write(html)
    print('dist/live.html %d KB, %d ảnh, tổng %d câu' % (len(html) // 1024, len(imgs), total))
    if a.sample:
        d = json.load(open(a.sample, encoding='utf-8-sig'))
        rounds = [e for e in d['entries'] if e.get('eventType') == 'round']
        fn = os.path.basename(a.sample)
        sample = {'days': [fn[:10]], 'sessions': [{'file': fn, 'mtime': int(datetime.datetime.now().timestamp() * 1000), 'entries': rounds}]}
        open(os.path.join(OUT, 'dist', 'live_sample.json'), 'w', encoding='utf-8').write(json.dumps(sample, ensure_ascii=False))
        print('dist/live_sample.json', len(rounds), 'dòng')


if __name__ == '__main__':
    main()
