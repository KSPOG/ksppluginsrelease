/* Quest planner source, embedded into the standalone HTML by embed_tracker.py. */
const QUEST_BY_ID=new Map(QUEST_CATALOG.map(q=>[q.id,q]));
const COMBAT_TARGETS=['strength','ranged','magic'];
const QUEST_PRIORITY=['CHILDREN_OF_THE_SUN','X_MARKS_THE_SPOT','CLIENT_OF_KOUREND','IMP_CATCHER','WITCHS_POTION','THE_IDES_OF_MILK','DEMON_SLAYER','THE_GOLEM','SHADOW_OF_THE_STORM','THE_LOST_TRIBE','DEATH_TO_THE_DORGESHUUN','BIG_CHOMPY_BIRD_HUNTING','TEMPLE_OF_IKOV','ALFRED_GRIMHANDS_BARCRAWL','HORROR_FROM_THE_DEEP','THE_GIANT_DWARF','WATCHTOWER','RECIPE_FOR_DISASTER__SKRACH_UGLOGWEE','ZOGRE_FLESH_EATERS','A_TAIL_OF_TWO_CATS','ONE_SMALL_FAVOUR','CONTACT','A_KINGDOM_DIVIDED','THE_FINAL_DAWN'];
const PROTECTED_QUEST_SKILLS=new Set(['attack','defence','prayer','hitpoints']);
const questTitle=id=>QUEST_BY_ID.get(id)?.name||id.replace(/_/g,' ');
const skillTitle=k=>k[0].toUpperCase()+k.slice(1);
const qUrl=q=>'https://oldschool.runescape.wiki/w/'+q.link.split('/').map(encodeURIComponent).join('/');
const guideLink=(url,title)=>{const a=el('a','',title);a.href=url;a.target='_blank';a.rel='noopener noreferrer';return a;};
const questReward=q=>Object.entries(q.xp).map(([k,x])=>x.toLocaleString('en-GB')+' '+skillTitle(k)+' XP').concat(q.lamp?[`${fmt(q.lamp.xp)} XP × ${q.lamp.count} selectable (level ${q.lamp.min}+)`]:[]).join(' · ')||'No fixed XP recorded';
const providesCombat=q=>COMBAT_TARGETS.some(k=>(q.xp[k]||0)>0)||!!q.lamp;
function questState(id){
 if(live&&liveQuestStates[id])return liveQuestStates[id];
 if(id==='CHILDREN_OF_THE_SUN'&&state.childrenOfSun!==null)return state.childrenOfSun?'FINISHED':'NOT_STARTED';
 if(state.questManual[id])return state.questManual[id];
 return state.questStates[id]||'UNKNOWN';
}
function questLevel(k){
 if(state.skills[k])return state.skills[k].level;
 if(k==='hitpoints')return state.hp;
 if(state.protected[k])return levelFor(state.protected[k].xp);
 return (live&&state.allSkills[k]?.level)||state.questSkillManual[k]||state.allSkills[k]?.level||null;
}
function membershipAllowed(){return state.questMembership==='members'||(state.questMembership==='auto'&&countdown().ms>0);}
function isCompatible(q){
 return q?.status==='compatible'&&!Object.keys(q.xp).some(k=>PROTECTED_QUEST_SKILLS.has(k)||k==='choice')&&!Object.keys(q.req).some(k=>['attack','defence','prayer'].includes(k));
}
function unmet(q,levels=questLevel,done=id=>questState(id)==='FINISHED',qp=state.questPoints){
 const reasons=[];
 for(const id of q.pre)if(!done(id))reasons.push({type:'quest',id,text:'Complete '+questTitle(id)});
 for(const [k,l] of Object.entries(q.req)){const current=levels(k);if(current===null||current<l)reasons.push({type:'skill',skill:k,level:l,text:`${skillTitle(k)} ${l} required (current ${current??'unknown'})`});}
 if(q.qp>0&&(qp===null||qp<q.qp))reasons.push({type:'qp',level:q.qp,text:`${q.qp} quest points required (current ${qp??'unknown'})`});
 return reasons;
}
function questReadiness(q){
 if(questState(q.id)==='FINISHED')return {key:'done',label:'Completed'};
 if(q.status==='blocked')return {key:'blocked',label:'Incompatible'};
 if(!isCompatible(q))return {key:'review',label:q.status==='conditional'?'Conditional · review':'Not verified'};
 if(q.members&&!membershipAllowed())return {key:'membership',label:'Members only'};
 if(live&&liveJournalSupported&&questState(q.id)==='UNKNOWN')return {key:'pending',label:'Journal sync pending'};
 if(q.pre.some(id=>QUEST_BY_ID.get(id)?.status!=='compatible'&&questState(id)!=='FINISHED'))return {key:'review',label:'Check prerequisite'};
 if(unmet(q).length)return {key:'locked',label:'Requirements missing'};
 if(q.risk==='challenge')return {key:'challenge',label:'Combat preparation'};
 if(questState(q.id)==='IN_PROGRESS')return {key:'ready',label:'In progress'};
 return {key:'ready',label:'Levels / prerequisites met'};
}
function lampSuggestion(q,levels=questLevel){
 if(!q.lamp)return '';
 const eligible=COMBAT_TARGETS.filter(k=>(levels(k)||0)>=q.lamp.min);
 if(!eligible.length)return 'Save the lamp until an allowed skill reaches level '+q.lamp.min+'.';
 // Strength/Ranged first: use the one further from the configured goal, then Magic.
 const target=eligible.sort((a,b)=>{
 const remaining=k=>Math.max(0,xpFor(state.skills[k].goal)-(state.skills[k].xp??xpFor(state.skills[k].level)));
 const preferred=k=>k==='magic'&&eligible.some(x=>x!=='magic')?-1:remaining(k);
 return preferred(b)-preferred(a)||COMBAT_TARGETS.indexOf(a)-COMBAT_TARGETS.indexOf(b);
 })[0];
 return `Suggested reward: ${skillTitle(target)} (${fmt(q.lamp.xp)} XP × ${q.lamp.count}). Choose manually; never select Attack, Defence, Prayer or Hitpoints.`;
}
function xpHelp(skill,exclude){
 return QUEST_CATALOG.filter(q=>q.id!==exclude&&q.xp[skill]>0&&questReadiness(q).key==='ready'&&questState(q.id)!=='FINISHED'&&q.risk!=='challenge')
 .sort((a,b)=>b.xp[skill]-a.xp[skill]).slice(0,3);
}
function questPlanFor(target){
 const steps=[],finished=new Set(),visiting=new Set(),futureXp=new Map(),futureLevels=new Map();
 let futureQp=state.questPoints;
 const level=k=>futureLevels.get(k)??questLevel(k);
 const done=id=>finished.has(id)||questState(id)==='FINISHED';
 const add=(kind,title,detail='',q=null)=>steps.push({kind,title,detail,q:q?.id||null});
 const before=k=>state.skills[k]?.xp??(!live&&state.questSkillManual[k]?xpFor(state.questSkillManual[k]):state.allSkills[k]?.xp)??(questLevel(k)===null?null:xpFor(questLevel(k)));
 const addXP=(k,x)=>{const current=futureXp.get(k)??before(k);if(current===null)return;const next=Math.min(MAX_XP,current+x);futureXp.set(k,next);futureLevels.set(k,Math.max(level(k)||1,levelFor(next)));};
 function visit(id){
  if(done(id))return true;
  const q=QUEST_BY_ID.get(id);
  if(!q||!isCompatible(q)){add('block','Do not proceed: '+questTitle(id),q?.note||'Unverified prerequisite.',q);return false;}
  if(q.members&&!membershipAllowed()){add('block','Members required: '+q.name,'Choose an active members plan or defer until membership returns.',q);return false;}
  if(visiting.has(id)){add('block','Dependency cycle: '+q.name,'Verify prerequisites manually.',q);return false;}
  visiting.add(id);
  for(const p of q.pre)if(!visit(p)){visiting.delete(id);return false;}
  for(const [k,l] of Object.entries(q.req)){
   if(PROTECTED_QUEST_SKILLS.has(k)&&k!=='hitpoints'){add('block','Forbidden skill requirement',skillTitle(k),q);visiting.delete(id);return false;}
   const current=level(k);if(current===null||current<l){
    const help=xpHelp(k,q.id).filter(candidate=>!visiting.has(candidate.id)&&!done(candidate.id));
    const delta=current===null?null:Math.max(0,xpFor(l)-(futureXp.get(k)??before(k)??xpFor(current)));
    add('skill',(k==='hitpoints'?'Gain incidental Hitpoints through safe combat to ':'Train '+skillTitle(k)+' to ')+l,
      (current===null?'Enter or sync the current level.':`Current/planned ${current}; about ${fmt(delta)} XP remaining.`)+(help.length?' Available helpful quests: '+help.map(x=>x.name+' (+'+fmt(x.xp[k])+' XP)').join(', ')+'.':''),q);
    futureLevels.set(k,l);futureXp.set(k,xpFor(l));
   }
  }
  if(q.qp>0&&(futureQp===null||futureQp<q.qp)){
   const candidates=QUEST_CATALOG.filter(x=>x.id!==q.id&&x.qpr>0&&!visiting.has(x.id)&&!done(x.id)&&questReadiness(x).key==='ready'&&!x.combat).sort((a,b)=>b.qpr-a.qpr).slice(0,4);
   add('qp','Reach '+q.qp+' quest points',(futureQp===null?'Sync or enter quest points.':`Planned ${futureQp}; ${q.qp-futureQp} more needed.`)+(candidates.length?' Quick candidates: '+candidates.map(x=>x.name+' ('+x.qpr+' QP)').join(', ')+'.':''),q);
   futureQp=q.qp;
  }
  // The stock snapshot estimates preparation, never purchases or assumes alternative IDs.
  const stock=questItemsStatus(q);
  if(stockCanEstimate()){
   const lacking=stock.filter(x=>x.id>0&&x.qty>0&&x.count!==null&&x.count<x.qty);
   if(lacking.length){
    const missing=lacking.map(x=>`${x.qty-x.count} × ${x.name}`).join(', ');
    const priced=lacking.map(x=>({qty:x.qty-x.count,price:state.shopping.find(i=>i.itemId===x.id||stockName(i.name)===stockName(x.name))?.price}));
    const cost=priced.reduce((total,x)=>total+(x.price===null||x.price===undefined?0:x.price*x.qty),0);
    const cash=state.inventoryCoins!==null&&state.bankCoins!==null?Math.max(0,state.inventoryCoins+state.bankCoins-state.reserve):null;
    if(cash!==null&&cost>cash)add('fund','Fund supplies for '+q.name,`Known shortfall: ${gp(cost-cash)}. Review spare bank stock or collect safe drops; never bury bones. Unpriced items are not included.`,q);
    add('prep','Prepare supplies for '+q.name,missing+'. Based on last observed exact IDs; verify alternatives and items obtainable during the quest.',q);
   }
  }
  const prep=[q.risk==='challenge'?'Difficult combat on 1 Prayer / Defence; review the encounter before starting.':'',q.checks.length?'Manual checks: '+q.checks.join('; '):'',q.items.length?'Check required items in the selected quest details.':''].filter(Boolean).join(' ');
  add('quest','Complete '+q.name,[prep,questReward(q),lampSuggestion(q,level)].filter(Boolean).join(' · '),q);
  finished.add(id);visiting.delete(id);
  for(const [k,x] of Object.entries(q.xp))addXP(k,x);
  if(futureQp!==null)futureQp+=q.qpr;
  return true;
 }
 visit(target);return steps;
}
function sprintPlan(){
 const steps=[];const add=(kind,title,detail,q=null)=>steps.push({kind,title,detail,q});
 const members=membershipAllowed();
 const left=countdown().ms;
 if(members&&state.questMembership==='auto'&&left>0&&left<=15*60*1000&&!state.manual.return){add('travel','Return to F2P territory now','Bank at Varrock before the entered membership deadline.');return steps;}
 if(!state.manual.bank)add('bank','Check bank and prepare gear','Open your bank to sync coins, ammunition and food. Use items already owned before spending.');
 if(members&&questState('CHILDREN_OF_THE_SUN')!=='FINISHED')add('quest','Complete Children of the Sun','Unlock Varlamore and Gemstone Crab. No fixed combat XP.','CHILDREN_OF_THE_SUN');
 const bankKnown=state.stock.bank!==null&&state.stock.inventory!==null&&state.stock.equipment!==null;
 const ammo=stockSources.reduce((sum,k)=>sum+(state.stock[k]||[]).filter(i=>/\b(dart|darts|arrow|arrows|bolt|bolts|knife|knives)\b/i.test(i.name)).reduce((n,i)=>n+i.quantity,0),0);
 if(bankKnown&&state.inventoryCoins!==null&&state.bankCoins!==null&&state.inventoryCoins+state.bankCoins===0&&ammo===0&&state.skills.ranged.level<state.skills.ranged.goal)
  add('fund','Fund ranged ammunition','Train Strength against cows/chickens and sell hides or feathers; use existing tradeable spare stock. Never bury bones.');
 if(members&&!state.manual.crab)add('travel','Travel to Gemstone Crab','Use the route guide manually; south of Tal Teklan in Tlati Rainforest. Bring food and safe gear.');
 const stages=[['strength',10],['ranged',10],['strength',20],['ranged',20],['strength',40],['ranged',30],['ranged',40],['ranged',46],['strength',60],['ranged',60],['strength',state.skills.strength.goal],['ranged',state.skills.ranged.goal],['magic',state.skills.magic.goal]];
 const seen=new Set(),simulatedXp=new Map();for(const [k,n] of stages){const target=Math.min(n,state.skills[k].goal),key=k+':'+target;if(seen.has(key)||state.skills[k].level>=target)continue;seen.add(key);const s=state.skills[k],xp=Math.max(0,xpFor(target)-(simulatedXp.get(k)??s.xp??xpFor(s.level)));simulatedXp.set(k,xpFor(target));const detail=k==='strength'?'Choose Strength-only aggressive melee. Iron scimitar or a wieldable warhammer; upgrade by Strength level.':k==='ranged'?'Use Rapid / Accurate Ranged, never Longrange; restock compatible arrows, darts or bolts.':'Use normal spell casting, never defensive casting.';add('skill','Train '+skillTitle(k)+' to '+target,`${fmt(xp)} additional XP · ${(xp/Math.max(1,effectiveRate(k))).toFixed(1)} h estimated. ${members?'Gemstone Crab if unlocked.':'F2P low-level monsters or safespots.'} ${detail}`);}
 return steps;
}
function defaultQuestTarget(){
 if(state.questTarget&&QUEST_BY_ID.has(state.questTarget)&&questState(state.questTarget)!=='FINISHED')return state.questTarget;
 // Ready, ordinary quests precede time-consuming skill grinds or dangerous boss chains.
 const ready=QUEST_CATALOG.filter(q=>questReadiness(q).key==='ready');
 for(const id of QUEST_PRIORITY)if(ready.some(q=>q.id===id))return id;
 if(ready.length)return ready.sort((a,b)=>Number(b.qpr)-Number(a.qpr)||Number(a.combat)-Number(b.combat)||a.name.localeCompare(b.name))[0].id;
 const later=QUEST_CATALOG.filter(q=>isCompatible(q)&&questState(q.id)!=='FINISHED'&&(!q.members||membershipAllowed())&&q.risk!=='challenge'&&questReadiness(q).key!=='pending');
 return later.sort((a,b)=>unmet(a).length-unmet(b).length||(QUEST_PRIORITY.indexOf(a.id)<0?999:QUEST_PRIORITY.indexOf(a.id))-(QUEST_PRIORITY.indexOf(b.id)<0?999:QUEST_PRIORITY.indexOf(b.id)))[0]?.id||null;
}
let questInspect=null,questListKey='',questDetailKey='',questPlanKey='',questSkillKey='';
function appendText(parent,label,content){if(!content)return;const row=el('div','quest-fact');row.append(el('strong','',label),el('span','',content));parent.append(row);}
function questItemsStatus(q){
 const available=state.stock.inventory!==null||state.stock.equipment!==null||state.stock.bank!==null;
 return q.items.map(item=>{
 const count=available&&item.id>0?stockSources.reduce((n,k)=>n+(state.stock[k]||[]).filter(x=>x.id===item.id).reduce((sum,x)=>sum+x.quantity,0),0):null;
 return {...item,count};
 });
}
function renderQuestPlan(){
 $('questMode').value=state.questMode;$('questMembership').value=state.questMembership;
 value($('questPoints'),state.questPoints);$('questPoints').disabled=live&&liveQuestPoints!==null;
 const ready=QUEST_CATALOG.filter(q=>questReadiness(q).key==='ready').length;
 const compatible=QUEST_CATALOG.filter(isCompatible).length;
 const done=QUEST_CATALOG.filter(q=>isCompatible(q)&&questState(q.id)==='FINISHED').length;
 $('questProgress').textContent=`${done}/${compatible} compatible completed · ${ready} ready by requirements`;
 $('questSyncNote').textContent=live&&state.questObservedAt?`Journal scanning in Microbot · ${Object.keys(liveQuestStates).length} states currently observed. Quest point and skill changes update the roadmap automatically.`:'Cached/manual progress. Open the live tracker for journal state; manually mark quests or enter prerequisite levels here.';
 const target=state.questMode==='quests'?defaultQuestTarget():null;
 const steps=state.questMode==='sprint'?sprintPlan():(target?questPlanFor(target):[]);
 $('questPlanHeading').textContent=state.questMode==='sprint'?'Membership sprint':target?'Route to '+questTitle(target):'Quest progression';
 $('questNext').textContent=steps.length?'Next: '+steps[0].title:'No remaining steps in this route. Adjust targets or choose another quest.';
 $('questNextDetail').textContent=steps[0]?.detail||''; $('nextHeadline').textContent=steps.length?'Next: '+steps[0].title:'Route targets complete';
 $('clearQuestTarget').disabled=!state.questTarget;
 const key=JSON.stringify(steps);
 if(key!==questPlanKey){questPlanKey=key;const box=$('questPlanSteps');box.replaceChildren();for(const [i,s] of steps.entries()){
  const row=el('div','quest-step'+(i===0?' current':'')+(s.kind==='block'?' blocked':''));const head=el('strong','',`${i+1}. ${s.title}`);row.append(head,el('p','muted',s.detail));
  if(s.kind==='skill'){const skillMatch=s.title.match(/^Train ([A-Za-z]+) to /);if(skillMatch)row.append(guideLink('https://oldschool.runescape.wiki/w/'+skillMatch[1]+'_training','Training guide ↗'));}
  if(s.q){const b=el('button','small','Quest details');b.addEventListener('click',()=>{questInspect=s.q;renderQuestDetail();});row.append(b);}box.append(row);
 }}
 const query=$('questSearch').value.trim().toLowerCase(),filter=$('questFilter').value||'compatible';
 const visible=QUEST_CATALOG.filter(q=>{
  const r=questReadiness(q);return (!query||q.name.toLowerCase().includes(query))&&
   (filter==='all'||filter==='compatible'&&isCompatible(q)||filter==='xp'&&isCompatible(q)&&providesCombat(q)||filter==='ready'&&r.key==='ready'||filter==='done'&&r.key==='done'||filter==='blocked'&&q.status==='blocked'||filter==='review'&&['conditional','review'].includes(q.status));
 }).sort((a,b)=>{const rank=q=>({ready:0,challenge:1,locked:2,membership:3,pending:4,done:5,review:6,blocked:7})[questReadiness(q).key];return rank(a)-rank(b)||a.name.localeCompare(b.name);});
 const listKey=JSON.stringify([visible.map(q=>[q.id,questReadiness(q).key,questState(q.id)]),questInspect,filter,query]);
 if(listKey!==questListKey){questListKey=listKey;const list=$('questList');list.replaceChildren();for(const q of visible){
  const r=questReadiness(q),button=el('button','quest-row'+(questInspect===q.id?' selected':''));const body=el('div');body.append(el('strong','',q.name),el('small','muted',`${q.members===null?'World unknown':q.members?'Members':'F2P'} · ${q.mini?'Miniquest':q.qpr+' QP'}${providesCombat(q)?' · combat XP':''}`));button.append(body,el('span','tag quest-'+r.key,r.label));button.addEventListener('click',()=>{questInspect=q.id;renderQuestPlan();});list.append(button);
 }}
 $('questCount').textContent=visible.length+' of '+QUEST_CATALOG.length+' journal entries';
 if(!questInspect&&target)questInspect=target;
 renderQuestDetail();renderQuestSkills();
}
function renderQuestDetail(){
 const q=QUEST_BY_ID.get(questInspect);const panel=$('questDetail');
 const key=JSON.stringify(q?[q.id,questReadiness(q),questState(q.id),unmet(q),questItemsStatus(q),lampSuggestion(q),live,liveQuestStates[q.id],state.questTarget]:null);
 if(key===questDetailKey)return;questDetailKey=key;panel.replaceChildren();
 if(!q){panel.append(el('p','muted','Select a quest to see requirements, rewards, supplies and guide.'));return;}
 const r=questReadiness(q);panel.append(el('h3','',q.name),el('span','tag quest-'+r.key,r.label),el('p',q.status==='blocked'?'quest-danger':'notice',q.note));
 appendText(panel,'Rewards',questReward(q));
 appendText(panel,'Quest points',q.qpr?String(q.qpr):q.mini?'Miniquest':'Not recorded');
 if(q.lamp)appendText(panel,'XP choice',lampSuggestion(q));
 appendText(panel,'Quest prerequisites',q.pre.map(id=>questTitle(id)+(questState(id)==='FINISHED'?' ✓':'')).join(' · ')||'None recorded');
 appendText(panel,'Skill requirements',Object.entries(q.req).map(([k,l])=>skillTitle(k)+' '+l+' (current '+(questLevel(k)??'unknown')+')').join(' · ')||'None recorded');
 if(q.qp)appendText(panel,'Quest point requirement',q.qp+' QP');
 if(q.checks.length)appendText(panel,'Other checks',q.checks.join(' · '));
 if(q.start)appendText(panel,'Start tile',q.start.join(', ')+' (confirm in guide)');
 if(q.combat)appendText(panel,'Combat','Required or possible; review the encounter and use a safe style.');
 const missing=unmet(q);if(missing.length)appendText(panel,'Remaining prerequisites',missing.map(x=>x.text).join(' · '));
 if(q.items.length){panel.append(el('strong','','Required items (verify alternatives and quest-provided items)'));const list=el('ul','quest-items');for(const item of questItemsStatus(q)){list.append(el('li','',`${item.qty>0?item.qty+' × ':''}${item.name}${item.count!==null?' · observed '+fmt(item.count):''}`));}panel.append(list);}
 const actions=el('div','quest-actions');
 const plan=el('button','primary small','Plan this quest');plan.disabled=!isCompatible(q)||r.key==='done';plan.addEventListener('click',()=>{state.questTarget=q.id;state.questMode='quests';save();renderQuestPlan();});actions.append(plan);
 const mark=el('button','small',questState(q.id)==='FINISHED'?'Mark incomplete':'Mark completed');mark.disabled=live&&!!liveQuestStates[q.id];mark.addEventListener('click',()=>{state.questManual[q.id]=questState(q.id)==='FINISHED'?'NOT_STARTED':'FINISHED';if(q.id==='CHILDREN_OF_THE_SUN'){state.childrenOfSun=null;state.manual.sun=state.questManual[q.id]==='FINISHED';}save();renderInputs();});actions.append(mark);
 actions.append(guideLink(qUrl(q),'Open Wiki guide ↗'));panel.append(actions);
 if(q.items.length){const add=el('button','small','Add listed supplies to shopping');add.disabled=!isCompatible(q);add.addEventListener('click',()=>{for(const item of q.items){if(item.id<=0||item.qty<=0||state.shopping.length>=150||state.shopping.some(x=>x.itemId===item.id||stockName(x.name)===stockName(item.name)))continue;state.shopping.push({id:uid(),name:txt(item.name,100),itemId:item.id,qty:item.qty,price:null,owned:false});}buildShopping();save();renderDerived();});panel.append(add);}
}
function renderQuestSkills(){
 const fields=Object.keys(Object.fromEntries(QUEST_CATALOG.flatMap(q=>Object.entries(q.req)))).filter(k=>!COMBAT_TARGETS.includes(k)&&!PROTECTED_QUEST_SKILLS.has(k)).sort();
 const key=JSON.stringify([fields,fields.map(k=>[k,questLevel(k),live&&!!state.allSkills[k]])]);
 if(key===questSkillKey)return;questSkillKey=key;const box=$('questSkillInputs');box.replaceChildren();for(const k of fields){const label=el('label','quest-skill');label.append(el('span','',skillTitle(k)));const a=el('input');a.type='number';a.min=1;a.max=99;a.placeholder='Unknown';a.setAttribute('aria-label',skillTitle(k)+' prerequisite level');a.value=questLevel(k)??'';a.disabled=live&&!!state.allSkills[k];a.addEventListener('change',()=>{const v=nullable(a.value,1,99);if(v===null)delete state.questSkillManual[k];else state.questSkillManual[k]=v;save();renderQuestPlan();});label.append(a);box.append(label);}
}
for(const id of ['questMode','questMembership'])$(id).addEventListener('change',()=>{state[id]=$(id).value;save();renderQuestPlan();});
$('questPoints').addEventListener('change',()=>{state.questPoints=nullable($('questPoints').value,0,500);save();renderQuestPlan();});
$('questSearch').addEventListener('input',renderQuestPlan);$('questFilter').addEventListener('change',renderQuestPlan);
$('clearQuestTarget').addEventListener('click',()=>{state.questTarget=null;save();renderQuestPlan();});
