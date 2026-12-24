const MOCK_MODE = false;
const BRIDGE_URL = 'http://127.0.0.1:3000';

/* ============================================================
   State
   ============================================================ */

const HISTORY_STORAGE_KEY = 'clim_chat_history_v1';

const state = {
  currentModel: 'gemini-2.5-pro',
  models: ['gemini-2.5-pro', 'gemini-2.5-flash', 'gemini-2.0-flash'],
  cwd: '/sdcard',
  browsingPath: '/sdcard',
  messagesSent: 0,
  bridgeOnline: true,
  autoApprove: false,
  isSending: false,
  displayName: localStorage.getItem('clim_display_name') || '',
  logs: [],
  chats: [],
  activeChatId: null,
  pinnedOnly: false,
  searchQuery: '',
  openHistoryMenuId: null
};

/* Realistic mock filesystem for browser preview */
const MOCK_FS = {
  '/sdcard': [
    { name: 'Projects', isDir: true, path: '/sdcard/Projects' },
    { name: 'Download', isDir: true, path: '/sdcard/Download' },
    { name: 'Documents', isDir: true, path: '/sdcard/Documents' },
    { name: 'notes.md', isDir: false, path: '/sdcard/notes.md' }
  ],
  '/sdcard/Projects': [
    { name: 'Gemini-CLIM', isDir: true, path: '/sdcard/Projects/Gemini-CLIM' },
    { name: 'weather-app', isDir: true, path: '/sdcard/Projects/weather-app' },
    { name: 'README.md', isDir: false, path: '/sdcard/Projects/README.md' }
  ],
  '/sdcard/Projects/Gemini-CLIM': [
    { name: 'app', isDir: true, path: '/sdcard/Projects/Gemini-CLIM/app' },
    { name: 'bridge.js', isDir: false, path: '/sdcard/Projects/Gemini-CLIM/bridge.js' },
    { name: 'README.md', isDir: false, path: '/sdcard/Projects/Gemini-CLIM/README.md' }
  ],
  '/sdcard/Projects/Gemini-CLIM/app': [
    { name: 'index.html', isDir: false, path: '/sdcard/Projects/Gemini-CLIM/app/index.html' },
    { name: 'style.css', isDir: false, path: '/sdcard/Projects/Gemini-CLIM/app/style.css' },
    { name: 'app.js', isDir: false, path: '/sdcard/Projects/Gemini-CLIM/app/app.js' }
  ],
  '/sdcard/Projects/weather-app': [
    { name: 'main.py', isDir: false, path: '/sdcard/Projects/weather-app/main.py' },
    { name: 'config.json', isDir: false, path: '/sdcard/Projects/weather-app/config.json' }
  ],
  '/sdcard/Download': [
    { name: 'gemini-clim-debug.apk', isDir: false, path: '/sdcard/Download/gemini-clim-debug.apk' }
  ],
  '/sdcard/Documents': [
    { name: 'todo.txt', isDir: false, path: '/sdcard/Documents/todo.txt' }
  ]
};

/* ============================================================
   DOM References
   ============================================================ */

const el = {
  mainStage: document.getElementById('mainStage'),
  heroView: document.getElementById('heroView'),
  chatView: document.getElementById('chatView'),
  messagesList: document.getElementById('messagesList'),
  greetingTitle: document.getElementById('greetingTitle'),

  menuBtn: document.getElementById('menuBtn'),
  newChatBtn: document.getElementById('newChatBtn'),
  topContextPill: document.getElementById('topContextPill'),
  topStatusDot: document.getElementById('topStatusDot'),
  topContextText: document.getElementById('topContextText'),

  folderPillBtn: document.getElementById('folderPillBtn'),
  folderPillLabel: document.getElementById('folderPillLabel'),
  statsPillBtn: document.getElementById('statsPillBtn'),
  statsPillDot: document.getElementById('statsPillDot'),
  statsPillLabel: document.getElementById('statsPillLabel'),

  plusBtn: document.getElementById('plusBtn'),
  quickMenu: document.getElementById('quickMenu'),
  modelPillBtn: document.getElementById('modelPillBtn'),
  modelNamePrimary: document.getElementById('modelNamePrimary'),
  modelNameTier: document.getElementById('modelNameTier'),
  shieldBtn: document.getElementById('shieldBtn'),

  promptInput: document.getElementById('promptInput'),
  sendBtn: document.getElementById('sendBtn'),
  sendIcon: document.querySelector('.send-icon'),
  sendSpinner: document.querySelector('.send-spinner'),

  sheetBackdrop: document.getElementById('sheetBackdrop'),
  folderSheet: document.getElementById('folderSheet'),
  folderCurrentPath: document.getElementById('folderCurrentPath'),
  folderUpBtn: document.getElementById('folderUpBtn'),
  folderRefreshBtn: document.getElementById('folderRefreshBtn'),
  folderList: document.getElementById('folderList'),
  selectFolderConfirmBtn: document.getElementById('selectFolderConfirmBtn'),

  modelSheet: document.getElementById('modelSheet'),
  modelList: document.getElementById('modelList'),

  statsSheet: document.getElementById('statsSheet'),
  statStatusVal: document.getElementById('statStatusVal'),
  statMsgsVal: document.getElementById('statMsgsVal'),
  statModelVal: document.getElementById('statModelVal'),
  statCwdVal: document.getElementById('statCwdVal'),

  settingsSheet: document.getElementById('settingsSheet'),
  modeBadgeText: document.getElementById('modeBadgeText'),
  displayNameInput: document.getElementById('displayNameInput'),
  terminalToggle: document.getElementById('terminalToggle'),
  settingsNewChatBtn: document.getElementById('settingsNewChatBtn'),
  settingsClearHistoryBtn: document.getElementById('settingsClearHistoryBtn'),

  drawerBackdrop: document.getElementById('drawerBackdrop'),
  navDrawer: document.getElementById('navDrawer'),
  drawerCloseBtn: document.getElementById('drawerCloseBtn'),
  drawerSearchToggleBtn: document.getElementById('drawerSearchToggleBtn'),
  drawerSearchWrap: document.getElementById('drawerSearchWrap'),
  drawerSearchInput: document.getElementById('drawerSearchInput'),
  drawerNewChatBtn: document.getElementById('drawerNewChatBtn'),
  drawerWorkspacesBtn: document.getElementById('drawerWorkspacesBtn'),
  drawerTerminalBtn: document.getElementById('drawerTerminalBtn'),
  drawerStatsBtn: document.getElementById('drawerStatsBtn'),
  drawerSettingsBtn: document.getElementById('drawerSettingsBtn'),
  drawerHistoryTitle: document.getElementById('drawerHistoryTitle'),
  drawerFilterBtn: document.getElementById('drawerFilterBtn'),
  drawerHistoryList: document.getElementById('drawerHistoryList'),

  terminalOverlay: document.getElementById('terminalOverlay'),
  terminalLog: document.getElementById('terminalLog'),
  closeTerminalBtn: document.getElementById('closeTerminalBtn'),

  toast: document.getElementById('toast')
};

/* ============================================================
   API Layer (MOCK_MODE or Live bridge.js on 127.0.0.1:3000)
   ============================================================ */

function appendLog(line) {
  const ts = new Date().toTimeString().slice(0, 8);
  state.logs.push(`[${ts}] ${line}`);
  if (state.logs.length > 80) state.logs.shift();
  el.terminalLog.textContent = state.logs.join('\n');
  el.terminalLog.scrollTop = el.terminalLog.scrollHeight;
}

const api = {
  async getModels() {
    if (MOCK_MODE) {
      appendLog('MOCK GET /api/models -> 200');
      return { current: state.currentModel, models: state.models };
    }
    const res = await fetch(`${BRIDGE_URL}/api/models`);
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    const data = await res.json();
    appendLog(`GET /api/models -> ${data.current}`);
    return data;
  },

  async setModel(model) {
    if (MOCK_MODE) {
      state.currentModel = model;
      appendLog(`MOCK POST /api/model { model: "${model}" } -> 200`);
      return { ok: true, current: model };
    }
    const res = await fetch(`${BRIDGE_URL}/api/model`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ model })
    });
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    const data = await res.json();
    appendLog(`POST /api/model -> ${data.current}`);
    return data;
  },

  async getFiles(targetPath) {
    if (MOCK_MODE) {
      const items = MOCK_FS[targetPath] || [];
      appendLog(`MOCK GET /api/files?path=${targetPath} (${items.length} items)`);
      return { path: targetPath, items };
    }
    const res = await fetch(`${BRIDGE_URL}/api/files?path=${encodeURIComponent(targetPath)}`);
    const data = await res.json();
    if (!res.ok) throw new Error(data.error || `HTTP ${res.status}`);
    appendLog(`GET /api/files?path=${targetPath} -> ${data.items.length} items`);
    return data;
  },

  async getStats() {
    if (MOCK_MODE) {
      appendLog('MOCK GET /api/stats -> 200');
      return {
        model: state.currentModel,
        messagesSent: state.messagesSent,
        status: 'online'
      };
    }
    const res = await fetch(`${BRIDGE_URL}/api/stats`);
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    const data = await res.json();
    appendLog(`GET /api/stats -> ${data.status}, msgs=${data.messagesSent}`);
    return data;
  },

  async sendChat(message, cwd) {
    if (MOCK_MODE) {
      appendLog(`MOCK POST /api/chat cwd="${cwd}" model="${state.currentModel}"`);
      await sleep(750);
      state.messagesSent++;
      return buildMockReply(message, cwd);
    }
    appendLog(`POST /api/chat -> cwd="${cwd}"`);
    const res = await fetch(`${BRIDGE_URL}/api/chat`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ message, cwd })
    });
    const data = await res.json();
    if (!res.ok) throw new Error(data.error || `HTTP ${res.status}`);
    state.messagesSent++;
    appendLog(`POST /api/chat <- exitCode=${data.exitCode}`);
    return data;
  }
};

function buildMockReply(message, cwd) {
  const lower = message.toLowerCase();

  if (lower.includes('diff') || lower.includes('fix') || lower.includes('edit') || lower.includes('refactor')) {
    return {
      reply:
        `I inspected **${cwd}** with \`${state.currentModel}\` and prepared a clean update for \`bridge.js\`:\n\n` +
        '```js\n' +
        'const PORT = process.env.PORT || 3000;\n' +
        'server.listen(PORT, "127.0.0.1", () => {\n' +
        '  console.log(`[Gemini CLIM] Ready on :${PORT}`);\n' +
        '});\n' +
        '```\n\n' +
        'Review the proposed file change below and tap **Approve** to apply it.',
      exitCode: 0,
      mockDiff: {
        file: `${cwd}/bridge.js`,
        lines: [
          { type: 'ctx', text: '  const { spawn } = require("child_process");' },
          { type: 'del', text: '- const PORT = 3000;' },
          { type: 'add', text: '+ const PORT = process.env.PORT || 3000;' },
          { type: 'ctx', text: '  let currentModel = "gemini-2.5-pro";' }
        ]
      }
    };
  }

  if (lower.includes('file') || lower.includes('ls') || lower.includes('folder') || lower.includes('inspect')) {
    const items = MOCK_FS[cwd] || [];
    const list = items.length
      ? items.map(i => `- ${i.isDir ? '**' + i.name + '/**' : '`' + i.name + '`'}`).join('\n')
      : '- *(empty folder)*';
    return {
      reply: `Contents of \`${cwd}\`:\n\n${list}\n\nTell me which file you want to read or edit.`,
      exitCode: 0
    };
  }

  return {
    reply:
      `Running in **Mock Preview** inside \`${cwd}\` using \`${state.currentModel}\`.\n\n` +
      `You asked:\n> ${message}\n\n` +
      `When \`MOCK_MODE = false\`, this prompt is sent directly to \`POST http://127.0.0.1:3000/api/chat\` and executed by \`gemini -m ${state.currentModel}\`.`,
    exitCode: 0
  };
}

/* ============================================================
   UI Helpers
   ============================================================ */

function sleep(ms) {
  return new Promise(resolve => setTimeout(resolve, ms));
}

let toastTimer = null;
function showToast(text) {
  el.toast.textContent = text;
  el.toast.classList.remove('hidden');
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => el.toast.classList.add('hidden'), 2200);
}

function updateGreeting() {
  const hour = new Date().getHours();
  let part = 'Evening';
  if (hour >= 5 && hour < 12) part = 'Morning';
  else if (hour >= 12 && hour < 18) part = 'Afternoon';

  const name = state.displayName.trim();
  el.greetingTitle.textContent = name ? `${part}, ${name}` : part;
}

function formatModelLabel(modelId) {
  // e.g. "gemini-2.5-pro" -> { primary: "Gemini 2.5", tier: "Pro" }
  const parts = modelId.split('-');
  if (parts.length >= 3 && parts[0].toLowerCase() === 'gemini') {
    const tier = parts.slice(2).map(s => s.charAt(0).toUpperCase() + s.slice(1)).join(' ');
    return { primary: `Gemini ${parts[1]}`, tier };
  }
  return { primary: modelId, tier: '' };
}

function formatFolderShort(fullPath) {
  if (!fullPath || fullPath === '/') return '/';
  const cleaned = fullPath.replace(/\/+$/, '');
  const parts = cleaned.split('/').filter(Boolean);
  if (parts.length <= 1) return cleaned;
  return parts[parts.length - 1];
}

function syncChrome() {
  // Model pill
  const { primary, tier } = formatModelLabel(state.currentModel);
  el.modelNamePrimary.textContent = primary;
  el.modelNameTier.textContent = tier;

  // Folder pill
  el.folderPillLabel.textContent = formatFolderShort(state.cwd);
  el.folderPillBtn.title = state.cwd;
  el.topContextText.textContent = formatFolderShort(state.cwd);

  // Stats pill
  const msgWord = state.messagesSent === 1 ? 'msg' : 'msgs';
  el.statsPillLabel.textContent = `Stats · ${state.messagesSent} ${msgWord}`;

  // Status dots
  const dotClass = state.bridgeOnline ? 'online' : 'offline';
  el.statsPillDot.className = `status-dot ${dotClass}`;
  el.topStatusDot.className = `status-dot ${dotClass}`;

  // Shield button
  el.shieldBtn.classList.toggle('active', state.autoApprove);
  el.shieldBtn.title = state.autoApprove ? 'Auto-approve edits (ON)' : 'Ask before edits';

  // Settings mode badge
  el.modeBadgeText.textContent = MOCK_MODE
    ? 'Mock Preview Mode (Browser)'
    : `Connected · ${BRIDGE_URL}`;
}

function setChatActive(active) {
  el.heroView.classList.toggle('hidden', active);
  el.chatView.classList.toggle('hidden', !active);
  el.newChatBtn.classList.toggle('hidden', !active);
  el.topContextPill.classList.toggle('hidden', !active);
}

function autoResizeInput() {
  const ta = el.promptInput;
  ta.style.height = 'auto';
  ta.style.height = Math.min(ta.scrollHeight, 132) + 'px';
  updateSendButton();
}

function updateSendButton() {
  const hasText = el.promptInput.value.trim().length > 0;
  el.sendBtn.disabled = state.isSending || !hasText;
  el.sendIcon.classList.toggle('hidden', state.isSending);
  el.sendSpinner.classList.toggle('hidden', !state.isSending);
}

function scrollToBottom() {
  requestAnimationFrame(() => {
    el.mainStage.scrollTop = el.mainStage.scrollHeight;
  });
}

/* ============================================================
   Markdown Renderer (Safe, Offline, Zero Dependencies)
   ============================================================ */

function escapeHtml(str) {
  return str
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

function renderInlineMarkdown(text) {
  let html = escapeHtml(text);
  // Inline code
  html = html.replace(/`([^`]+)`/g, '<code class="inline-code">$1</code>');
  // Bold
  html = html.replace(/\*\*([^*]+)\*\*/g, '<strong>$1</strong>');
  // Italic
  html = html.replace(/\*([^*]+)\*/g, '<em>$1</em>');
  return html;
}

function renderMarkdown(rawText) {
  const container = document.createElement('div');
  const codeBlockRegex = /```([\w-]*)\n([\s\S]*?)```/g;
  let lastIndex = 0;
  let match;

  while ((match = codeBlockRegex.exec(rawText)) !== null) {
    if (match.index > lastIndex) {
      appendTextBlocks(container, rawText.slice(lastIndex, match.index));
    }
    const lang = match[1] || 'text';
    const code = match[2].replace(/\n$/, '');
    container.appendChild(createCodeBlock(lang, code));
    lastIndex = codeBlockRegex.lastIndex;
  }

  if (lastIndex < rawText.length) {
    appendTextBlocks(container, rawText.slice(lastIndex));
  }

  return container;
}

function appendTextBlocks(container, text) {
  const lines = text.split('\n');
  let listEl = null;

  for (const rawLine of lines) {
    const line = rawLine.trimEnd();
    if (!line.trim()) {
      listEl = null;
      continue;
    }

    if (/^[-*]\s+/.test(line.trim())) {
      if (!listEl) {
        listEl = document.createElement('ul');
        container.appendChild(listEl);
      }
      const li = document.createElement('li');
      li.innerHTML = renderInlineMarkdown(line.trim().replace(/^[-*]\s+/, ''));
      listEl.appendChild(li);
      continue;
    }

    listEl = null;
    const p = document.createElement('p');
    const cleanLine = line.replace(/^>\s*/, '');
    p.innerHTML = renderInlineMarkdown(cleanLine);
    container.appendChild(p);
  }
}

function createCodeBlock(lang, code) {
  const wrap = document.createElement('div');
  wrap.className = 'code-block';

  const header = document.createElement('div');
  header.className = 'code-block-header';

  const langSpan = document.createElement('span');
  langSpan.textContent = lang;

  const copyBtn = document.createElement('button');
  copyBtn.type = 'button';
  copyBtn.className = 'copy-code-btn';
  copyBtn.textContent = 'Copy';
  copyBtn.addEventListener('click', async () => {
    try {
      await navigator.clipboard.writeText(code);
      copyBtn.textContent = 'Copied';
      setTimeout(() => (copyBtn.textContent = 'Copy'), 1400);
    } catch {
      showToast('Copy unavailable');
    }
  });

  header.append(langSpan, copyBtn);

  const pre = document.createElement('pre');
  const codeEl = document.createElement('code');
  codeEl.textContent = code;
  pre.appendChild(codeEl);

  wrap.append(header, pre);
  return wrap;
}

function createApprovalCard(diff) {
  const card = document.createElement('div');
  card.className = 'approval-card';

  const header = document.createElement('div');
  header.className = 'approval-header';

  const fileSpan = document.createElement('span');
  fileSpan.className = 'approval-file';
  fileSpan.textContent = diff.file;

  const badge = document.createElement('span');
  badge.className = 'approval-badge';
  badge.textContent = state.autoApprove ? 'Auto-approved' : 'Pending';
  if (state.autoApprove) badge.classList.add('approved');

  header.append(fileSpan, badge);

  const preview = document.createElement('div');
  preview.className = 'diff-preview';
  for (const line of diff.lines) {
    const span = document.createElement('span');
    span.className = `diff-line ${line.type}`;
    span.textContent = line.text;
    preview.appendChild(span);
  }

  card.append(header, preview);

  if (!state.autoApprove) {
    const actions = document.createElement('div');
    actions.className = 'approval-actions';

    const rejectBtn = document.createElement('button');
    rejectBtn.type = 'button';
    rejectBtn.className = 'btn-reject';
    rejectBtn.textContent = 'Reject';

    const approveBtn = document.createElement('button');
    approveBtn.type = 'button';
    approveBtn.className = 'btn-approve';
    approveBtn.textContent = 'Approve Edit';

    approveBtn.addEventListener('click', () => {
      badge.textContent = 'Approved';
      badge.className = 'approval-badge approved';
      actions.remove();
      showToast('File change approved');
    });

    rejectBtn.addEventListener('click', () => {
      badge.textContent = 'Rejected';
      badge.className = 'approval-badge rejected';
      actions.remove();
      showToast('File change rejected');
    });

    actions.append(rejectBtn, approveBtn);
    card.appendChild(actions);
  }

  return card;
}

/* ============================================================
   Message Rendering & Sending
   ============================================================ */

function appendUserMessage(text) {
  const row = document.createElement('div');
  row.className = 'message-row user';

  const bubble = document.createElement('div');
  bubble.className = 'user-bubble';
  bubble.textContent = text;

  row.appendChild(bubble);
  el.messagesList.appendChild(row);
  scrollToBottom();
}

function appendThinkingMessage() {
  const row = document.createElement('div');
  row.className = 'message-row assistant';

  const header = document.createElement('div');
  header.className = 'assistant-header';
  header.innerHTML = `
    <span class="assistant-badge">
      <svg width="11" height="11" viewBox="0 0 24 24" fill="#60a5fa">
        <path d="M12 2C12.8 7.4 16.6 11.2 22 12C16.6 12.8 12.8 16.6 12 22C11.2 16.6 7.4 12.8 2 12C7.4 11.2 11.2 7.4 12 2Z"/>
      </svg>
    </span>
    <span>${escapeHtml(state.currentModel)}</span>
  `;

  const body = document.createElement('div');
  body.className = 'assistant-body';
  body.innerHTML = '<div class="thinking-dots"><span></span><span></span><span></span></div>';

  row.append(header, body);
  el.messagesList.appendChild(row);
  scrollToBottom();
  return { row, body };
}

async function handleSend(overrideText) {
  const raw = typeof overrideText === 'string' ? overrideText : el.promptInput.value;
  const text = raw.trim();
  if (!text || state.isSending) return;

  closeQuickMenu();

  // Built-in slash shortcuts
  if (text === '/clear') {
    el.promptInput.value = '';
    autoResizeInput();
    resetConversation();
    return;
  }

  if (text === '/stats') {
    el.promptInput.value = '';
    autoResizeInput();
    openStatsSheet();
    return;
  }

  setChatActive(true);
  appendUserMessage(text);

  el.promptInput.value = '';
  state.isSending = true;
  autoResizeInput();

  const pending = appendThinkingMessage();
  const chat = ensureActiveChat(text);
  chat.messages.push({ role: 'user', text });
  saveHistory();
  renderDrawerHistory();

  try {
    const data = await api.sendChat(text, state.cwd);
    const replyText = data.reply || 'No response received.';
    pending.body.innerHTML = '';
    pending.body.appendChild(renderMarkdown(replyText));

    if (data.mockDiff) {
      pending.body.appendChild(createApprovalCard(data.mockDiff));
    }

    chat.messages.push({
      role: 'assistant',
      text: replyText,
      model: state.currentModel,
      mockDiff: data.mockDiff || null
    });
    chat.updatedAt = Date.now();
    saveHistory();
    renderDrawerHistory();

    state.bridgeOnline = true;
  } catch (err) {
    state.bridgeOnline = false;
    const errText = err.message || 'Bridge connection error';
    pending.body.innerHTML = `<div class="assistant-error">${escapeHtml(errText)}</div>`;
    chat.messages.push({ role: 'error', text: errText, model: state.currentModel });
    saveHistory();
    appendLog(`ERROR /api/chat: ${err.message}`);
  } finally {
    state.isSending = false;
    syncChrome();
    updateSendButton();
    scrollToBottom();
  }
}

function resetConversation(silent) {
  state.activeChatId = null;
  el.messagesList.innerHTML = '';
  setChatActive(false);
  renderDrawerHistory();
  if (!silent) showToast('Started a new chat');
}

/* ============================================================
   Chat History (localStorage) & Left Sidebar Drawer
   ============================================================ */

function loadHistory() {
  try {
    const raw = localStorage.getItem(HISTORY_STORAGE_KEY);
    if (raw) {
      const parsed = JSON.parse(raw);
      if (Array.isArray(parsed)) {
        state.chats = parsed;
        return;
      }
    }
  } catch {
    // ignore storage errors
  }

  if (MOCK_MODE) {
    const now = Date.now();
    state.chats = [
      {
        id: 'mock-1',
        title: 'Gemini CLIM Bridge Setup',
        cwd: '/sdcard/Projects/Gemini-CLIM',
        pinned: true,
        updatedAt: now - 1000 * 60 * 15,
        messages: [
          { role: 'user', text: 'Check bridge.js endpoints in this project' },
          {
            role: 'assistant',
            model: 'gemini-2.5-pro',
            text: 'Found **5 endpoints** in `bridge.js` on `127.0.0.1:3000`:\n\n- `GET /api/models`\n- `POST /api/model`\n- `GET /api/files`\n- `GET /api/stats`\n- `POST /api/chat`'
          }
        ]
      },
      {
        id: 'mock-2',
        title: 'Android WebView Dark Theme',
        cwd: '/sdcard/Projects/Gemini-CLIM/app',
        pinned: false,
        updatedAt: now - 1000 * 60 * 90,
        messages: [
          { role: 'user', text: 'Optimize CSS safe-area insets for Android WebView' },
          {
            role: 'assistant',
            model: 'gemini-2.5-flash',
            text: 'Added `viewport-fit=cover` and `env(safe-area-inset-bottom)` so the floating composer clears Android gesture bars cleanly.'
          }
        ]
      },
      {
        id: 'mock-3',
        title: 'Weather App Python Refactor',
        cwd: '/sdcard/Projects/weather-app',
        pinned: false,
        updatedAt: now - 1000 * 60 * 240,
        messages: [
          { role: 'user', text: 'Inspect files in weather-app' },
          {
            role: 'assistant',
            model: 'gemini-2.5-pro',
            text: 'Contents of `/sdcard/Projects/weather-app`:\n\n- `main.py`\n- `config.json`'
          }
        ]
      }
    ];
    saveHistory();
  }
}

function saveHistory() {
  try {
    localStorage.setItem(HISTORY_STORAGE_KEY, JSON.stringify(state.chats));
  } catch {
    // ignore quota errors
  }
}

function ensureActiveChat(firstPrompt) {
  let chat = state.chats.find(c => c.id === state.activeChatId);
  if (chat) return chat;

  const title = firstPrompt.replace(/\s+/g, ' ').slice(0, 44);
  chat = {
    id: 'chat-' + Date.now() + '-' + Math.random().toString(36).slice(2, 6),
    title: title || 'Untitled chat',
    cwd: state.cwd,
    pinned: false,
    updatedAt: Date.now(),
    messages: []
  };
  state.chats.unshift(chat);
  state.activeChatId = chat.id;
  return chat;
}

function openChatById(chatId) {
  const chat = state.chats.find(c => c.id === chatId);
  if (!chat) return;

  state.activeChatId = chat.id;
  if (chat.cwd) state.cwd = chat.cwd;
  el.messagesList.innerHTML = '';

  for (const msg of chat.messages) {
    if (msg.role === 'user') {
      appendUserMessage(msg.text);
    } else if (msg.role === 'error') {
      const pending = appendThinkingMessage();
      pending.body.innerHTML = `<div class="assistant-error">${escapeHtml(msg.text)}</div>`;
    } else {
      const row = document.createElement('div');
      row.className = 'message-row assistant';
      const header = document.createElement('div');
      header.className = 'assistant-header';
      header.innerHTML = `
        <span class="assistant-badge">
          <svg width="11" height="11" viewBox="0 0 24 24" fill="#60a5fa">
            <path d="M12 2C12.8 7.4 16.6 11.2 22 12C16.6 12.8 12.8 16.6 12 22C11.2 16.6 7.4 12.8 2 12C7.4 11.2 11.2 7.4 12 2Z"/>
          </svg>
        </span>
        <span>${escapeHtml(msg.model || state.currentModel)}</span>
      `;
      const body = document.createElement('div');
      body.className = 'assistant-body';
      body.appendChild(renderMarkdown(msg.text || ''));
      if (msg.mockDiff) body.appendChild(createApprovalCard(msg.mockDiff));
      row.append(header, body);
      el.messagesList.appendChild(row);
    }
  }

  setChatActive(chat.messages.length > 0);
  syncChrome();
  renderDrawerHistory();
  closeDrawer();
  scrollToBottom();
}

function togglePinChat(chatId) {
  const chat = state.chats.find(c => c.id === chatId);
  if (!chat) return;
  chat.pinned = !chat.pinned;
  state.openHistoryMenuId = null;
  saveHistory();
  renderDrawerHistory();
  showToast(chat.pinned ? 'Pinned conversation' : 'Unpinned conversation');
}

function deleteChat(chatId) {
  state.chats = state.chats.filter(c => c.id !== chatId);
  state.openHistoryMenuId = null;
  saveHistory();
  if (state.activeChatId === chatId) {
    resetConversation(true);
  }
  renderDrawerHistory();
  showToast('Conversation deleted');
}

function renderDrawerHistory() {
  el.drawerHistoryTitle.textContent = state.pinnedOnly ? 'Pinned' : 'All';
  el.drawerFilterBtn.classList.toggle('active', state.pinnedOnly);

  const q = state.searchQuery.trim().toLowerCase();
  const filtered = state.chats
    .filter(c => (!state.pinnedOnly || c.pinned))
    .filter(c => !q || c.title.toLowerCase().includes(q))
    .sort((a, b) => (Number(b.pinned) - Number(a.pinned)) || ((b.updatedAt || 0) - (a.updatedAt || 0)));

  el.drawerHistoryList.innerHTML = '';

  if (filtered.length === 0) {
    const empty = document.createElement('div');
    empty.className = 'drawer-history-empty';
    empty.textContent = state.pinnedOnly ? 'No pinned chats yet.' : (q ? 'No matching chats.' : 'No conversations yet.');
    el.drawerHistoryList.appendChild(empty);
    return;
  }

  for (const chat of filtered) {
    const row = document.createElement('div');
    row.className = `history-row${chat.id === state.activeChatId ? ' active' : ''}`;

    const selectBtn = document.createElement('button');
    selectBtn.type = 'button';
    selectBtn.className = 'history-select-btn';

    const titleSpan = document.createElement('span');
    titleSpan.className = 'history-title';
    titleSpan.textContent = chat.title;
    selectBtn.appendChild(titleSpan);

    if (chat.pinned) {
      const pinSpan = document.createElement('span');
      pinSpan.className = 'history-pin-indicator';
      pinSpan.title = 'Pinned';
      pinSpan.innerHTML = `
        <svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
          <path d="M12 17v5"></path>
          <path d="M9 10.76a2 2 0 0 1-1.11 1.79l-1.78.9A2 2 0 0 0 5 15.24V16a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1v-.76a2 2 0 0 0-1.11-1.79l-1.78-.9A2 2 0 0 1 15 10.76V7a1 1 0 0 1 1-1 2 2 0 0 0 0-4H8a2 2 0 0 0 0 4 1 1 0 0 1 1 1z"></path>
        </svg>
      `;
      selectBtn.appendChild(pinSpan);
    }

    selectBtn.addEventListener('click', () => openChatById(chat.id));

    const moreBtn = document.createElement('button');
    moreBtn.type = 'button';
    moreBtn.className = 'history-more-btn';
    moreBtn.setAttribute('aria-label', 'Chat options');
    moreBtn.innerHTML = `
      <svg width="15" height="15" viewBox="0 0 24 24" fill="currentColor">
        <circle cx="5" cy="12" r="1.8"></circle>
        <circle cx="12" cy="12" r="1.8"></circle>
        <circle cx="19" cy="12" r="1.8"></circle>
      </svg>
    `;

    moreBtn.addEventListener('click', e => {
      e.stopPropagation();
      state.openHistoryMenuId = state.openHistoryMenuId === chat.id ? null : chat.id;
      renderDrawerHistory();
    });

    row.append(selectBtn, moreBtn);

    if (state.openHistoryMenuId === chat.id) {
      const menu = document.createElement('div');
      menu.className = 'history-action-menu';

      const pinAction = document.createElement('button');
      pinAction.type = 'button';
      pinAction.className = 'history-action-item';
      pinAction.textContent = chat.pinned ? 'Unpin' : 'Pin chat';
      pinAction.addEventListener('click', e => {
        e.stopPropagation();
        togglePinChat(chat.id);
      });

      const delAction = document.createElement('button');
      delAction.type = 'button';
      delAction.className = 'history-action-item danger';
      delAction.textContent = 'Delete';
      delAction.addEventListener('click', e => {
        e.stopPropagation();
        deleteChat(chat.id);
      });

      menu.append(pinAction, delAction);
      row.appendChild(menu);
    }

    el.drawerHistoryList.appendChild(row);
  }
}

function openDrawer() {
  closeQuickMenu();
  closeAllSheets();
  state.openHistoryMenuId = null;
  renderDrawerHistory();
  el.drawerBackdrop.classList.remove('hidden');
  el.navDrawer.classList.add('open');
  el.navDrawer.setAttribute('aria-hidden', 'false');
}

function closeDrawer() {
  state.openHistoryMenuId = null;
  el.navDrawer.classList.remove('open');
  el.navDrawer.setAttribute('aria-hidden', 'true');
  el.drawerBackdrop.classList.add('hidden');
}

/* ============================================================
   Bottom Sheets Management
   ============================================================ */

let activeSheet = null;

function openSheet(sheetEl) {
  closeQuickMenu();
  if (activeSheet && activeSheet !== sheetEl) {
    activeSheet.classList.add('hidden');
  }
  activeSheet = sheetEl;
  el.sheetBackdrop.classList.remove('hidden');
  sheetEl.classList.remove('hidden');
}

function closeAllSheets() {
  if (activeSheet) {
    activeSheet.classList.add('hidden');
    activeSheet = null;
  }
  el.sheetBackdrop.classList.add('hidden');
}

/* Folder Picker Sheet */
async function openFolderSheet() {
  state.browsingPath = state.cwd;
  openSheet(el.folderSheet);
  await loadFolderEntries(state.browsingPath);
}

async function loadFolderEntries(targetPath) {
  el.folderCurrentPath.textContent = targetPath;
  el.folderList.innerHTML = '<div class="list-item"><span class="list-item-meta">Loading...</span></div>';

  try {
    const data = await api.getFiles(targetPath);
    state.browsingPath = data.path;
    el.folderCurrentPath.textContent = data.path;
    el.folderList.innerHTML = '';

    if (!data.items || data.items.length === 0) {
      el.folderList.innerHTML = '<div class="list-item"><span class="list-item-meta">Folder is empty</span></div>';
      return;
    }

    for (const item of data.items) {
      const btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'list-item';

      const icon = item.isDir
        ? '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="#60a5fa" stroke-width="1.9"><path d="M22 19a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h5l2 3h9a2 2 0 0 1 2 2z"/></svg>'
        : '<svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="#8c93a3" stroke-width="1.8"><path d="M13 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V9z"/><polyline points="13 2 13 9 20 9"/></svg>';

      btn.innerHTML = `
        <div class="list-item-main">
          ${icon}
          <span class="list-item-name">${escapeHtml(item.name)}</span>
        </div>
        <span class="list-item-meta">${item.isDir ? 'Open' : 'File'}</span>
      `;

      btn.addEventListener('click', () => {
        if (item.isDir) {
          loadFolderEntries(item.path);
        } else {
          // Insert file path into prompt
          const prefix = el.promptInput.value ? el.promptInput.value + ' ' : '';
          el.promptInput.value = `${prefix}${item.path}`;
          autoResizeInput();
          closeAllSheets();
          el.promptInput.focus();
          showToast(`Added ${item.name}`);
        }
      });

      el.folderList.appendChild(btn);
    }
  } catch (err) {
    el.folderList.innerHTML = `<div class="assistant-error">${escapeHtml(err.message)}</div>`;
  }
}

/* Model Switcher Sheet */
async function openModelSheet() {
  openSheet(el.modelSheet);
  el.modelList.innerHTML = '<div class="list-item"><span class="list-item-meta">Loading models...</span></div>';

  try {
    const data = await api.getModels();
    state.models = data.models || state.models;
    state.currentModel = data.current || state.currentModel;
  } catch (err) {
    appendLog(`WARN /api/models: ${err.message}`);
  }

  el.modelList.innerHTML = '';
  for (const modelId of state.models) {
    const isCurrent = modelId === state.currentModel;
    const { primary, tier } = formatModelLabel(modelId);
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = `list-item${isCurrent ? ' selected' : ''}`;
    btn.innerHTML = `
      <div class="list-item-main">
        <span class="list-item-name">${escapeHtml(primary)} ${escapeHtml(tier)}</span>
      </div>
      <span class="list-item-meta">${isCurrent ? 'Active' : modelId}</span>
    `;

    btn.addEventListener('click', async () => {
      try {
        const res = await api.setModel(modelId);
        state.currentModel = res.current || modelId;
        syncChrome();
        closeAllSheets();
        showToast(`Switched to ${state.currentModel}`);
      } catch (err) {
        showToast(`Failed: ${err.message}`);
      }
    });

    el.modelList.appendChild(btn);
  }
}

/* Stats Sheet */
async function openStatsSheet() {
  openSheet(el.statsSheet);
  try {
    const data = await api.getStats();
    state.bridgeOnline = data.status === 'online';
    state.messagesSent = typeof data.messagesSent === 'number' ? data.messagesSent : state.messagesSent;
    state.currentModel = data.model || state.currentModel;
  } catch {
    state.bridgeOnline = false;
  }

  el.statStatusVal.textContent = state.bridgeOnline ? 'Online' : 'Offline';
  el.statStatusVal.className = `stat-value ${state.bridgeOnline ? 'status-ok' : ''}`;
  el.statMsgsVal.textContent = String(state.messagesSent);
  el.statModelVal.textContent = state.currentModel;
  el.statCwdVal.textContent = state.cwd;
  syncChrome();
}

/* Quick Commands Popover */
function toggleQuickMenu() {
  el.quickMenu.classList.toggle('hidden');
}

function closeQuickMenu() {
  el.quickMenu.classList.add('hidden');
}

/* ============================================================
   Event Listeners & Init
   ============================================================ */

function bindEvents() {
  el.promptInput.addEventListener('input', autoResizeInput);
  el.promptInput.addEventListener('keydown', e => {
    if (e.key === 'Enter' && !e.shiftKey) {
      e.preventDefault();
      handleSend();
    }
  });

  el.sendBtn.addEventListener('click', () => handleSend());
  el.newChatBtn.addEventListener('click', resetConversation);
  el.settingsNewChatBtn.addEventListener('click', () => {
    closeAllSheets();
    resetConversation();
  });

  el.menuBtn.addEventListener('click', openDrawer);
  el.drawerCloseBtn.addEventListener('click', closeDrawer);
  el.drawerBackdrop.addEventListener('click', closeDrawer);

  el.drawerNewChatBtn.addEventListener('click', () => {
    closeDrawer();
    resetConversation();
  });

  el.drawerWorkspacesBtn.addEventListener('click', () => {
    closeDrawer();
    openFolderSheet();
  });

  el.drawerTerminalBtn.addEventListener('click', () => {
    closeDrawer();
    const show = el.terminalOverlay.classList.contains('hidden');
    el.terminalToggle.checked = show;
    el.terminalOverlay.classList.toggle('hidden', !show);
    if (show && window.AndroidBridge && typeof window.AndroidBridge.toggleTerminal === 'function') {
      window.AndroidBridge.toggleTerminal();
    }
  });

  el.drawerStatsBtn.addEventListener('click', () => {
    closeDrawer();
    openStatsSheet();
  });

  el.drawerSettingsBtn.addEventListener('click', () => {
    closeDrawer();
    el.displayNameInput.value = state.displayName;
    openSheet(el.settingsSheet);
  });

  el.drawerSearchToggleBtn.addEventListener('click', () => {
    const isHidden = el.drawerSearchWrap.classList.toggle('hidden');
    el.drawerSearchToggleBtn.classList.toggle('active', !isHidden);
    if (!isHidden) {
      el.drawerSearchInput.focus();
    } else {
      state.searchQuery = '';
      el.drawerSearchInput.value = '';
      renderDrawerHistory();
    }
  });

  el.drawerSearchInput.addEventListener('input', () => {
    state.searchQuery = el.drawerSearchInput.value;
    renderDrawerHistory();
  });

  el.drawerFilterBtn.addEventListener('click', () => {
    state.pinnedOnly = !state.pinnedOnly;
    renderDrawerHistory();
  });

  el.settingsClearHistoryBtn.addEventListener('click', () => {
    state.chats = [];
    saveHistory();
    resetConversation(true);
    closeAllSheets();
    showToast('All chat history cleared');
  });

  el.navDrawer.addEventListener('click', () => {
    if (state.openHistoryMenuId) {
      state.openHistoryMenuId = null;
      renderDrawerHistory();
    }
  });

  el.folderPillBtn.addEventListener('click', openFolderSheet);
  el.modelPillBtn.addEventListener('click', openModelSheet);
  el.statsPillBtn.addEventListener('click', openStatsSheet);

  el.shieldBtn.addEventListener('click', () => {
    state.autoApprove = !state.autoApprove;
    syncChrome();
    showToast(state.autoApprove ? 'Auto-approve edits ON' : 'Ask before edits ON');
  });

  el.plusBtn.addEventListener('click', e => {
    e.stopPropagation();
    toggleQuickMenu();
  });

  document.addEventListener('click', e => {
    if (!el.quickMenu.classList.contains('hidden') && !el.quickMenu.contains(e.target) && e.target !== el.plusBtn) {
      closeQuickMenu();
    }
  });

  el.quickMenu.querySelectorAll('.quick-menu-item').forEach(btn => {
    btn.addEventListener('click', () => {
      const action = btn.dataset.action;
      closeQuickMenu();
      if (action === 'stats') openStatsSheet();
      else if (action === 'clear') resetConversation();
      else if (action === 'ls') handleSend('Inspect files in this folder');
      else if (action === 'diff') handleSend('Show a sample code edit and diff approval');
    });
  });

  el.folderUpBtn.addEventListener('click', () => {
    if (state.browsingPath === '/' || state.browsingPath === '/sdcard') {
      showToast('Already at root');
      return;
    }
    const parent = state.browsingPath.replace(/\/[^/]+\/?$/, '') || '/';
    loadFolderEntries(parent);
  });

  el.folderRefreshBtn.addEventListener('click', () => loadFolderEntries(state.browsingPath));

  el.selectFolderConfirmBtn.addEventListener('click', () => {
    state.cwd = state.browsingPath;
    syncChrome();
    closeAllSheets();
    showToast(`Folder set to ${formatFolderShort(state.cwd)}`);
  });

  el.displayNameInput.addEventListener('input', () => {
    state.displayName = el.displayNameInput.value;
    localStorage.setItem('clim_display_name', state.displayName);
    updateGreeting();
  });

  el.terminalToggle.addEventListener('change', () => {
    const show = el.terminalToggle.checked;
    el.terminalOverlay.classList.toggle('hidden', !show);
    if (show && window.AndroidBridge && typeof window.AndroidBridge.toggleTerminal === 'function') {
      window.AndroidBridge.toggleTerminal();
    }
  });

  el.closeTerminalBtn.addEventListener('click', () => {
    el.terminalToggle.checked = false;
    el.terminalOverlay.classList.add('hidden');
  });

  el.sheetBackdrop.addEventListener('click', closeAllSheets);
  document.querySelectorAll('[data-close-sheet]').forEach(btn => {
    btn.addEventListener('click', closeAllSheets);
  });
}

async function init() {
  loadHistory();
  updateGreeting();
  bindEvents();
  syncChrome();
  updateSendButton();
  renderDrawerHistory();

  appendLog(`Gemini CLIM UI initialized (${MOCK_MODE ? 'MOCK_MODE' : 'LIVE'})`);

  try {
    const [modelsData, statsData] = await Promise.all([api.getModels(), api.getStats()]);
    if (modelsData.models) state.models = modelsData.models;
    if (modelsData.current) state.currentModel = modelsData.current;
    if (typeof statsData.messagesSent === 'number') state.messagesSent = statsData.messagesSent;
    state.bridgeOnline = statsData.status === 'online';
  } catch (err) {
    state.bridgeOnline = false;
    appendLog(`Bridge offline: ${err.message}`);
  }

  syncChrome();
}

init();
