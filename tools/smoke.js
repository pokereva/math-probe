const fs = require('fs');
const path = require('path');

const BASE = process.env.BASE || 'http://127.0.0.1:8081';
const CLIENT = 'smoke-client-0001';
const ROOT = path.resolve(__dirname, '..');
const ITEMDIR = path.join(ROOT, 'src/main/resources/data/items');

const answers = new Map();
for (const file of fs.readdirSync(ITEMDIR).filter((f) => f.endsWith('.json'))) {
  const bank = JSON.parse(fs.readFileSync(path.join(ITEMDIR, file), 'utf8'));
  for (const it of bank.items) answers.set(it.id, it.answer);
}

async function call(method, url, body) {
  const response = await fetch(BASE + url, {
    method,
    headers: { 'Content-Type': 'application/json', 'X-Client-Id': CLIENT },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  const text = await response.text();
  let json = null;
  try { json = JSON.parse(text); } catch (e) { /* ignore */ }
  if (!response.ok) throw new Error(`${method} ${url} -> ${response.status} ${text.slice(0, 300)}`);
  if (json && json.code !== '00000') throw new Error(`${method} ${url} -> ${json.code} ${json.userTip}`);
  return json.data;
}

(async () => {
  const catalog = await call('GET', '/api/catalog');
  console.log(`[catalog] items=${catalog.itemCount} kps=${catalog.knowledgePoints.length} ai=${catalog.aiAvailable}`);

  const target = Number(process.argv[2] || 6);
  const mode = process.argv[3] || 'standard';
  const start = await call('POST', '/api/assessments', { mode, nickname: '联调同学', startGrade: target });
  let sessionId = start.sessionId;
  let item = start.item;
  console.log(`[start] session=${sessionId} mode=${start.modeLabel} first=${item.itemKey} g${item.grade}/${item.level}/${item.type}`);

  let answered = 0;
  const rows = [];
  for (let guard = 0; guard < 40 && item; guard += 1) {
    const known = answers.get(item.itemKey);
    let answer;
    let expect;
    if (item.type === 'single') {
      const first = item.options[0].key;
      answer = known && item.grade <= target ? known : first === (known || '') ? item.options.at(-1).key : first;
      expect = known;
    } else {
      answer = known && item.grade <= target ? known : '0';
      expect = known;
    }
    const began = Date.now();
    const res = await call('POST', `/api/assessments/${sessionId}/answers`, {
      itemKey: item.itemKey, answer, clientSeq: answered + 1, elapsedMs: 3000 + Math.floor(Math.random() * 9000),
    });
    answered += 1;
    rows.push({ seq: answered, itemKey: item.itemKey, grade: item.grade, level: item.level, type: item.type,
      correct: res.correct, theta: res.ability.theta, estimate: res.ability.gradeEstimate,
      se: res.ability.standardError, ms: Date.now() - began });
    if (answered % 5 === 0 || res.finished) {
      console.log(`  #${answered} ${item.itemKey} g${item.grade} ${res.correct ? '✔' : '✘'} θ=${res.ability.theta} grade≈${res.ability.gradeEstimate} se=${res.ability.standardError} ${res.finished ? '(finished)' : ''}`);
    }
    item = res.nextItem;
  }

  const state = await call('GET', `/api/assessments/${sessionId}`);
  console.log(`[state] status=${state.status} answered=${state.progress.answered}/${state.progress.total} accuracy=${state.progress.accuracy}%`);

  const report = await call('GET', `/api/assessments/${sessionId}/report`);
  console.log(`[report] grade=${report.ability.gradeLabel} ci=${report.ability.ciLow}-${report.ability.ciHigh} percentile=${report.ability.percentile}% accuracy=${report.summary.accuracy}%`);
  console.log(`         domains=${report.domains.map((d) => `${d.name}:${d.accuracy}%`).join(' ')}`);
  console.log(`         timeline=${report.timeline.length} review=${report.review.length} kps=${report.knowledgePoints.length} misconceptions=${report.misconceptions.length}`);
  const weak = report.knowledgePoints.filter((k) => k.mastery < 0.6).slice(0, 4).map((k) => `${k.name}(${k.mastery})`);
  console.log(`         weak=${weak.join(', ') || 'none'}`);
  console.log(`         mis=${report.misconceptions.slice(0, 3).map((m) => `${m.label}x${m.count}`).join(' ') || 'none'}`);

  // 能力单调性粗检：答对后 θ 不应下降
  let violations = 0;
  for (let i = 1; i < rows.length; i += 1) {
    const prev = rows[i - 1];
    if (rows[i].correct && rows[i].theta < prev.theta - 0.02 && prev.estimate < target) violations += 1;
  }
  console.log(`[check] theta monotonic violations=${violations}`);

  const history = await call('GET', '/api/assessments?page=1&size=5');
  console.log(`[history] total=${history.total} first=${history.items[0] ? history.items[0].gradeLabel : 'n/a'}`);

  // AI 未配置时应返回 error 事件而不是挂起
  const aiRes = await fetch(`${BASE}/api/assessments/${sessionId}/report/ai`, { headers: { 'X-Client-Id': CLIENT, Accept: 'text/event-stream' } });
  const aiText = await aiRes.text();
  console.log(`[ai] status=${aiRes.status} first=${JSON.stringify(aiText.slice(0, 120))}`);
})();
