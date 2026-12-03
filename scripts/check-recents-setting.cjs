const assert=require('node:assert/strict');
const {chromium}=require(process.env.PLAYWRIGHT_MODULE);
const {fixture,readability}=require('./check-daily-ledger.cjs');
(async()=>{const browser=await chromium.launch({headless:true,executablePath:process.env.CHROME_PATH});try{
const page=await browser.newPage({viewport:{width:320,height:750},reducedMotion:'reduce'});await fixture(page);
await page.evaluate(()=>{go('settings');window.LedgerNative.setHideFromRecents=value=>{window.requestedHidden=value}});
const toggle=page.getByRole('switch',{name:'从最近任务列表隐藏'});await toggle.scrollIntoViewIfNeeded();await toggle.click();assert.equal(await toggle.isDisabled(),true);assert.equal(await page.evaluate(()=>window.requestedHidden),true);assert.equal(await toggle.getAttribute('aria-checked'),'false');
await page.evaluate(()=>{hideFromRecents=true;drawSettings()});assert.equal(await toggle.getAttribute('aria-checked'),'true');await toggle.click();assert.equal(await page.evaluate(()=>window.requestedHidden),false);
await page.evaluate(()=>{hideFromRecents=false;drawSettings();window.LedgerNative.setHideFromRecents=()=>{throw Error('failure')}});await toggle.click();assert.equal(await toggle.isDisabled(),false);assert.equal(await toggle.getAttribute('aria-checked'),'false');
assert.deepEqual(await page.evaluate(readability),[]);console.log('PASS setting request/confirmed state, pending state and bridge failure; 320px readability');
}finally{await browser.close()}})().catch(e=>{console.error(e);process.exitCode=1});
