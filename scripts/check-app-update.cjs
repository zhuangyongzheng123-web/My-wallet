const assert=require('node:assert/strict'),fs=require('node:fs'),path=require('node:path');
const {chromium}=require(process.env.PLAYWRIGHT_MODULE||'playwright');
const {fixture,readability}=require('./check-daily-ledger.cjs');
(async()=>{const browser=await chromium.launch({headless:true,...(process.env.CHROME_PATH?{executablePath:process.env.CHROME_PATH}:{})});try{
 const page=await browser.newPage({viewport:{width:390,height:844},reducedMotion:'reduce'}),errors=[];page.on('pageerror',e=>errors.push(e.message));
 await fixture(page);await page.evaluate(()=>{
  window.updateCalls=[];['checkAppUpdate','downloadAppUpdate','installAppUpdate'].forEach(name=>LedgerNative[name]=()=>updateCalls.push(name));
  LedgerNative.setAutoUpdateCheck=v=>updateCalls.push(['auto',v]);
  AppUpdateUI.render({status:'idle',currentVersion:'1.0.1',autoCheck:true});go('settings');
 });
 await page.locator('#app-update-open').click();assert.equal(await page.evaluate(()=>updateCalls.at(-1)),'checkAppUpdate');
 const render=async state=>page.evaluate(state=>{LedgerUI.event('appUpdate',{currentVersion:'1.0.1',autoCheck:true,...state});window.scaleUpdateText?.()},state);
 await render({status:'available',version:'1.0.2',bytes:21000000,notes:'改进更新流程\n<img src=x onerror="window.unsafe=true">'});
 assert.equal(await page.locator('.app-update-notes img').count(),0);assert.equal(await page.evaluate(()=>!!window.unsafe),false);
 await page.locator('#app-update-action').click();assert.equal(await page.evaluate(()=>updateCalls.at(-1)),'downloadAppUpdate');
 await render({status:'downloading',version:'1.0.2',progress:47});assert.equal(await page.locator('progress').getAttribute('value'),'47');assert.equal(await page.locator('#app-update-action').isDisabled(),true);
 assert.equal(await page.locator('#app-update-action').innerText(),'正在下载');
 await page.locator('#app-update-dismiss').focus();await render({status:'downloading',version:'1.0.2',progress:48});assert.equal(await page.evaluate(()=>document.activeElement.id),'app-update-dismiss');
 await page.locator('#sheet-title').evaluate(e=>{e.tabIndex=-1;e.focus()});await render({status:'downloading',version:'1.0.2',progress:49});assert.equal(await page.evaluate(()=>document.activeElement.id),'sheet-title');
 await render({status:'verifying',version:'1.0.2'});assert.equal(await page.locator('#app-update-action').innerText(),'正在校验');assert.equal(await page.locator('#app-update-action').isDisabled(),true);
 await page.locator('#app-update-dismiss').click();await page.waitForFunction(()=>!document.getElementById('sheet').open);
 await render({status:'ready',version:'1.0.2'});assert.equal(await page.locator('#sheet').getAttribute('open'),null);await page.locator('#app-update-open').click();await page.locator('#app-update-action').click();assert.equal(await page.evaluate(()=>updateCalls.at(-1)),'installAppUpdate');
 await render({status:'permission',version:'1.0.2',message:'请允许安装应用'});assert.equal(await page.locator('#app-update-action').innerText(),'继续安装');
 await page.evaluate(()=>showSheet('其他功能','<p id="other-feature">其他功能内容</p>'));await render({status:'downloading',progress:65});assert.equal(await page.locator('#other-feature').innerText(),'其他功能内容');
 await page.evaluate(()=>closeSheet(false));await page.locator('#app-update-auto').click();assert.deepEqual(await page.evaluate(()=>updateCalls.at(-1)),['auto',false]);
 await render({status:'error',autoCheck:false});assert.equal(await page.locator('#app-update-auto').getAttribute('aria-checked'),'false');
 const dir=path.resolve(__dirname,'../.impeccable/review');fs.mkdirSync(dir,{recursive:true});
 for(const width of [320,390,430]){
  await page.setViewportSize({width,height:844});await fixture(page);await page.evaluate(()=>{
   LedgerNative.checkAppUpdate=()=>{};go('settings');LedgerUI.event('fontScale',1.5);const sizes=new WeakMap();
   window.scaleUpdateText=()=>{const entries=[...document.querySelectorAll('body *')].filter(e=>e.getClientRects().length&&!sizes.has(e)).map(e=>[e,parseFloat(getComputedStyle(e).fontSize)]);for(const [e,size] of entries){sizes.set(e,size);e.style.fontSize=size*1.5+'px'}};
   window.scaleUpdateText();
  });
  await page.locator('#app-update-open').click();await render({status:'available',version:'1.0.2',bytes:21000000,notes:'改进检查更新与下载体验。\n下载后由系统确认安装，账本数据保留。'});
  assert.deepEqual(await page.evaluate(readability),[]);assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false);
  assert.equal(await page.locator('.app-update-version').evaluate(e=>parseFloat(getComputedStyle(e).fontSize)),27);
  await page.screenshot({path:path.join(dir,`app-update-detail-${width}.png`)});await page.evaluate(()=>closeSheet(false));
  await page.locator('#app-update-current').evaluate(e=>e.closest('.app-update-setting').scrollIntoView({block:'center'}));await page.screenshot({path:path.join(dir,`app-update-settings-${width}.png`)});
 }
 await page.locator('#app-update-open').scrollIntoViewIfNeeded();await page.screenshot({path:path.join(dir,'app-update-settings.png')});
 assert.deepEqual(errors,[]);console.log('PASS update actions, permission state, error retry, persisted toggle display, escaped notes, background progress, shared sheet isolation and 320/390/430px large-text readability');
}finally{await browser.close()}})().catch(e=>{console.error(e);process.exitCode=1});
