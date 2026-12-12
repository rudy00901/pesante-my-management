// 앱(홈 화면) 실행용 서비스 워커 — PESANTE 커뮤니티(public/c/sw.js)와 같은 방식
// 화면 이동은 항상 서버에서 새로 받고, 서버에 닿지 않으면 안내 화면을 보여 준다 (저장해 두는 것 없음)
self.addEventListener('install', () => self.skipWaiting());
self.addEventListener('activate', (e) => e.waitUntil(self.clients.claim()));

const OFFLINE_HTML = `<!doctype html><html lang="ko"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>연결 안 됨</title><style>body{margin:0;min-height:100vh;display:grid;place-items:center;background:#141413;color:#f0efec;font-family:system-ui,sans-serif;text-align:center;padding:24px}
button{margin-top:18px;font:inherit;font-weight:700;padding:12px 22px;border-radius:12px;border:0;background:#f0efec;color:#141413}</style></head>
<body><div><b style="font-size:20px">서버에 연결할 수 없습니다</b><p style="color:#c3c2b7">인터넷 연결을 확인하거나, 잠시 후 다시 시도해 주세요.</p>
<button onclick="location.reload()">다시 시도</button></div></body></html>`;
self.addEventListener('fetch', (event) => {
  if (event.request.mode !== 'navigate') return;
  event.respondWith(fetch(event.request).catch(() =>
    new Response(OFFLINE_HTML, { status: 503, headers: { 'Content-Type': 'text/html; charset=utf-8' } })));
});
