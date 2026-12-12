// 화면(app.js)과 서버(server.js)가 함께 쓰는 계산
// 1RM 환산은 PESANTE 회원 관리와 같은 공식: Wmax = W0 × (1 + 0.025 × n)
//   - n회 들 수 있는 무게 W0 = 1RM ÷ (1 + 0.025 × n), 2.5kg 단위로 내림 (n회를 해낼 수 있도록)
//   - 1회는 그 무게 그대로 1RM

export const LIFTS = [
  { key: 'squat', label: '스쿼트', short: '스쿼트', color: 'var(--series-2)' },
  { key: 'bench', label: '벤치프레스', short: '벤치', color: 'var(--series-1)' },
  { key: 'deadlift', label: '데드리프트', short: '데드', color: 'var(--series-3)' },
];
export const LIFT_KEYS = LIFTS.map(l => l.key);
export const LIFT = Object.fromEntries(LIFTS.map(l => [l.key, l]));

export const isNum = (v) => typeof v === 'number' && Number.isFinite(v);
export const round1 = (v) => Math.round(v * 10) / 10;
export const floorTo = (v, step = 2.5) => Math.floor(v / step + 1e-9) * step;

/** 세트(무게 kg × 횟수 reps)로 추정한 1RM. 1회면 그 무게 그대로 */
export function e1rm(kg, reps) {
  if (!isNum(kg) || !isNum(reps) || kg <= 0 || reps <= 0) return null;
  return reps === 1 ? kg : round1(kg * (1 + 0.025 * reps));
}

/** 1RM 기준으로 n회 들 수 있는 무게 (2.5kg 단위 내림) */
export function repWeight(oneRm, reps) {
  if (!isNum(oneRm) || oneRm <= 0) return null;
  if (reps <= 1) return oneRm;
  return floorTo(oneRm / (1 + 0.025 * reps));
}

export const totalOf = (r) =>
  r && isNum(r.squat) && isNum(r.bench) && isNum(r.deadlift) ? round1(r.squat + r.bench + r.deadlift) : null;

/**
 * 3대 측정 기록 요약 (records: 날짜 오름차순)
 * 종목마다 { best, bestDate, latest, latestDate, prev(최신 직전 값) } + 3대 합계(종목별 최고 기록의 합)
 */
export function liftSummary(records) {
  const out = {};
  for (const k of LIFT_KEYS) {
    const vals = records.filter(r => isNum(r[k]));
    let best = null, bestDate = null;
    for (const r of vals) if (best === null || r[k] > best) { best = r[k]; bestDate = r.measured_on; }
    const last = vals.at(-1), prev = vals.at(-2);
    out[k] = { best, bestDate, latest: last?.[k] ?? null, latestDate: last?.measured_on ?? null, prev: prev?.[k] ?? null };
  }
  const bws = records.filter(r => isNum(r.bodyweight));
  out.bodyweight = bws.at(-1)?.bodyweight ?? null;
  out.total = LIFT_KEYS.every(k => isNum(out[k].best)) ? round1(LIFT_KEYS.reduce((s, k) => s + out[k].best, 0)) : null;
  return out;
}

/** 각 측정 기록이 그 종목의 이전 최고를 넘었는지 (첫 기록은 비교 대상이 없어 PR 아님) → Set('id:lift') */
export function prMarks(records) {
  const marks = new Set();
  for (const k of LIFT_KEYS) {
    let best = null;
    for (const r of records) {
      if (!isNum(r[k])) continue;
      if (best !== null && r[k] > best) marks.add(`${r.id}:${k}`);
      if (best === null || r[k] > best) best = r[k];
    }
  }
  return marks;
}

/** 훈련 한 번의 요약: 종목 수, 세트 수, 볼륨(무게×횟수 합) */
export function workoutStats(w) {
  let sets = 0, volume = 0;
  for (const it of w.items || []) {
    for (const s of it.sets || []) {
      sets++;
      if (isNum(s.kg) && isNum(s.reps)) volume += s.kg * s.reps;
    }
  }
  return { exercises: (w.items || []).length, sets, volume: round1(volume) };
}

/** 훈련 일지에서 3대 종목의 최고 추정 1RM (종목마다 { value, kg, reps, date, workout_id }) */
export function bestE1rmFromWorkouts(workouts) {
  const out = Object.fromEntries(LIFT_KEYS.map(k => [k, null]));
  for (const w of workouts) {
    for (const it of w.items || []) {
      if (!LIFT_KEYS.includes(it.lift)) continue;
      for (const s of it.sets || []) {
        const v = e1rm(s.kg, s.reps);
        if (v === null) continue;
        const cur = out[it.lift];
        if (!cur || v > cur.value) out[it.lift] = { value: v, kg: s.kg, reps: s.reps, date: w.date, workout_id: w.id };
      }
    }
  }
  return out;
}

/** 훈련에서 3대 종목 1회 성공 무게가 현재 최고 기록을 넘은 것 → [{ lift, kg }] (3대 기록에 추가할지 물어볼 때) */
export function newSinglePrs(workout, summary) {
  const out = [];
  for (const k of LIFT_KEYS) {
    let top = null;
    for (const it of workout.items || []) {
      if (it.lift !== k) continue;
      for (const s of it.sets || []) if (s.reps === 1 && isNum(s.kg) && (top === null || s.kg > top)) top = s.kg;
    }
    const best = summary?.[k]?.best ?? null;
    if (top !== null && (best === null || top > best)) out.push({ lift: k, kg: top });
  }
  return out;
}
