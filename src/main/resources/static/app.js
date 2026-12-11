/* ==========================================================================
   MathProbe 前端应用
   纯原生 JS，无构建依赖。结构：
   1) 基础设施（请求、存储、工具函数）
   2) 首页：目录加载、模式选择、开始测评、历史记录
   3) 测评页：题目渲染、作答、实时能力仪表、键盘交互
   4) 报告页：年级定位、领域、知识点、错因、轨迹、逐题回顾、AI/规则诊断
   ========================================================================== */
(function () {
  'use strict';

  /* ------------------------------ 常量 ------------------------------ */
  var SUCCESS_CODE = '00000';
  var CLIENT_KEY = 'mp_client_id';
  var ACTIVE_KEY = 'mp_active_session';
  var LAST_MODE_KEY = 'mp_last_mode';
  var LAST_GRADE_KEY = 'mp_last_grade';
  var LEVEL_TEXT = { easy: '基础', medium: '中等', hard: '挑战' };
  var THETA_MIN = -4;
  var THETA_MAX = 4;

  /* ------------------------------ 状态 ------------------------------ */
  var state = {
    catalog: null,
    clientId: null,
    mode: 'standard',
    sessionId: null,
    modeLabel: '',
    item: null,
    ability: null,
    progress: { answered: 0, total: 12, correct: 0, accuracy: 0 },
    historyPoints: [],
    answerResult: null,
    answeredCount: 0,
    correctCount: 0,
    startedAt: 0,
    timerId: null,
    busy: false,
    result: null,
    aiAbort: null,
    aiRaw: '',
    aiRendering: false,
    reviewOpen: false
  };

  /* ------------------------------ 工具 ------------------------------ */
  function $(selector, root) {
    return (root || document).querySelector(selector);
  }

  function $$(selector, root) {
    return Array.prototype.slice.call((root || document).querySelectorAll(selector));
  }

  function escapeHtml(text) {
    return String(text == null ? '' : text)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  /** 轻量数学排版：仅处理上标，其余保持纯文本，避免引入外部渲染库。 */
  function formatMath(text) {
    var html = escapeHtml(text);
    html = html.replace(/([A-Za-z0-9)])\^(-?\d+)/g, '$1<sup>$2</sup>');
    return html;
  }

  function levelText(level) {
    return LEVEL_TEXT[level] || level || '—';
  }

  function formatClock(ms) {
    var total = Math.max(0, Math.floor(ms / 1000));
    var minutes = Math.floor(total / 60);
    var seconds = total % 60;
    return (minutes < 10 ? '0' : '') + minutes + ':' + (seconds < 10 ? '0' : '') + seconds;
  }

  function formatDuration(ms) {
    if (!ms || ms <= 0) {
      return '—';
    }
    var minutes = Math.floor(ms / 60000);
    var seconds = Math.round((ms % 60000) / 1000);
    if (minutes <= 0) {
      return seconds + ' 秒';
    }
    return minutes + ' 分 ' + seconds + ' 秒';
  }

  function clamp(value, min, max) {
    return Math.min(max, Math.max(min, value));
  }

  function round(value, digits) {
    var factor = Math.pow(10, digits || 0);
    return Math.round(value * factor) / factor;
  }

  var toastTimer = null;
  function toast(message) {
    var node = $('#toast');
    node.textContent = message;
    node.classList.add('show');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(function () {
      node.classList.remove('show');
    }, 3600);
  }

  function ensureClientId() {
    var stored = null;
    try {
      stored = window.localStorage.getItem(CLIENT_KEY);
    } catch (ignore) {
      stored = null;
    }
    if (!stored || !/^[A-Za-z0-9_-]{8,64}$/.test(stored)) {
      stored = generateClientId();
      try {
        window.localStorage.setItem(CLIENT_KEY, stored);
      } catch (ignore) { /* 隐私模式下忽略 */ }
    }
    state.clientId = stored;
  }

  function generateClientId() {
    if (window.crypto && typeof window.crypto.randomUUID === 'function') {
      return window.crypto.randomUUID().replace(/-/g, '');
    }
    var bytes = [];
    for (var i = 0; i < 16; i++) {
      bytes.push(Math.floor(Math.random() * 256).toString(16).padStart(2, '0'));
    }
    return bytes.join('') + Date.now().toString(16);
  }

  /* ------------------------------ 请求层 ------------------------------ */
  function request(path, options) {
    var opts = options || {};
    var headers = {
      'Accept': 'application/json',
      'X-Client-Id': state.clientId || ''
    };
    if (opts.body !== undefined) {
      headers['Content-Type'] = 'application/json';
    }
    return fetch(path, {
      method: opts.method || 'GET',
      headers: headers,
      credentials: 'same-origin',
      body: opts.body === undefined ? undefined : JSON.stringify(opts.body)
    }).then(function (response) {
      return response.json().catch(function () {
        return null;
      }).then(function (payload) {
        if (!response.ok || !payload) {
          throw new Error(describeHttpError(response, payload));
        }
        if (payload.code !== SUCCESS_CODE) {
          var error = new Error(payload.userTip || payload.message || '请求失败');
          error.code = payload.code;
          throw error;
        }
        return payload.data;
      });
    });
  }

  function describeHttpError(response, payload) {
    if (payload && (payload.userTip || payload.message)) {
      return payload.userTip || payload.message;
    }
    if (response.status === 404) {
      return '接口不存在，请确认后端已启动（http://localhost:8081）';
    }
    if (response.status >= 500) {
      return '服务器开小差了（HTTP ' + response.status + '）';
    }
    return '请求失败（HTTP ' + response.status + '）';
  }

  /* ------------------------------ 首页 ------------------------------ */
  function boot() {
    ensureClientId();
    bindStaticEvents();
    updateEnginePill(true);
    loadCatalog();
    loadHistory();
    restoreActiveSession();
  }

  function bindStaticEvents() {
    $$('[data-nav="home"]').forEach(function (node) {
      node.addEventListener('click', function (event) {
        event.preventDefault();
        if (state.timerId) {
          toast('测评进行中，可随时继续；进度已自动保存');
          return;
        }
        showView('home');
      });
    });
    $('#nav-history').addEventListener('click', function () {
      showView('home');
      var panel = $('.history-panel');
      if (panel) {
        panel.scrollIntoView({ behavior: 'smooth', block: 'center' });
        panel.classList.add('panel-flash');
        setTimeout(function () { panel.classList.remove('panel-flash'); }, 900);
      }
      loadHistory();
    });
    $('#start-btn').addEventListener('click', startAssessment);
    $('#refresh-history').addEventListener('click', loadHistory);
    $('#quit-btn').addEventListener('click', confirmQuit);
    $('#next-btn').addEventListener('click', advance);
    $('#report-home').addEventListener('click', function () { showView('home'); loadHistory(); });
    $('#report-retry').addEventListener('click', function () {
      if (state.modeLabel) {
        startAssessment();
      } else {
        showView('home');
      }
    });
    $('#review-toggle').addEventListener('click', toggleReviewAll);
    $('#ai-btn').addEventListener('click', generateAiReport);
    document.addEventListener('keydown', onKeydown);
  }

  function updateEnginePill(online) {
    var pill = $('#engine-pill');
    if (!pill) {
      return;
    }
    pill.classList.toggle('offline', !online);
    pill.innerHTML = '<span class="dot" aria-hidden="true"></span>' + (online ? '自适应引擎 · 在线' : '引擎未连接');
  }

  function loadCatalog() {
    request('/api/catalog').then(function (catalog) {
      state.catalog = catalog;
      renderModes(catalog.modes);
      renderGrades(catalog.grades);
      $('#bank-meta').textContent = catalog.itemCount + ' 道题 · ' + catalog.knowledgePoints.length + ' 个知识点';
      $('#start-btn').disabled = false;
      updateEnginePill(true);
      var storedMode = null;
      try { storedMode = window.localStorage.getItem(LAST_MODE_KEY); } catch (ignore) { storedMode = null; }
      var target = catalog.modes.some(function (mode) { return mode.code === storedMode; })
        ? storedMode
        : (catalog.modes[1] ? catalog.modes[1].code : catalog.modes[0].code);
      selectMode(target);
    }).catch(function (error) {
      $('#bank-meta').textContent = '题库加载失败';
      updateEnginePill(false);
      toast(error.message);
    });
  }

  function renderModes(modes) {
    var host = $('#mode-cards');
    host.innerHTML = '';
    modes.forEach(function (mode) {
      var button = document.createElement('button');
      button.type = 'button';
      button.className = 'mode-card';
      button.setAttribute('role', 'radio');
      button.setAttribute('aria-checked', 'false');
      button.dataset.code = mode.code;
      button.innerHTML =
        '<strong>' + escapeHtml(mode.label) + '</strong>' +
        '<span class="mode-items">' + mode.items + ' 题</span>' +
        '<span class="mode-desc">' + escapeHtml(mode.description) + '</span>';
      button.addEventListener('click', function () { selectMode(mode.code); });
      host.appendChild(button);
    });
  }

  function selectMode(code) {
    state.mode = code;
    $$('#mode-cards .mode-card').forEach(function (card) {
      card.setAttribute('aria-checked', card.dataset.code === code ? 'true' : 'false');
    });
    try { window.localStorage.setItem(LAST_MODE_KEY, code); } catch (ignore) { /* noop */ }
  }

  function renderGrades(grades) {
    var select = $('#start-grade');
    var stored = null;
    try { stored = Number(window.localStorage.getItem(LAST_GRADE_KEY)); } catch (ignore) { stored = null; }
    select.innerHTML = '';
    grades.forEach(function (grade) {
      var option = document.createElement('option');
      option.value = String(grade.grade);
      option.textContent = grade.name + '（' + grade.stage + '）';
      select.appendChild(option);
    });
    var wanted = stored && stored >= 1 && stored <= 12 ? stored : 6;
    select.value = String(wanted);
  }

  function startAssessment() {
    if (state.busy) {
      return;
    }
    var startGrade = Number($('#start-grade').value || 6);
    var nickname = ($('#nickname').value || '').trim().slice(0, 12);
    state.busy = true;
    var button = $('#start-btn');
    button.disabled = true;
    button.querySelector('span').textContent = '正在为你定题…';
    request('/api/assessments', {
      method: 'POST',
      body: { mode: state.mode, nickname: nickname || null, startGrade: startGrade }
    }).then(function (data) {
      try { window.localStorage.setItem(LAST_GRADE_KEY, String(startGrade)); } catch (ignore) { /* noop */ }
      state.sessionId = data.sessionId;
      state.modeLabel = data.modeLabel;
      state.ability = data.ability;
      state.item = data.item;
      state.progress = data.progress;
      state.historyPoints = [];
      state.answerResult = null;
      state.answeredCount = data.progress.answered;
      state.correctCount = data.progress.correct;
      try {
        window.localStorage.setItem(ACTIVE_KEY, JSON.stringify({ sessionId: data.sessionId, mode: state.mode }));
      } catch (ignore) { /* noop */ }
      enterTest(true);
    }).catch(function (error) {
      toast(error.message);
    }).finally(function () {
      state.busy = false;
      button.disabled = false;
      button.querySelector('span').textContent = '开始测评';
    });
  }

  /* ------------------------------ 历史 ------------------------------ */
  function loadHistory() {
    request('/api/assessments?page=1&size=6').then(function (page) {
      renderHistory(page);
    }).catch(function (error) {
      var host = $('#history-list');
      host.innerHTML = '<p class="muted small">历史记录暂不可用：' + escapeHtml(error.message) + '</p>';
    });
  }

  function renderHistory(page) {
    var host = $('#history-list');
    if (!page.items || page.items.length === 0) {
      host.innerHTML = '<p class="muted">还没有测评记录，完成第一次测评后这里会显示你的历史定位。</p>';
      return;
    }
    host.innerHTML = '';
    page.items.forEach(function (item) {
      var row = document.createElement('div');
      row.className = 'history-row';
      row.setAttribute('role', 'button');
      row.setAttribute('tabindex', '0');
      row.dataset.sessionId = String(item.sessionId);
      var accuracy = Math.round(item.accuracy || 0);
      var statusText = item.status === 'FINISHED' ? '已完成' : '进行中';
      row.innerHTML =
        '<span class="history-badge">' + escapeHtml(item.gradeLabel || '—') + '</span>' +
        '<span class="history-main"><b>' + escapeHtml(item.nickname || '同学') +
        ' · ' + escapeHtml(item.modeLabel || '') + '</b><span>' + escapeHtml(item.startedAt || '') +
        ' · ' + statusText + ' · ' + item.answered + ' 题 · 用时 ' + formatDuration(item.durationMs) + '</span></span>' +
        '<span class="history-acc">' + accuracy + '%</span>' +
        '<span class="muted small">打开 →</span>';
      function open() { openSession(item); }
      row.addEventListener('click', open);
      row.addEventListener('keydown', function (event) {
        if (event.key === 'Enter' || event.key === ' ') {
          event.preventDefault();
          open();
        }
      });
      host.appendChild(row);
    });
  }

  function openSession(entry) {
    request('/api/assessments/' + entry.sessionId).then(function (sessionView) {
      if (sessionView.status === 'FINISHED') {
        return request('/api/assessments/' + entry.sessionId + '/report').then(function (result) {
          showReport(result);
        });
      }
      state.sessionId = sessionView.sessionId;
      state.ability = sessionView.ability;
      state.item = sessionView.item;
      state.progress = sessionView.progress;
      state.modeLabel = entry.modeLabel || '测评';
      state.historyPoints = [];
      state.answeredCount = sessionView.progress.answered;
      state.correctCount = sessionView.progress.correct;
      state.answerResult = null;
      enterTest(false);
    }).catch(function (error) {
      toast(error.message);
    });
  }

  function restoreActiveSession() {
    var raw = null;
    try { raw = window.localStorage.getItem(ACTIVE_KEY); } catch (ignore) { raw = null; }
    if (!raw) {
      return;
    }
    var saved;
    try { saved = JSON.parse(raw); } catch (ignore) { saved = null; }
    if (!saved || !saved.sessionId) {
      return;
    }
    request('/api/assessments/' + saved.sessionId).then(function (sessionView) {
      if (sessionView.status === 'FINISHED' || !sessionView.item) {
        try { window.localStorage.removeItem(ACTIVE_KEY); } catch (ignore) { /* noop */ }
        return;
      }
      if (!document.querySelector('#view-test').hidden) {
        return;
      }
      state.sessionId = sessionView.sessionId;
      state.ability = sessionView.ability;
      state.item = sessionView.item;
      state.progress = sessionView.progress;
      state.modeLabel = state.modeLabel || '测评';
      state.historyPoints = [];
      state.answeredCount = sessionView.progress.answered;
      state.correctCount = sessionView.progress.correct;
      state.answerResult = null;
      enterTest(false);
      toast('已恢复上次未完成的测评，继续加油');
    }).catch(function () {
      try { window.localStorage.removeItem(ACTIVE_KEY); } catch (ignore) { /* noop */ }
    });
  }

  /* ------------------------------ 测评 ------------------------------ */
  function enterTest(fresh) {
    showView('test');
    if (fresh || !state.startedAt) {
      state.startedAt = Date.now();
    }
    startTimer();
    renderQuestion(state.item);
    updateGauge(state.ability);
    updateProgress(state.progress);
  }

  function startTimer() {
    stopTimer();
    var tick = function () {
      var node = $('#timer');
      if (node) {
        node.textContent = formatClock(Date.now() - state.startedAt);
      }
    };
    tick();
    state.timerId = setInterval(tick, 1000);
  }

  function stopTimer() {
    if (state.timerId) {
      clearInterval(state.timerId);
      state.timerId = null;
    }
  }

  function confirmQuit() {
    if (window.confirm('退出后进度会保存，可以在「最近测评」里继续。确定退出吗？')) {
      stopTimer();
      showView('home');
      loadHistory();
    }
  }

  function renderQuestion(item) {
    state.item = item;
    state.answerResult = null;
    var card = $('#question-card');
    card.classList.remove('answered');
    $('#q-kp').textContent = item.kpName || '综合';
    $('#q-grade').textContent = item.gradeLabel || (item.grade + ' 年级');
    var levelChip = $('#q-level');
    levelChip.textContent = '难度 · ' + levelText(item.level);
    levelChip.dataset.level = item.level || '';
    $('#q-stem').innerHTML = formatMath(item.stem);
    $('#seq-now').textContent = item.seq;
    $('#seq-total').textContent = item.total;

    var feedback = $('#feedback');
    feedback.hidden = true;
    feedback.className = 'feedback';
    feedback.innerHTML = '';

    var next = $('#next-btn');
    next.hidden = true;
    next.disabled = false;
    next.innerHTML = '下一题 <svg viewBox="0 0 24 24" width="16" height="16" aria-hidden="true"><path d="M5 12h13M13 6l6 6-6 6" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/></svg>';

    renderAnswerArea(item);
    $('#key-hint').textContent = item.type === 'single'
      ? '按 A–D 选择 · Enter 下一题'
      : '输入答案后按 Enter 提交';
    itemStartAt = Date.now();
  }

  var itemStartAt = Date.now();

  function renderAnswerArea(item) {
    var host = $('#answer-area');
    host.innerHTML = '';
    if (item.type === 'single') {
      var group = document.createElement('div');
      group.className = 'option-group';
      group.setAttribute('role', 'radiogroup');
      group.setAttribute('aria-label', '答案选项');
      (item.options || []).forEach(function (option, index) {
        var button = document.createElement('button');
        button.type = 'button';
        button.className = 'option';
        button.setAttribute('role', 'radio');
        button.setAttribute('aria-checked', 'false');
        button.dataset.key = option.key;
        button.innerHTML = '<span class="opt-key">' + escapeHtml(option.key) + '</span>' +
          '<span class="opt-text">' + formatMath(option.text) + '</span>';
        button.addEventListener('click', function () {
          if (state.busy || state.answerResult) {
            return;
          }
          markChoice(option.key);
          submitAnswer(option.key);
        });
        host.appendChild(button);
        if (index === 0) {
          button.focus({ preventScroll: true });
        }
      });
    } else {
      var row = document.createElement('div');
      row.className = 'fill-row';
      var input = document.createElement('input');
      input.type = 'text';
      input.id = 'fill-answer';
      input.placeholder = '在这里输入答案';
      input.autocomplete = 'off';
      input.setAttribute('aria-label', '填写答案');
      var button = document.createElement('button');
      button.type = 'button';
      button.className = 'btn btn-primary';
      button.textContent = '提交答案';
      button.addEventListener('click', function () {
        submitAnswer(input.value);
      });
      row.appendChild(input);
      row.appendChild(button);
      host.appendChild(row);
      var hint = document.createElement('p');
      hint.className = 'fill-hint';
      hint.textContent = '可输入数字、分数（如 3/4）或表达式；判题会自动归一化格式。';
      host.appendChild(hint);
      setTimeout(function () { input.focus({ preventScroll: true }); }, 30);
    }
  }

  function markChoice(key) {
    $$('#answer-area .option').forEach(function (node) {
      node.setAttribute('aria-checked', node.dataset.key === key ? 'true' : 'false');
    });
  }

  function submitAnswer(raw) {
    if (state.busy || state.answerResult) {
      return;
    }
    var answer = (raw == null ? '' : String(raw)).trim();
    if (!answer) {
      toast('先写下答案再提交吧');
      var input = $('#fill-answer');
      if (input) {
        input.focus();
      }
      return;
    }
    state.busy = true;
    setAnswerDisabled(true);
    request('/api/assessments/' + state.sessionId + '/answers', {
      method: 'POST',
      body: {
        itemKey: state.item.itemKey,
        answer: answer,
        clientSeq: state.item.seq,
        elapsedMs: clamp(Date.now() - itemStartAt, 0, 3600000)
      }
    }).then(function (data) {
      state.answerResult = data;
      state.ability = data.ability;
      state.progress = data.progress;
      state.answeredCount = data.progress.answered;
      state.correctCount = data.progress.correct;
      state.historyPoints.push({
        seq: state.item.seq,
        theta: data.ability.theta,
        correct: data.correct,
        itemGrade: state.item.grade
      });
      updateGauge(data.ability);
      updateProgress(data.progress);
      renderFeedback(data, answer);
    }).catch(function (error) {
      setAnswerDisabled(false);
      toast(error.message);
    }).finally(function () {
      state.busy = false;
    });
  }

  function setAnswerDisabled(disabled) {
    $$('#answer-area .option').forEach(function (node) { node.disabled = disabled; });
    var input = $('#fill-answer');
    if (input) {
      input.disabled = disabled;
    }
    var submit = $('#answer-area .fill-row .btn');
    if (submit) {
      submit.disabled = disabled;
    }
  }

  function renderFeedback(data, answer) {
    var feedback = $('#feedback');
    feedback.hidden = false;
    feedback.className = 'feedback ' + (data.correct ? 'good' : 'bad');
    var parts = [];
    parts.push('<div class="feedback-head">' + (data.correct ? '✓ 答对了' : '✗ 这道题没答对') + '</div>');
    if (!data.correct) {
      parts.push('<p class="fb-answer">正确答案：<b>' + formatMath(data.correctAnswerText || data.correctAnswer || '—') + '</b></p>');
    }
    if (data.explain) {
      parts.push('<p class="fb-explain">' + formatMath(data.explain) + '</p>');
    }
    if (!data.correct && data.misconceptionLabel) {
      parts.push('<p class="fb-mis">错因诊断：<b>' + escapeHtml(data.misconceptionLabel) + '</b></p>');
    }
    feedback.innerHTML = parts.join('');

    if (state.item.type === 'single') {
      $$('#answer-area .option').forEach(function (node) {
        node.disabled = true;
        if (node.dataset.key === data.correctAnswer) {
          node.classList.add('correct');
        } else if (node.dataset.key === answer && !data.correct) {
          node.classList.add('wrong');
        }
      });
    } else {
      var input = $('#fill-answer');
      if (input) {
        input.disabled = true;
        input.value = answer;
      }
    }

    var next = $('#next-btn');
    next.hidden = false;
    if (data.finished) {
      next.disabled = false;
      next.innerHTML = '查看测评报告 <svg viewBox="0 0 24 24" width="16" height="16" aria-hidden="true"><path d="M5 12h13M13 6l6 6-6 6" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/></svg>';
      $('#key-hint').textContent = '按 Enter 查看报告';
    } else {
      $('#key-hint').textContent = '按 Enter 继续下一题';
    }
    next.focus({ preventScroll: true });
  }

  function advance() {
    var result = state.answerResult;
    if (!result) {
      return;
    }
    if (result.finished) {
      finishAssessment();
      return;
    }
    if (!result.nextItem) {
      toast('正在加载下一题…');
      return;
    }
    state.answerResult = null;
    renderQuestion(result.nextItem);
  }

  function finishAssessment() {
    if (state.busy) {
      return;
    }
    state.busy = true;
    request('/api/assessments/' + state.sessionId + '/finish', { method: 'POST' })
      .then(function (result) {
        try { window.localStorage.removeItem(ACTIVE_KEY); } catch (ignore) { /* noop */ }
        stopTimer();
        showReport(result);
      })
      .catch(function (error) {
        toast(error.message);
      })
      .finally(function () {
        state.busy = false;
      });
  }

  function updateGauge(ability) {
    if (!ability) {
      return;
    }
    state.ability = ability;
    $('#live-grade').textContent = ability.gradeLabel || '—';
    $('#live-range').textContent = '区间 ' + ability.ciLow + '–' + ability.ciHigh + ' 年级 · 置信度 ' +
      Math.round((ability.confidence || 0) * 100) + '% · 百分位 ' + round(ability.percentile || 0, 1) + '%';
    var marker = $('#gauge-marker');
    if (marker) {
      var grade = clamp(ability.gradeEstimate || 1, 1, 12);
      marker.style.left = ((grade - 1) / 11 * 100) + '%';
    }
  }

  function updateProgress(progress) {
    if (!progress) {
      return;
    }
    state.progress = progress;
    var answered = progress.answered || 0;
    var total = progress.total || 1;
    var percent = Math.round(answered / total * 100);
    $('#progress-fill').style.width = percent + '%';
    var track = $('#progress-track');
    track.setAttribute('aria-valuenow', String(percent));
    $('#stat-answered').textContent = answered;
    $('#stat-correct').textContent = progress.correct || 0;
    $('#stat-accuracy').textContent = answered > 0 ? Math.round(progress.accuracy || 0) + '%' : '—';
    renderSparkline();
  }

  function renderSparkline() {
    var line = $('#spark-line');
    if (!line) {
      return;
    }
    var points = state.historyPoints;
    if (points.length === 0) {
      line.setAttribute('points', '');
      return;
    }
    var count = Math.max(1, state.progress.total || points.length);
    var coords = points.map(function (point, index) {
      var x = (index / Math.max(1, count - 1)) * 100;
      var y = 4 + (1 - (clamp(point.theta, THETA_MIN, THETA_MAX) - THETA_MIN) / (THETA_MAX - THETA_MIN)) * 28;
      return round(x, 2) + ',' + round(y, 2);
    });
    line.setAttribute('points', coords.join(' '));
  }

  function onKeydown(event) {
    if ($('#view-test').hidden) {
      return;
    }
    if (event.target && (event.target.tagName === 'INPUT' || event.target.tagName === 'SELECT')) {
      if (event.key === 'Enter' && !state.answerResult) {
        event.preventDefault();
        submitAnswer(event.target.value);
      }
      return;
    }
    if (state.answerResult && event.key === 'Enter') {
      event.preventDefault();
      advance();
      return;
    }
    var key = event.key ? event.key.toUpperCase() : '';
    if (!state.answerResult && ['A', 'B', 'C', 'D'].indexOf(key) >= 0) {
      var option = document.querySelector('#answer-area .option[data-key="' + key + '"]');
      if (option && !option.disabled) {
        event.preventDefault();
        option.click();
      }
    }
  }

  /* ------------------------------ 报告 ------------------------------ */
  function showView(name) {
    ['home', 'test', 'report'].forEach(function (view) {
      var node = $('#view-' + view);
      if (node) {
        node.hidden = view !== name;
      }
    });
    if (name !== 'test') {
      stopTimer();
    }
    window.scrollTo({ top: 0, behavior: 'auto' });
  }

  function showReport(result) {
    state.result = result;
    state.modeLabel = result.modeLabel || state.modeLabel;
    showView('report');
    renderReport(result);
  }

  function renderReport(result) {
    var ability = result.ability || {};
    var summary = result.summary || {};
    $('#report-name').textContent = result.nickname || '同学';
    var metaParts = [];
    if (result.modeLabel) {
      metaParts.push(result.modeLabel);
    }
    if (summary.startedAt) {
      metaParts.push(summary.startedAt);
    }
    if (summary.answered) {
      metaParts.push(summary.answered + ' 题');
    }
    metaParts.push(result.finished ? '已完成' : '进行中');
    $('#report-meta').textContent = metaParts.join(' · ');

    $('#r-grade').textContent = ability.gradeLabel || '—';
    $('#r-grade-sub').textContent = '能力值 θ = ' + round(ability.theta || 0, 2) +
      ' · 标准误 ±' + round(ability.standardError || 0, 2) + ' · ' + (ability.stage || '');
    $('#r-ci').textContent = (ability.ciLow || '—') + ' – ' + (ability.ciHigh || '—') + ' 年级';
    $('#r-percentile').textContent = round(ability.percentile || 0, 1) + '%';
    $('#r-accuracy').textContent = Math.round(summary.accuracy || 0) + '%（' +
      (summary.correct || 0) + ' / ' + (summary.answered || 0) + '）';
    $('#r-duration').textContent = formatDuration(summary.durationMs) + ' / ' + (summary.answered || 0) + ' 题';

    var grade = clamp(ability.gradeEstimate || 1, 1, 12);
    $('#ruler-marker').style.left = ((grade - 1) / 11 * 100) + '%';

    renderDomains(result.domains || []);
    renderKps(result.knowledgePoints || []);
    renderMisconceptions(result.misconceptions || []);
    renderTimeline(result.timeline || []);
    renderReview(result.review || []);
    prepareAi(result);
  }

  function renderDomains(domains) {
    var host = $('#domain-bars');
    if (domains.length === 0) {
      host.innerHTML = '<p class="muted small">本模式未覆盖领域数据。</p>';
      return;
    }
    host.innerHTML = domains.map(function (domain) {
      var accuracy = Math.round(domain.accuracy || 0);
      var tone = accuracy >= 75 ? '' : (accuracy >= 50 ? ' warn' : ' bad');
      return '<div class="bar-row">' +
        '<div class="bar-top"><span>' + escapeHtml(domain.name) + '</span>' +
        '<span>' + accuracy + '%（' + domain.correct + '/' + domain.answered + '）</span></div>' +
        '<div class="bar-track"><span class="bar-fill' + tone + '" style="width:' + clamp(accuracy, 2, 100) + '%"></span></div>' +
        '</div>';
    }).join('');
  }

  function renderKps(kps) {
    var host = $('#kp-list');
    if (kps.length === 0) {
      host.innerHTML = '<li class="muted small">暂无知识点数据。</li>';
      return;
    }
    var sorted = kps.slice().sort(function (a, b) { return (a.mastery || 0) - (b.mastery || 0); });
    host.innerHTML = sorted.slice(0, 14).map(function (kp) {
      var mastery = Math.round((kp.mastery || 0) * 100);
      var color = mastery >= 75 ? 'var(--ok)' : (mastery >= 50 ? 'var(--accent)' : (mastery >= 30 ? 'var(--gold)' : 'var(--bad)'));
      return '<li class="kp-row">' +
        '<div class="kp-top"><span class="kp-name">' + escapeHtml(kp.name) +
        '<span class="kp-grade">' + escapeHtml(kp.gradeLabel || (kp.grade + ' 年级')) + '</span></span>' +
        '<span class="kp-pct">' + mastery + '% · ' + escapeHtml(kp.masteryLabel || '') +
        '（' + kp.correct + '/' + kp.answered + '）</span></div>' +
        '<div class="kp-track"><span style="width:' + clamp(mastery, 2, 100) + '%;background:' + color + '"></span></div>' +
        '</li>';
    }).join('');
  }

  function renderMisconceptions(misconceptions) {
    var host = $('#mis-list');
    if (misconceptions.length === 0) {
      host.innerHTML = '<p class="muted small">本次测评没有记录到典型错误模式。</p>';
      return;
    }
    host.innerHTML = misconceptions.slice(0, 8).map(function (mis) {
      return '<span class="mis-chip" title="' + escapeHtml(mis.description || '') + '">' +
        escapeHtml(mis.label) + ' <b>×' + mis.count + '</b></span>';
    }).join('');
  }

  function renderTimeline(points) {
    var svg = $('#timeline-chart');
    if (!points || points.length === 0) {
      svg.innerHTML = '';
      return;
    }
    var width = 640;
    var height = 180;
    var padLeft = 42;
    var padRight = 16;
    var padTop = 16;
    var padBottom = 30;
    var innerWidth = width - padLeft - padRight;
    var innerHeight = height - padTop - padBottom;
    function xOf(index) {
      return padLeft + (points.length <= 1 ? innerWidth / 2 : index / (points.length - 1) * innerWidth);
    }
    function yOf(theta) {
      var ratio = (clamp(theta, THETA_MIN, THETA_MAX) - THETA_MIN) / (THETA_MAX - THETA_MIN);
      return padTop + (1 - ratio) * innerHeight;
    }
    var parts = [];
    parts.push('<rect x="0" y="0" width="' + width + '" height="' + height + '" fill="none"></rect>');
    var guideGrades = [1, 4, 7, 9, 12];
    guideGrades.forEach(function (g) {
      var theta = -2.60 + (g - 1) * 0.42;
      var y = yOf(theta);
      parts.push('<line x1="' + padLeft + '" y1="' + round(y, 1) + '" x2="' + (width - padRight) + '" y2="' + round(y, 1) +
        '" stroke="var(--line)" stroke-width="1" stroke-dasharray="3 4"></line>');
      parts.push('<text x="6" y="' + round(y + 4, 1) + '" font-size="10" fill="var(--ink-faint)">' + gradeName(g) + '</text>');
    });
    var areaPoints = points.map(function (point, index) {
      return round(xOf(index), 1) + ',' + round(yOf(point.theta), 1);
    });
    parts.push('<polyline points="' + areaPoints.join(' ') + '" fill="none" stroke="var(--accent)" stroke-width="2" ' +
      'stroke-linejoin="round" stroke-linecap="round"></polyline>');
    points.forEach(function (point, index) {
      parts.push('<circle cx="' + round(xOf(index), 1) + '" cy="' + round(yOf(point.theta), 1) + '" r="3.2" fill="' +
        (point.correct ? 'var(--ok)' : 'var(--bad)') + '"></circle>');
    });
    parts.push('<line x1="' + padLeft + '" y1="' + (height - padBottom) + '" x2="' + (width - padRight) + '" y2="' +
      (height - padBottom) + '" stroke="var(--line-strong)" stroke-width="1"></line>');
    parts.push('<text x="' + padLeft + '" y="' + (height - 10) + '" font-size="10" fill="var(--ink-faint)">第 1 题</text>');
    parts.push('<text x="' + (width - padRight) + '" y="' + (height - 10) + '" font-size="10" fill="var(--ink-faint)" text-anchor="end">第 ' +
      points.length + ' 题</text>');
    svg.innerHTML = parts.join('');
  }

  function gradeName(grade) {
    var names = ['一年级', '二年级', '三年级', '四年级', '五年级', '六年级',
      '七年级', '八年级', '九年级', '高一', '高二', '高三'];
    return names[grade - 1] || (grade + ' 年级');
  }

  function renderReview(reviews) {
    var host = $('#review-list');
    state.reviewOpen = false;
    var toggle = $('#review-toggle');
    toggle.setAttribute('aria-expanded', 'false');
    toggle.textContent = '展开全部';
    if (!reviews || reviews.length === 0) {
      host.innerHTML = '<li class="muted small">暂无逐题记录。</li>';
      return;
    }
    host.innerHTML = reviews.map(function (review) {
      var answerText = review.userAnswerText || review.userAnswer || '未作答';
      var options = (review.options || []).map(function (option) {
        return option.key + '. ' + escapeHtml(option.text);
      }).join('；');
      var body = [];
      body.push('<div class="rv-stem-full">' + formatMath(review.stem) + '</div>');
      if (options) {
        body.push('<div>' + options + '</div>');
      }
      body.push('<div>你的答案：<span class="rv-answer">' + formatMath(answerText) + '</span></div>');
      body.push('<div>正确答案：<span class="rv-answer">' + formatMath(review.correctAnswerText || review.correctAnswer) + '</span></div>');
      if (review.explain) {
        body.push('<div>' + formatMath(review.explain) + '</div>');
      }
      if (!review.correct && review.misconceptionLabel) {
        body.push('<div>错因：<b>' + escapeHtml(review.misconceptionLabel) + '</b></div>');
      }
      body.push('<div class="muted small">用时 ' + formatClock(review.elapsedMs || 0) + ' · ' + escapeHtml(review.kpName || '') + '</div>');
      return '<li class="review-item" data-correct="' + String(!!review.correct) + '">' +
        '<details><summary>' +
        '<span class="rv-seq">' + String(review.seq).padStart(2, '0') + '</span>' +
        '<span class="rv-stem">' + formatMath(review.stem) + '</span>' +
        '<span class="rv-mark">' + (review.correct ? '✓' : '✗') + '</span>' +
        '</summary><div class="review-body">' + body.join('') + '</div></details></li>';
    }).join('');
  }

  function toggleReviewAll() {
    state.reviewOpen = !state.reviewOpen;
    $$('#review-list details').forEach(function (node) {
      node.open = state.reviewOpen;
    });
    var toggle = $('#review-toggle');
    toggle.setAttribute('aria-expanded', String(state.reviewOpen));
    toggle.textContent = state.reviewOpen ? '收起全部' : '展开全部';
  }

  /* ------------------------------ 诊断 ------------------------------ */
  function prepareAi(result) {
    var host = $('#ai-output');
    var button = $('#ai-btn');
    host.innerHTML = '';
    closeAiSource();
    var intro = document.createElement('div');
    intro.innerHTML = ruleBasedDiagnosis(result);
    host.appendChild(intro);
    var available = !!result.aiAvailable;
    button.disabled = !available;
    if (!available) {
      var note = document.createElement('p');
      note.className = 'ai-status';
      note.textContent = '未配置 AI 密钥，已展示基于测评数据的规则化诊断。配置 DEEPSEEK_API_KEY 后重启服务即可启用 AI 版。';
      host.appendChild(note);
    } else {
      var status = document.createElement('p');
      status.className = 'ai-status';
      status.textContent = '以上为规则化诊断。点击「生成诊断」可获得 AI 撰写的个性化建议。';
      host.appendChild(status);
    }
  }

  function ruleBasedDiagnosis(result) {
    var ability = result.ability || {};
    var summary = result.summary || {};
    var kps = (result.knowledgePoints || []).slice().sort(function (a, b) {
      return (a.mastery || 0) - (b.mastery || 0);
    });
    var weak = kps.filter(function (kp) { return (kp.mastery || 0) < 0.6; }).slice(0, 3);
    var strong = kps.slice().sort(function (a, b) {
      return (b.mastery || 0) - (a.mastery || 0);
    }).filter(function (kp) { return (kp.mastery || 0) >= 0.75; }).slice(0, 3);
    var domains = (result.domains || []).slice().sort(function (a, b) {
      return (a.accuracy || 0) - (b.accuracy || 0);
    });
    var mis = (result.misconceptions || []).filter(function (item) { return (item.count || 0) > 0; });

    var html = [];
    html.push('<h3>能力定位</h3><p>本次测评的定位是 <strong>' + escapeHtml(ability.gradeLabel || '—') +
      '</strong>，置信区间 ' + (ability.ciLow || '—') + '–' + (ability.ciHigh || '—') +
      ' 年级，同龄百分位约 ' + round(ability.percentile || 0, 1) + '%。共完成 ' + (summary.answered || 0) +
      ' 题，正确率 ' + Math.round(summary.accuracy || 0) + '%。</p>');

    if (strong.length > 0) {
      html.push('<h3>你的优势</h3><ul>' + strong.map(function (kp) {
        return '<li>' + escapeHtml(kp.name) + '：掌握度 ' + Math.round((kp.mastery || 0) * 100) + '%</li>';
      }).join('') + '</ul>');
    }

    if (weak.length > 0) {
      html.push('<h3>优先突破</h3><ul>' + weak.map(function (kp) {
        return '<li>' + escapeHtml(kp.name) + '（' + escapeHtml(kp.gradeLabel || '') + '）：掌握度 ' +
          Math.round((kp.mastery || 0) * 100) + '%</li>';
      }).join('') + '</ul>');
      html.push('<p>建议先从「' + escapeHtml(weak[0].name) + '」入手：回到课本定义与例题，把每个步骤写完整，再计时做同类型题 3–5 道。</p>');
    } else if (kps.length > 0) {
      html.push('<h3>优先突破</h3><p>已答题目的知识点掌握度都不低，想要进一步提升，可以尝试更高年级的挑战题，或把速度与书写规范纳入练习。</p>');
    }

    if (mis.length > 0) {
      html.push('<h3>错因诊断</h3><ul>' + mis.slice(0, 3).map(function (item) {
        return '<li>' + escapeHtml(item.label) + '：出现 ' + item.count + ' 次</li>';
      }).join('') + '</ul>');
    }

    if (domains.length > 0) {
      html.push('<h3>领域提示</h3><p>相对薄弱的是 <strong>' + escapeHtml(domains[0].name) + '</strong>（正确率 ' +
        Math.round(domains[0].accuracy || 0) + '%），可以安排每周 2 次专项练习。</p>');
    }
    return html.join('');
  }

  function generateAiReport() {
    if (!state.result || state.aiAbort) {
      return;
    }
    var host = $('#ai-output');
    var button = $('#ai-btn');
    var focus = ($('#ai-focus').value || '').trim();
    host.innerHTML = '<p class="ai-status">正在生成，请稍候…</p><div id="ai-stream" class="caret"></div>';
    var stream = host.querySelector('#ai-stream');
    var scheduled = false;
    state.aiRaw = '';
    button.disabled = true;
    button.textContent = '生成中…';
    var controller = new AbortController();
    state.aiAbort = controller;
    var url = '/api/assessments/' + state.result.sessionId + '/report/ai' + (focus ? '?focus=' + encodeURIComponent(focus) : '');

    function scheduleRender() {
      if (scheduled) {
        return;
      }
      scheduled = true;
      window.requestAnimationFrame(function () {
        scheduled = false;
        if (stream) {
          stream.innerHTML = markdownToHtml(state.aiRaw);
          host.scrollTop = host.scrollHeight;
        }
      });
    }

    function clearAiStatus() {
      var status = host.querySelector('.ai-status');
      if (status) {
        status.remove();
      }
    }

    function settleAi(message) {
      closeAiSource();
      clearAiStatus();
      if (stream) {
        stream.classList.remove('caret');
        stream.innerHTML = state.aiRaw ? markdownToHtml(state.aiRaw) : '';
      }
      if (message) {
        if (state.aiRaw) {
          host.insertAdjacentHTML('beforeend', '<p class="ai-status">' + escapeHtml(message) + '</p>');
        } else {
          host.innerHTML = '<p class="ai-status">' + escapeHtml(message) + '，已为你保留规则化诊断。</p>' +
            '<div>' + ruleBasedDiagnosis(state.result) + '</div>';
        }
      }
      resetAiButton();
    }

    function handleFrame(block) {
      var name = 'message';
      var dataLines = [];
      block.split('\n').forEach(function (line) {
        if (line.indexOf('event:') === 0) {
          name = line.slice(6).trim();
        } else if (line.indexOf('data:') === 0) {
          // 不 trim：SSE 的 data 值原样拼接，delta 可能以空格开头（例如 "##" + " " + "能力定位"），
          // 去掉会把 Markdown 标题与英文单词之间的空格吃掉。
          var value = line.slice(5);
          if (value.charAt(value.length - 1) === '\r') {
            value = value.slice(0, -1);
          }
          dataLines.push(value);
        }
      });
      var data = dataLines.join('\n');
      if (name === 'delta') {
        if (!state.aiRaw) {
          clearAiStatus();
        }
        state.aiRaw += data;
        scheduleRender();
      } else if (name === 'done') {
        settleAi('');
      } else if (name === 'error') {
        var payload = null;
        try { payload = JSON.parse(data); } catch (ignore) { payload = null; }
        settleAi(payload && payload.message ? payload.message : 'AI 服务暂不可用');
      }
    }

    // 不用 EventSource：浏览器 EventSource 不允许自定义请求头，SSE 请求会以匿名身份到达后端，
    // 与建立会话时的 X-Client-Id 不一致而被判定为非本人会话。fetch 读流可以同时带上请求头。
    fetch(url, {
      headers: { 'X-Client-Id': state.clientId || '', Accept: 'text/event-stream' },
      signal: controller.signal
    }).then(function (response) {
      if (!response.ok || !response.body) {
        throw new Error('HTTP ' + response.status);
      }
      var reader = response.body.getReader();
      var decoder = new TextDecoder('utf-8');
      var buffer = '';
      function pump() {
        return reader.read().then(function (chunk) {
          if (chunk.done) {
            return;
          }
          buffer += decoder.decode(chunk.value, { stream: true });
          var index;
          while ((index = buffer.indexOf('\n\n')) >= 0) {
            handleFrame(buffer.slice(0, index));
            buffer = buffer.slice(index + 2);
          }
          return pump();
        });
      }
      return pump();
    }).catch(function (error) {
      if (controller.signal.aborted) {
        return;
      }
      settleAi('AI 服务暂不可用');
    });
  }

  function closeAiSource() {
    if (state.aiAbort) {
      state.aiAbort.abort();
      state.aiAbort = null;
    }
  }

  function resetAiButton() {
    var button = $('#ai-btn');
    if (button) {
      button.disabled = false;
      button.textContent = '生成诊断';
    }
  }

  /** 极简 Markdown：标题、列表、加粗、段落。先转义，保证安全。 */
  function markdownToHtml(markdown) {
    var lines = escapeHtml(markdown).split('\n');
    var out = [];
    var inList = false;
    var paragraph = [];
    function flushParagraph() {
      if (paragraph.length > 0) {
        out.push('<p>' + paragraph.join(' ') + '</p>');
        paragraph = [];
      }
    }
    function flushList() {
      if (inList) {
        out.push('</ul>');
        inList = false;
      }
    }
    lines.forEach(function (line) {
      var trimmed = line.trim();
      if (!trimmed) {
        flushParagraph();
        flushList();
        return;
      }
      if (/^#{1,4}\s+/.test(trimmed)) {
        flushParagraph();
        flushList();
        var heading = trimmed.replace(/^#{1,4}\s+/, '');
        out.push('<h3>' + inline(heading) + '</h3>');
        return;
      }
      if (/^[-*]\s+/.test(trimmed)) {
        flushParagraph();
        if (!inList) {
          out.push('<ul>');
          inList = true;
        }
        out.push('<li>' + inline(trimmed.replace(/^[-*]\s+/, '')) + '</li>');
        return;
      }
      if (/^\d+[.、]\s+/.test(trimmed)) {
        flushParagraph();
        flushList();
        out.push('<p>' + inline(trimmed) + '</p>');
        return;
      }
      flushList();
      paragraph.push(inline(trimmed));
    });
    flushParagraph();
    flushList();
    return out.join('');
  }

  function inline(text) {
    return text.replace(/\*\*([^*]+)\*\*/g, '<strong>$1</strong>')
      .replace(/`([^`]+)`/g, '<code>$1</code>');
  }

  /* ------------------------------ 启动 ------------------------------ */
  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', boot);
  } else {
    boot();
  }
})();
