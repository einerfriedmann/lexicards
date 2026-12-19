'use strict';
(() => {
 const button = $('findWord'), status = $('lookupStatus'), results = $('lookupResults');
 let sequence = 0, timer;
 function reset(message = '') {
  sequence++;
  clearTimeout(timer);
  button.disabled = false;
  status.textContent = message;
  results.replaceChildren();
 }
 $('fWord').addEventListener('input', () => reset());
 button.onclick = () => {
  reset();
  const word = $('fWord').value.trim(), id = sequence, card = editing;
  if (!word || word.length > 100) return reset('Введи слово или короткую фразу до 100 знаков.');
  const current = () => id === sequence && word === $('fWord').value.trim() && card === editing;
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
  if (!window.AndroidBridge?.lookupEnglish) return reset('Поиск доступен в приложении Android 0.9.0 и новее.');
  if (!window.AndroidBridge.lookupEnglish(word, id)) reset('Предыдущий поиск ещё идёт. Повтори через несколько секунд.');
 };
})();
