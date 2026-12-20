"""Build separate read-only EN-RU dictionary buckets. No user data is used."""
import collections, json, pathlib, re, sys, subprocess, zipfile, zlib
from sense_pairs import align, variants
import xml.etree.ElementTree as ET
out=pathlib.Path(sys.argv[1])/'lexicon'
out.mkdir(parents=True,exist_ok=True)
tmp=out.parent.parent/'lexi-download'
tmp.mkdir(exist_ok=True)
def fetch(url,name):
    f=tmp/name
    if not f.exists():
        target=f.with_suffix('.part')
        subprocess.run(['curl','-fsSL','--retry','2','--max-time','95',url,'-o',str(target)],check=True)
        target.replace(f)
    return f
base='https://download.freedict.org/generated/eng-rus/'
tei=fetch(base+'eng-rus.tei','eng-rus.tei')

d=collections.defaultdict(list)
grammar=collections.defaultdict(set)
pos_names={'n':'n','noun':'n','v':'v','verb':'v','adj':'a','adjective':'a','adv':'r','adverb':'r',
           'prep':'i','preposition':'i','pron':'p','pronoun':'p','conj':'c','conjunction':'c',
           'interjection':'u','interj':'u','proper noun':'N','phrasal verb':'f','determiner':'d'}
def key_for(row):
    return frozenset(t.strip().lower().replace('ё','е').replace('́','') for t in row.split(','))
def val(e):return ' '.join(''.join(e.itertext()).split())
for _,entry in ET.iterparse(tei):
    if entry.tag.split('}')[-1]!='entry':continue
    for node in entry.iter():node.tag=node.tag.split('}')[-1]
    word=entry.find('.//orth')
    if word is None:continue
    key=val(word).lower()
    if not key or len(key)>90:continue
    if key=='class':print('CLASS XML',ET.tostring(entry,encoding='unicode')[:600],flush=True)
    entry_pos=entry.findall('./gramGrp/pos')
    for sense in entry.iter('sense'):
        ru=[val(q) for q in sense.findall('./cit/quote') if re.search('[а-яё]',val(q),re.I)]
        if not ru:continue
        row=', '.join(dict.fromkeys(ru[:5]))
        for tag in sense.findall('./gramGrp/pos') or sense.findall('./pos') or entry_pos:
            code=pos_names.get(val(tag).lower().rstrip('.'))
            if code:grammar[key,key_for(row[:180])].add(code)
        if row not in d[key] and len(d[key])<8:d[key].append(row[:180])
    entry.clear()
# Collapse permutations before ranking. Avoid mixing nominal and verbal senses.
d={k:variants(v) for k,v in d.items()}
d['garden']=['сад','огород','заниматься садоводством']
print('OFFLINE words',len(d),d.get('run'),flush=True)
assert len(d)>10000
(out/'COPYING.txt').write_bytes(fetch(base+'COPYING','COPYING').read_bytes())
pairs=collections.defaultdict(list)
corpus=fetch('https://www.manythings.org/anki/rus-eng.zip','rus-eng.zip')
lengths=collections.defaultdict(set)
for key in d:
    tokens=key.split()
    if 1<len(tokens)<=5:lengths[tokens[0]].add(len(tokens))
with zipfile.ZipFile(corpus) as z:
    for line in z.open('rus.txt'):
        parts=line.decode('utf8').strip().split('\t')
        if len(parts)!=3:continue
        en,ru,credit=parts
        if not 5<=len(en.split())<=14 or len(en)>120 or len(ru)>170 or not credit:continue
        tokens=re.findall("[a-z]+(?:'[a-z]+)?",en.lower())
        candidates=set(tokens)
        for i,t in enumerate(tokens):
            for size in lengths.get(t,()):
                if i+size<=len(tokens):candidates.add(' '.join(tokens[i:i+size]))
        for word in candidates:
            if word not in d:continue
            rows=pairs[word]
            if len(rows)<128 and all(x[0]!=en for x in rows):rows.append(parts)
print('OFFLINE contexts',len(pairs),flush=True)
assert len(pairs)>2000
buckets=[{} for _ in range(512)]
for word,meanings in d.items():
    buckets[zlib.crc32(word.encode())%512][word]=align(meanings,pairs.get(word,[]))
garden=buckets[zlib.crc32(b'garden')%512]['garden']
assert garden[0][0]=='сад' and garden[2][0]>=0, garden
print('OFFLINE aligned',sum(bool(v[2]) for b in buckets for v in b.values()))
tagged=0
for bucket in buckets:
    for word,row in bucket.items():
        parts=''
        for meaning in row[0]:
            tags=grammar.get((word,key_for(meaning)),set())
            parts+=next(iter(tags)) if len(tags)==1 else '-'
        if parts.strip('-'):
            row.append(parts)
            tagged+=len(parts.replace('-',''))
print('SENSE TAGS',tagged,flush=True)
for i,bucket in enumerate(buckets):
    (out/f'{i}.json').write_text(json.dumps(bucket,ensure_ascii=False,separators=(',',':')))
(out/'count.txt').write_text(str(len(d)))

from parts import build_parts
build_parts(buckets, fetch, out)
