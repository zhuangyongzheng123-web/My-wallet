'use strict';
// Browser fixtures only. No real ledger, screenshots or native storage are accessed.
const assert=require('node:assert/strict'),fs=require('node:fs'),path=require('node:path'),{pathToFileURL}=require('node:url');
const {chromium}=require(process.env.PLAYWRIGHT_MODULE||'playwright');
const root=path.resolve(__dirname,'..'),shots=path.join(root,'.impeccable/review');
function readability(){
 const rgba=s=>(s.match(/[\d.]+/g)||[]).map(Number);
 const over=(f,b)=>f.slice(0,3).map((v,i)=>v*(f[3]??1)+b[i]*(1-(f[3]??1)));
 const background=e=>e?over(rgba(getComputedStyle(e).backgroundColor),background(e.parentElement)):[248,251,248];
 const lum=c=>c.map(v=>{v/=255;return v<=.04045?v/12.92:((v+.055)/1.055)**2.4}).reduce((s,v,i)=>s+v*[.2126,.7152,.0722][i],0);
 const text=[...document.querySelectorAll('body *')].filter(e=>e.getClientRects().length&&e.getBoundingClientRect().width&&!e.closest('[hidden],[inert],[aria-hidden="true"],.sr-only')&&[...e.childNodes].some(n=>n.nodeType===3&&n.textContent.trim())).map(e=>{
  const c=getComputedStyle(e),bg=background(e),fg=over(rgba(c.color),bg),ratio=(Math.max(lum(bg),lum(fg))+.05)/(Math.min(lum(bg),lum(fg))+.05),size=parseFloat(c.fontSize),large=size>=24||size>=18.66&&parseFloat(c.fontWeight)>=700;
  return {text:e.textContent.trim().slice(0,40),size,ratio,required:large?3:4.5};
 });
 const placeholders=[...document.querySelectorAll('input[placeholder]')].filter(e=>e.getClientRects().length&&!e.closest('[hidden],[inert]')).map(e=>{const c=getComputedStyle(e,'::placeholder'),bg=background(e),fg=over(rgba(c.color),bg);return{text:e.placeholder,size:parseFloat(c.fontSize),ratio:(Math.max(lum(bg),lum(fg))+.05)/(Math.min(lum(bg),lum(fg))+.05),required:4.5}});
 return [...text,...placeholders].filter(x=>x.size<12||x.ratio<x.required);
}
async function capture(page,name){await page.waitForTimeout(80);await page.screenshot({path:path.join(shots,name+'.png')})}
async function fixture(page){
 await page.route('https://**',r=>r.abort());
 await page.addInitScript(()=>{
  const now=Date.now();
  const records=[{id:101,merchant:'楼下早餐店',category:'餐饮',direction:'EXPENSE',amountCents:1800},{id:102,merchant:'十二月工资',category:'工资',direction:'INCOME',amountCents:500000},{id:103,merchant:'城市地铁',category:'交通',direction:'EXPENSE',amountCents:600}].map(r=>({...r,state:'POSTED',source:'MANUAL',occurredAt:now,note:'合成演示数据'}));
  const accounts=[{id:1,uid:'cash',name:'日常钱包',kind:'cash',type:'ASSET',amountCents:1000000,isDefault:true},{id:2,uid:'credit',name:'信用卡',kind:'bank',type:'LIABILITY',amountCents:200000},{id:3,uid:'excluded',name:'不参与汇总账户',kind:'cash',type:'ASSET',amountCents:9999999,includedInAssets:false}];
  const summary={totals:{income:500000,expense:300000,incomeCount:1,expenseCount:20},categories:[{name:'餐饮',amount:180000,direction:'EXPENSE',count:12},{name:'交通',amount:120000,direction:'EXPENSE',count:8},{name:'工资',amount:500000,direction:'INCOME',count:1}],days:[{day:new Date(now).getDate(),direction:'EXPENSE',amount:2400},{day:Math.max(1,new Date(now).getDate()-1),direction:'EXPENSE',amount:297600},{day:new Date(now).getDate(),direction:'INCOME',amount:500000}],previous:{income:400000,expense:250000}};
  window.fixture={records,accounts,summary,transfers:[],failStats:false,saveMode:'fail',saves:[],remembers:[],preferences:[],imageImports:0};
  window.LedgerNative={
   importImage(){fixture.imageImports++},
   snapshot(){return JSON.stringify({ok:true,records:fixture.records,accounts:fixture.accounts,channels:{ocr:{enabled:false}},monthlyBudgetCents:500000,ledgerView:{summary:fixture.summary},automatic:{applications:[]}})},
   statistics(){if(fixture.failStats)throw Error('simulated read failure');return JSON.stringify({ok:true,summary:fixture.summary})},
   remember(value){fixture.remembers.push(JSON.parse(value))},
   save(value){fixture.saves.push(JSON.parse(value));if(fixture.saveMode==='throw')throw Error('模拟存储异常');return JSON.stringify(fixture.saveMode==='duplicate'&&!JSON.parse(value).confirmDuplicate?{duplicateRequired:true}:fixture.saveMode==='ok'||fixture.saveMode==='duplicate'?{ok:true}:{ok:false,error:'模拟保存失败'})},
   recordDetails(id){return JSON.stringify({ok:true,record:fixture.records.find(r=>r.id===id),history:[{sequence:1,hasScreenshot:true,screenshotUrl:'/synthetic.jpg',at:now}]})},
   accountDetails(){return JSON.stringify({ok:true,rows:fixture.transfers,expenseCents:0,incomeCents:0})},
   transferDetails(uid){return JSON.stringify({ok:true,transfer:{uid,fromUid:'cash',toUid:'credit',amountCents:1000,occurredAt:Date.now(),note:''}})},
   setAccountPreference(channel,uid){fixture.preferences.push({channel,uid});return JSON.stringify({ok:true})}
  };
 });
 await page.goto(pathToFileURL(path.join(root,'app/src/main/assets/web/index.html')).href);
 await page.evaluate(()=>document.fonts.ready);
}
module.exports={fixture,readability,capture};
if(require.main===module)(async()=>{
 fs.mkdirSync(shots,{recursive:true});
 const browser=await chromium.launch({headless:true,executablePath:process.env.CHROME_PATH||'C:/Program Files/Google/Chrome/Application/chrome.exe'});
 try{
 const page=await browser.newPage({viewport:{width:390,height:844},reducedMotion:'reduce',hasTouch:true}),errors=[];
 page.on('pageerror',e=>errors.push(e.message));await fixture(page);
 for(const width of [320,390]){
  await page.setViewportSize({width,height:844});
  for(const target of ['.entry-import-icon','.entry-import-copy b','.entry-import-copy small','.entry-import .chevron','padding','keyboard']){
   await page.evaluate(()=>{go('ledger');beginManual();document.querySelector('#manual-amount').value='12.34';document.querySelector('#manual-note').value='截图导入前的手记草稿';remember()});
   const row=page.locator('#manual .entry-import'),before=await page.evaluate(()=>fixture.imageImports);
   assert.equal(await row.evaluate(e=>e.tagName),'BUTTON','entire screenshot import row must be a native button');
   if(target==='keyboard'){await row.focus();await page.keyboard.press('Enter')}
   else if(target==='padding'){await row.click({position:{x:3,y:3}})}
   else await page.locator('#manual '+target).tap();
   assert.equal(await page.evaluate(()=>fixture.imageImports),before+1,'one picker request from '+target);
   assert.equal(await page.evaluate(()=>page),'import');
   assert.equal(await page.locator('#manual-amount').inputValue(),'12.34');
   assert.equal(await page.locator('#manual-note').inputValue(),'截图导入前的手记草稿');
  }
 }
 await page.setViewportSize({width:390,height:844});await page.evaluate(()=>{clearManualDraft();go('ledger')});
 console.log('PASS screenshot import: full row, icon, title, subtitle, arrow, padding and keyboard open picker once; manual draft preserved');
 await page.evaluate(()=>{MonthlyBudget.update(310000);render()});assert.match(await page.locator('.budget-status').textContent(),/接近限额/);await capture(page,'budget-near-390');
 await page.evaluate(()=>{MonthlyBudget.update(200000);render()});assert.match(await page.locator('.budget-status').textContent(),/已超/);await capture(page,'budget-over-390');
 await page.evaluate(()=>{MonthlyBudget.update(0);render()});assert.match(await page.locator('.budget-label').textContent(),/设置支出限额/);
 await page.evaluate(()=>{MonthlyBudget.update(500000);render()});
 // Full-month totals differ deliberately from the three loaded rows.
 assert.equal(await page.locator('#home-balance').textContent(),'¥ 2,000');
 await page.evaluate(()=>go('assets'));
 assert.match(await page.locator('#net-amount').textContent(),/8,000/);
 assert.match(await page.locator('#asset-summary').textContent(),/10,000.*2,000/);
 assert.match(await page.locator('#account-preferences').textContent(),/通用默认账户日常钱包.*微信默认账户跟随通用.*支付宝默认账户跟随通用/s);
 await page.locator('#hide-assets').click();assert.equal(await page.locator('#net-amount').textContent(),'****');await page.locator('#hide-assets').click();
 await page.evaluate(()=>{go('stats');statsType='all';drawStats()});
 assert.equal(await page.locator('#analysis-label').textContent(),'结余');
 assert.equal(await page.locator('#analysis-total').textContent(),'¥ 2,000');
 assert.match(await page.locator('#stats-components').textContent(),/收入 ¥ 5,000.*支出 ¥ 3,000.*收支流水合计 ¥ 8,000/);
 assert.equal(await page.locator('#stats-total').textContent(),'21');
 await capture(page,'stats-all-balance-390');
 assert.match(await page.locator('#chart-labels').textContent(),/支出38%收入63%/);
 await page.evaluate(()=>{fixture.summary.totals.income=100000;drawStats()});
 assert.equal(await page.locator('#analysis-total').textContent(),'− ¥ 2,000');
 assert.match(await page.locator('#stats-components').textContent(),/收支流水合计 ¥ 4,000/);
 await capture(page,'stats-negative-balance-390');
 await page.evaluate(()=>{fixture.summary.totals.income=500000;drawStats()});
 await page.evaluate(()=>{fixture.failStats=true;drawStats()});
 assert(await page.locator('#stats-error').isVisible());assert(!await page.locator('.analysis-card').isVisible());assert.equal(await page.locator('#ranking').textContent(),'');
 await capture(page,'stats-error-390');
 assert.equal(await page.evaluate(()=>statsType),'all');
 await page.evaluate(()=>fixture.failStats=false);await page.locator('#stats-error button').click();assert.equal(await page.locator('#analysis-total').textContent(),'¥ 2,000');
 await page.evaluate(()=>{fixture.summary={totals:{income:0,expense:0,incomeCount:0,expenseCount:0},categories:[],previous:{income:0,expense:0}};drawStats()});
 assert.equal(await page.locator('#analysis-total').textContent(),'¥ 0');assert(!await page.locator('#stats-error').isVisible());
 await page.reload();await page.evaluate(()=>beginManual());
 await page.locator('#manual-form').evaluate(e=>e.requestSubmit());
 assert(await page.locator('#manual-amount-error').isVisible());assert.equal(await page.locator('#manual-amount').getAttribute('aria-invalid'),'true');
 await capture(page,'manual-error-390');
 await page.evaluate(()=>{manualKey('1');manualKey('8');manualKey('.');manualKey('5')});
 assert(!await page.locator('#manual-amount-error').isVisible());
 await page.locator('#manual-merchant').fill('合成商户');await page.locator('#manual-note').fill('草稿往返');
 await page.locator('#manual-type [data-type=income]').click();
 await page.evaluate(()=>{RecordExperience.setManualAccount('credit');RecordExperience.restore({accountUid:'credit',occurredAt:1700000000000});closeManual(false);beginManual()});
 assert.equal(await page.locator('#manual-amount').inputValue(),'18.5');assert.equal(await page.locator('#manual-merchant').inputValue(),'合成商户');assert.equal(await page.locator('#manual-type [data-type=income]').getAttribute('aria-pressed'),'true');
 const state=await page.evaluate(()=>LedgerUI.getState());await page.reload();await page.evaluate(s=>restoreState(s),state);
 assert.equal(await page.locator('#manual-note').inputValue(),'草稿往返');assert.equal(await page.locator('#manual-merchant').inputValue(),'合成商户');assert.equal(await page.evaluate(()=>RecordExperience.state().occurredAt),1700000000000);
 await page.locator('#manual-form').evaluate(e=>e.requestSubmit());assert.equal(await page.locator('#manual-amount').inputValue(),'18.5');
 await page.evaluate(()=>fixture.saveMode='throw');await page.locator('#manual-form').evaluate(e=>e.requestSubmit());assert.equal(await page.locator('#manual-merchant').inputValue(),'合成商户');
 await page.evaluate(()=>fixture.saveMode='duplicate');await page.locator('#manual-form').evaluate(e=>e.requestSubmit());
 await page.locator('#manual-confirm-duplicate').click();assert.equal(await page.locator('#manual-amount').inputValue(),'');assert.equal(await page.locator('#manual-merchant').inputValue(),'');
 assert.equal(await page.evaluate(()=>fixture.saves.at(-1).merchant),'合成商户');assert.equal(await page.evaluate(()=>fixture.saves.at(-1).confirmDuplicate),true);
 await page.evaluate(()=>{beginManual();manualKey('2')});await page.locator('#manual-form').evaluate(e=>e.requestSubmit());assert.equal(await page.evaluate(()=>fixture.saves.at(-1).merchant),'餐饮');
 await page.evaluate(()=>{closeSheet(false);closeManual(false);go('ledger');openRecord(102)});
 assert(await page.locator('#record-attachment').isVisible());assert(await page.locator('#record-more-entry').isVisible());
 assert.deepEqual(await page.evaluate(readability),[]);await capture(page,'record-390');
 await page.locator('#record-more-entry').click();await page.locator('#record-more').waitFor({state:'visible'});await page.evaluate(()=>closeSheet(false));assert.equal(await page.locator('#record-supplement').getAttribute('hidden'),'');assert.equal(await page.evaluate(()=>document.activeElement.id),'record-more-entry');
 await page.locator('#record-original').click();assert.equal(await page.locator('#capture-pages img').count(),1);assert.equal(await page.locator('#sheet [onclick*=pickImage]').count(),0);
 await page.evaluate(()=>{closeSheet(false);draft.history=[];previewUrl='';RecordExperience.render()});assert.match(await page.locator('#record-original').textContent(),/无原始截图或已清理/);
 await page.evaluate(()=>{cancelEditor(true);go('assets');AccountExperience.open(1)});await page.locator('#account-overflow').click();await page.locator('#account-delete-action').click();assert.equal(await page.locator('#account-delete-confirm').getAttribute('class'),'danger');
 await page.evaluate(()=>{closeSheet(false);fixture.transfers=[{kind:'transfer',uid:'transfer-test',direction:'OUT',toName:'信用卡',amountCents:1000,occurredAt:Date.now(),category:'转账'}];AccountExperience.renderDetail()});await page.locator('[data-transfer-uid]').click();await page.locator('#transfer-delete').click();assert.equal(await page.locator('#transfer-delete-confirm').getAttribute('class'),'danger');await page.locator('#sheet-content button').filter({hasText:'取消'}).click();assert.equal(await page.evaluate(()=>fixture.transfers.length),1);assert.deepEqual(errors,[]);console.log('PASS F1–F7, F9–F14: full-month totals, net assets, stats errors/empty/retry, complete draft restore, save errors/duplicate/fallback, income originals, supplement, danger confirmation');
 for(const width of [320,390])for(const channel of ['common','wechat','alipay']){
  await page.setViewportSize({width,height:844});
  await page.evaluate(()=>{closeSheet(false);fixture.accounts=[];refresh();go('assets')});await page.locator(`[data-preference="${channel}"]`).click();
  assert.equal(await page.locator('#sheet .ui-scroll').count(),0);
  assert(await page.locator('#sheet .sheet-copy').evaluate(e=>{const r=e.getBoundingClientRect(),p=e.closest('#sheet-content').getBoundingClientRect();return r.height>=parseFloat(getComputedStyle(e).lineHeight)&&r.top>=p.top&&r.bottom<=p.bottom}),'Empty-account hint must be fully visible');await capture(page,`account-picker-${channel}-empty-${width}`);
  await page.evaluate(()=>{closeSheet(false);fixture.accounts=Array.from({length:18},(_,i)=>({id:i+1,uid:'list-'+i,name:'家庭日常开支与储蓄专用的完整长账户名称 '+i,kind:'cash',type:'ASSET',amountCents:10000}));refresh();go('assets')});await page.locator(`[data-preference="${channel}"]`).click();
  assert.equal(await page.locator('#sheet [data-account-uid]').count(),channel==='common'?18:19);assert.equal(await page.locator('#sheet .ui-scroll').count(),0);
  assert(await page.locator('.account-choice b').first().evaluate(e=>getComputedStyle(e).whiteSpace==='normal'&&e.scrollWidth<=e.clientWidth));
  await capture(page,`account-picker-${channel}-list-${width}`);await page.locator('[data-account-uid="list-17"]').scrollIntoViewIfNeeded();await page.locator('[data-account-uid="list-17"]').click();assert.deepEqual(await page.evaluate(()=>fixture.preferences.at(-1)),{channel,uid:'list-17'});
 }
 console.log('PASS account picker: complete empty hint, wrapping list rows, no nested custom scrollbar, final account selectable');
 await page.close();
 // Render every primary screen at the approved mobile widths, with synthetic fixtures.
 for(const width of [320,360,390,430]){
  const p=await browser.newPage({viewport:{width,height:844},reducedMotion:'reduce'});await fixture(p);
  for(const screen of ['ledger','stats','assets','settings','manual']){
   await p.evaluate(s=>{go(s==='manual'?'ledger':s);if(s==='manual')beginManual()},screen);
   await p.waitForTimeout(70);
   assert(await p.evaluate(()=>document.body.scrollWidth<=innerWidth),'body overflow '+width+' '+screen);
   assert.deepEqual(await p.evaluate(readability),[],`readability ${screen} ${width}`);
   await p.screenshot({path:path.join(shots,`${screen}-${width}.png`)});
  }
  await p.close();
 }
 console.log('PASS responsive captures: all five screens at 320/360/390/430');
 const edge=await browser.newPage({viewport:{width:320,height:844},reducedMotion:'reduce'});await fixture(edge);
 await edge.evaluate(()=>{fixture.accounts[0].name='用于家庭日常支出的很长很长账户名称';fixture.accounts[0].amountCents=-999999999999;fixture.records[0].merchant='很长的商户名称，用于检查窄屏是否遮挡金额与操作';fixture.records[0].amountCents=999999999999;refresh();go('assets')});
 await capture(edge,'assets-long-negative-320');assert(await edge.locator('#assets').evaluate(e=>e.scrollWidth<=e.clientWidth));
 await edge.evaluate(()=>go('ledger'));await capture(edge,'ledger-long-320');assert(await edge.locator('#ledger').evaluate(e=>e.scrollWidth<=e.clientWidth));
 for(const screen of ['ledger','stats','assets','settings','manual']){
  await fixture(edge);await edge.evaluate(s=>{go(s==='manual'?'ledger':s);if(s==='manual')beginManual();LedgerUI.event('fontScale',1.5);const sizes=[...document.querySelectorAll('body *')].filter(e=>e.getClientRects().length).map(e=>[e,parseFloat(getComputedStyle(e).fontSize)]);sizes.forEach(([e,size])=>e.style.fontSize=size*1.5+'px')},screen);
  await capture(edge,`${screen}-large-320`);assert(await edge.evaluate(()=>document.body.scrollWidth<=innerWidth));if(screen==='manual'){await edge.locator('.manual-body').evaluate(e=>e.scrollTop=e.scrollHeight);await capture(edge,'manual-large-keyboard-320')}
 }
 await edge.close();console.log('PASS F8: composed text contrast and minimum 12px on five pages; negative assets, long values and 150% text captures');
 const importer=await browser.newPage({viewport:{width:390,height:844},reducedMotion:'reduce'});await fixture(importer);
 for(const state of ['empty','recognizing','error']){
  await importer.evaluate(s=>{newDraft();go('import');working=s==='recognizing';importError=s==='error'?'未能识别金额，请重新选择清晰的单笔账单截图':'';updateEditor()},state);
  assert.deepEqual(await importer.evaluate(readability),[]);await capture(importer,`import-${state}-390`);
 }
 const syntheticPreview=path.join(shots,'synthetic-preview.svg');fs.writeFileSync(syntheticPreview,'<svg xmlns="http://www.w3.org/2000/svg" width="90" height="120"><rect width="90" height="120" fill="white"/><text x="12" y="25" font-size="14" fill="#173e31">TEST</text><path d="M12 40h66M12 55h66M12 70h40" stroke="#506b5d" stroke-width="3"/></svg>');
 await importer.evaluate(url=>{newDraft();draft.recognitionTaskId=77;draft.taskStatus='FAILED';previewUrl=url;go('import');updateEditor()},pathToFileURL(syntheticPreview).href);
 await importer.waitForFunction(()=>document.querySelector('#capture-preview').naturalWidth>0);
 assert(await importer.locator('.capture-attachment-copy small').isVisible());assert.deepEqual(await importer.evaluate(readability),[]);await capture(importer,'import-task-preview-390');
 await importer.close();console.log('PASS import empty/recognizing/error/task-preview text and placeholders');
 }finally{await browser.close()}
})().catch(error=>{console.error(error);process.exitCode=1});
