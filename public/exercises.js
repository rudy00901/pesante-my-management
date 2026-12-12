// 훈련 일지에서 고를 수 있는 기본 종목 (목록에 없는 종목은 이름을 직접 입력)
// lift: 3대 기록 추정 1RM에 함께 집계할 종목 (squat | bench | deadlift)
export const GROUPS = [
  { name: '3대 운동', items: [
    { name: '스쿼트', lift: 'squat' },
    { name: '벤치프레스', lift: 'bench' },
    { name: '데드리프트', lift: 'deadlift' },
  ] },
  { name: '3대 변형', items: [
    { name: '로우바 스쿼트', lift: 'squat' },
    { name: '하이바 스쿼트', lift: 'squat' },
    { name: '퍼즈 스쿼트' },
    { name: '프론트 스쿼트' },
    { name: '퍼즈 벤치프레스' },
    { name: '클로즈그립 벤치프레스' },
    { name: '인클라인 벤치프레스' },
    { name: '스모 데드리프트', lift: 'deadlift' },
    { name: '루마니안 데드리프트' },
    { name: '데피싯 데드리프트' },
  ] },
  { name: '하체', items: [
    { name: '레그프레스' }, { name: '런지' }, { name: '불가리안 스플릿 스쿼트' }, { name: '힙쓰러스트' },
    { name: '레그 익스텐션' }, { name: '레그컬' }, { name: '카프 레이즈' },
  ] },
  { name: '상체 밀기', items: [
    { name: '오버헤드 프레스' }, { name: '덤벨 벤치프레스' }, { name: '딥스' }, { name: '덤벨 숄더프레스' },
    { name: '사이드 레터럴 레이즈' }, { name: '푸시업' },
  ] },
  { name: '상체 당기기', items: [
    { name: '풀업' }, { name: '바벨 로우' }, { name: '덤벨 로우' }, { name: '랫풀다운' }, { name: '시티드 로우' },
    { name: '페이스풀' },
  ] },
  { name: '팔 · 코어', items: [
    { name: '바벨 컬' }, { name: '덤벨 컬' }, { name: '트라이셉스 익스텐션' }, { name: '플랭크' }, { name: '행잉 레그레이즈' },
    { name: '앱 롤아웃' },
  ] },
];

export const PRESETS = GROUPS.flatMap(g => g.items);
export const presetLift = (name) => PRESETS.find(p => p.name === name)?.lift ?? null;
