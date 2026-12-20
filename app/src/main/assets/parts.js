'use strict';
// Derived from the actual sentence. Never write grammar into translations or card storage.
(()=>{
 const labels={n:'существительное',N:'имя собственное',v:'глагол',a:'прилагательное',r:'наречие',
  f:'фразовый глагол',p:'местоимение',m:'модальный глагол',d:'определитель',c:'союз',u:'междометие',i:'предлог'};
 const hints=new Map();
 const codes=new Map(Object.entries({noun:'n',verb:'v',adjective:'a',adverb:'r',pronoun:'p',preposition:'i',
  conjunction:'c',interjection:'u',determiner:'d','phrasal verb':'f','proper noun':'N','modal verb':'m'}));
 function infer(word,text){
  const words=text.toLowerCase().replace(/’/g,"'").match(/[a-z]+(?:'[a-z]+)?/g)||[];
  const i=words.indexOf(word);
  if(i<0||i!==words.lastIndexOf(word))return '';
  const prev=words[i-1],next=words[i+1];
  if(['i','we','they','you','will','would','should','could','must',"won't","can't","don't","doesn't","didn't"].includes(prev)
     && !['can','will','may','must','should','would','could','do','to','the','a','an','and','or','not','often','always','never','just','only','all','really','also','still','both'].includes(word)
     && !word.endsWith('ly'))return 'v';
  if(['a','an','the','my','her','his','your','our','their','morning'].includes(prev)
    && (!next||['is','was','in','on','of','at','before','after','for','to','from','with'].includes(next)))return 'n';
  if(['very','really','too','quite','so'].includes(prev)&&word.endsWith('ly'))return 'r';
  return '';
 }
 const grammar=new Map();
 function byMeaning(word,meaning){
  const row=typeof localMeanings==='undefined'?null:localMeanings[word];
  const exact=Array.isArray(row)?row.slice(1).find(x=>x[0]===meaning)?.[3]:null;
  return exact||grammar.get(word+'|'+meaning);
 }
 window.registerGrammar=(word,meanings,parts)=>{
  meanings.forEach((meaning,i)=>{
   if(labels[parts?.[i]])grammar.set(word.trim().toLowerCase()+'|'+meaning,parts[i]);
  });
 };
 window.sentenceTag=(word,text)=>{
  let h=2166136261;
  for(const c of word+'|'+text)h=Math.imul(h^c.codePointAt(0),16777619)>>>0;
  return window.exampleTags?.[h];
 };
 window.compatibleExample=(word,meaning,text)=>{
  const part=byMeaning(word,meaning),tag=window.sentenceTag(word,text);
  return !part||!tag||part===tag||[part,tag].every(x=>x==='n'||x==='N');
 };
 window.showPart=(element,term,phrase,hint,meaning='')=>{
  if(!element)return;
  const word=(term||'').trim().toLowerCase(),text=(phrase||'').trim();
  const tag=codes.get(String(hint||'').toLowerCase());
  let code=word&&(byMeaning(word,meaning.trim())||tag);
  if(word&&text){
   const curated=typeof localMeanings==='undefined'?null:localMeanings[word];
   const explicit=Array.isArray(curated)?curated.slice(1).find(x=>x[1]===text)?.[3]:null;
   const key=word+'|'+text;
   if(tag)hints.set(key,tag);
   code=explicit||window.sentenceTag(word,text)||hints.get(key)||code||infer(word,text);
  }
  let label=labels[code]||'';
  if(!label&&word&&meaning&&meaning.split(',').every(t=>/^[а-яё]{3,}(?:ать|ять|ить|овать|ировать|еть)(?:ся)?$/i.test(t.replace(/́/g,'').trim())))
   label='вероятно, глагол';
  element.hidden=!label;
  if(element.textContent!==label)element.textContent=label;
 };
})();
