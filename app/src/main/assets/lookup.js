'use strict';
(() => {
 const button = $('findWord'), status = $('lookupStatus'), results = $('lookupResults');
 const sheet=$('wordLookup'),tools=$('choiceTools');
 const openSheet=()=>{
  if(!sheet.open)sheet.showModal();
  const content=sheet.querySelector?.('.sheet-content');
  if(content)content.scrollTop=0;
 };
 function done(){if(sheet.open)sheet.close();window.refreshFocus?.();}
 let suggestion=null;
 let sequence = 0, timer;
 function reset(message = '') {
  sequence++;
  clearTimeout(timer);
  button.disabled = false;
  status.textContent = message;
  if (message) $('autoStatus').textContent=message;
  tools.hidden=true;results.replaceChildren();
 }
 $('fWord').addEventListener('input', () => {reset();info.textContent='';});
 const toggle=$('autoFill'), info=$('autoStatus'), key='lexicards-auto-v2';
 $('openCambridge').onclick=()=>{
  const word=$('fWord').value.trim();
  if(!word || word.length>100) return notify('Сначала введи слово или короткую фразу.');
  if(window.AndroidBridge?.openCambridge) AndroidBridge.openCambridge(word);
  else window.open('https://dictionary.cambridge.org/dictionary/english-russian/'+encodeURIComponent(word.toLowerCase().replace(/\s+/g,'-')),'_blank','noopener');
 };
 const offline=$('offlineOnly');
 const hasPack=!!window.AndroidBridge?.offlineLookup;
 const localOnly=()=>hasPack && offline.checked;
 if(window.AndroidBridge?.scanImage)$('scanImage').classList.remove('hidden');
 if(hasPack){
  $('localMode').classList.remove('hidden');
  try{offline.checked=localStorage.getItem('lexi-network')!=='yes';}catch(_){}
  offline.onchange=()=>{
   if(!offline.checked && !confirm('Разрешить поиск в FreeDictionaryAPI.com, dictionaryapi.dev и MyMemory? При автозаполнении примеры также отправляются в MyMemory.'))offline.checked=true;
   try{localStorage.setItem('lexi-network',offline.checked?'no':'yes');}catch(_){}
   reset();pending.clear();
   notify(localOnly()?'Поиск и заполнение без сети.':'Сетевой поиск доступен.');
  };
 }
 const pending=new Map();
 let counter=0;
 try { toggle.checked=localStorage.getItem(key)==='yes'; } catch (_) {}
 const enabled = () => toggle.checked && typeof editing!=='undefined';
 function notify(message){info.textContent=message;if(message && sheet.open)status.textContent=message;window.refreshFocus?.();}
 function translate(phrase,rowId=null,gloss=false){
  if (localOnly() || !enabled() || !window.AndroidBridge?.translateExample || !phrase.trim()) return;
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
  try {return JSON.parse(localStorage.getItem('lexi-words-cache')||'[]').find(item=>item.version===2 && item.word===word && Date.now()-item.at<604800000)?.data;} catch (_) {}
 }
 function cache(word,data){
  try {
   const items=JSON.parse(localStorage.getItem('lexi-words-cache')||'[]').filter(item=>item.word!==word);
   localStorage.setItem('lexi-words-cache',JSON.stringify([{word,data,version:2,at:Date.now()},...items].slice(0,40)));
  } catch (_) {}
 }
 toggle.onchange=()=>{
  if (toggle.checked && !localOnly() && !confirm('Автозаполнение для «Поделиться» отправляет слова (до 100 знаков) в FreeDictionaryAPI.com, dictionaryapi.dev и MyMemory, а примеры — в MyMemory. Последние 40 слов с подсказками сохраняются на устройстве. Включить?')) toggle.checked=false;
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
 window.resetWordLookup=()=>{suggestion=null;reset();pending.clear();notify('');};
 button.onclick=()=>{openSheet();search(false);};
 $('meaningPicker').onclick=()=>{openSheet();if(!results.children.length && !button.disabled)search(false);};
 function search(auto,online=false) {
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
   const seen=new Set(), sentences=new Set(), senses=[];
   const norm=x=>x.toLowerCase().replace(/[^\p{L}\p{N}]+/gu,' ').trim();
   const needle=norm(word);
   function rank(sentence){
    const n=sentence.split(/\s+/).length;
    if(sentence.length<6 || sentence.length>180 || n<2 ||
       /https?:|\[\[|<[^>]+>|\{\{|(^|\s)\d{4}:|[…]|\.{3}|[\t\n]/i.test(sentence))return -1;
    const contains=(' '+norm(sentence)+' ').includes(' '+needle+' ');
    const complete=/[.!?]["”’']?$/.test(sentence);
    return 1+Number(contains)*3+Number(complete)*4+Number(n>=5 && n<=15)*4+Number(n>=3 && n<=22)*2;
   }
   const ranked=[];
   for(const raw of data.senses||[]){
    const definition=(raw.definition||'').trim();
    if(!definition)continue;
    const choices=[...new Set((raw.choices||[raw.example||'']).map(x=>x.trim()).filter(x=>rank(x)>0))]
      .sort((a,b)=>rank(b)-rank(a));
    const example=choices[0]||'';
    const score=(example?10+rank(example):0)+(raw.meaning?8:0)+(raw.ru?5:0);
    ranked.push({...raw,definition,example,choices,score});
   }
   for(const row of data.local?ranked:ranked.sort((a,b)=>b.score-a.score)){
    const key=norm(row.definition);
    if(seen.has(key))continue;
    row.choices=row.choices.filter(x=>!sentences.has(norm(x)));
    if(row.example && !row.choices.length)continue;
    seen.add(key);
    row.example=row.choices[0]||'';
    if(row.example)sentences.add(norm(row.example));
    senses.push(row);
    if(senses.length===12)break;
   }
   const wiki=senses.some(x=>x.source==='wiki');
   if (!data.translation && !data.ipa && !senses.length)
    return reset('Нет результатов. Проверь интернет или введи начальную форму слова.');
   const multiple=senses.length>1;
   status.textContent = data.local && !data.pack ? '' : [data.pack?'FreeDict · '+data.lemma:data.local?'Примеры LexiCards':wiki?'FreeDictionaryAPI.com':'Словарный поиск',data.ipa,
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
    const linked=matchPair(meaning);
    const phrase=sense.example||linked?.[0]||'', ru=sense.ru||linked?.[1]||'';
    const gloss=!sense.meaning && meaning===sense.definition;
    if(additional){
     if(additionalEditorExamples().some(e=>e.meaning===meaning && e.text===phrase) ||
       ($('fTranslation').value===meaning && $('fExample').value===phrase)) return notify('Это значение уже добавлено.');
     const rowId=uid();
     appendExampleEditorRow({id:rowId,meaning,text:phrase,translation:ru},false);
     if(data.pack)pairTarget=linked?null:rowId;
     rememberCardDraft();
     if(!ru)translate(phrase,rowId);
     if(gloss)translate(meaning,rowId,true);
     notify(data.pairs?.length && !linked?'Выбери пример для «'+meaning+'».':'Значение добавлено ниже. Проверь перевод.');
    }else{
     if(data.pack)pairTarget=null;
     const replace=untouched() || (!$('fExample').value.trim() && !$('fExampleRu').value.trim());
     const values={fTranslation:meaning};
     if(replace || !data.pack){
      values.fExample=phrase;values.fExampleRu=ru;
     }
     if(Object.entries(values).some(([k,v])=>$(k).value.trim() && $(k).value!==v && (k==='fTranslation'||!untouched()))
       && !confirm('Применить выбранное значение? Изменяемые поля будут заменены.'))return;
     if('fExample' in values)rememberSuggestion(phrase,ru);
     for(const [k,v] of Object.entries(values))$(k).value=v;
     if(!$('fIpa').value.trim() && data.ipa)$('fIpa').value=data.ipa;
     rememberCardDraft();
     if(!ru)translate(phrase);
     if(gloss)translate(meaning,null,true);
     if(ru)$('optionalCardFields').open=true;
     notify(data.pack && !linked?'Для этого значения нет уверенного совпадения. Выбери пример вручную.':'');
    }
    if(additional && pairs.length && !linked){
     status.textContent='Выбери пример для «'+meaning+'».';
     results.querySelector?.('.pair-option')?.scrollIntoView({block:'nearest'});
    }else done();
   }
   if(enabled() && !data.local && senses.length)cache(word,{...data,senses});
   const pairs=(data.pairs||[]).filter(([en,ru])=>en?.trim() && ru?.trim());
   function matchPair(meaning){
    if(!data.pack)return null;
    const index=senses.find(x=>x.meaning===meaning)?.pairIndex;
    return Number.isInteger(index) && index>=0 ? data.pairs[index] : null;
   }
   function rememberSuggestion(en,ru){
    suggestion=en?{word,first,card,en,ru}:null;
   }
   const untouched=()=>suggestion && suggestion.word===word && suggestion.first===first &&
     suggestion.card===card && $('fExample').value===suggestion.en && $('fExampleRu').value===suggestion.ru;
   if(auto && enabled()){
    const existing=$('fTranslation').value.trim();
    const matches=senses.filter(x=>matchPair(x.meaning||''));
    const sense=senses.find(x=>existing && x.meaning===existing) || matches[0] ||
      senses.find(x=>x.example) || senses[0];
    const fields={fIpa:data.ipa};
    const free=!$('fExample').value.trim() && !$('fExampleRu').value.trim() && (!existing || senses.some(x=>x.meaning===existing) || !data.pack);
    if(!multiple || (data.pack ? matches.length===1 : sense?.example && sense.meaning)){
     fields.fTranslation=sense?.meaning||data.translation||sense?.definition;
    }
    if(free){
     const pair=matchPair(existing||sense?.meaning||'');
     fields.fExample=pair?.[0]||sense?.example;
     fields.fExampleRu=pair?.[1]||sense?.ru;
     rememberSuggestion(fields.fExample,fields.fExampleRu||'');
    }
    fill(fields);
    if(data.ipa || fields.fExampleRu)$('optionalCardFields').open=true;
    if(fields.fExample && !fields.fExampleRu)translate(fields.fExample);
    if(multiple && !$('fTranslation').value && !$('cardSettings').open)openSheet();
    notify(!free?'':!fields.fExample?(pairs.length?'Выбери пример вручную.':'Примера нет в словаре. Можно добавить свой.'):data.pack?'Проверь, подходит ли пример по смыслу.':'');
   }
   function action(parent,label,callback){
    const b=document.createElement('button');b.type='button';b.className='secondary';b.textContent=label;b.onclick=callback;
    parent.append(b);
   }
   let pairTarget=null;
   const options=[];
   let selected;
   function select(sense){
    selected=sense;
    for(const [item,button] of options)button.setAttribute('aria-pressed',String(item===sense));
    $('onlyExample').hidden=!sense.example;
   }
   for(const sense of senses){
    const box=document.createElement('section');box.className='sense-option';
    const pick=document.createElement('button');pick.type='button';pick.className='pick-sense';
    const copy=document.createElement('span');
    const title=document.createElement('b');title.textContent=sense.meaning||sense.definition;copy.append(title);
    if(sense.meaning && sense.meaning!==sense.definition){
     const gloss=document.createElement('em');gloss.textContent=sense.definition;copy.append(gloss);
    }
    const example=document.createElement('em');
    example.textContent=sense.example||matchPair(sense.meaning||'')?.[0]||'';
    if(example.textContent)copy.append(example);
    const translation=sense.ru||matchPair(sense.meaning)?.[1];
    if(translation){
     const translated=document.createElement('em');translated.textContent=translation;copy.append(translated);
    }
    pick.append(copy);pick.onclick=()=>select(sense);
    options.push([sense,pick]);box.append(pick);
    if(!data.local){
     const src=document.createElement('small');
     src.textContent=[sense.part,sense.source==='wiki'?'Wiktionary · FreeDictionaryAPI.com':'dictionaryapi.dev'].filter(Boolean).join(' · ');
     box.append(src);
    }
    if(sense.choices.length>1){
     let index=0;
     action(box,'Другой пример ('+sense.choices.length+')',()=>{
      index=(index+1)%sense.choices.length;
      example.textContent=sense.example=sense.choices[index];select(sense);
     });
    }
    results.append(box);
   }
   tools.hidden=!senses.length;
   if(senses.length)select(senses.find(x=>(x.meaning||x.definition)===$('fTranslation').value)||senses[0]);
   $('applySense').onclick=()=>choose(selected,false);
   $('appendMeaning').onclick=()=>choose(selected,true);
   $('onlyExample').onclick=()=>{
     const sense=selected;
     if(!valid())return reset();
     if(!$('fExample').value.trim() && !$('fExampleRu').value.trim()){
      fill({fExample:sense.example,fExampleRu:sense.ru,fIpa:data.ipa});
      if(!sense.ru)translate(sense.example);
     }else{
      const rowId=uid();
      appendExampleEditorRow({id:rowId,text:sense.example,translation:sense.ru||''});
      if(!sense.ru)translate(sense.example,rowId);
     }
     notify('Пример добавлен к основному значению.');done();
   };
   if(data.pairs?.length){
    const header=document.createElement('b');header.textContent='Все примеры Tatoeba · ручной выбор';results.append(header);
    for(const [text,translation,credit] of data.pairs){
     const item=document.createElement('section');item.className='sense-option pair-option';
     for(const [tag,line] of [['b',text],['p',translation],['small',credit]]){
      const el=document.createElement(tag);el.textContent=line;item.append(el);
     }
     action(item,'Добавить пример',()=>{
      if(!valid())return reset();
      if(pairTarget){
       const row=Array.from($('additionalExamples').children).find(el=>el.dataset.exampleId===pairTarget);
       if(row){
        const en=row.querySelector('[data-example-text]'),ru=row.querySelector('[data-example-translation]');
        if(!en.value.trim() && !ru.value.trim()){
         en.value=text;ru.value=translation;rememberCardDraft();
         notify('Пример добавлен к значению «'+row.querySelector('[data-meaning]').value+'».');
         pairTarget=null;done();
         return;
        }
       }
       pairTarget=null;
       return notify('Значение изменилось. Выбери его снова.');
      }
      if(untouched()){
       $('fExample').value=text;$('fExampleRu').value=translation;
       suggestion=null;rememberCardDraft();
      }else if(!$('fExample').value.trim() && !$('fExampleRu').value.trim()){
       fill({fExample:text,fExampleRu:translation});$('optionalCardFields').open=true;
      }else if($('fExample').value!==text && !additionalEditorExamples().some(e=>e.text===text)){
       appendExampleEditorRow({id:uid(),text,translation});rememberCardDraft();
      }
      notify('Пример с переводом добавлен.');done();
     });
     results.append(item);
    }
   }
   if(data.local && !localOnly() && window.AndroidBridge?.lookupEnglish)
    action(results,'Ещё значения из интернета',()=>search(false,true));
   if(wiki)action(results,'Wiktionary · CC BY-SA 4.0 ↗',()=>window.AndroidBridge?.openWiktionary?.(word));
   if(!data.local && (data.translation || data.ipa))action(results,data.translation?'Вставить перевод и IPA':'Вставить IPA',()=>{
    const changed=fill({fTranslation:data.translation,fIpa:data.ipa});
    if(changed)done();if(valid())notify(changed?'Заполнил пустые поля.':'Поля уже заполнены.');
   });
   window.refreshFocus?.();
  };
  const local=window.offlineEntry?.(word);
  if(local && !online)return window.lookupDone(id,local);
  if(hasPack && !online){
   window.offlineDone=(request,row)=>{
    if(request!==id || sequence!==id)return;
    if(!current())return reset();
    if(row)return window.lookupDone(id,{local:true,pack:true,lemma:row.lemma,pairs:row.pairs,
      senses:row.meanings.map((meaning,i)=>({meaning,definition:meaning,pairIndex:row.links?.[i]}))});
    if(localOnly())return reset('В офлайн-словаре не найдено. Попробуй начальную форму или включи сетевой поиск.');
    search(auto,true);
   };
   return AndroidBridge.offlineLookup(word,id);
  }
  if(localOnly())return reset();
  if(enabled()){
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
