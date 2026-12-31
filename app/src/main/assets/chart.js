// The graph: its style, how often it adds a point, and which figure it shows.
// The page script holds the data and calls renderChart().
"use strict";

const CHART = {
  style: {line: "Line", area: "Area", steps: "Steps", bars: "Bars", candles: "Candles"},
  every: {change: "Every transaction", day: "Every day", week: "Every week", month: "Every month", year: "Every year"},
  show: {both: "Net worth and pocket", nw: "Net worth", bal: "Pocket balance", inv: "Items value"},
};
const CHART_DEFAULT = {style: "line", every: "day", show: "both"};
const SERIES = {
  nw: {name: "Net worth", color: "var(--s1)", of: p => r2(p.bal + p.inv)},
  bal: {name: "Pocket", color: "var(--s2)", of: p => p.bal},
  inv: {name: "Items", color: "var(--s1)", of: p => p.inv},
};

function chartOptions() {
  const o = {};
  for (const k in CHART) o[k] = Object.hasOwn(CHART[k], state.chart?.[k] ?? "") ? state.chart[k] : CHART_DEFAULT[k];
  if (o.style === "candles" && o.show === "both") o.show = "nw"; // a candle shows one figure
  return o;
}

// The first day of the day, week (from Monday), month or year holding "day",
// moved on by n of them.
function periodStart(day, every, n = 0) {
  const d = new Date(day + "T12:00"); // midday, so a clock change cannot move the date
  if (every === "week") d.setDate(d.getDate() - (d.getDay() + 6) % 7 + 7 * n);
  else if (every === "month") d.setFullYear(d.getFullYear(), d.getMonth() + n, 1);
  else if (every === "year") d.setFullYear(d.getFullYear() + n, 0, 1);
  else d.setDate(d.getDate() + n);
  return [d.getFullYear(), d.getMonth() + 1, d.getDate()].map(v => String(v).padStart(2, "0")).join("-");
}

// One entry for each step along the graph. A quiet period keeps the last value.
function periods(history, every) {
  if (every === "change") return history.map(p => ({day: p.d, t: p.t, points: [p], end: p}));
  const h = [...history].sort((a, b) => a.d.localeCompare(b.d)), out = [];
  if (!h.length) return out;
  const last = h[h.length - 1].d > today() ? h[h.length - 1].d : today();
  let i = 0, end = h[0];
  for (let day = periodStart(h[0].d, every); day <= last; day = periodStart(day, every, 1)) {
    const next = periodStart(day, every, 1), points = [];
    while (i < h.length && h[i].d < next) points.push(h[i++]);
    if (points.length) end = points[points.length - 1];
    out.push({day, points, end});
  }
  return out;
}

// Open, high, low and close. Each period opens where the one before closed.
function candlesOf(list, of) {
  let before = list.length ? of(list[0].points[0] || list[0].end) : 0;
  return list.map(p => {
    const values = [before, ...p.points.map(of)];
    const c = {open: before, high: Math.max(...values), low: Math.min(...values), close: of(p.end)};
    before = c.close;
    return c;
  });
}

function periodName(p, every, long) {
  const d = new Date(p.day + "T12:00"), f = o => d.toLocaleDateString("en-GB", o);
  if (every === "year") return String(d.getFullYear());
  if (every === "month") return f({month: "short", year: "numeric"});
  const day = f(long ? {day: "numeric", month: "short", year: "numeric"} : {day: "numeric", month: "short"});
  if (every === "week") return long ? "Week of " + day : day;
  if (every === "change" && long && Number.isFinite(p.t))
    return day + ", " + new Date(p.t).toLocaleTimeString("en-GB", {hour: "2-digit", minute: "2-digit"});
  return day;
}

function chartTable(all, ohlc, o) {
  const head = ohlc ? ["Open", "High", "Low", "Close"] : ["Pocket balance", "Items value", "Net worth"];
  const rows = all.map((p, i) => [periodName(p, o.every, true), ohlc
    ? [ohlc[i].open, ohlc[i].high, ohlc[i].low, ohlc[i].close]
    : [p.end.bal, p.end.inv, SERIES.nw.of(p.end)]]).reverse().slice(0, 500);
  $("chart-table").innerHTML = `<table><thead><tr><th>Date</th>${head.map(h => `<th class="num">${h}</th>`).join("")}</tr></thead><tbody>` +
    rows.map(([name, values]) => `<tr><td>${name}</td>${values.map(v => `<td class="num">${money(v)}</td>`).join("")}</tr>`).join("") + `</tbody></table>`;
  $("chart-note").textContent = [ohlc ? `These figures are for ${SERIES[o.show].name.toLowerCase()}.` : "",
    all.length > 500 ? "Showing the latest 500 rows." : ""].filter(Boolean).join(" ");
}

function renderChart() {
  const o = chartOptions(), candles = o.style === "candles", columns = o.style === "bars", bands = candles || columns;
  const box = $("chart");
  for (const k in CHART) $("c-" + k).value = o[k];
  $("c-show").querySelector('[value="both"]').disabled = candles;
  $("toggle").textContent = showTable ? "Show chart" : "Show table";
  box.hidden = showTable; $("chart-table").hidden = !showTable;

  const keys = o.show === "both" ? ["nw", "bal"] : [o.show];
  const all = periods(state.history, o.every);
  const ohlc = candles ? candlesOf(all, SERIES[o.show].of) : null;
  $("chart-legend").innerHTML = candles
    ? `<span>${SERIES[o.show].name}</span><span><i class="candle"></i>Up</span><span><i class="candle down"></i>Down</span>`
    : keys.map(k => `<span><i class="key" style="background:${SERIES[k].color}"></i>${SERIES[k].name}</span>`).join("");

  if (showTable) return chartTable(all, ohlc, o);
  $("chart-table").innerHTML = "";
  if (!all.length) {
    box.innerHTML = `<div class="empty">Your chart starts with your first entry.</div>`;
    $("chart-note").textContent = "";
    return;
  }

  const W = box.clientWidth || 600, H = 240, T = 12, B = 26, R = bands ? 10 : 74;
  // Bars and candles each need some width, so only the latest that fit are drawn.
  const fit = bands ? Math.max(6, Math.floor((W - 70) / (columns ? 6 * keys.length + 4 : 10))) : Infinity;
  const first = Math.max(0, all.length - fit), list = all.slice(first), n = list.length, sticks = ohlc?.slice(first);
  const values = candles ? sticks.flatMap(c => [c.high, c.low]) : list.flatMap(p => keys.map(k => SERIES[k].of(p.end)));

  let low = 0, high = Math.max(1, ...values);
  if (candles) { // zoomed in, or small changes would be too thin to see
    const min = Math.min(...values), pad = (high - min) * .1 || high * .05;
    low = Math.max(0, min - pad); high += pad;
  }
  const raw = (high - low) / 4, mag = 10 ** Math.floor(Math.log10(raw));
  const step = [1, 2, 2.5, 5, 10].map(m => m * mag).find(s => s >= raw);
  const bottom = Math.floor(low / step) * step, top = Math.ceil(high / step) * step;
  const ticks = [];
  for (let v = bottom; v <= top + step / 2; v += step) ticks.push(r2(v));
  const tickName = v => step < top / 100 ? money(v) : short(v); // short forms would repeat
  const L = Math.max(46, 12 + 7 * Math.max(...ticks.map(v => tickName(v).length)));

  const wide = W - L - R, slot = bands ? wide / n : wide / Math.max(1, n - 1);
  const X = i => bands ? L + slot * (i + .5) : n === 1 ? L + wide / 2 : L + slot * i;
  const Y = v => T + (1 - (v - bottom) / (top - bottom)) * (H - T - B);

  let s = "";
  for (const v of ticks)
    s += `<line x1="${L}" x2="${W - R}" y1="${Y(v)}" y2="${Y(v)}" stroke="var(--line)"/><text x="${L - 8}" y="${Y(v) + 4}" text-anchor="end">${tickName(v)}</text>`;
  const apart = Math.max(1, Math.ceil((o.every === "month" ? 68 : 56) / slot));
  let shown = "";
  for (let i = n - 1; i >= 0; i -= apart) { // count back from the newest so it is always named
    const name = periodName(list[i], o.every);
    if (name !== shown) s += `<text x="${X(i)}" y="${H - 6}" text-anchor="middle">${name}</text>`;
    shown = name;
  }

  if (candles) {
    const w = Math.max(3, Math.min(18, slot * .64));
    sticks.forEach((c, i) => {
      const x = X(i), up = c.close > c.open, color = up ? "var(--good)" : c.close < c.open ? "var(--bad)" : "var(--muted)";
      const y = Y(Math.max(c.open, c.close)), h = Math.max(1.5, Y(Math.min(c.open, c.close)) - y);
      s += `<g class="stick ${up ? "up" : c.close < c.open ? "down" : "flat"}" stroke="${color}" stroke-width="1.5">
        <line x1="${x}" x2="${x}" y1="${Y(c.high)}" y2="${y}"/><line x1="${x}" x2="${x}" y1="${y + h}" y2="${Math.max(y + h, Y(c.low))}"/>
        <rect x="${x - w / 2}" y="${y}" width="${w}" height="${h}" fill="${up ? "none" : color}"/></g>`;
    });
  } else if (columns) {
    const w = Math.max(3, Math.min(22, slot * .74 / keys.length));
    list.forEach((p, i) => keys.forEach((k, j) => {
      const v = SERIES[k].of(p.end);
      s += `<rect class="bar" x="${X(i) - w * keys.length / 2 + w * j}" y="${Y(v)}" width="${w - 1}" height="${Y(0) - Y(v)}" fill="${SERIES[k].color}"/>`;
    }));
  } else {
    for (const k of keys) {
      const points = list.map((p, i) => [X(i), Y(SERIES[k].of(p.end))]), color = SERIES[k].color;
      const path = o.style === "steps"
        ? points.map(([x, y], i) => i ? `H${x}V${y}` : `M${x} ${y}`).join("")
        : "M" + points.map(p => p.join(" ")).join("L");
      if (o.style === "area" && n > 1) s += `<path class="fill" d="${path}V${Y(0)}H${points[0][0]}Z" fill="${color}" opacity=".2"/>`;
      s += `<path class="trace" d="${path}" fill="none" stroke="${color}" stroke-width="2" stroke-linejoin="round"/>`;
      const [x, y] = points[n - 1]; // the larger dot goes underneath, so both show when equal
      s += `<circle cx="${x}" cy="${y}" r="${k === "nw" ? 6 : 4}" fill="${color}" stroke="var(--card)" stroke-width="2"/>`;
    }
    const ends = keys.map(k => Y(SERIES[k].of(list[n - 1].end)));
    if (ends.length === 2 && ends[1] - ends[0] < 15) { const mid = (ends[0] + ends[1]) / 2; ends[0] = mid - 8; ends[1] = mid + 8; }
    keys.forEach((k, i) => s += `<text x="${X(n - 1) + 11}" y="${ends[i] + 4}">${SERIES[k].name}</text>`);
  }
  s += `<line id="cross" y1="${T}" y2="${H - B}" stroke="var(--muted)" stroke-dasharray="3 3" visibility="hidden"/>`;
  s += `<rect x="0" y="0" width="${W}" height="${H}" fill="transparent"/>`;
  box.innerHTML = `<svg viewBox="0 0 ${W} ${H}" height="${H}" role="img" aria-label="${CHART.style[o.style]} graph of ${CHART.show[o.show].toLowerCase()}, ${CHART.every[o.every].toLowerCase()}">${s}</svg><div id="tip"></div>`;

  const units = {change: "transactions", day: "days", week: "weeks", month: "months", year: "years"}[o.every];
  $("chart-note").textContent = [
    first ? `Showing the latest ${n} of ${all.length} ${units}.` : "",
    n === 1 ? "Only one point so far." + (o.every !== "change" && state.history.length > 1 ? " Choose Every transaction to see each change." : "") : "",
    candles ? "Hollow candles went up and solid ones went down. The scale does not start at zero." : "",
  ].filter(Boolean).join(" ");

  const svg = box.querySelector("svg"), tip = $("tip"), cross = svg.querySelector("#cross");
  svg.onpointermove = e => {
    const r = svg.getBoundingClientRect(), at = (e.clientX - r.left) * W / r.width;
    const i = Math.max(0, Math.min(n - 1, Math.round((at - L) / slot - (bands ? .5 : 0))));
    const lines = candles
      ? [["Open", sticks[i].open], ["High", sticks[i].high], ["Low", sticks[i].low], ["Close", sticks[i].close]].map(([a, v]) => `${a} ${money(v)}`)
      : keys.map(k => `<i class="key" style="background:${SERIES[k].color}"></i>${SERIES[k].name} ${money(SERIES[k].of(list[i].end))}`);
    tip.innerHTML = `<b>${periodName(list[i], o.every, true)}</b><br>${lines.join("<br>")}`;
    cross.setAttribute("x1", X(i)); cross.setAttribute("x2", X(i)); cross.setAttribute("visibility", "visible");
    tip.style.display = "block";
    tip.style.left = Math.max(0, X(i) + 12 + tip.offsetWidth > box.clientWidth ? X(i) - 12 - tip.offsetWidth : X(i) + 12) + "px";
    tip.style.top = "20px";
  };
  svg.onpointerleave = () => { tip.style.display = "none"; cross.setAttribute("visibility", "hidden"); };
}
