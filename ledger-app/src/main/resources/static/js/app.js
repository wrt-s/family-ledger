/* ============================================================
   家庭账本前端 - 原生 JS，无外部依赖
   ============================================================ */
const App = {
  token: localStorage.getItem('fl_token') || '',
  user: (() => { try { return JSON.parse(localStorage.getItem('fl_user') || 'null'); } catch { return null; } })(),
  family: (() => { try { return JSON.parse(localStorage.getItem('fl_family') || 'null'); } catch { return null; } })(),
  month: '',
  accounts: [],
  categories: [],
  currentPage: 'dashboard',
  txPage: 1,
  txTotal: 0,
  filters: { type: '', accountId: '', categoryId: '', keyword: '' },
  addType: 'EXPENSE',
  selectedCategory: null,
  chartColors: ['#2563eb','#10b981','#f59e0b','#ef4444','#8b5cf6','#06b6d4','#ec4899','#84cc16','#f97316','#6366f1','#14b8a6','#a855f7'],

  /* ---------- API ---------- */
  async api(path, opts = {}) {
    const config = { method: opts.method || 'GET', headers: { 'Content-Type': 'application/json' } };
    if (this.token) config.headers['Authorization'] = 'Bearer ' + this.token;
    if (opts.body) config.body = JSON.stringify(opts.body);
    let res, json;
    try {
      res = await fetch('/api' + path, config);
      if (!res.ok && res.status === 403) {
        this.logout();
        throw new Error('未登录或登录已过期');
      }
      json = await res.json();
    } catch (e) {
      if (e.message === '未登录或登录已过期') throw e;
      throw new Error('网络异常，请检查服务是否运行');
    }
    if (json.code !== 0) {
      if (json.code === 2001) { this.logout(); }
      throw new Error(json.message || '操作失败');
    }
    return json.data;
  },

  /* ---------- 工具 ---------- */
  fmtCent(c) { return '¥' + (Number(c || 0) / 100).toFixed(2); },
  esc(s) { return String(s == null ? '' : s).replace(/[&<>"']/g, m => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[m])); },
  /** 本地日历日期，避免 toISOString 的 UTC 偏移 */
  localYmd(d = new Date()) {
    return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
  },
  today() { return this.localYmd(); },
  currentMonth() { return this.localYmd().slice(0, 7); },
  toast(msg, type = '') {
    const el = document.getElementById('toast');
    el.textContent = msg;
    el.className = 'toast ' + type;
    clearTimeout(this._toastTimer);
    this._toastTimer = setTimeout(() => el.classList.add('hidden'), 2500);
  },
  show(id) { document.getElementById(id).classList.remove('hidden'); },
  hide(id) { document.getElementById(id).classList.add('hidden'); },

  /* ---------- 主题切换 ---------- */
  applyThemeIcon() {
    const btn = document.getElementById('theme-toggle');
    if (!btn) return;
    btn.textContent = document.documentElement.getAttribute('data-theme') === 'dark' ? '☀️' : '🌙';
  },
  toggleTheme() {
    const dark = document.documentElement.getAttribute('data-theme') === 'dark';
    if (dark) document.documentElement.removeAttribute('data-theme');
    else document.documentElement.setAttribute('data-theme', 'dark');
    try { localStorage.setItem('fl_theme', dark ? 'light' : 'dark'); } catch(e) {}
    this.applyThemeIcon();
  },

  /* ---------- 启动 ---------- */
  init() {
    this.month = this.currentMonth();
    this.applyThemeIcon();
    this.bindAuth();
    this.bindApp();
    if (this.token && this.user) {
      if (this.user.familyId) {
        this.enterApp();
      } else {
        this.show('family-view');
      }
    } else {
      this.show('auth-view');
    }
  },

  /* ---------- 认证绑定 ---------- */
  bindAuth() {
    document.querySelectorAll('.auth-tab').forEach(btn => {
      btn.addEventListener('click', () => {
        document.querySelectorAll('.auth-tab').forEach(b => b.classList.remove('active'));
        btn.classList.add('active');
        const reg = btn.dataset.tab === 'register';
        this.hide(reg ? 'login-form' : 'register-form');
        this.show(reg ? 'register-form' : 'login-form');
      });
    });
    document.querySelectorAll('[data-ftab]').forEach(btn => {
      btn.addEventListener('click', () => {
        document.querySelectorAll('[data-ftab]').forEach(b => b.classList.remove('active'));
        btn.classList.add('active');
        const join = btn.dataset.ftab === 'join';
        this.hide(join ? 'family-create-form' : 'family-join-form');
        this.show(join ? 'family-join-form' : 'family-create-form');
      });
    });
    document.getElementById('login-form').addEventListener('submit', async e => {
      e.preventDefault();
      const pwd = document.getElementById('login-password').value;
      try {
        const data = await this.api('/auth/login', { method: 'POST', body: {
          username: document.getElementById('login-username').value.trim(),
          password: pwd
        }});
        this.saveSession(data);
        if (data.familyId) this.enterApp(); else this.show('family-view');
      } catch (err) { this.toast(err.message, 'error'); }
    });
    document.getElementById('register-form').addEventListener('submit', async e => {
      e.preventDefault();
      try {
        const username = document.getElementById('reg-username').value.trim();
        await this.api('/auth/register', { method: 'POST', body: {
          username,
          nickname: document.getElementById('reg-nickname').value.trim() || username,
          password: document.getElementById('reg-password').value
        }});
        this.toast('注册成功，请登录', 'success');
        document.querySelector('.auth-tab[data-tab="login"]').click();
        document.getElementById('login-username').value = username;
        document.getElementById('login-password').value = '';
      } catch (err) { this.toast(err.message, 'error'); }
    });
    document.getElementById('family-create-form').addEventListener('submit', async e => {
      e.preventDefault();
      try {
        const family = await this.api('/family/create', { method: 'POST', body: {
          name: document.getElementById('family-name').value.trim()
        }});
        this.applyFamilySession(family);
        this.enterApp();
        this.toast('家庭创建成功，已为你配置默认账户和分类', 'success');
      } catch (err) { this.toast(err.message, 'error'); }
    });
    document.getElementById('family-join-form').addEventListener('submit', async e => {
      e.preventDefault();
      try {
        const family = await this.api('/family/join', { method: 'POST', body: {
          inviteCode: document.getElementById('invite-code').value.trim().toUpperCase()
        }});
        this.applyFamilySession(family);
        this.enterApp();
        this.toast('加入家庭成功', 'success');
      } catch (err) { this.toast(err.message, 'error'); }
    });
  },

  saveSession(data) {
    this.token = data.token;
    this.user = { userId: data.userId, username: data.username, nickname: data.nickname, familyId: data.familyId, role: data.role };
    localStorage.setItem('fl_token', this.token);
    localStorage.setItem('fl_user', JSON.stringify(this.user));
  },
  /** 创建/加入家庭接口直接带回新 JWT，刷新页面也不依赖内存密码 */
  applyFamilySession(family) {
    if (!family || !family.token) {
      throw new Error('家庭会话未刷新，请重新登录');
    }
    this.saveSession({
      token: family.token,
      userId: family.userId,
      username: family.username,
      nickname: family.nickname,
      familyId: family.id,
      role: family.role
    });
    this.family = { id: family.id, name: family.name, inviteCode: family.inviteCode, memberCount: family.memberCount };
    localStorage.setItem('fl_family', JSON.stringify(this.family));
  },

  /* ---------- 进入主应用 ---------- */
  async enterApp() {
    this.hide('auth-view'); this.hide('family-view'); this.show('app-view');
    document.getElementById('user-name').textContent = this.user.nickname || this.user.username;
    document.getElementById('user-avatar').textContent = (this.user.nickname || this.user.username).slice(0, 1);
    try {
      this.family = await this.api('/family/info');
      localStorage.setItem('fl_family', JSON.stringify(this.family));
      document.getElementById('family-name-display').textContent = this.family.name;
    } catch (e) {}
    await this.loadConfig();
    this.go('dashboard');
    this.loadUnreadCount();
  },

  async loadConfig() {
    try {
      this.accounts = await this.api('/ledger/accounts');
      this.categories = await this.api('/ledger/categories');
      const accOpts = '<option value="">全部账户</option>' + this.accounts.map(a =>
        `<option value="${a.id}">${this.esc(a.icon || '💳')} ${this.esc(a.name)}</option>`).join('');
      document.getElementById('filter-account').innerHTML = accOpts;
      document.getElementById('tx-account').innerHTML = this.accounts.map(a =>
        `<option value="${a.id}">${this.esc(a.icon || '💳')} ${this.esc(a.name)}</option>`).join('');
      document.getElementById('tx-to-account').innerHTML = this.accounts.map(a =>
        `<option value="${a.id}">${this.esc(a.icon || '💳')} ${this.esc(a.name)}</option>`).join('');
      const aiAcc = document.getElementById('ai-account');
      if (aiAcc) {
        aiAcc.innerHTML = this.accounts.map(a =>
          `<option value="${a.id}">${this.esc(a.icon || '💳')} ${this.esc(a.name)}</option>`).join('');
      }
      document.getElementById('filter-category').innerHTML = '<option value="">全部分类</option>' +
        this.categories.map(c => `<option value="${c.id}">${this.esc(c.name)}</option>`).join('');
    } catch (e) { this.toast(e.message, 'error'); }
  },

  /* ---------- 导航 ---------- */
  go(page) {
    this.currentPage = page;
    document.querySelectorAll('.tab-item[data-page]').forEach(b => b.classList.toggle('active', b.dataset.page === page));
    document.querySelectorAll('.page').forEach(p => p.classList.add('hidden'));
    this.show('page-' + page);
    window.scrollTo(0, 0);
    const titles = { dashboard: '概览', add: '记一笔', transactions: '账单明细', reports: '报表分析', budgets: '预算管理', recurring: '周期记账', notifications: '消息通知', settings: '设置' };
    document.title = (titles[page] || '家庭账本') + ' - 家庭账本';
    const loaders = {
      dashboard: () => this.loadDashboard(),
      add: () => this.initAddPage(),
      transactions: () => this.loadTransactions(),
      reports: () => this.loadReports(),
      budgets: () => this.loadBudgets(),
      recurring: () => this.loadRecurring(),
      notifications: () => this.loadNotifications(),
      settings: () => this.loadSettings()
    };
    if (loaders[page]) loaders[page]();
  },

  bindApp() {
    document.querySelectorAll('.tab-item[data-page]').forEach(b => b.addEventListener('click', () => this.go(b.dataset.page)));
    document.getElementById('logout-btn').addEventListener('click', () => this.logout());
    document.getElementById('prev-month').addEventListener('click', () => this.shiftMonth(-1));
    document.getElementById('next-month').addEventListener('click', () => this.shiftMonth(1));
    document.getElementById('user-chip').addEventListener('click', () => this.go('settings'));
    document.getElementById('modal-confirm').addEventListener('click', () => this._modalConfirm && this._modalConfirm());
  },

  shiftMonth(delta) {
    const [y, m] = this.month.split('-').map(Number);
    const d = new Date(y, m - 1 + delta, 1);
    this.month = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
    this.txPage = 1;
    this.updateMonthDisplay();
    this.go(this.currentPage);
  },
  updateMonthDisplay() {
    const [y, m] = this.month.split('-');
    document.getElementById('month-display').textContent = `${y} 年 ${Number(m)} 月`;
    const dt = document.getElementById('tx-date');
    if (dt && !dt.value) dt.value = this.today().startsWith(this.month) ? this.today() : this.month + '-01';
  },

  logout() {
    this.token = ''; this.user = null; this.family = null;
    localStorage.removeItem('fl_token'); localStorage.removeItem('fl_user'); localStorage.removeItem('fl_family');
    this.hide('app-view'); this.hide('family-view'); this.show('auth-view');
  },

  /* ---------- 弹窗 ---------- */
  openModal(title, bodyHtml, onConfirm) {
    document.getElementById('modal-title').textContent = title;
    document.getElementById('modal-body').innerHTML = bodyHtml;
    this._modalConfirm = onConfirm;
    this.show('modal');
  },
  closeModal() { this.hide('modal'); this._modalConfirm = null; },

  /* ==================== 智能记账（文字 / 小票） ==================== */
  openQuickEntry() {
    document.getElementById('ai-text').value = '';
    document.getElementById('ai-image-file').value = '';
    document.getElementById('ai-image-remark').value = '';
    document.getElementById('ai-image-preview').classList.add('hidden');
    document.getElementById('ai-image-preview').src = '';
    document.getElementById('ai-upload-hint').classList.remove('hidden');
    this._aiImageBase64 = '';
    this.switchAiMode('text');
    this.show('ai-step-input');
    this.hide('ai-step-confirm');
    document.getElementById('ai-parse-btn').classList.remove('hidden');
    document.getElementById('ai-image-parse-btn').classList.remove('hidden');
    document.getElementById('ai-confirm-btn').classList.add('hidden');
    document.getElementById('ai-loading').classList.add('hidden');
    document.getElementById('ai-image-loading').classList.add('hidden');
    const aiAcc = document.getElementById('ai-account');
    if (aiAcc && this.accounts.length) {
      aiAcc.innerHTML = this.accounts.map(a =>
        `<option value="${a.id}">${this.esc(a.icon || '💳')} ${this.esc(a.name)}</option>`).join('');
    }
    this.show('ai-modal');
  },
  closeAiModal() { this.hide('ai-modal'); },
  fillExample(text) { document.getElementById('ai-text').value = text; document.getElementById('ai-text').focus(); },

  switchAiMode(mode) {
    const isText = mode === 'text';
    document.getElementById('ai-mode-text').classList.toggle('active', isText);
    document.getElementById('ai-mode-image').classList.toggle('active', !isText);
    document.getElementById('ai-input-text').classList.toggle('hidden', !isText);
    document.getElementById('ai-input-image').classList.toggle('hidden', isText);
  },

  // 读取选择的小票图片，压缩后转 base64
  handleAiImage(input) {
    const file = input.files && input.files[0];
    if (!file) return;
    if (file.size > 8 * 1024 * 1024) { this.toast('图片过大，请选择 6MB 以内的图片', 'error'); input.value = ''; return; }
    const preview = document.getElementById('ai-image-preview');
    const hint = document.getElementById('ai-upload-hint');
    preview.src = URL.createObjectURL(file);
    preview.classList.remove('hidden');
    hint.classList.add('hidden');
    this._aiImageBase64 = '';
    const reader = new FileReader();
    reader.onload = () => {
      const result = String(reader.result || '');
      const comma = result.indexOf(',');
      let b64 = comma >= 0 ? result.substring(comma + 1) : result;
      // 简单压缩：若图片较大，用 canvas 缩小长边到 1280 再导出
      if (file.size > 300 * 1024) {
        const img = new Image();
        img.onload = () => {
          const max = 1280;
          const scale = Math.min(1, max / Math.max(img.width, img.height));
          const canvas = document.createElement('canvas');
          canvas.width = Math.round(img.width * scale);
          canvas.height = Math.round(img.height * scale);
          canvas.getContext('2d').drawImage(img, 0, 0, canvas.width, canvas.height);
          const data = canvas.toDataURL('image/jpeg', 0.7);
          const c = data.indexOf(',');
          this._aiImageBase64 = c >= 0 ? data.substring(c + 1) : data;
        };
        img.onerror = () => { this._aiImageBase64 = b64; };
        img.src = result;
      } else {
        this._aiImageBase64 = b64;
      }
    };
    reader.readAsDataURL(file);
  },

  async parseImage() {
    if (!this._aiImageBase64) { this.toast('请选择小票图片', 'error'); return; }
    document.getElementById('ai-image-parse-btn').classList.add('hidden');
    document.getElementById('ai-image-loading').classList.remove('hidden');
    try {
      const draft = await this.api('/ai/parse-image', {
        method: 'POST',
        body: { image: this._aiImageBase64, remark: document.getElementById('ai-image-remark').value.trim() }
      });
      this.showAiDraft(draft);
    } catch (e) {
      this.toast(e.message, 'error');
      document.getElementById('ai-image-parse-btn').classList.remove('hidden');
      document.getElementById('ai-image-loading').classList.add('hidden');
    }
  },
  async parseText() {
    const text = document.getElementById('ai-text').value.trim();
    if (!text) { this.toast('先写一句要记的账', 'error'); return; }
    document.getElementById('ai-parse-btn').classList.add('hidden');
    document.getElementById('ai-loading').classList.remove('hidden');
    try {
      const draft = await this.api('/ai/parse-text', { method: 'POST', body: { text } });
      this.showAiDraft(draft);
    } catch (e) {
      this.toast(e.message, 'error');
      document.getElementById('ai-parse-btn').classList.remove('hidden');
      document.getElementById('ai-loading').classList.add('hidden');
    }
  },
  showAiDraft(d) {
    this._aiDraft = d;
    this.hide('ai-step-input');
    this.show('ai-step-confirm');

    document.getElementById('ai-amount').value = d.amountCent ? (d.amountCent / 100).toFixed(2) : '';
    document.getElementById('ai-type').value = d.type || 'EXPENSE';
    document.getElementById('ai-date').value = d.occurredDate || this.today();
    document.getElementById('ai-remark').value = d.remark || '';

    const conf = document.getElementById('ai-confidence');
    conf.textContent = '置信度 ' + (d.confidence == null ? '—' : d.confidence + '%');
    conf.classList.toggle('low', d.confidence != null && d.confidence < 70);

    // 来源标识：大模型解析显示"小布助手生成"，本地规则显示"本地规则"
    const src = document.getElementById('ai-source');
    if (d.source === 'AI') {
      src.textContent = '✦ 小布助手生成';
      src.classList.remove('hidden', 'local');
    } else if (d.source === 'LOCAL') {
      src.textContent = '本地规则解析';
      src.classList.remove('hidden');
      src.classList.add('local');
    } else {
      src.classList.add('hidden');
    }

    const warnBox = document.getElementById('ai-warnings');
    warnBox.innerHTML = (d.warnings || []).map(w => `<div class="ai-warning-item">⚠ ${this.esc(w)}</div>`).join('');

    this.fillAiCategoryOptions(d.type || 'EXPENSE');
    const catSel = document.getElementById('ai-category');
    if (d.categoryId && [...catSel.options].some(o => o.value === String(d.categoryId))) catSel.value = d.categoryId;
    else if (catSel.options.length) catSel.selectedIndex = 0;

    const accSel = document.getElementById('ai-account');
    if (d.accountId && [...accSel.options].some(o => o.value === String(d.accountId))) accSel.value = d.accountId;
    else if (accSel.options.length) accSel.selectedIndex = 0;

    document.getElementById('ai-parse-btn').classList.add('hidden');
    document.getElementById('ai-image-parse-btn').classList.add('hidden');
    document.getElementById('ai-confirm-btn').classList.remove('hidden');
  },
  fillAiCategoryOptions(type) {
    const list = this.categories.filter(c => c.type === type);
    document.getElementById('ai-category').innerHTML = list.map(c =>
      `<option value="${c.id}">${this.esc(c.icon || '')} ${this.esc(c.name)}</option>`).join('');
  },
  async confirmAiDraft() {
    const amount = parseFloat(document.getElementById('ai-amount').value);
    if (!amount || amount <= 0) { this.toast('请输入有效金额', 'error'); return; }
    // ID 保持字符串传递：雪花 ID 是 19 位，Number() 会精度丢失导致后端查不到
    const categoryId = document.getElementById('ai-category').value;
    const accountId = document.getElementById('ai-account').value;
    if (!categoryId) { this.toast('请选择分类', 'error'); return; }
    if (!accountId) { this.toast('请选择账户', 'error'); return; }
    try {
      await this.api('/transactions', { method: 'POST', body: {
        amountCent: Math.round(amount * 100),
        accountId, categoryId,
        type: document.getElementById('ai-type').value,
        occurredDate: document.getElementById('ai-date').value || this.today(),
        remark: document.getElementById('ai-remark').value.trim()
      }});
      this.closeAiModal();
      this.toast('记账成功', 'success');
      await this.loadConfig();
      this.go('dashboard');
    } catch (e) { this.toast(e.message, 'error'); }
  },

  /* ==================== 概览 ==================== */
  async loadDashboard() {
    this.updateMonthDisplay();
    try {
      const [overview, budgets, txPage] = await Promise.all([
        this.api('/reports/overview?month=' + this.month),
        this.api('/budgets?month=' + this.month),
        this.api('/transactions?month=' + this.month + '&page=1&size=5')
      ]);
      document.getElementById('stat-expense').textContent = this.fmtCent(overview.totalExpenseCent);
      document.getElementById('stat-income').textContent = this.fmtCent(overview.totalIncomeCent);
      document.getElementById('stat-balance').textContent = this.fmtCent(overview.balanceCent);
      document.getElementById('stat-count').textContent = overview.transactionCount;
      const bal = overview.balanceCent;
      document.getElementById('stat-balance-foot').textContent = bal >= 0 ? '收支健康' : '本月超支';
      document.getElementById('stat-expense-foot').textContent = (overview.expenseCount || 0) + ' 笔支出';
      document.getElementById('stat-income-foot').textContent = overview.categoryStats.length + ' 个分类';
      this.renderDonut('dash-category-chart', overview.categoryStats, overview.totalExpenseCent);
      this.renderBudgetMini(budgets);
      this.renderTxList('dash-recent', txPage.records, false);
    } catch (e) { this.toast(e.message, 'error'); }
  },

  renderDonut(containerId, stats, total) {
    const el = document.getElementById(containerId);
    if (!stats || !stats.length || !total) {
      el.innerHTML = '<div class="empty" style="width:100%">本月暂无支出数据</div>';
      return;
    }
    let acc = 0;
    const segs = stats.map((s, i) => {
      const pct = s.amountCent / total;
      const start = acc; acc += pct;
      const color = this.chartColors[i % this.chartColors.length];
      return { color, pct, start };
    });
    const stops = segs.map(s => `${s.color} ${(s.start*100).toFixed(2)}% ${((s.start+s.pct)*100).toFixed(2)}%`).join(',');
    const legend = stats.map((s, i) => `
      <div class="legend-item">
        <span class="legend-dot" style="background:${this.chartColors[i % this.chartColors.length]}"></span>
        <span class="legend-name">${this.esc(s.categoryName || '未分类')}</span>
        <span class="legend-val">${s.percent}%</span>
      </div>`).join('');
    el.innerHTML = `<div class="donut-wrap">
      <div class="donut" style="background:conic-gradient(${stops})">
        <div class="donut-center"><b>${this.fmtCent(total)}</b><span>总支出</span></div>
      </div>
      <div class="donut-legend">${legend}</div>
    </div>`;
  },

  renderBudgetMini(budgets) {
    const el = document.getElementById('dash-budget-list');
    if (!budgets || !budgets.length) {
      el.innerHTML = '<div class="empty">尚未设置预算，<a href="javascript:App.go(\'budgets\')" style="color:var(--primary)">去设置</a></div>';
      return;
    }
    el.innerHTML = budgets.slice(0, 5).map(b => this.budgetItemHtml(b)).join('');
  },

  budgetItemHtml(b) {
    const pct = Math.min(b.percent, 100);
    const statusClass = (b.status || '').toLowerCase();
    const statusText = b.status === 'EXCEEDED' ? '已超支' : b.status === 'WARNING' ? '接近上限' : '正常';
    return `<div class="budget-item">
      <div class="budget-head">
        <span class="budget-name">${b.categoryName ? this.esc(b.categoryName) : '月度总预算'}</span>
        <span class="budget-amount"><b>${this.fmtCent(b.spentCent)}</b> / ${this.fmtCent(b.limitCent)}</span>
      </div>
      <div class="budget-track"><div class="budget-fill ${statusClass}" style="width:${pct}%"></div></div>
      <div class="budget-foot"><span>已用 ${b.percent}%</span><span class="budget-status ${statusClass}">${statusText}</span></div>
    </div>`;
  },

  renderTxList(containerId, records, showDelete) {
    const el = document.getElementById(containerId);
    if (!records || !records.length) {
      el.innerHTML = '<div class="empty">暂无账单记录</div>';
      return;
    }
    const typeMeta = { EXPENSE: { sign: '-', cls: 'expense' }, INCOME: { sign: '+', cls: 'income' }, TRANSFER: { sign: '⇄', cls: 'transfer' } };
    el.innerHTML = records.map(r => {
      const m = typeMeta[r.type] || typeMeta.EXPENSE;
      const icon = this.categories.find(c => String(c.id) === String(r.categoryId));
      return `<div class="tx-item">
        <div class="tx-icon">${this.esc(icon ? icon.icon : (r.type === 'INCOME' ? '💰' : r.type === 'TRANSFER' ? '🔄' : '📦'))}</div>
        <div class="tx-info">
          <div class="tx-name">${this.esc(r.categoryName || (r.type === 'TRANSFER' ? '转账' : '未分类'))}</div>
          <div class="tx-meta">${this.esc(r.type === 'TRANSFER' ? ((r.accountName || '?') + ' → ' + (r.toAccountName || '?')) : (r.accountName || ''))} · ${r.occurredDate}${r.remark ? ' · ' + this.esc(r.remark) : ''}${r.memberName ? ' · ' + this.esc(r.memberName) : ''}</div>
        </div>
        <div class="tx-amount ${m.cls}">${m.sign}${this.fmtCent(r.amountCent)}</div>
        ${showDelete ? `<button class="tx-del" onclick="App.deleteTx(${r.id})" title="删除">🗑</button>` : ''}
      </div>`;
    }).join('');
  },

  /* ==================== 记一笔 ==================== */
  initAddPage() {
    this.updateMonthDisplay();
    if (!document.getElementById('tx-date').value) document.getElementById('tx-date').value = this.today();
    document.getElementById('tx-amount').value = '';
    document.getElementById('tx-remark').value = '';
    this.setAddType(this.addType);
  },
  setAddType(type) {
    this.addType = type;
    document.querySelectorAll('.type-btn').forEach(b => b.classList.toggle('active', b.dataset.type === type));
    document.getElementById('transfer-to-wrap').classList.toggle('hidden', type !== 'TRANSFER');
    const catWrap = document.getElementById('category-wrap');
    if (catWrap) catWrap.classList.toggle('hidden', type === 'TRANSFER');
    const list = this.categories.filter(c => c.type === (type === 'INCOME' ? 'INCOME' : 'EXPENSE'));
    this.selectedCategory = list.length ? list[0].id : null;
    document.getElementById('category-picker').innerHTML = list.map(c =>
      `<div class="cat-option ${String(c.id) === String(this.selectedCategory) ? 'selected' : ''}" data-id="${c.id}" onclick="App.selectCategory('${c.id}')">
        <span class="emoji">${this.esc(c.icon || '📦')}</span><span>${this.esc(c.name)}</span>
      </div>`).join('');
  },
  selectCategory(id) {
    this.selectedCategory = id;
    document.querySelectorAll('.cat-option').forEach(el => el.classList.toggle('selected', el.dataset.id === String(id)));
  },
  async submitTx() {
    const amount = parseFloat(document.getElementById('tx-amount').value);
    if (!amount || amount <= 0) { this.toast('请输入有效金额', 'error'); return; }
    if (this.addType !== 'TRANSFER' && !this.selectedCategory) { this.toast('请选择分类', 'error'); return; }
    const accountId = document.getElementById('tx-account').value;
    if (!accountId) { this.toast('请选择账户', 'error'); return; }
    // ID 保持字符串：19 位雪花 ID 经 Number() 会精度丢失
    const body = {
      amountCent: Math.round(amount * 100),
      accountId: accountId,
      type: this.addType,
      occurredDate: document.getElementById('tx-date').value || this.today(),
      remark: document.getElementById('tx-remark').value.trim()
    };
    if (this.addType === 'TRANSFER') {
      body.toAccountId = document.getElementById('tx-to-account').value;
      if (!body.toAccountId || body.toAccountId === body.accountId) { this.toast('请选择不同的转入账户', 'error'); return; }
    } else {
      body.categoryId = this.selectedCategory;
    }
    try {
      await this.api('/transactions', { method: 'POST', body });
      this.toast('记账成功', 'success');
      await this.loadConfig();
      this.initAddPage();
    } catch (e) { this.toast(e.message, 'error'); }
  },
  async deleteTx(id) {
    if (!confirm('确定删除这笔账单吗？账户余额会自动回滚。')) return;
    try {
      await this.api('/transactions/' + id, { method: 'DELETE' });
      this.toast('账单已删除', 'success');
      await this.loadConfig();
      this.loadTransactions();
    } catch (e) { this.toast(e.message, 'error'); }
  },

  /* ==================== 账单明细 ==================== */
  async loadTransactions() {
    this.updateMonthDisplay();
    const q = new URLSearchParams({ month: this.month, page: this.txPage, size: 15 });
    if (this.filters.type) q.set('type', this.filters.type);
    if (this.filters.accountId) q.set('accountId', this.filters.accountId);
    if (this.filters.categoryId) q.set('categoryId', this.filters.categoryId);
    if (this.filters.keyword) q.set('keyword', this.filters.keyword);
    try {
      const page = await this.api('/transactions?' + q.toString());
      this.txTotal = page.total;
      const list = page.records || [];
      const expense = list.filter(r => r.type === 'EXPENSE').reduce((s, r) => s + r.amountCent, 0);
      const income = list.filter(r => r.type === 'INCOME').reduce((s, r) => s + r.amountCent, 0);
      document.getElementById('tx-summary').innerHTML = `共 <b>${page.total}</b> 笔 · 本页支出 <b style="color:var(--expense)">${this.fmtCent(expense)}</b> · 收入 <b style="color:var(--income)">${this.fmtCent(income)}</b>`;
      this.renderTxList('tx-list', list, true);
      const pages = page.pages || 1;
      document.getElementById('tx-pager').innerHTML = `
        <button onclick="App.turnPage(-1)" ${this.txPage <= 1 ? 'disabled' : ''}>上一页</button>
        <span>第 ${this.txPage} / ${pages} 页</span>
        <button onclick="App.turnPage(1)" ${this.txPage >= pages ? 'disabled' : ''}>下一页</button>`;
    } catch (e) { this.toast(e.message, 'error'); }
  },
  turnPage(delta) { this.txPage = Math.max(1, this.txPage + delta); this.loadTransactions(); },

  /* ==================== 报表 ==================== */
  exportCsv() {
    const url = '/api/reports/export?month=' + encodeURIComponent(this.month) + '&token=' + encodeURIComponent(this.token);
    window.open(url, '_blank');
    this.toast('已开始下载 ' + this.month + ' 流水', 'success');
  },
  async loadReports() {
    try {
      const [trend, overview] = await Promise.all([
        this.api('/reports/trend?months=6'),
        this.api('/reports/overview?month=' + this.month)
      ]);
      this.renderTrend(trend);
      this.renderDonut('report-category-chart', overview.categoryStats, overview.totalExpenseCent);
      const members = overview.memberStats || [];
      const max = Math.max(1, ...members.map(m => m.expenseCent));
      document.getElementById('member-rank').innerHTML = members.length ? members.map((m, i) => `
        <div class="rank-item">
          <div class="rank-no ${i === 0 ? 'top' : ''}">${i + 1}</div>
          <div class="rank-name">${this.esc(m.memberName || '成员')} <span style="color:var(--text-sub);font-size:12px;font-weight:400">(${(m.expenseCount || 0) + (m.incomeCount || 0)} 笔)</span></div>
          <div class="rank-bar"><div class="rank-fill" style="width:${(m.expenseCent / max * 100).toFixed(1)}%"></div></div>
          <div class="rank-val">${this.fmtCent(m.expenseCent)}</div>
        </div>`).join('') : '<div class="empty">本月暂无记账数据</div>';
    } catch (e) { this.toast(e.message, 'error'); }
  },
  renderTrend(trend) {
    const el = document.getElementById('trend-chart');
    if (!trend || !trend.length) { el.innerHTML = '<div class="empty" style="width:100%">暂无趋势数据</div>'; return; }
    const max = Math.max(1, ...trend.map(t => Math.max(t.expenseCent, t.incomeCent)));
    el.innerHTML = `<div class="bar-chart" style="width:100%">` + trend.map(t => {
      const ep = (t.expenseCent / max * 100).toFixed(1);
      const ip = (t.incomeCent / max * 100).toFixed(1);
      return `<div class="bar-group">
        <div class="bar-labels"><span>${t.month}</span><span>支 ${this.fmtCent(t.expenseCent)} · 收 ${this.fmtCent(t.incomeCent)}</span></div>
        <div class="bar-track">
          <div class="bar-expense" style="width:${ep/2}%"></div>
          <div class="bar-income" style="width:${ip/2}%"></div>
        </div>
      </div>`;
    }).join('') + `</div><div style="display:flex;gap:16px;margin-top:12px;font-size:12px;color:var(--text-sub)">
      <span><span style="display:inline-block;width:10px;height:10px;background:var(--expense);border-radius:2px"></span> 支出</span>
      <span><span style="display:inline-block;width:10px;height:10px;background:var(--income);border-radius:2px"></span> 收入</span>
    </div>`;
  },

  /* ==================== 预算 ==================== */
  async loadBudgets() {
    try {
      const budgets = await this.api('/budgets?month=' + this.month);
      document.getElementById('budget-list').innerHTML = budgets.length ? budgets.map(b => this.budgetItemHtml(b)).join('') :
        '<div class="panel"><div class="empty">本月尚未设置预算，点击右上角「设置预算」开始</div></div>';
    } catch (e) { this.toast(e.message, 'error'); }
  },
  isManager() {
    return this.user && (this.user.role === 'OWNER' || this.user.role === 'ADMIN');
  },
  openBudgetModal() {
    if (!this.isManager()) { this.toast('仅户主或管理员可设置预算', 'error'); return; }
    const catOpts = '<option value="">月度总预算</option>' + this.categories.filter(c => c.type === 'EXPENSE').map(c =>
      `<option value="${c.id}">${this.esc(c.icon || '')} ${this.esc(c.name)}</option>`).join('');
    this.openModal('设置预算', `
      <label>预算范围</label><select id="bm-category">${catOpts}</select>
      <label>金额（元）</label><input type="number" id="bm-amount" step="0.01" min="0.01" placeholder="例如 3000">
      <label>提醒阈值（%）</label><input type="number" id="bm-alert" value="80" min="1" max="100">
      <p style="font-size:12px;color:var(--text-sub);margin-top:8px">月份：${this.month}</p>
    `, async () => {
      const amount = parseFloat(document.getElementById('bm-amount').value);
      if (!amount || amount <= 0) { this.toast('请输入有效金额', 'error'); return; }
      const catVal = document.getElementById('bm-category').value;
      try {
        await this.api('/budgets', { method: 'POST', body: {
          categoryId: catVal || null,
          month: this.month,
          limitCent: Math.round(amount * 100),
          alertPercent: Number(document.getElementById('bm-alert').value) || 80
        }});
        this.closeModal(); this.toast('预算设置成功', 'success'); this.loadBudgets();
      } catch (e) { this.toast(e.message, 'error'); }
    });
  },

  openNicknameModal() {
    this.openModal('修改我的昵称', `
      <label>新昵称</label><input type="text" id="nm-name" value="${this.esc(this.user.nickname || '')}" placeholder="输入新昵称">
    `, async () => {
      const nickname = document.getElementById('nm-name').value.trim();
      if (!nickname) { this.toast('请输入昵称', 'error'); return; }
      try {
        await this.api('/family/my-nickname', { method: 'PUT', body: { nickname } });
        this.user.nickname = nickname;
        localStorage.setItem('fl_user', JSON.stringify(this.user));
        this.closeModal(); this.toast('昵称已更新', 'success');
        document.getElementById('user-name').textContent = nickname;
        this.loadSettings();
      } catch (e) { this.toast(e.message, 'error'); }
    });
  },
  async resetInviteCode() {
    if (!confirm('重置后旧邀请码立即失效，需重新分享新邀请码给家人。确定重置？')) return;
    try {
      const code = await this.api('/family/reset-invite', { method: 'POST' });
      this.toast('新邀请码：' + code, 'success');
      this.loadSettings();
    } catch (e) { this.toast(e.message, 'error'); }
  },
  async dissolveFamily() {
    if (!confirm('⚠️ 解散后所有成员将失去该家庭访问权限，账本数据保留但无法访问。此操作不可撤销，确定解散？')) return;
    try {
      await this.api('/family/dissolve', { method: 'POST' });
      this.toast('家庭已解散', 'success');
      this.logout();
    } catch (e) { this.toast(e.message, 'error'); }
  },

  /* ==================== 消息通知 ==================== */
  async loadUnreadCount() {
    try {
      const r = await this.api('/notifications/unread-count');
      const badge = document.getElementById('notify-badge');
      const n = r.count || 0;
      badge.textContent = n > 99 ? '99+' : n;
      badge.classList.toggle('hidden', n === 0);
    } catch (e) {}
  },
  async loadNotifications() {
    try {
      const list = await this.api('/notifications');
      const el = document.getElementById('notification-list');
      if (!list || !list.length) {
        el.innerHTML = '<div class="empty">暂无消息通知</div>';
        return;
      }
      const icons = { BUDGET: '🎯', AA: '🤝', MEMBER: '👥' };
      el.innerHTML = list.map(n => `
        <div class="notification-item ${n.read ? '' : 'unread'}" onclick="App.readNotification('${n.id}', '${n.linkPage || ''}')">
          <div class="notify-icon">${icons[n.type] || '📢'}</div>
          <div class="notify-main">
            <div class="notify-title">${this.esc(n.title)}${n.read ? '' : ' <span class="dot"></span>'}</div>
            <div class="notify-content">${this.esc(n.content || '')}</div>
            <div class="notify-time">${this.esc((n.createdAt || '').replace('T', ' ').slice(0, 16))}</div>
          </div>
        </div>`).join('');
      this.loadUnreadCount();
    } catch (e) { this.toast(e.message, 'error'); }
  },
  async readNotification(id, linkPage) {
    try {
      await this.api('/notifications/' + id + '/read', { method: 'POST' });
      if (linkPage && ['budgets', 'aa'].includes(linkPage)) this.go(linkPage);
      else this.loadNotifications();
    } catch (e) { this.toast(e.message, 'error'); }
  },
  async readAllNotifications() {
    try {
      await this.api('/notifications/read-all', { method: 'POST' });
      this.toast('已全部标记为已读', 'success');
      this.loadNotifications();
    } catch (e) { this.toast(e.message, 'error'); }
  },

  /* ==================== 周期记账 ==================== */
  async loadRecurring() {
    try {
      const rules = await this.api('/recurring');
      const el = document.getElementById('recurring-list');
      if (!rules || !rules.length) {
        el.innerHTML = '<div class="empty">暂无周期规则，点右上角添加</div>';
        return;
      }
      el.innerHTML = rules.map(r => `
        <div class="recurring-item">
          <div class="rec-main">
            <div class="rec-head">
              <b>${this.esc(r.name)}</b>
              <span class="${r.type === 'INCOME' ? 'c-income' : 'c-expense'}" style="font-weight:600">
                ${r.type === 'INCOME' ? '+' : '-'}${this.fmtCent(r.amountCent)}
              </span>
            </div>
            <div class="rec-meta">每月 ${r.dayOfMonth} 号 · ${this.esc(r.accountName || '账户')}${r.categoryName ? ' · ' + this.esc(r.categoryName) : ''}</div>
            <div class="rec-meta">${r.enabled ? '启用中' : '已暂停'} · 上次生成：${this.esc(r.lastRunMonth || '尚未生成')}</div>
          </div>
          <div class="rec-ops">
            <button class="link" onclick="App.toggleRecurring('${r.id}')">${r.enabled ? '暂停' : '启用'}</button>
            <button class="link" onclick="App.openRecurringModal('${r.id}')">编辑</button>
            <button class="link" style="color:var(--expense)" onclick="App.deleteRecurring('${r.id}')">删除</button>
          </div>
        </div>`).join('');
      this._recurringRules = rules;
    } catch (e) { this.toast(e.message, 'error'); }
  },
  openRecurringModal(id) {
    const rule = id ? (this._recurringRules || []).find(r => r.id === id) : null;
    const accOpts = this.accounts.map(a => `<option value="${a.id}" ${rule && rule.accountId === a.id ? 'selected' : ''}>${this.esc(a.name)}</option>`).join('');
    const catOpts = ['<option value="">无分类</option>', ...this.categories
      .filter(c => c.type === (rule ? rule.type : 'EXPENSE'))
      .map(c => `<option value="${c.id}" ${rule && rule.categoryId === c.id ? 'selected' : ''}>${this.esc(c.name)}</option>`)].join('');
    this.openModal(rule ? '编辑周期规则' : '添加周期规则', `
      <label>规则名称</label><input type="text" id="rr-name" value="${rule ? this.esc(rule.name) : ''}" placeholder="例如：房租">
      <label>金额（元）</label><input type="number" id="rr-amount" step="0.01" value="${rule ? (rule.amountCent / 100).toFixed(2) : ''}">
      <label>类型</label><select id="rr-type"><option value="EXPENSE" ${!rule || rule.type === 'EXPENSE' ? 'selected' : ''}>支出</option><option value="INCOME" ${rule && rule.type === 'INCOME' ? 'selected' : ''}>收入</option></select>
      <label>账户</label><select id="rr-account">${accOpts}</select>
      <label>分类</label><select id="rr-category">${catOpts}</select>
      <label>每月几号（1-28）</label><input type="number" id="rr-day" min="1" max="28" value="${rule ? rule.dayOfMonth : 1}">
      <label>备注</label><input type="text" id="rr-remark" value="${rule ? this.esc(rule.remark || '') : ''}" placeholder="选填">
    `, async () => {
      const name = document.getElementById('rr-name').value.trim();
      const amount = parseFloat(document.getElementById('rr-amount').value);
      if (!name || !amount || amount <= 0) { this.toast('请填写名称和有效金额', 'error'); return; }
      const payload = {
        name, amountCent: Math.round(amount * 100),
        type: document.getElementById('rr-type').value,
        accountId: document.getElementById('rr-account').value,
        categoryId: document.getElementById('rr-category').value || null,
        dayOfMonth: Math.max(1, Math.min(28, parseInt(document.getElementById('rr-day').value) || 1)),
        remark: document.getElementById('rr-remark').value.trim(),
        enabled: 1
      };
      try {
        if (rule) await this.api('/recurring/' + rule.id, { method: 'PUT', body: payload });
        else await this.api('/recurring', { method: 'POST', body: payload });
        this.closeModal(); this.toast(rule ? '规则已更新' : '规则已添加', 'success');
        this.loadRecurring();
      } catch (e) { this.toast(e.message, 'error'); }
    });
  },
  async toggleRecurring(id) {
    try { await this.api('/recurring/' + id + '/toggle', { method: 'POST' }); this.loadRecurring(); }
    catch (e) { this.toast(e.message, 'error'); }
  },
  async deleteRecurring(id) {
    if (!confirm('确定删除这条周期规则吗？已生成的账单不受影响。')) return;
    try { await this.api('/recurring/' + id, { method: 'DELETE' }); this.toast('已删除', 'success'); this.loadRecurring(); }
    catch (e) { this.toast(e.message, 'error'); }
  },
  async generateRecurring() {
    if (!confirm('立即为所有启用的规则生成本月账单？')) return;
    try {
      const r = await this.api('/recurring/generate', { method: 'POST' });
      this.toast('已生成 ' + (r.generated || 0) + ' 笔账单', 'success');
      this.loadRecurring();
    } catch (e) { this.toast(e.message, 'error'); }
  },

  /* ==================== 数据备份与恢复 ==================== */
  exportBackup() {
    const url = '/api/backup/export?token=' + encodeURIComponent(this.token);
    window.open(url, '_blank');
    this.toast('备份文件已开始下载', 'success');
  },
  async importBackup(event) {
    const file = event.target.files && event.target.files[0];
    event.target.value = '';
    if (!file) return;
    let data;
    try {
      const text = await file.text();
      data = JSON.parse(text.replace(/^\uFEFF/, ''));
    } catch (e) {
      this.toast('备份文件解析失败，请选择正确的 JSON 文件', 'error');
      return;
    }
    if (!data || !Array.isArray(data.accounts) || !Array.isArray(data.transactions)) {
      this.toast('这不是有效的账本备份文件', 'error');
      return;
    }
    if (!confirm('将把备份里的数据合并到当前家庭（不覆盖现有数据）。\n重复导入不会产生重复账单。确定继续吗？')) return;
    try {
      const result = await this.api('/backup/import', { method: 'POST', body: data });
      const msg = `恢复完成：账户 ${result.accounts || 0} · 分类 ${result.categories || 0} · 账单 ${result.transactions || 0} · 预算 ${result.budgets || 0}`;
      this.toast(msg, 'success');
      await this.loadConfig();
      await this.loadSettings();
    } catch (e) { this.toast(e.message, 'error'); }
  },

  /* ==================== 设置 ==================== */
  async loadSettings() {
    try {
      const [info, members] = await Promise.all([
        this.api('/family/info'),
        this.api('/family/members')
      ]);
      const inviteRow = info.inviteCode
        ? `<div class="info-row"><span class="info-label">邀请码</span><span class="invite-code" onclick="App.copyInvite('${this.esc(info.inviteCode)}')" title="点击复制">${this.esc(info.inviteCode)}</span></div>`
        : `<div class="info-row"><span class="info-label">邀请码</span><span class="info-value">仅户主/管理员可见</span></div>`;
      this.familyName = info.name;
      const isOwner = this.user && this.user.role === 'OWNER';
      const nameRow = isOwner
        ? `<div class="info-row"><span class="info-label">家庭名称</span><span class="info-value">${this.esc(info.name)} <span class="inline-action" onclick="App.openFamilyNameModal()">改名</span></span></div>`
        : `<div class="info-row"><span class="info-label">家庭名称</span><span class="info-value">${this.esc(info.name)}</span></div>`;
      document.getElementById('family-info').innerHTML = `
        ${nameRow}
        <div class="info-row"><span class="info-label">家庭成员</span><span class="info-value">${info.memberCount} 人</span></div>
        ${inviteRow}
        <div class="info-row"><span class="info-label">我的角色</span><span class="info-value">${{OWNER:'户主',ADMIN:'管理员',MEMBER:'成员'}[this.user.role] || '成员'}</span></div>
        <div class="info-row"><span class="info-label">我的昵称</span><span class="info-value">${this.esc(this.user.nickname || '')} <span class="inline-action" onclick="App.openNicknameModal()">修改</span></span></div>
        ${isOwner ? `<div class="info-row"><span class="info-label">邀请码管理</span><span class="info-value"><span class="inline-action" onclick="App.resetInviteCode()">重置邀请码</span> · <span class="inline-action" style="color:var(--expense)" onclick="App.dissolveFamily()">解散家庭</span></span></div>` : ''}`;
      document.getElementById('member-list').innerHTML = members.map(m => `
        <div class="member-item">
          <div class="member-avatar">${this.esc((m.nickname || '成').slice(0,1))}</div>
          <div class="member-name">${this.esc(m.nickname || '家庭成员')}${m.userId === this.user.userId ? '（我）' : ''}</div>
          <span class="role-tag ${m.role === 'OWNER' ? 'owner' : ''}">${this.esc(m.roleName)}</span>
        </div>`).join('');
      this.renderAccounts();
      this.renderCategorySettings();
    } catch (e) { this.toast(e.message, 'error'); }
  },
  renderAccounts() {
    document.getElementById('account-list').innerHTML = this.accounts.map(a => `
      <div class="account-item">
        <div class="account-icon">${this.esc(a.icon || '💳')}</div>
        <div class="account-name">${this.esc(a.name)}</div>
        <div class="account-balance">${this.fmtCent(a.balanceCent)}</div>
      </div>`).join('');
  },
  renderCategorySettings() {
    const expense = this.categories.filter(c => c.type === 'EXPENSE').map(c => `<span class="chip">${this.esc(c.icon||'')} ${this.esc(c.name)}</span>`).join('');
    const income = this.categories.filter(c => c.type === 'INCOME').map(c => `<span class="chip income">${this.esc(c.icon||'')} ${this.esc(c.name)}</span>`).join('');
    document.getElementById('category-list').innerHTML = `
      <div style="font-size:12px;color:var(--text-sub);margin-bottom:6px">支出分类</div>
      <div class="category-chips">${expense}</div>
      <div style="font-size:12px;color:var(--text-sub);margin:12px 0 6px">收入分类</div>
      <div class="category-chips">${income}</div>`;
  },
  openFamilyNameModal() {
    const input = document.getElementById('family-name-input');
    input.value = this.familyName || '';
    this.show('family-name-modal');
    input.focus();
  },
  closeFamilyNameModal() { this.hide('family-name-modal'); },
  async saveFamilyName() {
    const name = document.getElementById('family-name-input').value.trim();
    if (!name) { this.toast('请输入家庭名称', 'error'); return; }
    try {
      await this.api('/family/name', { method: 'PUT', body: { name } });
      this.closeFamilyNameModal();
      this.toast('家庭名称已更新', 'success');
      await this.loadSettings();
    } catch (e) { this.toast(e.message, 'error'); }
  },
  copyInvite(code) {
    if (navigator.clipboard) navigator.clipboard.writeText(code).then(() => this.toast('邀请码已复制：' + code, 'success'));
    else this.toast('邀请码：' + code);
  },
  openAccountModal() {
    this.openModal('添加账户', `
      <label>账户名称</label><input type="text" id="am-name" placeholder="例如：招商银行卡">
      <label>账户类型</label><select id="am-type">
        <option value="CASH">现金</option><option value="DEBIT">银行卡</option><option value="CREDIT">信用卡</option>
        <option value="WECHAT">微信</option><option value="ALIPAY">支付宝</option>
      </select>
      <label>图标（emoji）</label><input type="text" id="am-icon" value="💳" maxlength="4">
      <label>初始余额（元）</label><input type="number" id="am-balance" value="0" step="0.01">
    `, async () => {
      const name = document.getElementById('am-name').value.trim();
      if (!name) { this.toast('请输入账户名称', 'error'); return; }
      try {
        await this.api('/ledger/accounts', { method: 'POST', body: {
          name, type: document.getElementById('am-type').value,
          icon: document.getElementById('am-icon').value.trim() || '💳',
          initialBalanceCent: Math.round((parseFloat(document.getElementById('am-balance').value) || 0) * 100)
        }});
        this.closeModal(); this.toast('账户添加成功', 'success');
        await this.loadConfig(); this.renderAccounts();
      } catch (e) { this.toast(e.message, 'error'); }
    });
  },
  openCategoryModal() {
    this.openModal('添加分类', `
      <label>分类名称</label><input type="text" id="cm-name" placeholder="例如：宠物">
      <label>类型</label><select id="cm-type"><option value="EXPENSE">支出</option><option value="INCOME">收入</option></select>
      <label>图标（emoji）</label><input type="text" id="cm-icon" value="📦" maxlength="4">
    `, async () => {
      const name = document.getElementById('cm-name').value.trim();
      if (!name) { this.toast('请输入分类名称', 'error'); return; }
      try {
        await this.api('/ledger/categories', { method: 'POST', body: {
          name, type: document.getElementById('cm-type').value,
          icon: document.getElementById('cm-icon').value.trim() || '📦', sort: 99
        }});
        this.closeModal(); this.toast('分类添加成功', 'success');
        await this.loadConfig(); this.renderCategorySettings();
      } catch (e) { this.toast(e.message, 'error'); }
    });
  }
};

/* ---------- 全局事件（在 init 之后绑定，避免重复） ---------- */
document.addEventListener('DOMContentLoaded', () => {
  document.querySelectorAll('.type-btn').forEach(b => b.addEventListener('click', () => App.setAddType(b.dataset.type)));
  document.getElementById('tx-submit').addEventListener('click', () => App.submitTx());
  document.getElementById('ai-parse-btn').addEventListener('click', () => App.parseText());
  document.getElementById('ai-image-parse-btn').addEventListener('click', () => App.parseImage());
  document.getElementById('ai-image-file').addEventListener('change', e => App.handleAiImage(e.target));
  document.getElementById('ai-type').addEventListener('change', e => App.fillAiCategoryOptions(e.target.value));
  document.getElementById('filter-apply').addEventListener('click', () => {
    App.filters.type = document.getElementById('filter-type').value;
    App.filters.accountId = document.getElementById('filter-account').value;
    App.filters.categoryId = document.getElementById('filter-category').value;
    App.filters.keyword = document.getElementById('filter-keyword').value.trim();
    App.txPage = 1; App.loadTransactions();
  });
  document.getElementById('filter-keyword').addEventListener('keydown', e => {
    if (e.key === 'Enter') document.getElementById('filter-apply').click();
  });
  document.getElementById('filter-reset').addEventListener('click', () => {
    document.getElementById('filter-type').value = '';
    document.getElementById('filter-account').value = '';
    document.getElementById('filter-category').value = '';
    document.getElementById('filter-keyword').value = '';
    App.filters = { type: '', accountId: '', categoryId: '', keyword: '' };
    App.txPage = 1; App.loadTransactions();
  });
});

document.addEventListener('DOMContentLoaded', () => App.init());
