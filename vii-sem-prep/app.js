/* VII Sem UE Prep – single-page study app (no build step, works offline as a PWA). */
(function () {
  'use strict';
  const D = window.DATA;
  const SUBJ = ['OBG', 'CHN', 'NR'];
  const SHORT = { OBG: 'OBG', CHN: 'CHN II', NR: 'NR&S' };
  const CATS = [['ESSAY', 'Long essays (10–20 marks)'], ['SN', 'Short notes (4–8 marks)'], ['SA', 'Short answers (2–3 marks)'], ['MCQ', 'MCQ / one-word (1 mark)'], ['UNK', 'Other']];
  const CATSHORT = { ESSAY: 'Essay', SN: 'Short note', SA: 'Short answer', MCQ: 'MCQ', UNK: 'Other' };
  const KEY = 'vii-prep-v1';
  const app = document.getElementById('app');
  let tick = null;

  /* ---------- state ---------- */
  function blank() { return { checks: {}, topics: {}, mocks: {}, timers: {}, settings: { theme: 'auto', exam: '' } }; }
  let S;
  try { S = Object.assign(blank(), JSON.parse(localStorage.getItem(KEY) || '{}')); } catch (e) { S = blank(); }
  S.settings = Object.assign(blank().settings, S.settings || {});
  function save() { try { localStorage.setItem(KEY, JSON.stringify(S)); } catch (e) { toast('Could not save progress on this browser'); } }

  /* ---------- helpers ---------- */
  const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const pad = n => String(n).padStart(2, '0');
  const iso = d => d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate());
  const parse = s => { const [y, m, d] = s.split('-').map(Number); return new Date(y, m - 1, d); };
  const today = () => iso(new Date());
  const addDays = (s, n) => { const d = parse(s); d.setDate(d.getDate() + n); return iso(d); };
  const diffDays = (a, b) => Math.round((parse(b) - parse(a)) / 864e5);
  const fmtDate = (s, o) => parse(s).toLocaleDateString('en-IN', o || { weekday: 'short', day: 'numeric', month: 'short' });
  const T = id => { if (!id) return null; const s = id.split('-')[0]; return D.subjects[s] && D.subjects[s].topics[id]; };
  const examDate = () => S.settings.exam || D.exam;
  const starHtml = st => st && st !== '·' ? `<span class="stars" title="priority">${st}</span>` : '<span class="muted small">·</span>';
  const chipS = s => `<span class="chip s-${s}">${esc(SHORT[s])}</span>`;
  const phaseChip = p => `<span class="chip ph${p}">${['', 'Phase 1 · First pass', 'Phase 2 · Answer writing', 'Phase 3 · Mocks & revision'][p]}</span>`;
  function toast(m) { const t = document.getElementById('toast'); t.textContent = m; t.classList.add('on'); clearTimeout(t._h); t._h = setTimeout(() => t.classList.remove('on'), 1800); }

  /* ---------- topic status & spaced revision (1-3-7) ---------- */
  const tstate = id => S.topics[id] || (S.topics[id] = {});
  const learned = id => !!(S.topics[id] && S.topics[id].learned);
  function status(id) { const t = S.topics[id]; if (!t || !t.learned) return ''; return (t.rev || []).length ? 'revised' : 'learned'; }
  function nextDue(id) {
    const t = S.topics[id]; if (!t || !t.learned) return null;
    const r = (t.rev || []).length; if (r >= 3) return null;
    return addDays(t.learned, [1, 3, 7][r]);
  }
  function setLearned(id, on) {
    const t = tstate(id);
    if (on) { t.learned = t.learned || today(); } else { delete t.learned; t.rev = []; }
    save();
  }
  function markRevised(id) { const t = tstate(id); if (!t.learned) t.learned = today(); (t.rev = t.rev || []).push(today()); save(); }

  /* ---------- plan progress ---------- */
  function dayItems(day) {
    const items = [];
    if (day.kind === 'study') day.blocks.forEach(b => b.topics.forEach(id => items.push({ type: 'topic', id })));
    if (day.kind === 'answer') day.blocks.forEach((b, bi) => {
      b.essays.forEach((q, i) => items.push({ type: 'chk', key: `w:${day.date}:${bi}:e${i}` }));
      b.notes.forEach((q, i) => items.push({ type: 'chk', key: `w:${day.date}:${bi}:n${i}` }));
      if (b.extra) items.push({ type: 'chk', key: `w:${day.date}:${bi}:x` });
    });
    if (day.kind === 'mock') items.push({ type: 'mock', id: day.mock });
    if (day.kind === 'review' || day.kind === 'revision') items.push({ type: 'chk', key: `d:${day.date}:main` });
    items.push({ type: 'chk', key: `d:${day.date}:recall` });
    return items;
  }
  function itemDone(it) {
    if (it.type === 'topic') return learned(it.id);
    if (it.type === 'mock') return !!(S.mocks[it.id] && S.mocks[it.id].done);
    return !!S.checks[it.key];
  }
  function dayPct(day) { const it = dayItems(day); return it.length ? it.filter(itemDone).length / it.length : 0; }
  function planIndex(date) { return D.plan.findIndex(d => d.date === date); }
  function currentDay() {
    const t = today();
    if (t < D.plan[0].date) return { day: D.plan[0], mode: 'before' };
    const i = planIndex(t);
    if (i >= 0) return { day: D.plan[i], mode: 'on' };
    return { day: null, mode: 'after' };
  }
  function streak() {
    let n = 0, d = today();
    const ok = dt => { const i = planIndex(dt); return i >= 0 && dayPct(D.plan[i]) >= 0.5; };
    if (!ok(d)) d = addDays(d, -1);
    while (ok(d)) { n++; d = addDays(d, -1); }
    return n;
  }
  function topicDay(id) { const d = D.plan.find(p => p.kind === 'study' && p.blocks.some(b => b.topics.includes(id))); return d ? d.date : null; }
  function allTopicIds(s) { return Object.keys(D.subjects[s].topics).filter(id => !D.subjects[s].topics[id].unit.startsWith('Unclassified')); }

  /* ---------- header ---------- */
  function header() {
    const left = Math.max(0, diffDays(today(), examDate()));
    const done = D.plan.filter(d => dayPct(d) >= 0.999).length;
    document.getElementById('topStats').innerHTML =
      `<span class="pill" title="Days to exam">⏳ ${left} d</span><span class="pill" title="Study streak">🔥 ${streak()}</span><span class="pill" title="Plan days completed">✓ ${done}/${D.plan.length}</span>`;
  }

  /* ---------- views ---------- */
  function topicLine(id, withChk, dateKey) {
    const t = T(id); if (!t) return '';
    const st = status(id);
    const meta = t.n ? `${t.n}× asked${t.e ? ` · ${t.e} essay` : ''}${t.dr ? ` · DRMGR ${t.dr}` : ''}` : 'in syllabus · not asked yet';
    const box = withChk ? `<input type="checkbox" data-topic="${id}" ${learned(id) ? 'checked' : ''} aria-label="Mark learned">` : `<span class="dot ${st}"></span>`;
    return `<label class="chk ${learned(id) && withChk ? 'done' : ''}">${box}<span class="txt">${starHtml(t.star)} <a href="#/topic/${id}">${esc(t.name)}</a><br><span class="muted small">${meta}</span></span></label>`;
  }
  function chkLine(key, html) {
    return `<label class="chk ${S.checks[key] ? 'done' : ''}"><input type="checkbox" data-key="${key}" ${S.checks[key] ? 'checked' : ''}><span class="txt">${html}</span></label>`;
  }
  function qLink(q) { return q.tid && T(q.tid) ? ` <a class="small" href="#/topic/${q.tid}">→ topic</a>` : ''; }

  function dayCard(day) {
    const idx = planIndex(day.date) + 1;
    const pct = Math.round(dayPct(day) * 100);
    let h = `<div class="card"><div class="row between"><div><h2 style="margin:0">Day ${idx} · ${fmtDate(day.date, { weekday: 'long', day: 'numeric', month: 'long' })}</h2>
      <div class="row" style="margin-top:.3rem">${phaseChip(day.phase)}<span class="muted small">${esc(day.title)}</span></div></div>
      <div style="min-width:120px"><div class="small muted" style="text-align:right">${pct}% done</div><div class="bar"><i style="width:${pct}%"></i></div></div></div>`;
    if (day.note) h += `<p class="small" style="margin:.6rem 0 0">${esc(day.note)}</p>`;
    if (day.kind === 'study') {
      day.blocks.forEach(b => {
        const done = b.topics.length && b.topics.every(learned);
        h += `<div class="block s-${b.subj} ${done ? 'done' : ''}"><div class="row between"><div class="row">${chipS(b.subj)}<span class="small muted">Block ${esc(b.slot)}</span></div></div>`;
        h += b.topics.length ? b.topics.map(id => topicLine(id, true)).join('') : `<p class="small muted" style="margin:.4rem 0 0">Catch-up slot – finish anything left from earlier days (see “Still pending” below) or revise yesterday's topics.</p>`;
        h += `</div>`;
      });
      h += `<p class="small muted">Tick a topic when you have read it and made your 1-page note. It then comes back for revision after 1, 3 and 7 days.</p>`;
    }
    if (day.kind === 'answer') {
      day.blocks.forEach((b, bi) => {
        h += `<div class="block s-${b.subj}"><div class="row">${chipS(b.subj)}<span class="small muted">Block ${esc(b.slot)} · write in exam format</span></div>`;
        b.essays.forEach((q, i) => h += chkLine(`w:${day.date}:${bi}:e${i}`, `<b>Essay:</b> ${esc(q.t)}${q.n > 1 ? `<span class="rep">×${q.n}</span>` : ''}${qLink(q)}`));
        b.notes.forEach((q, i) => h += chkLine(`w:${day.date}:${bi}:n${i}`, `Short note: ${esc(q.t)}${q.n > 1 ? `<span class="rep">×${q.n}</span>` : ''}${qLink(q)}`));
        if (b.extra) h += chkLine(`w:${day.date}:${bi}:x`, esc(b.extra));
        h += `</div>`;
      });
      h += `<p class="small muted">Format: definition → introduction → classification / flow chart or table → explanation → nursing role / management → conclusion. About 25–30 min per essay, 8 min per short note.</p>`;
    }
    if (day.kind === 'mock') {
      const m = D.mocks[day.mock], r = S.mocks[day.mock];
      h += `<div class="block s-${m.subj}"><div class="row">${chipS(m.subj)}<b>${esc(m.title)}</b></div><p class="small" style="margin:.4rem 0">3 hours · 75 marks · DRMGR-ERI pattern${r && r.done ? ` · <b>done${r.score != null && r.score !== '' ? `, scored ${esc(r.score)}/75` : ''}</b>` : ''}</p><a class="btn pri" href="#/mock/${day.mock}">Open mock paper & timer</a></div>`;
    }
    if (day.kind === 'review' || day.kind === 'revision') h += `<div class="block">${chkLine(`d:${day.date}:main`, '<b>Done:</b> ' + esc(day.title))}</div>`;
    h += `<div class="block">${chkLine(`d:${day.date}:recall`, '<b>Night recall (10–30 min):</b> close the book, write today\'s key points from memory, mark what you missed.')}</div>`;
    const prev = D.plan[planIndex(day.date) - 1], next = D.plan[planIndex(day.date) + 1];
    h += `<div class="row between" style="margin-top:.6rem">${prev ? `<a class="btn sm" href="#/day/${prev.date}">← ${fmtDate(prev.date)}</a>` : '<span></span>'}${next ? `<a class="btn sm" href="#/day/${next.date}">${fmtDate(next.date)} →</a>` : ''}</div></div>`;
    return h;
  }

  function revisionCard() {
    const t = today(), due = [];
    Object.keys(S.topics).forEach(id => { const d = nextDue(id); if (d && d <= t && T(id)) due.push([id, d]); });
    due.sort((a, b) => a[1] < b[1] ? -1 : 1);
    let h = `<div class="card"><h2 style="margin-top:0">🔁 Revision due today <span class="muted small">(${due.length})</span></h2>`;
    if (!due.length) h += `<p class="muted small" style="margin:0">Nothing due. Topics you tick as learned come back here after 1, 3 and 7 days.</p>`;
    else h += `<ul class="list">` + due.slice(0, 25).map(([id, d]) => {
      const tp = T(id), r = (S.topics[id].rev || []).length;
      return `<li class="row between"><span>${chipS(id.split('-')[0])} <a href="#/topic/${id}">${esc(tp.name)}</a> <span class="muted small">· revision ${r + 1} of 3${d < t ? ' · overdue' : ''}</span></span><button class="btn sm ok" data-act="rev" data-id="${id}">✓ Revised</button></li>`;
    }).join('') + `</ul>`;
    return h + `</div>`;
  }

  function pendingCard() {
    const t = today(), pend = [];
    D.plan.forEach(d => { if (d.kind === 'study' && d.date < t) d.blocks.forEach(b => b.topics.forEach(id => { if (!learned(id)) pend.push([id, d.date]); })); });
    if (!pend.length) return '';
    return `<div class="card"><h2 style="margin-top:0">⏮ Still pending from earlier days <span class="muted small">(${pend.length})</span></h2><p class="small muted" style="margin-top:0">Fit these into Sunday reviews or catch-up slots. ★★★ ones first.</p>` +
      pend.sort((a, b) => (T(b[0]).star || '').length - (T(a[0]).star || '').length).slice(0, 12).map(([id, dt]) => topicLine(id, true) + `<div class="small muted" style="margin:-.2rem 0 .3rem 1.7rem">planned ${fmtDate(dt)}</div>`).join('') +
      (pend.length > 12 ? `<p class="small muted">+ ${pend.length - 12} more – see the Plan tab.</p>` : '') + `</div>`;
  }

  function vToday() {
    const c = currentDay();
    let h = '';
    const left = diffDays(today(), examDate());
    h += `<div class="card hero"><div><div class="muted small">${fmtDate(today(), { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' })}</div>
      <h1 style="margin:.2rem 0">${c.mode === 'before' ? 'Your plan starts on ' + fmtDate(D.plan[0].date) : c.mode === 'after' ? 'Exam time – all the best!' : 'Today\'s plan'}</h1>
      <div class="small muted">CHN II · NR&amp;S · Midwifery/OBG I &amp; II</div></div>
      <div class="row" style="gap:1.2rem"><div><div class="big">${Math.max(0, left)}</div><div class="small muted">days to exam</div></div><div><div class="big">${streak()}</div><div class="small muted">day streak</div></div></div></div>`;
    if (c.mode === 'after') {
      h += `<div class="card"><h2 style="margin-top:0">Between papers</h2><p>Day before each paper: your 1-page notes + the <a href="#/drmgr/OBG">DRMGR questions</a> of that subject + the <a href="#/likely/OBG">most-likely lists</a>. Morning of the exam: formula sheet and flow charts only. Sleep well.</p></div>`;
      h += revisionCard();
    } else {
      h += dayCard(c.day) + revisionCard() + pendingCard();
    }
    return h;
  }

  function vPlan() {
    const t = today();
    const done = D.plan.filter(d => dayPct(d) >= 0.999).length;
    const avg = Math.round(D.plan.reduce((a, d) => a + dayPct(d), 0) / D.plan.length * 100);
    let h = `<div class="card"><div class="row between"><h1 style="margin:0">37-day plan</h1><span class="muted small">${done} days complete · ${avg}% of all tasks</span></div><div class="bar" style="margin-top:.6rem"><i style="width:${avg}%"></i></div>
      <p class="small muted" style="margin-bottom:0">Daily blocks: A 07:00–09:30 OBG · B 11:00–13:30 CHN II · C 16:00–18:00 NR&amp;S · Night recall 21:00. Shift the times to suit you; keep the order and the amount. Sundays in Phase 1 are review days.</p></div>`;
    [1, 2, 3].forEach(p => {
      const days = D.plan.filter(d => d.phase === p);
      const desc = { 1: 'Cover every syllabus topic once, unit by unit (12 Dec – 1 Jan)', 2: 'Write model answers for the most-likely questions + revise ★★★/★★ (2 – 11 Jan)', 3: 'Timed full mocks, weak topics, rest (12 – 17 Jan)' }[p];
      h += `<div class="card"><div class="row">${phaseChip(p)}<span class="small muted">${desc}</span></div><div class="daylist">`;
      days.forEach(d => {
        const pc = Math.round(dayPct(d) * 100), dt = parse(d.date);
        let sum = '';
        if (d.kind === 'study') sum = d.blocks.map(b => `${SHORT[b.subj]}: ${b.topics.map(id => T(id).name.split(' (')[0].split(' – ')[0]).join(', ') || 'catch-up'}`).join('  ·  ');
        else if (d.kind === 'answer') sum = d.blocks.map(b => `${SHORT[b.subj]}: ${b.essays.length} essay${b.essays.length !== 1 ? 's' : ''} + ${b.notes.length} notes`).join(' · ');
        else sum = d.kind === 'mock' ? d.title.replace('Full mock – ', '') : (d.note || '');
        h += `<a class="day ${d.date === t ? 'today' : ''}" href="#/day/${d.date}"><div class="dt"><b>${dt.getDate()}</b><span>${dt.toLocaleDateString('en-IN', { month: 'short' })} · ${dt.toLocaleDateString('en-IN', { weekday: 'short' })}</span></div>
          <div class="info"><div><b>Day ${planIndex(d.date) + 1} · ${esc({ study: 'First pass', review: 'Weekly review', answer: 'Answer writing', mock: 'Full mock', revision: d.title }[d.kind] || d.title)}</b>${d.date === t ? ' <span class="chip ph1">today</span>' : ''}</div><div class="small muted">${esc(sum)}</div><div class="bar" style="margin-top:.3rem;height:5px"><i style="width:${pc}%"></i></div></div><div class="pct">${pc}%</div></a>`;
      });
      h += `</div></div>`;
    });
    h += `<div class="card"><h2 style="margin-top:0">Exam timetable out?</h2><p class="small" style="margin:0">Keep this order, but make sure the subject of your <b>first</b> paper is the one you revise on 16–17 Jan. You can change the countdown date under <a href="#/progress">Progress → Settings</a>.</p></div>`;
    return h;
  }

  function vDay(date) {
    const i = planIndex(date);
    if (i < 0) return `<div class="card empty">No plan for that date. <a href="#/plan">Back to plan</a></div>`;
    return `<div class="crumbs"><a href="#/plan">Plan</a> › Day ${i + 1}</div>` + dayCard(D.plan[i]);
  }

  function subjProgress(s) {
    const ids = allTopicIds(s).filter(id => !T(id).legacy);
    const l = ids.filter(learned).length, r = ids.filter(id => status(id) === 'revised').length;
    return { total: ids.length, l, r, pct: ids.length ? Math.round(l / ids.length * 100) : 0 };
  }

  function vSubjects() {
    let h = `<h1>Subjects</h1><p class="muted small" style="margin-top:0">Every question from ${D.papers.length} previous papers, sorted by INC 2021 syllabus unit → topic. ★★★ = must-prepare in depth, ★★ = high, ★ = moderate.</p><div class="grid g3">`;
    SUBJ.forEach(s => {
      const sj = D.subjects[s], p = subjProgress(s);
      const top = sj.rank.slice(0, 5).map(id => `<li>${starHtml(T(id).star)} <a href="#/topic/${id}">${esc(T(id).name.split(' (')[0])}</a></li>`).join('');
      h += `<div class="card subjcard s-${s}"><div class="row between"><h2 style="margin:0">${esc(sj.name)}</h2></div>
        <div class="small muted">${sj.papers} papers · ${sj.nq} questions · ${p.total} topics</div>
        <div class="row between small" style="margin-top:.6rem"><span>${p.l} learned · ${p.r} revised</span><span>${p.pct}%</span></div><div class="bar"><i style="width:${p.pct}%"></i></div>
        <h3 style="margin-top:.8rem">Top priority</h3><ol class="small" style="padding-left:1.1rem;margin:.2rem 0">${top}</ol>
        <div class="row" style="margin-top:.7rem"><a class="btn pri sm" href="#/subject/${s}">All topics</a><a class="btn sm" href="#/likely/${s}">Likely Qs</a><a class="btn sm" href="#/drmgr/${s}">DRMGR papers</a></div></div>`;
    });
    return h + `</div>`;
  }

  function vSubject(s, mode) {
    const sj = D.subjects[s]; if (!sj) return vSubjects();
    mode = mode || 'syllabus';
    let h = `<div class="crumbs"><a href="#/subjects">Subjects</a> › ${esc(SHORT[s])}</div><div class="row between"><h1 style="margin:0">${esc(sj.name)}</h1>
      <div class="seg"><a href="#/subject/${s}" class="${mode === 'syllabus' ? 'on' : ''}">Syllabus order</a><a href="#/subject/${s}?mode=priority" class="${mode === 'priority' ? 'on' : ''}">Priority order</a></div></div>
      <p class="small muted">Dot: <span class="dot learned" style="display:inline-block;vertical-align:middle"></span> learned · <span class="dot revised" style="display:inline-block;vertical-align:middle"></span> revised. Numbers show how many times the topic was asked.</p>`;
    const row = id => { const t = T(id); return `<div class="trow"><span class="dot ${status(id)}"></span><div class="nm"><a href="#/topic/${id}">${esc(t.name)}</a><div class="small muted">${t.n ? `${t.n}× · essay ${t.e} · SN ${t.sn} · SA ${t.sa} · MCQ ${t.mcq}${t.dr ? ` · <span class="chip dr">DRMGR ${t.dr}</span>` : ''}${t.y1 ? ` · last ${t.y1}` : ''}` : 'in syllabus · not asked yet'}</div></div>${starHtml(t.star)}</div>`; };
    if (mode === 'priority') {
      h += `<div class="card">` + sj.rank.map((id, i) => row(id).replace('<span class="dot', `<span class="muted small" style="width:1.6rem">${i + 1}</span><span class="dot`)).join('') + `</div>`;
      return h;
    }
    sj.units.forEach(u => {
      const n = u.topics.reduce((a, id) => a + T(id).n, 0);
      const legacy = u.name.startsWith('Older'), unc = u.name === 'Unclassified';
      h += `<details ${legacy || unc ? '' : 'open'}><summary><span>${esc(u.name)}${legacy ? ' <span class="chip">older syllabus – lower priority</span>' : ''}</span><span class="muted small">${n} Qs</span></summary><div class="inner">${u.topics.map(row).join('')}</div></details>`;
    });
    return h;
  }

  function qBlock(q, key) {
    const tags = q.s ? q.s.join('; ') + (q.m ? ` +${q.m} more` : '') : '';
    return `<div class="q ${q.d ? 'dr' : ''}">${esc(q.t)}${q.c > 1 ? `<span class="rep">×${q.c}</span>` : ''}${tags ? `<div class="meta">${esc(tags)}</div>` : ''}</div>`;
  }

  function vTopic(id) {
    const t = T(id); if (!t) return `<div class="card empty">Topic not found. <a href="#/subjects">Subjects</a></div>`;
    const s = id.split('-')[0], st = S.topics[id] || {}, nd = nextDue(id), pd = topicDay(id);
    let h = `<div class="crumbs"><a href="#/subjects">Subjects</a> › <a href="#/subject/${s}">${esc(SHORT[s])}</a> › ${esc(t.unit)}</div>
      <div class="card"><div class="row">${chipS(s)}${starHtml(t.star)}${t.legacy ? '<span class="chip">older syllabus</span>' : ''}</div><h1 style="margin:.4rem 0">${esc(t.name)}</h1>
      <div class="kpis" style="margin:.6rem 0"><div class="kpi"><b>${t.n}</b><span>times asked</span></div><div class="kpi"><b>${t.e}</b><span>as essay</span></div><div class="kpi"><b>${t.sn}</b><span>short note</span></div><div class="kpi"><b>${t.sa + t.mcq}</b><span>short ans / MCQ</span></div><div class="kpi"><b>${t.dr}</b><span>in DRMGR papers</span></div></div>
      <div class="small muted">${t.univ.length ? 'Universities: ' + esc(t.univ.join(', ')) : ''}${t.y0 ? ` · ${t.y0}–${t.y1}` : ''}${pd ? ` · planned on <a href="#/day/${pd}">${fmtDate(pd)}</a>` : ''}</div>
      <div class="row" style="margin-top:.8rem">${st.learned ? `<button class="btn" data-act="unlearn" data-id="${id}">✓ Learned on ${fmtDate(st.learned)} (undo)</button>` : `<button class="btn pri" data-act="learn" data-id="${id}">Mark as learned</button>`}
      <button class="btn ok" data-act="rev" data-id="${id}">✓ Revised today</button><span class="small muted">${(st.rev || []).length} revisions${nd ? ` · next due ${fmtDate(nd)}` : ''}</span></div></div>`;
    let any = false;
    CATS.forEach(([c, label]) => {
      const qs = t.q[c]; if (!qs || !qs.length) return; any = true;
      h += `<details ${c === 'ESSAY' || c === 'SN' ? 'open' : ''}><summary><span>${label}</span><span class="muted small">${qs.length}</span></summary><div class="inner">${qs.map(q => qBlock(q)).join('')}</div></details>`;
    });
    if (!any) h += `<div class="card empty">Not asked in the collected papers yet – it is in the syllabus, so read it once.</div>`;
    h += `<p class="small muted">Yellow = asked in DRMGR-ERI (your university). ×N = asked N times. Questions were read from scanned papers, so a few may have small OCR errors.</p>`;
    h += `<div class="card"><h3 style="margin-top:0">My notes</h3><textarea data-note="${id}" placeholder="Key points, mnemonics, page numbers…">${esc(st.note || '')}</textarea><div class="small muted">Saved automatically on this device.</div></div>`;
    return h;
  }

  function subjSeg(base, s) { return `<div class="seg">${SUBJ.map(x => `<a href="#/${base}/${x}" class="${x === s ? 'on' : ''}">${SHORT[x]}</a>`).join('')}</div>`; }

  function vLikely(s) {
    s = D.subjects[s] ? s : 'OBG';
    const L = D.subjects[s].likely;
    let h = `<div class="row between"><h1 style="margin:0">Most-likely questions</h1>${subjSeg('likely', s)}</div>
      <p class="small muted">Same or similar questions merged across all papers and ranked by repeats, recency, essay weight and DRMGR-ERI weight. Tick a question once you have written its answer.</p>`;
    [['ESSAY', 'Long essays – write full answers'], ['SN', 'Short notes – crisp 5-mark answers'], ['SA', 'Short answers – 2-mark points']].forEach(([c, label]) => {
      const qs = L[c] || [];
      const done = qs.filter((q, i) => S.checks[`l:${s}:${c}:${i}`]).length;
      h += `<details open><summary><span>${label}</span><span class="muted small">${done}/${qs.length} written</span></summary><div class="inner">`;
      qs.forEach((q, i) => {
        const k = `l:${s}:${c}:${i}`;
        h += `<label class="chk ${S.checks[k] ? 'done' : ''}"><input type="checkbox" data-key="${k}" ${S.checks[k] ? 'checked' : ''}><span class="txt"><b>${i + 1}.</b> ${q.d ? `<mark>${esc(q.text)}</mark>` : esc(q.text)}${q.n > 1 ? `<span class="rep">×${q.n}</span>` : ''}<br><span class="small muted">${esc((q.s || []).join('; '))}${q.tid ? ` · <a href="#/topic/${q.tid}">${esc(q.topic.split(' (')[0])}</a>` : ''}</span></span></label>`;
      });
      h += `</div></details>`;
    });
    return h;
  }

  function vDrmgr(s) {
    s = D.subjects[s] ? s : 'OBG';
    const P = D.subjects[s].drmgr;
    let h = `<div class="row between"><h1 style="margin:0">DRMGR-ERI papers</h1>${subjSeg('drmgr', s)}</div><p class="small muted">Essays and short notes your own university has asked, latest first. Repeated or rotated topics are very likely.</p>`;
    if (!P.length) return h + `<div class="card empty">No DRMGR-ERI papers for this subject yet.</div>`;
    P.forEach((p, i) => {
      h += `<details ${i < 3 ? 'open' : ''}><summary><span>${esc(p.paper)}</span><span class="muted small">${p.q.length} Qs</span></summary><div class="inner"><ul class="list">` +
        p.q.map(q => `<li><span class="chip">${q.c === 'ESSAY' ? 'Essay' : 'Short note'}</span> ${esc(q.t)}${q.tid && T(q.tid) ? ` <a class="small" href="#/topic/${q.tid}">→ ${esc(T(q.tid).name.split(' (')[0])}</a>` : ''}</li>`).join('') + `</ul></div></details>`;
    });
    return h;
  }

  function vMocks() {
    let h = `<h1>Mock papers</h1><p class="small muted" style="margin-top:0">Built from the highest-probability questions in the DRMGR-ERI pattern: Part A 2×15 essays (choice) · Part B 5×5 short notes (any five of six) · Part C 4×2 short answers · Part D 12×1 MCQ. 3 hours, 75 marks.</p><div class="grid g2">`;
    Object.keys(D.mocks).forEach(id => {
      const m = D.mocks[id], r = S.mocks[id] || {}, d = D.plan.find(p => p.mock === id);
      h += `<div class="card subjcard s-${m.subj}"><h2 style="margin:0">${esc(m.title)}</h2><div class="small muted">${d ? 'Planned ' + fmtDate(d.date) : ''}${r.done ? ` · done${r.score !== undefined && r.score !== '' ? ` · ${esc(r.score)}/75` : ''}` : ''}</div><a class="btn pri sm" style="margin-top:.6rem" href="#/mock/${id}">Open</a></div>`;
    });
    return h + `</div>`;
  }

  function fmtTime(ms) { ms = Math.max(0, ms); const s = Math.floor(ms / 1000); return `${Math.floor(s / 3600)}:${pad(Math.floor(s % 3600 / 60))}:${pad(s % 60)}`; }
  function timerLeft(id) { const t = S.timers[id] || {}; const used = (t.used || 0) + (t.run ? Date.now() - t.run : 0); return 3 * 3600 * 1000 - used; }

  function vMock(id) {
    const m = D.mocks[id]; if (!m) return vMocks();
    const r = S.mocks[id] || {}, t = S.timers[id] || {};
    const part = (label, qs) => `<h3>${label}</h3><ol style="padding-left:1.2rem">${qs.map(q => `<li style="margin:.35rem 0">${esc(q.t)}${q.tid && T(q.tid) ? ` <a class="small" href="#/topic/${q.tid}">→ topic</a>` : ''}</li>`).join('')}</ol>`;
    let h = `<div class="crumbs"><a href="#/mocks">Mocks</a> › ${esc(m.title)}</div>
      <div class="card"><div class="row between"><div><h1 style="margin:0">${esc(m.title)}</h1><div class="small muted">75 marks · 3 hours · DRMGR-ERI pattern</div></div>
      <div style="text-align:right"><div class="timer" id="timer">${fmtTime(timerLeft(id))}</div><div class="row" style="justify-content:flex-end">
      <button class="btn sm pri" data-act="tstart" data-id="${id}">${t.run ? 'Pause' : (t.used ? 'Resume' : 'Start')}</button><button class="btn sm" data-act="treset" data-id="${id}">Reset</button></div></div></div></div>
      <div class="card">${part('Part A – Long essays (answer any TWO, 2 × 15 = 30)', m.A)}${part('Part B – Short notes (any FIVE, 5 × 5 = 25)', m.B)}${part('Part C – Short answers (4 × 2 = 8)', m.C)}
      <h3>Part D – MCQ (12 × 1 = 12)</h3><p class="small">Take 12 MCQs from the “MCQ / one-word” lists in the topics of this subject (pick different units).</p></div>
      <div class="card"><h3 style="margin-top:0">After the mock</h3><div class="row"><label class="small" for="score">My score /75</label><input id="score" type="number" min="0" max="75" style="width:6rem" data-mockscore="${id}" value="${esc(r.score == null ? '' : r.score)}">
      <button class="btn ${r.done ? '' : 'ok'}" data-act="mockdone" data-id="${id}">${r.done ? '✓ Marked done (undo)' : 'Mark mock done'}</button></div>
      <p class="small muted" style="margin-bottom:0">Correct it with the textbook the same evening and add the missed points to your 1-page notes.</p></div>`;
    return h;
  }

  function vSearch(q, s) {
    q = (q || '').trim(); s = s || 'ALL';
    let h = `<h1>Search questions</h1><div class="row" style="flex-wrap:nowrap"><input type="search" id="sq" placeholder="e.g. partograph, chi-square, ASHA, PPH" value="${esc(q)}" autofocus>
      <select id="ss" style="width:auto">${['ALL', ...SUBJ].map(x => `<option value="${x}" ${x === s ? 'selected' : ''}>${x === 'ALL' ? 'All' : SHORT[x]}</option>`).join('')}</select></div>`;
    if (q.length < 2) return h + `<p class="muted small">Type at least 2 letters. Searches all ${SUBJ.reduce((a, x) => a + D.subjects[x].nq, 0)} questions and topic names.</p>`;
    const terms = q.toLowerCase().split(/\s+/).filter(Boolean);
    const re = new RegExp('(' + terms.map(t => t.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')).join('|') + ')', 'gi');
    const res = [], tres = [];
    (s === 'ALL' ? SUBJ : [s]).forEach(x => Object.values(D.subjects[x].topics).forEach(t => {
      if (terms.every(w => t.name.toLowerCase().includes(w))) tres.push(t);
      Object.entries(t.q).forEach(([c, qs]) => qs.forEach(qq => { const l = qq.t.toLowerCase(); if (terms.every(w => l.includes(w))) res.push([t, c, qq]); }));
    }));
    res.sort((a, b) => (b[2].c - a[2].c) || ((b[2].d ? 1 : 0) - (a[2].d ? 1 : 0)));
    if (tres.length) h += `<div class="card tight"><b class="small">Topics</b>${tres.map(t => `<div>${chipS(t.id.split('-')[0])} <a href="#/topic/${t.id}">${esc(t.name)}</a></div>`).join('')}</div>`;
    h += `<p class="small muted">${res.length} matching questions${res.length > 200 ? ' (showing 200)' : ''}</p>`;
    h += res.slice(0, 200).map(([t, c, qq]) => `<div class="q ${qq.d ? 'dr' : ''}">${esc(qq.t).replace(re, '<mark>$1</mark>')}${qq.c > 1 ? `<span class="rep">×${qq.c}</span>` : ''}<div class="meta">${CATSHORT[c]} · <a href="#/topic/${t.id}">${esc(SHORT[t.id.split('-')[0]])} › ${esc(t.name.split(' (')[0])}</a> · ${esc((qq.s || []).slice(0, 4).join('; '))}</div></div>`).join('');
    return h;
  }

  function vPapers(s, u) {
    s = s || 'ALL'; u = u || 'ALL';
    const univs = [...new Set(D.papers.map(p => p.u))].sort();
    const list = D.papers.filter(p => (s === 'ALL' || p.s === s) && (u === 'ALL' || p.u === u));
    let h = `<h1>Paper index</h1><p class="small muted" style="margin-top:0">All ${D.papers.length} papers analysed. “Open” links go to the original file in your Google Drive vault (works when signed in to your account).</p>
      <div class="row"><select id="ps" style="width:auto">${['ALL', ...SUBJ].map(x => `<option value="${x}" ${x === s ? 'selected' : ''}>${x === 'ALL' ? 'All subjects' : SHORT[x]}</option>`).join('')}</select>
      <select id="pu" style="width:auto">${['ALL', ...univs].map(x => `<option value="${x}" ${x === u ? 'selected' : ''}>${x === 'ALL' ? 'All universities' : x}</option>`).join('')}</select>
      <a class="btn sm" href="${D.vault}" target="_blank" rel="noopener">Open Drive vault ↗</a></div>
      <div class="card tablewrap" style="margin-top:.7rem"><table><thead><tr><th>Subject</th><th>University</th><th>Exam</th><th>Type</th><th>Qs</th><th></th></tr></thead><tbody>` +
      list.map(p => `<tr><td>${esc(SHORT[p.s])}</td><td>${esc(p.u)}</td><td>${esc((p.m ? p.m + ' ' : '') + (p.y || '–'))}</td><td>${esc(p.t)}</td><td>${p.n}</td><td>${p.id ? `<a href="https://drive.google.com/file/d/${p.id}/view" target="_blank" rel="noopener">Open ↗</a>` : ''}</td></tr>`).join('') + `</tbody></table></div>`;
    return h;
  }

  function vProgress() {
    const daysDone = D.plan.filter(d => dayPct(d) >= 0.999).length;
    const likelyTot = SUBJ.reduce((a, s) => a + ['ESSAY', 'SN', 'SA'].reduce((b, c) => b + (D.subjects[s].likely[c] || []).length, 0), 0);
    const likelyDone = Object.keys(S.checks).filter(k => k.startsWith('l:') && S.checks[k]).length;
    const mocksDone = Object.values(S.mocks).filter(m => m.done).length;
    let h = `<h1>Progress</h1><div class="card"><div class="kpis">
      <div class="kpi"><b>${daysDone}/${D.plan.length}</b><span>plan days complete</span></div><div class="kpi"><b>${streak()}</b><span>day streak</span></div>
      <div class="kpi"><b>${likelyDone}/${likelyTot}</b><span>likely answers written</span></div><div class="kpi"><b>${mocksDone}/6</b><span>mocks done</span></div></div></div><div class="card">`;
    SUBJ.forEach(s => { const p = subjProgress(s); h += `<div style="margin:.4rem 0"><div class="row between small"><span>${chipS(s)} ${p.l}/${p.total} topics learned · ${p.r} revised</span><span>${p.pct}%</span></div><div class="bar"><i style="width:${p.pct}%"></i></div></div>`; });
    h += `</div>`;
    const ms = Object.keys(D.mocks).filter(id => S.mocks[id] && S.mocks[id].score !== undefined && S.mocks[id].score !== '');
    if (ms.length) h += `<div class="card"><h3 style="margin-top:0">Mock scores</h3>${ms.map(id => `<div class="row between small"><span>${esc(D.mocks[id].title)}</span><b>${esc(S.mocks[id].score)}/75</b></div>`).join('')}</div>`;
    h += `<div class="card"><h2 style="margin-top:0">Settings</h2>
      <div class="row"><span class="small" style="width:7rem">Theme</span><div class="seg">${['auto', 'light', 'dark'].map(x => `<button data-act="theme" data-v="${x}" class="${S.settings.theme === x ? 'on' : ''}">${x[0].toUpperCase() + x.slice(1)}</button>`).join('')}</div></div>
      <div class="row" style="margin-top:.6rem"><label class="small" style="width:7rem" for="exd">Exam date</label><input type="date" id="exd" style="width:auto" value="${esc(examDate())}"><span class="small muted">for the countdown</span></div></div>
      <div class="card"><h2 style="margin-top:0">Backup &amp; move devices</h2><p class="small muted" style="margin-top:0">Progress is saved in this browser only. Export a backup file and import it on your phone or laptop to carry on there.</p>
      <div class="row"><button class="btn" data-act="export">⬇ Export progress</button><label class="btn">⬆ Import progress<input type="file" id="imp" accept="application/json" hidden></label><button class="btn" data-act="reset">Reset all progress</button></div></div>`;
    return h;
  }

  function vMore() {
    const items = [['#/mocks', '📝', 'Mock papers', '6 full papers in the DRMGR-ERI pattern with a 3-hour timer'], ['#/drmgr/OBG', '🏛', 'DRMGR-ERI papers', 'What your own university asked, paper by paper'],
      ['#/search', '🔎', 'Search questions', 'Find any question across all subjects'], ['#/papers', '🗂', 'Paper index', 'All analysed papers with links to the originals'],
      ['#/progress', '📈', 'Progress & settings', 'Stats, backup / import, theme, exam date'], ['#/help', '💡', 'How to use & study tips', 'Daily routine, answer format, consistency rules']];
    return `<h1>More</h1><div class="card morelist">${items.map(([h, i, t, d]) => `<a href="${h}"><span class="ic">${i}</span><span><b>${t}</b><br><span class="small muted">${d}</span></span></a>`).join('')}</div>`;
  }

  function vHelp() {
    return `<h1>How to use this app</h1><div class="card"><ol>
      <li><b>Open Today every morning.</b> It shows the day's three study blocks (OBG, CHN II, NR&amp;S). Tick each topic once you've read it and written a 1-page note.</li>
      <li><b>Revise what comes back.</b> Learned topics return under “Revision due” after 1, 3 and 7 days. Press ✓ Revised after a 10-minute recall.</li>
      <li><b>Open a topic</b> to see every question asked on it, with university/year tags, ×N repeats and DRMGR-ERI questions in yellow. Add your own notes.</li>
      <li><b>From 2 Jan</b> the plan switches to writing answers to the most-likely questions. From 12 Jan it's full mocks with a timer.</li>
      <li><b>Missed a day?</b> Unticked topics stay under “Still pending”. Clear them on Sundays or in catch-up slots, never by overloading tomorrow.</li></ol></div>
      <div class="card"><h2 style="margin-top:0">Consistency rules</h2><ul>
      <li><b>Minimum day:</b> on a bad day, still do one ★★★ topic + 10 MCQs + night recall (about 60 min). Never miss twice in a row.</li>
      <li><b>Active recall beats re-reading:</b> close the book after every block and write the headings and flow chart from memory.</li>
      <li><b>50/10 focus cycles</b> with the phone in another room. 3 cycles ≈ one block.</li>
      <li><b>One notebook per subject</b> for 1-page notes. Phase 3 revision uses only these.</li>
      <li><b>Sleep 7–8 hours.</b> Memory is consolidated during sleep.</li></ul></div>
      <div class="card"><h2 style="margin-top:0">Answer format (essays)</h2><p class="small" style="margin:0">Definition → introduction → classification / flow chart or table → explanation → nursing role / management → conclusion. Draw at least one labelled diagram or flow chart. About 25–30 min per 15-mark essay, 8 min per 5-mark short note.</p></div>
      <div class="card"><h2 style="margin-top:0">About the data</h2><p class="small" style="margin:0">${D.papers.length} previous papers (DRMGR-ERI, TNMGRMU, KUHS, RGUHS, MUHS · 2009–2026) were read, OCR-scanned where needed, and every question was sorted into the INC 2021 syllabus by keyword. Priority ★ = Σ(essay 3 / short note 2 / short answer 1 / MCQ 0.5) × 2 for DRMGR-ERI × 1.5 for 2023+ × 2 for the new 7th-sem syllabus papers. A few questions may sit in a neighbouring topic or carry small OCR errors. Built ${fmtDate(D.built, { day: 'numeric', month: 'short', year: 'numeric' })}.</p></div>`;
  }

  /* ---------- router ---------- */
  function route() {
    if (tick) { clearInterval(tick); tick = null; }
    const raw = location.hash.replace(/^#\/?/, '') || 'today';
    const [path, qs] = raw.split('?');
    const params = new URLSearchParams(qs || '');
    const [p0, p1] = path.split('/');
    let html, tab = p0;
    switch (p0) {
      case 'today': html = vToday(); break;
      case 'plan': html = vPlan(); break;
      case 'day': html = vDay(p1); tab = 'plan'; break;
      case 'subjects': html = vSubjects(); break;
      case 'subject': html = vSubject(p1, params.get('mode')); tab = 'subjects'; break;
      case 'topic': html = vTopic(p1); tab = 'subjects'; break;
      case 'likely': html = vLikely(p1); break;
      case 'drmgr': html = vDrmgr(p1); tab = 'more'; break;
      case 'mocks': html = vMocks(); tab = 'more'; break;
      case 'mock': html = vMock(p1); tab = 'more'; break;
      case 'search': html = vSearch(params.get('q'), params.get('s')); tab = 'more'; break;
      case 'papers': html = vPapers(params.get('s'), params.get('u')); tab = 'more'; break;
      case 'progress': html = vProgress(); tab = 'more'; break;
      case 'help': html = vHelp(); tab = 'more'; break;
      case 'more': html = vMore(); break;
      default: html = vToday(); tab = 'today';
    }
    app.innerHTML = html;
    document.querySelectorAll('#tabs a').forEach(a => a.classList.toggle('on', a.dataset.tab === tab));
    header();
    if (p0 === 'mock' && S.timers[p1] && S.timers[p1].run) startTick(p1);
    if (p0 === 'search') { const i = document.getElementById('sq'); if (i) { i.focus(); i.setSelectionRange(i.value.length, i.value.length); } }
  }
  function rerender() { const y = window.scrollY; route(); window.scrollTo(0, y); }
  function startTick(id) {
    if (tick) clearInterval(tick);
    tick = setInterval(() => {
      const el = document.getElementById('timer'); if (!el) return;
      const left = timerLeft(id); el.textContent = fmtTime(left);
      if (left <= 0) { const t = S.timers[id]; t.used = 3 * 3600 * 1000; t.run = 0; save(); clearInterval(tick); toast('Time is up! Stop writing.'); rerender(); }
    }, 1000);
  }

  /* ---------- events ---------- */
  document.addEventListener('change', e => {
    const el = e.target;
    if (el.dataset.topic) { setLearned(el.dataset.topic, el.checked); toast(el.checked ? 'Learned ✓ – revision in 1 day' : 'Unmarked'); rerender(); }
    else if (el.dataset.key) { if (el.checked) S.checks[el.dataset.key] = 1; else delete S.checks[el.dataset.key]; save(); rerender(); }
    else if (el.dataset.mockscore) { const m = S.mocks[el.dataset.mockscore] = S.mocks[el.dataset.mockscore] || {}; m.score = el.value; save(); toast('Score saved'); }
    else if (el.id === 'exd') { S.settings.exam = el.value; save(); header(); toast('Exam date saved'); }
    else if (el.id === 'ss') location.hash = `#/search?q=${encodeURIComponent(document.getElementById('sq').value)}&s=${el.value}`;
    else if (el.id === 'ps' || el.id === 'pu') location.hash = `#/papers?s=${document.getElementById('ps').value}&u=${document.getElementById('pu').value}`;
    else if (el.id === 'imp' && el.files[0]) {
      const r = new FileReader();
      r.onload = () => { try { const o = JSON.parse(r.result); if (!o.checks || !o.topics) throw 0; S = Object.assign(blank(), o); save(); applyTheme(); toast('Progress imported'); rerender(); } catch (x) { toast('That file is not a progress backup'); } };
      r.readAsText(el.files[0]);
    }
  });
  let noteT;
  document.addEventListener('input', e => {
    const el = e.target;
    if (el.dataset.note) { clearTimeout(noteT); noteT = setTimeout(() => { tstate(el.dataset.note).note = el.value; save(); }, 400); }
    if (el.id === 'sq') { clearTimeout(noteT); noteT = setTimeout(() => { history.replaceState(null, '', `#/search?q=${encodeURIComponent(el.value)}&s=${document.getElementById('ss').value}`); route(); }, 300); }
  });
  document.addEventListener('click', e => {
    const b = e.target.closest('[data-act]'); if (!b) return;
    const id = b.dataset.id, a = b.dataset.act;
    if (a === 'learn') { setLearned(id, true); toast('Learned ✓ – revision in 1 day'); }
    if (a === 'unlearn') { setLearned(id, false); toast('Unmarked'); }
    if (a === 'rev') { markRevised(id); const n = nextDue(id); toast(n ? 'Revised ✓ – next on ' + fmtDate(n) : 'Revised ✓ – revision cycle complete'); }
    if (a === 'tstart') { const t = S.timers[id] = S.timers[id] || {}; if (t.run) { t.used = (t.used || 0) + Date.now() - t.run; t.run = 0; } else { t.run = Date.now(); } save(); }
    if (a === 'treset') { if (!confirm('Reset the timer to 3:00:00?')) return; delete S.timers[id]; save(); }
    if (a === 'mockdone') { const m = S.mocks[id] = S.mocks[id] || {}; m.done = !m.done; const sc = document.getElementById('score'); if (sc) m.score = sc.value; save(); toast(m.done ? 'Mock done ✓' : 'Unmarked'); }
    if (a === 'theme') { S.settings.theme = b.dataset.v; save(); applyTheme(); }
    if (a === 'export') {
      const blob = new Blob([JSON.stringify(S, null, 1)], { type: 'application/json' });
      const u = URL.createObjectURL(blob), l = document.createElement('a'); l.href = u; l.download = `vii-sem-prep-progress-${today()}.json`; document.body.appendChild(l); l.click(); l.remove(); setTimeout(() => URL.revokeObjectURL(u), 1000); return;
    }
    if (a === 'reset') { if (!confirm('Delete all progress on this device? Export a backup first if you might need it.')) return; S = blank(); save(); applyTheme(); toast('Progress reset'); }
    rerender();
  });

  function applyTheme() {
    const t = S.settings.theme, dark = t === 'dark' || (t === 'auto' && window.matchMedia && matchMedia('(prefers-color-scheme: dark)').matches);
    document.documentElement.dataset.theme = dark ? 'dark' : 'light';
  }
  if (window.matchMedia) matchMedia('(prefers-color-scheme: dark)').addEventListener && matchMedia('(prefers-color-scheme: dark)').addEventListener('change', applyTheme);
  applyTheme();
  window.addEventListener('hashchange', () => { route(); window.scrollTo(0, 0); });
  route();
  if ('serviceWorker' in navigator && /^https?:$/.test(location.protocol)) navigator.serviceWorker.register('sw.js').catch(() => {});
})();
