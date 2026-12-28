/* Study-plan builder. Two options, both re-timed from the start date the student picks:
   'model' – teacher's questions first (revision/model exam 4–6 Jan), then the rest of the syllabus + mocks before the university exams.
   'full'  – the original full-syllabus plan in its original topic order, fitted between the start date and the university exams.
   The model-exam days and the university exam-eve/exam days are fixed dates in both. Pure function: also run by the widget-data builder. */
window.PLANNER = (function () {
  const P = s => new Date(s + 'T00:00:00Z');
  const F = d => d.toISOString().slice(0, 10);
  const add = (s, n) => { const d = P(s); d.setUTCDate(d.getUTCDate() + n); return F(d); };
  const span = (a, b) => { const out = []; for (let d = a; d <= b; d = add(d, 1)) out.push(d); return out; };
  const STARS = { '★★★': 0, '★★': 1, '★': 2 };
  const SLOT = { A: 'A · 07:00–10:00', B: 'B · 11:00–14:00', C: 'C · 16:00–19:00' };
  const NAME = { CHN: 'CHN II', NR: 'NR & Stats', OBG: 'OBG' };
  const LAST_STUDY = '2027-01-17';

  function chunks(list, n) { const out = []; let i = 0; for (let k = 0; k < n; k++) { const take = Math.ceil((list.length - i) / (n - k)); out.push(list.slice(i, i + take)); i += take; } return out; }
  const uniq = a => a.filter((x, i) => a.indexOf(x) === i);

  function build(C, M, opt) {
    opt = opt || {};
    const mode = opt.mode === 'full' ? 'full' : 'model';
    const orig = C.planOrig || C.plan;
    const tail = orig.filter(d => d.date > LAST_STUDY).map(d => Object.assign({}, d, { phase: 3 }));
    let start = opt.start || orig[0].date;
    const T = id => { const s = id.split('-')[0]; return C.subjects[s] && C.subjects[s].topics[id]; };
    const me = (M && M.exams) || [];
    const meBy = {}; me.forEach(e => { meBy[e.date] = e; });
    const firstME = me.length ? me[0].date : '2027-01-04', lastME = me.length ? me[me.length - 1].date : '2027-01-06';
    const tq = (M && M.tq) || [];
    // original topic order per subject (study days only)
    const origQ = { CHN: [], NR: [], OBG: [] };
    orig.forEach(d => { if (d.kind === 'study') d.blocks.forEach(b => b.topics.forEach(t => { if (origQ[b.subj] && !origQ[b.subj].includes(t) && T(t)) origQ[b.subj].push(t); })); });
    const prio = (a, b) => { const x = T(a), y = T(b); return ((STARS[x.star] ?? 3) - (STARS[y.star] ?? 3)) || ((y.n || 0) - (x.n || 0)); };
    const plan = [], extra = [];

    function studyDay(date, phase, title, order, perSubj) {
      const blocks = order.map((s, i) => ({ subj: s, slot: SLOT['ABC'[i]], topics: perSubj[s] || [] })).filter(b => b.topics.length);
      return { date, phase, kind: 'study', title, blocks, mock: null, note: '' };
    }
    function fill(days, phase, title, order, queues) {
      const per = {}; order.forEach(s => { per[s] = chunks(queues[s] || [], days.length); });
      return days.map((d, i) => { const ps = {}; order.forEach(s => { ps[s] = per[s][i] || []; }); return studyDay(d, phase, title, order, ps); });
    }
    function examDays(phase) {
      return me.filter(e => e.date >= start).map((e, i, arr) => {
        const nx = me[me.indexOf(e) + 1];
        return { date: e.date, phase, kind: 'mexam', subj: e.subj, next: nx ? nx.subj : null, mock: null, blocks: [],
          title: `Model exam – ${NAME[e.subj]} (${(M && M.time) || '1–3 PM'})`,
          note: nx ? `Morning: rapid revision of the ${NAME[e.subj]} teacher's questions. 1–3 PM: model exam. Evening: start ${NAME[nx.subj]} revision for tomorrow.` : `Morning: rapid revision of the ${NAME[e.subj]} teacher's questions. 1–3 PM: model exam. Evening: note what you could not answer – those go into your main-exam plan.` };
      });
    }
    function mocks(days) {
      const n = days.length >= 9 ? 3 : days.length >= 6 ? 2 : days.length >= 3 ? 1 : 0;
      const subs = ['CHN', 'NR', 'OBG'].slice(0, n);
      return { study: days.slice(0, days.length - n), mock: days.slice(days.length - n).map((d, i) => ({ date: d, phase: 3, kind: 'mock', mock: subs[i] + '-2', title: `Full mock – ${C.subjects[subs[i]].name} (Mock 2)`, blocks: [], note: '' })) };
    }

    if (mode === 'model') {
      const teach = { CHN: uniq(tq.filter(x => x.s === 'CHN').flatMap(x => x.tids)).filter(T), OBG: uniq(tq.filter(x => x.s === 'OBG').flatMap(x => x.tids)).filter(T), NR: ((M && M.nr) || []).filter(T) };
      let w1 = span(start, add(firstME, -1));
      const covered = new Set();
      if (w1.length) {
        let rev = null;
        if (w1.length >= 2) { rev = w1[w1.length - 1]; w1 = w1.slice(0, -1); } else { rev = w1[0]; w1 = []; }
        if (w1.length) {
          fill(w1, 1, "Teacher's questions – learn the answers", ['CHN', 'OBG', 'NR'], teach).forEach(d => { plan.push(d); d.blocks.forEach(b => b.topics.forEach(t => covered.add(t))); });
        }
        plan.push({ date: rev, phase: 1, kind: 'tqrev', subj: 'CHN', mock: null, blocks: [], title: "Model-exam eve – all CHN II teacher's questions",
          note: 'Write every short answer as headings + 4–6 points, then say the 40 very short answers aloud. Pack for tomorrow 1–3 PM.' });
      }
      examDays(2).forEach(d => plan.push(d));
      const w2 = span(start > lastME ? start : add(lastME, 1), LAST_STUDY);
      if (w2.length) {
        const m = mocks(w2);
        const rest = {};
        ['CHN', 'NR', 'OBG'].forEach(s => {
          const all = uniq(origQ[s].concat(teach[s] || [])).filter(t => !covered.has(t)).sort(prio);
          rest[s] = all.filter(t => T(t).star && T(t).star !== '·');
          all.filter(t => !T(t).star || T(t).star === '·').forEach(t => extra.push(t));
        });
        if (m.study.length) fill(m.study, 3, 'Rest of the syllabus – high-yield first', ['CHN', 'NR', 'OBG'], rest).forEach(d => plan.push(d));
        else ['CHN', 'NR', 'OBG'].forEach(s => rest[s].forEach(t => extra.push(t)));
        m.mock.forEach(d => plan.push(d));
      }
    } else {
      const days = span(start, LAST_STUDY).filter(d => !meBy[d]);
      const after = days.filter(d => d > lastME), before = days.filter(d => d < firstME);
      const m = mocks(after.length >= 3 ? after : []);
      const studyDays = before.concat(m.study);
      if (studyDays.length) {
        const made = fill(studyDays, 1, 'Full syllabus – learn & make 1-page notes', ['OBG', 'CHN', 'NR'], origQ);
        made.forEach(d => { if (d.date > lastME) d.phase = 3; plan.push(d); });
      }
      examDays(2).forEach(d => plan.push(d));
      m.mock.forEach(d => plan.push(d));
    }
    tail.filter(d => d.date >= start).forEach(d => plan.push(d));
    plan.sort((a, b) => a.date < b.date ? -1 : 1);
    // teacher's questions: each one goes to the first study day that covers its main topic
    const done = new Set();
    plan.forEach(d => {
      if (d.kind !== 'study') return;
      const ts = new Set(d.blocks.flatMap(b => b.topics));
      d.tq = tq.filter(x => !done.has(x.id) && x.tids.some(t => ts.has(t))).map(x => { done.add(x.id); return x.id; });
    });
    plan.forEach(d => {
      if (d.kind === 'tqrev' || d.kind === 'mexam') d.tq = tq.filter(x => x.s === d.subj).map(x => x.id);
    });
    const phases = mode === 'model'
      ? { 1: "Teacher's questions → model exam", 2: 'Model exams · 4–6 Jan · 1–3 PM', 3: 'Rest of syllabus, mocks & university exams' }
      : { 1: 'Full syllabus – first pass', 2: 'Model exams · 4–6 Jan · 1–3 PM', 3: 'Finish syllabus, mocks & university exams' };
    return { plan: plan.length ? plan : tail, phases, extra: uniq(extra), mode, start };
  }
  return { build, add, span };
})();
