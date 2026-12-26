const { chromium } = require('playwright-core');
const assert = require('node:assert/strict');

(async () => {
  const browser = await chromium.launch({ executablePath: process.env.CHROME || undefined });
  try {
    const page = await browser.newPage({viewport:{width:1420,height:950}});
    page.setDefaultTimeout(10000);
    const errors = [];
    page.on('pageerror',err => errors.push(err.message));
    const url = process.env.URL_TEST || 'http://127.0.0.1:18413/';
    const board = await page.request.get(new URL('api/board',url).href);
    assert.equal(board.status(),200,'GET /api/board must create a private dispatch board');
    const initial = await board.json();
    assert.equal(initial.role,'MANAGER');
    assert.ok(initial.jobs.length>=4 && initial.customers.length && initial.technicians.length);
    const click = name => page.getByRole('button',{name,exact:true}).first().click();
    const seen = value => page.getByText(value,{exact:true}).first().waitFor();
    await page.goto(url);
    const shot = async name => {
      if (process.env.QA_DIR)
        await page.screenshot({path:require('path').join(process.env.QA_DIR,name+'.png'),fullPage:true});
    };
    const wideEnough = async () => {
      assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false);
    };
    await seen('Dispatch board');
    await shot('desktop-en');
    await wideEnough();
    await click('Español');
    await seen('Panel de órdenes');
    await shot('desktop-es');
    await click('English');
    await click('New customer');
    await page.fill('#name','Magnolia Clinic');
    await page.fill('#location','Cary');
    await click('Save customer');
    await click('New order');
    await page.selectOption('#customer',{label:'Magnolia Clinic'});
    await page.fill('#description','Annual inspection');
    await page.fill('#scheduled','2030-07-01');
    await page.fill('#price','189.50');
    await click('Schedule order');
    await seen('Annual inspection');
    for (const stage of ['Start work','Complete','Issue invoice','Mark paid']) {
      await click(stage);
    }
    await seen('Print invoice');
    await shot('invoice');
    if(process.env.QA_DIR) await page.pdf({path:require('path').join(process.env.QA_DIR,'invoice.pdf')});
    await click('Close');
    await page.selectOption('#workspace','SOUTH');
    await seen('South Mechanical');
    assert.equal(await page.getByText('Magnolia Clinic').count(),0);
    await page.selectOption('#role','AUDITOR');
    await page.locator('#role').evaluate(el=>el.blur());
    await page.getByText('Read-only access',{exact:true}).waitFor();
    assert.equal(await page.getByRole('button',{name:'New order'}).count(),0);
    await click('Español');
    await page.setViewportSize({width:360,height:810});
    await page.reload();
    await seen('Solo lectura');
    assert.equal(await page.locator('html').getAttribute('lang'),'es');
    assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false);
    await page.selectOption('#role','MANAGER');
    await seen('Nueva orden');
    await page.selectOption('#workspace','NORTH');
    await seen('Annual inspection');
    await shot('mobile-es');
    await wideEnough();
    await click('English');
    await shot('mobile-en');
    await wideEnough();
    assert.equal(await page.locator('html').getAttribute('lang'),'en');
    await page.setViewportSize({width:1320,height:860});
    await click('Technicians');
    await click('New technician');
    await page.fill('#name','Sam Example');
    await click('Save technician');
    await seen('Sam Example');
    await click('Español');
    await seen('Sam Example');
    await click('English');
    assert.deepEqual(errors,[]);
    console.log('PASS ServiceDesk: API, lifecycle, cross-tenant isolation, roles and languages');
  } finally { await browser.close(); }
})().catch(e=>{console.error(e);process.exitCode=1});
