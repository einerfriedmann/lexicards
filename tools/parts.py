"""Generate offline word+sentence labels from the MIT-licensed NLTK English model.
Only labels for bundled examples are shipped. No user text enters this build.
"""
import hashlib, json, zipfile, re
from collections import defaultdict
from functools import lru_cache

def build_parts(buckets, fetch, out):
    name = 'averaged_perceptron_tagger_eng'
    model = fetch('https://raw.githubusercontent.com/nltk/nltk_data/gh-pages/packages/taggers/'+name+'.zip',name+'.zip')
    if hashlib.sha256(model.read_bytes()).hexdigest() != '6025f530624335c67d6547d44757b357b4e79bae030a0383e9887a92c1718f0b':
        raise ValueError('Unexpected English tagger model')
    with zipfile.ZipFile(model) as archive:
        weights, known = [json.loads(archive.read(f'{name}/{name}.{key}.json')) for key in ('weights','tagdict')]

    @lru_cache(maxsize=40000)
    def parse(sentence):
        raw = re.sub(r"(?i)(n't|'(?:s|d|ll|re|ve|m))\b", r' \1', sentence.replace('’',"'"))
        tokens = re.findall(r"'?\w+(?:'\w+)*|[^\s\w]",raw)
        # Model feature identifiers follow nltk.tag.perceptron.PerceptronTagger.
        ctx = ['-START-','-START2-'] + [w.lower() for w in tokens] + ['-END-','-END2-']
        tags = ['-START2-', '-START-']
        for i, token in enumerate(tokens,2):
            tag = known.get(token)
            if not tag:
                a,b,c,d,e = ctx[i-2:i+3]
                p,q = tags[-1], tags[-2]
                features = ['bias','i word '+c,'i suffix '+token[-3:],'i pref1 '+token[0],
                    'i-1 tag '+p,'i-2 tag '+q,'i tag+i-2 tag '+p+' '+q,'i-1 tag+i word '+p+' '+c,
                    'i-1 word '+b,'i-2 word '+a,'i+1 word '+d,'i+2 word '+e,
                    'i-1 suffix '+b[-3:],'i+1 suffix '+d[-3:]]
                scores = defaultdict(float)
                for key in features:
                    for label, weight in weights.get(key,{}).items():
                        scores[label] += weight
                tag = max(scores, key=lambda x:(scores[x],x))
            # The frequency dictionary can force a noun even after a modal.
            # A bare verb is expected in "will book a room" or "can light the fire".
            if (tags[-1]=='MD' and ctx[i+1] in {'a','an','the','my','your','our','their','his','her','it'}
                    and tag in {'NN','NNS','NNP','JJ'}):
                tag='VB'
            if tags[-1]=='DT' and ctx[i+1] in {'.','!','?',',','-END-'} and tag.startswith('VB'):
                tag='NN'
            tags.append(tag)
        return list(zip(ctx[2:-2],tags[2:]))

    codes={'NN':'n','NNS':'n','NNP':'N','NNPS':'N','MD':'m','PRP':'p','WP':'p',
           'DT':'d','WDT':'d','CC':'c','UH':'u','WRB':'r','PRP$':'d'}
    for family,code in [('VB','v'),('JJ','a'),('RB','r')]:
        codes.update({family+s:code for s in ('','D','G','N','P','Z','R','S')})
    def label(word,en):
        matches={codes.get(tag) for w,tag in parse(en) if w==word}
        return next(iter(matches)) if len(matches)==1 else None
    print('POS sample',parse('I read a book.'),parse('I will book a room.'),flush=True)
    assert label('book','I read a book.')=='n' and label('book','I will book a room.')=='v'
    labels={}
    for bucket in buckets:
        for word,row in bucket.items():
            pairs=row[1]
            if not re.fullmatch('[a-z]+',word):continue
            for en,_,_ in pairs:
                code=label(word,en)
                if not code:continue
                h=2166136261
                for char in (word+'|'+en):
                    h=((h^ord(char))*16777619)&0xffffffff
                if h in labels and labels[h]!=code:labels[h]=None
                else:labels[h]=code
    print('OFFLINE parts',len(labels),flush=True)
    assert len(labels)>12000
    (out/'parts.js').write_text('window.exampleTags='+json.dumps(labels,separators=(',',':'))+';')
