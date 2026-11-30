// Word family: forms, synonyms, opposites and related words, straight from the dictionary data in lexicon.json
// (Princeton WordNet links + lemminflect forms, built by tools/build_lexicon.py). Nothing is generated or guessed here.
import { raw, init } from './dictionary.js';
import { h, icon } from './ui.js';

const clean = w => String(w).toLowerCase().trim();
const POS_LABEL = { n: 'Nouns', v: 'Verbs', adj: 'Adjectives', adv: 'Adverbs' };
const POS_NAME = { noun: 'noun', verb: 'verb', adj: 'adjective', adv: 'adverb' };

/* ---------- UI: bottom sheet ---------- */
let current = null;   // { close } while a sheet is open

export function openFamily(word) {
  if (current) current.close();
  const stack = [];
  let shown = clean(word);
  let token = 0;

  const title = h('h2', { class: 'fam-title' });
  const back = h('button', { class: 'icon-btn', 'aria-label': 'Back', hidden: true, onclick: () => { const w = stack.pop(); if (w) show(w, true); } }, icon('back', 22));
  const body = h('div', { class: 'fam-body' });
  const sheet = h('div', { class: 'fam-sheet', role: 'dialog', 'aria-modal': 'true', 'aria-label': 'Word family' },
    h('div', { class: 'fam-grab' }),
    h('header', { class: 'fam-head' }, back,
      h('div', { class: 'fam-head-t' }, h('span', { class: 'fam-eyebrow' }, 'Word family'), title),
      h('button', { class: 'icon-btn', 'aria-label': 'Close', onclick: close }, icon('x', 22))),
    body);
  const overlay = h('div', { class: 'fam-overlay', onclick: e => { if (e.target === overlay) close(); } }, sheet);

  const onKey = e => {
    e.stopPropagation();                       // keep reels / study shortcuts from firing behind the sheet
    if (e.key === 'Escape') { e.preventDefault(); close(); }
  };
  document.addEventListener('keydown', onKey, true);
  document.body.append(overlay);
  document.documentElement.classList.add('fam-open');
  requestAnimationFrame(() => overlay.classList.add('show'));

  function close() {
    token++;
    document.removeEventListener('keydown', onKey, true);
    overlay.classList.remove('show');
    document.documentElement.classList.remove('fam-open');
    setTimeout(() => overlay.remove(), 200);
    if (current && current.overlay === overlay) current = null;
  }
  current = { close, overlay };

  const chip = (w, cls = '') => raw(w)
    ? h('button', { class: 'fam-chip ' + cls, type: 'button', onclick: () => show(w) }, w)
    : h('span', { class: 'fam-chip static ' + cls }, w);
  const section = (label, content) => h('section', { class: 'fam-sec' }, h('h3', null, label), content);
  const form = (k, val) => h('div', { class: 'fam-form' }, h('small', null, k), h('strong', null, val));

  function render(d) {
    const blocks = [];

    // Summary: pronunciation + quick facts
    const poss = [...new Set(d.meanings.map(m => POS_NAME[m.pos] || m.pos))];
    const meta = [poss.join(' / ')];
    if (d.syl) meta.push(d.syl + (d.syl === 1 ? ' syllable' : ' syllables'));
    blocks.push(h('div', { class: 'fam-sum' },
      d.ipa ? h('span', { class: 'fam-ipa' }, d.ipa) : null,
      h('span', { class: 'fam-meta' }, meta.filter(Boolean).join(' · ')),
      d.of ? h('span', { class: 'fam-meta' }, 'Form of ', h('b', null, d.of)) : null));

    // Forms
    const f = d.forms || {}, v = f.verb;
    const forms = v
      ? [['Base', shown], ['He / she / it', v.third], ['-ing', v.ing], ['Past', v.past], ['Past participle', v.pp]]
      : [['Plural', f.plural], ['Comparative', f.comp], ['Superlative', f.sup]];
    const fl = forms.filter(x => x[1]);
    if (fl.length) blocks.push(section(v ? 'Verb forms' : 'Forms', h('div', { class: 'fam-forms' }, fl.map(([k, val]) => form(k, val)))));

    // Only show sections that have something in them
    if (d.syn.length) blocks.push(section('Synonyms', h('div', { class: 'fam-chips' }, d.syn.map(w => chip(w)))));
    if (d.ant.length) blocks.push(section('Opposites', h('div', { class: 'fam-chips' }, d.ant.map(w => chip(w, 'opp')))));

    const groups = ['n', 'v', 'adj', 'adv'].filter(p => d.fam[p] && d.fam[p].length);
    blocks.push(section('Word family', groups.length
      ? h('div', { class: 'fam-groups' }, groups.map(p => h('div', { class: 'fam-group' }, h('small', null, POS_LABEL[p]), h('div', { class: 'fam-chips' }, d.fam[p].map(w => chip(w))))))
      : h('p', { class: 'fam-empty' }, 'No related words listed in the dictionary.')));

    body.replaceChildren(...blocks);
  }

  async function show(w, isBack = false) {
    w = clean(w);
    if (!isBack && shown && w !== shown) stack.push(shown);
    shown = w;
    back.hidden = !stack.length;
    title.textContent = w;
    body.scrollTop = 0;
    const my = ++token;
    await init().catch(() => {});
    if (my !== token) return;
    const d = raw(w);
    if (!d) {
      body.replaceChildren(h('div', { class: 'state empty' }, h('span', { class: 'state-ico' }, icon('inbox', 30)),
        h('div', { class: 'state-label' }, 'No word family data for this word')));
      return;
    }
    render(d);
  }

  show(shown, true);
}

// The family icon button used in lists, reels and cards.
export function familyButton(word, cls = 'icon-btn', size = 20) {
  return h('button', {
    class: cls + ' fam-btn', type: 'button', 'aria-label': 'Word family of ' + word, title: 'Word family',
    onclick: e => { e.stopPropagation(); openFamily(word); }
  }, icon('family', size));
}
