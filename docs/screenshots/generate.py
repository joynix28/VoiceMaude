#!/usr/bin/env python3
"""Génère les 4 aperçus d'interface VoiceMaude (SVG fidèles au code Compose).
Libellés lus dans strings.xml / écrans Compose ; valeurs = défauts de VoiceSettings.
Ne prétend pas être des captures : chaque visuel porte le surtitre exigé.
"""
import html
import os

OUT = os.path.expanduser("~/workspace/voicemaude/voicemaude/docs/screenshots")
W = 390
PAD = 20
CW = W - 2 * PAD  # 350

BG = "#0B0F14"; TXT = "#E6EEEA"; MUT = "#BEC9C5"; DIM = "#8A9490"
CONT = "#171E28"; CONTH = "#212A35"
PRIM = "#5EEAD4"; PRIM_ON = "#003734"; TEAL = "#00D4B3"
SEC_CONT = "#334C49"; SEC_ON = "#CCE8E2"
TERT = "#C9BFFF"; TERT_CONT = "#433390"
OUTL = "#88938F"; OUTL_VAR = "#3F4947"
ERR_CONT = "#93000A"; ERR_ON = "#FFDAD6"
PRIM_CONT = "#00504A"; PRIM_CONT_ON = "#9FF5E6"
VIOLET = "#7C5CFF"
BANNER_BG = "#1E2A35"
DIS_TRACK = "#4A5A55"

BANNER_TXT = "Aperçu d'interface — pas une capture de l'app installée"


def esc(s):
    return html.escape(str(s), quote=False)


def wrap(text, size, max_w, bold=False):
    """Découpe en lignes (estimation largeur moyenne 0.52*size, 0.55 en gras)."""
    cw = size * (0.55 if bold else 0.52)
    lines = []
    for para in str(text).split("\n"):
        words = para.split(" ")
        cur = ""
        for wd in words:
            trial = (cur + " " + wd).strip()
            if len(trial) * cw <= max_w or not cur:
                cur = trial
            else:
                lines.append(cur)
                cur = wd
        if cur or not lines:
            lines.append(cur)
    return lines


class Canvas:
    def __init__(self, title):
        self.e = []
        self.y = 0
        self.title = title

    def rect(self, x, y, w, h, fill, rx=0, stroke=None, sw=1, opacity=None):
        o = f' opacity="{opacity}"' if opacity else ""
        s = f' stroke="{stroke}" stroke-width="{sw}"' if stroke else ""
        self.e.append(
            f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{rx}" fill="{fill}"{s}{o}/>')
        return y + h

    def text(self, x, y, s, size, color, weight="normal", anchor="start", ls=None):
        w = f' font-weight="{weight}"' if weight != "normal" else ""
        a = f' text-anchor="{anchor}"' if anchor != "start" else ""
        l = f' letter-spacing="{ls}"' if ls else ""
        self.e.append(
            f'<text x="{x}" y="{y}" font-size="{size}" fill="{color}"{w}{a}{l}>{esc(s)}</text>')

    def para(self, x, y, s, size, color, max_w, lh=None, weight="normal"):
        lh = lh or round(size * 1.45)
        lines = wrap(s, size, max_w, bold=(weight == "bold"))
        for ln in lines:
            self.text(x, y, ln, size, color, weight)
            y += lh
        return y

    def gap(self, h):
        self.y += h

    # --- composants ---
    def banner(self):
        self.rect(0, 0, W, 36, BANNER_BG)
        self.rect(0, 0, 4, 36, TEAL)
        self.text(W / 2, 23, BANNER_TXT, 12, PRIM, anchor="middle")
        self.y = 36 + 16

    def screen_title(self, title, subtitle=None):
        self.text(PAD, self.y + 26, title, 26, TXT, "bold")
        self.y += 26
        if subtitle:
            self.y += 8
            self.text(PAD, self.y + 13, subtitle, 13, MUT)
            self.y += 13
        self.y += 16

    def section(self, title):
        self.y += 24
        self.text(PAD, self.y + 13, title, 13, PRIM, "bold")
        self.y += 13 + 8

    def badge(self, x, y, mode):
        labels = {"live": ("En direct", PRIM_CONT, PRIM_CONT_ON),
                  "next": ("Au prochain démarrage", SEC_CONT, SEC_ON),
                  "unsup": ("Non supporté", ERR_CONT, ERR_ON)}
        label, bg, fg = labels[mode]
        bw = len(label) * 6.4 + 16
        self.rect(x, y, bw, 20, bg, rx=4)
        self.text(x + bw / 2, y + 14, label, 11, fg, anchor="middle")
        return bw

    def badge_w(self, mode):
        labels = {"live": "En direct", "next": "Au prochain démarrage", "unsup": "Non supporté"}
        return len(labels[mode]) * 6.4 + 16

    def slider(self, label, value, frac, mode, icon=None, desc=None, disabled=False):
        x = PAD
        y = self.y
        lc = DIM if disabled else TXT
        vc = DIM if disabled else TXT
        bw = self.badge_w(mode)
        vw = len(value) * 8.0 + 4
        val_end = W - PAD - bw - 8
        tx = x + 28 if icon else x
        avail = val_end - vw - tx
        # Le libellé a weight(1f) dans Compose : il se replie sur plusieurs
        # lignes dans la largeur restante (police DejaVu plus large que Roboto,
        # un libellé limite peut prendre une ligne de plus que dans l'app).
        lines = wrap(label, 14, avail)[:3]
        lh = 18
        block_h = max(20, len(lines) * lh)
        mid = y + block_h / 2
        if icon:
            self.e.append(icon(x, mid - 10, 20, DIM if disabled else MUT))
        ly = y + block_h / 2 - (len(lines) - 1) * lh / 2 + 5
        for ln in lines:
            self.text(tx, ly, ln, 14, lc)
            ly += lh
        self.text(val_end, mid + 5, value, 14, vc, "bold", anchor="end")
        self.badge(W - PAD - bw, mid - 10, mode)
        # piste
        ty = y + block_h + 8
        self.rect(x, ty, CW, 4, OUTL_VAR, rx=2)
        if frac > 0:
            self.rect(x, ty, CW * frac, 4, DIS_TRACK if disabled else PRIM, rx=2)
        cx = x + CW * frac
        self.e.append(f'<circle cx="{cx:.0f}" cy="{ty + 2}" r="9" fill="{DIS_TRACK if disabled else PRIM}"/>')
        self.y = ty + 18
        if desc:
            self.y = self.para(x, self.y + 13, desc, 12, MUT, CW, lh=17)
            self.y += 4

    def switch(self, x, y, on):
        if on:
            self.rect(x, y, 48, 28, PRIM, rx=14)
            self.e.append(f'<circle cx="{x + 34}" cy="{y + 14}" r="9" fill="{PRIM_ON}"/>')
        else:
            self.rect(x, y, 48, 28, "#3F4947", rx=14, stroke=OUTL, sw=1)
            self.e.append(f'<circle cx="{x + 14}" cy="{y + 14}" r="9" fill="{MUT}"/>')

    def button(self, label, kind="filled"):
        y = self.y
        if kind == "filled":
            self.rect(PAD, y, CW, 48, PRIM, rx=24)
            self.text(W / 2, y + 30, label, 15, PRIM_ON, "bold", anchor="middle")
        elif kind == "tonal":
            self.rect(PAD, y, CW, 48, SEC_CONT, rx=24)
            self.text(W / 2, y + 30, label, 15, SEC_ON, anchor="middle")
        else:  # outlined
            self.rect(PAD, y, CW, 48, BG, rx=24, stroke=OUTL, sw=1)
            self.text(W / 2, y + 30, label, 15, PRIM, anchor="middle")
        self.y = y + 48

    def field(self, value):
        y = self.y
        self.rect(PAD, y, CW, 56, CONT, rx=8)
        self.text(PAD + 16, y + 35, value, 16, TXT)
        # chevron bas
        self.e.append(
            f'<path d="M {W - PAD - 28} {y + 24} l 6 6 l 6 -6" fill="none" stroke="{MUT}" stroke-width="2" stroke-linecap="round"/>')
        self.y = y + 56

    def navbar(self, active):
        y = self.y + 16
        self.rect(0, y, W, 1, OUTL_VAR)
        items = [("Accueil", "home"), ("Voix", "eq"), ("Réglages", "gear"), ("Guide", "book")]
        iw = W / 4
        for i, (label, kind) in enumerate(items):
            cx = iw * i + iw / 2
            iy = y + 12
            if label == active:
                self.rect(cx - 32, iy - 2, 64, 32, SEC_CONT, rx=16)
                col = PRIM
            else:
                col = MUT
            self.e.append(icon(kind, cx - 12, iy, 24, col))
            self.text(cx, iy + 48, label, 12, col, anchor="middle")
        self.y = y + 64

    def finish(self):
        h = self.y + 8
        body = "\n".join(self.e)
        return (f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{h}" '
                f'viewBox="0 0 {W} {h}" font-family="DejaVu Sans, system-ui, sans-serif">\n'
                f'<title>{esc(self.title)}</title>\n'
                f'<rect width="{W}" height="{h}" fill="{BG}"/>\n{body}\n</svg>\n')


# --- icônes (tracés 24x24, style ligne Material Outlined) ---
def _g(x, y, s, inner):
    return (f'<g transform="translate({x},{y}) scale({s / 24})" fill="none" '
            f'stroke="currentColor" stroke-width="1.8" stroke-linecap="round" '
            f'stroke-linejoin="round">{inner}</g>')


def icon(kind, x, y, s, color):
    paths = {
        "home": '<path d="M3 11 L12 3 L21 11 V21 H14 V15 H10 V21 H3 Z"/>',
        "eq": '<line x1="5" y1="18" x2="5" y2="10"/><line x1="12" y1="18" x2="12" y2="4"/>'
              '<line x1="19" y1="18" x2="19" y2="13"/>',
        "gear": '<circle cx="12" cy="12" r="3.2"/>'
                '<path d="M12 2.8v3M12 18.2v3M2.8 12h3M18.2 12h3M5.5 5.5l2.1 2.1M16.4 16.4l2.1 2.1'
                'M18.5 5.5l-2.1 2.1M7.6 16.4l-2.1 2.1"/>',
        "book": '<path d="M4 4h13a3 3 0 0 1 3 3v13H7a3 3 0 0 1-3-3Z"/><path d="M4 17a3 3 0 0 1 3-3h13"/>',
        "mic": '<rect x="9" y="2.5" width="6" height="12" rx="3"/>'
               '<path d="M5.5 11a6.5 6.5 0 0 0 13 0M12 17.5V21M8.5 21h7"/>',
        "speaker_off": '<path d="M4 9.5v5h3.5L12 19V5L7.5 9.5Z" fill="currentColor" stroke="none"/>'
                       '<line x1="15.5" y1="9" x2="21" y2="15"/><line x1="21" y1="9" x2="15.5" y2="15"/>',
        "speaker": '<path d="M4 9.5v5h3.5L12 19V5L7.5 9.5Z" fill="currentColor" stroke="none"/>'
                   '<path d="M15.5 9a4.5 4.5 0 0 1 0 6M18 6.5a8 8 0 0 1 0 11"/>',
        "upload": '<path d="M12 16V4M7 8.5L12 3.5L17 8.5"/><path d="M4 15v4a1.5 1.5 0 0 0 1.5 1.5h13A1.5 1.5 0 0 0 20 19v-4"/>',
        "audiofile": '<path d="M6 2.5h8L19 7.5V21.5H6Z"/><path d="M13.5 2.5v5.5H19"/>'
                     '<line x1="9" y1="13" x2="16" y2="13"/><line x1="9" y1="16.5" x2="16" y2="16.5"/>',
        "check": '<circle cx="12" cy="12" r="9"/><polyline points="8 12.2 11 15.2 16.2 9.5"/>',
        "shield": '<path d="M12 2.5l7.5 2.8v5.2c0 5-3.2 8.7-7.5 10-4.3-1.3-7.5-5-7.5-10V5.3Z"/>',
        "lock": '<rect x="5" y="10.5" width="14" height="10" rx="2"/><path d="M8 10.5V7.5a4 4 0 0 1 7.8-1.2"/>',
        "battery": '<rect x="2.5" y="8" width="17" height="8" rx="2"/><line x1="22" y1="11" x2="22" y2="13"/>'
                   '<line x1="5.5" y1="11" x2="5.5" y2="13"/><line x1="9" y1="11" x2="9" y2="13"/>'
                   '<line x1="12.5" y1="11" x2="12.5" y2="13"/><line x1="16" y1="11" x2="16" y2="13"/>',
        "layers": '<path d="M12 3l9 5-9 5-9-5Z"/><path d="M3.5 13.5L12 18l8.5-4.5"/>',
        "tune": '<line x1="4" y1="7" x2="20" y2="7"/><circle cx="9" cy="7" r="2.2" fill="' + BG + '"/>'
                '<line x1="4" y1="12" x2="20" y2="12"/><circle cx="15" cy="12" r="2.2" fill="' + BG + '"/>'
                '<line x1="4" y1="17" x2="20" y2="17"/><circle cx="7" cy="17" r="2.2" fill="' + BG + '"/>',
        "speed": '<path d="M4 14a8 8 0 1 1 16 0"/><path d="M12 14l4.5-4.5"/><circle cx="12" cy="14" r="1.6" fill="currentColor" stroke="none"/>',
    }
    return (f'<g color="{color}">' + _g(x, y, s, paths[kind]) + '</g>')


# =====================================================================
# ÉCRAN ACCUEIL
# =====================================================================
def home():
    c = Canvas("VoiceMaude — Accueil (aperçu d'interface)")
    c.banner()
    c.screen_title("VoiceMaude", "MICROPHONE VIRTUEL / ANDROID")
    # Carte héros
    y0 = c.y
    hx, hw = PAD, CW
    # hauteur estimée : pitch 30 + mic 48+8 + titre 26 + état 20 + waveform 76+4+2*17 + paddings
    hh = 18 + 30 + 12 + 48 + 8 + 26 + 6 + 20 + 12 + 76 + 4 + 34 + 18
    c.rect(hx, y0, hw, hh, CONTH, rx=24)
    y = y0 + 18
    # pitch stepper + monitoring
    c.text(hx + 18, y + 22, "−", 24, TXT)
    c.text(hx + 44, y + 19, "0 st", 14, TXT, "bold")
    c.text(hx + 82, y + 22, "+", 24, TXT)
    c.e.append(icon("speaker_off", hx + hw - 18 - 24, y, 24, MUT))
    y += 30 + 12
    # micro
    c.e.append(icon("mic", hx + hw / 2 - 24, y, 48, TEAL))
    y += 48 + 8
    c.text(W / 2, y + 20, "Microphone virtuel", 20, TXT, "bold", anchor="middle")
    y += 26 + 6
    c.text(W / 2, y + 14, "Arrêté", 14, PRIM, anchor="middle")
    y += 20 + 12
    # waveform : deux traces plates (aucun signal à l'arrêt)
    wy = y
    c.rect(hx + 18, wy, hw - 36, 76, BG, rx=18, opacity=0.45)
    c.e.append(f'<line x1="{hx + 30}" y1="{wy + 24}" x2="{hx + hw - 30}" y2="{wy + 24}" stroke="{TEAL}" stroke-width="2" stroke-linecap="round"/>')
    c.e.append(f'<line x1="{hx + 30}" y1="{wy + 52}" x2="{hx + hw - 30}" y2="{wy + 52}" stroke="{VIOLET}" stroke-width="2" stroke-linecap="round"/>')
    y = wy + 76 + 4
    c.e.append(f'<line x1="{hx + 18}" y1="{y + 9}" x2="{hx + 30}" y2="{y + 9}" stroke="{TEAL}" stroke-width="2"/>')
    c.text(hx + 34, y + 13, "Entrée (micro)", 12, MUT)
    y += 17
    c.e.append(f'<line x1="{hx + 18}" y1="{y + 9}" x2="{hx + 30}" y2="{y + 9}" stroke="{VIOLET}" stroke-width="2"/>')
    c.text(hx + 34, y + 13, "Sortie (voix convertie)", 12, MUT)
    y += 17
    c.y = y0 + hh + 0

    c.section("Voix actuelle")
    y = c.y
    c.rect(PAD, y, CW, 72, CONT, rx=16)
    c.e.append(icon("eq", PAD + 16, y + 24, 24, PRIM))
    c.text(PAD + 52, y + 42, "Skye", 16, TXT, "bold")
    bw = len("Changer de voix") * 7.4 + 24
    c.rect(W - PAD - bw - 16, y + 16, bw, 40, CONT, rx=20, stroke=OUTL, sw=1)
    c.text(W - PAD - 16 - bw / 2, y + 41, "Changer de voix", 14, PRIM, anchor="middle")
    c.y = y + 72

    c.section("Contrôles")
    c.slider("Volume d'entrée", "100 %", 0.50, "live")
    c.gap(8)
    c.slider("Volume de sortie", "80 %", 0.40, "live")

    c.section("Réduction du bruit")
    y = c.y
    nw = (CW - 10) // 2
    for i, (title, on, val) in enumerate([("Entrée", False, "100 %"), ("Sortie", True, "70 %")]):
        x = PAD + i * (nw + 10)
        ch = 126
        c.rect(x, y, nw, ch, CONT, rx=16)
        c.text(x + 12, y + 12 + 15, title, 13, TXT, "bold")
        c.switch(x + nw - 12 - 48, y + 12, on)
        yy = y + 12 + 28 + 8
        c.text(x + 12, yy + 13, "Intensité", 13, TXT)
        c.text(x + nw - 12, yy + 13, val, 13, TXT, "bold", anchor="end")
        yy += 22
        c.rect(x + 12, yy, nw - 24, 4, OUTL_VAR, rx=2)
        frac = 1.0 if val == "100 %" else 0.70
        c.rect(x + 12, yy, (nw - 24) * frac, 4, PRIM, rx=2)
        c.e.append(f'<circle cx="{x + 12 + (nw - 24) * frac:.0f}" cy="{yy + 2}" r="8" fill="{PRIM}"/>')
        yy += 18
        # badge sur sa propre ligne (carte trop étroite pour label + valeur + badge)
        c.badge(x + 12, yy + 6, "live")
    c.y = y + 126

    c.section("Microphone physique")
    c.field("Automatique")

    c.gap(24)
    c.button("Configurer le micro virtuel", "filled")
    c.gap(8)
    c.button("Ouvrir le guide", "outlined")
    c.gap(12)
    c.y = c.para(PAD, c.y + 13,
                 "Traitement 100 % local · VoxCore · Aucun audio n'est envoyé en ligne.",
                 12, MUT, CW, lh=17)
    c.navbar("Accueil")
    return c.finish()


# =====================================================================
# ÉCRAN VOIX
# =====================================================================
def voices():
    c = Canvas("VoiceMaude — Voix (aperçu d'interface)")
    c.banner()
    c.screen_title("Voix", "Voix locales · MeanVC2 + Vocos")
    names = ["Skye", "Sebastien", "Axel", "Harper", "Quinn", "Justus", "Solara"]
    for i, name in enumerate(names):
        y = c.y
        sel = (i == 0)
        c.rect(PAD, y, CW, 64, SEC_CONT if sel else CONT, rx=16)
        # radio
        cx, cy = PAD + 16 + 10, y + 32
        c.e.append(f'<circle cx="{cx}" cy="{cy}" r="10" fill="none" stroke="{PRIM if sel else MUT}" stroke-width="2"/>')
        if sel:
            c.e.append(f'<circle cx="{cx}" cy="{cy}" r="5" fill="{PRIM}"/>')
        c.text(PAD + 48, y + 38, name, 16, TXT, "bold" if sel else "normal")
        if sel:
            c.text(W - PAD - 16, y + 37, "Actuelle", 12, PRIM, anchor="end")
        c.y = y + 64 + 8
    c.y -= 8
    c.y = c.para(PAD, c.y + 13,
                 "La voix est chargée par VoxCore au démarrage de la conversion. "
                 "Changer de voix pendant une session en cours ne prend effet qu'au prochain démarrage.",
                 12, MUT, CW, lh=17)
    c.gap(8)
    # Carte import : hauteur calculée sur le contenu réel
    y = c.y
    sub_lines = wrap("Crée une voix custom à partir d'un enregistrement.", 14, CW - 32)
    warn_lines = wrap("Voix custom par transformation, pas un clonage d'identité vérifié.",
                      12, CW - 32, bold=True)
    src_lines = wrap("Nouvelle voix basée sur Skye : ses réglages s'appliqueront par-dessus "
                     "cette voix d'origine. L'enregistrement importé sert d'échantillon de référence audible.",
                     12, CW - 32)
    ih = 16 + 24 + 8 + len(sub_lines) * 20 + 4 + len(warn_lines) * 17 + 4 + len(src_lines) * 17 + 12 + 48 + 16
    c.rect(PAD, y, CW, ih, CONTH, rx=24)
    yy = y + 16
    c.e.append(icon("audiofile", PAD + 16, yy, 24, PRIM))
    c.text(PAD + 52, yy + 18, "Importer un MP3 / WAV", 16, TXT, "bold")
    yy += 24 + 8
    yy = c.para(PAD + 16, yy + 14, "Crée une voix custom à partir d'un enregistrement.",
                14, MUT, CW - 32, lh=20)
    yy += 4
    yy = c.para(PAD + 16, yy + 13,
                "Voix custom par transformation, pas un clonage d'identité vérifié.",
                12, TERT, CW - 32, lh=17, weight="bold")
    yy += 4
    yy = c.para(PAD + 16, yy + 13,
                "Nouvelle voix basée sur Skye : ses réglages s'appliqueront par-dessus "
                "cette voix d'origine. L'enregistrement importé sert d'échantillon de référence audible.",
                12, MUT, CW - 32, lh=17)
    yy += 12
    c.rect(PAD + 16, yy, CW - 32, 48, CONTH, rx=24, stroke=OUTL, sw=1)
    c.e.append(icon("upload", PAD + 16 + 52, yy + 12, 24, PRIM))
    c.text(W / 2 + 12, yy + 30, "Importer un MP3 / WAV", 14, PRIM, anchor="middle")
    yy += 48 + 16
    c.y = yy

    c.section("Réglages custom")
    c.y = c.para(PAD, c.y + 13,
                 "Réglages enregistrés pour cette voix uniquement. Changer de voix recharge son propre profil.",
                 12, MUT, CW, lh=17)
    c.gap(8)
    unsup_desc = ("Le moteur ne prend pas encore ce réglage en charge. Ta valeur est "
                  "enregistrée pour cette voix et sera appliquée dès que le moteur le permettra.")
    c.slider("Pitch", "0 st", 0.50, "live", icon=lambda x, y, s, col: icon("eq", x, y, s, col))
    c.gap(8)
    c.slider("Volume d'entrée", "100 %", 0.50, "live", icon=lambda x, y, s, col: icon("speaker", x, y, s, col))
    c.gap(8)
    c.slider("Volume de sortie", "80 %", 0.40, "live", icon=lambda x, y, s, col: icon("speaker", x, y, s, col))
    c.gap(8)
    c.slider("Aigus (EQ hautes fréquences)", "0 %", 0.50, "unsup", disabled=True,
             icon=lambda x, y, s, col: icon("tune", x, y, s, col), desc=unsup_desc)
    c.gap(8)
    c.slider("Graves (EQ basses fréquences)", "0 %", 0.50, "unsup", disabled=True,
             icon=lambda x, y, s, col: icon("tune", x, y, s, col), desc=unsup_desc)
    c.gap(8)
    c.slider("Vitesse / tempo", "100 %", 0.67, "unsup", disabled=True,
             icon=lambda x, y, s, col: icon("speed", x, y, s, col), desc=unsup_desc)
    c.gap(8)
    c.slider("Formant", "0 st", 0.50, "unsup", disabled=True,
             icon=lambda x, y, s, col: icon("tune", x, y, s, col), desc=unsup_desc)
    c.navbar("Voix")
    return c.finish()


# =====================================================================
# ÉCRAN RÉGLAGES
# =====================================================================
def settings():
    c = Canvas("VoiceMaude — Réglages (aperçu d'interface)")
    c.banner()
    c.screen_title("Réglages")
    c.section("Audio")
    c.text(PAD, c.y + 14, "Fréquence de sortie", 14, MUT)
    c.y += 14 + 8
    c.field("48 kHz")
    c.gap(8)
    c.y = c.para(PAD, c.y + 13,
                 "Modifiable pendant la conversion, sans désactiver le micro virtuel. "
                 "48 kHz est conseillé pour la compatibilité Android ; les fréquences "
                 "plus faibles réduisent le débit, sans garantir une meilleure qualité.",
                 12, MUT, CW, lh=17)
    c.gap(8)
    c.slider("Étapes ODE", "2", (2 - 1) / 7, "live",
             desc="Nombre d'itérations de génération de VoxCore. Plus d'étapes peuvent "
                  "améliorer la fidélité, mais augmentent le calcul et le risque de "
                  "saccades. Valeur conseillée : 2.")
    c.gap(8)
    c.slider("Buffer audio (prochain démarrage)", "350 ms", (350 - 40) / 310, "next",
             desc="Seuil de préchargement de la lecture locale. Une valeur élevée "
                  "stabilise le son, mais retarde son écoute. 350 ms est la valeur par "
                  "défaut ; ce réglage ne garantit pas la stabilité du micro virtuel.")
    c.gap(8)
    # switch monitoring
    y = c.y
    c.text(PAD, y + 18, "Écoute locale (monitoring)", 14, TXT)
    c.switch(W - PAD - 48, y + 4, False)
    c.y = y + 32
    c.y = c.para(PAD, c.y + 13,
                 "Entendre sa voix convertie dans le haut-parleur pendant que le micro "
                 "virtuel est actif. Porte un casque pour éviter le larsen.",
                 12, MUT, CW, lh=17)
    c.gap(8)
    y = c.y
    c.text(PAD, y + 18, "Notification de contrôle du micro virtuel", 14, TXT)
    c.switch(W - PAD - 48, y + 4, False)
    c.y = y + 32
    c.y = c.para(PAD, c.y + 13,
                 "Affiche la notification « Micro virtuel » avec les boutons Activer / "
                 "Arrêter, même quand le micro est coupé.",
                 12, MUT, CW, lh=17)

    c.section("Système")
    for label in ["Paramètres de l'application", "Paramètres d'accessibilité",
                  "Désactiver l'optimisation de la batterie", "Autoriser l'affichage par-dessus"]:
        c.button(label, "outlined")
        c.gap(8)
    c.y -= 8

    c.section("À propos")
    y = c.y
    body = ("VoiceMaude 1.0.0-voicemaude\n"
            "Moteur VoxCore (MeanVC2 + Vocos), conversion 100 % locale, 48 kHz par blocs de 20 ms.\n"
            "Basé sur Voracle (fox3000foxy), licence libre — voir le guide.")
    lines = []
    for para in body.split("\n"):
        lines += wrap(para, 14, CW - 32)
    hh = 16 * 2 + len(lines) * 20
    c.rect(PAD, y, CW, hh, CONT, rx=16)
    yy = y + 16 + 14
    for ln in lines:
        c.text(PAD + 16, yy, ln, 14, TXT)
        yy += 20
    c.y = y + hh
    c.navbar("Réglages")
    return c.finish()


# =====================================================================
# ÉCRAN GUIDE
# =====================================================================
def guide():
    c = Canvas("VoiceMaude — Guide d'installation (aperçu d'interface)")
    c.banner()
    c.screen_title("Guide d'installation", "Choisis ta marque, suis les étapes")
    # chips (deux lignes : la Row du code ne wrappe pas, voir README)
    brands = ["Samsung", "Xiaomi", "Pixel", "OnePlus", "Oppo"]
    x = PAD
    y = c.y
    for b in brands:
        sel = (b == "Xiaomi")
        bw = len(b) * 7.0 + 26
        if x + bw > W - PAD:
            x = PAD
            y += 32 + 8
        if sel:
            c.rect(x, y, bw, 32, SEC_CONT, rx=8)
            c.text(x + bw / 2, y + 21, b, 13, SEC_ON, anchor="middle")
        else:
            c.rect(x, y, bw, 32, BG, rx=8, stroke=OUTL_VAR, sw=1)
            c.text(x + bw / 2, y + 21, b, 13, TXT, anchor="middle")
        x += bw + 8
    c.y = y + 32 + 12
    # carte étapes Xiaomi
    steps = ("1. Paramètres → Applis → VoiceMaude → autoriser « Paramètres restreints » "
             "(indispensable, sinon le service d'accessibilité reste bloqué).\n"
             "2. Installe Shizuku et démarre-le en mode ADB sans fil.\n"
             "3. Dans Shizuku, autorise VoiceMaude.\n"
             "4. Active le service d'accessibilité VoiceMaude.\n"
             "5. Paramètres → Applis → VoiceMaude → Économie de batterie → « Sans restriction », "
             "et active le démarrage automatique.\n"
             "6. Dans VoiceMaude, arme le micro virtuel puis lance l'enregistrement dans ton appli.")
    y = c.y
    lines = []
    for para in steps.split("\n"):
        lines += wrap(para, 14, CW - 32)
        lines.append("")  # espace entre étapes
    lines = lines[:-1]
    hh = 16 * 2 + len(lines) * 20
    c.rect(PAD, y, CW, hh, CONT, rx=16)
    yy = y + 16 + 14
    for ln in lines:
        if ln:
            c.text(PAD + 16, yy, ln, 14, TXT)
        yy += 20
    c.y = y + hh

    cards = [
        ("check", "Shizuku : le pont privilégié",
         "Le micro virtuel a besoin de Shizuku (mode ADB) pour injecter l'audio converti "
         "dans les applis. Installe Shizuku, démarre-le par ADB (sans fil ou via PC), puis "
         "autorise VoiceMaude dans Shizuku.",
         "Ouvrir Shizuku", False),
        ("shield", "Xiaomi : « Paramètres restreints »",
         "Sur Xiaomi (MIUI / HyperOS), une appli installée hors Play Store ne peut pas activer "
         "un service d'accessibilité tant que les « Paramètres restreints » ne sont pas autorisés : "
         "Paramètres → Applis → VoiceMaude → autoriser « Paramètres restreints » (menu ⋮ en haut "
         "à droite sur certaines versions). Sans cette étape, Shizuku ne peut pas démarrer le micro virtuel.",
         "Ouvrir les paramètres de VoiceMaude", True),
        ("lock", "Service d'accessibilité",
         "Le micro virtuel passe par le service d'accessibilité VoiceMaude, qui ouvre le micro "
         "physique quand une appli enregistre. Active-le dans Paramètres → Accessibilité → VoiceMaude.",
         "Ouvrir les paramètres d'accessibilité", False),
        ("battery", "Batterie : ne pas optimiser",
         "Pour que la conversion continue en arrière-plan et après un redémarrage, désactive "
         "l'optimisation de la batterie pour VoiceMaude et pour Shizuku.",
         "Ouvrir les paramètres de batterie", False),
        ("layers", "Affichage par-dessus les autres applis",
         "Autorise VoiceMaude à s'afficher par-dessus les autres applis pour garder le bouton "
         "flottant et les contrôles accessibles pendant un appel ou un enregistrement.",
         "Ouvrir le réglage d'affichage", False),
    ]
    for kind, title, body, action, highlighted in cards:
        c.gap(12)
        y = c.y
        blines = wrap(body, 14, CW - 32)
        hh = 16 + 24 + 6 + len(blines) * 20 + 12 + 48 + 16
        c.rect(PAD, y, CW, hh, TERT_CONT if highlighted else CONTH, rx=24)
        yy = y + 16
        c.e.append(icon(kind, PAD + 16, yy, 24, PRIM))
        tlines = wrap(title, 16, CW - 32 - 36, bold=True)
        ty = yy + 18
        for tl in tlines:
            c.text(PAD + 52, ty, tl, 16, TXT, "bold")
            ty += 20
        yy = y + 16 + max(24, len(tlines) * 20) + 6
        for bl in blines:
            c.text(PAD + 16, yy + 14, bl, 14, MUT)
            yy += 20
        yy += 12
        c.rect(PAD + 16, yy, CW - 32, 48, TERT_CONT if highlighted else CONTH,
               rx=24, stroke=OUTL, sw=1)
        c.text(W / 2, yy + 30, action, 14, PRIM, anchor="middle")
        c.y = y + hh
    c.navbar("Guide")
    return c.finish()


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    for name, fn in [("home", home), ("voices", voices),
                     ("settings", settings), ("guide", guide)]:
        svg = fn()
        p = os.path.join(OUT, name + ".svg")
        with open(p, "w", encoding="utf-8") as f:
            f.write(svg)
        print("écrit", p, len(svg), "octets")
