{
const $ = id => document.getElementById(id), HOUR = 36e5, DAY = 864e5, NEW_PER_DAY = 10;
const cards = new Map, decks = new Map;
let ready = false, voice = null, view = 'review', cur = null, open = false, before = null, extra = 0, shown = 60, editing = null, naming = null, prevDeck = '', timer, undoFn;
const el = (tag, text, cls) => { const e = document.createElement(tag); if (text != null) e.textContent = text; if (cls) e.className = cls; return e; };
const fold = s => String(s ?? '').toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '').trim();
const plural = (n, w) => n + ' ' + w + (n === 1 ? '' : 's');
const toast = (text, undo) => { $('tt').textContent = text; undoFn = undo; $('tu').hidden = !undo; $('toast').hidden = false; clearTimeout(timer); timer = setTimeout(() => { $('toast').hidden = true; }, undo ? 8000 : 4000); };

// THE STORE. All cards are in 1 file, cards.json, in a private repository. A change shows at once, waits in this browser, and goes to GitHub
// a moment later. If the file was changed elsewhere meanwhile (by Claude, or on another device), the waiting changes are put on top of the new file.
const REPO = 'Javimetro/memo-cards-data', FILE = 'https://api.github.com/repos/' + REPO + '/contents/cards.json';
const kept = (k, v) => { try { if (v === undefined) return JSON.parse(localStorage.getItem('memo-cards:' + k)); if (v === null) localStorage.removeItem('memo-cards:' + k); else localStorage.setItem('memo-cards:' + k, JSON.stringify(v)); return true; } catch { return null; } };
let key = kept('key'), base = kept('base'), ops = kept('ops') ?? [], sha = null, busy = false, soon = 0, tries = 0;
const good = d => !!d && typeof d === 'object' && ['cards', 'decks'].every(k => d[k] && typeof d[k] === 'object' && !Array.isArray(d[k]));
const phone = window.MemoApp;   // inside the Android app: it keeps the cards and the key, shares them with its widget, and talks to GitHub
const status = text => { $('sync').textContent = text; };
const lay = (data, list) => { const out = { cards: { ...data.cards }, decks: { ...data.decks } }; for (const o of list) if (o.v) out[o.c][o.id] = o.v; else delete out[o.c][o.id]; return out; };
const show = () => { const d = lay(base, ops); cards.clear(); decks.clear(); for (const [k, v] of Object.entries(d.cards)) cards.set(k, v); for (const [k, v] of Object.entries(d.decks)) decks.set(k, v); ready = true; draw(); };
const text = d => { const part = o => Object.entries(o).map(([k, v]) => '    ' + JSON.stringify(k) + ': ' + JSON.stringify(v)).join(',\n'); return '{\n  "decks": {\n' + part(d.decks) + '\n  },\n  "cards": {\n' + part(d.cards) + '\n  }\n}\n'; };
const to64 = s => { let b = ''; for (const x of new TextEncoder().encode(s)) b += String.fromCharCode(x); return btoa(b); };
const from64 = s => new TextDecoder().decode(Uint8Array.from(atob(s.replace(/\s/g, '')), c => c.charCodeAt(0)));
const call = async (method, body) => {
  const r = await fetch(FILE, { method, cache: 'no-store', headers: { Authorization: 'Bearer ' + key, Accept: 'application/vnd.github+json', 'X-GitHub-Api-Version': '2022-11-28' }, ...(body ? { body: JSON.stringify(body) } : {}) });
  if (!r.ok) throw Object.assign(new Error('GitHub ' + r.status), { status: r.status });
  return r.json();
};
const pull = async () => {
  const r = await call('GET'), d = JSON.parse(from64(r.content));
  if (!good(d)) throw new Error('shape');
  sha = r.sha; base = d; kept('base', base);
};
const sync = async () => {   // read what is new, then send what waits
  if (busy || !key) return;
  busy = true; clearTimeout(soon);
  try {
    if (ops.length) status('Saving…');
    if (!sha || !ops.length) { await pull(); show(); }
    if (ops.length) {
      const sent = ops.slice(), next = lay(base, sent), one = sent.length === 1 && sent[0].c === 'cards' && sent[0].v && !base.cards[sent[0].id] ? 'Add card: ' + sent[0].v.es + ' = ' + sent[0].v.en : 'Update cards (' + plural(sent.length, 'change') + ')';
      const r = await call('PUT', { message: one, content: to64(text(next)), sha });
      sha = r.content.sha; base = next; ops = ops.filter(o => !sent.includes(o)); kept('base', base); kept('ops', ops);
    }
    tries = 0; status(ops.length ? 'Saving…' : 'Saved');
  } catch (e) {
    if (e.status === 409 || e.status === 422) { sha = null; tries++; }
    else if (e.status === 401 || e.status === 403 || e.status === 404) { tries = 9; status('Key problem'); if (ready) toast(ops.length ? 'Your key no longer works. Your changes wait here. Open Cards, then Disconnect, to add a new key.' : 'Your key no longer works. Open Cards, then Disconnect, to add a new key.'); }
    else { tries++; status(ops.length ? plural(ops.length, 'change') + ' waiting' : navigator.onLine ? "Can't reach GitHub" : 'Offline'); }
    if (!ready) throw e;
  } finally { busy = false; }
  if (ops.length && tries < 6) later(tries ? Math.min(60000, 1500 * 2 ** tries) : 2500);
};
const later = ms => { clearTimeout(soon); soon = setTimeout(() => sync().catch(() => {}), ms); };
const write = (map, c, id, v) => {
  if (v) map.set(id, v); else map.delete(id);
  if (phone) { status('Saving…'); phone.write(c, id, v ? JSON.stringify(v) : ''); return draw(); }
  ops = [...ops.filter(o => o.c !== c || o.id !== id), { c, id, v }];
  if (!kept('ops', ops)) toast("This browser can't keep changes. Stay on this page until it says Saved.");
  tries = 0; status('Saving…'); draw(); later(2500);
};
const newId = text => (fold(text).replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '').slice(0, 24) || 'x') + '-' + Date.now().toString(36).slice(-6);

// When a card comes back. g runs from 0 (hardest) to 1 (easiest). The same rule as the phone widget.
// A card rated before it is due counts only the time since the last answer, and easy never brings it back sooner than its old gap.
const plan = (c, g, now = Date.now()) => {
  const old = c.days ?? 0, early = c.due > now, days = early ? Math.min(old, Math.max(0, now - c.last) / DAY) : old, ease = c.ease ?? 2.5, least = 1 / 144, mid = Math.min(300, days < 1 ? 1 : Math.max(days + 1, days * 1.4)), most = Math.min(365, Math.max(7, days * ease * 1.3, early ? old : 0));
  const t = g < .5 ? least * (mid / least) ** (g * 2) : mid * (most / mid) ** (g * 2 - 1), back = t < .95 ? t : Math.round(t);
  return { back, ease: Math.round(100 * Math.min(3, Math.max(1.3, ease + (early ? Math.min(0, g - .5) : g - .5) * .35))) / 100, days: Math.round(100 * (g < .5 ? Math.max(back, old * (.3 + .8 * g)) : back)) / 100, wait: back < 1 ? back * DAY : back * DAY - 4 * HOUR };
};
const span = d => { const h = d * 24; return h < .95 ? plural(Math.max(1, Math.round(h * 6)) * 10, 'minute') : d < .95 ? plural(Math.round(h), 'hour') : d < 60 ? plural(Math.round(d), 'day') : plural(Math.round(d / 30), 'month'); };
const list = deck => [...cards].filter(([, c]) => !deck || c.deck === deck);
const queue = () => {
  const now = Date.now(), mid = new Date; mid.setHours(0, 0, 0, 0);
  const all = list($('pick').value), started = [...cards.values()].filter(c => c.first >= +mid).length;
  const due = all.filter(([, c]) => c.first && c.due <= now).sort((a, b) => a[1].days - b[1].days), fresh = all.filter(([, c]) => !c.first).sort((a, b) => b[1].at - a[1].at);
  return { ids: [...due, ...fresh.slice(0, Math.max(0, NEW_PER_DAY + extra - started))].map(x => x[0]), fresh: fresh.length, later: all.filter(([, c]) => c.first && c.due > now), started };
};

// The phone's own voice says the word: nothing is sent to another service.
const findVoice = () => { const all = speechSynthesis.getVoices().filter(v => /^en/i.test(v.lang)); voice = all.find(v => /^en[-_]US/i.test(v.lang) && v.localService) ?? all.find(v => v.localService) ?? all[0] ?? null; };
const canSpeak = () => !!phone || 'speechSynthesis' in window;
const speak = text => {
  if (phone) return phone.speak(String(text));
  const u = new SpeechSynthesisUtterance(String(text).replace(/\s*\/\s*/g, ', ').replace(/…/g, ''));
  if (voice) u.voice = voice;
  u.lang = voice?.lang.replace('_', '-') ?? 'en-US'; u.rate = .85;
  u.onerror = e => { if (!/cancel|interrupt/.test(e.error)) toast("The sound didn't play. Check that your phone has an English voice."); };
  speechSynthesis.cancel(); speechSynthesis.speak(u);
};
if (!phone && canSpeak()) { findVoice(); speechSynthesis.addEventListener?.('voiceschanged', findVoice); }

const options = (sel, first, last) => {
  const was = sel.value, rows = [...first, ...[...decks].sort((a, b) => a[1].at - b[1].at).map(([id, d]) => [id, d.name]), ...last], key = JSON.stringify(rows);
  if (sel.dataset.key === key) return;
  sel.dataset.key = key; sel.replaceChildren(...rows.map(([v, t]) => { const o = el('option', t); o.value = v; return o; }));
  if (rows.some(r => r[0] === was)) sel.value = was;
};
const item = (id, c) => {
  const li = el('li'), w = el('div', null, 'w'), b = el('b', c.es), s = el('small', c.en), e = el('button', 'Edit');
  b.lang = 'es'; s.lang = 'en'; w.append(b, s); e.setAttribute('aria-label', 'Edit ' + c.es); e.onclick = () => edit(id); li.append(w);
  if (canSpeak()) { const p = el('button', 'Listen'); p.setAttribute('aria-label', 'Listen to ' + c.en); p.onclick = () => speak(c.en); li.append(p); }
  li.append(e); return li;
};

const drawReview = () => {
  const q = queue();
  if (!cards.has(cur) || (!open && !q.ids.includes(cur))) { cur = q.ids.find(i => i !== before?.id) ?? q.ids[0] ?? null; open = false; }
  const c = cards.get(cur);
  $('left').textContent = q.ids.length ? plural(q.ids.length, 'card') + ' to go' : '';
  $('from').hidden = c?.by !== 'claude'; $('cedit').hidden = $('cdel').hidden = !c;
  $('front').lang = c ? 'es' : 'en';
  const next = Math.min(...q.later.map(([, x]) => x.due));
  $('front').textContent = c ? c.es : cards.size ? 'Done for now' : 'No cards yet';
  $('back').hidden = !(c ? open : q.later.length); $('eng').hidden = !c;
  $('hear').hidden = !c || !canSpeak();
  $('eng').textContent = c?.en ?? '';
  $('note').textContent = c ? c.note ?? '' : q.later.length ? 'Next card in ' + span(Math.max(0, next - Date.now()) / DAY) + '.' : '';
  $('note').hidden = !$('note').textContent;
  $('show').hidden = !c || open; $('rate').hidden = !c || !open; $('done').hidden = !!c;
  $('more').hidden = !q.fresh && !q.later.length; $('more').textContent = q.fresh ? '5 more new cards' : 'Practice the hardest 5';
  $('undo').hidden = !before; if (c) label();
};
const label = () => { const c = cards.get(cur); if (c) { const t = 'Back in ' + span(plan(c, $('bar').value / 100).back); $('save').textContent = t + ' · Next card'; $('bar').setAttribute('aria-valuetext', t); } };
const drawCards = () => {
  const deck = $('show-deck').value, q = fold($('q').value);
  const rows = list(deck).filter(([, c]) => !q || fold(c.es).includes(q) || fold(c.en).includes(q)).sort((a, b) => b[1].at - a[1].at);
  $('all').replaceChildren(...rows.slice(0, shown).map(r => item(...r)));
  $('longer').hidden = rows.length <= shown;
  $('none').hidden = !!rows.length; $('none').textContent = q ? 'No card has that word.' : 'This deck has no cards yet.';
  $('rename').hidden = !deck; $('deldeck').hidden = !deck || list(deck).length > 0;
};
const draw = () => {
  if (!ready) return;
  $('state').hidden = $('connect').hidden = true; document.querySelector('nav').hidden = false;
  for (const v of ['review', 'add', 'cards']) { $(v).hidden = v !== view; if (v === view) $('t-' + v).setAttribute('aria-current', 'page'); else $('t-' + v).removeAttribute('aria-current'); }
  const plus = [['+', 'New deck…']];
  options($('pick'), [['', 'All decks']], []); options($('show-deck'), [['', 'All decks']], []);
  options($('dk'), decks.size ? [] : [['', 'My words']], plus); options($('edk'), [], []);
  if (view === 'review') drawReview();
  if (view === 'cards') drawCards();
  if (view === 'add') $('lastl').replaceChildren(...list('').sort((a, b) => b[1].at - a[1].at).slice(0, 5).map(r => item(...r)));
  $('last').hidden = !cards.size;
};
const go = v => { view = v; try { history.replaceState(null, '', '#' + v); } catch {} draw(); scrollTo(0, 0); };
const route = () => {
  const h = location.hash.slice(1);
  if (h.startsWith('card-')) { view = 'review'; if (cards.has(h.slice(5))) { $('pick').value = ''; cur = h.slice(5); open = true; $('bar').value = 50; } }
  else if (['review', 'add', 'cards'].includes(h)) view = h;
  draw();
};

for (const v of ['review', 'add', 'cards']) $('t-' + v).onclick = () => go(v);
$('toadd').onclick = () => go('add');
$('pick').onchange = () => { cur = null; open = false; draw(); };
$('show').onclick = () => { open = true; $('bar').value = 50; draw(); $('bar').focus({ preventScroll: true }); };
$('hear').onclick = () => { const c = cards.get(cur); if (c) speak(c.en); };
$('bar').oninput = label;
$('save').onclick = () => {
  const c = cards.get(cur), n = plan(c, $('bar').value / 100), now = Date.now();
  before = { id: cur, c }; const id = cur; cur = null; open = false;
  write(cards, 'cards', id, { ...c, first: c.first ?? now, last: now, due: Math.round(now + n.wait), days: n.days, ease: n.ease });
};
$('undo').onclick = () => { const b = before; before = null; cur = b.id; open = true; write(cards, 'cards', b.id, b.c); };
$('more').onclick = () => {
  const q = queue();
  if (q.fresh) extra = Math.max(0, q.started - NEW_PER_DAY) + 5;
  else for (const [id, c] of q.later.sort((a, b) => a[1].ease - b[1].ease || a[1].days - b[1].days).slice(0, 5)) write(cards, 'cards', id, { ...c, due: Date.now() });
  draw();
};
const same = (es, en, not) => [...cards].find(([id, c]) => id !== not && fold(c.es) === fold(es) && fold(c.en) === fold(en));
$('f').onsubmit = e => {
  e.preventDefault();
  const es = $('es').value.trim(), en = $('en').value.trim(), note = $('ex').value.trim(); let deck = $('dk').value;
  if (!es || !en) return;
  if (same(es, en)) return toast('You already have this card.');
  if (!decks.has(deck)) { deck = newId('my words'); write(decks, 'decks', deck, { name: 'My words', at: Date.now() }); $('dk').value = deck; }
  const id = newId(en); $('f').reset(); $('dk').value = deck; $('es').focus();
  write(cards, 'cards', id, { es, en, ...(note ? { note } : {}), deck, by: 'me', at: Date.now() }); toast('Added: ' + es + ' = ' + en);
};
$('dk').onchange = () => { if ($('dk').value === '+') { $('dk').value = prevDeck || $('dk').options[0].value; name(null, true); } else prevDeck = $('dk').value; };
const edit = id => { const c = cards.get(id); editing = id; $('ees').value = c.es; $('een').value = c.en; $('eex').value = c.note ?? ''; $('edk').value = c.deck; $('ed').showModal(); };
$('edx').onclick = () => $('ed').close();
$('edf').onsubmit = e => {
  e.preventDefault(); const c = cards.get(editing), es = $('ees').value.trim(), en = $('een').value.trim(), { note, ...rest } = c ?? {}, now = $('eex').value.trim();
  if (!c || !es || !en) return;
  $('ed').close(); write(cards, 'cards', editing, { ...rest, es, en, ...(now ? { note: now } : {}), deck: $('edk').value || c.deck });
};
const remove = id => {   // Undo also brings the card back into view if it was the one under review
  const c = cards.get(id), was = id === cur && view === 'review' ? { open } : null; if (!c) return;
  if (before?.id === id) before = null;
  write(cards, 'cards', id, null);
  toast('Deleted ' + c.es, () => { if (was) { cur = id; open = was.open; $('bar').value = 50; } write(cards, 'cards', id, c); });
};
$('edd').onclick = () => { $('ed').close(); remove(editing); };
$('cedit').onclick = () => { if (cards.has(cur)) edit(cur); };
$('cdel').onclick = () => remove(cur);
const name = (id, forAdd) => { naming = { id, forAdd }; $('ndh').textContent = id ? 'Rename deck' : 'New deck'; $('nn').value = id ? decks.get(id).name : ''; $('nd').showModal(); $('nn').focus(); };
$('newdeck').onclick = () => name(null); $('rename').onclick = () => name($('show-deck').value); $('ndx').onclick = () => $('nd').close();
$('ndf').onsubmit = e => {
  e.preventDefault(); const text = $('nn').value.trim(); if (!text) return;
  if ([...decks].some(([id, d]) => id !== naming.id && fold(d.name) === fold(text))) return toast('You already have a deck with that name.');
  const id = naming.id ?? newId(text); $('nd').close();
  write(decks, 'decks', id, { ...(decks.get(id) ?? { at: Date.now() }), name: text });
  if (naming.forAdd) { $('dk').value = prevDeck = id; } else { $('show-deck').value = id; draw(); }
};
$('deldeck').onclick = () => { const id = $('show-deck').value, d = decks.get(id); if (list(id).length) return; $('show-deck').value = ''; write(decks, 'decks', id, null); toast('Deleted ' + d.name, () => write(decks, 'decks', id, d)); };
$('show-deck').onchange = $('q').oninput = () => { shown = 60; drawCards(); };
$('longer').onclick = () => { shown += 60; drawCards(); };
$('tu').onclick = () => { $('toast').hidden = true; undoFn?.(); };
$('export').onclick = () => {
  const clean = s => String(s ?? '').replace(/[\t\r\n]+/g, ' ');
  const data = '#separator:tab\n#html:false\n#deck column:4\n' + list('').map(([, c]) => [c.es, c.en, c.note, decks.get(c.deck)?.name ?? 'Memo Cards'].map(clean).join('\t')).join('\n');
  if (phone) return phone.share(data);
  const a = el('a'); a.href = URL.createObjectURL(new Blob([data], { type: 'text/plain' })); a.download = 'memo-cards.txt'; a.click(); setTimeout(() => URL.revokeObjectURL(a.href), 60000);
};
addEventListener('hashchange', route);
setInterval(() => { if (!open && view === 'review') draw(); }, 60000);

$('rn').textContent = REPO.split('/')[1];
$('mk').href = 'https://github.com/settings/personal-access-tokens/new?name=Memo+Cards' + (phone ? '+app' : '') + '&description=Opens+my+flashcards&target_name=' + REPO.split('/')[0] + '&expires_in=365&contents=write';
const ask = () => { ready = false; $('state').hidden = true; document.querySelector('nav').hidden = true; for (const v of ['review', 'add', 'cards']) $(v).hidden = true; $('connect').hidden = false; status(''); };
const why = e => e.status === 401 ? "GitHub doesn't accept this key. Copy it again, or create a new one." : e.status === 403 || e.status === 404 ? "This key can't open " + REPO + '. Check that you chose that repository, with Contents set to Read and write.' : "Can't reach your cards. Check your connection and try again.";
$('kf').onsubmit = async e => {
  e.preventDefault(); key = $('key').value.trim(); $('kerr').textContent = ''; if (!key) return;
  $('kgo').disabled = true;
  if (phone) return phone.connect(key);
  try { sha = null; await pull(); kept('key', key); $('key').value = ''; show(); route(); status('Saved'); if (ops.length) later(500); }
  catch (x) { key = null; $('kerr').textContent = why(x); }
  $('kgo').disabled = false;
};
let sure = 0;
$('out').onclick = () => {
  if (Date.now() - sure > 8000) { sure = Date.now(); return toast((phone ? phone.waiting() : ops.length) ? 'Some changes are not saved yet. They stay on this phone. Tap again to remove the key.' : 'Tap again to remove the key from this phone.'); }
  if (phone) { phone.disconnect(); $('toast').hidden = true; return ask(); }
  key = null; sha = null; kept('key', null); if (!ops.length) { base = null; kept('base', null); } $('toast').hidden = true; ask();
};
{ const h = location.hash.slice(1); if (['add', 'cards'].includes(h)) view = h; }
if (phone) {
  const take = () => { const d = JSON.parse(phone.data()); status(phone.status()); if (!phone.connected() || !good(d)) return false; base = d; ops = []; show(); return true; };
  window.memoPush = () => { if (ready) take(); };
  window.memoConnected = code => { $('kgo').disabled = false; if (code) { $('kerr').textContent = why({ status: code }); return; } $('key').value = ''; take(); route(); };
  if (take()) route(); else ask();
}
else if (!key) ask();
else {
  if (good(base)) { show(); if (location.hash.startsWith('#card-')) route(); }
  sync().then(() => { if (location.hash.startsWith('#card-') && !open) route(); }, x => { if (x.status === 401 || x.status === 403 || x.status === 404) { ask(); $('kerr').textContent = why(x); } else $('state').textContent = why(x); });
}
document.addEventListener('visibilitychange', () => { if (!phone && key && ready) { if (document.hidden) { if (ops.length) later(0); } else { sha = null; tries = 0; sync().catch(() => {}); } } });
addEventListener('online', () => { tries = 0; if (!phone && key) sync().catch(() => {}); });
if (!phone && 'serviceWorker' in navigator && isSecureContext) navigator.serviceWorker.register('sw.js').catch(() => {});
}
