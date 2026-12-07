#!/usr/bin/env python3
"""Dựng ảnh thẻ game (480x288) cho ControlActivity: NativePlugins/ControlUiAndroidLib/controlui/src/main/assets/game_tiles/<GameId>.jpg
từ chính ảnh của game trong Assets/Game/Resources/StoryData/<GameId>/ (nền cảnh + vài vật). Chạy: python Tools/floorstory_pack/make_tiles.py [GameId ...]
Sau đó build lại aar: sh Tools/build-aar.sh controlui"""
import os, sys
from PIL import Image, ImageDraw, ImageFilter
root = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..')
SD = os.path.join(root, 'Assets', 'Game', 'Resources', 'StoryData')
OUT = os.path.join(root, 'NativePlugins', 'ControlUiAndroidLib', 'controlui', 'src', 'main', 'assets', 'game_tiles')
W, H, S = 480, 288, 2   # vẽ gấp đôi rồi thu nhỏ cho mịn

def img(g, f): return Image.open(os.path.join(SD, g, f)).convert('RGBA')
def hexc(h): return tuple(int(h[i:i+2], 16) for i in (1, 3, 5))
def cover(im, w, h):
    r = max(w / im.width, h / im.height); im = im.resize((int(im.width * r + .5), int(im.height * r + .5)), Image.LANCZOS)
    x, y = (im.width - w) // 2, (im.height - h) // 2; return im.crop((x, y, x + w, y + h))
def gradient(c1, c2):
    base = Image.new('RGB', (W * S, H * S)); d = ImageDraw.Draw(base)
    for y in range(H * S): t = y / (H * S - 1); d.line([(0, y), (W * S, y)], fill=tuple(int(c1[i] + (c2[i] - c1[i]) * t) for i in range(3)))
    return base.convert('RGBA')
def bokeh(canvas):
    ov = Image.new('RGBA', canvas.size, (0, 0, 0, 0)); d = ImageDraw.Draw(ov)
    for cx, cy, r in [(40, 60, 34), (110, 250, 44), (400, 40, 30), (440, 220, 50), (300, 270, 24), (230, 24, 20)]:
        d.ellipse([(cx - r) * S, (cy - r) * S, (cx + r) * S, (cy + r) * S], fill=(255, 255, 255, 46))
    return Image.alpha_composite(canvas, ov)
def bg_image(g, f, dim=0):
    b = cover(img(g, f), W * S, H * S)
    if dim: b = Image.alpha_composite(b, Image.new('RGBA', b.size, (255, 255, 255, dim)))
    return b
def paste(canvas, im, cx, cy, size, rot=0):
    im = im.resize((int(size * S), int(size * S * im.height / im.width)), Image.LANCZOS)
    if rot: im = im.rotate(rot, expand=True, resample=Image.BICUBIC)
    canvas.alpha_composite(im, (int(cx * S - im.width / 2), int(cy * S - im.height / 2)))
def shadow(canvas, cx, cy, w, h):
    ov = Image.new('RGBA', canvas.size, (0, 0, 0, 0)); ImageDraw.Draw(ov).ellipse([(cx - w / 2) * S, (cy - h / 2) * S, (cx + w / 2) * S, (cy + h / 2) * S], fill=(0, 0, 0, 60))
    canvas.alpha_composite(ov.filter(ImageFilter.GaussianBlur(5 * S)))
def card(canvas, cx, cy, size, fill=(255, 255, 255, 255), border=None):
    ov = Image.new('RGBA', canvas.size, (0, 0, 0, 0)); d = ImageDraw.Draw(ov); r = size * .16 * S
    box = [(cx - size / 2) * S, (cy - size / 2) * S, (cx + size / 2) * S, (cy + size / 2) * S]
    sh = Image.new('RGBA', canvas.size, (0, 0, 0, 0)); ImageDraw.Draw(sh).rounded_rectangle([box[0], box[1] + 4 * S, box[2], box[3] + 4 * S], r, fill=(0, 0, 0, 70)); canvas.alpha_composite(sh.filter(ImageFilter.GaussianBlur(4 * S)))
    d.rounded_rectangle(box, r, fill=fill, outline=border, width=int(3 * S) if border else 0); canvas.alpha_composite(ov)

def NhanBietMau():
    c = bokeh(gradient(hexc('#FFF8E1'), hexc('#FFCC80'))); cols = ['#E53935', '#1E88E5', '#43A047', '#FDD835', '#FB8C00']
    for i, col in enumerate(cols):
        cx = 62 + i * 89; card(c, cx, 120 if i % 2 == 0 else 150, 74)
        d = ImageDraw.Draw(c); cy = (120 if i % 2 == 0 else 150) * S; r = 24 * S; d.ellipse([cx * S - r, cy - r, cx * S + r, cy + r], fill=hexc(col))
    return c
def BeKhoeManhRound():
    c = bg_image('BeKhoeManhRound', 'garden_bg.png')
    paste(c, img('BeKhoeManhRound', 'bi_hungry.png'), 150, 160, 190); paste(c, img('BeKhoeManhRound', 'bi_happy.png'), 330, 150, 170)
    return c
def ConNaoNangHon():
    c = bg_image('ConNaoNangHon', 'sc_3.png'); d = ImageDraw.Draw(c)
    d.polygon([(240 * S, 250 * S), (205 * S, 285 * S), (275 * S, 285 * S)], fill=(120, 85, 60))
    plank = Image.new('RGBA', (400 * S, 16 * S), (0, 0, 0, 0)); ImageDraw.Draw(plank).rounded_rectangle([0, 0, 400 * S - 1, 16 * S - 1], 8 * S, fill=(176, 125, 80)); plank = plank.rotate(9, expand=True, resample=Image.BICUBIC)
    c.alpha_composite(plank, (int(240 * S - plank.width / 2), int(222 * S - plank.height / 2)))
    paste(c, img('ConNaoNangHon', 'size_chick.png'), 398, 140, 96); paste(c, img('ConNaoNangHon', 'size_elephant.png'), 112, 186, 150); return c
def NhoChuoiHinh2():
    c = bg_image('NhoChuoiHinh2', 'sc_10.png', 40)
    for i, (fr, it) in enumerate([('sc_58.png', 'it_39.png'), ('sc_19.png', 'it_40.png'), ('sc_60.png', 'it_41.png')]):
        cx = 88 + i * 100; shadow(c, cx, 150, 80, 16); paste(c, img('NhoChuoiHinh2', fr), cx, 120, 100); paste(c, img('NhoChuoiHinh2', it), cx, 120, 62)
    paste(c, img('NhoChuoiHinh2', 'sc_29.png'), 392, 120, 100)
    for i, it in enumerate(['it_42.png', 'it_43.png', 'it_44.png', 'it_45.png']): paste(c, img('NhoChuoiHinh2', it), 90 + i * 100, 238, 62)
    return c
def HinhQuanhBe():
    c = bg_image('HinhQuanhBe', 'sc_21.png'); g = 'HinhQuanhBe'
    for i, f in enumerate(['sh_tron.png', 'sh_vuong.png', 'sh_tamgiac.png', 'sh_sao.png']):
        cx = 70 + i * 113; card(c, cx, 150, 92); paste(c, img(g, f), cx, 150, 68)
    paste(c, img(g, 'ob_ball.png'), 405, 238, 78); paste(c, img(g, 'ob_gift.png'), 70, 238, 66); return c
def LatTheNhoGiong2():
    c = bg_image('LatTheNhoGiong2', 'nen_go.png'); g = 'LatTheNhoGiong2'
    spots = [(96, 76), (216, 76), (336, 76), (156, 196), (276, 196), (396, 196)]; kinds = ['it_sun.png', None, 'it_moon.png', None, 'it_sun.png', 'it_star.png']
    frames = ['khung_xanh_duong.png', None, 'khung_xanh_duong.png', None, 'khung_xanh_duong.png', 'khung_hong.png']
    for (cx, cy), it, fr in zip(spots, kinds, frames):
        shadow(c, cx, cy + 50, 96, 14)
        if it: paste(c, img(g, fr), cx, cy, 108); paste(c, img(g, it), cx, cy, 66)
        else: paste(c, img(g, 'o_hoi.png'), cx, cy, 108)
    return c
def LatTheNhoGiong2De():   # như LatTheNhoGiong2 nhưng thẻ ngửa sẵn hết + pháo hoa
    c = bg_image('LatTheNhoGiong2', 'nen_go.png'); g = 'LatTheNhoGiong2'
    spots = [(96, 76), (216, 76), (336, 76), (156, 196), (276, 196), (396, 196)]; kinds = ['it_sun.png', 'it_moon.png', 'it_star.png', 'it_star.png', 'it_sun.png', 'it_moon.png']
    frames = ['khung_xanh_duong.png', 'khung_xanh_duong.png', 'khung_hong.png', 'khung_hong.png', 'khung_xanh_duong.png', 'khung_xanh_duong.png']
    for (cx, cy), it, fr in zip(spots, kinds, frames):
        shadow(c, cx, cy + 50, 96, 14); paste(c, img(g, fr), cx, cy, 108); paste(c, img(g, it), cx, cy, 66)
    return c

GAMES = {f.__name__: f for f in [NhanBietMau, BeKhoeManhRound, ConNaoNangHon, NhoChuoiHinh2, HinhQuanhBe, LatTheNhoGiong2, LatTheNhoGiong2De]}
# ── Game GenericGame / không có StoryData: ảnh lấy từ Resources/TestTongHop/images/GenericGames/<GameId>/ hoặc vẽ tay ──
GG = os.path.join(root, 'Assets', 'Game', 'Resources', 'TestTongHop', 'images', 'GenericGames')
def gimg(g, f): return Image.open(os.path.join(GG, g, f)).convert('RGBA')
def font(sz):
    from PIL import ImageFont
    for f in ['C:/Windows/Fonts/arialbd.ttf', '/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf']:
        try: return ImageFont.truetype(f, int(sz * S))
        except Exception: pass
    return ImageFont.load_default()
def BongBay():
    g = 'BongBay'
    c = cover(gimg(g, 'nen_bong_bay.png'), W * S, H * S)
    # bóng bay đủ 7 màu rải theo 2 hàng, mỗi bóng 1 số (đúng kiểu game: bóng đáp án 1..5)
    spots = [('bong_do', 70, 170, 118, -8, 4), ('bong_vang', 160, 120, 124, 5, 1), ('bong_xanhla', 252, 175, 120, -4, 5),
             ('bong_tim', 342, 122, 124, 6, 3), ('bong_cam', 424, 178, 116, -6, 2), ('bong_hong', 30, 92, 70, 8, 0), ('bong_xanhduong', 458, 84, 66, -8, 0)]
    for name, cx, cy, size, rot, num in spots:
        paste(c, gimg(g, name + '.png'), cx, cy, size, rot)
        if num:
            d = ImageDraw.Draw(c); f = font(size * .42); t = str(num)
            bb = d.textbbox((0, 0), t, font=f); tw, th = bb[2] - bb[0], bb[3] - bb[1]
            d.text((cx * S - tw / 2 - bb[0], (cy - size * .06) * S - th / 2 - bb[1]), t, font=f, fill=(255, 255, 255), stroke_width=int(3 * S), stroke_fill=(60, 60, 60))
    return c
def PoseTest():
    c = bokeh(gradient(hexc('#E3F2FD'), hexc('#90CAF9'))); d = ImageDraw.Draw(c)
    def person(cx, cy, k, col, pose):   # que xương: đầu, thân, tay, chân + khớp
        j = {'head': (0, -62), 'neck': (0, -44), 'hip': (0, 6), 'lsh': (-16, -40), 'rsh': (16, -40)}
        j.update(pose)
        pt = lambda n: ((cx + j[n][0] * k) * S, (cy + j[n][1] * k) * S)
        for a, b in [('neck', 'hip'), ('lsh', 'rsh'), ('lsh', 'lel'), ('lel', 'lwr'), ('rsh', 'rel'), ('rel', 'rwr'), ('hip', 'lkn'), ('lkn', 'lan'), ('hip', 'rkn'), ('rkn', 'ran')]:
            d.line([pt(a), pt(b)], fill=col, width=int(7 * k * S), joint='curve')
        hx, hy = pt('head'); r = 15 * k * S; d.ellipse([hx - r, hy - r, hx + r, hy + r], outline=col, width=int(7 * k * S))
        for n in j:
            if n != 'head':
                x, y = pt(n); rr = 6 * k * S; d.ellipse([x - rr, y - rr, x + rr, y + rr], fill=(255, 255, 255), outline=col, width=int(3 * k * S))
    person(150, 160, 1.7, hexc('#1E88E5'), {'lel': (-34, -52), 'lwr': (-44, -84), 'rel': (34, -52), 'rwr': (44, -84), 'lkn': (-12, 40), 'lan': (-14, 80), 'rkn': (12, 40), 'ran': (14, 80)})   # 2 tay giơ lên
    person(330, 160, 1.7, hexc('#E53935'), {'lel': (-36, -30), 'lwr': (-62, -34), 'rel': (36, -30), 'rwr': (62, -34), 'lkn': (-24, 36), 'lan': (-40, 80), 'rkn': (24, 36), 'ran': (40, 80)})   # dang tay + chân
    return c
GAMES.update({'BongBay': BongBay, 'PoseTest': PoseTest})

# ── 13 game nhập 2026-10-29 (Sâu nối tiếp ×3, Bóng bay trừ, Đo ước lệ, Đúng/Sai, Đường về nhà bí ngô, Cân thăng bằng, Đường đua ô tô, Gộp lại bằng máy, Lật thẻ anh em ×2, Lật thẻ cộng) ──
def sdimg(g, f): return Image.open(os.path.join(SD, g, f)).convert('RGBA')
def label(c, cx, cy, text, size, fill=(255, 255, 255), stroke=(60, 40, 30), sw=3):
    d = ImageDraw.Draw(c); f = font(size); bb = d.textbbox((0, 0), text, font=f); tw, th = bb[2] - bb[0], bb[3] - bb[1]
    d.text((cx * S - tw / 2 - bb[0], cy * S - th / 2 - bb[1]), text, font=f, fill=fill, stroke_width=int(sw * S), stroke_fill=stroke)
def sau(g, head, body, arrow, ops, nums):
    c = cover(gimg(g, 'nen_dong_co_v2.jpg'), W * S, H * S)
    paste(c, gimg(g, 'than_vang.png'), 78, 130, 92); label(c, 78, 128, nums[0], 40)
    for i in range(3):
        paste(c, gimg(g, body + '.png'), 170 + i * 92, 130, 92); label(c, 170 + i * 92, 128, nums[i + 1], 40)
        paste(c, gimg(g, arrow + '.png'), 124 + i * 92, 60, 52); label(c, 124 + i * 92, 60, ops[i], 22, stroke=(90, 20, 20))
    paste(c, gimg(g, head + '.png'), 440, 124, 86)
    return c
def SauCongNoiTiep(): return sau('SauCongNoiTiep', 'dau_do', 'than_do', 'muiten_do', ['+2', '+3', '+3'], ['1', '3', '6', '9'])
def SauTruNoiTiep(): return sau('SauTruNoiTiep', 'dau_xanh', 'than_xanh', 'muiten_xanh', ['-1', '-2', '-3'], ['10', '9', '7', '4'])
def SauCongTruNoiTiep():
    g = 'SauCongTruNoiTiep'; c = cover(gimg(g, 'nen_dong_co_v2.jpg'), W * S, H * S)
    paste(c, gimg(g, 'than_vang.png'), 78, 130, 92); label(c, 78, 128, '5', 40)
    for i, (b, a, op, n) in enumerate([('than_do', 'muiten_do', '+3', '8'), ('than_xanh', 'muiten_xanh', '-2', '6'), ('than_do', 'muiten_do', '+4', '10')]):
        paste(c, gimg(g, b + '.png'), 170 + i * 92, 130, 92); label(c, 170 + i * 92, 128, n, 40)
        paste(c, gimg(g, a + '.png'), 124 + i * 92, 60, 52); label(c, 124 + i * 92, 60, op, 22, stroke=(60, 40, 80))
    paste(c, gimg(g, 'dau_do.png'), 440, 124, 86)
    return c
def BongBayTru10():
    g = 'BongBayTru10'; c = bokeh(gradient(hexc('#BBDEFB'), hexc('#E3F2FD')))
    spots = [('bong_cam', 58, 130, 112, -6, '10'), ('bong_do', 150, 100, 116, 5, '-'), ('bong_vang', 246, 140, 114, -4, '4'),
             ('bong_tim', 338, 100, 116, 6, '='), ('bong_xanhla', 428, 140, 112, -6, '6'), ('bong_hong', 26, 40, 56, 8, ''), ('bong_xanhduong', 470, 50, 52, -8, '')]
    for name, cx, cy, size, rot, t in spots:
        paste(c, gimg(g, name + '.png'), cx, cy, size, rot)
        if t: label(c, cx, cy - size * .06, t, size * .42, stroke=(60, 60, 60))
    return c
def DoUocLe():
    g = 'DoUocLe'; c = cover(gimg(g, 'bg_0.png'), W * S, H * S)
    for i, f in enumerate(['a7_0_33.png', 'a7_1_34.png', 'a8_0_36.png', 'a8_1_37.png']):
        cx = 66 + i * 116; shadow(c, cx, 190, 80, 12); paste(c, gimg(g, f), cx, 150, 98)
    paste(c, gimg(g, 'q3_0_16.png'), 240, 56, 380); return c
def DungHaySai():
    g = 'DungHaySai'; c = cover(gimg(g, 'nen_dong_co.jpg'), W * S, H * S)
    paste(c, gimg(g, 'cu_meo_bang.png'), 240, 118, 230); label(c, 240, 150, '3 + 4 = 7', 34, fill=(60, 40, 30), stroke=(255, 255, 255), sw=2)
    paste(c, gimg(g, 'o_dung.png'), 96, 222, 120); paste(c, gimg(g, 'o_sai.png'), 384, 222, 120); return c
def Ngandai():
    g = 'Ngandai'; c = cover(gimg(g, 'nen_tim.png'), W * S, H * S)
    for i, f in enumerate(['duong_B_keo.jpg', 'duong_E_vac.jpg', 'duong_C_trai.jpg']):
        cx = 84 + i * 156; card(c, cx, 142, 140, fill=(255, 255, 255, 255)); paste(c, gimg(g, f), cx, 142, 124)
    return c
def CanThangBang():
    c = gradient(hexc('#E8F5E9'), hexc('#A5D6A7')); d = ImageDraw.Draw(c)
    d.polygon([(240 * S, 190 * S), (205 * S, 255 * S), (275 * S, 255 * S)], fill=(120, 85, 60))
    plank = Image.new('RGBA', (380 * S, 16 * S), (0, 0, 0, 0)); ImageDraw.Draw(plank).rounded_rectangle([0, 0, 380 * S - 1, 16 * S - 1], 8 * S, fill=(176, 125, 80)); plank = plank.rotate(5, expand=True, resample=Image.BICUBIC)
    c.alpha_composite(plank, (int(240 * S - plank.width / 2), int(188 * S - plank.height / 2)))
    for cx, cy, col, t in [(92, 130, '#1E88E5', '3'), (388, 100, '#E53935', '5')]:
        card(c, cx, cy, 86, border=hexc(col)); label(c, cx, cy, t, 52, fill=hexc(col), stroke=(255, 255, 255), sw=2)
    return c
def DuongDuaOTo():
    c = gradient(hexc('#B3E5FC'), hexc('#E1F5FE')); d = ImageDraw.Draw(c)
    d.rectangle([0, 170 * S, W * S, H * S], fill=hexc('#66BB6A')); d.rectangle([0, 150 * S, W * S, 232 * S], fill=hexc('#546E7A'))
    for x in range(10, 480, 60): d.rectangle([x * S, 188 * S, (x + 32) * S, 194 * S], fill=(255, 255, 255))
    paste(c, sdimg('DuongDuaOTo', 'flag.png'), 424, 110, 62); shadow(c, 150, 220, 130, 14); paste(c, sdimg('DuongDuaOTo', 'car.png'), 150, 170, 140); return c
def GopLaiBangMay():
    g = 'GopLaiBangMay'; c = bokeh(gradient(hexc('#FFF3E0'), hexc('#FFCC80')))
    for cx, f, sz in [(62, 'apple_r.png', 74), (142, 'apple_g.png', 74)]: shadow(c, cx, 168, 60, 10); paste(c, sdimg(g, f), cx, 120, sz)
    label(c, 200, 118, '+', 52, fill=(90, 60, 30), stroke=(255, 255, 255), sw=2)
    for cx, f, sz in [(262, 'car_r.png', 80), (352, 'car_b.png', 80)]: shadow(c, cx, 168, 70, 10); paste(c, sdimg(g, f), cx, 120, sz)
    label(c, 408, 118, '=', 52, fill=(90, 60, 30), stroke=(255, 255, 255), sw=2)
    paste(c, sdimg(g, 'orange.png'), 448, 120, 62); return c
def LatTheAnhEm():
    g = 'LatTheAnhEm'; c = bokeh(gradient(hexc('#E3F2FD'), hexc('#90CAF9')))
    for i, (a, b) in enumerate([(1, 3), (4, 0), (2, 2), (3, 1)]):
        cx = 66 + i * 116; cy = 112 if i % 2 == 0 else 160
        card(c, cx, cy, 98, fill=(255, 255, 255, 255), border=hexc('#42A5F5')); paste(c, sdimg(g, 'die%d.png' % a), cx - 22, cy - 12, 42); paste(c, sdimg(g, 'die%d.png' % b), cx + 22, cy + 12, 42)
    return c
def LatTheAnhEmBangNhau():
    g = 'LatTheAnhEmBangNhau'; c = bokeh(gradient(hexc('#F3E5F5'), hexc('#CE93D8')))
    for i, f in enumerate(['c_d2.png', 'c_d2_2.png', 'c_d3.png', 'c_d4.png']):
        cx = 66 + i * 116; cy = 112 if i % 2 == 0 else 160; card(c, cx, cy, 98, border=hexc('#AB47BC')); paste(c, sdimg(g, f), cx, cy, 78)
    return c
def LatTheCongPhamVi10():
    g = 'LatTheCongPhamVi10'; c = cover(sdimg(g, 'nen_3.png'), W * S, H * S)
    for i, f in enumerate(['the_cong_1_3_2_1.png', 'the_cong_7_6_5_1.png', 'the_cong_3_5_2_3.png']):
        cx = 84 + i * 156; shadow(c, cx, 190, 110, 12); paste(c, sdimg(g, f), cx, 132, 136)
    return c
GAMES.update({f.__name__: f for f in [SauCongNoiTiep, SauTruNoiTiep, SauCongTruNoiTiep, BongBayTru10, DoUocLe, DungHaySai, Ngandai, CanThangBang, DuongDuaOTo, GopLaiBangMay, LatTheAnhEm, LatTheAnhEmBangNhau, LatTheCongPhamVi10]})

def GhepBongConVat():
    g = 'GhepBongConVat'; c = cover(sdimg(g, 'nen_dong_co.png'), W * S, H * S)
    ov = Image.new('RGBA', c.size, (0, 0, 0, 0)); ImageDraw.Draw(ov).ellipse([(240 - 78) * S, (96 - 78) * S, (240 + 78) * S, (96 + 78) * S], fill=(255, 255, 255, 150)); c.alpha_composite(ov)
    paste(c, sdimg(g, 'b_voi.png'), 240, 96, 130)
    for i, f in enumerate(['a_su_tu.png', 'a_voi.png', 'a_meo.png']):
        cx = 120 + i * 120; card(c, cx, 234, 74); paste(c, sdimg(g, f), cx, 234, 56)
    return c
def BeThayTheNao():
    g = 'BeThayTheNao'; c = cover(sdimg(g, 'nen_be_thay_the_nao.png'), W * S, H * S)
    card(c, 240, 112, 150, border=(30, 30, 30, 255)); paste(c, sdimg(g, 't1.png'), 240, 112, 136)
    for i, f in enumerate(['m_vui.png', 'm_buon.png', 'm_gian.png']):
        cx = 150 + i * 90; card(c, cx, 238, 66); paste(c, sdimg(g, f), cx, 238, 50)
    return c
def ChoThuAn():
    g = 'ChoThuAn'; c = cover(sdimg(g, 'sc_2.png'), W * S, H * S)
    for cx, a, f in [(110, 'it_15.png', 'it_24.png'), (240, 'it_14.png', 'it_25.png'), (370, 'it_6.png', 'it_27.png')]:
        shadow(c, cx, 214, 90, 12); paste(c, sdimg(g, a), cx, 150, 104); card(c, cx + 30, 232, 50); paste(c, sdimg(g, f), cx + 30, 232, 38)
    return c
GAMES.update({f.__name__: f for f in [GhepBongConVat, BeThayTheNao, ChoThuAn]})

def _soSanhDien(g, text, btn):
    c = cover(gimg(g, 'nen_dong_co.jpg'), W * S, H * S)
    paste(c, gimg(g, 'cu_meo_bang.png'), 240, 118, 230); label(c, 240, 136, text, 26, fill=(60, 40, 30), stroke=(255, 255, 255), sw=2)
    for i, (f, t) in enumerate(zip(['nut_do.png', 'nut_cam.png', 'nut_tim.png'], btn)):
        cx = 120 + i * 120; paste(c, gimg(g, f), cx, 232, 84); label(c, cx, 232, t, 30)
    return c
def SoSanhDienDau(): return _soSanhDien('SoSanhDienDau', '9 − 3  ?  3 + 3', ['>', '<', '='])
def SoSanhDienDauDe(): return _soSanhDien('SoSanhDienDauDe', '9 − 1  ?  8', ['>', '<', '='])
def SoSanhDienSo(): return _soSanhDien('SoSanhDienSo', '5 +  ?  >  3 + 6', ['3', '4', '5'])
GAMES.update({f.__name__: f for f in [SoSanhDienDau, SoSanhDienDauDe, SoSanhDienSo]})

# ── 6 game GenericGame nhập 2026-11 (Thám tử săn hình, Đếm hình, Đập chuột hình mẫu, Mở cửa kim tự tháp, Tàu chở hàng, Pháo hoa hình độc lập) ──
def gbg(g, f, dim=0, y=.5):   # nền dọc 1024x1200: cắt lệch theo y (0 = sát trên, 1 = sát dưới)
    im = gimg(g, f); r = max(W * S / im.width, H * S / im.height); im = im.resize((int(im.width * r + .5), int(im.height * r + .5)), Image.LANCZOS)
    x0, y0 = (im.width - W * S) // 2, int((im.height - H * S) * y); b = im.crop((x0, y0, x0 + W * S, y0 + H * S))
    if dim: b = Image.alpha_composite(b, Image.new('RGBA', b.size, (255, 255, 255, dim)))
    return b
def ThamTuSanHinh():
    g = 'ThamTuSanHinh'; c = gbg(g, 'tranh_tg2.jpg', 0, .5)
    paste(c, gimg(g, 'the_tg_2.png'), 240, 70, 360)
    return c
def DemHinh():
    g = 'DemHinh'; c = gbg(g, 'nen.jpg', 0, .5)
    paste(c, gimg(g, 'bang_r1.png'), 240, 62, 200)
    shadow(c, 130, 250, 100, 12); paste(c, gimg(g, 'tranh_r1.png'), 130, 190, 110)
    paste(c, gimg(g, 'so_o_xanh_3.png'), 350, 195, 100)
    return c
def DapChuotHinhMau():
    g = 'DapChuotHinhMau'
    # Nền gốc có sẵn 7 lỗ chuột → không khớp chuột dán vào. Chỉ lấy phần trời + đồi + cỏ TRÊN hàng lỗ đầu (y<372), để chuột (kèm gò đất riêng) + búa là đủ.
    im = gimg(g, 'nen.jpg').crop((22, 0, 643, 372)).resize((W * S, H * S), Image.LANCZOS); c = im
    paste(c, gimg(g, 'chuot_1.png'), 150, 170, 150); paste(c, gimg(g, 'chuot_5.png'), 330, 130, 120)
    paste(c, gimg(g, 'bua.png'), 400, 190, 100, 35)
    return c
def MoCuaKimTuThap():
    g = 'MoCuaKimTuThap'; c = gbg(g, 'nen_r01.jpg', 0, .45)
    for cx, f in [(96, 'manhp_CIR.png'), (240, 'manhp_TRI_UP.png'), (384, 'manhp_SQ.png')]:
        shadow(c, cx, 262, 70, 10); paste(c, gimg(g, f), cx, 232, 70)
    return c
def TauChoHangDungToa():
    g = 'TauChoHangDungToa'; c = gbg(g, 'nen_tau.jpg', 0, .5)
    paste(c, gimg(g, 'hang_r01.png'), 240, 112, 74)
    shadow(c, 140, 262, 150, 12); paste(c, gimg(g, 'toa_hop.png'), 140, 226, 160); paste(c, gimg(g, 'toa_khoi.png'), 350, 226, 160)
    return c
def PhaoHoaHinhDocLap():
    g = 'PhaoHoaHinhDocLap'; c = gbg(g, 'nen_lp_duong.jpg', 0, .5)
    for cx, f in [(100, 'hinh_lap_phuong_duong_1.png'), (240, 'hinh_hop_nam_do_4.png'), (380, 'hinh_chu_nhat_vang_2.png')]:
        paste(c, gimg(g, f), cx, 150, 120)
    return c
GAMES.update({f.__name__: f for f in [ThamTuSanHinh, DemHinh, DapChuotHinhMau, MoCuaKimTuThap, TauChoHangDungToa, PhaoHoaHinhDocLap]})

def Tangram():   # nền gradient + 7 mảnh ghép thành hình đầu tiên (đọc từ zip trong repo)
    import zipfile, io
    zp = os.path.join(root, 'WebTools', 'GenericGameBuilder', 'zips_sau', 'Tangram.zip'); z = zipfile.ZipFile(zp)
    import json
    t = json.loads(z.read('game.json').decode('utf8'))['meta']['tangram']
    c = bokeh(gradient(hexc('#E3F2FD'), hexc('#90CAF9')))
    pcs = t['rounds'][0]['pieces']; xs = [p[0] for q in pcs for p in q['pts']]; ys = [p[1] for q in pcs for p in q['pts']]
    k = 200 / max(max(xs) - min(xs), max(ys) - min(ys)); ox = 240 - (max(xs) + min(xs)) / 2 * k; oy = 150 - (max(ys) + min(ys)) / 2 * k
    sh = Image.new('RGBA', c.size, (0, 0, 0, 0)); sd = ImageDraw.Draw(sh)
    for q in pcs: sd.polygon([((p[0] * k + ox) * S, (p[1] * k + oy + 5) * S) for p in q['pts']], fill=(0, 0, 0, 80))
    c.alpha_composite(sh.filter(ImageFilter.GaussianBlur(4 * S)))
    d = ImageDraw.Draw(c)
    for q in pcs:
        pts = [((p[0] * k + ox) * S, (p[1] * k + oy) * S) for p in q['pts']]
        d.polygon(pts, fill=hexc(q['color'])); d.line(pts + [pts[0]], fill=(255, 255, 255), width=int(3 * S), joint='curve')
    return c
GAMES['Tangram'] = Tangram
GAMES['Tangram2'] = Tangram
GAMES['Tangram3'] = Tangram

def TuyenSinhLop1():
    d_ = os.path.join(root, 'Assets', 'Game', 'Resources', 'TuyenSinh', 'images')
    load = lambda n: Image.open(os.path.join(d_, n + '.png')).convert('RGBA')
    c = cover(load('nen'), W * S, H * S)
    for cx, cy, kind in [(90, 150, 'ă'), (240, 100, 'tron_do'), (390, 150, '7')]:
        shadow(c, cx, cy + 56, 110, 24)
        paste(c, load('disc'), cx, cy, 120)
        if len(kind) == 1: ImageDraw.Draw(c).text((cx * S, cy * S), kind, font=font(70), fill=(30, 40, 60), anchor='mm')
        else: paste(c, load(kind), cx, cy, 78)
    ImageDraw.Draw(c).text((240 * S, 245 * S), 'Vào lớp 1', font=font(38), fill=(255, 255, 255), anchor='mm', stroke_width=3 * S, stroke_fill=(30, 90, 30))
    return c
GAMES['TuyenSinhLop1'] = TuyenSinhLop1

if __name__ == '__main__':
    for gid in (sys.argv[1:] or GAMES):
        im = GAMES[gid]().convert('RGB').resize((W, H), Image.LANCZOS)
        im.save(os.path.join(OUT, gid + '.jpg'), quality=88); print('ok', gid)
