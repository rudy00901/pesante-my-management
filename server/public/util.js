// 화면 공용 도우미 (표시 형식, API 호출, 토스트, 팝업)
import { isNum } from './calc.js';

export function esc(v) {
  return String(v ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
}
export function fmtNum(v) {
  if (!isNum(v)) return '–';
  return Number.isInteger(v) ? String(v) : v.toFixed(1);
}
export const fmtKg = (v) => (isNum(v) ? `${fmtNum(v)}kg` : '–');
export function fmtDate(s) {
  if (!s) return '–';
  const [y, m, d] = s.split('-');
  return `${y}.${m}.${d}`;
}
export function fmtShort(s) {
  if (!s) return '';
  const [, m, d] = s.split('-');
  return `${m}.${d}`;
}
const DOW = ['일', '월', '화', '수', '목', '금', '토'];
export function fmtDay(s) {
  const d = new Date(s + 'T00:00:00');
  return `${d.getMonth() + 1}월 ${d.getDate()}일 (${DOW[d.getDay()]})`;
}
export function fmtVolume(v) {
  if (!isNum(v) || v <= 0) return '–';
  return v >= 1000 ? `${(v / 1000).toFixed(1)}t` : `${Math.round(v)}kg`;
}
export const today = () => new Date(Date.now() - new Date().getTimezoneOffset() * 60000).toISOString().slice(0, 10);
export const monthOf = (d) => d.slice(0, 7);
export function shiftMonth(month, n) {
  const [y, m] = month.split('-').map(Number);
  const d = new Date(y, m - 1 + n, 1);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
}
/** 입력칸 값 → 숫자 (비었으면 null) */
export const numOrNull = (v) => {
  const s = String(v ?? '').trim().replace(',', '.');
  if (!s) return null;
  const n = Number(s);
  return Number.isFinite(n) ? n : null;
};

// ── API: 401이면 로그인 화면으로
export class ApiError extends Error {
  constructor(status, message) { super(message); this.status = status; }
}
export async function api(method, url, body) {
  let res;
  try {
    res = await fetch(url, {
      method,
      headers: body === undefined ? {} : { 'Content-Type': 'application/json' },
      body: body === undefined ? undefined : JSON.stringify(body),
      credentials: 'same-origin',
    });
  } catch {
    throw new ApiError(0, '서버에 연결할 수 없습니다. 인터넷 연결을 확인해 주세요.');
  }
  const data = await res.json().catch(() => ({}));
  if (!res.ok) {
    if (res.status === 401 && !url.startsWith('/api/auth/')) window.dispatchEvent(new Event('need-login'));
    throw new ApiError(res.status, data.error || '요청을 처리하지 못했습니다.');
  }
  return data;
}

let toastTimer;
export function toast(msg, error = false) {
  let el = document.querySelector('.toast');
  if (!el) { el = document.createElement('div'); el.className = 'toast'; el.setAttribute('role', 'status'); document.body.append(el); }
  el.textContent = msg;
  el.classList.toggle('error', error);
  el.hidden = false;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => { el.hidden = true; }, 2600);
}

/** 팝업 열기: html을 넣은 <dialog>를 띄우고, 닫히면 지움. 돌려준 dialog에서 이벤트를 연결 */
export function openDialog(html, { className = '' } = {}) {
  const dlg = document.createElement('dialog');
  if (className) dlg.className = className;
  dlg.innerHTML = `<div class="dlg">${html}</div>`;
  document.body.append(dlg);
  dlg.addEventListener('close', () => dlg.remove());
  dlg.addEventListener('click', (e) => { if (e.target === dlg) dlg.close(); });
  dlg.querySelectorAll('[data-close]').forEach(b => b.addEventListener('click', () => dlg.close()));
  dlg.showModal();
  return dlg;
}

/** 확인 팝업 → Promise<boolean> */
export function confirmDialog(title, body = '', { ok = '확인', danger = false } = {}) {
  return new Promise((resolve) => {
    const dlg = openDialog(`<h2>${esc(title)}</h2>${body ? `<p class="sub" style="margin-bottom:18px">${body}</p>` : ''}
      <div class="btn-row"><button class="btn" data-close>취소</button><button class="btn primary ${danger ? 'danger-fill' : ''}" data-ok>${esc(ok)}</button></div>`);
    let result = false;
    dlg.querySelector('[data-ok]').addEventListener('click', () => { result = true; dlg.close(); });
    dlg.addEventListener('close', () => resolve(result));
  });
}
