-- VII Sem Prep – desktop widgets for Rainmeter.
-- One script shared by every skin; the measure's Mode option picks the widget.
-- Data: @Resources\widget-data.json (bundled) or the fresh copy the WebParser measure downloads.

local S = 1            -- size multiplier (#Scale#)
local MODE = 'countdown'
local D = nil          -- parsed widget data
local RES = ''
local SITE = 'https://notmymeritbutbygracedevolpers.github.io/vii-sem-prep/'

------------------------------------------------------------------ JSON
local function json_decode(str)
  local pos = 1
  local function ws() pos = string.find(str, '[^ \t\r\n]', pos) or (#str + 1) end
  local function utf8(cp)
    if cp < 0x80 then return string.char(cp)
    elseif cp < 0x800 then return string.char(0xC0 + math.floor(cp / 0x40), 0x80 + cp % 0x40)
    elseif cp < 0x10000 then return string.char(0xE0 + math.floor(cp / 0x1000), 0x80 + math.floor(cp / 0x40) % 0x40, 0x80 + cp % 0x40)
    else return string.char(0xF0 + math.floor(cp / 0x40000), 0x80 + math.floor(cp / 0x1000) % 0x40, 0x80 + math.floor(cp / 0x40) % 0x40, 0x80 + cp % 0x40) end
  end
  local value
  local function str_()
    pos = pos + 1
    local parts = {}
    while true do
      local s, e = string.find(str, '["\\]', pos)
      if not s then error('unterminated string') end
      table.insert(parts, string.sub(str, pos, s - 1))
      if string.sub(str, s, s) == '"' then pos = s + 1; break end
      local c = string.sub(str, s + 1, s + 1)
      if c == 'u' then
        local cp = tonumber(string.sub(str, s + 2, s + 5), 16)
        pos = s + 6
        if cp >= 0xD800 and cp <= 0xDBFF and string.sub(str, pos, pos + 1) == '\\u' then
          local lo = tonumber(string.sub(str, pos + 2, pos + 5), 16)
          cp = 0x10000 + (cp - 0xD800) * 0x400 + (lo - 0xDC00)
          pos = pos + 6
        end
        table.insert(parts, utf8(cp))
      else
        local map = { n = '\n', t = '\t', r = '\r', b = '\b', f = '\f' }
        table.insert(parts, map[c] or c)
        pos = s + 2
      end
    end
    return table.concat(parts)
  end
  function value()
    ws()
    local c = string.sub(str, pos, pos)
    if c == '{' then
      pos = pos + 1; local o = {}
      ws(); if string.sub(str, pos, pos) == '}' then pos = pos + 1; return o end
      while true do
        ws(); local k = str_(); ws(); pos = pos + 1
        o[k] = value(); ws()
        local d = string.sub(str, pos, pos); pos = pos + 1
        if d == '}' then return o end
      end
    elseif c == '[' then
      pos = pos + 1; local a = {}
      ws(); if string.sub(str, pos, pos) == ']' then pos = pos + 1; return a end
      while true do
        table.insert(a, value()); ws()
        local d = string.sub(str, pos, pos); pos = pos + 1
        if d == ']' then return a end
      end
    elseif c == '"' then return str_()
    elseif string.sub(str, pos, pos + 3) == 'true' then pos = pos + 4; return true
    elseif string.sub(str, pos, pos + 4) == 'false' then pos = pos + 5; return false
    elseif string.sub(str, pos, pos + 3) == 'null' then pos = pos + 4; return nil
    else
      local s, e = string.find(str, '^-?[%d%.eE%+%-]+', pos)
      if not s then error('bad json at ' .. pos) end
      pos = e + 1
      return tonumber(string.sub(str, s, e))
    end
  end
  return value()
end

local function readFile(path)
  local f = io.open(path, 'rb'); if not f then return nil end
  local s = f:read('*a'); f:close(); return s
end

local function loadData()
  local paths = { SKIN:ReplaceVariables('#CURRENTPATH#') .. 'DownloadFile\\widget-data.json', RES .. 'widget-data.json' }
  for _, p in ipairs(paths) do
    local s = readFile(p)
    if s and #s > 1000 then
      local ok, d = pcall(json_decode, s)
      if ok and type(d) == 'table' and d.exams and d.plan then D = d; break end
    end
  end
  if D and D.site then SITE = D.site end
end

------------------------------------------------------------------ state (shared by all skins)
local function stateGet()
  local t = {}
  local s = readFile(RES .. 'state.txt')
  if s then for k, v in string.gmatch(s, '([^=\r\n]+)=([^\r\n]*)') do t[k] = v end end
  return t
end

local function stateSet(changes)
  local t = stateGet()
  for k, v in pairs(changes) do t[k] = v end
  local f = io.open(RES .. 'state.txt', 'wb')
  if not f then return end
  local keys = {}
  for k in pairs(t) do table.insert(keys, k) end
  table.sort(keys)
  for _, k in ipairs(keys) do f:write(k .. '=' .. tostring(t[k]) .. '\n') end
  f:close()
end

------------------------------------------------------------------ dates
local WD = { 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun' }
local MO = { 'Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec' }

local function ymd(iso) return tonumber(string.sub(iso, 1, 4)), tonumber(string.sub(iso, 6, 7)), tonumber(string.sub(iso, 9, 10)) end
local function dayNo(iso) local y, m, d = ymd(iso); return math.floor(os.time({ year = y, month = m, day = d, hour = 12 }) / 86400) end
local function isoOf(n) return os.date('%Y-%m-%d', n * 86400 + 43200) end
local function todayIso() return os.date('%Y-%m-%d') end
local function days(a, b) return dayNo(b) - dayNo(a) end
local function addDays(iso, k) local y, m, d = ymd(iso); return os.date('%Y-%m-%d', os.time({ year = y, month = m, day = d + k, hour = 12 })) end
local function weekday(iso) local y, m, d = ymd(iso); local w = os.date('*t', os.time({ year = y, month = m, day = d, hour = 12 })).wday; return (w + 5) % 7 end -- 0 = Mon
local function dom(iso) return tonumber(string.sub(iso, 9, 10)) end
local function mon(iso) return MO[tonumber(string.sub(iso, 6, 7))] end
local function fmt(iso) return WD[weekday(iso) + 1] .. ', ' .. dom(iso) .. ' ' .. mon(iso) end
local function dm(iso) return dom(iso) .. ' ' .. mon(iso) end
local function minsNow() local t = os.date('*t'); return t.hour * 60 + t.min end

local function short(s)
  if D and D.subjects and D.subjects[s] then return D.subjects[s].short end
  if s == nil or s == '' then return 'Study' end
  return s
end

local function nextEvent()
  local today, m = todayIso(), minsNow()
  local n = { phase = 2, days = 0, today = false, running = false, left = 0, title = 'All done' }
  for _, e in ipairs(D.exams) do
    local dd = days(today, e.date)
    if not (dd < 0 or (dd == 0 and m >= 780)) then n.left = n.left + 1 end
  end
  for _, e in ipairs(D.exams) do
    local dd = days(today, e.date)
    if dd > 0 or (dd == 0 and m < 780) then
      n.phase = 0; n.exam = e; n.days = dd; n.today = dd == 0; n.running = dd == 0 and m >= 600
      n.date = e.date; n.title = short(e.subj)
      return n
    end
  end
  local p = D.practical
  if days(today, p.to) >= 0 then
    local dp = days(today, p.from)
    n.phase = 1; n.date = p.from; n.days = math.max(0, dp); n.today = dp <= 0; n.title = 'Practicals'
  end
  return n
end

local function nextModel()
  if not D.model then return nil end
  local today, m = todayIso(), minsNow()
  for _, e in ipairs(D.model) do
    local dd = days(today, e.date)
    if dd > 0 or (dd == 0 and m < 900) then return e end
  end
  return nil
end

local function dayPlan(iso)
  for i, d in ipairs(D.plan) do if d.date == iso then return d, i end end
  local d = { date = iso, tasks = {} }
  local p = D.practical
  local function t(s, slot, label) return { subj = s, slot = slot, label = label, tids = {} } end
  if iso < D.plan[1].date then
    d.kind = 'prep'; d.title = 'Get ready – plan starts ' .. fmt(D.plan[1].date)
    d.tasks = { t('', 'Today', 'Skim the syllabus units'), t('', 'Today', 'Set up 1-page note sheets'), t('', '21:00', 'Night recall') }
  elseif iso <= p.to then
    d.kind = 'practical'; d.title = iso >= p.from and 'Practical exams' or 'Practical prep'
    d.tasks = { t('OBG', 'Morning', 'Rehearse procedure demos'), t('CHN', 'Afternoon', 'Records & care plans'), t('', 'Evening', 'Viva: definitions + drugs') }
  else
    d.kind = 'done'; d.title = 'Exams complete'
    d.tasks = { t('', 'Today', 'Rest and recharge') }
  end
  return d, 0
end

------------------------------------------------------------------ drawing helpers
local function SK(i) if i == 1 then return 'Shape' end return 'Shape' .. i end
local function n2(x) return string.format('%.2f', x * S) end
local function opt(m, o, v) SKIN:Bang('!SetOption', m, o, v) end
-- Non-ASCII text goes to Rainmeter as character variables ([\xHHHH]), so it
-- shows correctly whatever encoding Rainmeter uses for this Lua call.
local function esc(v)
  return (string.gsub(v, '[\194-\244][\128-\191]*', function(ch)
    local b1 = string.byte(ch, 1)
    local cp, n
    if b1 < 0xE0 then cp, n = b1 % 0x20, 2 elseif b1 < 0xF0 then cp, n = b1 % 0x10, 3 else cp, n = b1 % 0x08, 4 end
    if #ch ~= n then return '?' end
    for i = 2, n do cp = cp * 64 + string.byte(ch, i) % 64 end
    return string.format('[\\x%04X]', cp)
  end))
end
local function txt(m, v) opt(m, 'Text', esc(v or '')) end
local function show(m, on) SKIN:Bang(on and '!ShowMeter' or '!HideMeter', m) end

local function rgba(hex, a)
  local r, g, b = tonumber(string.sub(hex, 2, 3), 16), tonumber(string.sub(hex, 4, 5), 16), tonumber(string.sub(hex, 6, 7), 16)
  return r .. ',' .. g .. ',' .. b .. ',' .. math.floor((a or 1) * 255 + 0.5)
end

local SUBJ = { CHN = '#14B8A6', NR = '#818CF8', OBG = '#F472B6' }
local SUBJD = { CHN = '#0F766E', NR = '#4338CA', OBG = '#BE185D' }
local function sc(s) return SUBJ[s] or '#A78BFA' end
local function sd(s) return SUBJD[s] or '#6D28D9' end

local function ellipse(cx, cy, r, fill) return 'Ellipse ' .. n2(cx) .. ',' .. n2(cy) .. ',' .. n2(r) .. ' | Fill Color ' .. fill .. ' | StrokeWidth 0' end
local function ring(cx, cy, r, color, w) return 'Ellipse ' .. n2(cx) .. ',' .. n2(cy) .. ',' .. n2(r) .. ' | Fill Color 0,0,0,0 | Stroke Color ' .. color .. ' | StrokeWidth ' .. n2(w) end
local function rrect(x, y, w, h, r, fill) return 'Rectangle ' .. n2(x) .. ',' .. n2(y) .. ',' .. n2(math.max(0, w)) .. ',' .. n2(math.max(0, h)) .. ',' .. n2(r) .. ' | Fill ' .. fill .. ' | StrokeWidth 0' end
local NONE = 'Ellipse 0,0,0.01 | Fill Color 0,0,0,0 | StrokeWidth 0'

local function url(route) return '["' .. SITE .. route .. '"]' end

------------------------------------------------------------------ widgets
local W = {}

function W.countdown()
  local today = todayIso()
  local n = nextEvent()
  local label, hero, sub
  if n.phase == 0 then
    if n.today then label = n.running and 'In the exam hall' or 'Exam today'; hero = n.title; sub = '10:00 AM – 1:00 PM'
    else label = n.title .. ' exam in'; hero = n.days .. (n.days == 1 and ' day' or ' days'); sub = fmt(n.date) .. '  ·  10 AM' end
  elseif n.phase == 1 then
    if n.today then label = 'Practical exams'; hero = 'On now'; sub = dm(D.practical.from) .. ' – ' .. dm(D.practical.to)
    else label = 'Practicals in'; hero = n.days .. (n.days == 1 and ' day' or ' days'); sub = fmt(D.practical.from) end
  else label = 'Semester VII'; hero = 'All done'; sub = 'Theory and practicals complete' end
  local nm, model = nextModel(), false
  if nm and (n.phase ~= 0 or nm.date < n.date) then
    local dmn = days(today, nm.date); model = true
    if dmn == 0 then label = 'Model exam today'; hero = short(nm.subj); sub = '1:00 – 3:00 PM  ·  all units'
    else label = 'Model exam · ' .. short(nm.subj) .. ' in'; hero = dmn .. (dmn == 1 and ' day' or ' days'); sub = fmt(nm.date) .. '  ·  1 PM' end
  end
  txt('mLabel', label); txt('mHero', hero); txt('mSub', sub)
  if not model and n.phase ~= 2 and not n.today and n.days > 0 then
    local wk = 0
    for i = 1, n.days - 1 do if weekday(addDays(today, i)) < 5 then wk = wk + 1 end end
    local r2 = 'Final stretch'
    if n.days >= 7 then
      local w, d = math.floor(n.days / 7), n.days % 7
      r2 = w .. (w == 1 and ' week' or ' weeks') .. (d > 0 and (', ' .. d .. (d == 1 and ' day' or ' days')) or '')
    end
    txt('mR1', wk .. (wk == 1 and ' weekday' or ' weekdays')); txt('mR2', r2)
  else txt('mR1', ''); txt('mR2', '') end

  -- dot calendar
  local grid = n.phase ~= 2
  show('mDots', grid); SKIN:Bang(grid and '!ShowMeterGroup' or '!HideMeterGroup', 'Days')
  local startMon = addDays(today, -weekday(today))
  local last = D.exams[#D.exams].date
  if n.phase == 1 or days(today, last) < 7 then last = D.practical.to end
  local rows = math.min(8, math.floor(days(startMon, last) / 7) + 1)
  local x0, x1, top, bottom = 64, 342, 136, 254
  local colW = (x1 - x0) / 7
  local rowH = math.min((bottom - top) / rows, 32)
  local dot = math.min(math.min(colW, rowH) * 0.66, 22)
  local letter = 0
  for r = 0, 7 do
    local mm = 'mM' .. (r + 1)
    if grid and r < rows then txt(mm, dm(addDays(startMon, r * 7))); opt(mm, 'Y', n2(top + rowH * (r + 0.5))); show(mm, true) else show(mm, false) end
  end
  for k = 1, 7 do show('mL' .. k, false) end
  local todayRing, targetRing = NONE, NONE
  for r = 0, 7 do
    for i = 0, 6 do
      local shp = SK((r * 7 + i + 1))
      if not grid or r >= rows then opt('mDots', shp, NONE)
      else
        local d = addDays(startMon, r * 7 + i)
        local cx, cy, rad = x0 + colW * (i + 0.5), top + rowH * (r + 0.5), dot / 2
        local ex
        for _, e in ipairs(D.exams) do if e.date == d then ex = e end end
        local prac = d >= D.practical.from and d <= D.practical.to
        local cmp = (d < today and -1) or (d == today and 0) or 1
        local mx
        for _, e in ipairs(D.model or {}) do if e.date == d then mx = e end end
        if mx and not ex then
          opt('mDots', shp, ellipse(cx, cy, rad, rgba('#C4B5FD', cmp < 0 and 0.45 or 1)))
          letter = letter + 1
          if letter <= 7 then
            local lm = 'mL' .. letter
            txt(lm, 'M'); opt(lm, 'X', n2(cx)); opt(lm, 'Y', n2(cy)); opt(lm, 'FontColor', rgba('#3B0764', 1)); opt(lm, 'FontSize', string.format('%.2f', dot * 0.48 * 0.75 * S)); show(lm, true)
          end
        elseif ex then
          local done = cmp < 0 or (cmp == 0 and n.phase == 0 and ex.subj ~= n.exam.subj)
          opt('mDots', shp, ellipse(cx, cy, rad * 1.12, rgba('#FFD86B', done and 0.45 or 1)))
          letter = letter + 1
          if letter <= 7 then
            local lm = 'mL' .. letter
            txt(lm, ex.subj == 'CHN' and 'C' or (ex.subj == 'NR' and 'N' or 'O'))
            opt(lm, 'X', n2(cx)); opt(lm, 'Y', n2(cy)); opt(lm, 'FontColor', rgba('#7A0E3A', 1)); opt(lm, 'FontSize', string.format('%.2f', dot * 0.5 * 0.75 * S)); show(lm, true)
          end
          if n.phase == 0 and d == n.date then targetRing = ring(cx, cy, rad * 1.12 + 3.2, '255,255,255,255', 1.8) end
        elseif prac then
          opt('mDots', shp, ellipse(cx, cy, rad, rgba('#B8F2D6', cmp < 0 and 0.4 or 1)))
          letter = letter + 1
          if letter <= 7 then
            local lm = 'mL' .. letter
            txt(lm, 'P'); opt(lm, 'X', n2(cx)); opt(lm, 'Y', n2(cy)); opt(lm, 'FontColor', rgba('#065F46', 1)); opt(lm, 'FontSize', string.format('%.2f', dot * 0.48 * 0.75 * S)); show(lm, true)
          end
        elseif cmp < 0 then opt('mDots', shp, ellipse(cx, cy, rad, '255,255,255,41'))
        elseif d > last then opt('mDots', shp, ellipse(cx, cy, rad, '255,255,255,18'))
        else opt('mDots', shp, ellipse(cx, cy, rad, rgba('#FBC9A6', 1))) end
        if cmp == 0 then todayRing = ring(cx, cy, rad + 3.2, '255,255,255,255', 1.8) end
      end
    end
  end
  opt('mDots', 'Shape57', todayRing); opt('mDots', 'Shape58', targetRing)
  opt('mBg', 'LeftMouseUpAction', url('#/home'))
end

local LEVEL = { 'Chill', 'Steady', 'Focused', 'Sweating', 'Go time' }
local SEG = { '#FEF08A', '#FDE047', '#FDBA74', '#FB923C', '#F87171' }
local function level(d) if d > 21 then return 1 elseif d > 14 then return 2 elseif d > 7 then return 3 elseif d > 3 then return 4 else return 5 end end

local function ticks(iso)
  local st = stateGet()
  return { st['tick:' .. iso .. ':1'] == '1', st['tick:' .. iso .. ':2'] == '1', st['tick:' .. iso .. ':3'] == '1' }
end

function W.panic()
  local today = todayIso()
  local n = nextEvent()
  local day, lv = dayPlan(today)
  local num, cap1, cap2, li
  if n.phase == 0 then
    num = n.today and 'Today' or tostring(n.days)
    cap1 = n.today and (n.title .. ' exam') or ((n.days == 1 and 'day to ' or 'days to ') .. n.title)
    cap2 = n.today and '10 AM – 1 PM' or fmt(n.date)
    li = n.today and 5 or level(n.days)
  elseif n.phase == 1 then
    num = n.today and 'Now' or tostring(n.days)
    cap1 = n.today and 'Practical exams' or (n.days == 1 and 'day to practicals' or 'days to practicals')
    cap2 = dm(D.practical.from) .. ' – ' .. dm(D.practical.to); li = n.today and 5 or level(n.days)
  else num = 'Done'; cap1 = 'All exams over'; cap2 = 'Well done'; li = 0 end
  txt('mNum', num); txt('mCap1', cap1); txt('mCap2', cap2)
  for i = 1, 5 do
    opt('mMeter', SK(i), rrect(157 + (i - 1) * 38, 105, 33, 6, 3, 'Color ' .. (i <= li and rgba(SEG[i], 1) or '255,255,255,56')))
  end
  txt('mLevel', li > 0 and LEVEL[li] or '')
  txt('mLeft', n.phase == 0 and (n.left .. ' left') or (n.phase == 1 and 'Practicals' or ''))
  -- hourglass sand
  local span = math.max(1, days(D.start, n.phase == 0 and n.date or D.practical.from))
  local left = 0
  if n.phase ~= 2 then left = math.max(0, math.min(1, n.days / span)) end
  if n.phase == 0 and n.today then left = 0.03 end
  local gx0, gx1, gy0, gy1 = tonumber(SKIN:GetVariable('HgX0')), tonumber(SKIN:GetVariable('HgX1')), tonumber(SKIN:GetVariable('HgY0')), tonumber(SKIN:GetVariable('HgY1'))
  local cx, cy = (gx0 + gx1) / 2, (gy0 + gy1) / 2
  local half = (gy1 - gy0) / 2
  local ys = cy - half * 0.88 * left
  opt('mGlass', 'Shape2', 'Rectangle ' .. n2(gx0) .. ',' .. n2(ys) .. ',' .. n2(gx1 - gx0) .. ',' .. n2(math.max(0.01, cy - ys)) .. ' | Fill LinearGradient Sand | StrokeWidth 0')
  local hb = half * 0.88 * (1 - left) + 2
  local yb = gy1 - hb
  opt('mGlass', 'Heap', n2(gx0 - 2) .. ',' .. n2(gy1 + 2) .. ' | LineTo ' .. n2(gx0 - 2) .. ',' .. n2(yb + hb * 0.35) ..
      ' | CurveTo ' .. n2(gx1 + 2) .. ',' .. n2(yb + hb * 0.35) .. ',' .. n2(cx) .. ',' .. n2(yb - hb * 0.35) ..
      ' | LineTo ' .. n2(gx1 + 2) .. ',' .. n2(gy1 + 2) .. ' | ClosePath 1')
  if left > 0.001 and left < 0.999 then
    opt('mGlass', 'Shape8', 'Line ' .. n2(cx) .. ',' .. n2(cy) .. ',' .. n2(cx) .. ',' .. n2(yb + hb * 0.05) .. ' | Stroke Color 255,207,134,255 | StrokeWidth ' .. n2(2))
  else opt('mGlass', 'Shape8', 'Line 0,0,0,0 | Stroke Color 0,0,0,0 | StrokeWidth 0') end
  -- tasks
  local tk = ticks(today)
  for i = 1, 3 do
    local t = day.tasks[i]
    local cyr = 270 * (0.54 + 0.12 * (i - 0.5))
    if t then
      txt('mT' .. i, t.label)
      opt('mT' .. i, 'FontColor', tk[i] and '255,255,255,140' or '255,255,255,255')
      opt('mT' .. i, 'InlineSetting', tk[i] and 'Strikethrough' or 'None')
      if tk[i] then
        opt('mTick', SK(i), ellipse(167, cyr, 10, rgba('#FCE38A', 1)))
        opt('mTick', SK((i + 3)), 'Path Chk' .. i .. ' | Fill Color 0,0,0,0 | Stroke Color ' .. rgba('#5B3CD4', 1) .. ' | StrokeWidth ' .. n2(2.2) .. ' | StrokeStartCap Round | StrokeEndCap Round | StrokeLineJoin Round')
      else
        opt('mTick', SK(i), ring(167, cyr, 9.1, '255,255,255,217', 1.8))
        opt('mTick', SK((i + 3)), 'Line 0,0,0,0 | Stroke Color 0,0,0,0 | StrokeWidth 0')
      end
      opt('mZone' .. i, 'LeftMouseUpAction', '[!CommandMeasure MeasureScript "Tick(' .. i .. ')"]')
    else
      txt('mT' .. i, ''); opt('mTick', SK(i), NONE); opt('mTick', SK((i + 3)), 'Line 0,0,0,0 | Stroke Color 0,0,0,0 | StrokeWidth 0')
      opt('mZone' .. i, 'LeftMouseUpAction', url('#/level/' .. today))
    end
  end
  txt('mFoot', (lv > 0 and ('Level ' .. lv .. ' · ') or '') .. 'Plan for ' .. fmt(today))
  opt('mBg', 'LeftMouseUpAction', url('#/level/' .. today))
end

function W.timetable()
  local today = todayIso()
  local n = nextEvent()
  local rows = {}
  local nm = nextModel()
  local modelFirst = nm ~= nil and (n.phase ~= 0 or nm.date <= n.date)
  if nm then
    for _, e in ipairs(D.model) do
      local dd = days(today, e.date)
      if dd > 0 or (dd == 0 and minsNow() < 900) then
        local r = { day = tostring(dom(e.date)), wd = string.upper(WD[weekday(e.date) + 1]), name = 'Model · ' .. short(e.subj), meta = 'Revision exam · 1–3 PM · all units' }
        r.next = modelFirst and e == nm; r.done = false
        r.chip = dd == 0 and 'Today' or (dd == 1 and 'Tomorrow' or ('in ' .. dd .. ' d'))
        table.insert(rows, r)
      end
    end
  end
  for _, e in ipairs(D.exams) do
    local dd = days(today, e.date)
    local NAMES = { CHN = 'Comm. Health Nursing II', NR = 'Nursing Research & Stats', OBG = 'Midwifery / OBG I & II' }
    local r = { day = tostring(dom(e.date)), wd = string.upper(WD[weekday(e.date) + 1]), name = NAMES[e.subj] or e.name, meta = e.code }
    r.next = (not modelFirst) and n.phase == 0 and n.exam == e
    r.done = (not r.next) and dd <= 0
    r.chip = r.done and '✓ Done' or (dd == 0 and 'Today' or (dd == 1 and 'Tomorrow' or ('in ' .. dd .. ' d')))
    table.insert(rows, r)
  end
  local p = D.practical
  local dp, de = days(today, p.from), days(today, p.to)
  table.insert(rows, { day = tostring(dom(p.from)), wd = string.upper(WD[weekday(p.from) + 1]), name = 'Practical exams',
    meta = 'CHN II & OBG · ' .. dom(p.from) .. '–' .. dm(p.to), next = n.phase == 1, done = de < 0,
    chip = de < 0 and '✓ Done' or (dp <= 0 and 'On now' or (dp == 1 and 'Tomorrow' or ('in ' .. dp .. ' d'))) })
  for i = 1, 4 do
    local r = rows[i]
    local t = 46 + (i - 1) * 53
    local cy = t + 23.5
    local a = r.done and 0.5 or 1
    opt('mRows', SK(i), rrect(12, t, 336, 47, 16, r.next and 'LinearGradient Hot' or ('Color 255,255,255,' .. (r.done and 10 or 20))))
    opt('mRows', SK((i + 4)), rrect(18, t + 5, 42, 37, 11, 'Color 255,255,255,' .. math.floor((r.next and 0.22 or (0.1 * a + 0.02)) * 255)))
    txt('mDay' .. i, r.day); opt('mDay' .. i, 'FontColor', '255,255,255,' .. math.floor(255 * a))
    txt('mWd' .. i, r.wd); opt('mWd' .. i, 'FontColor', '255,255,255,' .. math.floor(190 * a))
    txt('mName' .. i, r.name); opt('mName' .. i, 'FontColor', '255,255,255,' .. math.floor(255 * a))
    txt('mMeta' .. i, r.meta); opt('mMeta' .. i, 'FontColor', '255,255,255,' .. math.floor(153 * a))
    txt('mChip' .. i, r.chip); opt('mChip' .. i, 'FontColor', r.done and rgba('#6EE7B7', 1) or '255,255,255,255')
    SKIN:Bang('!UpdateMeter', 'mChip' .. i)
    local cw = SKIN:GetMeter('mChip' .. i):GetW() / S + 20
    if cw < 40 then cw = 6.6 * string.len(r.chip) + 20 end
    opt('mRows', SK((i + 8)), rrect(342 - cw, cy - 12, cw, 24, 12, 'Color 255,255,255,' .. (r.next and 61 or 26)))
    opt('mChip' .. i, 'X', n2(342 - cw / 2))
    opt('mName' .. i, 'W', n2(342 - cw - 8 - 72)); opt('mMeta' .. i, 'W', n2(342 - cw - 8 - 72))
  end
  opt('mBg', 'LeftMouseUpAction', url('#/mocks'))
end

function W.today()
  local today = todayIso()
  local day, lv = dayPlan(today)
  local theme = SKIN:GetMeasure('MeasureTheme')
  local dk = theme and theme:GetValue() == 0
  local ink, muted, accent = dk and '#F5F3FF' or '#1E1B3A', dk and '#A9A5C9' or '#6B6789', dk and '#C4B5FD' or '#6D28D9'
  opt('mBg', 'Shape', 'Rectangle 0,0,' .. n2(360) .. ',' .. n2(270) .. ',' .. n2(22) .. ' | Fill LinearGradient ' .. (dk and 'BgDark' or 'BgLight') .. ' | StrokeWidth 0')
  local tk = ticks(today)
  local total, done = math.min(3, #day.tasks), 0
  for i = 1, total do if tk[i] then done = done + 1 end end
  txt('mKick', string.upper((lv > 0 and ('Level ' .. lv .. ' · ') or '') .. fmt(today))); opt('mKick', 'FontColor', rgba(accent, 1))
  local title = string.gsub(string.gsub(day.title, 'First pass – ', ''), ' & make 1%-page notes', ' + 1-page notes')
  title = string.upper(string.sub(title, 1, 1)) .. string.sub(title, 2)
  txt('mTitle', title); opt('mTitle', 'FontColor', rgba(ink, 1))
  opt('mRingTrack', 'Shape', ring(322, 40, 17, rgba(accent, 0.16), 4.5))
  opt('MeasureRing', 'Formula', tostring(total > 0 and done / total or 0)); SKIN:Bang('!UpdateMeasure', 'MeasureRing')
  opt('mRing', 'LineColor', rgba((done == total and total > 0) and '#10B981' or accent, 1))
  txt('mRingTxt', done .. '/' .. total); opt('mRingTxt', 'FontColor', rgba(ink, 1))
  for i = 1, 3 do
    local t = day.tasks[i]
    local top = 270 * (0.34 + 0.2 * (i - 1)) + 3
    local cy = top + 24
    if t then
      local c, d2 = sc(t.subj), (dk and sc(t.subj) or sd(t.subj))
      opt('mRows', SK(i), rrect(14, top, 332, 48, 14, 'Color ' .. rgba(c, dk and 0.17 or 0.13)))
      opt('mRows', SK((i + 3)), rrect(14, top + 8, 4, 32, 2, 'Color ' .. rgba(d2, 1)))
      if tk[i] then
        opt('mRows', SK((i + 6)), ellipse(327, cy, 11, rgba(d2, 1)))
        opt('mRows', SK((i + 9)), 'Path Chk' .. i .. ' | Fill Color 0,0,0,0 | Stroke Color 255,255,255,255 | StrokeWidth ' .. n2(2.2) .. ' | StrokeStartCap Round | StrokeEndCap Round | StrokeLineJoin Round')
      else
        opt('mRows', SK((i + 6)), ring(327, cy, 10, rgba(d2, 1), 2))
        opt('mRows', SK((i + 9)), 'Line 0,0,0,0 | Stroke Color 0,0,0,0 | StrokeWidth 0')
      end
      local meta = (t.slot or '') .. ((t.subj and t.subj ~= '') and (' · ' .. short(t.subj)) or '') .. ((t.tids and #t.tids > 1) and (' · +' .. (#t.tids - 1) .. ' more') or '')
      txt('mMeta' .. i, meta); opt('mMeta' .. i, 'FontColor', rgba(d2, 1))
      txt('mLab' .. i, t.label); opt('mLab' .. i, 'FontColor', rgba(tk[i] and muted or ink, 1))
      opt('mLab' .. i, 'InlineSetting', tk[i] and 'Strikethrough' or 'None')
      opt('mZone' .. i, 'LeftMouseUpAction', '[!CommandMeasure MeasureScript "Tick(' .. i .. ')"]')
    else
      for _, k in ipairs({ i, i + 3, i + 6 }) do opt('mRows', SK(k), NONE) end
      opt('mRows', SK((i + 9)), 'Line 0,0,0,0 | Stroke Color 0,0,0,0 | StrokeWidth 0')
      txt('mMeta' .. i, ''); txt('mLab' .. i, '')
      opt('mZone' .. i, 'LeftMouseUpAction', url('#/level/' .. today))
    end
  end
  opt('mBg', 'LeftMouseUpAction', url('#/level/' .. today))
end

local function focusSubject()
  local n = nextEvent()
  if n.phase == 0 and n.days <= 3 then return n.exam.subj end
  return nil
end

local function pick(list, key)
  local st = stateGet()
  local today = todayIso()
  local pos
  if st[key .. 'Day'] ~= today then
    pos = (dayNo(today) * (key == 'pyq' and 7 or 13)) % math.max(1, #list)
    stateSet({ [key .. 'Day'] = today, [key] = pos, flip = '0' })
  else pos = (tonumber(st[key]) or 0) % math.max(1, #list) end
  return pos
end

local function chip(meter, shape, x, cy, text, fill, ink)
  txt(meter, text); opt(meter, 'FontColor', ink); opt(meter, 'X', n2(x + 8))
  SKIN:Bang('!UpdateMeter', meter)
  local w = SKIN:GetMeter(meter):GetW() / S
  if w < 4 then w = 6.4 * string.len(text) end
  w = w + 16
  opt('mChips', shape, fill(x, cy - 11, w, 22))
  return x + w
end

function W.pyq()
  local fs = focusSubject()
  local list = {}
  for _, q in ipairs(D.pyq) do if fs == nil or q.s == fs then table.insert(list, q) end end
  if #list == 0 then list = D.pyq end
  local pos = pick(list, 'pyq')
  local q = list[pos + 1]
  txt('mAsked', 'Asked ' .. q.c .. '×')
  local x = 18
  x = chip('mC1', 'Shape', x, 48, short(q.s), function(a, b, w, h) return rrect(a, b, w, h, 11, 'Color ' .. rgba(sc(q.s), 0.25)) end, rgba(sc(q.s), 1)) + 6
  local cat = q.cat .. ' · ' .. q.m .. (q.m == 1 and ' mark' or ' marks')
  x = chip('mC2', 'Shape2', x, 48, cat, function(a, b, w, h) return 'Rectangle ' .. n2(a + 0.6) .. ',' .. n2(b + 0.6) .. ',' .. n2(w - 1.2) .. ',' .. n2(h - 1.2) .. ',' .. n2(10.4) .. ' | Fill Color 0,0,0,0 | Stroke Color 255,255,255,64 | StrokeWidth ' .. n2(1.2) end, '255,255,255,217') + 6
  if q.dr == 1 and x + 80 < 342 then
    chip('mC3', 'Shape3', x, 48, 'DRMGR-ERI', function(a, b, w, h) return 'Rectangle ' .. n2(a + 0.6) .. ',' .. n2(b + 0.6) .. ',' .. n2(w - 1.2) .. ',' .. n2(h - 1.2) .. ',' .. n2(10.4) .. ' | Fill Color 0,0,0,0 | Stroke Color 52,211,153,128 | StrokeWidth ' .. n2(1.2) end, rgba('#6EE7B7', 1))
    show('mC3', true)
  else show('mC3', false); opt('mChips', 'Shape3', NONE) end
  txt('mQ', q.q)
  txt('mKick', 'Most-asked PYQ  ·  ' .. (pos + 1) .. '/' .. #list)
  opt('mBg', 'LeftMouseUpAction', url('#/topic/' .. q.tid .. '/pyq'))
  opt('mBtnA', 'LeftMouseUpAction', url('#/topic/' .. q.tid)); opt('mBtnAT', 'LeftMouseUpAction', url('#/topic/' .. q.tid))
  opt('mQ', 'LeftMouseUpAction', url('#/topic/' .. q.tid .. '/pyq'))
end

function W.card()
  local fs = focusSubject()
  local list = {}
  for _, c in ipairs(D.cards) do if fs == nil or c.s == fs then table.insert(list, c) end end
  if #list == 0 then list = D.cards end
  local pos = pick(list, 'card')
  local k = list[pos + 1]
  local back = stateGet().flip == '1'
  chip('mC1', 'Shape', 18, 24, k.kind .. ' · ' .. short(k.s), function(a, b, w, h) return rrect(a, b, w, h, 11, 'Color 255,255,255,56') end, '255,255,255,255')
  txt('mPos', back and 'Answer' or ((pos + 1) .. ' / ' .. #list))
  txt('mQ', k.f); show('mQ', not back)
  txt('mA', k.b); show('mA', back); show('mPanel', back)
  txt('mBtnAT', back and 'Hide answer' or 'Show answer')
end

function W.focus()
  local st = stateGet()
  local today = todayIso()
  local count = tonumber(st.focusCount) or 0
  if st.focusDay ~= today then count = 0; stateSet({ focusDay = today, focusCount = 0 }) end
  local fend, flen = tonumber(st.focusEnd) or 0, tonumber(st.focusLen) or 25
  local now = os.time()
  if fend > 0 and now >= fend then
    if flen >= 25 then count = count + 1 end
    stateSet({ focusEnd = 0, focusCount = count })
    fend = 0
    SKIN:Bang('!Play', RES .. 'Sounds\\done.wav')
  end
  local running = fend > 0
  local remain = running and (fend - now) or 25 * 60
  txt('mTime', string.format('%02d:%02d', math.floor(remain / 60), remain % 60))
  txt('mTitle', running and 'Focusing' or 'Focus')
  txt('mSub', running and ('Ends ' .. os.date('%I:%M %p', fend):gsub('^0', '')) or (count == 0 and 'No sessions yet today' or (count .. (count == 1 and ' session' or ' sessions') .. ' today')))
  for i = 1, 6 do
    opt('mDots', SK(i), i <= math.min(count, 6) and ellipse(174 - (6 - i) * 11, 24, 3.5, rgba('#99F6E4', 1)) or ring(174 - (6 - i) * 11, 24, 3.5, '255,255,255,102', 1.2))
  end
  opt('mPlate', 'Shape', rrect(12, 66.6, 166, 56.8, 18, 'Color 255,255,255,' .. (running and 33 or 20)))
  local labels = { '25m', '50m', running and 'Stop' or '5m' }
  local lens = { 25, 50, 5 }
  for i = 1, 3 do
    local x = 16 + (i - 1) * 54.67
    local stop = i == 3 and running
    local on = (not stop) and running and flen == lens[i]
    local first = (not running) and i == 1
    local shape, ink
    if stop then shape = 'Rectangle ' .. n2(x + 0.75) .. ',' .. n2(136.45) .. ',' .. n2(47.17) .. ',' .. n2(38.5) .. ',' .. n2(19.25) .. ' | Fill Color 0,0,0,0 | Stroke Color ' .. rgba('#FCA5A5', 1) .. ' | StrokeWidth ' .. n2(1.5); ink = rgba('#FECACA', 1)
    elseif on then shape = rrect(x, 135.7, 48.67, 40, 20, 'Color ' .. rgba('#99F6E4', 1)); ink = rgba('#064E3B', 1)
    elseif first then shape = rrect(x, 135.7, 48.67, 40, 20, 'Color 255,255,255,255'); ink = rgba('#064E3B', 1)
    else shape = 'Rectangle ' .. n2(x + 0.75) .. ',' .. n2(136.45) .. ',' .. n2(47.17) .. ',' .. n2(38.5) .. ',' .. n2(19.25) .. ' | Fill Color 0,0,0,0 | Stroke Color 255,255,255,' .. (running and 89 or 140) .. ' | StrokeWidth ' .. n2(1.5); ink = '255,255,255,255' end
    opt('mBtns', SK(i), shape)
    txt('mB' .. i, labels[i]); opt('mB' .. i, 'FontColor', ink)
    opt('mB' .. i, 'LeftMouseUpAction', stop and '[!CommandMeasure MeasureScript "Stop()"]' or ('[!CommandMeasure MeasureScript "Start(' .. lens[i] .. ')"]'))
  end
end

------------------------------------------------------------------ entry points
local function draw()
  if not D then
    if MODE ~= 'focus' then return end
  end
  local f = W[MODE]
  if f then
    local ok, err = pcall(f)
    if not ok then print('VII widgets (' .. MODE .. '): ' .. tostring(err)) end
  end
  SKIN:Bang('!UpdateMeter', '*'); SKIN:Bang('!Redraw')
end

function Initialize()
  MODE = SELF:GetOption('Mode', 'countdown')
  RES = SKIN:ReplaceVariables('#@#')
  S = tonumber(SKIN:GetVariable('Scale', '1')) or 1
  if MODE ~= 'focus' then loadData() end
end

local lastMinute = ''
function Update()
  local m = os.date('%Y-%m-%d %H:%M')
  if MODE == 'focus' or m ~= lastMinute then lastMinute = m; draw() end
  return 0
end

function Reload() loadData(); draw() end

function Tick(i)
  local iso = todayIso()
  local k = 'tick:' .. iso .. ':' .. i
  stateSet({ [k] = (stateGet()[k] == '1') and '0' or '1' })
  draw()
  SKIN:Bang('!CommandMeasure', 'MeasureScript', 'Redraw()', 'VIISemPrep\\Today')
  SKIN:Bang('!CommandMeasure', 'MeasureScript', 'Redraw()', 'VIISemPrep\\PanicMeter')
end

function Redraw() draw() end

function Next()
  local key = MODE == 'pyq' and 'pyq' or 'card'
  local st = stateGet()
  stateSet({ [key] = (tonumber(st[key]) or 0) + 1, [key .. 'Day'] = todayIso(), flip = '0' })
  draw()
end

function Flip()
  stateSet({ flip = stateGet().flip == '1' and '0' or '1' })
  draw()
end

function Start(m)
  stateSet({ focusEnd = os.time() + m * 60, focusLen = m })
  draw()
end

function Stop()
  stateSet({ focusEnd = 0 })
  draw()
end
