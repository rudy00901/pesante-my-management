// 개인 운동 기록 앱 화면
//  #/          홈: 3대 최고 기록 · 오늘 훈련 · 최근 훈련
//  #/lifts     3대 기록: 종목별 최고 기록, 추정 1RM, 횟수별 중량표, 그래프, 측정 히스토리
//  #/log       훈련 일지: 달력 + 그달 훈련 목록
//  #/log/new   훈련 기록 쓰기 (?date=YYYY-MM-DD)
//  #/log/<id>  훈련 기록 수정
//  #/settings  비밀번호 · 백업 · 화면 모드
import {
  LIFTS, LIFT, LIFT_KEYS, isNum, round1, e1rm, repWeight, totalOf, liftSummary, prMarks,
  workoutStats, bestE1rmFromWorkouts, newSinglePrs,
} from './calc.js';
import {
  esc, fmtNum, fmtKg, fmtDate, fmtDay, fmtVolume, today, monthOf, shiftMonth, numOrNull,
  api, toast, openDialog, confirmDialog,
} from './util.js';
import { lineChart } from './chart.js';
import { GROUPS, presetLift } from './exercises.js';

const app = document.getElementById('app');
const $ = (s, el = document) => el.querySelector(s);
const $$ = (s, el = document) => [...el.querySelectorAll(s)];

// ── 화면 모드 (자동 / 라이트 / 다크) — 휴대폰에 기억
const applyTheme = () => {
  const t = localStorage.getItem('theme');
  if (t === 'light' || t === 'dark') document.documentElement.dataset.theme = t;
  else delete document.documentElement.dataset.theme;
};
applyTheme();

// ── 공통 틀: 상단 바 + 본문 + 아래 탭
const TABS = [
  { href: '#/', key: 'home', icon: '⌂', label: '홈' },
  { href: '#/lifts', key: 'lifts', icon: '🏋', label: '3대 기록' },
  { href: '#/log', key: 'log', icon: '📅', label: '훈련 일지' },
  { href: '#/settings', key: 'settings', icon: '⚙', label: '설정' },
];
function frame({ title, tab, back, actions = '', body }) {
  app.innerHTML = `
    <header class="topbar"><div class="inner">
      ${back ? `<a class="icon-btn" href="${back}" aria-label="뒤로">‹</a>` : ''}
      ${title ? `<div class="title">${esc(title)}</div>` : '<div class="title"><span class="brand">PESANTE</span></div>'}
      ${actions}
    </div></header>
    <main class="wrap">${body}</main>
    ${tab ? `<nav class="tabbar" aria-label="메뉴">${TABS.map(t => `
      <a href="${t.href}" ${t.key === tab ? 'aria-current="page"' : ''}><span aria-hidden="true">${t.icon}</span>${t.label}</a>`).join('')}
    </nav>` : ''}`;
  window.scrollTo(0, 0);
}
const loading = () => { app.innerHTML = '<p class="spinner">불러오는 중…</p>'; };
const fail = (e) => {
  if (e?.status === 401) return;
  app.innerHTML = `<div class="center-page"><div class="empty-state"><p>${esc(e.message || '오류가 발생했습니다.')}</p>
    <button class="btn" style="margin-top:14px" onclick="location.reload()">다시 시도</button></div></div>`;
};

// ── 로그인 / 처음 비밀번호 정하기
async function showLogin() {
  let st;
  try { st = await api('GET', '/api/auth/status'); } catch (e) { fail(e); return; }
  const setup = !st.hasPassword;
  app.innerHTML = `<div class="center-page"><form class="card stack" style="width:min(380px,100%)" id="loginForm">
    <div class="brand" style="font-size:18px">PESANTE</div>
    <h1>${setup ? '비밀번호 정하기' : '내 운동 기록'}</h1>
    <p class="sub">${setup ? '처음 한 번만 정합니다. 이 비밀번호로 휴대폰·PC에서 기록을 엽니다.' : '비밀번호를 입력해 주세요.'}</p>
    <label class="field"><span class="label">비밀번호${setup ? ' (8자 이상)' : ''}</span>
      <input type="password" name="pw" autocomplete="${setup ? 'new-password' : 'current-password'}" required minlength="${setup ? 8 : 1}"></label>
    ${setup ? '<label class="field"><span class="label">비밀번호 확인</span><input type="password" name="pw2" autocomplete="new-password" required></label>' : ''}
    <button class="btn primary block">${setup ? '시작하기' : '들어가기'}</button>
  </form></div>`;
  const f = $('#loginForm');
  f.pw.focus();
  f.addEventListener('submit', async (e) => {
    e.preventDefault();
    if (setup && f.pw.value !== f.pw2.value) { toast('비밀번호 확인이 다릅니다.', true); return; }
    try {
      await api('POST', setup ? '/api/auth/setup' : '/api/auth/login', { password: f.pw.value });
      route();
    } catch (err) { toast(err.message, true); }
  });
}
window.addEventListener('need-login', showLogin);

// ── 데이터 (화면마다 새로 불러옴)
const loadRecords = async () => (await api('GET', '/api/records')).records;
const loadLiftWorkouts = async () => (await api('GET', '/api/workouts/lifts')).workouts;

// ── 3대 기록 칸 (홈 · 3대 기록 화면 공용)
function liftTiles(sum, { button = false } = {}) {
  const tile = (l) => {
    const s = sum[l.key];
    const d = isNum(s.latest) && isNum(s.prev) ? round1(s.latest - s.prev) : null;
    const delta = d === null ? '' : `<span class="delta ${d > 0 ? 'up' : d < 0 ? 'down' : ''}">${d > 0 ? '▲' : d < 0 ? '▼' : '–'} ${fmtNum(Math.abs(d))}kg</span>`;
    const inner = `<div class="k"><i style="background:${l.color}"></i>${l.short}${button ? '<span class="tile-edit">✎</span>' : ''}</div>
      <div class="v num">${isNum(s.best) ? `${fmtNum(s.best)}<small>kg</small>` : '–'}</div>
      <div class="s">${s.bestDate ? fmtDate(s.bestDate) : '기록 없음'}</div>${delta}`;
    return button ? `<button class="tile" data-lift="${l.key}">${inner}</button>` : `<div class="tile">${inner}</div>`;
  };
  return `<div class="tiles">${LIFTS.map(tile).join('')}</div>`;
}
function totalCard(sum) {
  const ratio = isNum(sum.total) && isNum(sum.bodyweight) ? (sum.total / sum.bodyweight).toFixed(2) : null;
  return `<div class="card total-card">
    <div><div class="sub">3대 합계 (종목별 최고 기록)</div><div class="big num">${isNum(sum.total) ? `${fmtNum(sum.total)}<small>kg</small>` : '–'}</div></div>
    <div class="right"><div class="sub">체중</div><div class="num"><b>${fmtKg(sum.bodyweight)}</b></div>
      ${ratio ? `<div class="sub">체중의 <b class="num">${ratio}</b>배</div>` : ''}</div>
  </div>`;
}

// ── 홈
async function home() {
  loading();
  const [records, recent] = await Promise.all([loadRecords(), api('GET', '/api/workouts?limit=40')]);
  const sum = liftSummary(records);
  const t = today();
  const todays = recent.workouts.filter(w => w.date === t);
  const thisMonth = recent.months.find(m => m.month === monthOf(t))?.n ?? 0;
  frame({
    tab: 'home',
    body: `
      <div class="section-title"><h2>3대 최고 기록</h2><a class="sub" href="#/lifts">자세히 ›</a></div>
      ${liftTiles(sum)}
      <div style="margin-top:8px">${totalCard(sum)}</div>

      <div class="section-title"><h2>오늘 훈련</h2><span class="sub">${fmtDay(t)}</span></div>
      ${todays.length ? `<ul class="card flush list">${todays.map(workoutItem).join('')}</ul>` : ''}
      <a class="btn ${todays.length ? '' : 'primary'} block" style="margin-top:8px" href="#/log/new">+ 오늘 훈련 기록하기</a>

      <div class="section-title"><h2>최근 훈련</h2><span class="sub">이번 달 ${thisMonth}회</span></div>
      ${recent.workouts.filter(w => w.date !== t).length
        ? `<ul class="card flush list">${recent.workouts.filter(w => w.date !== t).slice(0, 7).map(workoutItem).join('')}</ul>
           <a class="btn block" style="margin-top:8px" href="#/log">훈련 일지 전체 보기</a>`
        : '<p class="empty-state card">아직 훈련 기록이 없습니다.<br>오늘 한 운동부터 기록해 보세요.</p>'}`,
  });
}

// 훈련 목록 한 줄
function workoutItem(w) {
  const st = workoutStats(w);
  const names = w.items.map(i => i.name);
  const head = w.title || names.slice(0, 3).join(' · ') || '메모';
  const more = !w.title && names.length > 3 ? ` 외 ${names.length - 3}` : '';
  const lifts = [...new Set(w.items.filter(i => i.lift).map(i => LIFT[i.lift].short))];
  return `<li><a class="item" href="#/log/${w.id}">
    <div class="day-badge"><b>${Number(w.date.slice(8))}</b><span>${fmtDay(w.date).split(' ').pop().replace(/[()]/g, '')}</span></div>
    <div class="meta"><div class="name">${esc(head)}${more}</div>
      <div class="sub">${st.exercises}종목 · ${st.sets}세트 · 볼륨 ${fmtVolume(st.volume)}${lifts.length ? ` · <span class="lift-tag">${lifts.join('·')}</span>` : ''}</div>
      ${w.title && names.length ? `<div class="sub muted ellipsis">${esc(names.join(' · '))}</div>` : ''}</div>
    <span class="chev">›</span></a></li>`;
}

// ── 3대 기록 화면
const CHART_TABS = [
  { key: 'all', label: '3대 전체' },
  ...LIFTS.map(l => ({ key: l.key, label: l.short })),
  { key: 'total', label: '합계' },
  { key: 'bodyweight', label: '체중' },
];
const REP_ROWS = [1, 2, 3, 5, 8, 10, 12, 15];

async function lifts() {
  loading();
  const [records, lw] = await Promise.all([loadRecords(), loadLiftWorkouts()]);
  const sum = liftSummary(records);
  const est = bestE1rmFromWorkouts(lw);
  const marks = prMarks(records);
  const base = Object.fromEntries(LIFT_KEYS.map(k => [k, Math.max(sum[k].best ?? 0, est[k]?.value ?? 0) || null]));

  frame({
    tab: 'lifts', title: '3대 기록',
    actions: '<button class="btn sm primary" id="addRec">+ 측정 기록</button>',
    body: `
      <p class="sub" style="margin:12px 2px 10px">칸을 누르면 그 종목 무게만 바로 기록합니다. ▲▼는 지난 측정 대비.</p>
      ${liftTiles(sum, { button: true })}
      <div style="margin-top:8px">${totalCard(sum)}</div>

      <div class="section-title"><h2>훈련 기반 추정 1RM</h2><span class="sub">훈련 일지의 3대 종목 세트</span></div>
      <div class="card flush"><ul class="list">${LIFTS.map(l => {
        const e = est[l.key];
        const over = e && isNum(sum[l.key].best) && e.value > sum[l.key].best;
        return `<li><div class="item">
          <i class="dot" style="background:${l.color}"></i>
          <div class="meta"><div class="name">${l.label}</div>
            <div class="sub">${e ? `${fmtNum(e.kg)}kg × ${e.reps}회 · ${fmtDate(e.date)}` : '훈련 일지에 기록이 없습니다'}</div></div>
          <div class="rank-val num">${e ? `${fmtNum(e.value)}<small>kg</small>` : '–'}
            ${over ? '<span class="rank-pr pr">최고 기록보다 높음</span>' : ''}</div>
        </div></li>`;
      }).join('')}</ul></div>
      <p class="hint">추정 1RM = 무게 × (1 + 0.025 × 횟수). 1회는 그 무게 그대로.</p>

      <div class="section-title"><h2>횟수별 중량표</h2><span class="sub">최고 기록·추정 1RM 중 높은 값 기준</span></div>
      <div class="card flush table-wrap"><table>
        <thead><tr><th>횟수</th>${LIFTS.map(l => `<th>${l.short}</th>`).join('')}</tr></thead>
        <tbody>${REP_ROWS.map(n => `<tr><td>${n}회</td>${LIFTS.map(l => `<td>${fmtNum(repWeight(base[l.key], n))}</td>`).join('')}</tr>`).join('')}</tbody>
      </table></div>
      <p class="hint">n회 중량 = 1RM ÷ (1 + 0.025 × n), 2.5kg 단위 내림 (PESANTE 회원 관리와 같은 공식)</p>

      <div class="section-title"><h2>기록 추이</h2></div>
      <div class="card">
        <div class="tabs" role="tablist">${CHART_TABS.map((t, i) => `<button role="tab" data-chart="${t.key}" aria-selected="${i === 0}">${t.label}</button>`).join('')}</div>
        <div id="chart"></div>
      </div>

      <div class="section-title"><h2>측정 히스토리</h2><span class="sub">눌러서 수정</span></div>
      ${records.length ? `<div class="card flush table-wrap"><table class="history">
        <thead><tr><th>날짜</th>${LIFTS.map(l => `<th>${l.short}</th>`).join('')}<th>합계</th><th>체중</th></tr></thead>
        <tbody>${[...records].reverse().map(r => `<tr data-id="${r.id}" tabindex="0">
          <td>${fmtDate(r.measured_on)}</td>
          ${LIFT_KEYS.map(k => `<td class="${marks.has(`${r.id}:${k}`) ? 'pr' : ''}">${fmtNum(r[k])}${marks.has(`${r.id}:${k}`) ? ' ▲' : ''}</td>`).join('')}
          <td>${fmtNum(totalOf(r))}</td><td>${fmtNum(r.bodyweight)}</td></tr>
          ${r.memo ? `<tr class="memo" data-id="${r.id}"><td colspan="6">${esc(r.memo)}</td></tr>` : ''}`).join('')}</tbody>
      </table></div><p class="hint"><span class="pr">▲</span> 이전 최고 기록을 넘은 PR</p>`
        : '<p class="empty-state card">아직 측정 기록이 없습니다.<br>위 칸이나 <b>+ 측정 기록</b>으로 시작하세요.</p>'}`,
  });

  const chartEl = $('#chart');
  const rows = records.map(r => ({ ...r, total: totalOf(r) }));
  const drawChart = (key) => {
    const series = key === 'all' ? LIFTS
      : key === 'total' ? [{ key: 'total', label: '3대 합계', color: 'var(--series-1)' }]
      : key === 'bodyweight' ? [{ key: 'bodyweight', label: '체중', color: 'var(--muted)' }]
      : [LIFT[key]];
    lineChart(chartEl, { records: rows, series });
  };
  drawChart('all');
  $$('[data-chart]').forEach(b => b.addEventListener('click', () => {
    $$('[data-chart]').forEach(x => x.setAttribute('aria-selected', x === b));
    drawChart(b.dataset.chart);
  }));

  $('#addRec').addEventListener('click', () => recordDialog(null, records));
  $$('button.tile[data-lift]').forEach(b => b.addEventListener('click', () => singleLiftDialog(b.dataset.lift, records)));
  $$('tr[data-id]').forEach(tr => {
    const open = () => recordDialog(records.find(r => r.id === Number(tr.dataset.id)), records);
    tr.addEventListener('click', open);
    tr.addEventListener('keydown', (e) => { if (e.key === 'Enter') open(); });
  });
}

const kgInput = (name, value, label) => `<label class="field"><span class="label">${label}</span>
  <span class="unit" data-unit="kg"><input name="${name}" type="text" inputmode="decimal" value="${isNum(value) ? fmtNum(value) : ''}" placeholder="–"></span></label>`;

// 측정 기록 추가·수정 팝업 (같은 날짜 기록이 있으면 서버가 입력한 칸만 합침)
function recordDialog(rec, records) {
  const dlg = openDialog(`<h2>${rec ? '측정 기록 수정' : '측정 기록 추가'}</h2>
    <form class="stack" id="recForm">
      <label class="field"><span class="label">날짜</span><input type="date" name="measured_on" max="${today()}" value="${rec?.measured_on ?? today()}" required></label>
      <div class="field-row">${kgInput('squat', rec?.squat, '스쿼트')}${kgInput('bench', rec?.bench, '벤치프레스')}</div>
      <div class="field-row">${kgInput('deadlift', rec?.deadlift, '데드리프트')}${kgInput('bodyweight', rec?.bodyweight, '체중')}</div>
      <label class="field"><span class="label">메모 (선택)</span><input name="memo" maxlength="500" value="${esc(rec?.memo ?? '')}" placeholder="예) 대회, 벨트 착용"></label>
      ${rec ? '' : '<p class="hint" id="mergeHint"></p>'}
      <div class="btn-row">${rec ? '<button type="button" class="btn danger" data-del>삭제</button>' : '<button type="button" class="btn" data-close>취소</button>'}
        <button class="btn primary">저장</button></div>
    </form>`);
  const f = $('#recForm', dlg);
  // 새 기록: 고른 날짜에 이미 기록이 있으면 알려 줌
  const hint = () => {
    const h = $('#mergeHint', dlg);
    if (!h) return;
    const ex = records.find(r => r.measured_on === f.measured_on.value);
    h.textContent = ex ? '이 날짜에 기록이 이미 있습니다. 입력한 칸만 바뀌고 비워 둔 칸은 그대로 둡니다.' : '';
  };
  f.measured_on.addEventListener('change', hint);
  hint();
  f.addEventListener('submit', async (e) => {
    e.preventDefault();
    const body = {
      measured_on: f.measured_on.value,
      squat: numOrNull(f.squat.value), bench: numOrNull(f.bench.value), deadlift: numOrNull(f.deadlift.value),
      bodyweight: numOrNull(f.bodyweight.value), memo: f.memo.value,
    };
    try {
      if (rec) await api('PUT', `/api/records/${rec.id}`, body);
      else await api('POST', '/api/records', body);
      dlg.close();
      toast('저장했습니다.');
      lifts().catch(fail);
    } catch (err) { toast(err.message, true); }
  });
  $('[data-del]', dlg)?.addEventListener('click', async () => {
    if (!await confirmDialog('이 측정 기록을 삭제할까요?', fmtDate(rec.measured_on), { ok: '삭제' })) return;
    try {
      await api('DELETE', `/api/records/${rec.id}`);
      dlg.close();
      toast('삭제했습니다.');
      lifts().catch(fail);
    } catch (err) { toast(err.message, true); }
  });
}

// 한 종목만 갱신: 날짜를 바꾸면 그 날짜에 이미 있는 값이 채워짐
function singleLiftDialog(key, records, preset = null) {
  const l = LIFT[key];
  const sum = liftSummary(records);
  const dlg = openDialog(`<h2>${l.label} 기록</h2>
    <form class="stack" id="oneForm">
      <label class="field"><span class="label">날짜</span><input type="date" name="d" max="${today()}" value="${preset?.date ?? today()}" required></label>
      ${kgInput('kg', preset?.kg ?? null, '무게 (1회 최대)')}
      <p class="hint">${isNum(sum[key].best) ? `지금 최고 기록: <b>${fmtKg(sum[key].best)}</b> (${fmtDate(sum[key].bestDate)})` : '첫 기록입니다.'}</p>
      <div class="btn-row"><button type="button" class="btn" data-close>취소</button><button class="btn primary">저장</button></div>
    </form>`);
  const f = $('#oneForm', dlg);
  const fill = () => {
    const ex = records.find(r => r.measured_on === f.d.value);
    if (ex && isNum(ex[key]) && !preset) f.kg.value = fmtNum(ex[key]);
  };
  f.d.addEventListener('change', fill);
  fill();
  f.kg.focus();
  f.addEventListener('submit', async (e) => {
    e.preventDefault();
    const kg = numOrNull(f.kg.value);
    if (!isNum(kg) || kg <= 0) { toast('무게를 입력해 주세요.', true); return; }
    try {
      await api('POST', '/api/records', { measured_on: f.d.value, [key]: kg });
      dlg.close();
      const best = sum[key].best;
      toast(isNum(best) && kg > best ? `🏆 ${l.short} 최고 기록 갱신! +${fmtNum(round1(kg - best))}kg` : '저장했습니다.');
      if (location.hash.startsWith('#/lifts')) lifts().catch(fail);
    } catch (err) { toast(err.message, true); }
  });
  return dlg;
}

// ── 훈련 일지: 달력 + 목록
async function log(month) {
  loading();
  const m = /^\d{4}-\d{2}$/.test(month || '') ? month : monthOf(today());
  const data = await api('GET', `/api/workouts?month=${m}`);
  const days = new Map();
  for (const w of data.workouts) days.set(w.date, (days.get(w.date) || 0) + 1);
  let vol = 0, sets = 0;
  for (const w of data.workouts) { const s = workoutStats(w); vol += s.volume; sets += s.sets; }
  const [y, mo] = m.split('-').map(Number);

  frame({
    tab: 'log', title: '훈련 일지',
    body: `
      <div class="month-nav">
        <a class="icon-btn" href="#/log?m=${shiftMonth(m, -1)}" aria-label="이전 달">‹</a>
        <b>${y}년 ${mo}월</b>
        <a class="icon-btn" href="#/log?m=${shiftMonth(m, 1)}" aria-label="다음 달" ${m >= monthOf(today()) ? 'hidden' : ''}>›</a>
      </div>
      <div class="card">${calendar(m, days)}</div>
      <div class="tiles" style="margin-top:8px">
        <div class="tile"><div class="k">훈련 일수</div><div class="v num">${days.size}<small>일</small></div></div>
        <div class="tile"><div class="k">세트</div><div class="v num">${sets}</div></div>
        <div class="tile"><div class="k">총 볼륨</div><div class="v num">${fmtVolume(vol)}</div></div>
      </div>
      <div class="section-title"><h2>${mo}월 훈련</h2><span class="sub">${data.workouts.length}개</span></div>
      ${data.workouts.length ? `<ul class="card flush list">${data.workouts.map(workoutItem).join('')}</ul>`
        : '<p class="empty-state card">이 달에는 훈련 기록이 없습니다.</p>'}
      <a class="btn primary fab" href="#/log/new">+ 훈련 기록</a>`,
  });
  $$('.cal [data-date]').forEach(b => b.addEventListener('click', () => {
    const d = b.dataset.date;
    const ws = data.workouts.filter(w => w.date === d);
    location.hash = ws.length === 1 ? `#/log/${ws[0].id}` : `#/log/new?date=${d}`;
  }));
}

function calendar(month, days) {
  const [y, m] = month.split('-').map(Number);
  const first = new Date(y, m - 1, 1).getDay();
  const n = new Date(y, m, 0).getDate();
  const t = today();
  let cells = '';
  for (let i = 0; i < first; i++) cells += '<span></span>';
  for (let d = 1; d <= n; d++) {
    const ds = `${month}-${String(d).padStart(2, '0')}`;
    const has = days.get(ds);
    cells += ds > t ? `<span class="day future">${d}</span>`
      : `<button class="day ${has ? 'on' : ''} ${ds === t ? 'today' : ''}" data-date="${ds}" aria-label="${fmtDay(ds)}${has ? ' 훈련함' : ''}">${d}</button>`;
  }
  return `<div class="cal">${['일', '월', '화', '수', '목', '금', '토'].map(d => `<b>${d}</b>`).join('')}${cells}</div>`;
}

// ── 훈련 기록 쓰기·수정
async function editor(id, query) {
  loading();
  let w;
  if (id) w = structuredClone((await api('GET', `/api/workouts/${id}`)).workout);
  else {
    const d = /^\d{4}-\d{2}-\d{2}$/.test(query.get('date') || '') ? query.get('date') : today();
    w = { date: d, title: '', comment: '', items: [] };
  }
  const lastCache = new Map(); // 종목 이름 → 지난번 기록
  let dirty = false;

  frame({
    title: id ? '훈련 기록 수정' : '훈련 기록',
    back: '#/log',
    actions: '<button class="btn sm primary" id="save">저장</button>',
    body: `
      <div class="card stack" style="margin-top:12px">
        <div class="field-row">
          <label class="field"><span class="label">날짜</span><input type="date" id="wDate" max="${today()}" value="${w.date}" required></label>
          <label class="field"><span class="label">제목 (선택)</span><input id="wTitle" maxlength="40" value="${esc(w.title ?? '')}" placeholder="예) 하체 데이"></label>
        </div>
      </div>
      <div id="items"></div>
      <button class="btn block" id="addEx" style="margin-top:12px">+ 종목 추가</button>
      <div class="card" style="margin-top:12px">
        <label class="field"><span class="label">메모</span><textarea id="wComment" maxlength="2000" placeholder="컨디션, 느낀 점 등">${esc(w.comment ?? '')}</textarea></label>
      </div>
      ${id ? '<button class="btn danger block" id="del" style="margin-top:20px">이 훈련 기록 삭제</button>' : ''}`,
  });

  const itemsEl = $('#items');
  const render = () => {
    itemsEl.innerHTML = w.items.map((it, i) => itemCard(it, i, lastCache.get(it.name), i === w.items.length - 1)).join('')
      || '<p class="empty-state">아래 <b>+ 종목 추가</b>로 오늘 한 운동을 넣으세요.</p>';
  };
  const loadLast = async (name) => {
    if (lastCache.has(name)) return;
    try {
      const q = new URLSearchParams({ name, before: $('#wDate').value, exclude: id || 0 });
      lastCache.set(name, await api('GET', `/api/workouts/last?${q}`));
    } catch { lastCache.set(name, null); }
  };
  render();
  Promise.all(w.items.map(it => loadLast(it.name))).then(render);

  // 입력은 다시 그리지 않고 값만 반영 (커서가 튀지 않게)
  itemsEl.addEventListener('input', (e) => {
    const el = e.target;
    const i = Number(el.closest('[data-i]')?.dataset.i);
    if (!Number.isInteger(i)) return;
    dirty = true;
    if (el.dataset.f === 'note') { w.items[i].note = el.value; return; }
    const s = Number(el.closest('[data-s]')?.dataset.s);
    if (!Number.isInteger(s)) return;
    w.items[i].sets[s][el.dataset.f] = numOrNull(el.value);
    if (el.dataset.f !== 'rpe') {
      const out = $(`[data-i="${i}"] .e1rm`, itemsEl);
      if (out) out.innerHTML = e1rmText(w.items[i]);
    }
  });
  itemsEl.addEventListener('change', (e) => {
    const el = e.target;
    if (el.dataset.f !== 'lift') return;
    const i = Number(el.closest('[data-i]').dataset.i);
    w.items[i].lift = el.value || null;
    dirty = true;
    render();
  });
  itemsEl.addEventListener('click', (e) => {
    const b = e.target.closest('button[data-act]');
    if (!b) return;
    const i = Number(b.closest('[data-i]').dataset.i);
    const it = w.items[i];
    const act = b.dataset.act;
    dirty = true;
    if (act === 'addSet') {
      const last = it.sets.at(-1);
      it.sets.push(last ? { kg: last.kg, reps: last.reps, rpe: null } : { kg: null, reps: null, rpe: null });
    } else if (act === 'delSet') it.sets.splice(Number(b.closest('[data-s]').dataset.s), 1);
    else if (act === 'delEx') w.items.splice(i, 1);
    else if (act === 'up' && i > 0) [w.items[i - 1], w.items[i]] = [w.items[i], w.items[i - 1]];
    else if (act === 'down' && i < w.items.length - 1) [w.items[i + 1], w.items[i]] = [w.items[i], w.items[i + 1]];
    else if (act === 'copyLast') {
      const l = lastCache.get(it.name);
      if (l?.sets?.length) it.sets = l.sets.map(s => ({ kg: s.kg, reps: s.reps, rpe: null }));
    }
    render();
    if (act === 'addSet') $$(`[data-i="${i}"] input[data-f="kg"]`, itemsEl).at(-1)?.focus();
  });

  $('#addEx').addEventListener('click', () => pickExercise(async (name, lift) => {
    w.items.push({ name, lift, sets: [{ kg: null, reps: null, rpe: null }], note: '' });
    dirty = true;
    render();
    $$('.ex-card', itemsEl).at(-1)?.scrollIntoView({ behavior: 'smooth', block: 'center' });
    await loadLast(name);
    render();
  }));
  ['#wDate', '#wTitle', '#wComment'].forEach(s => $(s).addEventListener('input', () => { dirty = true; }));
  $('#wDate').addEventListener('change', () => { lastCache.clear(); Promise.all(w.items.map(it => loadLast(it.name))).then(render); });

  $('#save').addEventListener('click', async () => {
    const body = {
      date: $('#wDate').value, title: $('#wTitle').value, comment: $('#wComment').value,
      items: w.items.map(it => ({ ...it, sets: it.sets.filter(s => isNum(s.kg) || isNum(s.reps)) })),
    };
    try {
      // 3대 1회 성공 무게가 최고 기록을 넘었는지 (저장 전 기록 기준)
      const sum = liftSummary(await loadRecords());
      const saved = id ? await api('PUT', `/api/workouts/${id}`, body) : await api('POST', '/api/workouts', body);
      dirty = false;
      toast('저장했습니다.');
      const prs = newSinglePrs(saved.workout, sum);
      if (prs.length) await offerPrRecord(prs, saved.workout.date);
      location.hash = '#/log' + (monthOf(saved.workout.date) !== monthOf(today()) ? `?m=${monthOf(saved.workout.date)}` : '');
    } catch (err) { toast(err.message, true); }
  });
  $('#del')?.addEventListener('click', async () => {
    if (!await confirmDialog('이 훈련 기록을 삭제할까요?', fmtDay(w.date), { ok: '삭제' })) return;
    try {
      await api('DELETE', `/api/workouts/${id}`);
      dirty = false;
      toast('삭제했습니다.');
      location.hash = '#/log';
    } catch (err) { toast(err.message, true); }
  });
  leaveGuard = () => dirty;
}

// 훈련에서 1회 최고 무게를 넘었으면 3대 기록에도 남길지 물어봄
async function offerPrRecord(prs, date) {
  const text = prs.map(p => `${LIFT[p.lift].label} <b>${fmtKg(p.kg)}</b>`).join(', ');
  if (!await confirmDialog('🏆 3대 최고 기록 갱신!', `${text} 1회 성공. 3대 기록에도 남길까요?`, { ok: '3대 기록에 추가' })) return;
  try {
    await api('POST', '/api/records', { measured_on: date, ...Object.fromEntries(prs.map(p => [p.lift, p.kg])) });
    toast('3대 기록에 추가했습니다.');
  } catch (err) { toast(err.message, true); }
}

function e1rmText(it) {
  if (!it.lift) return '';
  let best = null;
  for (const s of it.sets) { const v = e1rm(s.kg, s.reps); if (v !== null && (best === null || v > best)) best = v; }
  return best === null ? '' : `추정 1RM <b class="num">${fmtNum(best)}kg</b>`;
}

function itemCard(it, i, last, isLast) {
  const lastText = last?.sets?.length
    ? `지난번 ${fmtDate(last.date).slice(5)}: ${last.sets.map(s => `${isNum(s.kg) ? fmtNum(s.kg) : '–'}×${s.reps ?? '–'}`).join(', ')}`
    : '';
  return `<div class="card ex-card" data-i="${i}">
    <div class="row between ex-head">
      <div class="grow"><b>${esc(it.name)}</b>
        <select data-f="lift" class="lift-select" aria-label="3대 기록 집계">
          <option value="">3대 집계 안 함</option>
          ${LIFTS.map(l => `<option value="${l.key}" ${it.lift === l.key ? 'selected' : ''}>${l.short}로 집계</option>`).join('')}
        </select></div>
      <button class="icon-btn" data-act="up" aria-label="위로" ${i === 0 ? 'disabled' : ''}>↑</button>
      <button class="icon-btn" data-act="down" aria-label="아래로" ${isLast ? 'disabled' : ''}>↓</button>
      <button class="icon-btn" data-act="delEx" aria-label="종목 삭제">✕</button>
    </div>
    ${lastText ? `<div class="last row"><span class="sub grow">${esc(lastText)}</span>
      ${it.sets.every(s => !isNum(s.kg) && !isNum(s.reps)) ? '<button class="btn sm" data-act="copyLast">그대로</button>' : ''}</div>` : ''}
    <div class="sets">
      <div class="set-row head"><span>세트</span><span>무게(kg)</span><span>횟수</span><span>RPE</span><span></span></div>
      ${it.sets.map((s, j) => `<div class="set-row" data-s="${j}">
        <span class="set-no">${j + 1}</span>
        <input data-f="kg" type="text" inputmode="decimal" value="${isNum(s.kg) ? fmtNum(s.kg) : ''}" placeholder="–" aria-label="${j + 1}세트 무게">
        <input data-f="reps" type="text" inputmode="numeric" value="${s.reps ?? ''}" placeholder="–" aria-label="${j + 1}세트 횟수">
        <input data-f="rpe" type="text" inputmode="decimal" value="${s.rpe ?? ''}" placeholder="–" aria-label="${j + 1}세트 RPE">
        <button class="icon-btn sm" data-act="delSet" aria-label="${j + 1}세트 삭제">−</button>
      </div>`).join('')}
    </div>
    <div class="row between" style="margin-top:8px">
      <button class="btn sm" data-act="addSet">+ 세트</button>
      <span class="sub e1rm">${e1rmText(it)}</span>
    </div>
    <input data-f="note" class="ex-note" maxlength="200" value="${esc(it.note ?? '')}" placeholder="종목 메모 (선택)">
  </div>`;
}

// 종목 고르기 팝업: 검색 · 최근에 쓴 종목 · 기본 목록 · 직접 입력
async function pickExercise(onPick) {
  let recent = [];
  try { recent = (await api('GET', '/api/workouts/last')).names.slice(0, 12); } catch { /* 없어도 됨 */ }
  const chip = (name, lift) => `<button class="ex-chip" data-name="${esc(name)}" data-lift="${lift ?? ''}">${esc(name)}${lift ? `<i>${LIFT[lift].short}</i>` : ''}</button>`;
  const dlg = openDialog(`<h2>종목 추가</h2>
    <form id="exForm" class="row"><input id="exQ" placeholder="검색하거나 새 종목 이름 입력" maxlength="40" autocomplete="off"><button class="btn primary">추가</button></form>
    <div class="ex-pick">
      ${recent.length ? `<div class="ex-group" data-g><h3>최근</h3><div class="chips">${recent.map(r => chip(r.name, r.lift)).join('')}</div></div>` : ''}
      ${GROUPS.map(g => `<div class="ex-group" data-g><h3>${g.name}</h3><div class="chips">${g.items.map(it => chip(it.name, it.lift)).join('')}</div></div>`).join('')}
    </div>
    <button class="btn block" data-close style="margin-top:12px">닫기</button>`, { className: 'tall' });
  const q = $('#exQ', dlg);
  const pick = (name, lift) => { dlg.close(); onPick(name, lift); };
  q.addEventListener('input', () => {
    const s = q.value.trim().replace(/\s/g, '');
    $$('.ex-chip', dlg).forEach(c => { c.hidden = !!s && !c.dataset.name.replace(/\s/g, '').includes(s); });
    $$('[data-g]', dlg).forEach(g => { g.hidden = !$$('.ex-chip', g).some(c => !c.hidden); });
  });
  $('#exForm', dlg).addEventListener('submit', (e) => {
    e.preventDefault();
    const name = q.value.trim();
    if (!name) return;
    const found = recent.find(r => r.name === name);
    pick(name, found ? found.lift : presetLift(name));
  });
  $$('.ex-chip', dlg).forEach(c => c.addEventListener('click', () => pick(c.dataset.name, c.dataset.lift || null)));
}

// ── 설정
function settings() {
  const theme = localStorage.getItem('theme') || 'auto';
  frame({
    tab: 'settings', title: '설정',
    body: `
      <div class="section-title"><h2>화면 모드</h2></div>
      <div class="card"><div class="seg" role="radiogroup">
        ${[['auto', '자동'], ['light', '라이트'], ['dark', '다크']].map(([k, l]) => `<label><input type="radio" name="theme" value="${k}" ${theme === k ? 'checked' : ''}><span>${l}</span></label>`).join('')}
      </div></div>

      <div class="section-title"><h2>백업</h2></div>
      <div class="card stack">
        <p class="sub">서버(PC)에는 매일 자동으로 <code>data/backups/</code>에 백업됩니다. 휴대폰에 따로 보관하려면 파일로 내려받으세요.</p>
        <a class="btn block" href="/api/export" download>⬇ 백업 파일 내려받기 (JSON)</a>
        <label class="btn block" for="importFile">⬆ 백업 파일로 되돌리기</label>
        <input type="file" id="importFile" accept="application/json,.json" hidden>
      </div>

      <div class="section-title"><h2>비밀번호 변경</h2></div>
      <form class="card stack" id="pwForm">
        <label class="field"><span class="label">지금 비밀번호</span><input type="password" name="current" autocomplete="current-password" required></label>
        <label class="field"><span class="label">새 비밀번호 (8자 이상)</span><input type="password" name="password" minlength="8" autocomplete="new-password" required></label>
        <button class="btn block">변경</button>
        <p class="hint">바꾸면 다른 기기에서는 다시 로그인해야 합니다.</p>
      </form>

      <button class="btn block" id="logout" style="margin-top:24px">로그아웃</button>`,
  });
  $$('input[name=theme]').forEach(r => r.addEventListener('change', () => {
    if (r.value === 'auto') localStorage.removeItem('theme'); else localStorage.setItem('theme', r.value);
    applyTheme();
  }));
  $('#importFile').addEventListener('change', async (e) => {
    const file = e.target.files[0];
    e.target.value = '';
    if (!file) return;
    let data;
    try { data = JSON.parse(await file.text()); } catch { toast('백업 파일을 읽을 수 없습니다.', true); return; }
    const n = `측정 기록 ${data.records?.length ?? 0}개, 훈련 ${data.workouts?.length ?? 0}개`;
    if (!await confirmDialog('백업 파일로 되돌릴까요?', `지금 기록은 모두 지워지고 파일 내용(${esc(n)})으로 바뀝니다.`, { ok: '되돌리기' })) return;
    try {
      const r = await api('POST', '/api/import', data);
      toast(`되돌렸습니다. (측정 ${r.records}개, 훈련 ${r.workouts}개)`);
    } catch (err) { toast(err.message, true); }
  });
  $('#pwForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    const f = e.target;
    try {
      await api('POST', '/api/auth/password', { current: f.current.value, password: f.password.value });
      f.reset();
      toast('비밀번호를 바꿨습니다.');
    } catch (err) { toast(err.message, true); }
  });
  $('#logout').addEventListener('click', async () => {
    await api('POST', '/api/auth/logout').catch(() => {});
    showLogin();
  });
}

// ── 주소(#)에 따라 화면 고르기
let leaveGuard = null;
let lastHash = location.hash;
async function route() {
  const [path, qs] = (location.hash.slice(1) || '/').split('?');
  const query = new URLSearchParams(qs || '');
  leaveGuard = null;
  $$('dialog[open]').forEach(d => d.close()); // 화면이 바뀌면 떠 있던 팝업은 닫음
  try {
    if (path === '/' || path === '') await home();
    else if (path === '/lifts') await lifts();
    else if (path === '/log') await log(query.get('m'));
    else if (path === '/log/new') await editor(null, query);
    else if (/^\/log\/\d+$/.test(path)) await editor(Number(path.split('/')[2]), query);
    else if (path === '/settings') settings();
    else location.hash = '#/';
  } catch (e) { fail(e); }
}
window.addEventListener('hashchange', async () => {
  // 쓰던 훈련 기록이 저장되지 않았으면 확인
  if (leaveGuard?.()) {
    const go = location.hash;
    history.replaceState(null, '', lastHash);
    if (!await confirmDialog('저장하지 않고 나갈까요?', '입력한 내용이 사라집니다.', { ok: '나가기' })) return;
    leaveGuard = null;
    history.replaceState(null, '', go);
  }
  lastHash = location.hash;
  route();
});
window.addEventListener('beforeunload', (e) => { if (leaveGuard?.()) e.preventDefault(); });

route();
if ('serviceWorker' in navigator) navigator.serviceWorker.register('/sw.js').catch(() => {});
