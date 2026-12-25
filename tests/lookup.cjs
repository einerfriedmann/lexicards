const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');

function harness(pack=false) {
 const fields = {}, calls = [];
 function $(id) {
  return fields[id] ||= {
   showModal(){this.open=true;},close(){this.open=false;},classList:{remove(){}},value:'',children:[],textContent:'',
   replaceChildren(){this.children=[];},
   append(node){this.children.push(node);},
   addEventListener(type, cb){this[type]=cb;},
   dispatchEvent(){}
  };
 }
 const ctx = { $, editorFirstExampleId:"primary", editing:null, document:{createElement:()=>({setAttribute(){},children:[],append(x){this.children.push(x);}})}, Event, setTimeout, clearTimeout,
  rememberCardDraft(){calls.push('save');},
  AndroidBridge:{lookupEnglish(word,id){calls.push([word,id]);return true;}}
 };
 ctx.window=ctx;
 if(pack)$("offlineOnly").checked=true; if(pack)ctx.AndroidBridge.offlineLookup=(word,id)=>calls.push(['offline',word,id]);
 vm.runInNewContext(fs.readFileSync(__dirname+'/../app/src/main/assets/lookup.js','utf8'),ctx);
 $('fWord').value = ' hold ';
 return {$,calls,ctx};
}

test('lookup is explicit and offers an editable example without replacing a translation',()=>{
 const {$,calls,ctx}=harness();
 $('fTranslation').value='держать';
 assert.deepEqual(calls,[]);
 $('findWord').onclick();
 assert.deepEqual(calls,[['hold',1]]);
 ctx.lookupDone(1,{translation:'хранить',ipa:'/həʊld/',senses:[{definition:'<img>',example:'Hold on!'}]});
 assert.equal($('fExample').value,'');
 $('onlyExample').onclick();
 assert.equal($('fExample').value,'Hold on!');
 assert.equal($('fTranslation').value,'держать');
 assert.equal($('fIpa').value,'/həʊld/');
 assert.equal(calls.at(-1),'save');
});

test('reject long text and ignore results for a different card',()=>{
 const {$,calls,ctx}=harness();
 $('fWord').value='x'.repeat(101);
 $('findWord').onclick();
 assert.equal(calls.length,0);
 $('fWord').value='run';
 $('findWord').onclick();
 ctx.editing='another-card';
 ctx.lookupDone(calls[0][1],{translation:'бежать'});
 assert.equal($('lookupResults').children.length,0);
});

test('partial response works and empty response leaves manual editor available',()=>{
 const {$,calls,ctx}=harness();
 $('findWord').onclick();ctx.lookupDone(1,{});
 assert.equal($('findWord').disabled,false);
 $('findWord').onclick();ctx.lookupDone(calls.at(-1)[1],{translation:'держать'});
 $('lookupResults').children[0].onclick();
 assert.equal($('fTranslation').value,'держать');
});

test('rank real sentences, discard duplicates, switch examples within the chosen sense',()=>{
 const {$,ctx}=harness();
 $('findWord').onclick();
 ctx.lookupDone(1,{senses:[
  {definition:'carry',example:'Can you hold my bag for a minute?'},
  {source:'wiki',definition:'support',meaning:'держать',choices:['hold it','Can you hold my bag for a minute?', 'Please hold my coat.','https://spam.example']},
  {source:'wiki',definition:'organise',meaning:'проводить',choices:['We hold a meeting every month.']}
 ]});
 const boxes=$('lookupResults').children.filter(x=>x.className==='sense-option');
 assert.equal(boxes.length,2);
 const box=boxes[0];
 box.children[0].onclick();
 assert.ok(box.children[0].children[0].children.some(x=>x.textContent==='Can you hold my bag for a minute?'));
 box.children.find(x=>x.textContent?.startsWith('Другой пример')).onclick();
 $('applySense').onclick();
 assert.equal($('fExample').value,'Please hold my coat.');
 assert.equal($('fTranslation').value,'держать');
});
test('offline miss stays local, paired example survives selecting a translation',()=>{
 const {$,calls,ctx}=harness(true);
 $('findWord').onclick();
 assert.deepEqual(calls,[['offline','hold',1]]);
 ctx.offlineDone(1,null);
 assert.equal(calls.length,1);
 $('findWord').onclick();
 ctx.offlineDone(calls.at(-1)[2],{lemma:'hold',meanings:['держать'],pairs:[['Hold this bag for me.','Подержи мою сумку.','credit']]});
 const boxes=$('lookupResults').children.filter(x=>x.className?.includes('sense-option'));
 boxes[0].children.at(-1).children[1].onclick();
 $('applySense').onclick();
 assert.equal($('fExampleRu').value,'Подержи мою сумку.');
 assert.equal($('fTranslation').value,'держать');
});

test('offline autofill chooses a bilingual pair even with several meanings',()=>{
 const {$,calls,ctx}=harness(true);
 $('autoFill').checked=true;
 ctx.onCardShare('word','hold');
 ctx.offlineDone(calls.at(-1)[2],{lemma:'hold',meanings:['держать','проводить'],links:[-1,1],
  pairs:[['Hold this.','Подержи это.','credit'],['We will hold a meeting.','Мы будем проводить собрание.','credit']]});
 assert.equal($('fExample').value,'We will hold a meeting.');
 assert.equal($('fExampleRu').value,'Мы будем проводить собрание.');
 assert.equal($('fTranslation').value,'проводить');
 assert.ok($('optionalCardFields').open);
 assert.ok(calls.includes('save'));
});

test('offline autofill leaves either half of a handwritten example alone',()=>{
 for(const key of ['fExample','fExampleRu']){
  const {$,calls,ctx}=harness(true);
  $('autoFill').checked=true;
  $('findWord').onclick();
  $(key).value='mine';
  ctx.offlineDone(calls.at(-1)[2],{lemma:'hold',meanings:['держать'],pairs:[['Hold this.','Держи.','credit']]});
  assert.equal($('fExample').value+$('fExampleRu').value,'mine');
 }
});

test('unlinked examples remain manual for ambiguous meanings',()=>{
 for(const pairs of [[],[['Hold this.','Держи.','credit']]]){
  const {$,calls,ctx}=harness(true);
  $('autoFill').checked=true;
  ctx.onCardShare('word','hold');
  ctx.offlineDone(calls.at(-1)[2],{lemma:'hold',meanings:['держать','вмещать'],pairs});
  assert.equal($('fExample').value,'');
  assert.equal($('fExampleRu').value,'');
  assert.equal($('fTranslation').value,'');
 }
});
test('switching a meaning swaps or removes only the suggested pair',()=>{
 const {$,calls,ctx}=harness(true);
 ctx.confirm=()=>true;
 $('autoFill').checked=true;
 ctx.onCardShare('word','hold');
 ctx.offlineDone(calls.at(-1)[2],{lemma:'hold',meanings:['держать','проводить','вмещать'],links:[1,0,-1],
  pairs:[['We hold a meeting.','Мы проводим собрание.','credit'],['Hold this.','Держи.','credit']]});
 const boxes=$('lookupResults').children.filter(x=>x.className==='sense-option');
 assert.equal($('fExampleRu').value,'Держи.');
 let last;
 for(const idx of [1,2,0]){
  if(last!==undefined)boxes[last].children[0].onclick();
  last=idx;
  boxes[idx].children[0].onclick();$('applySense').onclick();
  assert.equal($('fExampleRu').value,['Держи.','Мы проводим собрание.',''][idx]);
 }
 $('fExample').value='My own example.';
 boxes[0].children[0].onclick();boxes[1].children[0].onclick();$('applySense').onclick();
 assert.equal($('fExample').value,'My own example.');
});
test('a dictionary sense retains its part without a matching sentence',()=>{
 const {$,calls,ctx}=harness(true);
 vm.runInNewContext(fs.readFileSync(__dirname+'/../app/src/main/assets/parts.js','utf8'),ctx);
 $('findWord').onclick();
 ctx.offlineDone(calls.at(-1)[2],{lemma:'hold',meanings:['захват','держать'],parts:'nv',pairs:[]});
 const picks=$('lookupResults').children.filter(x=>x.className==='sense-option');
 const pick=picks[1].children[0];
 pick.onclick();
 const badge=pick.children[0].children.find(x=>x.className==='pos-tag');
 assert.equal(badge.textContent,'глагол');
 assert.equal(badge.hidden,false);
 pick.onclick();
 assert.equal(badge.hidden,true);
});
test('open up miss offers Cambridge without sending anything until tapped',()=>{
 const {$,calls,ctx}=harness(true);
 ctx.AndroidBridge.openCambridge=w=>calls.push(['cambridge',w]);
 $('autoFill').checked=true;
 $('fWord').value='open up';
 ctx.onCardShare('word','open up');
 const id=calls[0][2];
 ctx.offlineDone(id,null);
 assert.deepEqual(calls,[['offline','open up',id]]);
 assert.equal($('editorCambridge').hidden,false);
 $('editorCambridge').onclick();
 assert.deepEqual(calls.at(-1),['cambridge','open up']);
 assert.equal($('offlineOnly').checked,true);
 $('fWord').value='book';$('fWord').input();
 ctx.offlineDone(id,null);
 assert.equal($('editorCambridge').hidden,true);
 assert.equal($('lookupCambridge').hidden,true);
});
