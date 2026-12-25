const $ = (id) => document.getElementById(id);
const key = "servicedesk";
const host = /(^|\.)carlosrcardoza\.uk$/.test(location.hostname);
function preference() {
  return host
    ? document.cookie.split("; ").includes("cc_lang=es")
    : localStorage.getItem("cc_lang") === "es";
}
let es = preference();
const t = (en, sp) => (es ? sp : en);
const esc = (x) =>
  String(x)
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;");
const money = (n) =>
  new Intl.NumberFormat(es ? "es-US" : "en-US", {
    style: "currency",
    currency: "USD",
  }).format(n / 100);
const btn = (action, label, value = "", alt = false) =>
  `<button type="button" data-action="${action}" data-id="${esc(value)}" class="${alt ? "alt" : ""}">${label}</button>`;
const notice = (text) => ($("notice").textContent = text);
function show() {
  document.documentElement.lang = es ? "es" : "en";
  $("lang").textContent = t("Español", "English");
  $("tag").textContent = t("Field service", "Servicio técnico");
  $("intro").textContent = t(
    "Schedule technicians and invoice jobs in separate workspaces.",
    "Asigna técnicos y factura servicios en espacios separados.",
  );
  $("note").textContent = t(
    "Portfolio demo · Use fictional data only.",
    "Demo del portafolio · Usa solo datos ficticios.",
  );
  notice("");
  const drafts = [...document.querySelectorAll("input,select")]
    .filter((e) => e.id && e.type !== "file")
    .map((e) => [e.id, e.value]);
  render();
  for (const [id, value] of drafts) if ($(id)) $(id).value = value;
}
$("lang").onclick = () => {
  es = !es;
  const lang = t("en", "es");
  if (host)
    document.cookie =
      "cc_lang=" +
      lang +
      "; Domain=carlosrcardoza.uk; Path=/; Max-Age=31536000; Secure; SameSite=Lax";
  else localStorage.setItem("cc_lang", lang);
  show();
};
window.addEventListener("focus", () => {
  if (es !== preference()) {
    es = preference();
    show();
  }
});
function failure() {
  notice(
    t(
      "Could not complete this action. Check inputs or try again later.",
      "No se pudo completar la acción. Revisa los datos o vuelve a intentarlo.",
    ),
  );
}
$("stage").addEventListener("click", async (e) => {
  const b = e.target.closest("[data-action]");
  if (!b) return;
  notice("");
  try {
    await action(b.dataset.action, b.dataset.id);
  } catch {
    failure();
  }
});
$("stage").addEventListener("submit", async (e) => {
  e.preventDefault();
  notice("");
  const b = e.target.querySelector("button:not([type=button])");
  if (b) b.disabled = true;
  try {
    await action(e.target.dataset.form, new FormData(e.target));
  } catch {
    failure();
  } finally {
    if (b) b.disabled = false;
  }
});
async function api(token, method = "GET", value, offset = 0) {
  const response = await fetch("events", {
    method,
    headers: { "X-Room": token, "X-Offset": String(offset) },
    body: JSON.stringify(value),
  });
  if (!response.ok) throw Error("Room unavailable");
  const body = await response.text();
  return body
    .trim()
    .split("\n")
    .filter(Boolean)
    .map((line) => JSON.parse(line));
}
const companies = ["North", "South"];
const tokens = companies.map((c) => {
  const k = key + c;
  if (!sessionStorage[k]) sessionStorage[k] = crypto.randomUUID();
  return sessionStorage[k];
});
let org = 0,
  jobs = [],
  version = 0;
let loading = true;
async function refresh() {
  loading = true;
  render();
  try {
    await loadWorkspace();
  } finally {
    loading = false;
    render();
  }
}
async function loadWorkspace() {
  const seq = ++version;
  const rows = await api(tokens[org]);
  if (version !== seq) return;
  jobs = rows
    .filter((r) => r.kind === "visit")
    .map((j) => ({
      ...j,
      done: rows.some((r) => r.kind === "done" && r.id === j.id),
    }));
}
function render() {
  if (loading) {
    $("stage").textContent = t("Loading workspace…", "Cargando espacio de trabajo…");
    return;
  }
  $("stage").innerHTML =
    `<div class="tools">${companies.map((c, i) => btn("switch", c, i, i !== org)).join("")}<small>${t("Separate demo workspaces · 30 min", "Espacios de prueba separados · 30 min")}</small></div>
 <section><h2>${companies[org]} HVAC</h2><form data-form="visit"><input id="customer" name="customer" required maxlength="48" placeholder="${t("Customer", "Cliente")}"><select name="tech" id="tech"><option>Sam</option><option>Taylor</option></select><input id="date" type="datetime-local" name="date" value="2027-01-15T10:00" required><input id="cost" type="number" name="cost" min="1" max="99999" value="125" aria-label="USD" required><button>${t("Schedule", "Programar")}</button></form></section>
 <section><div class="line"><h2>${t("Work orders", "Órdenes de trabajo")}</h2><strong>${t("Invoiced", "Facturado")} · ${money(jobs.reduce((s, r) => s + (r.done ? r.cost : 0), 0))}</strong></div>
 ${jobs.map((r, i) => `<div class="line row"><div><strong>${esc(r.customer)}</strong><p>${esc(r.tech)} · ${esc(r.date.replace("T", " "))} · ${money(r.cost)}</p></div>${r.done ? t("Invoice", "Factura") + " #" + (i + 1) : btn("done", t("Complete", "Completar"), i)}</div>`).join("") || t("No visits yet", "Sin visitas")}</section>`;
}
async function action(a, d) {
  if (a === "switch") {
    org = +d;
    jobs = [];
    render();
    return refresh();
  }
  if (a === "visit") {
    const { tech, date, customer, cost } = Object.fromEntries(d);
    if (jobs.some((r) => r.tech === tech && r.date === date))
      return notice(t("Time slot occupied", "Horario ocupado"));
    await api(tokens[org], "POST", {
      kind: "visit",
      tech,
      date,
      customer,
      cost: 100 * cost,
      id: crypto.randomUUID(),
    });
  } else await api(tokens[org], "POST", { kind: "done", id: jobs[d].id });
  await refresh();
}
show();
refresh().catch(failure);
