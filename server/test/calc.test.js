import { test } from 'node:test';
import assert from 'node:assert/strict';
import { e1rm, repWeight, liftSummary, prMarks, workoutStats, bestE1rmFromWorkouts, newSinglePrs } from '../public/calc.js';

test('추정 1RM: 1회는 그대로, n회는 × (1 + 0.025n)', () => {
  assert.equal(e1rm(100, 1), 100);
  assert.equal(e1rm(100, 5), 112.5);
  assert.equal(e1rm(100, 10), 125);
  assert.equal(e1rm(null, 5), null);
  assert.equal(e1rm(100, 0), null);
});

test('횟수별 중량: PESANTE 회원 관리 예시와 같음 (PR 120 → 5회 105 · 10회 95 · 15회 85)', () => {
  assert.equal(repWeight(120, 1), 120);
  assert.equal(repWeight(120, 5), 105);
  assert.equal(repWeight(120, 10), 95);
  assert.equal(repWeight(120, 15), 85);
  assert.equal(repWeight(null, 5), null);
});

const records = [
  { id: 1, measured_on: '2026-10-01', squat: 100, bench: 70, deadlift: 130, bodyweight: 75 },
  { id: 2, measured_on: '2026-11-01', squat: 110, bench: 70, deadlift: null, bodyweight: 76 },
  { id: 3, measured_on: '2026-12-01', squat: 105, bench: 75, deadlift: 140, bodyweight: null },
];

test('3대 요약: 종목별 최고·최신·직전 값과 합계', () => {
  const s = liftSummary(records);
  assert.deepEqual(s.squat, { best: 110, bestDate: '2026-11-01', latest: 105, latestDate: '2026-12-01', prev: 110 });
  assert.equal(s.deadlift.prev, 130);
  assert.equal(s.total, 110 + 75 + 140);
  assert.equal(s.bodyweight, 76);
  assert.equal(liftSummary([]).total, null);
});

test('PR 표시: 이전 최고를 넘은 기록만 (첫 기록·같은 값은 아님)', () => {
  const m = prMarks(records);
  assert.deepEqual([...m].sort(), ['2:squat', '3:bench', '3:deadlift']);
});

const workouts = [
  { id: 1, date: '2026-12-02', items: [
    { name: '스쿼트', lift: 'squat', sets: [{ kg: 100, reps: 5 }, { kg: 100, reps: 5 }] },
    { name: '레그프레스', lift: null, sets: [{ kg: 200, reps: 10 }, { kg: null, reps: 12 }] },
  ] },
  { id: 2, date: '2026-12-05', items: [
    { name: '로우바 스쿼트', lift: 'squat', sets: [{ kg: 115, reps: 1 }] },
    { name: '벤치프레스', lift: 'bench', sets: [{ kg: 80, reps: 3 }] },
  ] },
];

test('훈련 요약: 종목·세트·볼륨', () => {
  assert.deepEqual(workoutStats(workouts[0]), { exercises: 2, sets: 4, volume: 100 * 5 * 2 + 200 * 10 });
});

test('훈련 기반 최고 추정 1RM', () => {
  const e = bestE1rmFromWorkouts(workouts);
  assert.equal(e.squat.value, 115);          // 100×5 = 112.5 < 115×1
  assert.equal(e.squat.workout_id, 2);
  assert.equal(e.bench.value, 86);           // 80 × 1.075
  assert.equal(e.deadlift, null);
});

test('1회 성공 무게가 최고 기록을 넘으면 알려 줌', () => {
  const s = liftSummary(records);
  assert.deepEqual(newSinglePrs(workouts[1], s), [{ lift: 'squat', kg: 115 }]);
  assert.deepEqual(newSinglePrs(workouts[0], s), []);
  assert.deepEqual(newSinglePrs(workouts[1], liftSummary([])), [{ lift: 'squat', kg: 115 }]);
});
