"""Conservative bilingual alignment at build time. An absent link means manual choice."""
import re
from functools import lru_cache

SKIP=set("это где как тут там быть были был была оно они для при или под над так что нет да его ему она еще все уже можно надо себя свои мой наш ваш есть тот этот очень когда кто если нам вам ней него раз чем мне нее тебя меня свою себе этом чтобы тоже только даже него кто-то что-то".split())

def clean(text):
    return text.lower().replace("ё","е").replace("\u0301","")

def tokens(s):
    return tuple(re.findall("[а-я]+",clean(s)))

@lru_cache(maxsize=60000)
def forms(word):
    # Recognize simple declensions/conjugations, never match arbitrary prefixes.
    if len(word)<3 or word in SKIP:return {}
    result={word:5}
    endings=""
    stem=word
    if word.endswith(("ать","ять","ить","еть")) and len(word)>=6:
        stem=word[:-2]
        endings="л ла ли ло ю ет ем ете ешь ют"
        if word.endswith("ить"):
            for e in "ит ишь им ите ят".split():result[word[:-3]+e]=3
    elif word.endswith(("ый","ая","ое","ые","ий")) and len(word)>=6:
        stem=word[:-2]
        endings="ый ая ое ые ой ого ому ом ым ыми ых ий яя ее ие ей его ему ем им ими их ую юю"
    elif word.endswith(("а","я","о","е","ь","й")) and len(word)>=4:
        stem=word[:-1]
        endings="у ю и е ы ой ей ом ем ам ям ах ях ами ями ов а я"
    elif word[-1] in "бвгджзклмнпрстфхцчшщ":
        endings="а у е ом ы и ов ам ами ах"
    if len(stem)>=3:
        for end in endings.split():result.setdefault(stem+end,3)
    return result

def variants(rows):
    out=[]
    seen=set()
    for row in rows:
        opts=tuple(dict.fromkeys(t.strip() for t in row.split(',') if t.strip()))
        key=frozenset(clean(x) for x in opts)
        if key and key not in seen:
            seen.add(key)
            out.append(', '.join(opts))
    return out

@lru_cache(maxsize=50000)
def terms(row):
    return [tuple(forms(w) for w in tokens(part) if forms(w)) for part in row.split(',')]

def score(row,words):
    best=0
    for part in terms(row):
        if not part:continue
        grades=[max((forms_for_word.get(w,0) for w in words),default=0) for forms_for_word in part]
        if all(grades):best=max(best,sum(grades))
    return best

def align(meanings,examples):
    picks={}
    for pair in examples:
        words=tokens(pair[1])
        ranks=[score(row,words) for row in meanings]
        top=max(ranks,default=0)
        if top and ranks.count(top)==1:
            i=ranks.index(top)
            if i not in picks or top>picks[i][0]:picks[i]=(top,pair)
    order=sorted(range(len(meanings)),key=lambda i:-picks.get(i,(0,))[0])
    pairs=[]
    for _,pair in [picks[i] for i in order if i in picks]+[(0,p) for p in examples]:
        if all(old[0]!=pair[0] for old in pairs):pairs.append(pair)
        if len(pairs)==max(3,len(picks)):break
    links=[pairs.index(picks[i][1]) if i in picks and picks[i][1] in pairs else -1 for i in order]
    return [[meanings[i] for i in order],pairs,links if picks else []]

if __name__=="__main__":
    assert variants(['са́д, огород','огород, сад'])==['са́д, огород']
    for phrase in ['Я в саду.', 'У меня большой сад.', 'Там два сада.']:
        m,p,links=align(['волосня','сад','огород'],[['garden',phrase,'test']])
        assert m[0]=='сад' and links==[0,-1,-1]
    assert not align(['сад','огород'],[['garden','Посади дерево.','test']])[2]
    assert not align(['сад, огород','сад, парк'],[['garden','Наш сад.','test']])[2]
    assert align(['банк','берег'],[['bank','На берегу.','test'],['the bank','В банке.','test']])[2]==[0,1]
