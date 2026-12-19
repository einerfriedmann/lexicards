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
 const pending=new Map();
 let counter=0;
 try { toggle.checked=localStorage.getItem(key)==='yes'; } catch (_) {}
 const enabled = () => toggle.checked && typeof editing!=='undefined';
 function notify(message){info.textContent=message;}
 function translate(phrase,rowId=null){
  if (!enabled() || !window.AndroidBridge?.translateExample || !phrase.trim()) return;
  if (new TextEncoder().encode(phrase).length>500) return notify('Длинный пример оставлен без перевода.');
  const id=++counter, card=editing, first=editorFirstExampleId;
  pending.set(id, {card,first,rowId,phrase});
  setTimeout(()=>pending.delete(id),60000);
  AndroidBridge.translateExample(phrase,id);
 }
 window.exampleTranslated=(id,translation)=>{
  const task=pending.get(id); pending.delete(id);
  if (!task || !enabled() || task.card!==editing || task.first!==editorFirstExampleId) return;
  const row=task.rowId && Array.from($('additionalExamples').children).find(r=>r.dataset.exampleId===task.rowId);
  if (task.rowId && !row) return;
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
   const senses = data.senses || [];
   if (!data.translation && !data.ipa && !senses.length)
    return reset('Нет результатов. Проверь интернет или введи начальную форму слова.');
   status.textContent = [data.translation ? 'MyMemory · ' + data.translation : 'Нет перевода',
     data.ipa || '', senses.length ? 'Free Dictionary API' : 'Значений нет'].filter(Boolean).join(' · ');
   if(auto && enabled()){
    if(data.translation) cache(word,data);
    const example=senses.find(s=>s.example)?.example;
    const values={fTranslation:data.translation,fIpa:data.ipa,fExample:example};
    for(const [key,value] of Object.entries(values)){
     if(!value || $(key).value.trim() || (key==='fExample' && $('fExampleRu').value.trim())) continue;
     $(key).value=value;
     if(key==='fExample') translate(value);
     if(key==='fIpa') $('optionalCardFields').open=true;
    }
    rememberCardDraft();
    notify(data.translation?'Проверь перевод и пример перед сохранением.':'Нет перевода. Заполни его вручную.');
   }
   function offer(label, fields) {
    const b = document.createElement('button');
    b.type = 'button'; b.className = 'secondary full-width'; b.textContent = label;
    b.onclick = () => {
     if (!current()) return reset('Слово изменилось. Повтори поиск.');
     let updated = false;
     for (const [key, value] of Object.entries(fields)) {
      if (!value || $(key).value.trim()) continue;
      $(key).value = value;
      $(key).dispatchEvent(new Event('input',{bubbles:true}));
      updated = true;
     }
     if (updated) rememberCardDraft();
     status.textContent = updated ? 'Дополнил черновик. Проверь перед сохранением.' : 'Поля уже заполнены. Очисти нужное поле, чтобы заменить.';
    };
    results.append(b);
   }
   const fields = {fTranslation:data.translation, fIpa:data.ipa};
   if (data.translation || data.ipa) offer('Заполнить пустые поля',fields);
   for (const sense of senses) {
    const p = document.createElement('p');
    p.textContent = [sense.part, sense.definition, sense.example].filter(Boolean).join(' · ');
    results.append(p);
    if (sense.example) offer('Заполнить с этим примером',{...fields,fExample:sense.example});
   }
  };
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
