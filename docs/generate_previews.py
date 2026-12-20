#!/usr/bin/env python3
"""Previews 1280x720 do 208 Launcher v0.5 (cockpit claro/escuro)."""
import math, os
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
W, H = 1280, 720
FONTS = os.path.join(ROOT, "app/src/main/assets/fonts")

def FD(size): return ImageFont.truetype(os.path.join(FONTS, "afacad_flux_700.ttf"), size)
def FB(size, bold=False):
    return ImageFont.truetype(os.path.join(FONTS,
        "radio_canada_big_600.ttf" if bold else "radio_canada_big_400.ttf"), size)

def palette(dark):
    if dark:
        return dict(bg=(3,20,39), surface=(11,28,48), low=(16,32,52), variant=(27,43,63),
                    text=(211,228,254), muted=(204,195,215), outline=(74,68,85),
                    primary=(211,187,255), secondary=(210,187,255), success=(74,222,128))
    return dict(bg=(248,249,255), surface=(255,255,255), low=(239,244,255), variant=(233,223,244),
                text=(11,28,48), muted=(74,68,85), outline=(204,195,215),
                primary=(83,0,183), secondary=(113,42,226), success=(21,128,61))

def card(dr, P, x, y, w, h, r=24, fill=None):
    dr.rounded_rectangle([x, y, x+w, y+h], r, fill=fill or P["surface"], outline=P["outline"], width=1)

def home(dark=False):
    P = palette(dark)
    im = Image.new("RGB", (W, H), P["bg"])
    dr = ImageDraw.Draw(im, "RGBA")
    # topo
    dr.text((24, 14), "11:26", font=FD(34), fill=P["text"])
    dr.text((150, 22), "☁ 27 °C", font=FB(19, True), fill=P["primary"])
    dr.text((268, 23), "Dom, 20 dez", font=FB(17), fill=P["muted"])
    brand = "P E U G E O T   2 0 8"
    dr.text(((W - dr.textlength(brand, font=FD(24))) / 2, 18), brand, font=FD(24), fill=P["primary"])
    ind = "● OBD2    ⛽ 62%"
    dr.text((1112 - dr.textlength(ind, font=FB(17, True)), 22), ind, font=FB(17, True), fill=P["muted"])
    card(dr, P, 1128, 10, 128, 46, 23)
    dr.text((1152, 21), "☾  Escuro" if dark else "☀  Claro", font=FB(18, True), fill=P["text"])
    dr.line([(0, 64), (W, 64)], fill=P["outline"])
    # esquerda
    card(dr, P, 18, 80, 302, 366)
    dr.text((38, 98), "⌖  COMPUTADOR OBD2", font=FB(15, True), fill=P["primary"])
    dr.text((272, 98), "Ativo", font=FB(15, True), fill=P["success"])
    dr.line([(38, 130), (300, 130)], fill=P["outline"])
    dr.text((38, 144), "Consumo médio", font=FB(17), fill=P["muted"])
    dr.text((38, 168), "8,7", font=FD(56), fill=P["text"])
    dr.text((118, 196), "km/L", font=FB(20, True), fill=P["primary"])
    pts = []
    for i in range(50):
        v = 8.5 + 2.2 * math.sin(i / 8.0) + 0.8 * math.sin(i / 3.0)
        pts.append((38 + 262 * i / 49, 352 - v / 14 * 104))
    dr.polygon(pts + [(300, 356), (38, 356)], fill=P["secondary"] + (42,))
    dr.line(pts, fill=P["secondary"], width=3)
    dr.ellipse([pts[-1][0]-6, pts[-1][1]-6, pts[-1][0]+6, pts[-1][1]+6], fill=P["secondary"])
    dr.line([(38, 376), (300, 376)], fill=P["outline"])
    dr.text((38, 392), "Instantâneo:  ", font=FB(17), fill=P["muted"])
    dr.text((152, 392), "9,4 km/L", font=FB(18, True), fill=P["text"])
    dr.text((292, 390), "›", font=FB(22), fill=P["muted"])
    # direita
    card(dr, P, 960, 80, 302, 366)
    dr.text((978, 98), "STATUS DO VEÍCULO", font=FB(15, True), fill=P["primary"])
    dr.line([(978, 130), (1244, 130)], fill=P["outline"])
    rows = [("⛽", "TANQUE", "62 %", .62), ("▭", "BATERIA", "14,1 V", .78),
            ("🌡", "MOTOR", "91 °C", .70), ("▦", "TEMP. ÓLEO", "98 °C", .65)]
    y = 144
    for icon, label, value, frac in rows:
        card(dr, P, 978, y, 266, 66, 16, P["low"])
        dr.rounded_rectangle([990, y+12, 1032, y+54], 12, fill=P["variant"])
        dr.text((1000, y+20), icon, font=FB(19, True), fill=P["primary"])
        dr.text((1044, y+10), label, font=FB(13, True), fill=P["muted"])
        dr.text((1230 - dr.textlength(value, font=FD(22)), y+6), value, font=FD(22), fill=P["text"])
        dr.rounded_rectangle([1044, y+44, 1230, y+50], 3, fill=P["variant"])
        dr.rounded_rectangle([1044, y+44, 1044 + 186 * frac, y+50], 3, fill=P["primary"])
        y += 75
    # conta-giros
    cx, cy, r = 640, 310, 212
    box = [cx-r, cy-r, cx+r, cy+r]
    dr.arc(box, 165, 375, fill=P["outline"] + (140,), width=17)
    dr.arc(box, 165 + 210*6/8, 375, fill=P["secondary"] + (56,), width=17)
    dr.arc(box, 165, 165 + 210*2.1/8, fill=P["secondary"], width=17)
    for i in range(9):
        a = math.radians(165 + 210 * i / 8)
        nx, ny = cx + math.cos(a) * (r-40), cy + math.sin(a) * (r-40)
        dr.text((nx-7, ny-13), str(i), font=FD(24), fill=P["text"])
    dr.text((cx - dr.textlength("1/MIN x 1000", font=FB(15))/2, cy-112), "1/MIN x 1000", font=FB(15), fill=P["muted"])
    dr.text((cx - dr.textlength("62", font=FD(84))/2, cy-92), "62", font=FD(84), fill=P["text"])
    dr.text((cx - 24, cy-2), "km/h", font=FB(20), fill=P["muted"])
    badge = "EC5 · ETANOL"
    bw = dr.textlength(badge, font=FB(16, True)) + 30
    dr.rounded_rectangle([cx-bw/2, cy+18, cx+bw/2, cy+48], 15, fill=P["variant"])
    dr.text((cx - dr.textlength(badge, font=FB(16, True))/2, cy+24), badge, font=FB(16, True), fill=P["primary"])
    dr.text((cx-52, cy+56), "● OBD2 ATIVO", font=FB(14, True), fill=P["muted"])
    # anel + carro
    dr.ellipse([348, 438, 932, 548], outline=P["secondary"] + (80,), width=2)
    dr.ellipse([392, 452, 888, 534], outline=P["secondary"] + (120,), width=2)
    car = Image.open(os.path.join(ROOT, "docs/modelo-prata.png")).convert("RGBA")
    car.thumbnail((448, 224), Image.LANCZOS)
    im.paste(car, (640 - car.width//2, 550 - car.height), car)
    dr = ImageDraw.Draw(im, "RGBA")
    # faixa
    for x, glyph, val, label in [(338, "⇄", "23,4 km", "VIAGEM"), (790, "▣", "R$ 0,49", "CUSTO/KM")]:
        card(dr, P, x, 548, 152, 66, 16)
        dr.text((x+14, 566), glyph, font=FB(22, True), fill=P["primary"])
        dr.text((x+48, 556), val, font=FD(23), fill=P["text"])
        dr.text((x+48, 586), label, font=FB(11, True), fill=P["muted"])
    card(dr, P, 498, 548, 284, 66, 16)
    dr.rounded_rectangle([510, 558, 556, 604], 12, fill=(30,185,84))
    dr.text((524, 566), "♫", font=FB(26, True), fill="white")
    dr.text((566, 556), "Midnight City", font=FB(19, True), fill=P["text"])
    dr.text((566, 582), "M83 · Spotify", font=FB(14), fill=P["muted"])
    dr.text((676, 570), "|◀  ▶❚❚  ▶|", font=FB(17, True), fill=P["text"])
    # dock
    dr.rectangle([0, 660, W, H], fill=P["surface"])
    dr.line([(0, 660), (520, 660)], fill=P["outline"])
    dr.line([(760, 660), (W, 660)], fill=P["outline"])
    dr.arc([520, 616, 760, 704], 0, 180, fill=P["outline"], width=1)
    items = [("◉","Maps",(52,168,83)), ("☺","Waze",(51,204,255)), ("♫","Spotify",(30,185,84)),
             ("▣","CarPlay",(0,122,255)), ("FM","Rádio",(255,149,0)), ("OBD","OBD2",P["secondary"]),
             ("▦","Apps",(90,100,120)), ("⚙","Config",(120,130,145))]
    xs = [216, 326, 436, 536, 692, 792, 902, 1002]
    for (glyph, label, color), x in zip(items, xs):
        dr.rounded_rectangle([x, 674, x+30, 704], 9, fill=color)
        f = FB(11, True) if len(glyph) > 1 else FB(17, True)
        dr.text((x + 15 - dr.textlength(glyph, font=f)/2, 679), glyph, font=f, fill="white")
        dr.text((x+37, 679), label, font=FB(17, True), fill=P["text"])
    dr.ellipse([607, 618, 673, 684], fill=P["secondary"])
    dr.text((628, 632), "⌂", font=FB(36, True), fill="white")
    # pods
    for cxp in (138, 1142):
        dr.ellipse([cxp-92, 458, cxp+92, 642], fill=P["surface"], outline=P["outline"])
        dr.ellipse([cxp-79, 471, cxp+79, 629], outline=P["outline"])
    dr.text((138 - dr.textlength("CARGA MOTOR", font=FB(14, True))/2, 502), "CARGA MOTOR", font=FB(14, True), fill=P["primary"])
    dr.text((138 - dr.textlength("38%", font=FD(42))/2, 524), "38%", font=FD(42), fill=P["text"])
    dr.text((138 - dr.textlength("2.100 rpm", font=FB(15))/2, 576), "2.100 rpm", font=FB(15), fill=P["muted"])
    a = math.radians(150 + 38 * 2.4)
    dr.ellipse([138 + math.cos(a)*57-7, 550 + math.sin(a)*57-7,
                138 + math.cos(a)*57+7, 550 + math.sin(a)*57+7], fill=P["secondary"])
    dr.text((1142 - dr.textlength("COMBUSTÍVEL", font=FB(14, True))/2, 494), "COMBUSTÍVEL", font=FB(14, True), fill=P["primary"])
    dr.rounded_rectangle([1082, 520, 1202, 552], 16, fill=P["primary"])
    dr.text((1142 - dr.textlength("ETANOL", font=FB(16, True))/2, 527), "ETANOL", font=FB(16, True), fill="white")
    dr.text((1142 - dr.textlength("GASOLINA", font=FB(16, True))/2, 564), "GASOLINA", font=FB(16, True), fill=P["muted"])
    dr.text((1142 - dr.textlength("Calib. 100%", font=FB(14))/2, 598), "Calib. 100%", font=FB(14), fill=P["muted"])
    return im

def simple_screen(title, rows):
    P = palette(False)
    im = Image.new("RGB", (W, H), P["bg"])
    dr = ImageDraw.Draw(im, "RGBA")
    card(dr, P, 30, 20, 130, 46, 14)
    dr.text((52, 32), "‹  Voltar", font=FB(18, True), fill=P["text"])
    dr.text((190, 24), title, font=FD(32), fill=P["text"])
    y = 96
    for label, value in rows:
        card(dr, P, 30, y, 1220, 56, 14)
        dr.text((50, y+15), label, font=FB(20), fill=P["text"])
        dr.text((1210 - dr.textlength(value, font=FB(18, True)), y+17), value, font=FB(18, True), fill=P["muted"])
        y += 66
    return im

def obd():
    P = palette(False)
    im = Image.new("RGB", (W, H), P["bg"])
    dr = ImageDraw.Draw(im, "RGBA")
    card(dr, P, 30, 20, 130, 46, 14)
    dr.text((52, 32), "‹  Voltar", font=FB(18, True), fill=P["text"])
    dr.text((190, 20), "COMPUTADOR DE BORDO · OBD2", font=FB(14, True), fill=P["primary"])
    dr.text((190, 40), "Consumo e motor", font=FD(32), fill=P["text"])
    dr.text((1130, 34), "● Conectado", font=FB(17, True), fill=P["success"])
    x = 30
    for label in ["Conectar OBD2", "Modo demo", "Desconectar", "Combustível: Etanol", "Zerar viagem", "Ler falhas"]:
        w = dr.textlength(label, font=FB(17, True)) + 36
        card(dr, P, x, 92, w, 46, 14)
        dr.text((x+18, 103), label, font=FB(17, True), fill=P["text"])
        x += w + 10
    for (x, w, title, big, unit) in [(30, 470, "CONSUMO INSTANTÂNEO", "9,4", "km/L"),
                                     (514, 360, "VIAGEM ATUAL", "8,7", "km/L média"),
                                     (888, 362, "MOTOR · EC5 1.6 16V", "", "")]:
        card(dr, P, x, 152, w, 470)
        dr.text((x+20, 168), title, font=FB(14, True), fill=P["primary"])
        if big:
            dr.text((x+20, 192), big, font=FD(72), fill=P["text"])
            dr.text((x+26+dr.textlength(big, font=FD(72)), 232), unit, font=FB(21, True), fill=P["primary"])
    pts = [(50 + 430*i/59, 410 - (9 + 4.5*math.sin(i/7) + 1.8*math.sin(i/2.3))/20*112) for i in range(60)]
    dr.line(pts, fill=P["secondary"], width=3)
    rows = [("Distância","23,4 km"),("Combustível","2,69 L"),("Tempo","0h 38min"),
            ("Vel. média","37 km/h"),("Custo/km*","R$ 0,49")]
    y = 300
    for k, v in rows:
        dr.text((534, y), k, font=FB(19), fill=P["text"])
        dr.text((854 - dr.textlength(v, font=FB(19, True)), y), v, font=FB(19, True), fill=P["text"])
        y += 42
    rows = [("Rotação","2.100 rpm"),("Temperatura","91 °C"),("Admissão","34 °C"),("Carga","38 %"),
            ("MAP","63 kPa"),("Óleo","98 °C"),("Ambiente","27 °C"),("Avanço","18 °"),
            ("Trim curto/longo","2/-1 %"),("Bateria","14,1 V"),("Tanque","62 %")]
    y = 204
    for k, v in rows:
        dr.text((908, y), k, font=FB(18), fill=P["text"])
        dr.text((1230 - dr.textlength(v, font=FB(18, True)), y), v, font=FB(18, True), fill=P["text"])
        y += 36
    dr.text((30, 648), "Velocidade 62 km/h   ·   Vazão 6,6 L/h   ·   Etanol", font=FB(18, True), fill=P["text"])
    return im

def apps():
    P = palette(False)
    im = Image.new("RGB", (W, H), P["bg"])
    dr = ImageDraw.Draw(im, "RGBA")
    card(dr, P, 34, 24, 130, 46, 14)
    dr.text((56, 36), "‹  Voltar", font=FB(18, True), fill=P["text"])
    dr.text((190, 28), "Aplicativos", font=FD(34), fill=P["text"])
    data = [("Maps","◉",(52,168,83)),("Waze","☺",(51,204,255)),("Spotify","♫",(30,185,84)),
            ("Zlink","▣",(0,122,255)),("Rádio FM","FM",(255,149,0)),("Bluetooth","B",(10,132,255)),
            ("YouTube","▶",(255,0,51)),("Chrome","◎",(66,133,244)),("Play Store","▷",(0,200,160)),
            ("Arquivos","▤",(251,188,4)),("Config.","⚙",(120,130,145)),("Torque","◐",(90,90,200)),
            ("Car Scanner","◑",(200,120,40)),("Netflix","N",(229,9,20)),("Deezer","♬",(160,80,220)),
            ("208 Launcher","208",P["secondary"]),("Câmera","◉",(100,180,220)),("Galeria","▦",(240,160,60))]
    for i, (label, glyph, color) in enumerate(data):
        cx, cy = 130 + (i % 6) * 205, 150 + (i // 6) * 185
        dr.rounded_rectangle([cx-88, cy-72, cx+88, cy+76], 20, fill=P["surface"], outline=P["outline"])
        dr.rounded_rectangle([cx-34, cy-34, cx+34, cy+34], 18, fill=color)
        f = FB(20, True) if len(glyph) > 1 else FB(34, True)
        dr.text((cx - dr.textlength(glyph, font=f)/2, cy-18), glyph, font=f, fill="white")
        dr.text((cx - dr.textlength(label, font=FB(16))/2, cy+48), label, font=FB(16), fill=P["text"])
    return im

if __name__ == "__main__":
    screens = {
        "preview-home.png": home(False),
        "preview-home-escuro.png": home(True),
        "preview-obd.png": obd(),
        "preview-configuracoes.png": simple_screen("Configurações", [
            ("Nome do carro", "PEUGEOT 208 GRIFFE"), ("Motor", "EC5 1.6 16V"),
            ("Foto do carro", "Padrão (208 prata)"), ("Cor de destaque", "Roxo"),
            ("Combustível", "Etanol"), ("Cidade do clima", "Valinhos"),
            ("Tema / brilho", "☀ Claro"), ("Brilho diurno", "100%"), ("Brilho noturno", "18%")]),
        "preview-apps.png": apps(),
    }
    for name, im in screens.items():
        im.save(os.path.join(ROOT, "docs", name))
        print(name, im.size)
    sheet = Image.new("RGB", (W, H), (240, 242, 250))
    for i, name in enumerate(["preview-home.png", "preview-home-escuro.png",
                              "preview-obd.png", "preview-configuracoes.png"]):
        thumb = screens[name].resize((620, 349), Image.LANCZOS)
        sheet.paste(thumb, (13 + (i % 2) * 634, 13 + (i // 2) * 360))
    sheet.save(os.path.join(ROOT, "docs", "preview-telas.png"))
    print("preview-telas.png", sheet.size)
