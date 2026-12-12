// 의존성 없는 SVG 꺾은선 차트 (호버/터치 툴팁, 범례, 직접 라벨)
// PESANTE 회원 관리(public/chart.js)에서 가져옴. x 라벨을 월(YY.MM) 대신 날짜(MM.DD)로 바꿈
import { esc, fmtNum, fmtShort, fmtDate } from './util.js';
import { isNum } from './calc.js';

function niceStep(range, ticks) {
  const raw = range / ticks;
  const mag = 10 ** Math.floor(Math.log10(raw));
  const n = raw / mag;
  return (n <= 1 ? 1 : n <= 2 ? 2 : n <= 2.5 ? 2.5 : n <= 5 ? 5 : 10) * mag;
}

/**
 * @param {HTMLElement} el
 * @param {{ records: object[], series: {key:string,label:string,color:string,unit?:string}[], height?: number }} opts
 *   unit: 값 뒤에 붙일 단위 (기본 'kg', 예: '%', '')
 */
export function lineChart(el, { records, series, height = 230 }) {
  el.classList.add('chart');
  const rows = records.filter(r => series.some(s => isNum(r[s.key])));
  if (!rows.length) {
    el.innerHTML = '<p class="empty">아직 기록이 없습니다.</p>';
    return;
  }

  const legend = series.length > 1
    ? `<div class="legend">${series.map(s => `<span><i style="background:${s.color}"></i>${esc(s.label)}</span>`).join('')}</div>`
    : '';
  el.innerHTML = `${legend}<div class="chart-plot"><svg role="img" aria-label="${esc(series.map(s => s.label).join(', '))} 기록 추이"></svg><div class="tooltip" hidden></div></div>`;
  const plot = el.querySelector('.chart-plot');
  const svg = el.querySelector('svg');
  const tip = el.querySelector('.tooltip');

  let lastWidth = 0;
  const draw = () => {
    const W = Math.max(260, Math.round(plot.clientWidth));
    if (W === lastWidth) return;
    lastWidth = W;
    const H = height;
    const m = { l: 40, r: series.length > 1 ? 64 : 40, t: 14, b: 28 };
    const iw = W - m.l - m.r;
    const ih = H - m.t - m.b;

    const vals = rows.flatMap(r => series.map(s => r[s.key]).filter(isNum));
    let lo = Math.min(...vals), hi = Math.max(...vals);
    if (lo === hi) { lo -= 10; hi += 10; }
    const pad = (hi - lo) * 0.12;
    const step = niceStep(hi - lo + pad * 2, 4);
    lo = Math.max(0, Math.floor((lo - pad) / step) * step);
    hi = Math.ceil((hi + pad) / step) * step;

    const x = (i) => m.l + (rows.length === 1 ? iw / 2 : (i / (rows.length - 1)) * iw);
    const y = (v) => m.t + ih - ((v - lo) / (hi - lo)) * ih;

    let g = '';
    for (let v = lo; v <= hi + 1e-9; v += step) {
      g += `<line class="grid" x1="${m.l}" x2="${W - m.r}" y1="${y(v)}" y2="${y(v)}"/>`;
      g += `<text class="tick" x="${m.l - 8}" y="${y(v) + 4}" text-anchor="end">${fmtNum(v)}</text>`;
    }
    g += `<line class="axis" x1="${m.l}" x2="${W - m.r}" y1="${m.t + ih}" y2="${m.t + ih}"/>`;

    // x 라벨: 너무 촘촘하면 건너뛰기
    const every = Math.max(1, Math.ceil(rows.length / Math.floor(iw / 44)));
    rows.forEach((r, i) => {
      if (i % every === 0 || i === rows.length - 1) {
        g += `<text class="tick" x="${x(i)}" y="${H - 8}" text-anchor="middle">${fmtShort(r.measured_on)}</text>`;
      }
    });

    const labels = [];
    for (const s of series) {
      const pts = rows.map((r, i) => isNum(r[s.key]) ? [x(i), y(r[s.key]), r[s.key]] : null).filter(Boolean);
      if (!pts.length) continue;
      if (pts.length > 1) {
        g += `<polyline class="line" style="stroke:${s.color}" points="${pts.map(p => `${p[0]},${p[1]}`).join(' ')}"/>`;
      }
      for (const p of pts) g += `<circle class="dot" cx="${p[0]}" cy="${p[1]}" r="4" style="fill:${s.color}"/>`;
      const last = pts.at(-1);
      labels.push({ y: last[1], x: last[0], text: series.length > 1 ? `${s.short ?? s.label} ${fmtNum(last[2])}` : `${fmtNum(last[2])}${s.unit ?? 'kg'}` });
    }
    // 직접 라벨 겹침 방지
    labels.sort((a, b) => a.y - b.y);
    for (let i = 1; i < labels.length; i++) {
      if (labels[i].y - labels[i - 1].y < 14) labels[i].y = labels[i - 1].y + 14;
    }
    for (const l of labels) {
      const lx = series.length > 1 ? W - m.r + 8 : l.x;
      const anchor = series.length > 1 ? 'start' : 'middle';
      const ly = series.length > 1 ? l.y + 4 : l.y - 10;
      g += `<text class="dlabel" x="${lx}" y="${ly}" text-anchor="${anchor}">${esc(l.text)}</text>`;
    }

    g += `<line class="crosshair" y1="${m.t}" y2="${m.t + ih}" visibility="hidden"/>`;
    g += `<rect class="hit" x="${m.l - 12}" y="0" width="${iw + 24}" height="${H}" fill="transparent"/>`;

    svg.setAttribute('viewBox', `0 0 ${W} ${H}`);
    svg.setAttribute('width', W);
    svg.setAttribute('height', H);
    svg.innerHTML = g;

    const cross = svg.querySelector('.crosshair');
    const hit = svg.querySelector('.hit');
    const show = (evt) => {
      const rect = svg.getBoundingClientRect();
      const px = (evt.clientX - rect.left) * (W / rect.width);
      let idx = 0, best = Infinity;
      rows.forEach((_, i) => { const d = Math.abs(x(i) - px); if (d < best) { best = d; idx = i; } });
      const r = rows[idx];
      cross.setAttribute('x1', x(idx));
      cross.setAttribute('x2', x(idx));
      cross.setAttribute('visibility', 'visible');
      tip.innerHTML = `<div class="tip-date">${fmtDate(r.measured_on)}</div>` + series.map(s =>
        `<div class="tip-row"><i style="background:${s.color}"></i><span>${esc(s.label)}</span><b>${isNum(r[s.key]) ? fmtNum(r[s.key]) + (s.unit ?? 'kg') : '–'}</b></div>`
      ).join('');
      tip.hidden = false;
      // 위치는 CSS 픽셀(clientWidth) 기준 — 큰글씨 모드(zoom)에서도 툴팁이 점 위에 오도록
      const cw = svg.clientWidth || rect.width;
      const tx = (x(idx) / W) * cw;
      const tw = tip.offsetWidth;
      tip.style.left = `${Math.min(Math.max(0, tx - tw / 2), cw - tw)}px`;
    };
    const hide = () => { cross.setAttribute('visibility', 'hidden'); tip.hidden = true; };
    hit.addEventListener('pointermove', show);
    hit.addEventListener('pointerdown', show);
    hit.addEventListener('pointerleave', hide);
  };

  draw();
  if (el._ro) el._ro.disconnect();
  el._ro = new ResizeObserver(draw);
  el._ro.observe(plot);
}
