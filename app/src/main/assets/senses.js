'use strict';
// Original bilingual examples. Keep each meaning and its context together.
const localMeanings = {
 "garden":["/ˈɡɑːdən/",["сад","We had breakfast in the garden.","Мы позавтракали в саду.","n"],["огород","We grow tomatoes in our vegetable garden.","Мы выращиваем помидоры на огороде.","n"],["заниматься садоводством","My dad loves to garden on weekends.","Папа любит заниматься садоводством по выходным.","v"]],
 "run":["/rʌn/",["бегать","I run before work three times a week.","Я бегаю перед работой три раза в неделю.","v"],["управлять, вести дело","My cousins run a small café together.","Мои двоюродные братья вместе управляют небольшим кафе.","v"],["ходить по расписанию","Does this bus run on Sundays?","Этот автобус ходит по воскресеньям?","v"],["пробежка","I went for a run before breakfast.","Я вышел на пробежку до завтрака.","n"]],
 "get":["/ɡet/",["получать","Did you get my message?","Ты получил моё сообщение?","v"],["добираться","How do we get to the station?","Как нам добраться до вокзала?","v"],["понимать","I still don’t get the joke.","Я до сих пор не понимаю шутку.","v"],["становиться","My hands get cold really quickly.","У меня очень быстро мёрзнут руки.","v"]],
 "take":["/teɪk/",["взять с собой","Take an umbrella just in case.","Возьми зонт на всякий случай.","v"],["занимать время","How long does it take to get there?","Сколько времени нужно, чтобы туда добраться?","v"],["ехать на транспорте","I usually take the train to work.","На работу я обычно езжу на электричке.","v"]],
 "hold":["/həʊld/",["подержать","Can you hold my bag for a second?","Можешь секунду подержать мою сумку?","v"],["вмещать","This room can hold thirty people.","В этой комнате помещается тридцать человек.","v"],["проводить мероприятие","We hold a meeting every Friday.","Каждую пятницу мы проводим собрание.","v"]],
 "miss":["/mɪs/",["скучать по кому-то","I miss my friends back home.","Я скучаю по друзьям, которые остались дома.","v"],["не успеть на транспорт","Hurry up or we’ll miss the bus.","Поторопись, а то мы опоздаем на автобус.","v"],["пропустить, не заметить","Did I miss anything important?","Я пропустил что-нибудь важное?","v"]],
 "charge":["/tʃɑːdʒ/",["заряжать","Can I charge my phone here?","Можно здесь зарядить телефон?","v"],["брать плату","How much do you charge for delivery?","Сколько вы берёте за доставку?","v"],["плата","There’s no extra charge for breakfast.","За завтрак доплачивать не нужно.","n"]],
 "book":["/bʊk/",["книга","I left my book on the train.","Я оставил книгу в поезде.","n"],["бронировать","Should we book a table for two?","Забронируем столик на двоих?","v"]],
 "bank":["/bæŋk/",["банк","The bank closes at four today.","Сегодня банк закрывается в четыре.","n"],["берег реки","We sat on the river bank until sunset.","Мы сидели на берегу реки до заката.","n"]],
 "light":["/laɪt/",["свет","Could you turn off the light?","Можешь выключить свет?","n"],["лёгкий","This bag is surprisingly light.","Эта сумка на удивление лёгкая.","a"],["зажигать","I’ll light the candles.","Я зажгу свечи.","v"]],
 "mean":["/miːn/",["значить","What does this sign mean?","Что означает этот знак?","v"],["иметь в виду","I know what you mean.","Я понимаю, что ты имеешь в виду.","v"],["злой, недобрый","That was a mean thing to say.","Сказать такое было жестоко.","a"]],
 "right":["/raɪt/",["правый","My right knee hurts.","У меня болит правое колено.","a"],["правильный","Are we on the right train?","Мы сели в нужный поезд?","a"],["право","You have the right to say no.","Ты вправе отказать.","n"]],
 "leave":["/liːv/",["уходить","We have to leave in ten minutes.","Нам нужно уходить через десять минут.","v"],["оставлять","Just leave the keys on the table.","Просто оставь ключи на столе.","v"]],
 "break":["/breɪk/",["сломать","Be careful not to break the handle.","Осторожно, не сломай ручку.","v"],["перерыв","Let’s take a short break.","Давай сделаем небольшой перерыв.","n"],["нарушать","I didn’t want to break my promise.","Я не хотел нарушать обещание.","v"]],
 "set":["/set/",["установить, настроить","I set my alarm for six.","Я поставил будильник на шесть.","v"],["набор","I bought a set of screwdrivers.","Я купил набор отвёрток.","n"],["накрывать на стол","Could you set the table?","Можешь накрыть на стол?","v"]],
 "mind":["/maɪnd/",["возражать","Do you mind if I open the window?","Ты не против, если я открою окно?","v"],["мнение, решение","I changed my mind about moving.","Я передумал переезжать.","n"]],
 "figure":["/ˈfɪɡə/",["цифра, показатель","Where did you get that figure?","Откуда у тебя эта цифра?","n"],["силуэт","I saw a dark figure by the door.","У двери я заметил тёмный силуэт.","n"]],
 "fine":["/faɪn/",["в порядке","I feel fine now.","Сейчас я чувствую себя нормально.","a"],["штраф","I had to pay a parking fine.","Мне пришлось заплатить штраф за парковку.","n"]],
 "match":["/mætʃ/",["матч","Did you watch the match last night?","Ты вчера вечером смотрел матч?","n"],["подходить по цвету","These shoes match your coat.","Эти туфли подходят к твоему пальто.","v"],["спичка","He struck a match in the dark.","Он чиркнул спичкой в темноте.","n"]],
 "convey":["/kənˈveɪ/",["передавать мысль или чувство","The photo doesn’t convey how cold it was.","По фотографии не понять, как там было холодно.","v"],["перевозить","These pipes convey water to the village.","По этим трубам вода поступает в деревню.","v"]],
 "reluctant":["/rɪˈlʌktənt/",["не желающий, делающий что-то неохотно","I was reluctant to ask for help again.","Мне не хотелось снова просить о помощи.","a"]],
 "glimpse":["/ɡlɪmps/",["мимолётный взгляд","I caught a glimpse of her on the platform.","Я мельком увидел её на платформе.","n"],["мельком увидеть","You can glimpse the lake between the trees.","Между деревьями можно разглядеть озеро.","v"]],
 "hold on":["/həʊld ɒn/",["подождать","Hold on, I’m looking for my keys.","Подожди, я ищу ключи.","f"],["держаться","Hold on tight when the bus starts moving.","Держись крепче, когда автобус тронется.","f"]],
 "pick up":["/pɪk ʌp/",["забрать","Can you pick me up at the station?","Можешь забрать меня с вокзала?","f"],["поднять","Could you pick up that towel?","Можешь поднять это полотенце?","f"],["научиться по ходу дела","I picked up some German at work.","На работе я немного нахватался немецкого.","f"]]
};
function offlineEntry(word){
 const entry=localMeanings[word.trim().toLowerCase()];
 if(!Array.isArray(entry))return null;
 const [ipa,...rows]=entry;
 return {local:true,ipa,translation:rows[0][0],senses:rows.map(([meaning,example,ru])=>({meaning,example,ru,definition:meaning}))};
}
