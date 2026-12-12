// PESANTE 개인 운동 기록 서버
// - 3대 기록(스쿼트·벤치프레스·데드리프트·체중) 측정 기록
// - 일일 훈련 일지(종목 · 세트별 무게·횟수 · 메모)
// - 데이터: data/training.db (Node 내장 SQLite, 따로 설치할 패키지 없음)
// - 화면: public/ (휴대폰 Chrome에서 '앱 설치'로 홈 화면 앱처럼 사용)
// 구조는 PESANTE 회원 관리(server.js)를 따름: 한 파일 서버 + JSON API + 정적 파일
import http from 'node:http';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import crypto from 'node:crypto';
import { DatabaseSync } from 'node:sqlite';
import { fileURLToPath } from 'node:url';
import { LIFT_KEYS } from './public/calc.js';

const ROOT = path.dirname(fileURLToPath(import.meta.url));
const PUBLIC = path.join(ROOT, 'public');

const MAX_ITEMS = 30;
const MAX_SETS = 30;
const SESSION_DAYS = 180;

export class HttpError extends Error {
  constructor(status, message) { super(message); this.status = status; }
}

// ── 값 검사 도우미
const isDate = (v) => typeof v === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(v) && !Number.isNaN(Date.parse(v + 'T00:00:00Z'))
  && new Date(v + 'T00:00:00Z').toISOString().slice(0, 10) === v;
const isMonth = (v) => /^\d{4}-(0[1-9]|1[0-2])$/.test(v || '');
const localToday = () => new Date(Date.now() - new Date().getTimezoneOffset() * 60000).toISOString().slice(0, 10);

function txt(v, max) {
  if (v === undefined || v === null) return null;
  const s = String(v).trim().slice(0, max);
  return s || null;
}
// 숫자 칸: 비우면 null, 범위 밖이면 오류, 소수 첫째 자리까지
function num(v, { min, max, label }) {
  if (v === '' || v === null || v === undefined) return null;
  const n = Number(v);
  if (!Number.isFinite(n) || n < min || n > max) throw new HttpError(400, `${label}은(는) ${min}~${max} 사이로 입력해 주세요.`);
  return Math.round(n * 10) / 10;
}
function dateOf(v) {
  if (!isDate(v)) throw new HttpError(400, '날짜를 골라 주세요.');
  if (v > localToday()) throw new HttpError(400, '미래 날짜는 기록할 수 없습니다.');
  return v;
}

// 3대 측정 기록 한 줄 검사 (비운 칸은 null)
function recordOf(b) {
  return {
    measured_on: dateOf(b.measured_on),
    squat: num(b.squat, { min: 0, max: 600, label: '스쿼트' }),
    bench: num(b.bench, { min: 0, max: 600, label: '벤치프레스' }),
    deadlift: num(b.deadlift, { min: 0, max: 600, label: '데드리프트' }),
    bodyweight: num(b.bodyweight, { min: 20, max: 300, label: '체중' }),
    memo: txt(b.memo, 500),
  };
}

// 훈련 일지 검사 → 저장할 값
function workoutOf(b) {
  const date = dateOf(b.date);
  const items = Array.isArray(b.items) ? b.items : [];
  if (items.length > MAX_ITEMS) throw new HttpError(400, `종목은 한 번에 ${MAX_ITEMS}개까지 기록할 수 있습니다.`);
  const clean = items.map(it => {
    const name = txt(it?.name, 40);
    if (!name) throw new HttpError(400, '종목 이름을 입력해 주세요.');
    const lift = LIFT_KEYS.includes(it?.lift) ? it.lift : null;
    const sets = (Array.isArray(it?.sets) ? it.sets : []).slice(0, MAX_SETS).map(s => ({
      kg: num(s?.kg, { min: 0, max: 600, label: '무게' }),
      reps: (() => { const r = num(s?.reps, { min: 0, max: 1000, label: '횟수' }); return r === null ? null : Math.round(r); })(),
      rpe: num(s?.rpe, { min: 1, max: 10, label: 'RPE' }),
    })).filter(s => s.kg !== null || s.reps !== null);
    return { name, lift, sets, note: txt(it?.note, 200) };
  });
  const comment = txt(b.comment, 2000);
  const title = txt(b.title, 40);
  if (!clean.length && !comment) throw new HttpError(400, '종목을 하나 이상 추가하거나 메모를 입력해 주세요.');
  return { date, title, comment, items: JSON.stringify(clean) };
}

// ── 데이터베이스
export function openDb(file) {
  fs.mkdirSync(path.dirname(file), { recursive: true });
  const db = new DatabaseSync(file);
  db.exec(`
    PRAGMA journal_mode = WAL;
    PRAGMA foreign_keys = ON;
    CREATE TABLE IF NOT EXISTS settings (key TEXT PRIMARY KEY, value TEXT NOT NULL);
    CREATE TABLE IF NOT EXISTS sessions (
      token TEXT PRIMARY KEY,
      expires_at INTEGER NOT NULL
    );
    CREATE TABLE IF NOT EXISTS records (
      id INTEGER PRIMARY KEY,
      measured_on TEXT NOT NULL UNIQUE,     -- 같은 날짜 기록은 한 줄 (입력한 칸만 합침)
      squat REAL, bench REAL, deadlift REAL, bodyweight REAL,
      memo TEXT,
      created_at TEXT NOT NULL DEFAULT (datetime('now','localtime')),
      updated_at TEXT NOT NULL DEFAULT (datetime('now','localtime'))
    );
    CREATE TABLE IF NOT EXISTS workouts (
      id INTEGER PRIMARY KEY,
      date TEXT NOT NULL,
      title TEXT,
      comment TEXT,
      items TEXT NOT NULL DEFAULT '[]',     -- [{ name, lift(squat|bench|deadlift|null), sets:[{kg,reps,rpe}], note }]
      created_at TEXT NOT NULL DEFAULT (datetime('now','localtime')),
      updated_at TEXT NOT NULL DEFAULT (datetime('now','localtime'))
    );
    CREATE INDEX IF NOT EXISTS idx_workouts_date ON workouts(date);
  `);
  return db;
}

const pubWorkout = (r) => {
  let items = [];
  try { items = JSON.parse(r.items) || []; } catch { /* 깨진 값 */ }
  return { id: r.id, date: r.date, title: r.title, comment: r.comment, items, updated_at: r.updated_at };
};

// ── 비밀번호 (scrypt) · 로그인 세션 (쿠키)
const hashPw = (pw, salt = crypto.randomBytes(16).toString('hex')) =>
  `${salt}:${crypto.scryptSync(pw, salt, 32).toString('hex')}`;
function checkPw(pw, stored) {
  const [salt, hex] = String(stored).split(':');
  if (!salt || !hex) return false;
  const a = Buffer.from(hex, 'hex');
  const b = crypto.scryptSync(pw, salt, 32);
  return a.length === b.length && crypto.timingSafeEqual(a, b);
}
const cookieOf = (req, name) => {
  for (const part of (req.headers.cookie || '').split(';')) {
    const [k, ...v] = part.trim().split('=');
    if (k === name) return decodeURIComponent(v.join('='));
  }
  return null;
};

async function readJson(req, limit = 5 * 1024 * 1024) {
  const chunks = [];
  let size = 0;
  for await (const c of req) {
    size += c.length;
    if (size > limit) throw new HttpError(413, '보낸 데이터가 너무 큽니다.');
    chunks.push(c);
  }
  if (!size) return {};
  try { return JSON.parse(Buffer.concat(chunks).toString('utf8')); } catch { throw new HttpError(400, '잘못된 요청입니다.'); }
}

const TYPES = {
  '.html': 'text/html; charset=utf-8', '.js': 'text/javascript; charset=utf-8', '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8', '.webmanifest': 'application/manifest+json; charset=utf-8',
  '.png': 'image/png', '.svg': 'image/svg+xml', '.ico': 'image/x-icon', '.webp': 'image/webp',
};

export function createApp({ dataDir = path.join(ROOT, 'data') } = {}) {
  const db = openDb(path.join(dataDir, 'training.db'));
  const getSetting = (k) => db.prepare('SELECT value FROM settings WHERE key = ?').get(k)?.value ?? null;
  const setSetting = (k, v) => db.prepare('INSERT INTO settings(key, value) VALUES(?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value').run(k, v);

  // 로그인 시도 제한: 10분 동안 10번 틀리면 잠시 막음
  const fails = [];
  const tooMany = () => { const t = Date.now() - 10 * 60e3; while (fails.length && fails[0] < t) fails.shift(); return fails.length >= 10; };

  const newSession = (res, req) => {
    const token = crypto.randomBytes(32).toString('hex');
    db.prepare('INSERT INTO sessions(token, expires_at) VALUES(?, ?)').run(token, Date.now() + SESSION_DAYS * 864e5);
    const secure = req.headers['x-forwarded-proto'] === 'https' || req.socket.encrypted ? '; Secure' : '';
    res.setHeader('Set-Cookie', `sid=${token}; Path=/; HttpOnly; SameSite=Lax; Max-Age=${SESSION_DAYS * 86400}${secure}`);
  };
  const loggedIn = (req) => {
    const t = cookieOf(req, 'sid');
    if (!t) return false;
    db.prepare('DELETE FROM sessions WHERE expires_at < ?').run(Date.now());
    return !!db.prepare('SELECT 1 FROM sessions WHERE token = ?').get(t);
  };

  // ── 라우트
  const routes = [];
  const route = (method, pattern, handler, { auth = true } = {}) => {
    const keys = [];
    const re = new RegExp('^' + pattern.replace(/:(\w+)/g, (_, k) => { keys.push(k); return '([^/]+)'; }) + '$');
    routes.push({ method, re, keys, handler, auth });
  };
  const idParam = (v) => { const n = Number(v); if (!Number.isInteger(n) || n <= 0) throw new HttpError(404, '찾을 수 없습니다.'); return n; };

  // 인증
  route('GET', '/api/auth/status', (req) => ({ hasPassword: !!getSetting('password'), loggedIn: loggedIn(req) }), { auth: false });
  route('POST', '/api/auth/setup', async (req, _p, _u, res) => {
    if (getSetting('password')) throw new HttpError(409, '비밀번호가 이미 설정되어 있습니다.');
    const b = await readJson(req);
    if (typeof b.password !== 'string' || b.password.length < 8) throw new HttpError(400, '비밀번호는 8자 이상으로 정해 주세요.');
    setSetting('password', hashPw(b.password));
    newSession(res, req);
    return { ok: true };
  }, { auth: false });
  route('POST', '/api/auth/login', async (req, _p, _u, res) => {
    if (tooMany()) throw new HttpError(429, '잘못된 비밀번호를 여러 번 입력했습니다. 10분 뒤 다시 시도해 주세요.');
    const b = await readJson(req);
    const stored = getSetting('password');
    if (!stored || typeof b.password !== 'string' || !checkPw(b.password, stored)) {
      fails.push(Date.now());
      throw new HttpError(401, '비밀번호가 맞지 않습니다.');
    }
    newSession(res, req);
    return { ok: true };
  }, { auth: false });
  route('POST', '/api/auth/logout', (req, _p, _u, res) => {
    db.prepare('DELETE FROM sessions WHERE token = ?').run(cookieOf(req, 'sid'));
    res.setHeader('Set-Cookie', 'sid=; Path=/; HttpOnly; SameSite=Lax; Max-Age=0');
    return { ok: true };
  });
  route('POST', '/api/auth/password', async (req) => {
    const b = await readJson(req);
    if (!checkPw(String(b.current ?? ''), getSetting('password'))) throw new HttpError(400, '지금 비밀번호가 맞지 않습니다.');
    if (typeof b.password !== 'string' || b.password.length < 8) throw new HttpError(400, '새 비밀번호는 8자 이상으로 정해 주세요.');
    setSetting('password', hashPw(b.password));
    // 다른 기기의 로그인은 끊고 지금 기기만 유지
    db.prepare('DELETE FROM sessions WHERE token != ?').run(cookieOf(req, 'sid'));
    return { ok: true };
  });

  // 3대 측정 기록
  const recordOr404 = (id) => {
    const r = db.prepare('SELECT * FROM records WHERE id = ?').get(id);
    if (!r) throw new HttpError(404, '기록을 찾을 수 없습니다.');
    return r;
  };
  const allRecords = () => db.prepare('SELECT * FROM records ORDER BY measured_on, id').all();
  route('GET', '/api/records', () => ({ records: allRecords() }));
  // 같은 날짜 기록이 있으면 입력한 칸만 합침 (PESANTE 회원 관리와 같은 방식)
  route('POST', '/api/records', async (req) => {
    const r = recordOf(await readJson(req));
    if (LIFT_KEYS.every(k => r[k] === null) && r.bodyweight === null && !r.memo) throw new HttpError(400, '기록을 하나 이상 입력해 주세요.');
    const old = db.prepare('SELECT * FROM records WHERE measured_on = ?').get(r.measured_on);
    if (old) {
      const m = Object.fromEntries(['squat', 'bench', 'deadlift', 'bodyweight', 'memo'].map(k => [k, r[k] ?? old[k]]));
      db.prepare("UPDATE records SET squat = ?, bench = ?, deadlift = ?, bodyweight = ?, memo = ?, updated_at = datetime('now','localtime') WHERE id = ?")
        .run(m.squat, m.bench, m.deadlift, m.bodyweight, m.memo, old.id);
      return { record: recordOr404(old.id), merged: true };
    }
    const res = db.prepare('INSERT INTO records(measured_on, squat, bench, deadlift, bodyweight, memo) VALUES(?, ?, ?, ?, ?, ?)')
      .run(r.measured_on, r.squat, r.bench, r.deadlift, r.bodyweight, r.memo);
    return { record: recordOr404(Number(res.lastInsertRowid)), merged: false };
  });
  // 수정: 보낸 값으로 통째로 바꿈 (비운 칸은 지움). 이미 기록이 있는 다른 날짜로는 옮길 수 없음
  route('PUT', '/api/records/:id', async (req, p) => {
    const old = recordOr404(idParam(p.id));
    const r = recordOf(await readJson(req));
    if (LIFT_KEYS.every(k => r[k] === null) && r.bodyweight === null && !r.memo) throw new HttpError(400, '기록을 하나 이상 입력해 주세요.');
    const clash = db.prepare('SELECT 1 FROM records WHERE measured_on = ? AND id != ?').get(r.measured_on, old.id);
    if (clash) throw new HttpError(409, '그 날짜에는 이미 기록이 있습니다.');
    db.prepare("UPDATE records SET measured_on = ?, squat = ?, bench = ?, deadlift = ?, bodyweight = ?, memo = ?, updated_at = datetime('now','localtime') WHERE id = ?")
      .run(r.measured_on, r.squat, r.bench, r.deadlift, r.bodyweight, r.memo, old.id);
    return { record: recordOr404(old.id) };
  });
  route('DELETE', '/api/records/:id', (req, p) => {
    db.prepare('DELETE FROM records WHERE id = ?').run(recordOr404(idParam(p.id)).id);
    return { ok: true };
  });

  // 훈련 일지
  const workoutOr404 = (id) => {
    const r = db.prepare('SELECT * FROM workouts WHERE id = ?').get(id);
    if (!r) throw new HttpError(404, '훈련 기록을 찾을 수 없습니다.');
    return r;
  };
  // ?month=YYYY-MM : 그달 기록 / 없으면 최근 n개(limit, 기본 20)
  route('GET', '/api/workouts', (req, _p, url) => {
    const month = url.searchParams.get('month');
    const months = db.prepare('SELECT substr(date, 1, 7) AS month, COUNT(*) AS n FROM workouts GROUP BY 1 ORDER BY 1 DESC').all();
    if (isMonth(month)) {
      const rows = db.prepare('SELECT * FROM workouts WHERE substr(date, 1, 7) = ? ORDER BY date DESC, id DESC').all(month);
      return { month, workouts: rows.map(pubWorkout), months };
    }
    const limit = Math.min(Math.max(Number(url.searchParams.get('limit')) || 20, 1), 10000);
    const rows = db.prepare('SELECT * FROM workouts ORDER BY date DESC, id DESC LIMIT ?').all(limit);
    return { workouts: rows.map(pubWorkout), months };
  });
  // 3대 종목만 들어 있는 전체 훈련 (추정 1RM 계산용, 가벼운 목록)
  route('GET', '/api/workouts/lifts', () => {
    const rows = db.prepare("SELECT * FROM workouts WHERE items LIKE '%\"lift\":\"%' ORDER BY date, id").all();
    return {
      workouts: rows.map(pubWorkout).map(w => ({ id: w.id, date: w.date, items: w.items.filter(it => it.lift) })),
    };
  });
  // 종목 이름별 가장 최근 기록 (입력할 때 '지난번' 참고용) + 써 본 종목 이름 목록
  route('GET', '/api/workouts/last', (req, _p, url) => {
    const name = txt(url.searchParams.get('name'), 40);
    const before = isDate(url.searchParams.get('before')) ? url.searchParams.get('before') : '9999-12-31';
    const exclude = Number(url.searchParams.get('exclude')) || 0;
    if (!name) {
      const names = new Map();
      for (const r of db.prepare('SELECT items FROM workouts ORDER BY date DESC, id DESC LIMIT 300').all()) {
        let items = []; try { items = JSON.parse(r.items) || []; } catch { /* */ }
        for (const it of items) if (it?.name && !names.has(it.name)) names.set(it.name, it.lift ?? null);
      }
      return { names: [...names].map(([n, lift]) => ({ name: n, lift })) };
    }
    const rows = db.prepare('SELECT * FROM workouts WHERE date <= ? AND id != ? ORDER BY date DESC, id DESC LIMIT 200').all(before, exclude);
    for (const r of rows) {
      const w = pubWorkout(r);
      const it = w.items.find(i => i.name === name);
      if (it) return { date: w.date, workout_id: w.id, sets: it.sets };
    }
    return { date: null, sets: [] };
  });
  route('GET', '/api/workouts/:id', (req, p) => ({ workout: pubWorkout(workoutOr404(idParam(p.id))) }));
  route('POST', '/api/workouts', async (req) => {
    const w = workoutOf(await readJson(req));
    const r = db.prepare('INSERT INTO workouts(date, title, comment, items) VALUES(?, ?, ?, ?)').run(w.date, w.title, w.comment, w.items);
    return { workout: pubWorkout(workoutOr404(Number(r.lastInsertRowid))) };
  });
  route('PUT', '/api/workouts/:id', async (req, p) => {
    const old = workoutOr404(idParam(p.id));
    const w = workoutOf(await readJson(req));
    db.prepare("UPDATE workouts SET date = ?, title = ?, comment = ?, items = ?, updated_at = datetime('now','localtime') WHERE id = ?")
      .run(w.date, w.title, w.comment, w.items, old.id);
    return { workout: pubWorkout(workoutOr404(old.id)) };
  });
  route('DELETE', '/api/workouts/:id', (req, p) => {
    db.prepare('DELETE FROM workouts WHERE id = ?').run(workoutOr404(idParam(p.id)).id);
    return { ok: true };
  });

  // 백업 내보내기 / 가져오기 (JSON 파일)
  route('GET', '/api/export', (req, _p, _u, res) => {
    res.setHeader('Content-Disposition', `attachment; filename="training-backup-${localToday()}.json"`);
    return {
      app: 'pesante-my-management', version: 1, exported_at: new Date().toISOString(),
      records: allRecords().map(({ id, created_at, updated_at, ...r }) => r),
      workouts: db.prepare('SELECT * FROM workouts ORDER BY date, id').all().map(pubWorkout).map(({ id, updated_at, ...w }) => w),
    };
  });
  // 가져오기: 지금 기록을 모두 지우고 파일 내용으로 바꿈 (하나라도 잘못되면 아무것도 바꾸지 않음)
  route('POST', '/api/import', async (req) => {
    const b = await readJson(req, 50 * 1024 * 1024);
    if (b.app !== 'pesante-my-management' || !Array.isArray(b.records) || !Array.isArray(b.workouts)) {
      throw new HttpError(400, '이 앱에서 내보낸 백업 파일이 아닙니다.');
    }
    const records = b.records.map(recordOf);
    if (new Set(records.map(r => r.measured_on)).size !== records.length) throw new HttpError(400, '백업 파일에 같은 날짜 기록이 두 번 들어 있습니다.');
    const workouts = b.workouts.map(workoutOf);
    db.exec('BEGIN');
    try {
      db.exec('DELETE FROM records; DELETE FROM workouts;');
      const ir = db.prepare('INSERT INTO records(measured_on, squat, bench, deadlift, bodyweight, memo) VALUES(?, ?, ?, ?, ?, ?)');
      for (const r of records) ir.run(r.measured_on, r.squat, r.bench, r.deadlift, r.bodyweight, r.memo);
      const iw = db.prepare('INSERT INTO workouts(date, title, comment, items) VALUES(?, ?, ?, ?)');
      for (const w of workouts) iw.run(w.date, w.title, w.comment, w.items);
      db.exec('COMMIT');
    } catch (e) { db.exec('ROLLBACK'); throw e; }
    return { records: records.length, workouts: workouts.length };
  });

  // ── 요청 처리
  async function handle(req, res) {
    const url = new URL(req.url, 'http://localhost');
    if (url.pathname.startsWith('/api/')) {
      res.setHeader('Cache-Control', 'no-store');
      try {
        const r = routes.find(r => r.method === req.method && r.re.test(url.pathname));
        if (!r) throw new HttpError(404, '찾을 수 없습니다.');
        if (r.auth && !loggedIn(req)) throw new HttpError(401, '로그인이 필요합니다.');
        const m = url.pathname.match(r.re);
        const params = Object.fromEntries(r.keys.map((k, i) => [k, decodeURIComponent(m[i + 1])]));
        const out = await r.handler(req, params, url, res);
        res.writeHead(200, { 'Content-Type': 'application/json; charset=utf-8' });
        res.end(JSON.stringify(out));
      } catch (e) {
        const status = e instanceof HttpError ? e.status : 500;
        if (status === 500) console.error(e);
        res.writeHead(status, { 'Content-Type': 'application/json; charset=utf-8' });
        res.end(JSON.stringify({ error: status === 500 ? '서버 오류가 발생했습니다.' : e.message }));
      }
      return;
    }
    // 정적 파일 (주소가 public/ 밖으로 나가지 않게)
    if (req.method !== 'GET' && req.method !== 'HEAD') { res.writeHead(405); res.end(); return; }
    let rel = decodeURIComponent(url.pathname);
    if (rel.endsWith('/')) rel += 'index.html';
    const file = path.join(PUBLIC, path.normalize(rel));
    if (!file.startsWith(PUBLIC + path.sep)) { res.writeHead(403); res.end(); return; }
    fs.readFile(file, (err, data) => {
      if (err) { res.writeHead(404, { 'Content-Type': 'text/plain; charset=utf-8' }); res.end('찾을 수 없습니다.'); return; }
      res.writeHead(200, {
        'Content-Type': TYPES[path.extname(file)] || 'application/octet-stream',
        'Cache-Control': 'no-cache',
        'X-Content-Type-Options': 'nosniff',
      });
      res.end(req.method === 'HEAD' ? undefined : data);
    });
  }

  // 하루 한 번 DB 백업: data/backups/training-YYYY-MM-DD.db (최근 30개만 남김)
  function backup() {
    const dir = path.join(dataDir, 'backups');
    fs.mkdirSync(dir, { recursive: true });
    const file = path.join(dir, `training-${localToday()}.db`);
    if (!fs.existsSync(file)) {
      try { db.exec(`VACUUM INTO '${file.replace(/'/g, "''")}'`); } catch (e) { console.error('백업 실패:', e.message); }
    }
    const old = fs.readdirSync(dir).filter(f => /^training-\d{4}-\d{2}-\d{2}\.db$/.test(f)).sort().slice(0, -30);
    for (const f of old) fs.rmSync(path.join(dir, f), { force: true });
  }

  return { handle, db, backup };
}

// 직접 실행했을 때만 서버를 켬 (테스트에서는 createApp만 씀)
if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const PORT = Number(process.env.PORT) || 3100;
  const app = createApp({ dataDir: process.env.DATA_DIR || path.join(ROOT, 'data') });
  app.backup();
  setInterval(app.backup, 6 * 3600e3).unref();
  const server = http.createServer(app.handle);
  server.on('error', (e) => {
    if (e.code === 'EADDRINUSE') console.log(`이미 ${PORT}번 포트에서 실행 중입니다.`);
    else console.error(e);
    process.exit(1);
  });
  server.listen(PORT, () => {
    console.log('운동 기록 서버가 켜졌습니다.');
    console.log(`- 이 PC:            http://localhost:${PORT}/`);
    for (const list of Object.values(os.networkInterfaces())) {
      for (const a of list || []) {
        if (a.family === 'IPv4' && !a.internal) console.log(`- 휴대폰(같은 Wi-Fi): http://${a.address}:${PORT}/`);
      }
    }
  });
}
