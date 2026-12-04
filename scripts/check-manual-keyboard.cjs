'use strict';
const assert=require('node:assert/strict'),fs=require('node:fs'),path=require('node:path');
const {chromium}=require(process.env.PLAYWRIGHT_MODULE||'playwright');
const {fixture,readability}=require('./check-daily-ledger.cjs');
(async()=>{
 const browser=await chromium.launch({headless:true,...(process.env.CHROME_PATH?{executablePath:process.env.CHROME_PATH}:{})});
 try {
  const page=await browser.newPage({viewport:{width:390,height:844},reducedMotion:'reduce',hasTouch:true}),errors=[];
  page.on('pageerror',error=>errors.push(error.message));await fixture(page);
  await page.evaluate(()=>{window.importCount=0;LedgerNative.importBills=()=>importCount++;beginManual()});
  await page.setViewportSize({width:390,height:640});
  const beforeScroll=await page.locator('#manual-amount').evaluate(e=>e.getBoundingClientRect().top);
  await page.locator('#category-grid').hover();await page.mouse.wheel(0,150);await page.waitForTimeout(120);
  assert.equal(await page.locator('#category-grid').evaluate(e=>e.scrollTop),0,'categories must not scroll independently');
  assert.ok(await page.locator('#manual-form').evaluate(e=>e.scrollTop)>0,'the whole form must scroll');
  assert.ok(await page.locator('#manual-amount').evaluate(e=>e.getBoundingClientRect().top)<beforeScroll,'amount moves together with categories');
  await page.locator('#manual-form').evaluate(e=>e.scrollTop=0);
  await page.setViewportSize({width:390,height:844});
  assert.equal(await page.locator('#manual-keyboard').isVisible(),false);
  await page.locator('#import-ledger').click();assert.equal(await page.evaluate(()=>importCount),1);
  await page.locator('#manual-amount').click();assert.equal(await page.locator('#manual-keyboard').isVisible(),true);
  await page.locator('#manual-keyboard [aria-label="1"]').click();
  await page.locator('#manual-keyboard [aria-label="2"]').click();
  assert.equal(await page.locator('#manual-amount').inputValue(),'12');
  assert.equal(await page.locator('#manual-keyboard').isVisible(),true);
  await page.locator('#manual .entry-top').click({position:{x:60,y:4}});
  assert.equal(await page.locator('#manual-keyboard').isVisible(),false);
  await page.locator('#manual-amount').click();
  const blank=await page.locator('#manual .entry-top').boundingBox();
  await page.mouse.move(blank.x+60,blank.y+4);await page.mouse.down();await page.mouse.move(blank.x+60,blank.y+24,{steps:3});await page.mouse.up();
  assert.equal(await page.locator('#manual-keyboard').isVisible(),false);
  await page.locator('#manual-amount').click();
  await page.locator('#manual-merchant').click();assert.equal(await page.locator('#manual-keyboard').isVisible(),false);
  await page.locator('#manual-amount').click();await page.keyboard.press('Escape');
  assert.equal(await page.locator('#manual-keyboard').isVisible(),false);
  assert.equal(await page.evaluate(()=>manualOpen),true);
  assert.equal(await page.locator('#manual-amount').inputValue(),'12');
  await page.locator('#manual .entry-save').click();
  assert.equal(await page.evaluate(()=>fixture.saves.at(-1).amount),'12');
  assert.equal(await page.locator('#manual-amount').inputValue(),'12');
  await page.evaluate(()=>{closeManual(false);beginManual()});assert.equal(await page.locator('#manual-keyboard').isVisible(),false);
  const shots=path.resolve(__dirname,'../.impeccable/review');fs.mkdirSync(shots,{recursive:true});
  for(const width of [320,390,430]) {
   await page.setViewportSize({width,height:844});
   await page.screenshot({path:path.join(shots,`manual-keyboard-closed-${width}.png`)});
   assert.deepEqual(await page.evaluate(readability),[]);
   await page.locator('#manual-amount').click();
   assert.equal(await page.locator('#manual-keyboard').evaluate(e=>{const r=e.getBoundingClientRect();return r.top>=0&&r.bottom<=innerHeight}),true);
   assert.equal(await page.locator('#manual .entry-save').evaluate(e=>e.getBoundingClientRect().bottom<=innerHeight),true);
   await page.screenshot({path:path.join(shots,`manual-keyboard-open-${width}.png`)});
   await page.locator('.entry-keyboard-dismiss').click();
   assert.equal(await page.locator('#manual-keyboard').isVisible(),false);
  }
  assert.deepEqual(errors,[]);
  console.log('PASS split import/export entries; amount-only keypad; outside tap, drag, text focus and back dismissal; keypad input, collapsed save, draft preservation and 320/390/430px layout');
 } finally {await browser.close()}
})().catch(error=>{console.error(error);process.exitCode=1});
