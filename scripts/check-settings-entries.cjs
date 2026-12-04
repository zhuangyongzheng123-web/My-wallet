'use strict';
const assert=require('node:assert/strict'),fs=require('node:fs'),path=require('node:path');
const {chromium}=require(process.env.PLAYWRIGHT_MODULE||'playwright');
const {fixture,readability}=require('./check-daily-ledger.cjs');
(async()=>{
 const browser=await chromium.launch({headless:true,...(process.env.CHROME_PATH?{executablePath:process.env.CHROME_PATH}:{})});
 try {
  const page=await browser.newPage({viewport:{width:390,height:844},reducedMotion:'reduce'}),errors=[];
  page.on('pageerror',error=>errors.push(error.message));
  await fixture(page);
  await page.evaluate(()=>{
   window.bankCalls=[];
   window.bankState={sms:{enabled:false,permitted:true},notification:{enabled:false,permitted:false},banks:[{id:'icbc',selected:true}]};
   const snapshot=LedgerNative.snapshot;
   LedgerNative.snapshot=()=>JSON.stringify({...JSON.parse(snapshot()),bankCapture:bankState});
   LedgerNative.setBankCapture=(key,enabled)=>{bankCalls.push([key,enabled]);bankState[key].enabled=enabled;refresh()};
   LedgerNative.configureBankCapture=()=>bankCalls.push('configure');
   LedgerNative.importBills=()=>bankCalls.push('import');
   LedgerNative.exportBills=()=>bankCalls.push('export');
   LedgerNative.backup=action=>bankCalls.push(action);
   refresh();go('settings');
  });
  assert.deepEqual(await page.locator('#settings .account-preferences b').allTextContents(),['账单汇总','银行交易识别','应用更新','数据与隐私']);
  assert.equal(await page.locator('#settings .account-preferences #hide-from-recents').count(),1);
  assert.equal(await page.locator('#recents-description').innerText(),'防止误清理应用后台，导致自动记账中断。');
  assert.equal(await page.locator('#settings #backup').count(),0);
  assert.equal(await page.locator('#settings [data-bank-channel]').count(),0);
  await page.locator('#bank-capture-open').click();
  await page.locator('[data-bank-channel=sms]').click();
  assert.deepEqual(await page.evaluate(()=>bankCalls.at(-1)),['sms',true]);
  assert.equal(await page.locator('[data-bank-channel=sms]').getAttribute('aria-checked'),'true');
  await page.locator('#bank-capture-configure').click();assert.equal(await page.evaluate(()=>bankCalls.at(-1)),'configure');
  await page.evaluate(()=>closeSheet(false));await page.locator('#bank-capture-open').click();
  assert.equal(await page.locator('[data-bank-channel=sms]').getAttribute('aria-checked'),'true');
  await page.evaluate(()=>{closeSheet(false);beginManual();$('manual-amount').value='12.34';$('manual-note').value='入口调整测试草稿';remember()});
  await page.locator('#backup').click();assert.equal(await page.locator('#sheet-title').innerText(),'导出与备份');
  assert.deepEqual(await page.locator('#sheet-content .sheet-row b').allTextContents(),['导出全部账单','完整备份','恢复备份']);
  await page.locator('#export-backup').click();assert.equal(await page.evaluate(()=>bankCalls.at(-1)),'export');
  assert.equal(await page.locator('#manual-amount').inputValue(),'12.34');
  assert.equal(await page.locator('#manual-note').inputValue(),'入口调整测试草稿');
  const shots=path.resolve(__dirname,'../.impeccable/review');fs.mkdirSync(shots,{recursive:true});
  for(const width of [320,390,430]) {
   await page.setViewportSize({width,height:844});
   await page.evaluate(()=>go('settings'));
   assert.deepEqual(await page.evaluate(readability),[]);
   await page.screenshot({path:path.join(shots,`settings-entries-${width}.png`)});
   await page.locator('#settings').evaluate(e=>e.scrollTop=e.scrollHeight);
   assert.equal(await page.locator('.recents-preference-row').evaluate(e=>{const row=e.getBoundingClientRect();return [...e.children].every(child=>{const r=child.getBoundingClientRect();return r.left>=row.left&&r.right<=row.right})}),true);
   await page.screenshot({path:path.join(shots,`settings-recents-${width}.png`)});
   await page.locator('#bank-capture-open').click();
   assert.deepEqual(await page.evaluate(readability),[]);
   assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false);
   await page.screenshot({path:path.join(shots,`bank-settings-detail-${width}.png`)});
   await page.evaluate(()=>{closeSheet(false);beginManual()});
   assert.equal(await page.locator('#backup').isVisible(),true);
   await page.screenshot({path:path.join(shots,`manual-data-tools-${width}.png`)});
  }
  await page.setViewportSize({width:320,height:720});
  await page.evaluate(()=>go('settings'));await page.locator('#bank-capture-open').click();
  await page.evaluate(()=>{
   const elements=[...document.querySelectorAll('#sheet *')].map(e=>[e,parseFloat(getComputedStyle(e).fontSize)]);
   elements.forEach(([e,size])=>e.style.fontSize=size*1.5+'px');
  });
  assert.equal(await page.locator('#sheet').evaluate(e=>e.scrollWidth<=e.clientWidth),true);
  assert.deepEqual(await page.evaluate(readability),[]);
  await page.screenshot({path:path.join(shots,'bank-settings-detail-large-320.png')});
  assert.deepEqual(errors,[]);
  console.log('PASS compact settings entries, bank controls and refresh, bank selection action, relocated backup actions, preserved manual draft and 320/390/430px layout');
 } finally { await browser.close() }
})().catch(error=>{console.error(error);process.exitCode=1});
