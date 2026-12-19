'use strict';
(() => {
 const button = $('findWord'), status = $('lookupStatus'), results = $('lookupResults');
 let sequence = 0, timer;
 function reset(message = '') {
  sequence++;
  clearTimeout(timer);
  button.disabled = false;
  status.textContent = message;
  if (message) $('autoStatus').textContent=message;
  results.replaceChildren();
 }
 $('fWord').addEventListener('input', () => reset());
 const toggle=$('autoFill'), info=$('autoStatus'), key='lexicards-auto-v1';
 $('openCambridge').onclick=()=>{
  const word=$('fWord').value.trim();
  if(!word || word.length>100) return notify('Сначала введи слово или короткую фразу.');
  if(window.AndroidBridge?.openCambridge) AndroidBridge.openCambridge(word);
  else window.open('https://dictionary.cambridge.org/dictionary/english-russian/'+encodeURIComponent(word.toLowerCase().replace(/\s+/g,'-')),'_blank','noopener');
 };
 const pending=new Map();
 let counter=0;
 try { toggle.checked=localStorage.getItem(key)==='yes'; } catch (_) {}
 const enabled = () => toggle.checked && typeof editing!=='undefined';
 function notify(message){info.textContent=message;}
 function translate(phrase,rowId=null,gloss=false){
  if (!enabled() || !window.AndroidBridge?.translateExample || !phrase.trim()) return;
  if (new TextEncoder().encode(phrase).length>500) return notify('Длинный пример оставлен без перевода.');
  const id=++counter, card=editing, first=editorFirstExampleId;
  pending.set(id, {card,first,rowId,phrase,gloss});
  setTimeout(()=>pending.delete(id),60000);
  AndroidBridge.translateExample(phrase,id);
 }
 window.exampleTranslated=(id,translation)=>{
  const task=pending.get(id); pending.delete(id);
  if (!task || !enabled() || task.card!==editing || task.first!==editorFirstExampleId) return;
  const row=task.rowId && Array.from($('additionalExamples').children).find(r=>r.dataset.exampleId===task.rowId);
  if (task.rowId && !row) return;
  if(task.gloss){
   const dest=row?row.querySelector('[data-meaning]'):$('fTranslation');
   if(translation && dest.value===task.phrase){
    dest.value=translation;rememberCardDraft();
   }
   return;
  }
  const src=row?row.querySelector('[data-example-text]'):$('fExample');
  const dest=row?row.querySelector('[data-example-translation]'):$('fExampleRu');
  if (src.value!==task.phrase || dest.value.trim()) return;
  if (!translation) return notify('Пример сохранён без перевода. Можно заполнить вручную.');
  dest.value=translation;
  if (!row) $('optionalCardFields').open=true;
  rememberCardDraft();
 };
 function readCache(word){
  try {return JSON.parse(localStorage.getItem('lexi-words-cache')||'[]').find(item=>item.word===word)?.data;} catch (_) {}
 }
 function cache(word,data){
  try {
   const items=JSON.parse(localStorage.getItem('lexi-words-cache')||'[]').filter(item=>item.word!==word);
   localStorage.setItem('lexi-words-cache',JSON.stringify([{word,data},...items].slice(0,40)));
  } catch (_) {}
 }
 toggle.onchange=()=>{
  if (toggle.checked && !confirm('Автозаполнение для «Поделиться» отправляет слова (до 100 знаков) в MyMemory и Free Dictionary API, а примеры — в MyMemory. Последние 40 слов с подсказками сохраняются на устройстве. Включить?')) toggle.checked=false;
  try {localStorage.setItem(key,toggle.checked?'yes':'no');}catch(_){}
  reset();pending.clear();
  if (!toggle.checked) {try {localStorage.removeItem('lexi-words-cache');}catch(_){}}
  notify(toggle.checked?'Включено для новых отправок. Проверь перевод перед сохранением.':'Автозаполнение выключено.');
  if(toggle.checked && $('fWord').value.trim()) search(true);
 };
 window.onCardShare=(field,value,rowId)=>{
  if(field==='word') reset();
  if(!enabled()) return;
  if(field==='example') translate(value,rowId);
  else search(true);
 };
 window.resetWordLookup=()=>{reset();pending.clear();notify(enabled()?'Автозаполнение включено.':'По желанию · перевод, IPA и пример после «Поделиться».');};
 button.onclick=()=>search(false);
 function search(auto) {
  reset();
  const word = $('fWord').value.trim(), id = sequence, card = editing;
  if (!word || word.length > 100) return reset('Введи слово или короткую фразу до 100 знаков.');
  const first=typeof editorFirstExampleId==='undefined'?null:editorFirstExampleId;
  const current = () => (!auto || (enabled() && first===editorFirstExampleId)) && id === sequence && word === $('fWord').value.trim() && card === editing;
  if(auto) notify('Ищу перевод и пример…');
  button.disabled = true;
  status.textContent = 'Ищу перевод и примеры…';
  timer = setTimeout(() => reset('Истекло время поиска. Попробуй ещё раз.'), 25000);
  window.lookupDone = (request, data) => {
   if (request !== id || sequence !== id) return;
   if (!current()) return reset();
   clearTimeout(timer);
   button.disabled = false;
   const seen=new Set(), senses=[];
   for(const raw of data.senses||[]){
    const definition=(raw.definition||'').trim();
    if(!definition || seen.has(definition.toLowerCase())) continue;
    seen.add(definition.toLowerCase());
    const sentence=(raw.example||'').trim();
    const usable=sentence.length>=6 && sentence.length<=180 && sentence.split(/\s+/).length>=2 &&
      !/https?:|\[\[|<[^>]+>|\{\{|(^|\s)\d{4}:/i.test(sentence);
    senses.push({...raw,definition,example:usable?sentence:''});
   }
   senses.sort((a,b)=>Number(!!b.example)-Number(!!a.example));
   senses.splice(12);
   if (!data.translation && !data.ipa && !senses.length)
    return reset('Нет результатов. Проверь интернет или введи начальную форму слова.');
   const multiple=senses.length>1;
   status.textContent = [data.local?'Примеры LexiCards':'Free Dictionary API',data.ipa,
     !data.local && data.translation?'MyMemory · '+data.translation:'',multiple?'Выбери значение по контексту.':''].filter(Boolean).join(' · ');
   const valid=()=>current() && (first===null || first===editorFirstExampleId);
   function fill(fields){
    if(!valid()) return reset('Карточка изменилась. Повтори поиск.');
    let changed=false;
    for(const [key,value] of Object.entries(fields)){
     if(!value || $(key).value.trim() || (key==='fExample' && $('fExampleRu').value.trim()))continue;
     $(key).value=value;
     $(key).dispatchEvent(new Event('input',{bubbles:true}));
     changed=true;
    }
    if(changed)rememberCardDraft();
    return changed;
   }
   function choose(sense,additional){
    if(!valid())return reset('Карточка изменилась. Повтори поиск.');
    const meaning=sense.meaning || (multiple?sense.definition:data.translation||sense.definition);
    const phrase=sense.example||'', ru=sense.ru||'';
    const gloss=!sense.meaning && meaning===sense.definition;
    if(additional){
     if(additionalEditorExamples().some(e=>e.meaning===meaning && e.text===phrase) ||
       ($('fTranslation').value===meaning && $('fExample').value===phrase)) return notify('Это значение уже добавлено.');
     const rowId=uid();
     appendExampleEditorRow({id:rowId,meaning,text:phrase,translation:ru},false);
     rememberCardDraft();
     if(!ru)translate(phrase,rowId);
     if(gloss)translate(meaning,rowId,true);
     notify('Значение добавлено ниже. Проверь перевод.');
    }else{
     const values={fTranslation:meaning,fExample:phrase,fExampleRu:ru};
     if(Object.entries(values).some(([k,v])=>$(k).value.trim() && $(k).value!==v)
       && !confirm('Заменить основное значение и его пример? Дополнительные значения сохранятся.'))return;
     for(const [k,v] of Object.entries(values))$(k).value=v;
     if(!$('fIpa').value.trim() && data.ipa)$('fIpa').value=data.ipa;
     rememberCardDraft();
     if(!ru)translate(phrase);
     if(gloss)translate(meaning,null,true);
     if(ru)$('optionalCardFields').open=true;
     notify('Основное значение выбрано. Проверь перевод.');
    }
    $('wordLookup').open=false;
   }
   if(auto && enabled()){
    if(!data.local && data.translation)cache(word,data);
    const sense=senses[0];
    const fields={fIpa:data.ipa};
    const free=!$('fExample').value.trim() && !$('fExampleRu').value.trim();
    if(!multiple){
     fields.fTranslation=data.translation;
     if(free){fields.fExample=sense?.example;fields.fExampleRu=sense?.ru;}
    }
    fill(fields);
    if(data.ipa || fields.fExampleRu)$('optionalCardFields').open=true;
    if(fields.fExample && !fields.fExampleRu)translate(fields.fExample);
    if(multiple)$('wordLookup').open=true;
    notify(multiple?'Несколько значений. Выбери подходящий пример.':'Проверь перевод и пример перед сохранением.');
   }
   function action(parent,label,callback){
    const b=document.createElement('button');b.type='button';b.className='secondary';b.textContent=label;b.onclick=callback;
    parent.append(b);
   }
   if(data.translation || data.ipa)action(results,'Вставить перевод и IPA',()=>{
    const changed=fill({fTranslation:data.translation,fIpa:data.ipa});
    if(valid())notify(changed?'Заполнил пустые поля.':'Поля уже заполнены.');
   });
   for(const sense of senses){
    const box=document.createElement('section');box.className='sense-option';
    const title=document.createElement('b');title.textContent=[sense.part,sense.definition].filter(Boolean).join(' · ');box.append(title);
    for(const line of [sense.example,sense.ru]){
     if(!line)continue;
     const p=document.createElement('p');p.textContent=line;box.append(p);
    }
    const actions=document.createElement('div');actions.className='actions';
    action(actions,'Основное',()=>choose(sense,false));
    action(actions,'+ Значение',()=>choose(sense,true));
    if(sense.example)action(actions,'Только пример',()=>{
     if(!valid())return reset();
     if(!$('fExample').value.trim() && !$('fExampleRu').value.trim()){
      fill({fExample:sense.example,fExampleRu:sense.ru,fIpa:data.ipa});
      if(!sense.ru)translate(sense.example);
     }else{
      const rowId=uid();
      appendExampleEditorRow({id:rowId,text:sense.example,translation:sense.ru||''});
      if(!sense.ru)translate(sense.example,rowId);
     }
     notify('Пример добавлен к основному значению.');
    });
    box.append(actions);results.append(box);
   }
  };
  const local=window.offlineEntry?.(word);
  if(local)return window.lookupDone(id,local);
  if(auto){
   const cached=readCache(word);
   if(cached) return window.lookupDone(id,cached);
  }
  if (!window.AndroidBridge?.lookupEnglish) return reset('Поиск доступен в приложении Android 0.9.0 и новее.');
  function run(attempt){
   if(!current())return;
   if (!window.AndroidBridge.lookupEnglish(word,id)){
    if(auto && attempt<30) setTimeout(()=>run(attempt+1),400);
    else reset('Предыдущий поиск ещё идёт. Повтори через несколько секунд.');
   }
  }
  run(0);
 };
})();
