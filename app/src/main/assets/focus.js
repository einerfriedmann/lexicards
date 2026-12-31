'use strict';
function readField(id){
 const value=$(id).value.trim();
 if(value)speakFallback(value,'us');else $(id).focus();
}
(()=>{
 const word=$('fWord'), example=$('fExample'), ipa=$('fIpa'), deck=$('fDeck');
 const mirror=document.createElement('div');
 mirror.setAttribute('aria-hidden','true');mirror.id='exampleMirror';
 example.before(mirror);
 const fields=[word,$('fTranslation'),example,$('fExampleRu')];
 function update(){
  if(!$('add').getClientRects().length)return;
  word.style.fontSize=word.value.length>24?'26px':word.value.length>12?'34px':'';
  ipa.style.width=Math.max(5,ipa.value.length+1)+'ch';
  deck.style.width=Math.max(7,((deck.selectedOptions[0]?.textContent||'').length+2)*1.12)+'ch';
  for(const field of fields){
   field.style.height='auto';
   field.style.height=field.scrollHeight+2+'px';
  }
  const value=example.value,term=word.value.trim(),at=value.toLowerCase().indexOf(term.toLowerCase());
  window.showPart($('primaryPart'),term,value,null,$('fTranslation').value);
  for(const row of $('additionalExamples').children){
   window.showPart(row.querySelector('.pos-tag'),term,row.querySelector('[data-example-text]').value,null,row.querySelector('[data-meaning]').value);
  }
  const highlight=term && at>=0 && document.activeElement!==example;
  mirror.hidden=!highlight;
  example.classList.toggle('highlighted',!!highlight);
  if(highlight){
   const mark=document.createElement('mark');mark.textContent=value.slice(at,at+term.length);
   mirror.replaceChildren(value.slice(0,at),mark,value.slice(at+term.length));
  }
 }
 let frame;
 function refresh(){cancelAnimationFrame(frame);frame=requestAnimationFrame(update);}
 for(const type of ['input','focusin','focusout','change'])$('add').addEventListener(type,refresh);
 new MutationObserver(refresh).observe($('add'),{attributes:true,attributeFilter:['class']});
 for(const id of ['draftStatus','autoStatus','fDeck'])new MutationObserver(refresh).observe($(id),{childList:true,subtree:true,characterData:true});
 new MutationObserver(refresh).observe($('additionalExamples'),{childList:true});
 window.addEventListener('resize',refresh);
 word.addEventListener('keydown',e=>{if(e.key==='Enter'&&!e.isComposing){e.preventDefault();$('findWord').click();}});
 for(const sheet of document.querySelectorAll('.focus-sheet')){
  sheet.addEventListener('click',e=>{if(e.target===sheet && e.clientY<sheet.getBoundingClientRect().top)sheet.close();});
  const top=sheet.querySelector('.dialog-top');
  let drag=null;
  top.addEventListener('pointerdown',e=>{
   if(e.target.closest('button'))return;
   drag=e.clientY;top.setPointerCapture(e.pointerId);
  });
  top.addEventListener('pointermove',e=>{
   if(drag!==null)sheet.style.transform='translateY('+Math.max(0,e.clientY-drag)+'px)';
  });
  function release(e){
   if(drag!==null && e.type==='pointerup' && e.clientY-drag>70)sheet.close();
   drag=null;sheet.style.transform='';
  }
  top.addEventListener('pointerup',release);
  top.addEventListener('pointercancel',release);
  sheet.addEventListener('close',()=>{release({});refresh();});

 }
 window.refreshFocus=refresh;
 refresh();
})();
