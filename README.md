# MathProbe · 自适应数学能力测评

> 不是「会不会」的粗判，而是把一个人的数学水平定位到 **一年级到高三之间的某个学期**。
> 每一题都由上一步的表现动态选出来：答得稳就上探，卡住了就回落，最终给出连续年级坐标、置信区间、同龄百分位与薄弱知识点清单。

**在线演示**：<https://math-probe.onrender.com>（Render 免费实例，闲置 15 分钟休眠，冷启动约 30–60 秒；AI 诊断已接入 DeepSeek，报告页可直接点「生成诊断」看流式输出）
**仓库**：<https://github.com/pokereva/math-probe>（`mvn -B package` 单 jar 或 `docker build` 均可运行，部署见第六节）

![首页](docs/screens/01-home-desktop.png)

---

## 一、它做了什么

| 能力 | 说明 |
| --- | --- |
| **动态选题** | 基于项目反应理论（IRT 2PL），每题按「当前能力估计的 Fisher 信息量」在题库中选最优题；答对升难度，答错降难度 |
| **连续定位** | 输出 `六年级·上学期`、`高三·上学期` 这类连续坐标，同时给 `1–9 年级` 的置信区间与「同龄百分位」 |
| **置信度与停机** | 以能力值标准误 `SE` 作为终止条件（快测 SE≤0.38 / 标准 0.32 / 精准 0.26），并设题量上限 |
| **知识点画像** | 追踪 43 个教材知识点的掌握度，标出「薄弱 / 需巩固 / 已掌握」 |
| **错因诊断** | 判题器按「归一化失败、符号、进位、四则顺序、取整、单位、概念未掌握」等 11 类错因归因 |
| **智能诊断报告** | 报告页含领域得分、知识点排名、作答轨迹、逐题回顾；配置 AI 密钥后可用 DeepSeek 流式生成学习建议 |
| **历史与续测** | 基于浏览器指纹客户端 ID 的历史记录、未完成会话续测、已完成会话重开 |

![报告页](docs/screens/04-report-desktop.png)

---

## 二、技术栈与架构

- **后端**：Java 21 · Spring Boot 3.5 · MyBatis 3（注解 + XML 混合）· H2（文件库，`./data/mathprobe`）· springdoc 未引入，接口契约见下
- **前端**：原生 HTML + CSS + JS（零框架、零构建），静态资源由 Spring Boot 直接托管
- **AI**：DeepSeek Chat Completions，SSE 流式返回；未配置密钥时自动降级为规则化诊断

```
浏览器（static/index.html + app.js + styles.css）
        │  JSON / SSE（X-Client-Id 标识匿名用户）
        ▼
Web 层   AssessmentController · ReportController · CatalogController
         GlobalExceptionHandler（统一 ApiResponse + traceId）· ClientIdentity
        ▼
Service  AssessmentService（会话/答题/交卷）· AnalyticsService（统计）· ReportService（AI 流）· CatalogService（题库目录）
        ▼
Psychometric  AbilityEstimator（EAP 后验）· ItemSelector（Fisher 信息）· GradeEstimator · AbilityScale
              KnowledgeTracer（BKT-lite）· AnswerJudge（归一化 + 判题 + 错因）· ItemStatService（题参校准）
        ▼
Data     ItemMapper · SessionMapper · SessionAnswerMapper · ItemStatMapper（H2 + MERGE upsert）
```

### 能力量表

- 12 个年级映射到 θ ∈ [-2.60, 2.02]，步长 0.42：`θ = -2.60 + (grade - 1) × 0.42`，同一知识点跨年级呈等差难度阶梯；
- 每道题带 `difficulty`（b）与 `discrimination`（a），作答概率 `P = 1 / (1 + exp(-a(θ-b)))`；
- 先验以「起始年级」为中心（σ=0.95）做 σ 压缩后的高斯先验，首题即可贴合水平，避免冷启动盲目上探。

### 三条数学主线

1. **逐题估计（EAP）**：θ 网格 [-4, 4] × 0.05，后验 ∝ 先验 × Π P(x_i | θ)，取后验期望与后验标准差；每答一题重算一次，全程只用当前会话证据（可分段续测）。
2. **选题（最大 Fisher 信息）**：`I(θ) = a²P(1-P) ≥ 0.16` 截断，`I = a²P(1-P) / [P + (1-P)·c]`（含猜测修正），在「未答过 + 前后两道不重复知识点」的候选中取 `a²P(1-P)` 最大者；候选为空时退化为同年级池内随机。
3. **判题归一化**：全角转半角、去空白、`+-*/×÷^` 转义、分数 `a/b`、小数与百分数等价（`0.5=50%=1/2`）、单位后缀（cm/千米/公顷）剥离、纯文字答案原样比对、`answerAliases` 别名兜底；数值题走 `ExpressionEvaluator` 做 0.001 容差比较，避免 `2/4` 被误判。

### 报告口径（重要）

- `accuracy`（Summary / DomainScore / Progress / HistoryItem）：**百分数**，如 `45.0` 表示 45%；
- `theta`：能力值；`percentile`：`Φ(θ) × 100`（同龄百分位）；
- `gradeEstimate`：连续年级（1.0=一年级上学期起点，12.5=高三下学期）；
- `ciLow / ciHigh`：**年级整数**（不是 θ）；`confidence`：`Φ(1.96SE) - Φ(-1.96SE)`；
- 知识点 `mastery`：0–1 的后验掌握概率，`accuracy` 为历史命中率。

---

## 三、题库与数据

- `src/main/resources/data/knowledge-points.json`：43 个知识点（4 大领域：数与代数 / 图形与几何 / 统计与概率 / 综合与实践），每个知识点标注所属年级与领域；
- `src/main/resources/data/items/g01.json … g12.json`：每个年级 15 道人工构造题（共 **180** 道，单选 93 + 填空 87，easy/medium/hard 均匀），干扰项带 `misconception` 错因码便于诊断；
- `src/main/resources/data/misconceptions.json`：11 类错因（算术失误、符号、进位、四则顺序、取整、单位、概念未掌握等）；
- **ItemGenerator**：以「知识点 × 年级 × 难度」模板生成参数化题（四则运算、分数、小数、几何、百分数、数列、不等式、函数等 20 个族），冷启动时把题库补足到 **340 道**，并落库供统计校准；
- `tools/validate-banks.js`：题库结构校验（答案一致性、KP 存在性、难度分布、单空填空、无 LaTeX）；`tools/smoke.js`：一次完整 API 会话的冒烟脚本。

---

## 四、接口契约

统一响应 `ApiResponse { code, message, userTip, data, traceId }`；成功 `code = "00000"`。匿名用户通过请求头 `X-Client-Id` 关联历史。

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/catalog` | 题库目录、知识点、错因字典、模式配置、AI 是否可用 |
| POST | `/api/assessments` | 开始测评 `{mode: quick/standard/deep, nickname, startGrade}` → 会话 + 首题 |
| GET | `/api/assessments/{id}` | 恢复会话（含进行中） |
| POST | `/api/assessments/{id}/answers` | 提交答案 `{itemKey, answer, clientSeq}` → 判题、更新能力、下一题 |
| POST | `/api/assessments/{id}/finish` | 交卷，直接返回完整报告 `ResultView`（提前交卷也返回已答部分） |
| GET | `/api/assessments/{id}/report` | 获取报告（已完成会话） |
| GET | `/api/assessments/{id}/report/ai?focus=` | SSE 流式 AI 诊断；无密钥时返回 `event:error AI_DISABLED` 并降级 |
| GET | `/api/assessments?limit=` | 当前客户端的历史会话 |

错误码：`A0410` 缺参数、`A0402` 参数非法、`A0420` 越界、`A0611/A0612/A0613` 会话不存在/已结束/题目过期、`B0001` 系统异常、`B0220` 降级、`C0001/C0200` 外部 AI 调用失败/超时。

---

## 五、运行

```bash
# 依赖：JDK 21、Maven 3.9+
mvn spring-boot:run                 # 开发模式，默认 8080
mvn -B package                      # 生成可执行 jar（含静态前端）
java -jar target/math-probe.jar --server.port=8081
```

打开 <http://127.0.0.1:8081>（本仓库验收使用 8081，避免与本机其他服务冲突）。

首次启动会自动建表（`src/main/resources/db/schema.sql`）并从 classpath 载入题库；数据落在 `./data/mathprobe.mv.db`，删除该目录即可重置。

### AI 学习诊断（可选）

```bash
set DEEPSEEK_API_KEY=sk-xxx
# 可选：DEEPSEEK_BASE_URL=https://api.deepseek.com  DEEPSEEK_MODEL=deepseek-chat
```

未配置密钥时，报告页展示由作答轨迹与知识点掌握度生成的「规则化诊断」，AI 按钮置灰并给出提示，不影响任何测评功能。

已配置密钥时（线上实测）：点击「生成诊断」→ SSE 流式返回六段式报告，首字节约 1 秒、整篇约 4–9 秒；正文严格引用本次数据（年级定位、百分位、各领域正确率、掌握度、典型错因），并围绕填写的「关注方面」展开。样例见 [docs/ai-sample.md](docs/ai-sample.md)，实拍见 [docs/screens/09-ai-report-live.png](docs/screens/09-ai-report-live.png)。

---

## 六、部署（Render / 任意容器平台）

仓库自带多阶段构建的 `Dockerfile` 与 Render Blueprint（`render.yaml`），部署时无需额外配置：

```bash
# 本地验证镜像（等价于 Render 的构建过程）
docker build -t math-probe .
docker run --rm -p 8080:8080 math-probe
```

- 平台注入的 `PORT` 环境变量会被 `server.port: ${PORT:${SERVER_PORT:8080}}` 自动接管，无需改配置；
- 健康检查路径：`GET /api/catalog`；
- **Render**：`New +` → `Blueprint` 选择本仓库（或 `New +` → `Web Service` → Runtime 选 Docker → Dockerfile 默认即是），首次部署约 3–5 分钟；免费实例 15 分钟无流量会休眠，冷启动约 30 秒；
- **数据持久化**：H2 文件库位于容器内 `/app/data`，免费实例的磁盘是临时的，重新部署/重启后历史会话会清空（题库每次启动自动重建，因此功能不受影响）。需要保留历史时，挂载 Render Disk 到 `/app/data`，或把 `spring.datasource` 换成 Postgres；
- **AI 诊断**：在平台的 Environment 中设置 `DEEPSEEK_API_KEY`（`sync: false` 表示不在代码中留存），不设置则自动走规则化诊断。

线上首页实拍（Render）：[docs/screens/08-online-home.png](docs/screens/08-online-home.png)

### 测试与验收

```bash
mvn test                    # 9 个单测：判题器 6 + 自适应模拟 3
node tools/validate-banks.js   # 题库结构与答案校验
node tools/smoke.js            # 端到端 API 冒烟
```

- **自适应模拟**（`AdaptiveSimulationTest`）：合成 12×3×8 题池、80 组模拟（5 个真值 × 16 次、每组 24 题）下，平均 |θ 误差| < 0.45、95% 分位 < 0.95、平均 SE < 0.55、年级误差 ≤ 1.25 的比例 ≥ 70%、选题难度与能力平均距离 < 1.2，并验证选题不重复；
- **判题器**（`AnswerJudgeTest`）：全角/空格/等价分数（`0.833…` ≈ `5/6`）、数值表达式、单选字母/文本、别名兜底；
- **浏览器验收**（Playwright，见 `docs/screens`）：桌面与手机双端，覆盖开始 → 逐题作答 → 答错反馈 → 交卷 → 报告 → 历史 → 重开已完成会话，运行期 console/page 错误为 0；线上另有一轮 AI 验收：点「生成诊断」→ 等 `done` → 断言六段标题渲染、无「正在生成」残留、按钮复位。

![手机答题](docs/screens/06-question-mobile.png)

---

## 七、设计取舍与已知边界

- **定位精度与题量**：340 道题池对「学期级」定位足够；标准模式 20 题实测报告给出的标准差约 ±0.37，跨年级边界（如五上/五下）并非每道都判得准，因此报告用「置信区间 + 百分位」表达不确定性，而不是假装精确；
- **题库形态**：人工题覆盖主教材课标，生成题负责冷启动覆盖与参数校准；难度分布按年级分层，跨年级的「回跳」设计用于暴露前序知识缺口；
- **匿名体系**：仅用 `X-Client-Id`（前端 `crypto.randomUUID` 去横线）关联历史，不做账号体系，因此换浏览器/清缓存会丢失历史；
- **AI 依赖外部服务**：仅用于「学习建议」文本，不参与能力估计；失败自动降级，评测链路上无单点依赖；
- **SSE 的身份问题**：报告页的流式诊断用 `fetch` 读取事件流，而不是 `EventSource`——后者无法自定义请求头，会以匿名身份到达后端而被判定为「非本人会话」；因此手写了 SSE 帧解析（`delta`/`done`/`error`），并用 `AbortController` 支持中途取消；
- **免费实例的数据寿命**：Render 免费实例没有持久磁盘，重新部署或实例回收会重置 H2 文件（`MATHPROBE_DB_PATH` 指向挂载盘即可持久化），历史记录只在实例存活期间有效；
- **前端零构建**：刻意不引入框架与打包器，便于单 jar 交付与直接改静态资源热更新（Spring Boot 静态目录即生效）。

## 八、目录

```
src/main/java/com/mathprobe/
  config/        AssessmentProperties · AiProperties · DataProperties · AsyncConfig
  psychometric/  AbilityScale · AbilityEstimator · ItemSelector · GradeEstimator · AbilityState · KnowledgeTracer
  judge/         AnswerJudge · ExpressionEvaluator · AnswerNormalizer · Judgement
  service/       AssessmentService · AnalyticsService · ReportService · CatalogService · ItemStatService
  web/           CatalogController · AssessmentController · ReportController · ClientIdentity · GlobalExceptionHandler
  common/        ApiResponse · ErrorCode · BizException · TimeFormats
  data/          ItemMapper · SessionMapper · SessionAnswerMapper · ItemStatMapper（+ resources/mapper/*.xml）
src/main/resources/
  static/        index.html · styles.css · app.js
  data/          knowledge-points.json · misconceptions.json · items/g01..g12.json
  schema.sql · application.yml
tools/           validate-banks.js · smoke.js
docs/screens/    桌面/手机端验收截图
```
