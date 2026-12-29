"""Generates the VII Sem Prep Rainmeter skin pack (ini files) into ./out/Skins/VIISemPrep."""
import os, shutil, struct, math

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'out')
SK = os.path.join(OUT, 'Skins', 'VIISemPrep')
SITE = 'https://notmymeritbutbygracedevolpers.github.io/vii-sem-prep/'
DATA_URL = SITE + 'data/widget-data.json'


def f(x):
    """Scaled number for ini options."""
    s = ('%.2f' % x).rstrip('0').rstrip('.')
    return '(%s*#Scale#)' % s


def rgba(hexs, a=1.0):
    h = hexs.lstrip('#')
    return '%d,%d,%d,%d' % (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), round(a * 255))


class Skin:
    def __init__(self, name, w, h, mode, update=1000, title=''):
        self.name, self.w, self.h, self.mode, self.title = name, w, h, mode, title
        self.lines = []
        self.vars = {}
        self.update = update
        self.measures = []

    def var(self, k, v): self.vars[k] = v

    def sec(self, name, **o):
        self.lines.append('')
        self.lines.append('[%s]' % name)
        for k, v in o.items():
            self.lines.append('%s=%s' % (k, v))

    def shape(self, name, shapes, **o):
        d = {'Meter': 'Shape', 'X': '0', 'Y': '0'}
        for i, s in enumerate(shapes):
            d['Shape' if i == 0 else 'Shape%d' % (i + 1)] = s
        d.update(o)
        self.sec(name, **d)

    def text(self, name, x, y, px, weight=500, color='255,255,255,255', align='LeftCenter', w=None, h=None, clip=None, text='', **o):
        d = {'Meter': 'String', 'X': f(x), 'Y': f(y), 'FontFace': 'Inter', 'FontWeight': str(weight),
             'FontSize': f(px * 0.75), 'FontColor': color, 'StringAlign': align, 'AntiAlias': '1', 'Text': text}
        if w is not None: d['W'] = f(w)
        if h is not None: d['H'] = f(h)
        if clip is not None: d['ClipString'] = str(clip)
        d.update(o)
        self.sec(name, **d)

    def render(self):
        head = [
            '; VII Sem Prep – %s (desktop widget). Made for the DRMGR-ERI B.Sc Nursing VII sem exams, Jan 2027.' % self.title,
            '; Data comes from the study website; right-click the widget for size and refresh options.',
            '',
            '[Rainmeter]',
            'Update=%d' % self.update,
            'AccurateText=1',
            'DynamicWindowSize=0',
            'SkinWidth=%s' % f(self.w),
            'SkinHeight=%s' % f(self.h),
            'Group=VIISemPrep',
            'ContextTitle=Open the study app',
            'ContextAction=["%s"]' % SITE,
            'ContextTitle2=Refresh data now',
            'ContextAction2=[!CommandMeasure MeasureData "Update" "VIISemPrep\\%s"]' % self.name,
            'ContextTitle3=Size: small (80%)',
            'ContextAction3=[!WriteKeyValue Variables Scale 0.8 "#@#Settings.inc"][!RefreshGroup VIISemPrep]',
            'ContextTitle4=Size: normal (100%)',
            'ContextAction4=[!WriteKeyValue Variables Scale 1 "#@#Settings.inc"][!RefreshGroup VIISemPrep]',
            'ContextTitle5=Size: large (125%)',
            'ContextAction5=[!WriteKeyValue Variables Scale 1.25 "#@#Settings.inc"][!RefreshGroup VIISemPrep]',
            'ContextTitle6=Size: extra large (150%)',
            'ContextAction6=[!WriteKeyValue Variables Scale 1.5 "#@#Settings.inc"][!RefreshGroup VIISemPrep]',
            '',
            '[Metadata]',
            'Name=VII Sem Prep – %s' % self.title,
            'Author=VII Sem Prep',
            'Information=Desktop widget for the VII semester study app.',
            'Version=1.0',
            'License=Personal use',
            '',
            '[Variables]',
            '@Include=#@#Settings.inc',
        ]
        for k, v in self.vars.items():
            head.append('%s=%s' % (k, v))
        meas = []
        if self.mode != 'focus':
            meas += ['', '[MeasureData]', 'Measure=WebParser', 'URL=' + DATA_URL, 'Download=1', 'DownloadFile=widget-data.json',
                     'UpdateRate=21600', 'FinishAction=[!CommandMeasure MeasureScript "Reload()"]']
        meas += self.measures
        meas += ['', '[MeasureScript]', 'Measure=Script', 'ScriptFile=#@#Scripts\\vii.lua', 'Mode=' + self.mode]
        return '\n'.join(head + meas + self.lines) + '\n'

    def write(self):
        d = os.path.join(SK, self.name)
        os.makedirs(d, exist_ok=True)
        with open(os.path.join(d, self.name + '.ini'), 'w', encoding='utf-16') as fh:
            fh.write(self.render().replace('\n', '\r\n'))


def chk(cx, cy, s):
    return '%s,%s | LineTo %s,%s | LineTo %s,%s' % (f(cx - s * 0.42), f(cy + s * 0.02), f(cx - s * 0.12), f(cy + s * 0.32), f(cx + s * 0.45), f(cy - s * 0.30))


def rect(x, y, w, h, r, fill, stroke=None):
    s = 'Rectangle %s,%s,%s,%s,%s | Fill %s' % (f(x), f(y), f(w), f(h), f(r), fill)
    return s + (' | ' + stroke if stroke else ' | StrokeWidth 0')


NONE = 'Ellipse 0,0,0.01 | Fill Color 0,0,0,0 | StrokeWidth 0'
NOLINE = 'Line 0,0,0,0 | Stroke Color 0,0,0,0 | StrokeWidth 0'
ZONE = 'Fill Color 0,0,0,1 | StrokeWidth 0'


# ---------------------------------------------------------------- Countdown
def countdown():
    s = Skin('Countdown', 360, 270, 'countdown', title='Exam countdown')
    s.shape('mBg', [rect(0, 0, 360, 270, 22, 'LinearGradient Bg')], Bg='100 | %s ; 0.0 | %s ; 1.0' % (rgba('#D12A68'), rgba('#A5124F')))
    s.text('mLabel', 18, 27, 15, 500, '255,255,255,224', w=210, clip=1)
    s.text('mHero', 16, 64, 38, 700, w=330, clip=1)
    s.text('mSub', 18, 100, 14, 500, '255,255,255,217', w=324, clip=1)
    s.text('mR1', 342, 27, 17, 600, align='RightCenter')
    s.text('mR2', 342, 49, 14, 500, '255,255,255,199', align='RightCenter')
    days = []
    x0, colW = 64, (342 - 64) / 7
    for i, L in enumerate('MTWTFSS'):
        days.append(None)
        s.text('mD%d' % (i + 1), x0 + colW * (i + 0.5), 124, 11, 600, '255,255,255,179', align='CenterCenter', text=L, Group='Days')
    s.shape('mDots', [NONE] * 58)
    for r in range(8):
        s.text('mM%d' % (r + 1), 18, 150 + r * 16, 11.5, 500, '255,255,255,184')
    for k in range(7):
        s.text('mL%d' % (k + 1), 0, 0, 8, 800, rgba('#7A0E3A'), align='CenterCenter', Hidden='1')
    s.write()


# ---------------------------------------------------------------- Panic meter
def panic():
    s = Skin('PanicMeter', 360, 270, 'panic', title='Panic meter')
    s.shape('mBg', [rect(0, 0, 360, 270, 22, 'LinearGradient Bg')], Bg='100 | %s ; 0.0 | %s ; 1.0' % (rgba('#7E5EF2'), rgba('#5B3CD4')))
    # hourglass geometry (same maths as the phone widget)
    x, y, w, h = 18.0, 18.0, 127.2, 221.0
    capH = max(7, h * 0.055)
    postW = max(4, w * 0.055)
    pTop, pBot = y + capH * 0.6, y + h - capH * 0.6
    gx0, gx1, gy0, gy1 = x + w * 0.20, x + w * 0.80, y + capH + 1, y + h - capH - 1
    gh = gy1 - gy0
    cy, cx = gy0 + gh / 2, x + w / 2
    neck = max(2.5, (gx1 - gx0) * 0.07)
    for k, v in (('HgX0', gx0), ('HgX1', gx1), ('HgY0', gy0), ('HgY1', gy1)):
        s.var(k, '%.2f' % v)
    glass = ('%s,%s | CurveTo %s,%s,%s,%s,%s,%s | CurveTo %s,%s,%s,%s,%s,%s | LineTo %s,%s | CurveTo %s,%s,%s,%s,%s,%s | CurveTo %s,%s,%s,%s,%s,%s | ClosePath 1' % (
        f(gx0), f(gy0),
        f(cx - neck), f(cy), f(gx0), f(gy0 + gh * 0.30), f(cx - neck), f(cy - gh * 0.16),
        f(gx0), f(gy1), f(cx - neck), f(cy + gh * 0.16), f(gx0), f(gy1 - gh * 0.30),
        f(gx1), f(gy1),
        f(cx + neck), f(cy), f(gx1), f(gy1 - gh * 0.30), f(cx + neck), f(cy + gh * 0.16),
        f(gx1), f(gy0), f(cx + neck), f(cy - gh * 0.16), f(gx1), f(gy0 + gh * 0.30)))
    gw = gx1 - gx0
    hl = '%s,%s | CurveTo %s,%s,%s,%s' % (f(gx0 + gw * 0.14), f(gy0 + gh * 0.06), f(cx - neck - gw * 0.12), f(cy - gh * 0.12), f(gx0 + gw * 0.10), f(gy0 + gh * 0.22))
    px1, px2 = x + w * 0.08, x + w * 0.92 - postW
    shapes = [
        'Path Glass | Fill Color 255,255,255,33 | StrokeWidth 0',                                  # 1 glass tint
        'Rectangle 0,0,0,0 | Fill LinearGradient Sand | StrokeWidth 0',                             # 2 top sand (Lua)
        'Path Glass | StrokeWidth 0',                                                               # 3 clip
        'Combine Shape2 | Intersect Shape3',                                                        # 4
        'Path Heap | Fill LinearGradient Sand | StrokeWidth 0',                                     # 5 heap (Lua)
        'Path Glass | StrokeWidth 0',                                                               # 6 clip
        'Combine Shape5 | Intersect Shape6',                                                        # 7
        NOLINE,                                                                                     # 8 stream (Lua)
        'Path Glass | Fill Color 0,0,0,0 | Stroke Color 255,255,255,140 | StrokeWidth %s' % f(1.5),  # 9 outline
        'Path Hl | Fill Color 0,0,0,0 | Stroke Color 255,255,255,140 | StrokeWidth %s | StrokeStartCap Round | StrokeEndCap Round' % f(2.2),
        rect(px1, pTop, postW, pBot - pTop, postW / 2, 'LinearGradient GoldH'),
        rect(px2, pTop, postW, pBot - pTop, postW / 2, 'LinearGradient GoldH'),
        rect(x, y, w, capH, capH / 2, 'LinearGradient GoldV'),
        rect(x, y + h - capH, w, capH, capH / 2, 'LinearGradient GoldV'),
    ]
    s.shape('mGlass', shapes, Glass=glass, Hl=hl, Heap='0,0 | LineTo 0,0 | ClosePath 1',
            Sand='90 | %s ; 0.0 | %s ; 1.0' % (rgba('#FFCF86'), rgba('#F5965A')),
            GoldH='0 | %s ; 0.0 | %s ; 1.0' % (rgba('#E2A436'), rgba('#FCE38A')),
            GoldV='90 | %s ; 0.0 | %s ; 1.0' % (rgba('#FCE38A'), rgba('#E2A436')))
    s.text('mNum', 155, 38, 52, 800, w=187, clip=1)
    s.text('mCap1', 157, 72, 18, 700, w=185, clip=1)
    s.text('mCap2', 157, 91, 14, 500, '255,255,255,204', w=185, clip=1)
    s.shape('mMeter', [NONE] * 5)
    s.text('mLevel', 157, 127, 15, 600)
    s.text('mLeft', 342, 127, 15, 500, '255,255,255,217', align='RightCenter')
    ticks = [NONE] * 6
    chks = {}
    for i in range(3):
        cyr = 270 * (0.54 + 0.12 * (i + 0.5))
        chks['Chk%d' % (i + 1)] = chk(167, cyr, 11)
        s.text('mT%d' % (i + 1), 187, cyr, 15, 600, w=155, clip=1)
    s.shape('mTick', ticks, **chks)
    for i in range(3):
        top = 270 * (0.54 + 0.12 * i)
        s.shape('mZone%d' % (i + 1), ['Rectangle %s,%s,%s,%s | %s' % (f(151), f(top), f(209), f(270 * 0.12), ZONE)])
    s.text('mFoot', 18, 259, 12, 500, '255,255,255,184', w=324, clip=1)
    s.write()


# ---------------------------------------------------------------- Timetable
def timetable():
    s = Skin('Timetable', 360, 270, 'timetable', title='Exam timetable')
    s.shape('mBg', [rect(0, 0, 360, 270, 22, 'LinearGradient Bg')], Bg='100 | %s ; 0.0 | %s ; 1.0' % (rgba('#221C52'), rgba('#100E26')))
    s.text('mTitle', 18, 28, 17, 700, text='Exam timetable')
    s.text('mFN', 342, 28, 12, 600, '255,255,255,153', align='RightCenter', text='FN · 10 AM – 1 PM')
    s.shape('mRows', [NONE] * 12, Hot='0 | %s ; 0.0 | %s ; 1.0' % (rgba('#7C3AED'), rgba('#DB2777')))
    for i in range(4):
        t = 46 + i * 53
        cy = t + 23.5
        s.text('mDay%d' % (i + 1), 39, cy - 5, 17, 700, align='CenterCenter')
        s.text('mWd%d' % (i + 1), 39, cy + 10, 9.5, 700, '255,255,255,190', align='CenterCenter')
        s.text('mName%d' % (i + 1), 72, cy - 8, 14, 600, w=180, clip=1)
        s.text('mMeta%d' % (i + 1), 72, cy + 10, 12, 500, '255,255,255,153', w=180, clip=1)
        s.text('mChip%d' % (i + 1), 300, cy, 12, 600, align='CenterCenter')
    s.write()


# ---------------------------------------------------------------- Today
def today():
    s = Skin('Today', 360, 270, 'today', title="Today's plan")
    s.measures += ['', '[MeasureTheme]', 'Measure=Registry', 'RegHKey=HKEY_CURRENT_USER',
                   'RegKey=Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize', 'RegValue=AppsUseLightTheme', 'UpdateDivider=60',
                   '', '[MeasureRing]', 'Measure=Calc', 'Formula=0', 'MinValue=0', 'MaxValue=1']
    s.shape('mBg', [rect(0, 0, 360, 270, 22, 'LinearGradient BgLight')],
            BgLight='100 | %s ; 0.0 | %s ; 1.0' % (rgba('#FFFFFF'), rgba('#F2EEFF')),
            BgDark='100 | %s ; 0.0 | %s ; 1.0' % (rgba('#231F3A'), rgba('#15132A')))
    s.text('mKick', 18, 30, 11, 700, w=270, clip=1, InlineSetting='CharacterSpacing | 0.6')
    s.text('mTitle', 18, 54, 16, 700, w=270, clip=1)
    s.shape('mRingTrack', [NONE])
    s.sec('mRing', Meter='Roundline', MeasureName='MeasureRing', X=f(322 - 19), Y=f(40 - 19), W=f(38), H=f(38),
          StartAngle='(Rad(270))', RotationAngle='(Rad(360))', LineStart=f(14.75), LineLength=f(19.25), Solid='1', LineColor='109,40,217,255', AntiAlias='1')
    s.text('mRingTxt', 322, 40, 12, 700, align='CenterCenter')
    chks = {}
    for i in range(3):
        top = 270 * (0.34 + 0.2 * i) + 3
        chks['Chk%d' % (i + 1)] = chk(327, top + 24, 12.1)
    s.shape('mRows', [NONE] * 12, **chks)
    for i in range(3):
        top = 270 * (0.34 + 0.2 * i) + 3
        cy = top + 24
        s.text('mMeta%d' % (i + 1), 28, cy - 9, 11.5, 600, w=280, clip=1)
        s.text('mLab%d' % (i + 1), 28, cy + 9, 15, 600, w=280, clip=1)
        s.shape('mZone%d' % (i + 1), ['Rectangle %s,%s,%s,%s | %s' % (f(14), f(top), f(332), f(48), ZONE)])
    s.write()


def buttons(s, left_label, left_fill, left_ink, right_label='Next  ›', left_action=None, right_action='[!CommandMeasure MeasureScript "Next()"]', W=360, H=180):
    zt = H * 0.74
    zh = H - zt
    ph = min(40, zh - 12)
    cy = zt + zh / 2 - 2
    s.shape('mBtnA', [rect(18, cy - ph / 2, W / 2 - 23, ph, ph / 2, left_fill)], **({'LeftMouseUpAction': left_action} if left_action else {}))
    s.text('mBtnAT', 18 + (W / 2 - 23) / 2, cy, 14, 600, left_ink, align='CenterCenter', text=left_label, **({'LeftMouseUpAction': left_action} if left_action else {}))
    s.shape('mBtnB', ['Rectangle %s,%s,%s,%s,%s | Fill Color 0,0,0,1 | Stroke Color 255,255,255,102 | StrokeWidth %s' % (
        f(W / 2 + 5.75), f(cy - ph / 2 + 0.75), f(W / 2 - 23 - 1.5), f(ph - 1.5), f(ph / 2 - 0.75), f(1.5))], LeftMouseUpAction=right_action)
    s.text('mBtnBT', W / 2 + 5 + (W / 2 - 23) / 2, cy, 14, 600, text=right_label, LeftMouseUpAction=right_action)


# ---------------------------------------------------------------- PYQ
def pyq():
    s = Skin('PYQ', 360, 180, 'pyq', title='PYQ of the day')
    s.shape('mBg', [rect(0, 0, 360, 180, 22, 'LinearGradient Bg')], Bg='100 | %s ; 0.0 | %s ; 1.0' % (rgba('#221C36'), rgba('#121019')))
    s.text('mKick', 18, 26, 12.5, 600, '255,255,255,179', w=220, clip=1)
    s.text('mAsked', 342, 26, 12.5, 700, rgba('#FBBF24'), align='RightCenter')
    s.shape('mChips', [NONE] * 3)
    for i in range(3):
        s.text('mC%d' % (i + 1), 26, 48, 11.5, 600)
    s.text('mQ', 18, 64, 17, 600, align='Left', w=324, h=64, clip=2)
    buttons(s, 'Open answer', 'Color ' + rgba('#FBBF24'), rgba('#3A2500'))
    s.write()


# ---------------------------------------------------------------- Flashcards
def card():
    s = Skin('Flashcards', 360, 180, 'card', title='Flashcards')
    s.shape('mBg', [rect(0, 0, 360, 180, 22, 'LinearGradient Bg')], Bg='100 | %s ; 0.0 | %s ; 1.0' % (rgba('#E4572E'), rgba('#A5194F')),
            LeftMouseUpAction='[!CommandMeasure MeasureScript "Flip()"]')
    s.shape('mChips', [NONE])
    s.text('mC1', 26, 24, 11.5, 600)
    s.text('mPos', 342, 24, 12, 600, '255,255,255,204', align='RightCenter')
    s.text('mQ', 18, 46, 19, 700, align='Left', w=324, h=82, clip=2, LeftMouseUpAction='[!CommandMeasure MeasureScript "Flip()"]')
    s.shape('mPanel', [rect(18, 44, 324, 84, 16, 'Color 255,255,255,240')], Hidden='1')
    s.text('mA', 30, 54, 15, 600, rgba('#9F1239'), align='Left', w=300, h=66, clip=2, Hidden='1', LeftMouseUpAction='[!CommandMeasure MeasureScript "Flip()"]')
    buttons(s, 'Show answer', 'Color 255,255,255,255', rgba('#9F1239'), left_action='[!CommandMeasure MeasureScript "Flip()"]')
    s.write()


# ---------------------------------------------------------------- Focus timer
def focus():
    s = Skin('FocusTimer', 190, 190, 'focus', title='Focus timer')
    s.shape('mBg', [rect(0, 0, 190, 190, 22, 'LinearGradient Bg')], Bg='100 | %s ; 0.0 | %s ; 1.0' % (rgba('#0F8A80'), rgba('#0A4A47')),
            LeftMouseUpAction='["%s"]' % SITE)
    s.text('mTitle', 16, 24, 14, 600, rgba('#99F6E4'))
    s.shape('mDots', [NONE] * 6)
    s.text('mSub', 16, 46, 12, 500, '255,255,255,191', w=158, clip=1)
    s.shape('mPlate', [NONE])
    s.text('mTime', 95, 95, 42, 700, align='CenterCenter', text='25:00')
    s.shape('mBtns', [NONE] * 3)
    for i in range(3):
        x = 16 + i * 54.67
        s.text('mB%d' % (i + 1), x + 24.33, 155.7, 13, 600, align='CenterCenter', w=48.67, h=40, SolidColor='0,0,0,1')
    s.write()


def resources():
    r = os.path.join(SK, '@Resources')
    os.makedirs(os.path.join(r, 'Scripts'), exist_ok=True)
    os.makedirs(os.path.join(r, 'Fonts'), exist_ok=True)
    os.makedirs(os.path.join(r, 'Sounds'), exist_ok=True)
    src = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'vii.lua'), encoding='utf-8').read()
    with open(os.path.join(r, 'Scripts', 'vii.lua'), 'w', encoding='utf-16') as fh:  # BOM => Rainmeter treats strings as UTF-8
        fh.write(src.replace('\n', '\r\n'))
    for wgt in ('Regular', 'Medium', 'SemiBold', 'Bold', 'ExtraBold'):
        shutil.copy('/usr/share/fonts/opentype/inter/Inter-%s.otf' % wgt, os.path.join(r, 'Fonts'))
    shutil.copy('/usr/share/doc/fonts-inter/copyright', os.path.join(r, 'Fonts', 'LICENSE-Inter-OFL.txt'))
    shutil.copy(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'vii-sem-prep', 'data', 'widget-data.json'), os.path.join(r, 'widget-data.json'))
    with open(os.path.join(r, 'Settings.inc'), 'w', encoding='utf-16') as fh:
        fh.write('[Variables]\r\n; Widget size: 1 = normal. Right-click a widget to change it.\r\nScale=1\r\n')
    # a soft two-note chime for the focus timer
    import wave
    rate = 22050
    frames = bytearray()
    for freq, dur in ((880, 0.18), (1318.5, 0.42)):
        n = int(rate * dur)
        for i in range(n):
            t = i / rate
            env = min(1, t / 0.01) * math.exp(-t * 6)
            v = int(12000 * env * (math.sin(2 * math.pi * freq * t) + 0.3 * math.sin(4 * math.pi * freq * t)))
            frames += struct.pack('<h', max(-32767, min(32767, v)))
    with wave.open(os.path.join(r, 'Sounds', 'done.wav'), 'wb') as wv:
        wv.setnchannels(1); wv.setsampwidth(2); wv.setframerate(rate); wv.writeframes(bytes(frames))


def layout():
    d = os.path.join(OUT, 'Layouts', 'VII Sem Prep')
    os.makedirs(d, exist_ok=True)
    L = []
    # two columns anchored to the right edge of the main screen
    items = [('Countdown', 400, 24), ('PanicMeter', 24, 24), ('Today', 400, 310), ('Timetable', 24, 310),
             ('PYQ', 400, 596), ('Flashcards', 24, 596), ('FocusTimer', 776, 596)]
    for name, xr, y in items:
        L += ['[VIISemPrep\\%s]' % name, 'Active=1', 'WindowX=%dR' % xr, 'WindowY=%d' % y, 'AnchorX=100%', 'ClickThrough=0',
              'Draggable=1', 'SnapEdges=1', 'KeepOnScreen=1', 'AlwaysOnTop=-2', '']
    with open(os.path.join(d, 'Rainmeter.ini'), 'w', encoding='utf-16') as fh:
        fh.write('\r\n'.join(L))


if __name__ == '__main__':
    if os.path.exists(OUT): shutil.rmtree(OUT)
    os.makedirs(SK)
    for fn in (countdown, panic, timetable, today, pyq, card, focus):
        fn()
    resources()
    layout()
    with open(os.path.join(OUT, 'RMSKIN.ini'), 'w', encoding='utf-16') as fh:
        fh.write('\r\n'.join(['[rmskin]', 'Name=VII Sem Prep', 'Author=VII Sem Prep', 'Version=1.2', 'MinimumRainmeter=4.5.0.0',
                              'MinimumWindows=10.0', 'LoadType=Layout', 'Load=VII Sem Prep', 'VariableFiles=VIISemPrep\\@Resources\\Settings.inc', '']))
    print('ok')
