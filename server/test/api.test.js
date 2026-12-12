import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import http from 'node:http';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { createApp } from '../server.js';

let server, base, dir, cookie = '';

before(async () => {
  dir = fs.mkdtempSync(path.join(os.tmpdir(), 'training-test-'));
  const app = createApp({ dataDir: dir });
  server = http.createServer(app.handle);
  await new Promise(r => server.listen(0, '127.0.0.1', r));
  base = `http://127.0.0.1:${server.address().port}`;
});
after(() => { server.close(); fs.rmSync(dir, { recursive: true, force: true }); });

async function call(method, url, body, { auth = true } = {}) {
  const res = await fetch(base + url, {
    method,
    headers: { ...(body ? { 'Content-Type': 'application/json' } : {}), ...(auth && cookie ? { Cookie: cookie } : {}) },
    body: body ? JSON.stringify(body) : undefined,
  });
  const set = res.headers.get('set-cookie');
  if (set && auth) cookie = set.split(';')[0];
  return { status: res.status, data: await res.json().catch(() => null) };
}

test('비밀번호 설정 전에는 기록을 볼 수 없음 → 설정하면 로그인됨', async () => {
  assert.equal((await call('GET', '/api/records')).status, 401);
  assert.deepEqual((await call('GET', '/api/auth/status')).data, { hasPassword: false, loggedIn: false });
  assert.equal((await call('POST', '/api/auth/setup', { password: 'short' })).status, 400);
  assert.equal((await call('POST', '/api/auth/setup', { password: 'password123' })).status, 200);
  assert.equal((await call('POST', '/api/auth/setup', { password: 'password456' })).status, 409);
  assert.equal((await call('GET', '/api/records')).status, 200);
});

test('로그인: 틀린 비밀번호는 거절', async () => {
  assert.equal((await call('POST', '/api/auth/login', { password: 'wrong-password' }, { auth: false })).status, 401);
  const ok = await fetch(base + '/api/auth/login', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ password: 'password123' }) });
  assert.equal(ok.status, 200);
  assert.match(ok.headers.get('set-cookie'), /^sid=[a-f0-9]{64}; Path=\/; HttpOnly/);
});

test('3대 기록: 같은 날짜는 입력한 칸만 합침', async () => {
  const a = await call('POST', '/api/records', { measured_on: '2026-12-01', squat: 120, bench: 80 });
  assert.equal(a.data.merged, false);
  const b = await call('POST', '/api/records', { measured_on: '2026-12-01', deadlift: 150, bench: null });
  assert.equal(b.data.merged, true);
  assert.equal(b.data.record.squat, 120);
  assert.equal(b.data.record.bench, 80);
  assert.equal(b.data.record.deadlift, 150);
  assert.equal((await call('GET', '/api/records')).data.records.length, 1);
});

test('3대 기록: 잘못된 값·미래 날짜·빈 기록은 거절', async () => {
  assert.equal((await call('POST', '/api/records', { measured_on: '2026-12-02', squat: 900 })).status, 400);
  assert.equal((await call('POST', '/api/records', { measured_on: '2999-01-01', squat: 100 })).status, 400);
  assert.equal((await call('POST', '/api/records', { measured_on: '2026-02-30', squat: 100 })).status, 400);
  assert.equal((await call('POST', '/api/records', { measured_on: '2026-12-02' })).status, 400);
});

test('3대 기록 수정: 이미 기록이 있는 날짜로는 못 옮김, 삭제', async () => {
  const x = (await call('POST', '/api/records', { measured_on: '2026-11-01', squat: 110 })).data.record;
  assert.equal((await call('PUT', `/api/records/${x.id}`, { measured_on: '2026-12-01', squat: 110 })).status, 409);
  const u = await call('PUT', `/api/records/${x.id}`, { measured_on: '2026-11-02', squat: 112.5, bodyweight: 80 });
  assert.equal(u.data.record.squat, 112.5);
  assert.equal((await call('DELETE', `/api/records/${x.id}`)).status, 200);
  assert.equal((await call('DELETE', `/api/records/${x.id}`)).status, 404);
});

test('훈련 일지: 저장 · 달별 목록 · 지난번 기록 · 수정 · 삭제', async () => {
  const body = {
    date: '2026-12-03', title: '하체 데이', comment: '컨디션 좋음',
    items: [
      { name: '스쿼트', lift: 'squat', sets: [{ kg: 100, reps: 5 }, { kg: 100, reps: 5, rpe: 8 }, { kg: null, reps: null }] },
      { name: '레그프레스', lift: 'nope', sets: [{ kg: 200, reps: 10 }] },
    ],
  };
  const w = (await call('POST', '/api/workouts', body)).data.workout;
  assert.equal(w.items[0].sets.length, 2, '빈 세트는 빠짐');
  assert.equal(w.items[1].lift, null, '모르는 lift 값은 null');
  await call('POST', '/api/workouts', { date: '2026-11-20', items: [{ name: '스쿼트', lift: 'squat', sets: [{ kg: 90, reps: 8 }] }] });

  const dec = (await call('GET', '/api/workouts?month=2026-12')).data;
  assert.equal(dec.workouts.length, 1);
  assert.deepEqual(dec.months.map(m => m.month), ['2026-12', '2026-11']);

  const last = (await call('GET', `/api/workouts/last?name=${encodeURIComponent('스쿼트')}&before=2026-12-10&exclude=${w.id}`)).data;
  assert.equal(last.date, '2026-11-20');
  assert.deepEqual(last.sets, [{ kg: 90, reps: 8, rpe: null }]);
  const names = (await call('GET', '/api/workouts/last')).data.names;
  assert.deepEqual(names.map(n => n.name).sort(), ['레그프레스', '스쿼트']);

  const lifts = (await call('GET', '/api/workouts/lifts')).data.workouts;
  assert.equal(lifts.length, 2);
  assert.ok(lifts.every(x => x.items.every(i => i.lift)));

  const u = await call('PUT', `/api/workouts/${w.id}`, { ...body, title: '' , items: [] });
  assert.equal(u.data.workout.title, null);
  assert.equal(u.data.workout.items.length, 0);
  assert.equal((await call('PUT', `/api/workouts/${w.id}`, { date: '2026-12-03', items: [] })).status, 400, '종목도 메모도 없으면 거절');
  assert.equal((await call('POST', '/api/workouts', { date: '2026-12-03', items: [{ name: '  ', sets: [] }] })).status, 400);
  assert.equal((await call('DELETE', `/api/workouts/${w.id}`)).status, 200);
  assert.equal((await call('GET', `/api/workouts/${w.id}`)).status, 404);
});

test('백업 내보내기 → 가져오기', async () => {
  const exp = (await call('GET', '/api/export')).data;
  assert.equal(exp.app, 'pesante-my-management');
  assert.ok(exp.records.length >= 1 && exp.workouts.length >= 1);
  await call('POST', '/api/records', { measured_on: '2026-10-10', squat: 1 });
  assert.equal((await call('POST', '/api/import', { app: 'other' })).status, 400);
  // 잘못된 줄이 하나라도 있으면 아무것도 안 바뀜
  const bad = { ...exp, records: [...exp.records, { measured_on: 'x' }] };
  assert.equal((await call('POST', '/api/import', bad)).status, 400);
  assert.equal((await call('GET', '/api/records')).data.records.length, exp.records.length + 1);
  const r = (await call('POST', '/api/import', exp)).data;
  assert.deepEqual(r, { records: exp.records.length, workouts: exp.workouts.length });
  assert.equal((await call('GET', '/api/records')).data.records.length, exp.records.length);
});

test('비밀번호 변경 · 로그아웃', async () => {
  assert.equal((await call('POST', '/api/auth/password', { current: 'nope', password: 'newpassword1' })).status, 400);
  assert.equal((await call('POST', '/api/auth/password', { current: 'password123', password: 'newpassword1' })).status, 200);
  assert.equal((await call('POST', '/api/auth/logout')).status, 200);
  assert.equal((await call('GET', '/api/records')).status, 401);
});

test('정적 파일: 화면 제공, public 밖은 막음', async () => {
  const r = await fetch(base + '/');
  assert.equal(r.status, 200);
  assert.match(await r.text(), /내 운동 기록/);
  const m = await fetch(base + '/manifest.webmanifest');
  assert.match(m.headers.get('content-type'), /manifest/);
  const bad = await fetch(base + '/%2e%2e/server.js');
  assert.notEqual(bad.status, 200);
});
