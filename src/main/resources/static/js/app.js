/* LogLens front-end: talks to the Spring Boot REST API and renders the dashboard. */
const $ = s => document.querySelector(s);
const state = { fileId: null, level: '', q: '', page: 0, charts: {} };

// ---------- helpers
const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const fmt = n => Number(n).toLocaleString();
function toast(msg, err) {
  const t = $('#toast'); t.textContent = msg; t.className = 'toast show' + (err ? ' err' : '');
  clearTimeout(toast.h); toast.h = setTimeout(() => t.className = 'toast', 3800);
}
async function api(url, opts) {
  const r = await fetch(url, opts);
  if (!r.ok) {
    let m = 'Request failed (' + r.status + ')';
    try { m = (await r.json()).error || m; } catch (_) {}
    throw new Error(m);
  }
  return r.status === 204 ? null : r.json();
}
const busy = on => $('#busy').hidden = !on;
function countUp(el, to) {
  const t0 = performance.now(), d = 900;
  (function step(t) {
    const p = Math.min((t - t0) / d, 1), e = 1 - Math.pow(1 - p, 3);
    el.textContent = fmt(Math.round(to * e));
    if (p < 1) requestAnimationFrame(step);
  })(t0);
}

// ---------- upload
async function send(promise) {
  busy(true);
  try { const f = await promise; await refreshFiles(f.id); toast('Analysis ready: ' + f.name); }
  catch (e) { toast(e.message, true); }
  finally { busy(false); }
}
function uploadFile(file) {
  if (!file) return;
  const fd = new FormData(); fd.append('file', file);
  send(api('/api/files', { method: 'POST', body: fd }));
}
$('#uploadBtn').onclick = () => $('#fileInput').click();
$('#fileInput').onchange = e => { uploadFile(e.target.files[0]); e.target.value = ''; };
const drop = $('#drop');
drop.onclick = () => $('#fileInput').click();
drop.onkeydown = e => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); $('#fileInput').click(); } };
['dragenter', 'dragover'].forEach(ev => addEventListener(ev, e => { e.preventDefault(); drop.classList.add('over'); }));
['dragleave', 'drop'].forEach(ev => addEventListener(ev, e => { e.preventDefault(); drop.classList.remove('over'); }));
addEventListener('drop', e => uploadFile(e.dataTransfer.files[0]));
document.querySelectorAll('[data-sample]').forEach(b =>
  b.onclick = () => send(api('/api/samples/' + b.dataset.sample, { method: 'POST' })));

// ---------- file list
async function refreshFiles(select) {
  const files = await api('/api/files');
  const sel = $('#fileSelect');
  sel.innerHTML = files.map(f => `<option value="${f.id}">${esc(f.name)}</option>`).join('');
  const has = files.length > 0;
  sel.hidden = $('#deleteBtn').hidden = !has;
  $('#landing').hidden = has && select !== null;
  if (!has) { $('#dash').hidden = true; $('#landing').hidden = false; state.fileId = null; return; }
  const id = select ?? state.fileId ?? files[0].id;
  sel.value = files.some(f => f.id == id) ? id : files[0].id;
  await openFile(+sel.value);
}
$('#fileSelect').onchange = e => openFile(+e.target.value);
$('#deleteBtn').onclick = async () => {
  if (!state.fileId || !confirm('Delete this log file and its analysis?')) return;
  try { await api('/api/files/' + state.fileId, { method: 'DELETE' }); state.fileId = null; await refreshFiles(null); toast('File deleted'); }
  catch (e) { toast(e.message, true); }
};

// ---------- dashboard
async function openFile(id) {
  state.fileId = id; state.level = ''; state.q = ''; state.page = 0;
  $('#search').value = '';
  document.querySelectorAll('.chip').forEach(c => c.classList.toggle('on', c.dataset.level === ''));
  const a = await api(`/api/files/${id}/analysis`);
  $('#landing').hidden = true; $('#dash').hidden = false;
  render(a); loadRows();
  scrollTo({ top: 0, behavior: 'smooth' });
}

function bars(sel, list, emptyMsg) {
  const el = $(sel);
  if (!list.length) { el.innerHTML = `<li class="empty">${emptyMsg}</li>`; return; }
  const max = Math.max(...list.map(x => x.count));
  el.innerHTML = list.map(x => `<li><span class="k" title="${esc(x.key)}">${esc(x.key)}</span><b>${fmt(x.count)}</b>
    <span class="bar"><i data-w="${(x.count / max * 100).toFixed(1)}"></i></span></li>`).join('');
  requestAnimationFrame(() => requestAnimationFrame(() => el.querySelectorAll('i').forEach(i => i.style.width = i.dataset.w + '%')));
}

function render(a) {
  $('#fileName').textContent = a.file.name;
  $('#fileMeta').textContent = `${a.file.format} · ${fmt(a.file.parsedLines)} of ${fmt(a.file.totalLines)} lines parsed`;
  countUp($('#kTotal'), a.total); countUp($('#kErrors'), a.errors); countUp($('#kWarn'), a.warnings);
  $('#kRange').textContent = a.firstTime.replace('T', ' ') + '  →  ' + a.lastTime.replace('T', ' ');
  $('#kRate').textContent = a.errorRate + '% of all entries';

  // health ring
  const col = a.healthScore >= 85 ? '#3df5b0' : a.healthScore >= 60 ? '#ffc857' : '#ff5d9e';
  const ring = $('#ringFg'); ring.style.stroke = col; ring.style.color = col;
  ring.style.strokeDasharray = '0 100';
  requestAnimationFrame(() => requestAnimationFrame(() => ring.style.strokeDasharray = a.healthScore + ' 100'));
  countUp($('#healthScore'), a.healthScore); $('#healthLabel').textContent = a.healthLabel;

  // anomalies
  $('#anomalies').innerHTML = a.anomalies.length
    ? a.anomalies.map(x => `<li><i class="dot ${x.severity}"></i><div><strong>${esc(x.title)}</strong><small>${esc(x.detail)}</small></div></li>`).join('')
    : '<li class="all-clear">No unusual spikes or suspicious traffic found in this file.</li>';

  bars('#topErrors', a.topErrors, 'No errors in this file.');
  bars('#topSources', a.topSources, 'This format has no component names.');
  bars('#topIps', a.topIps, 'No client IPs in this format.');
  bars('#topPaths', a.topPaths, 'No request paths in this format.');
  bars('#topStatus', a.statusCodes, 'No HTTP status codes in this format.');
  const web = a.topIps.length > 0;
  $('#cSources').hidden = a.topSources.length === 0;
  ['#cIps', '#cPaths', '#cStatus'].forEach(s => $(s).hidden = !web);

  charts(a);
}

function charts(a) {
  Chart.defaults.color = '#8e97c0'; Chart.defaults.font.family = 'Space Grotesk, system-ui, sans-serif';
  Object.values(state.charts).forEach(c => c.destroy());
  const grid = { color: 'rgba(255,255,255,.06)' };
  $('#bucketNote').textContent = 'One point per ' + a.bucket.replace(/s$/, '');

  const tctx = $('#timeChart').getContext('2d');
  const gradient = (c1, c2) => { const g = tctx.createLinearGradient(0, 0, 0, 300); g.addColorStop(0, c1); g.addColorStop(1, c2); return g; };
  state.charts.time = new Chart(tctx, {
    type: 'line',
    data: {
      labels: a.timeline.map(p => p.time.replace('T', ' ').slice(5, 16)),
      datasets: [
        { label: 'All entries', data: a.timeline.map(p => p.total), borderColor: '#38e8ff', backgroundColor: gradient('#38e8ff44', '#38e8ff00'), fill: true, tension: .35, pointRadius: 0, borderWidth: 2 },
        { label: 'Errors', data: a.timeline.map(p => p.errors), borderColor: '#ff5d9e', backgroundColor: gradient('#ff5d9e55', '#ff5d9e00'), fill: true, tension: .35, pointRadius: 0, borderWidth: 2 },
        { label: 'Warnings', data: a.timeline.map(p => p.warnings), borderColor: '#ffc857', tension: .35, pointRadius: 0, borderWidth: 1.5, borderDash: [5, 4] }
      ]
    },
    options: {
      maintainAspectRatio: false, interaction: { mode: 'index', intersect: false },
      plugins: { legend: { labels: { usePointStyle: true, boxWidth: 8 } } },
      scales: { x: { grid: { display: false }, ticks: { maxTicksLimit: 8 } }, y: { grid, beginAtZero: true } }
    }
  });

  const lv = Object.entries(a.levels).filter(([, v]) => v > 0);
  const colors = { TRACE: '#5b6390', DEBUG: '#8e97c0', INFO: '#38e8ff', WARN: '#ffc857', ERROR: '#ff5d9e', FATAL: '#c026d3' };
  state.charts.level = new Chart($('#levelChart'), {
    type: 'doughnut',
    data: { labels: lv.map(([k]) => k), datasets: [{ data: lv.map(([, v]) => v), backgroundColor: lv.map(([k]) => colors[k]), borderColor: '#0a0c22', borderWidth: 3, hoverOffset: 8 }] },
    options: { maintainAspectRatio: false, cutout: '68%', plugins: { legend: { position: 'bottom', labels: { usePointStyle: true, boxWidth: 8 } } } }
  });
}

// ---------- explorer
async function loadRows() {
  if (!state.fileId) return;
  const qs = new URLSearchParams({ level: state.level, q: state.q, page: state.page, size: 25 });
  try {
    const r = await api(`/api/files/${state.fileId}/logs?${qs}`);
    const rx = state.q ? new RegExp('(' + state.q.replace(/[.*+?^${}()|[\]\\]/g, '\\$&') + ')', 'gi') : null;
    $('#rows').innerHTML = r.content.length ? r.content.map(e => {
      let m = esc(e.message);
      if (rx) m = m.replace(rx, '<mark>$1</mark>');
      return `<tr><td class="mono muted">${e.lineNumber}</td><td class="mono">${esc(e.timestamp.replace('T', ' '))}</td>
        <td><span class="lvl ${e.level}">${e.level}</span></td><td class="src" title="${esc(e.source || e.ip || '')}">${esc(e.source || e.ip || '–')}</td>
        <td class="msg clamp" title="Click to expand">${m}</td></tr>`;
    }).join('') : '<tr><td colspan="5" class="empty" style="padding:26px">No entries match this filter. Try a different level or search term.</td></tr>';
    $('#pageInfo').textContent = `${fmt(r.total)} entries · page ${r.pages ? r.page + 1 : 0} of ${r.pages}`;
    $('#prev').disabled = r.page <= 0; $('#next').disabled = r.page + 1 >= r.pages;
    document.querySelectorAll('td.msg').forEach(td => td.onclick = () => td.classList.toggle('clamp'));
    $('#exportBtn').href = `/api/files/${state.fileId}/export?` + new URLSearchParams({ level: state.level, q: state.q });
  } catch (e) { toast(e.message, true); }
}
document.querySelectorAll('.chip').forEach(c => c.onclick = () => {
  document.querySelectorAll('.chip').forEach(x => x.classList.remove('on')); c.classList.add('on');
  state.level = c.dataset.level; state.page = 0; loadRows();
});
let deb; $('#search').oninput = e => { clearTimeout(deb); deb = setTimeout(() => { state.q = e.target.value.trim(); state.page = 0; loadRows(); }, 300); };
$('#prev').onclick = () => { state.page--; loadRows(); };
$('#next').onclick = () => { state.page++; loadRows(); };

// ---------- start
refreshFiles().catch(e => toast(e.message, true));
