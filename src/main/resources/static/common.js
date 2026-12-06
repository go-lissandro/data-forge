// Funções compartilhadas pelos painéis do Data Forge.
const PHASE_COLORS = { BEAR: '#e5534b', ACUMULACAO: '#c69026', BULL_INICIAL: '#6cb6ff', BULL: '#57ab5a', EUFORIA: '#d56bdb' };
const PHASE_LABELS = { BEAR: 'Bear', ACUMULACAO: 'Acumulação', BULL_INICIAL: 'Bull inicial', BULL: 'Bull', EUFORIA: 'Euforia' };
const money = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'USD', maximumSignificantDigits: 6 });
const SVG_NS = 'http://www.w3.org/2000/svg';

function el(tag, attrs = {}, text) {
  const e = document.createElement(tag);
  Object.entries(attrs).forEach(([k, v]) => e.setAttribute(k, v));
  if (text !== undefined) e.textContent = text;
  return e;
}

function svgEl(tag, attrs = {}) {
  const e = document.createElementNS(SVG_NS, tag);
  Object.entries(attrs).forEach(([k, v]) => e.setAttribute(k, v));
  return e;
}

function coinName(id) {
  const name = id.replace(/-\d+$/, '').replace(/-/g, ' ');
  return name.charAt(0).toUpperCase() + name.slice(1);
}

function fmtDate(iso) {
  return new Date(iso + 'T00:00:00').toLocaleDateString('pt-BR');
}

function fmtPct(v, digits = 1) {
  return v === null || v === undefined ? '–' : `${v > 0 ? '+' : ''}${v.toFixed(digits).replace('.', ',')}%`;
}

async function getJson(url) {
  const r = await fetch(url);
  if (!r.ok) throw new Error(`${url}: HTTP ${r.status}`);
  return r.json();
}

/** Linha simples, sem eixos (cartões). */
function sparkline(values, color, height = 60) {
  const w = 300, h = height, min = Math.min(...values), max = Math.max(...values);
  const pts = values.map((v, i) => `${(i / (values.length - 1)) * w},${h - 4 - ((v - min) / (max - min || 1)) * (h - 8)}`);
  const svg = svgEl('svg', { viewBox: `0 0 ${w} ${h}`, preserveAspectRatio: 'none', class: 'spark', style: `height:${h}px` });
  svg.appendChild(svgEl('polyline', { points: pts.join(' '), fill: 'none', stroke: color, 'stroke-width': 2, 'vector-effect': 'non-scaling-stroke' }));
  return svg;
}

/**
 * Gráfico de linha com eixo de datas, em que cada trecho é colorido pela fase do dia.
 * points: [{date, value, phase}] · opts: {height, log, yTicks, yFormat, bands}
 */
function phaseChart(points, opts = {}) {
  const W = 1000, H = opts.height || 220, padL = 52, padR = 10, padT = 10, padB = 24;
  const tf = opts.log ? Math.log10 : (v) => v;
  const vals = points.map(p => tf(p.value));
  const min = opts.min !== undefined ? tf(opts.min) : Math.min(...vals);
  const max = opts.max !== undefined ? tf(opts.max) : Math.max(...vals);
  const x = (i) => padL + (i / (points.length - 1)) * (W - padL - padR);
  const y = (v) => padT + (1 - (tf(v) - min) / (max - min || 1)) * (H - padT - padB);
  const svg = svgEl('svg', { viewBox: `0 0 ${W} ${H}`, class: 'chart', role: 'img' });

  (opts.bands || []).forEach(b => svg.appendChild(svgEl('rect', {
    x: padL, width: W - padL - padR, y: y(b.to), height: Math.max(0, y(b.from) - y(b.to)), fill: b.color, opacity: 0.08 })));

  const ticks = opts.yTicks || [];
  ticks.forEach(t => {
    if (tf(t) < min || tf(t) > max) return;
    svg.appendChild(svgEl('line', { x1: padL, x2: W - padR, y1: y(t), y2: y(t), stroke: '#262a33' }));
    const label = svgEl('text', { x: padL - 6, y: y(t) + 4, 'text-anchor': 'end' });
    label.textContent = (opts.yFormat || String)(t);
    svg.appendChild(label);
  });

  // eixo de datas: anos para séries longas, ~6 datas para séries curtas
  const step = Math.ceil(points.length / 6);
  let lastYear = points[0].date.slice(0, 4);
  points.forEach((p, i) => {
    const year = p.date.slice(0, 4);
    let text = null;
    if (points.length > 400) {
      if (year !== lastYear) text = year;
    } else if (i % step === 0) {
      text = fmtDate(p.date).slice(0, 5) + '/' + year.slice(2);
    }
    lastYear = year;
    if (!text) return;
    const label = svgEl('text', { x: x(i), y: H - 6, 'text-anchor': i === 0 ? 'start' : 'middle' });
    label.textContent = text;
    svg.appendChild(label);
  });

  let start = 0;
  for (let i = 1; i <= points.length; i++) {
    if (i === points.length || points[i].phase !== points[start].phase) {
      const seg = points.slice(start, Math.min(i + 1, points.length)).map((p, k) => `${x(start + k)},${y(p.value)}`);
      svg.appendChild(svgEl('polyline', { points: seg.join(' '), fill: 'none',
        stroke: points[start].phase ? PHASE_COLORS[points[start].phase] : (opts.color || '#8b92a0'),
        'stroke-width': 1.6, 'vector-effect': 'non-scaling-stroke' }));
      start = i;
    }
  }
  return svg;
}

function phaseLegend() {
  const div = el('div', { class: 'legend' });
  Object.entries(PHASE_LABELS).forEach(([k, label]) => {
    const s = el('span');
    s.appendChild(el('i', { style: `background:${PHASE_COLORS[k]}` }));
    s.appendChild(document.createTextNode(label));
    div.appendChild(s);
  });
  return div;
}

function phaseOfScore(score) {
  return score < 30 ? 'BEAR' : score < 50 ? 'ACUMULACAO' : score < 70 ? 'BULL_INICIAL' : 'BULL';
}
