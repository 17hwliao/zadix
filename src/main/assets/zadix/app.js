'use strict';
const byId=id=>document.getElementById(id);
let releaseHome='https://github.com/17hwliao/zadix/releases';
let releaseApi='https://api.github.com/repos/17hwliao/zadix/releases?per_page=20';
const native=location.hostname==='zadix.local';
let currentVersion='', currentBuild, port, state, noticeTimer, toggling=false;
let localRules, previewPermission=false, previewRunning=false, previewTile=false, updatePending=false;
let buttonAudio, hoverSoundAt=-Infinity, ruleFilesPromise;
const labels={overview:'概览',rules:'规则库',guide:'使用指南',settings:'设置'};
const categories={opening:'开屏广告',fullscreen:'全屏广告',partial:'局部广告',inline:'分段广告',mixed:'综合广告',other:'其他规则'};
const categoryCopy={
  fullscreen:'跳过应用内全屏弹窗广告。仅执行应用专属规则的安全节点点击，仅对下方勾选的应用生效。',
  partial:'跳过页面内浮窗与角落横幅广告。默认关闭以免干扰信息流，仅对下方手动勾选的应用生效。',
  inline:'处理两步反馈关闭类广告（3 秒内安全单次链）。默认关闭，仅对下方手动勾选的应用生效。',
  mixed:'处理综合类广告弹窗。仅执行应用专属规则的安全节点点击，仅对下方勾选的应用生效。',
  other:'处理非广告类提示弹窗。仅执行应用专属规则的安全节点点击，仅对下方勾选的应用生效。'
};
const sampleApps={
  opening:[['QQ','com.tencent.mobileqq'],['百度网盘','com.baidu.netdisk']],
  fullscreen:[['淘宝','com.taobao.taobao']],
  partial:[['哔哩哔哩','tv.danmaku.bili']],
  inline:[['知乎','com.zhihu.android']],
  mixed:[['京东','com.jingdong.app.mall']],
  other:[['汽水音乐','com.luna.music']]
};
const samplePaused=new Set(), sampleCategoryOn={}, sampleCategoryApps={};
for(const cat of Object.keys(categoryCopy)){
  sampleCategoryOn[cat]=false;
  sampleCategoryApps[cat]=new Set();
}
const pendingApps=new Map(), pendingMasters=new Map(), categoryState={};
let catalog=null, catalogRequestId=0, policyRev=0;
const master=byId('category-master-toggle');
const pending=new Set();
const dialog=byId('guide-dialog');
let dialogAction, dialogOrigin;
let releaseTag;
const lifetime=new AbortController();
const {signal}=lifetime;
const transition=window.PersonalFrontendTransition;
const fold=window.PersonalFrontendFold;
const soundToggle=byId('sound-toggle');
const downloads=new Map();
let soundEnabled=true, currentRouteKey, connectionTimer;
try{soundEnabled=localStorage.getItem('zadix_sound_enabled')!=='false';}catch{}
soundToggle.setAttribute('aria-pressed',String(soundEnabled));

function listen(target,type,listener,capture=false){
  target.addEventListener(type,listener,{signal,capture});
}
function setBusy(button,busy){
  button.disabled=busy;
  button.setAttribute('aria-busy',String(busy));
}
function playButtonTick(control,hover=false){
  if(!soundEnabled||document.hidden||signal.aborted||navigator.userActivation?.hasBeenActive===false||
     !control?.isConnected||control.matches(':disabled,[aria-disabled=true],[aria-busy=true]')||
     control.closest('[hidden],[inert]'))return;
  if(hover){
    const now=performance.now();
    if(now-hoverSoundAt < 90)return;
    hoverSoundAt=now;
  }
  try{
    buttonAudio??=new Audio('blog-button-tick.wav');
    buttonAudio.currentTime=0;
    buttonAudio.play()?.catch(()=>{});
  }catch{}
}
listen(document,'pointerover',event=>{
  if(event.pointerType!=='mouse')return;
  const control=event.target.closest('button,a[href]');
  if(control&&!control.contains(event.relatedTarget))playButtonTick(control,true);
});
// Native click covers keyboard, pointer and touch activation once.
listen(document,'click',event=>{
  const control=event.target.closest('button,a[href]');
  if(control!==soundToggle&&event.isTrusted)playButtonTick(control);
},true);
listen(soundToggle,'click',()=>{
  soundEnabled=!soundEnabled;
  soundToggle.setAttribute('aria-pressed',String(soundEnabled));
  try{localStorage.setItem('zadix_sound_enabled',String(soundEnabled));}catch{}
  if(soundEnabled)playButtonTick(soundToggle);
  else buttonAudio?.pause();
});
listen(document,'visibilitychange',()=>{
  if(document.hidden)buttonAudio?.pause();
  else fold.refresh();
});
listen(window,'pagehide',event=>{
  buttonAudio?.pause();
  if(event.persisted)return; // A cached page resumes with its original listeners.
  lifetime.abort();
  clearTimeout(noticeTimer);
  clearTimeout(connectionTimer);
  for(const op of [...pendingApps.values(),...pendingMasters.values()])clearTimeout(op.timer);
  for(const [url,timer] of downloads){
    clearTimeout(timer);
    URL.revokeObjectURL(url);
  }
  downloads.clear();
  port?.close();
  fold.destroy();
});
function text(id,value){byId(id).textContent=value;}
function feedback(id,message,error=false){const el=byId(id);el.textContent=message;el.dataset.error=String(error);}
function notice(message){clearTimeout(noticeTimer);text('notice',message);byId('notice').hidden=false;noticeTimer=setTimeout(()=>byId('notice').hidden=true,3800);}
function version(){
  const label=currentVersion?'v'+currentVersion+' · Build '+currentBuild:'正在读取版本';
  document.querySelectorAll('.version').forEach(el=>el.textContent=label);
}
const routeOrder={overview:0,rules:1,'rule-category':1.5,guide:2,settings:3};
function parseRoute(hash){
  const requested=hash.slice(1);
  const name=requested.startsWith('rules/')?requested.slice(6):'';
  if(Object.hasOwn(categories,name))return {page:'rule-category',nav:'rules',category:name,key:requested};
  const page=Object.hasOwn(labels,requested)?requested:'overview';
  return {page,nav:page,category:null,key:page};
}
function applyRoute({page,nav,category,key},direction=0){
  currentRouteKey=key;
  document.querySelectorAll('.page').forEach(el=>{
    const active=el.id===page;
    el.hidden=!active;
    el.classList.remove('pf-page-enter');
    if(active&&direction){
      el.dataset.enterDir=String(direction);
      void el.offsetWidth;
      el.classList.add('pf-page-enter');
    }
  });
  for(const a of document.querySelectorAll('.rail nav a')){
    if(a.hash==='#'+nav)a.setAttribute('aria-current','page');
    else a.removeAttribute('aria-current');
  }
  text('section-label',labels[nav]);
  document.title=(categories[category]||labels[nav])+' · Zadix';
  if(category)openCatalog(category);
  else catalog=null;
  byId('main').scrollTo(0,0);
  fold.refresh(byId(page));
}
async function handleRouteChange(){
  if(transition.isRunning())return;
  while(!signal.aborted){
    const next=parseRoute(location.hash);
    if(next.key===currentRouteKey)return;
    const prev=parseRoute('#'+(currentRouteKey||'overview'));
    const direction=(routeOrder[next.page]??0)<(routeOrder[prev.page]??0)?-1:1;
    if(dialog.open)dialog.close();
    try{
      await transition.play(()=>{if(!signal.aborted)applyRoute(next,direction);},{direction});
    }catch{
      if(!signal.aborted)notice('页面切换失败，请重新打开。');
      return;
    }
    if(!signal.aborted&&next.key===parseRoute(location.hash).key){
      transition.focus(byId(next.page).querySelector('h1'));
    }
  }
}
function zadixBack(){
  if(dialog.open){dialog.close();return true;}
  const target=parseRoute(location.hash);
  if(target.category){location.hash='rules';return true;}
  if(target.page!=='overview'){location.hash='overview';return true;}
  return transition.isRunning()||currentRouteKey!=='overview';
}
window.zadixBack=zadixBack;

function syncCategoryList(){
  let count=0;
  for(const el of document.querySelectorAll('[data-cat-state]')){
    const item=categoryState[el.dataset.catState];
    const known=item&&state?.phase!=='UNAVAILABLE';
    const on=Boolean(known&&item.on);
    if(on)count++;
    el.parentElement.dataset.active=String(on);
    el.textContent=!known?(state?.phase==='UNAVAILABLE'?'未连接 ›':'读取中 ›')
      :on?'已开启 · '+item.selectedCount+' 应用 ›'
      :item.selectedCount?'已关闭 · 预选 '+item.selectedCount+' ›':'已关闭 ›';
  }
  text('other-cats-summary',count?count+' 类已开启 · 按应用白名单':'默认关闭 · 按应用白名单');
}

function openCatalog(category){
  const opening=category==='opening';
  catalog={category,apps:new Map(),next:0,loading:false,ready:false,policyRev,route:++catalogRequestId};
  text('category-eyebrow',opening?'开屏控制':'按应用勾选');
  text('category-mode-chip',opening?'可按应用控制':'应用专属规则');
  text('category-title',categories[category]);
  byId('category-master-card').hidden=opening;
  text('category-risk-copy',categoryCopy[category]||'');
  byId('catalog-apps').replaceChildren();
  byId('catalog-card').hidden=true;
  byId('catalog-more').hidden=true;
  syncCatalog();
  if(!native||port)loadCatalog();
  else feedback('catalog-message','正在连接…');
}

function loadCatalog(){
  if(!catalog||catalog.loading||catalog.next<0)return;
  const {category,next}=catalog;
  catalog.loading=true;
  catalog.requestId=++catalogRequestId;
  feedback('catalog-message',next===0?'正在读取应用…':'');
  setBusy(byId('catalog-more'),true);
  if(!native){
    const opening=category==='opening';
    const apps=sampleApps[category].map(([label,packageName])=>({
      label,packageName,available:true,
      enabled:opening?!samplePaused.has(packageName):sampleCategoryApps[category].has(packageName)
    }));
    if(!opening)apps.push({label:'示例阅读器',packageName:'example.reader',available:false,
      reason:'暂不支持此版本或规则动作',enabled:false});
    catalogResult({requestId:catalog.requestId,category,apps,next:-1,policyRev,
      categoryOn:opening||sampleCategoryOn[category],selectedCount:sampleCategoryApps[category]?.size||0});
  } else if(!send('catalog:'+category+':'+next+':'+catalog.requestId)){
    catalogResult({requestId:catalog.requestId,error:'连接尚未建立，请重试。'});
  }
}

function syncCatalog(){
  if(!catalog)return;
  const {category,ready,apps}=catalog;
  const opening=category==='opening', item=categoryState[category];
  const on=opening||Boolean(item?.on);
  const disconnected=state?.phase==='UNAVAILABLE';
  const blocked=!ready||disconnected;
  const changing=pendingMasters.has(category);
  text('category-state',(native?'':'示例应用 · ')+(disconnected?'连接中断，请重新连接。'
    :opening?'开关在「实时跳过」开启时生效'
    :!ready?'正在读取分类设置…':on?(item?.selectedCount?'已选 '+item.selectedCount+' 个应用，开启「实时跳过」后生效。':'请勾选下方应用，仅对已勾选应用生效。')
    :'可先勾选应用，开启分类总开关后生效。'));
  if(!opening){
    byId('category-master-card').dataset.active=String(!blocked&&on);
    text('category-master-badge',disconnected?'未连接':!ready?'读取中':on?'已开启':'已关闭');
    setBusy(master,changing);
    master.disabled=blocked||changing;
    master.setAttribute('aria-pressed',String(on));
    master.textContent=changing?'正在保存…':on?'关闭该分类':'开启该分类';
  }
  for(const app of apps.values()){
    if(!app.button)continue;
    const busy=pendingApps.has(category+':'+app.packageName);
    setBusy(app.button,busy);
    app.button.disabled=busy||blocked;
    app.button.setAttribute('aria-pressed',String(app.enabled));
    app.button.textContent=busy?'处理中':on?(app.enabled?'已开启':'已关闭'):(app.enabled?'已预选':'未选');
  }
}

function addCatalogApp(app,fragment){
  if(catalog.apps.has(app.packageName))return;
  const item=document.createElement('li'), detail=document.createElement('div');
  item.className='catalog-app';
  const name=document.createElement('strong'), pkg=document.createElement('p');
  name.textContent=app.label;
  pkg.textContent=app.packageName;
  detail.append(name,pkg);
  item.append(detail);
  if(app.available){
    const button=document.createElement('button');
    button.className='secondary';
    button.type='button';
    button.setAttribute('aria-label',app.label+' · '+categories[catalog.category]);
    button.dataset.package=app.packageName;
    app.button=button;
    item.append(button);
  } else {
    const status=document.createElement('span');
    status.className='badge';
    status.textContent=app.reason||'无可用规则';
    item.append(status);
  }
  catalog.apps.set(app.packageName,app);
  fragment.append(item);
}

function catalogResult(result){
  if(!catalog?.loading||result.requestId!==catalog.requestId||
      (result.category&&result.category!==catalog.category))return;
  catalog.loading=false;
  const more=byId('catalog-more');
  setBusy(more,false);
  if(result.error||!Array.isArray(result.apps)){
    feedback('catalog-message',result.error||'无法读取应用列表，请重试。',true);
    more.textContent='重试';
    more.hidden=false;
    return;
  }
  const cat=catalog.category;
  if(result.policyRev<policyRev||(catalog.next>0&&result.policyRev!==catalog.policyRev)){
    openCatalog(cat);
    return;
  }
  policyRev=catalog.policyRev=result.policyRev;
  if(cat!=='opening')categoryState[cat]={on:result.categoryOn,selectedCount:result.selectedCount};
  const fragment=document.createDocumentFragment();
  for(const app of result.apps)addCatalogApp(app,fragment);
  byId('catalog-apps').append(fragment);
  catalog.next=result.next;
  catalog.ready=true;
  syncCatalog();
  syncCategoryList();
  byId('catalog-card').hidden=catalog.apps.size===0;
  fold.refresh(byId('catalog-card'));
  feedback('catalog-message',catalog.apps.size?'':state?.canExport?'没有此分类的应用。':'请先在规则库导入 .zadixsource 资料包。');
  more.textContent='加载更多';
  more.hidden=catalog.next<0;
}

function changeCategory(app){
  if(!catalog?.ready)return;
  const {category,route}=catalog, pkg=app?.packageName||'';
  const operations=app?pendingApps:pendingMasters;
  const key=app?category+':'+pkg:category;
  if(operations.has(key))return;
  const type=app?'cat-app':'cat-toggle', requestId=++catalogRequestId;
  const enabled=app?!app.enabled:!categoryState[category]?.on;
  const op={requestId,route};
  operations.set(key,op);
  syncCatalog();
  const reply={type,category,packageName:pkg,requestId,enabled};
  if(native){
    const command=type+':'+key+':'+Number(enabled)+':'+requestId;
    if(!send(command))return categoryResult({...reply,error:'连接尚未建立，请重试。'});
    op.timer=setTimeout(()=>categoryResult({...reply,error:'保存结果待确认，正在重新读取。',refresh:true}),6000);
    return;
  }
  if(!app)sampleCategoryOn[category]=enabled;
  else if(category==='opening')enabled?samplePaused.delete(pkg):samplePaused.add(pkg);
  else if(enabled)sampleCategoryApps[category].add(pkg);
  else sampleCategoryApps[category].delete(pkg);
  categoryResult({...reply,on:category==='opening'||sampleCategoryOn[category],
    selectedCount:sampleCategoryApps[category]?.size||0,policyRev:policyRev+1});
}

function categoryResult(data){
  const {category,packageName:pkg}=data, isApp=data.type==='cat-app';
  const operations=isApp?pendingApps:pendingMasters;
  const key=isApp?category+':'+pkg:category;
  const op=operations.get(key);
  if(!op||op.requestId!==data.requestId)return;
  clearTimeout(op.timer);
  operations.delete(key);
  const same=catalog?.category===category;
  if(data.error){
    notice(data.error);
    if(data.refresh){
      if(native)send('refresh');
      if(same)openCatalog(category);
      return;
    }
    if(same&&!pendingApps.size&&!pendingMasters.size){openCatalog(category);return;}
    if(same)syncCatalog();
    return;
  }
  if(data.refresh){
    if(native)send('refresh');
    if(same)openCatalog(category);
    return;
  }
  const latest=typeof data.policyRev==='number'&&data.policyRev>=policyRev;
  if(latest){
    policyRev=data.policyRev;
    if(category!=='opening')categoryState[category]={on:data.on,selectedCount:data.selectedCount};
    syncCategoryList();
  }
  if(!same)return;
  if(op.route!==catalog.route){openCatalog(category);return;}
  if(latest)catalog.policyRev=policyRev;
  const app=catalog.apps.get(pkg);
  if(isApp&&app)app.enabled=data.enabled;
  syncCatalog();
}
listen(master,'click',()=>changeCategory(null));
listen(byId('catalog-apps'),'click',event=>{
  const button=event.target.closest('button[data-package]');
  if(!button||button.disabled)return;
  const app=catalog?.apps.get(button.dataset.package);
  if(app?.button===button)changeCategory(app);
});
listen(byId('catalog-more'),'click',loadCatalog);
function showDialog(title,copy,label,action,danger=false){
  byId('dialog-confirm').className=danger?'danger':'primary';
  dialogOrigin=document.activeElement;
  text('dialog-title',title);text('dialog-copy',copy);text('dialog-confirm',label);
  dialogAction=action;dialog.showModal();byId('dialog-confirm').focus();
}
listen(byId('dialog-close'),'click',()=>dialog.close());
listen(dialog,'close',()=>dialogOrigin?.focus());
listen(byId('dialog-confirm'),'click',()=>{const action=dialogAction;dialog.close();action?.();});
function render(s){
  const recovering=state?.phase==='UNAVAILABLE'&&s.phase!=='UNAVAILABLE';
  state=s;
  if(s.categories&&s.policyRev>=policyRev){
    const changed=s.policyRev>policyRev;
    policyRev=s.policyRev;
    Object.assign(categoryState,s.categories);
    if(catalog&&(recovering||(changed&&!pendingApps.size&&!pendingMasters.size)))openCatalog(catalog.category);
  }
  syncCategoryList();
  syncCatalog();
  byId('hero').dataset.phase=s.phase;
  text('live-chip-text',s.label);
  text('live-title',({RUNNING:'防护已开启',PAUSED:'防护已暂停',PERMISSION:'开启实时跳过',STARTING:'正在启动',PAUSING:'正在暂停',RECOVERY:'实时跳过需检查',UNAVAILABLE:'服务暂不可用'})[s.phase]||'实时跳过');
  const defaultDetail=({RUNNING:'按应用设置跳过开屏广告及已选分类的提示。',PAUSED:'自动跳过已暂停，随时可以恢复。',PERMISSION:s.quickStart?'已具备快速启动权限，点按按钮或顶部磁贴即可一键开启。':'授权后默认跳过开屏广告，其他分类由你按应用开启。',UNAVAILABLE:'无法读取服务状态，请重新连接。'})[s.phase];
  text('live-detail',s.detail||defaultDetail||'正在等待系统确认。');
  const button=byId('live-action');
  const canReconnect=s.phase==='RECOVERY'&&s.failure==='DISCONNECTED'&&Boolean(s.quickStart);
  button.textContent=s.phase==='UNAVAILABLE'?'重新连接':!s.permission?(s.quickStart?'一键开启实时跳过':'前往授权并开启'):canReconnect?'一键重连服务':s.desired?'暂停实时跳过':'开启实时跳过';
  button.className=s.desired&&s.permission&&s.phase!=='UNAVAILABLE'&&!canReconnect?'secondary':'primary';
  setBusy(button,toggling||['STARTING','PAUSING'].includes(s.phase));
  text('grant-state',s.phase==='UNAVAILABLE'?'授权状态暂不可用':s.permission?'已授权':'待授权');
  text('quick-start-state',s.phase==='UNAVAILABLE'?'权限状态暂不可用':s.quickStart?'已授权 · 磁贴与按钮可一键秒启':'未授权 · 需手动进无障碍开启');
  const result=s.lastResult?.split(' · ');
  text('last-result',s.phase==='UNAVAILABLE'?'状态暂不可用':result?.length===4?result[3]+' · '+result[1]:s.lastResult||'暂无动作记录');
  document.querySelectorAll('[data-rules]').forEach(el=>el.textContent=s.phase==='UNAVAILABLE'?'状态暂不可用':s.rules||'尚未导入资料包');
  syncButtons();
}
function syncButtons(){
  const busy=pending.has('rules');
  for(const name of ['pick','share','save']){
    const btn=document.querySelector('[data-act="'+name+'"]');
    setBusy(btn,busy);
    if(name!=='pick'&&!state?.canExport)btn.disabled=true;
  }
  setBusy(document.querySelector('[data-act="update"]'),updatePending);
}
function preview(){
  const categories=Object.fromEntries(Object.keys(categoryCopy).map(cat=>[cat,
    {on:sampleCategoryOn[cat],selectedCount:sampleCategoryApps[cat].size}]));
  render({policyRev,categories,phase:!previewPermission?'PERMISSION':previewRunning?'RUNNING':'PAUSED',label:!previewPermission?'待授权':previewRunning?'运行中':'已暂停',
    permission:previewPermission,quickStart:false,desired:previewRunning,rules:localRules?.description,canExport:!!localRules});
}
function send(action){if(port){port.postMessage(action);return true;}notice('正在连接，请稍后重试。');return false;}
function authorize(){
  if(state?.permission){settings();return;}
  if(native&&state?.quickStart){
    if(send('toggle')){toggling=true;render(state);}
    return;
  }
  showDialog('开启实时跳过','Android 会打开无障碍设置。请找到「Zadix · 实时跳过」，确认授权后返回。\n\n默认只跳过开屏广告。其他分类需开启总开关并手动勾选应用。',native?'打开系统设置':'模拟授权成功',()=>{
    if(native){if(!send('toggle'))return;toggling=true;if(state)render(state);}
    else{previewPermission=true;previewRunning=true;preview();notice('本地验收：已模拟授权并开启。');}
  });
}
function requestTile(){
  showDialog('添加 Zadix 专属磁贴','将在手机顶部控制中心请求添加「Zadix 跳过」专属磁贴（需你在接下来的系统弹窗中确认）。\n\n添加后可从下拉控制中心一键启停，长按磁贴可打开 Zadix。','继续添加',()=>{
    if(native)send('tile');
    else{notice(previewTile?'本地验收：已模拟添加「Zadix 跳过」磁贴。':'本地验收：模拟添加「Zadix 跳过」磁贴。');previewTile=true;}
  });
}
function explainQuickStart(){
  const granted=Boolean(state?.quickStart);
  const copy=granted
    ?'已授予快速启动权限（WRITE_SECURE_SETTINGS）。\n\n当无障碍被系统停止或暂停时，点按「Zadix 跳过」磁贴或首页按钮可直接一键重连并启动，无需反复跳转系统设置。'
    :'快速启动为可选权限，未授权时仍可正常手动前往无障碍设置开启。\n\n如需让顶部「Zadix 跳过」磁贴支持一键秒启/断连自愈，可在电脑连接 ADB 后显式授权：\nadb shell pm grant com.ahuamiao.adprotection android.permission.WRITE_SECURE_SETTINGS';
  showDialog('快速启动权限',copy,granted?'我知道了':'前往无障碍设置',granted?null:settings);
}
function settings(){
  if(native){send('settings');return;}
  showDialog('无障碍设置','本地验收只能模拟授权状态。Android 系统授权请在安装后操作。',previewPermission?'模拟撤销授权':'模拟授权成功',()=>{
    previewPermission=!previewPermission;previewRunning=previewPermission;preview();notice('本地验收：授权状态已更新。');
  },previewPermission);
}
function download(blob, name='Zadix.zadixsource'){
  const url=URL.createObjectURL(blob), a=document.createElement('a');
  a.href=url;a.download=name;document.body.append(a);a.click();a.remove();
  downloads.set(url,setTimeout(()=>{URL.revokeObjectURL(url);downloads.delete(url);},3000));
}
function loadRuleFiles(){
  if(typeof RuleFiles!=='undefined')return Promise.resolve();
  if(ruleFilesPromise)return ruleFilesPromise;
  ruleFilesPromise=new Promise((resolve,reject)=>{
    const script=document.createElement('script');
    script.src='rules.js';script.async=true;
    script.onload=()=>typeof RuleFiles!=='undefined'?resolve():reject(new Error('规则资料工具未就绪。'));
    script.onerror=()=>reject(new Error('无法加载规则资料工具。'));
    document.head.append(script);
  }).catch(error=>{ruleFilesPromise=undefined;throw error;});
  return ruleFilesPromise;
}
function ruleBusy(busy){busy?pending.add('rules'):pending.delete('rules');syncButtons();}
function ruleAction(action){
  if(pending.has('rules'))return;
  if(action==='pick'){
    if(native){if(send(action)){ruleBusy(true);feedback('rules-message','请选择文件。');}}
    else byId('files').click();
    return;
  }
  if(!state?.canExport)return;
  showDialog(action==='share'?'分享资料包':'保存资料包','资料包包含规则、启用状态及排除项，可在 Zadix 中重新导入。仅在规则允许转发且你愿意分享这些设置时继续。',action==='share'?'继续分享':'选择保存位置',()=>{
    if(native){if(send(action)){ruleBusy(true);feedback('rules-message','正在准备规则包…');}}
    else {download(localRules.archive);feedback('rules-message','已发起资料包下载，可重新导入。');}
  });
}
const stable=value=>typeof value==='string'&&/^v?\d{1,6}\.\d{1,6}\.\d{1,6}$/.test(value)?value.replace(/^v/,'').split('.').map(Number):null;
function compare(a,b){for(let i=0;i<3;i++)if(a[i]!==b[i])return a[i]-b[i];return 0;}
function publishedBuild(release){
  const version=release.tag_name.replace(/^v/,'');
  let latest=0;
  for(const asset of Array.isArray(release.assets)?release.assets:[]){
    if(!asset||asset.state!=='uploaded'||typeof asset.name!=='string')continue;
    const match=/^Zadix-([0-9.]+)-build([1-9][0-9]{0,9})\.apk$/.exec(asset.name);
    if(match&&match[1]===version&&Number(match[2])<=2100000000)latest=Math.max(latest,Number(match[2]));
  }
  return latest;
}
function updateResult(releases,error){
  if(signal.aborted)return;
  updatePending=false;syncButtons();releaseTag=undefined;
  if(error||!Array.isArray(releases)){feedback('update-message',error||'更新来源返回了无法识别的数据。',true);return;}
  const versions=releases.filter(r=>r&&!r.draft&&!r.prerelease&&stable(r.tag_name));
  versions.sort((a,b)=>compare(stable(b.tag_name),stable(a.tag_name)));
  const latest=versions[0];
  if(!latest){feedback('update-message','目前没有已发布的正式版本。');return;}
  const installed=stable(currentVersion);
  if(!installed){feedback('update-message','当前版本暂不可用，请稍后重试。',true);return;}
  const build=publishedBuild(latest);
  const installedBuild=Number(currentBuild);
  const versionOrder=compare(stable(latest.tag_name),installed);
  const canCompareBuild=build>0&&Number.isInteger(installedBuild)&&installedBuild>0;
  const newer=canCompareBuild?build>installedBuild:versionOrder>0&&build===0;
  const unknown=!canCompareBuild&&!newer;
  if(!newer&&!unknown){feedback('update-message','当前已是最新版本。');return;}
  releaseTag=latest.tag_name;
  const label=latest.tag_name+(build?' · Build '+build:'');
  feedback('update-message',newer?'发现更新 '+label+'。':'已找到 '+label+'，暂无法比较构建号。');
  const link=document.createElement('button');link.type='button';link.className='ghost';link.textContent='查看更新 ↗';link.dataset.act='open-release';
  byId('update-message').append(' ',link);
}
function checkUpdate(){
  if(updatePending)return;
  updatePending=true;syncButtons();feedback('update-message','正在检查更新…');
  if(native){if(!send('update'))updateResult(null,'连接尚未建立，请重试。');return;}
  const request=new AbortController();
  const abort=()=>request.abort();
  signal.addEventListener('abort',abort,{once:true});
  const timer=setTimeout(abort,9000);
  fetch(releaseApi,{signal:request.signal,headers:{Accept:'application/vnd.github+json'}})
    .then(res=>{if(!res.ok)throw new Error(res.status===403||res.status===429?'GitHub 暂时限制了查询，请稍后重试。':'暂时无法读取更新信息。');return res.json();})
    .then(list=>updateResult(list),error=>updateResult(null,request.signal.aborted?'检查超时，请重试。':error.message||'检查更新失败。'))
    .finally(()=>{clearTimeout(timer);signal.removeEventListener('abort',abort);});
}
function openReleases(){
  if(!releaseTag)return;
  if(native){send('release:'+releaseTag);return;}
  window.open(releaseHome+'/tag/'+encodeURIComponent(releaseTag),'_blank','noopener,noreferrer');
}
listen(byId('files'),'change',async event=>{
  const files=[...event.target.files];event.target.value='';
  if(!files.length||pending.has('rules'))return;
  ruleBusy(true);feedback('rules-message','正在检查所选文件…');
  try{
    await loadRuleFiles();
    const result=await RuleFiles.fromFile(files[0]);
    if(signal.aborted)return;
    localRules=result;
    for(const apps of Object.values(sampleCategoryApps))apps.clear();
    policyRev++;
    feedback('rules-message','已读取资料包 · '+result.description);
  }catch(error){
    if(!signal.aborted)feedback('rules-message',error.message||'无法读取所选文件。',true);
  }finally{
    if(!signal.aborted){ruleBusy(false);preview();}
  }
});
listen(byId('live-action'),'click',()=>{
  if(toggling)return;
  if(state?.phase==='UNAVAILABLE'){send('refresh');return;}
  if(!state?.permission){authorize();return;}
  if(native){if(send('toggle')){toggling=true;render(state);}}
  else{previewRunning=!previewRunning;preview();}
});
listen(document,'click',async event=>{
  const el=event.target.closest('[data-act]');
  if(!el||el.disabled)return;
  const action=el.dataset.act;
  switch(action){
    case 'authorize': authorize();break;
    case 'settings': settings();break;
    case 'tile': requestTile();break;
    case 'quickstart': explainQuickStart();break;
    case 'update': checkUpdate();break;
    case 'open-release': openReleases();break;
    case 'example':
      setBusy(el,true);
      try{await loadRuleFiles();if(!signal.aborted)download(RuleFiles.example(),'Zadix-Example.zadixsource');}
      catch(error){if(!signal.aborted)notice(error.message);}
      finally{if(!signal.aborted)setBusy(el,false);}
      break;
    default: ruleAction(action);
  }
});
listen(window,'hashchange',handleRouteChange);
listen(document.querySelector('.skip-link'),'click',event=>{
  event.preventDefault();
  byId('main').focus({preventScroll:true});
});
listen(window,'message',event=>{
  if(!native||port||event.data!=='zadix-ready'||event.ports.length!==1)return;
  if(event.source&&event.source!==window)return;
  port=event.ports[0];
  listen(port,'message',reply=>{
    let data;
    try{data=JSON.parse(reply.data);}catch{return;}
    if(!data||typeof data!=='object')return;
    if(data.type==='state'){
      currentVersion=data.version||currentVersion;currentBuild=data.build||currentBuild;
      if(data.rulesBusy)pending.add('rules');
      version();render(data);
    }
    if(data.type==='toggle'){toggling=false;if(state)render(state);if(data.message)notice(data.message);}
    if(data.type==='rules'){ruleBusy(false);feedback('rules-message',data.message,data.error);}
    if(data.type==='notice')notice(data.message);
    if(data.type==='update')updateResult(data.releases,data.error);
    if(data.type==='catalog')catalogResult(data);
    if(data.type==='cat-app'||data.type==='cat-toggle')categoryResult(data);
    if(data.type==='catalog-refresh'&&catalog)openCatalog(catalog.category);
    if(data.type==='back')zadixBack();
  });
  port.start();send('refresh');
  if(catalog)openCatalog(catalog.category);
});
fold.mount();
version();
applyRoute(parseRoute(location.hash));
if(!native){
  byId('mode').hidden=false;byId('example').hidden=false;preview();
  fetch('release.json',{signal}).then(response=>response.ok?response.json():Promise.reject())
    .then(config=>{
      if(!stable(config.version)||!Number.isSafeInteger(config.build)||!/^[\w-]+\/[\w.-]+$/.test(config.repository))return;
      currentVersion=config.version;currentBuild=config.build;
      releaseHome='https://github.com/'+config.repository+'/releases';
      releaseApi='https://api.github.com/repos/'+config.repository+'/releases?per_page=20';
      version();
    }).catch(()=>{});
}else connectionTimer=setTimeout(()=>{if(!state)render({phase:'UNAVAILABLE',label:'无法连接'});},4000);
