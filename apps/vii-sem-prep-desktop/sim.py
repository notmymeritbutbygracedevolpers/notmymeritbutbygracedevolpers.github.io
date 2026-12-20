"""Mini Rainmeter simulator: runs vii.lua (Lua 5.1) against a generated skin and renders a PNG preview.
Supports the subset used by the VII Sem Prep skins (Shape, String, Roundline meters)."""
import re as _re
def unchar(t): return _re.sub(r'\[\\x([0-9A-Fa-f]+)\]', lambda m: chr(int(m.group(1),16)), t)
import math, os, re, sys, shutil, time, datetime, tempfile
import cairocffi as cairo
from PIL import Image, ImageDraw, ImageFont
import lupa.lua51 as lupa

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'out', 'Skins', 'VIISemPrep')
FONT = '/usr/share/fonts/opentype/inter/Inter-%s.otf'
WEIGHT = {400: 'Regular', 500: 'Medium', 600: 'SemiBold', 700: 'Bold', 800: 'ExtraBold'}


def read_ini(path):
    secs, order, cur = {}, [], None
    txt = open(path, encoding='utf-16').read()
    for line in txt.splitlines():
        line = line.strip()
        if not line or line.startswith(';'): continue
        m = re.match(r'^\[(.+)\]$', line)
        if m:
            cur = m.group(1); secs.setdefault(cur, {}); order.append(cur); continue
        if '=' in line and cur:
            k, v = line.split('=', 1); secs[cur][k.strip()] = v
    return secs, order


class Sim:
    def __init__(self, skin, now, scale=1.0, state=None, light=1):
        self.dir = os.path.join(OUT, skin)
        self.secs, self.order = read_ini(os.path.join(self.dir, skin + '.ini'))
        self.tmp = tempfile.mkdtemp()
        res = os.path.join(self.tmp, '@Resources') + '/'
        shutil.copytree(os.path.join(OUT, '@Resources'), res)
        if state: open(res + 'state.txt', 'w').write(state)
        self.vars = dict(self.secs.get('Variables', {}))
        self.vars.pop('@Include', None)
        self.vars['Scale'] = str(scale)
        self.vars['@'] = res
        self.vars['CURRENTPATH'] = self.tmp + '/skin/'
        self.over = {}       # meter -> {opt: value}
        self.hidden = {}
        self.light = light
        self.now = now
        self.log = []
        L = lupa.LuaRuntime(unpack_returned_tuples=True)
        self.L = L
        sim = self
        L.globals().py_getvar = lambda k, d=None: sim.vars.get(k, d)
        L.globals().py_bang = lambda *a: sim.bang(list(a))
        L.globals().py_getw = lambda m: sim.meter_w(m)
        L.globals().py_repl = lambda p: sim.sub(p.replace('#@#', '#@#'))
        L.globals().py_measure = lambda m: (sim.light if m == 'MeasureTheme' else 0)
        L.globals().py_opt = lambda k, d=None: sim.secs['MeasureScript'].get(k, d)
        L.globals().FAKE_NOW = int(now.timestamp())
        L.execute('''
          local real_time, real_date = os.time, os.date
          os.time = function(t) if t then return real_time(t) end return FAKE_NOW end
          os.date = function(f, t) return real_date(f, t or FAKE_NOW) end
          SKIN = {
            GetVariable = function(self, k, d) return py_getvar(k, d) end,
            Bang = function(self, ...) py_bang(...) end,
            GetMeter = function(self, m) return { GetW = function(s2) return py_getw(m) end } end,
            GetMeasure = function(self, m) return { GetValue = function(s2) return py_measure(m) end } end,
            MakePathAbsolute = function(self, p) return p end,
            ReplaceVariables = function(self, p) return py_repl(p) end,
          }
          SELF = { GetOption = function(self, k, d) return py_opt(k, d) end }
        ''')
        lua_src = open(os.path.join(OUT, '@Resources', 'Scripts', 'vii.lua'), encoding='utf-16').read()
        L.execute(lua_src)
        L.globals().Initialize()
        L.globals().Update()

    def call(self, fn):
        self.L.execute(fn)

    def bang(self, a):
        b = a[0]
        if b == '!SetOption':
            self.over.setdefault(a[1], {})[a[2]] = a[3]
        elif b == '!HideMeter': self.hidden[a[1]] = True
        elif b == '!ShowMeter': self.hidden[a[1]] = False
        elif b in ('!HideMeterGroup', '!ShowMeterGroup'):
            for m in self.order:
                if self.secs[m].get('Group') == a[1]: self.hidden[m] = b == '!HideMeterGroup'
        elif b in ('!UpdateMeter', '!Redraw', '!UpdateMeasure', '!CommandMeasure', '!Play'):
            self.log.append(' '.join(map(str, a)))
        else:
            self.log.append('UNKNOWN BANG ' + ' '.join(map(str, a)))

    def get(self, meter, k, d=None):
        o = self.over.get(meter, {})
        if k in o: return o[k]
        return self.secs[meter].get(k, d)

    def sub(self, s):
        if s is None: return s
        def rv(m):
            k = m.group(1)
            return str(self.vars.get(k, m.group(0)))
        s = re.sub(r'#([@A-Za-z0-9_]+)#', rv, s)
        return s

    def num(self, s, d=0.0):
        if s is None: return d
        s = self.sub(str(s)).strip()
        try:
            return float(eval(s, {'Rad': math.radians, 'Pi': math.pi}))
        except Exception:
            raise ValueError('bad number %r' % s)

    def nums(self, s):
        s = self.sub(s)
        parts, depth, cur = [], 0, ''
        for ch in s:
            if ch == '(': depth += 1
            if ch == ')': depth -= 1
            if ch == ',' and depth == 0: parts.append(cur); cur = ''
            else: cur += ch
        parts.append(cur)
        return [self.num(p) for p in parts]

    def font(self, meter):
        px = self.num(self.get(meter, 'FontSize', '10')) * 4 / 3
        wt = int(self.get(meter, 'FontWeight', '400'))
        return ImageFont.truetype(FONT % WEIGHT.get(wt, 'Regular'), max(1, int(round(px * self.ss)))), px

    def meter_w(self, m):
        self.ss = 1
        f, px = self.font(m)
        t = unchar(self.get(m, 'Text', ''))
        return f.getlength(t)

    # ------------------------------------------------------------- drawing
    def color(self, s):
        v = [int(float(x)) for x in self.sub(s).split(',')]
        if len(v) == 3: v.append(255)
        return [c / 255 for c in v]

    def path(self, ctx, meter, name):
        spec = self.sub(self.get(meter, name))
        segs = [x.strip() for x in spec.split('|')]
        x, y = self.nums(segs[0]); ctx.move_to(x, y)
        for sgm in segs[1:]:
            kw, _, rest = sgm.partition(' ')
            if kw == 'LineTo': ctx.line_to(*self.nums(rest))
            elif kw == 'CurveTo':
                v = self.nums(rest)
                if len(v) == 4:
                    x0, y0 = ctx.get_current_point()
                    ex, ey, cx, cy = v
                    ctx.curve_to(x0 + 2 / 3 * (cx - x0), y0 + 2 / 3 * (cy - y0), ex + 2 / 3 * (cx - ex), ey + 2 / 3 * (cy - ey), ex, ey)
                else:
                    ex, ey, c1x, c1y, c2x, c2y = v
                    ctx.curve_to(c1x, c1y, c2x, c2y, ex, ey)
            elif kw == 'ClosePath': ctx.close_path()

    def geom(self, ctx, meter, g):
        kw, _, rest = g.strip().partition(' ')
        if kw == 'Rectangle':
            v = self.nums(rest); x, y, w, h = v[:4]; r = v[4] if len(v) > 4 else 0
            r = min(r, w / 2, h / 2)
            if r <= 0: ctx.rectangle(x, y, w, h)
            else:
                ctx.new_sub_path(); ctx.arc(x + w - r, y + r, r, -math.pi / 2, 0); ctx.arc(x + w - r, y + h - r, r, 0, math.pi / 2)
                ctx.arc(x + r, y + h - r, r, math.pi / 2, math.pi); ctx.arc(x + r, y + r, r, math.pi, 1.5 * math.pi); ctx.close_path()
        elif kw == 'Ellipse':
            v = self.nums(rest); cx, cy, rx = v[:3]; ry = v[3] if len(v) > 3 else rx
            ctx.save(); ctx.translate(cx, cy); ctx.scale(max(rx, 1e-3), max(ry, 1e-3)); ctx.arc(0, 0, 1, 0, 2 * math.pi); ctx.restore()
        elif kw == 'Line':
            x0, y0, x1, y1 = self.nums(rest); ctx.move_to(x0, y0); ctx.line_to(x1, y1)
        elif kw == 'Path':
            self.path(ctx, meter, rest.strip())
        else:
            raise ValueError('shape %s' % kw)

    def paint(self, ctx, meter, mods, bbox):
        fill = stroke = None; sw = 1.0
        for m in mods:
            m = m.strip()
            if m.startswith('Fill Color'): fill = ('c', self.color(m[10:]))
            elif m.startswith('Fill LinearGradient'): fill = ('g', m.split()[-1])
            elif m.startswith('Stroke Color'): stroke = self.color(m[12:])
            elif m.startswith('StrokeWidth'): sw = self.num(m[11:])
        if fill is None: fill = ('c', [1, 1, 1, 1])
        if stroke is None and sw > 0: stroke = [0, 0, 0, 1]
        if fill[0] == 'c':
            ctx.set_source_rgba(*fill[1])
        else:
            spec = self.sub(self.get(meter, fill[1]))
            ang, _, stops = spec.partition('|')
            ang = math.radians(float(ang))
            x0, y0, x1, y1 = bbox
            cx, cy = (x0 + x1) / 2, (y0 + y1) / 2
            L = abs((x1 - x0) / 2 * math.cos(ang)) + abs((y1 - y0) / 2 * math.sin(ang))
            g = cairo.LinearGradient(cx - L * math.cos(ang), cy - L * math.sin(ang), cx + L * math.cos(ang), cy + L * math.sin(ang))
            for st in stops.split('|'):
                c, o = st.split(';')
                g.add_color_stop_rgba(float(o), *self.color(c))
            ctx.set_source(g)
        ctx.fill_preserve()
        if stroke and sw > 0:
            ctx.set_source_rgba(*stroke); ctx.set_line_width(sw); ctx.set_line_cap(cairo.LINE_CAP_ROUND); ctx.set_line_join(cairo.LINE_JOIN_ROUND)
            ctx.stroke_preserve()
        ctx.new_path()

    def draw_shape(self, ctx, m):
        keys = ['Shape'] + ['Shape%d' % i for i in range(2, 200)]
        defs = []
        for k in keys:
            v = self.get(m, k)
            if v is None: break
            defs.append((k, v))
        consumed = set()
        for k, v in defs:
            if v.strip().startswith('Combine'):
                for part in v.split('|'):
                    for name in re.findall(r'Shape\d*', part): consumed.add(name)
        ctx.save(); ctx.translate(self.num(self.get(m, 'X', '0')), self.num(self.get(m, 'Y', '0')))
        for k, v in defs:
            if k in consumed: continue
            if v.strip().startswith('Combine'):
                parts = v.split('|')
                base = parts[0].split()[1]
                bv = dict(defs)[base]
                bparts = bv.split('|')
                ctx.save()
                for p in parts[1:]:
                    op, name = p.split()
                    ov = dict(defs)[name].split('|')[0]
                    self.geom(ctx, m, ov); ctx.clip()
                self.geom(ctx, m, bparts[0])
                ext = ctx.path_extents()
                self.paint(ctx, m, bparts[1:], ext)
                ctx.restore()
                continue
            parts = v.split('|')
            self.geom(ctx, m, parts[0])
            ext = ctx.path_extents()
            self.paint(ctx, m, parts[1:], ext)
        ctx.restore()

    def render(self, out, ss=2):
        self.ss = ss
        W = int(self.num(self.secs['Rainmeter']['SkinWidth'])); H = int(self.num(self.secs['Rainmeter']['SkinHeight']))
        surf = cairo.ImageSurface(cairo.FORMAT_ARGB32, W * ss, H * ss)
        ctx = cairo.Context(surf); ctx.scale(ss, ss)
        texts = []
        for m in self.order:
            sec = self.secs[m]
            if 'Meter' not in sec: continue
            hid = self.hidden.get(m, self.get(m, 'Hidden', '0') == '1')
            if hid: continue
            t = sec['Meter']
            if t == 'Shape':
                # flush texts drawn before this shape (keep z-order)
                if texts: self.flush(surf, texts); texts = []
                self.draw_shape(ctx, m)
            elif t == 'String':
                texts.append(m)
            elif t == 'Roundline':
                if texts: self.flush(surf, texts); texts = []
                x, y = self.num(self.get(m, 'X')), self.num(self.get(m, 'Y')); w, h = self.num(self.get(m, 'W')), self.num(self.get(m, 'H'))
                ms = self.get(m, 'MeasureName')
                val = float(self.over.get(ms, {}).get('Formula', self.secs[ms].get('Formula', '0')))
                st = self.num(self.get(m, 'StartAngle')); rot = self.num(self.get(m, 'RotationAngle'))
                r0, r1 = self.num(self.get(m, 'LineStart')), self.num(self.get(m, 'LineLength'))
                ctx.set_source_rgba(*self.color(self.get(m, 'LineColor')))
                if val > 0:
                    ctx.new_path(); cx, cy = x + w / 2, y + h / 2
                    ctx.arc(cx, cy, r1, st, st + rot * val); ctx.arc_negative(cx, cy, r0, st + rot * val, st); ctx.close_path(); ctx.fill()
        if texts: self.flush(surf, texts)
        surf.flush()
        surf.write_to_png(out)

    def flush(self, surf, names):
        surf.flush()
        buf = surf.get_data()
        W, H = surf.get_width(), surf.get_height()
        img = Image.frombuffer('RGBA', (W, H), bytes(buf), 'raw', 'BGRa', 0, 1).copy()
        layer = Image.new('RGBA', (W, H), (0, 0, 0, 0))
        d = ImageDraw.Draw(layer)
        ss = self.ss
        for m in names:
            text = unchar(self.get(m, 'Text', ''))
            if not text: continue
            f, px = self.font(m)
            col = tuple(int(float(c)) for c in self.sub(self.get(m, 'FontColor', '255,255,255,255')).split(','))
            x, y = self.num(self.get(m, 'X', '0')) * ss, self.num(self.get(m, 'Y', '0')) * ss
            w = self.get(m, 'W'); h = self.get(m, 'H')
            w = self.num(w) * ss if w else None; h = self.num(h) * ss if h else None
            align = self.get(m, 'StringAlign', 'Left')
            clip = self.get(m, 'ClipString', '0')
            lh = px * ss * 1.21
            lines = [text]
            if w and clip == '1':
                lines = [self.ell(text, f, w)]
            elif w and clip == '2':
                maxl = max(1, int((h or 9999) // lh))
                lines = self.wrap(text, f, w, maxl)
            tw = max(f.getlength(l) for l in lines)
            bw = w if w else tw
            bh = lh * len(lines)
            hz = 'L' if align.startswith('Left') else ('R' if align.startswith('Right') else 'C')
            vt = 'C' if align.endswith('Center') and align not in ('Center',) else 'T'
            if align == 'Center': vt = 'T'
            if align == 'CenterCenter': vt = 'C'
            top = y - bh / 2 if vt == 'C' else y
            for i, l in enumerate(lines):
                lwid = f.getlength(l)
                if hz == 'L': lx = x
                elif hz == 'R': lx = x - lwid
                else: lx = x - lwid / 2
                ly = top + i * lh + lh / 2
                tl = Image.new('RGBA', (W, H), (0, 0, 0, 0)); ImageDraw.Draw(tl).text((lx, ly), l, font=f, fill=col, anchor='lm')
                layer.alpha_composite(tl)
                if 'Strikethrough' in (self.get(m, 'InlineSetting', '') or ''):
                    d.line([(lx, ly + px * ss * 0.05), (lx + lwid, ly + px * ss * 0.05)], fill=col, width=max(1, int(1.4 * ss)))
        img = Image.alpha_composite(img, layer)
        data = img.tobytes('raw', 'BGRa')
        surf.get_data()[:] = data
        surf.mark_dirty()

    def ell(self, t, f, w):
        if f.getlength(t) <= w: return t
        while t and f.getlength(t + '...') > w: t = t[:-1]
        return t.rstrip() + '...'

    def wrap(self, t, f, w, maxl):
        words, lines, cur = t.split(), [], ''
        for wd in words:
            tr = (cur + ' ' + wd).strip()
            if f.getlength(tr) <= w: cur = tr
            else: lines.append(cur); cur = wd
        lines.append(cur)
        if len(lines) > maxl:
            lines = lines[:maxl]; lines[-1] = self.ell(lines[-1] + ' …', f, w)
        return lines


if __name__ == '__main__':
    skin = sys.argv[1]; out = sys.argv[2]
    when = datetime.datetime.strptime(sys.argv[3] if len(sys.argv) > 3 else '2026-12-20 22:00', '%Y-%m-%d %H:%M')
    state = sys.argv[4].replace(';', '\n') if len(sys.argv) > 4 else None
    s = Sim(skin, when, state=state, light=int(os.environ.get('LIGHT', '1')))
    for c in os.environ.get('CALLS', '').split(';'):
        if c.strip(): s.call(c)
    s.render(out)
    bad = [l for l in s.log if 'UNKNOWN' in l]
    print('ok', out, bad[:3])
