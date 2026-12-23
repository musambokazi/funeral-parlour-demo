const $ = s => document.querySelector(s);
const esc = v => String(v).replace(/[&<>"']/g, c => `&#${c.charCodeAt(0)};`);
let token, staff, plans, clients;

async function api(path, data) {
  const res = await fetch('/api/' + path, { method: data ? 'POST' : 'GET', headers: token ? { Authorization: token } : {}, body: data && new URLSearchParams(data) });
  const body = await res.json().catch(() => ({}));
  if (!res.ok) { const msg = body.error || body.title || 'Something went wrong'; alert(msg); throw new Error(msg); }
  return body;
}

async function load() {
  clients = await api('clients');
  $('#clients').innerHTML = clients.map(c => `<section><h2>${esc(c.name)} (${esc(c.phone)})</h2>
    ${c.policies.map(p => `<h3>${esc(p.plan)}, R${p.price}</h3>
      <p>Beneficiaries: ${p.beneficiaries.map(b => `${esc(b.name)} (${esc(b.relation)})`).join(', ') || 'none yet'}</p>
      <button onclick="pay(${p.id})">${staff ? 'Take cash' : 'Pay online (demo)'}</button>
      ${staff ? `<button onclick="addBeneficiary(${p.id})">Add beneficiary</button>` : ''}
      <ul>${p.payments.map(x => `<li>${esc(x.paid_for)}: R${x.amount} ${esc(x.method)} <button onclick="receipt(${x.id})">Receipt</button></li>`).join('')}</ul>`).join('')}
    <select id="plan${c.id}">${plans.map(p => `<option value="${p.code}">${esc(p.name)}, R${p.price}</option>`).join('')}</select>
    <button onclick="addPlan(${c.id})">Add plan</button></section>`).join('');
}

async function addPlan(clientId) { await api('policies', { clientId, plan: $('#plan' + clientId).value }); load(); }
async function addBeneficiary(policyId) {
  const name = prompt('Beneficiary name'), relation = name && prompt('Relationship');
  if (relation) { await api('beneficiaries', { policyId, name, relation }); load(); }
}
async function pay(policyId) {
  const month = prompt('Month being paid (YYYY-MM)', new Date().toISOString().slice(0, 7));
  if (!month) return;
  const r = await api('payments', { policyId, month });
  await load(); receipt(r.receipt);
}
function receipt(id) {
  for (const c of clients) for (const p of c.policies) for (const x of p.payments) if (x.id === id) {
    $('#receipt').hidden = false;
    $('#receipt').innerHTML = `<h2>Receipt R-${String(id).padStart(6, '0')}</h2><p>${esc(c.name)}<br>${esc(p.plan)}<br>Month: ${esc(x.paid_for)}<br>Amount: R${x.amount} (${esc(x.method)})<br>Recorded: ${esc(x.paid_at.slice(0, 16))} (server time)</p><p>Demo receipt, not proof of payment.</p><button onclick="print()">Print</button>`;
    $('#receipt').scrollIntoView();
  }
}
$('#login').onsubmit = async e => {
  e.preventDefault();
  const r = await api('login', new FormData(e.target));
  token = r.token; staff = r.staff; plans = await api('plans');
  $('#login').hidden = true; $('#register').hidden = !staff; load();
};
$('#register').onsubmit = async e => { e.preventDefault(); await api('clients', new FormData(e.target)); e.target.reset(); load(); };
