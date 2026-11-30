"""Builds lexicon.json from real dictionary data (no AI, no guessing).

  meanings / examples / synonyms / antonyms / word family  ->  Princeton WordNet 3.0   (pip: wn==0.0.23, data bundled)
  pronunciation (IPA) + syllables                          ->  CMU Pronouncing Dict   (pip: cmudict)
  verb tenses, irregular plurals, -er/-est forms           ->  lemminflect            (pip: lemminflect)

Usage:  pip install wn==0.0.23 cmudict lemminflect
        python3 tools/build_lexicon.py
Also rewrites words_all.json to a plain word list (the old AI-written text is dropped).
"""
import json, os, re, sys
from wn import WordNet
import cmudict
from lemminflect import getAllInflections, getInflection

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
LIST_PATH = os.path.join(ROOT, 'words_all.json')
OUT_PATH = os.path.join(ROOT, 'lexicon.json')

wn = WordNet()
wn._load_all_synsets()                       # lemma links may point at any synset, so load them all up front
_c = _synset_offset_cache                    # noqa: F821  (global installed by the wn package)
for _a, _b in (('a', 's'), ('s', 'a')):     # adjective links don't tell satellites ('s') from heads ('a')
    for _o, _ss in list(_c[_a].items()): _c[_b].setdefault(_o, _ss)
cmu = cmudict.dict()
POS = {'n': 'noun', 'v': 'verb', 'a': 'adj', 's': 'adj', 'r': 'adv'}
FAM = {'n': 'n', 'v': 'v', 'a': 'adj', 's': 'adj', 'r': 'adv'}

# ---------- pronunciation ----------
IPA = {'AA': 'ɑ', 'AE': 'æ', 'AH': 'ʌ', 'AO': 'ɔ', 'AW': 'aʊ', 'AY': 'aɪ', 'EH': 'ɛ', 'ER': 'ɜr', 'EY': 'eɪ', 'IH': 'ɪ',
       'IY': 'i', 'OW': 'oʊ', 'OY': 'ɔɪ', 'UH': 'ʊ', 'UW': 'u', 'B': 'b', 'CH': 'tʃ', 'D': 'd', 'DH': 'ð', 'F': 'f', 'G': 'ɡ',
       'HH': 'h', 'JH': 'dʒ', 'K': 'k', 'L': 'l', 'M': 'm', 'N': 'n', 'NG': 'ŋ', 'P': 'p', 'R': 'r', 'S': 's', 'SH': 'ʃ',
       'T': 't', 'TH': 'θ', 'V': 'v', 'W': 'w', 'Y': 'j', 'Z': 'z', 'ZH': 'ʒ'}
ONSETS = {'p', 'b', 't', 'd', 'k', 'g', 'f', 'v', 'θ', 'ð', 's', 'z', 'ʃ', 'ʒ', 'h', 'tʃ', 'dʒ', 'm', 'n', 'l', 'r', 'w', 'j'}
CLUSTERS = {('p', 'l'), ('p', 'r'), ('b', 'l'), ('b', 'r'), ('t', 'r'), ('d', 'r'), ('k', 'l'), ('k', 'r'), ('k', 'w'), ('g', 'l'), ('g', 'r'),
            ('f', 'l'), ('f', 'r'), ('θ', 'r'), ('ʃ', 'r'), ('s', 'p'), ('s', 't'), ('s', 'k'), ('s', 'm'), ('s', 'n'), ('s', 'l'), ('s', 'w'),
            ('s', 'p', 'l'), ('s', 'p', 'r'), ('s', 't', 'r'), ('s', 'k', 'r'), ('s', 'k', 'w'), ('t', 'w'), ('d', 'w'), ('θ', 'w')}

def phones(word):
    p = cmu.get(word.lower())
    return p[0] if p else None

def ipa_of(ph):
    """ARPAbet -> IPA with a stress mark placed before the stressed syllable (maximal onset)."""
    syl, cur = [], []                      # syllables as lists of (symbol, stress or None)
    for x in ph:
        base, st = (x[:-1], x[-1]) if x[-1].isdigit() else (x, None)
        cur.append((base, st))
    fixed = []                             # CMUdict quirk: "ER0" directly before another vowel means schwa + r
    for i, (b, st) in enumerate(cur):
        if b == 'ER' and st == '0' and i + 1 < len(cur) and cur[i + 1][1] is not None:
            fixed += [('AH', '0'), ('R', None)]
        else: fixed.append((b, st))
    cur = fixed
    vowel_idx = [i for i, (b, s) in enumerate(cur) if s is not None]
    if not vowel_idx:
        return '/' + ''.join(IPA[b] for b, _ in cur) + '/', 0
    # split into syllables: consonants between vowels go to the next onset where legal
    bounds = [0]
    for a, b in zip(vowel_idx, vowel_idx[1:]):
        cons = [IPA[c[0]] for c in cur[a + 1:b]]
        k = len(cons)                      # how many consonants start the next syllable
        while k > 0:
            on = tuple(cons[len(cons) - k:])
            if (len(on) == 1 and on[0] in ONSETS) or on in CLUSTERS:
                break
            k -= 1
        bounds.append(b - k)
    parts = []
    for i, st in enumerate(bounds):
        en = bounds[i + 1] if i + 1 < len(bounds) else len(cur)
        txt = ''.join(IPA[b] for b, _ in cur[st:en])
        v = cur[vowel_idx[i]]
        if len(vowel_idx) > 1:
            nxt = cur[vowel_idx[i + 1]][1] if i + 1 < len(vowel_idx) else None
            if v[1] == '1': txt = 'ˈ' + txt
            elif v[1] == '2' and nxt != '1': txt = 'ˌ' + txt
        if v[0] == 'AH' and v[1] == '0': txt = txt.replace('ʌ', 'ə')   # unstressed AH = schwa
        if v[0] == 'ER' and v[1] == '0': txt = txt.replace('ɜr', 'ɚ')
        parts.append(txt)
    return '/' + ''.join(parts) + '/', len(vowel_idx)

# ---------- text tidy-up (light: capital letter + final punctuation only) ----------
def tidy(s):
    s = re.sub(r'\s+', ' ', s).strip().strip('"')
    if not s: return ''
    s = s[0].upper() + s[1:]
    return s if s[-1] in '.!?' else s + '.'

def key(name): return name.replace('_', ' ')

# ---------- WordNet ----------
def own_lemmas(word):
    """[(synset, lemma)] for every sense whose lemma is exactly this word, most-used sense first."""
    us = word.replace(' ', '_').lower()
    out = []
    for s in wn.synsets(us):
        for l in s.lemmas():
            if l.name().lower() == us:
                out.append((s, l))
    out.sort(key=lambda sl: -sl[1].count())      # stable: ties keep WordNet's own order
    return out

def base_form_senses(word):
    """For inflected words with no entry of their own (ruins, senses, goods): the senses of the base word."""
    for s in wn.synsets(word.replace(' ', '_').lower()):
        for l in s.lemmas():
            if l.name().lower() != word.lower() and l.name().lower() in [x.lower() for x in (word, word[:-1], word[:-2], word[:-3])]:
                return [(s, l)], l.name()
    return [], ''

def clean_def(d):
    parts = [p.strip() for p in d.split(';')]
    parts = [p for p in parts if p and not p.startswith('-')]
    d = '; '.join(parts)
    return d[:1].upper() + d[1:]

def uses(word, text):
    """Does this example sentence really contain the word (or one of its forms)?  WordNet attaches examples to a
    whole synset, so an example can be about a synonym instead."""
    w = word.lower()
    forms = {w}
    for tags in getAllInflections(w).values(): forms.update(tags)
    for tags in getAllInflections(w, upos='ADJ').values(): forms.update(tags)
    pat = r'\b(?:' + '|'.join(re.escape(f) for f in forms) + r')\b'
    if len(w) >= 5: pat += r'|\b' + re.escape(w[:-1] if w[-1] in 'ey' else w)
    return re.search(pat, text.lower()) is not None

def entry_for(word):
    senses = own_lemmas(word)
    base = ''
    if not senses: senses, base = base_form_senses(word)
    e = {}
    if base: e['of'] = base
    ph = phones(word)
    if ph:
        e['ipa'], e['syl'] = ipa_of(ph)

    # meanings: first sense of each part of speech, then fill up to 3 in frequency order
    chosen, seen_pos = [], set()
    for s, l in senses:
        if POS[s.pos()] not in seen_pos: chosen.append(s); seen_pos.add(POS[s.pos()])
    for s, l in senses:
        if len(chosen) >= 3: break
        if s not in chosen: chosen.append(s)
    chosen = chosen[:3]
    meanings, extra = [], []
    for s in chosen:
        ex = [tidy(x) for x in s.examples() if tidy(x) and uses(base or word, x)]
        m = {'pos': POS[s.pos()], 'def': clean_def(s.definition())}
        if ex: m['ex'] = ex[0]; extra += ex[1:]
        meanings.append(m)
    # more real examples (that really use the word) from any of its senses
    shown = {m.get('ex') for m in meanings}
    for s, l in senses:
        for x in s.examples():
            t = tidy(x)
            if t and t not in extra and t not in shown and uses(base or word, x): extra.append(t)
    e['meanings'] = meanings
    e['examples'] = extra[:2]                      # extras only; the per-meaning examples are stored with the meanings

    # synonyms / antonyms
    me = word.lower().replace(' ', '_')
    syn, ant = [], []
    for s, l in senses:
        for x in s.lemmas():
            n = key(x.name())
            if x.name().lower() != me and n not in syn: syn.append(n)
        for a in l.antonyms():
            n = key(a.name())
            if n not in ant: ant.append(n)
    e['syn'], e['ant'] = syn[:10], ant[:5]

    # word family = WordNet's own derivational / pertainym links (+ one more hop that keeps the same stem)
    fam, seen = {}, {word.lower()}
    def add(lem):
        n = key(lem.name())
        if n.lower() in seen or not re.fullmatch(r'[a-z]+', n.lower()): return False
        seen.add(n.lower())
        fam.setdefault(FAM[lem.synset().pos()], []).append(n)
        return True
    first = []
    for s, l in senses:
        for r in list(l.derivationally_related_forms()) + list(l.pertainyms()):
            if add(r): first.append(r)
    stem = word.lower()[:max(4, len(word) - 4)]
    for r in first:
        for r2 in list(r.derivationally_related_forms()) + list(r.pertainyms()):
            if r2.name().lower().startswith(stem): add(r2)
    e['fam'] = {k: v[:6] for k, v in fam.items()}

    # forms (only for parts of speech WordNet lists for this word)
    poss = {s.pos() for s, _ in senses}
    forms = {}
    if 'v' in poss:
        inf = getAllInflections(word, upos='VERB')
        if inf.get('VBD') and inf.get('VBG'):
            forms['verb'] = {'third': inf['VBZ'][0], 'ing': inf['VBG'][0], 'past': inf['VBD'][0], 'pp': (inf.get('VBN') or inf['VBD'])[0]}
    if 'n' in poss and ' ' not in word:
        pl = getInflection(word, tag='NNS', inflect_oov=False)
        if pl and pl[0] not in (word + 's', word + 'es', word[:-1] + 'ies') and pl[0] != word + 's': forms['plural'] = pl[0]
    if ({'a', 's'} & poss) and ' ' not in word:
        c, sp = getInflection(word, tag='JJR', inflect_oov=False), getInflection(word, tag='JJS', inflect_oov=False)
        if c and sp and c[0] != word and sp[0] != word: forms['comp'], forms['sup'] = c[0], sp[0]
    if forms and not base: e['forms'] = forms
    return e

def main():
    raw = json.load(open(LIST_PATH))
    plain = {}
    words = []
    for k in sorted(raw, key=int):
        ws = [w if isinstance(w, str) else w['word'] for w in raw[k]['words']]
        plain[k] = {'count': len(ws), 'words': ws}
        words += ws
    lex, missing = {}, []
    for w in dict.fromkeys(words):
        e = entry_for(w)
        if not e['meanings']: missing.append(w); continue       # not in WordNet: the app asks dictionaryapi.dev for these
        lex[w.lower()] = e
    # entries for related words so family / synonym chips can be opened too (one hop, same data shape)
    extra = set()
    for e in list(lex.values()):
        for grp in e['fam'].values(): extra.update(x.lower() for x in grp)
    for w in sorted(extra - set(lex)):
        e = entry_for(w)
        if e['meanings']:
            e['meanings'] = e['meanings'][:2]; e.pop('examples', None); e['syn'] = e['syn'][:5]; e['ant'] = e['ant'][:3]
            lex[w] = e
    with open(OUT_PATH, 'w') as f:
        f.write('{\n' + ',\n'.join(f'{json.dumps(k)}:{json.dumps(v, ensure_ascii=False, separators=(",", ":"))}' for k, v in sorted(lex.items())) + '\n}\n')
    with open(LIST_PATH, 'w') as f:
        f.write('{\n' + ',\n'.join(f'  {json.dumps(n)}: {json.dumps(v, ensure_ascii=False)}' for n, v in plain.items()) + '\n}\n')
    own = [lex[w.lower()] for w in dict.fromkeys(words) if w.lower() in lex]
    n = len(own)
    print(f'{len(words)} list words, {len(lex)} entries total, {os.path.getsize(OUT_PATH) // 1024} KB')
    print('no meaning:', len(missing), missing[:30])
    ne = lambda e: sum(1 for m in e['meanings'] if m.get('ex')) + len(e['examples'])
    print('with ipa:', sum('ipa' in e for e in own), '| 2+ examples:', sum(ne(e) >= 2 for e in own),
          '| 1+ examples:', sum(ne(e) >= 1 for e in own), '| family:', sum(bool(e['fam']) for e in own),
          '| synonyms:', sum(bool(e['syn']) for e in own), '| antonyms:', sum(bool(e['ant']) for e in own))

if __name__ == '__main__':
    main()
