const fs = require('fs');
const path = require('path');

const ROOT = path.resolve(__dirname, '..');
const KPFILE = path.join(ROOT, 'src/main/resources/data/knowledge-points.json');
const ITEMDIR = path.join(ROOT, 'src/main/resources/data/items');

const kpDoc = JSON.parse(fs.readFileSync(KPFILE, 'utf8'));
const kpMap = new Map(kpDoc.knowledgePoints.map((k) => [k.code, k]));

const files = fs.readdirSync(ITEMDIR).filter((f) => f.endsWith('.json')).sort();
const errors = [];
const ids = new Set();
const byGrade = {};
const byKp = {};
const types = {};
const levels = {};
let total = 0;

for (const file of files) {
  const bank = JSON.parse(fs.readFileSync(path.join(ITEMDIR, file), 'utf8'));
  if (!Array.isArray(bank.items) || bank.items.length === 0) {
    errors.push(`${file}: items 为空`);
    continue;
  }
  for (const it of bank.items) {
    total += 1;
    const where = `${file}/${it.id || '(no-id)'}`;
    if (!it.id) errors.push(`${where}: 缺少 id`);
    if (it.id && ids.has(it.id)) errors.push(`${where}: id 重复`);
    if (it.id) ids.add(it.id);
    if (!Number.isInteger(it.grade) || it.grade < 1 || it.grade > 12) errors.push(`${where}: grade 非法 ${it.grade}`);
    if (!kpMap.has(it.kp)) errors.push(`${where}: 知识点不存在 ${it.kp}`);
    if (!['single', 'fill'].includes(it.type)) errors.push(`${where}: 题型非法 ${it.type}`);
    if (!['easy', 'medium', 'hard'].includes(it.level)) errors.push(`${where}: 难度非法 ${it.level}`);
    if (!it.stem) errors.push(`${where}: 缺 stem`);
    if (!it.answer) errors.push(`${where}: 缺 answer`);
    if (it.type === 'single') {
      if (!Array.isArray(it.options) || it.options.length < 2) {
        errors.push(`${where}: 选择题选项不足`);
      } else {
        const keys = it.options.map((o) => o.key);
        if (!keys.includes(it.answer)) errors.push(`${where}: answer ${it.answer} 不在选项 ${keys}`);
        for (const o of it.options) {
          if (!o.key || !o.text) errors.push(`${where}: 选项缺 key/text`);
          if (o.key === it.answer && o.misconception) errors.push(`${where}: 正确选项带 misconception`);
        }
      }
    } else if (Array.isArray(it.options) && it.options.length > 0) {
      errors.push(`${where}: 填空题不该有选项`);
    }
    byGrade[it.grade] = (byGrade[it.grade] || 0) + 1;
    byKp[it.kp] = (byKp[it.kp] || 0) + 1;
    types[it.type] = (types[it.type] || 0) + 1;
    levels[it.level] = (levels[it.level] || 0) + 1;
  }
}

console.log(`题库文件 ${files.length} 个，题目 ${total} 道`);
console.log('题型', JSON.stringify(types), '难度', JSON.stringify(levels));
console.log('各年级题量', JSON.stringify(byGrade));

const kpsByGrade = {};
for (const kp of kpDoc.knowledgePoints) {
  (kpsByGrade[kp.grade] = kpsByGrade[kp.grade] || []).push(kp.code);
}
for (let g = 1; g <= 12; g += 1) {
  const n = byGrade[g] || 0;
  const kpCount = (kpsByGrade[g] || []).length;
  if (n < kpCount * 2) console.log(`[偏少] 年级 ${g}: 题 ${n}，知识点 ${kpCount}`);
}
const uncovered = kpDoc.knowledgePoints.filter((k) => !byKp[k.code]);
if (uncovered.length) {
  console.log('[未覆盖知识点]', uncovered.map((k) => `${k.code}(G${k.grade})`).join(', '));
}

if (errors.length) {
  console.log(`\n发现 ${errors.length} 个问题：`);
  console.log(errors.slice(0, 40).join('\n'));
  process.exitCode = 1;
} else {
  console.log('\n校验通过：结构、答案、知识点、难度全部合法。');
}
