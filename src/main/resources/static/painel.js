'use strict';

// Painel da clínica. JS puro; todo texto vem de nós de texto (nunca innerHTML), então dados da API não executam código.
// A autorização real é do servidor (JWT em /api/**); esconder botões aqui é só conveniência.

const state = { token: sessionStorage.getItem('token'), role: null, clinic: null, tab: 'agenda', agendaDate: null };
const app = document.getElementById('app');
const DAYS = ['Segunda', 'Terça', 'Quarta', 'Quinta', 'Sexta', 'Sábado', 'Domingo'];
const STATUS = { SCHEDULED: 'Agendada', CANCELLED: 'Cancelada', COMPLETED: 'Concluída', NO_SHOW: 'Faltou' };
const views = {};

// ---------- utilitários de DOM ----------

function h(tag, props, ...kids) {
  const el = document.createElement(tag);
  for (const [k, v] of Object.entries(props || {})) {
    if (v == null || v === false) continue;
    if (k === 'class') el.className = v;
    else if (k.startsWith('on')) el.addEventListener(k.slice(2), v);
    else if (k !== 'list' && k in el) el[k] = v;
    else el.setAttribute(k, v);
  }
  for (const kid of kids.flat()) {
    if (kid != null && kid !== false) el.append(kid.nodeType ? kid : document.createTextNode(String(kid)));
  }
  return el;
}

const field = (label, input, cls) => h('label', { class: cls }, label, input);

let toastTimer;
function toast(msg, isError) {
  const t = document.getElementById('toast');
  t.textContent = msg;
  t.className = isError ? 'error' : '';
  t.hidden = false;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => { t.hidden = true; }, isError ? 6000 : 3000);
}

/** Envolve um handler: erros viram aviso na tela em vez de exceção solta. */
const safe = fn => async (...args) => {
  try { await fn(...args); } catch (e) { toast(e.message, true); }
};

const btn = (label, fn, cls, confirmMsg) => h('button', {
  type: 'button', class: cls || '',
  onclick: safe(async () => { if (confirmMsg && !confirm(confirmMsg)) return; await fn(); })
}, label);

// ---------- API ----------

async function api(method, path, body) {
  const headers = {};
  if (body) headers['Content-Type'] = 'application/json';
  if (state.token) headers.Authorization = 'Bearer ' + state.token;
  const res = await fetch(path, { method, headers, body: body ? JSON.stringify(body) : undefined });
  if (res.status === 401 && state.token) {
    logout('Sessão expirada. Entre novamente.');
    throw new Error('Sessão expirada');
  }
  if (!res.ok) {
    let msg = 'Erro ' + res.status;
    try {
      const p = await res.json();
      msg = p.detail || msg;
      if (p.errors) msg += ': ' + Object.values(p.errors).join('; ');
    } catch (_) { /* corpo vazio */ }
    throw new Error(msg);
  }
  return res.status === 204 ? null : res.json();
}

function parseJwt(t) {
  try { return JSON.parse(atob(t.split('.')[1].replace(/-/g, '+').replace(/_/g, '/'))); } catch (_) { return null; }
}

// ---------- fuso horário da clínica (a API trabalha em UTC) ----------

const tz = () => state.clinic.timezone;

function tzOffsetMs(ts, zone) {
  ts = Math.floor(ts / 1000) * 1000;
  const parts = Object.fromEntries(new Intl.DateTimeFormat('en-US', {
    timeZone: zone, hourCycle: 'h23', year: 'numeric', month: '2-digit', day: '2-digit',
    hour: '2-digit', minute: '2-digit', second: '2-digit'
  }).formatToParts(new Date(ts)).map(p => [p.type, p.value]));
  return Date.UTC(parts.year, parts.month - 1, parts.day, parts.hour, parts.minute, parts.second) - ts;
}

/** Converte data/hora "de parede" no fuso informado para o instante UTC correspondente. */
function zonedToInstant(y, m, d, hh, mm, zone) {
  const guess = Date.UTC(y, m - 1, d, hh, mm);
  let t = guess - tzOffsetMs(guess, zone);
  t = guess - tzOffsetMs(t, zone); // segunda passada cobre mudanças de horário de verão
  return new Date(t);
}

function instantFrom(dateStr, timeStr) {
  const [y, m, d] = dateStr.split('-').map(Number);
  const [hh, mm] = timeStr.split(':').map(Number);
  return zonedToInstant(y, m, d, hh, mm, tz());
}

const dayStart = ymd => instantFrom(ymd, '00:00');
const todayInTz = () => new Intl.DateTimeFormat('en-CA', { timeZone: tz() }).format(new Date());
const addDays = (ymd, n) => {
  const [y, m, d] = ymd.split('-').map(Number);
  return new Date(Date.UTC(y, m - 1, d + n)).toISOString().slice(0, 10);
};
const fmtTime = iso => new Intl.DateTimeFormat('pt-BR', { timeZone: tz(), hour: '2-digit', minute: '2-digit' }).format(new Date(iso));
const fmtDateTime = iso => new Intl.DateTimeFormat('pt-BR', { timeZone: tz(), dateStyle: 'short', timeStyle: 'short' }).format(new Date(iso));

// ---------- sessão ----------

function setSession(token) {
  sessionStorage.setItem('token', token);
  state.token = token;
  state.tab = 'agenda';
  state.agendaDate = null;
  return boot();
}

function logout(msg) {
  sessionStorage.removeItem('token');
  state.token = null;
  state.clinic = null;
  renderAuth(msg);
}

async function boot() {
  const claims = state.token && parseJwt(state.token);
  if (!claims || claims.exp * 1000 < Date.now()) {
    sessionStorage.removeItem('token');
    state.token = null;
    return renderAuth();
  }
  state.role = claims.role;
  try {
    state.clinic = await api('GET', '/api/clinic');
  } catch (e) {
    if (state.token) logout(e.message);
    return;
  }
  renderShell();
}

// ---------- login / cadastro ----------

function renderAuth(msg) {
  let mode = 'login';
  const box = h('div');
  const zones = typeof Intl.supportedValuesOf === 'function' ? Intl.supportedValuesOf('timeZone') : ['America/Sao_Paulo'];

  function draw() {
    const email = h('input', { type: 'email', required: true, autocomplete: 'email', maxLength: 254 });
    const pass = h('input', { type: 'password', required: true, minLength: mode === 'login' ? 1 : 8, maxLength: 72,
      autocomplete: mode === 'login' ? 'current-password' : 'new-password' });
    if (mode === 'login') {
      box.replaceChildren(
        h('h2', {}, 'Entrar'),
        h('form', { onsubmit: safe(async e => {
          e.preventDefault();
          const r = await api('POST', '/api/auth/login', { email: email.value, password: pass.value });
          await setSession(r.token);
        }) }, field('E-mail', email), field('Senha', pass), h('p', {}, h('button', { class: 'primary', type: 'submit' }, 'Entrar'))),
        h('p', { class: 'muted' }, 'Primeira vez? ', btn('Cadastrar minha clínica', () => { mode = 'register'; draw(); }, 'small')));
    } else {
      const name = h('input', { required: true, maxLength: 120 });
      const slug = h('input', { required: true, minLength: 3, maxLength: 60, pattern: '[a-z0-9]+(-[a-z0-9]+)*',
        title: 'letras minúsculas, números e hífens' });
      const zone = h('input', { required: true, list: 'zones', value: 'America/Sao_Paulo' });
      box.replaceChildren(
        h('h2', {}, 'Cadastrar clínica'),
        h('form', { onsubmit: safe(async e => {
          e.preventDefault();
          const r = await api('POST', '/api/auth/register-clinic', {
            clinicName: name.value.trim(), slug: slug.value, timezone: zone.value, email: email.value, password: pass.value });
          await setSession(r.token);
        }) },
        field('Nome da clínica', name), field('Endereço da página pública (slug)', slug),
        h('div', { class: 'muted' }, 'Ficará em /c/seu-slug'), field('Fuso horário', zone),
        h('datalist', { id: 'zones' }, zones.map(z => h('option', { value: z }))),
        field('E-mail do dono', email), field('Senha (mín. 8 caracteres)', pass),
        h('p', {}, h('button', { class: 'primary', type: 'submit' }, 'Criar clínica'))),
        h('p', { class: 'muted' }, 'Já tem conta? ', btn('Entrar', () => { mode = 'login'; draw(); }, 'small')));
    }
  }
  draw();
  app.replaceChildren(h('div', { class: 'auth' }, h('h1', {}, 'Painel da clínica'), msg ? h('p', { class: 'err' }, msg) : null,
    h('div', { class: 'card' }, box)));
}

// ---------- estrutura do painel ----------

function renderShell() {
  const tabs = [['agenda', 'Agenda'], ['servicos', 'Serviços'], ['profissionais', 'Profissionais'], ['folgas', 'Folgas']];
  if (state.role === 'OWNER') tabs.push(['equipe', 'Equipe']);
  if (!tabs.some(([id]) => id === state.tab)) state.tab = 'agenda';
  const view = h('div', { class: 'panel' });
  app.replaceChildren(
    h('header', { class: 'top' },
      h('div', {}, h('h1', {}, state.clinic.name),
        h('div', { class: 'muted' }, `Fuso: ${state.clinic.timezone} · Perfil: ${state.role === 'OWNER' ? 'Dono' : 'Atendente'}`)),
      h('div', { class: 'row' },
        h('a', { href: '/c/' + encodeURIComponent(state.clinic.slug), target: '_blank', rel: 'noopener' }, 'Página pública'),
        h('button', { type: 'button', onclick: () => logout() }, 'Sair'))),
    h('nav', { class: 'tabs' }, tabs.map(([id, label]) => h('button', {
      type: 'button', 'aria-current': state.tab === id ? 'page' : null,
      onclick: () => { state.tab = id; renderShell(); }
    }, label))),
    h('main', {}, view));
  views[state.tab](view).catch(e => toast(e.message, true));
}

// ---------- agenda ----------

views.agenda = async root => {
  state.agendaDate = state.agendaDate || todayInTz();
  const pros = await api('GET', '/api/professionals');
  let items = [];
  const listEl = h('div', { class: 'list' });
  const dateIn = h('input', { type: 'date', value: state.agendaDate,
    onchange: safe(async e => { if (e.target.value) { state.agendaDate = e.target.value; await load(); } }) });
  const proSel = h('select', { onchange: () => draw() },
    h('option', { value: '' }, 'Todos os profissionais'), pros.map(p => h('option', { value: p.id }, p.name)));
  const go = date => safe(async () => { state.agendaDate = date(); dateIn.value = state.agendaDate; await load(); });

  root.append(h('h2', {}, 'Agenda'),
    h('div', { class: 'toolbar' },
      h('button', { type: 'button', 'aria-label': 'Dia anterior', onclick: go(() => addDays(state.agendaDate, -1)) }, '‹'),
      dateIn,
      h('button', { type: 'button', 'aria-label': 'Próximo dia', onclick: go(() => addDays(state.agendaDate, 1)) }, '›'),
      h('button', { type: 'button', onclick: go(todayInTz) }, 'Hoje'),
      proSel),
    listEl);

  async function load() {
    const from = dayStart(state.agendaDate).toISOString();
    const to = dayStart(addDays(state.agendaDate, 1)).toISOString();
    items = await api('GET', `/api/appointments?from=${encodeURIComponent(from)}&to=${encodeURIComponent(to)}`);
    draw();
  }

  function draw() {
    const shown = items.filter(a => !proSel.value || a.professionalId === proSel.value);
    listEl.replaceChildren(...(shown.length ? shown.map(row) : [h('div', { class: 'empty' }, 'Nenhuma consulta neste dia.')]));
  }

  async function setStatus(a, status) {
    await api('PATCH', `/api/appointments/${a.id}/status`, { status });
    toast('Status atualizado');
    await load();
  }

  function row(a) {
    const actions = [];
    if (a.status === 'SCHEDULED') {
      actions.push(btn('Cancelar', () => setStatus(a, 'CANCELLED'), 'danger small', 'Cancelar esta consulta?'));
      if (new Date(a.startAt) <= new Date()) {
        actions.push(btn('Concluída', () => setStatus(a, 'COMPLETED'), 'small'));
        actions.push(btn('Faltou', () => setStatus(a, 'NO_SHOW'), 'small'));
      }
    }
    return h('div', { class: 'item' },
      h('div', { class: 'time' }, `${fmtTime(a.startAt)}–${fmtTime(a.endAt)}`),
      h('div', { class: 'main' }, h('strong', {}, a.clientName),
        h('div', { class: 'muted' }, `${a.serviceName} · ${a.professionalName}`),
        h('div', { class: 'muted' }, [a.clientEmail, a.clientPhone].filter(Boolean).join(' · '))),
      h('span', { class: 'badge ' + a.status }, STATUS[a.status]),
      h('div', { class: 'actions' }, actions));
  }

  await load();
};

// ---------- serviços ----------

views.servicos = async root => {
  const owner = state.role === 'OWNER';
  let editing = null;
  const listEl = h('div', { class: 'list' });
  const name = h('input', { required: true, maxLength: 120 });
  const dur = h('input', { type: 'number', required: true, min: 5, max: 480, value: 30 });
  const submit = h('button', { class: 'primary', type: 'submit' }, 'Adicionar');
  const cancel = h('button', { type: 'button', hidden: true, onclick: () => reset() }, 'Cancelar edição');

  function reset() {
    editing = null; name.value = ''; dur.value = 30; submit.textContent = 'Adicionar'; cancel.hidden = true;
  }

  const form = h('form', { class: 'row', onsubmit: safe(async e => {
    e.preventDefault();
    const body = { name: name.value.trim(), durationMinutes: Number(dur.value) };
    if (editing) await api('PUT', '/api/services/' + editing.id, body); else await api('POST', '/api/services', body);
    toast('Serviço salvo');
    reset();
    await load();
  }) }, field('Nome', name, 'grow'), field('Duração (min)', dur), submit, cancel);

  root.append(h('h2', {}, 'Serviços'), owner ? form : h('p', { class: 'muted' }, 'Somente o dono pode alterar serviços.'), listEl);

  async function load() {
    const items = await api('GET', '/api/services');
    listEl.replaceChildren(...(items.length ? items.map(s => h('div', { class: 'item' },
      h('div', { class: 'main' }, h('strong', {}, s.name), h('div', { class: 'muted' }, s.durationMinutes + ' min')),
      owner ? h('div', { class: 'actions' },
        btn('Editar', () => { editing = s; name.value = s.name; dur.value = s.durationMinutes; submit.textContent = 'Salvar'; cancel.hidden = false; name.focus(); }, 'small'),
        btn('Remover', async () => { await api('DELETE', '/api/services/' + s.id); toast('Serviço removido'); await load(); }, 'danger small',
          `Remover "${s.name}"? Consultas já marcadas são mantidas.`)) : null))
      : [h('div', { class: 'empty' }, 'Nenhum serviço cadastrado.')]));
  }
  await load();
};

// ---------- profissionais e horários de trabalho ----------

function hoursSummary(hours) {
  if (!hours.length) return 'Sem horários de trabalho definidos';
  const byDay = {};
  for (const w of hours) (byDay[w.dayOfWeek] = byDay[w.dayOfWeek] || []).push(`${w.startTime.slice(0, 5)}–${w.endTime.slice(0, 5)}`);
  return Object.keys(byDay).sort().map(d => `${DAYS[d - 1].slice(0, 3)} ${byDay[d].join(', ')}`).join(' · ');
}

views.profissionais = async root => {
  const owner = state.role === 'OWNER';
  let editing = null;
  let openId = null;
  let pros = [];
  const listEl = h('div', { class: 'list' });
  const name = h('input', { required: true, maxLength: 120 });
  const submit = h('button', { class: 'primary', type: 'submit' }, 'Adicionar');
  const cancel = h('button', { type: 'button', hidden: true, onclick: () => reset() }, 'Cancelar edição');

  function reset() { editing = null; name.value = ''; submit.textContent = 'Adicionar'; cancel.hidden = true; }

  const form = h('form', { class: 'row', onsubmit: safe(async e => {
    e.preventDefault();
    if (editing) await api('PUT', '/api/professionals/' + editing.id, { name: name.value.trim() });
    else await api('POST', '/api/professionals', { name: name.value.trim() });
    toast('Profissional salvo');
    reset();
    await load();
  }) }, field('Nome', name, 'grow'), submit, cancel);

  root.append(h('h2', {}, 'Profissionais'), owner ? form : h('p', { class: 'muted' }, 'Somente o dono pode alterar profissionais.'), listEl);

  function hoursEditor(p) {
    const data = {};
    for (let d = 1; d <= 7; d++) data[d] = [];
    for (const w of p.workingHours) data[w.dayOfWeek].push({ start: w.startTime.slice(0, 5), end: w.endTime.slice(0, 5) });
    const box = h('div');

    function draw() {
      box.replaceChildren(
        ...DAYS.map((label, i) => {
          const day = i + 1;
          return h('div', { class: 'hours-day' },
            h('span', { class: 'dname' }, label),
            ...data[day].map((w, idx) => h('span', { class: 'win' },
              h('input', { type: 'time', value: w.start, 'aria-label': `${label}: início`, onchange: e => { w.start = e.target.value; } }), 'às',
              h('input', { type: 'time', value: w.end, 'aria-label': `${label}: fim`, onchange: e => { w.end = e.target.value; } }),
              h('button', { type: 'button', class: 'small danger', 'aria-label': 'Remover janela', onclick: () => { data[day].splice(idx, 1); draw(); } }, '×'))),
            h('button', { type: 'button', class: 'small', onclick: () => { data[day].push({ start: '09:00', end: '12:00' }); draw(); } }, '+ janela'));
        }),
        h('div', { class: 'row', style: 'margin-top:12px' },
          btn('Copiar segunda para seg–sex', () => { for (let d = 2; d <= 5; d++) data[d] = data[1].map(w => ({ ...w })); draw(); }, 'small'),
          btn('Salvar horários', async () => {
            const hours = [];
            for (const d of Object.keys(data)) for (const w of data[d]) {
              if (!w.start || !w.end) throw new Error('Preencha início e fim de todas as janelas');
              hours.push({ dayOfWeek: Number(d), startTime: w.start, endTime: w.end });
            }
            await api('PUT', `/api/professionals/${p.id}/working-hours`, { hours });
            toast('Horários salvos');
            openId = null;
            await load();
          }, 'primary')));
    }
    draw();
    return box;
  }

  async function load() {
    pros = await api('GET', '/api/professionals');
    listEl.replaceChildren(...(pros.length ? pros.map(p => h('div', {},
      h('div', { class: 'item' },
        h('div', { class: 'main' }, h('strong', {}, p.name), h('div', { class: 'muted' }, hoursSummary(p.workingHours))),
        h('div', { class: 'actions' },
          owner ? btn(openId === p.id ? 'Fechar horários' : 'Horários', async () => { openId = openId === p.id ? null : p.id; await load(); }, 'small') : null,
          owner ? btn('Renomear', () => { editing = p; name.value = p.name; submit.textContent = 'Salvar'; cancel.hidden = false; name.focus(); }, 'small') : null,
          owner ? btn('Remover', async () => { await api('DELETE', '/api/professionals/' + p.id); toast('Profissional removido'); await load(); }, 'danger small',
            `Remover "${p.name}"? Consultas já marcadas são mantidas.`) : null)),
      openId === p.id ? h('div', { class: 'card' }, hoursEditor(p)) : null))
      : [h('div', { class: 'empty' }, 'Nenhum profissional cadastrado.')]));
  }
  await load();
};

// ---------- folgas e bloqueios ----------

views.folgas = async root => {
  const pros = await api('GET', '/api/professionals');
  if (!pros.length) {
    root.append(h('h2', {}, 'Folgas e bloqueios'), h('div', { class: 'empty' }, 'Cadastre um profissional primeiro.'));
    return;
  }
  const proName = id => (pros.find(p => p.id === id) || {}).name || '—';
  const today = todayInTz();
  const listEl = h('div', { class: 'list' });
  const fromIn = h('input', { type: 'date', value: today, onchange: safe(() => load()) });
  const toIn = h('input', { type: 'date', value: addDays(today, 60), onchange: safe(() => load()) });
  const filter = h('select', { onchange: safe(() => load()) }, h('option', { value: '' }, 'Todos'), pros.map(p => h('option', { value: p.id }, p.name)));

  const pro = h('select', { required: true }, pros.map(p => h('option', { value: p.id }, p.name)));
  const sDate = h('input', { type: 'date', required: true, value: today });
  const sTime = h('input', { type: 'time', required: true, value: '12:00' });
  const eDate = h('input', { type: 'date', required: true, value: today });
  const eTime = h('input', { type: 'time', required: true, value: '13:00' });
  const reason = h('input', { maxLength: 200, placeholder: 'Ex.: almoço, férias' });

  const form = h('form', { class: 'row', onsubmit: safe(async e => {
    e.preventDefault();
    const r = await api('POST', '/api/time-off', {
      professionalId: pro.value,
      startAt: instantFrom(sDate.value, sTime.value).toISOString(),
      endAt: instantFrom(eDate.value, eTime.value).toISOString(),
      reason: reason.value.trim() || null });
    if (r.conflictingAppointments > 0) {
      toast(`Bloqueio criado, mas há ${r.conflictingAppointments} consulta(s) agendada(s) nesse período. Elas não foram canceladas.`, true);
    } else toast('Bloqueio criado');
    reason.value = '';
    await load();
  }) }, field('Profissional', pro), field('Início', h('span', { class: 'row' }, sDate, sTime)),
  field('Fim', h('span', { class: 'row' }, eDate, eTime)), field('Motivo', reason, 'grow'), h('button', { class: 'primary', type: 'submit' }, 'Bloquear'));

  root.append(h('h2', {}, 'Folgas e bloqueios'),
    h('p', { class: 'muted' }, `Horários no fuso da clínica (${tz()}). Horários bloqueados somem da página pública.`),
    h('div', { class: 'card' }, h('h3', {}, 'Novo bloqueio'), form),
    h('div', { class: 'toolbar' }, h('span', {}, 'Ver de'), fromIn, h('span', {}, 'até'), toIn, filter), listEl);

  async function load() {
    const q = new URLSearchParams({ from: dayStart(fromIn.value).toISOString(), to: dayStart(addDays(toIn.value, 1)).toISOString() });
    if (filter.value) q.set('professionalId', filter.value);
    const items = await api('GET', '/api/time-off?' + q);
    listEl.replaceChildren(...(items.length ? items.map(t => h('div', { class: 'item' },
      h('div', { class: 'main' }, h('strong', {}, `${fmtDateTime(t.startAt)} → ${fmtDateTime(t.endAt)}`),
        h('div', { class: 'muted' }, [proName(t.professionalId), t.reason].filter(Boolean).join(' · ')),
        t.conflictingAppointments > 0 ? h('div', { class: 'err' }, `${t.conflictingAppointments} consulta(s) agendada(s) neste período`) : null),
      btn('Remover', async () => { await api('DELETE', '/api/time-off/' + t.id); toast('Bloqueio removido'); await load(); }, 'danger small', 'Remover este bloqueio?')))
      : [h('div', { class: 'empty' }, 'Nenhum bloqueio neste período.')]));
  }
  await load();
};

// ---------- equipe (dono) ----------

views.equipe = async root => {
  const listEl = h('div', { class: 'list' });
  const email = h('input', { type: 'email', required: true, maxLength: 254, autocomplete: 'off' });
  const pass = h('input', { type: 'password', required: true, minLength: 8, maxLength: 72, autocomplete: 'new-password' });
  const form = h('form', { class: 'row', onsubmit: safe(async e => {
    e.preventDefault();
    await api('POST', '/api/users', { email: email.value, password: pass.value });
    toast('Atendente criado');
    email.value = ''; pass.value = '';
    await load();
  }) }, field('E-mail do atendente', email, 'grow'), field('Senha (mín. 8)', pass), h('button', { class: 'primary', type: 'submit' }, 'Criar atendente'));

  root.append(h('h2', {}, 'Equipe'),
    h('p', { class: 'muted' }, 'Atendentes veem a agenda, cancelam e concluem consultas e gerenciam bloqueios. Não alteram serviços, profissionais nem equipe.'),
    h('div', { class: 'card' }, form), listEl);

  async function load() {
    const users = await api('GET', '/api/users');
    listEl.replaceChildren(...users.map(u => h('div', { class: 'item' },
      h('div', { class: 'main' }, h('strong', {}, u.email), h('div', { class: 'muted' }, u.role === 'OWNER' ? 'Dono' : 'Atendente')),
      u.role === 'ATTENDANT' ? btn('Remover', async () => { await api('DELETE', '/api/users/' + u.id); toast('Atendente removido'); await load(); },
        'danger small', `Remover ${u.email}? O acesso por novo login é bloqueado; um login já aberto vale até expirar.`) : null)));
  }
  await load();
};

boot();
