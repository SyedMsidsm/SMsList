import sys,json,pathlib,traceback
ROOT=pathlib.Path(__file__).resolve().parent.parent

from playwright.sync_api import sync_playwright
from PIL import Image
OUT=ROOT/'design';CHROME=__import__('os').environ.get('SMS_CHROME')

def main():
 (ROOT/'work').mkdir(exist_ok=True)
 with sync_playwright() as p:
  browser=p.chromium.launch(executable_path=CHROME,headless=True,args=['--force-color-profile=srgb','--font-render-hinting=none'])
  page=browser.new_page(viewport={'width':1560,'height':1200},device_scale_factor=1)
  errors=[];checks=[]
  page.on('pageerror',lambda e:errors.append(str(e)))
  url=(OUT/'index.html').as_uri()
  page.goto(url+'?view=prototype&still=1');page.evaluate('document.fonts.ready')
  def click(a):page.locator(f'.phone [data-action="{a}"]').first.click()
  click('overlay:quick');page.locator('#quick-title').fill('Prepare weekend reading list');click('save:quick')
  assert page.evaluate("SmsDesign.state.tasks.some(t=>t.title==='Prepare weekend reading list'&&!t.due)")
  checks.append('Title-only Quick Capture saves an undated task')
  click('task:8');click('pin:8');assert page.evaluate('SmsDesign.state.tasks.find(t=>t.id===8).pinned')
  click('done:8');assert page.evaluate('SmsDesign.state.tasks.find(t=>t.id===8).done')
  click('undo');assert not page.evaluate('SmsDesign.state.tasks.find(t=>t.id===8).done')
  checks.append('Pin, completion, and Undo update sample state')
  page.evaluate("SmsDesign.goScreen('search')");page.locator('#search-input').fill('reading list');assert page.locator('#search-results .task-row').count()==1
  page.locator('#search-input').fill('zzzz-no-task');assert page.locator('#search-results').inner_text().find('No matching tasks')>=0
  checks.append('Search results and empty search state')
  page.evaluate("SmsDesign.state.selected=1;SmsDesign.goScreen('detail')");click('overlay:snooze');click('snoozemin:30');click('save:snooze')
  assert page.evaluate("SmsDesign.state.tasks[0].due==='2026-12-06T18:00' && SmsDesign.state.tasks[0].snoozed==='2026-12-06T17:30'")
  checks.append('Preset snooze changes reminder without moving deadline')
  click('overlay:snooze');page.locator('#custom-snooze').fill('2026-12-07T08:30');click('save:snooze')
  assert page.evaluate("SmsDesign.state.tasks[0].snoozed==='2026-12-07T08:30'")
  checks.append('Custom future-date snooze')
  click('edit:selected');page.locator('#edit-due').fill('2026-12-06T15:00');click('save:task');assert page.locator('#edit-error').inner_text()
  page.locator('#edit-due').fill('2026-12-06T18:00');click('overlay:repeat');click('repeatmode:Every day');click('save:repeat');click('save:task')
  assert page.evaluate("SmsDesign.state.tasks[0].repeat==='Every day'")
  checks.append('Editor validates time order and saves repeating schedule')
  click('overlay:actions');click('overlay:delete');click('delete:1');assert not page.evaluate('SmsDesign.state.tasks.some(t=>t.id===1)');click('undo');assert page.evaluate('SmsDesign.state.tasks.some(t=>t.id===1)')
  checks.append('Delete and Undo restore task')
  page.evaluate("SmsDesign.goScreen('reminders')");click('overlay:permissions');click('permissions:block');assert page.locator('.status-panel').first.inner_text().startswith('Notifications are off');click('overlay:permissions');click('permissions:allow')
  checks.append('Allowed and blocked notification simulations')
  page.evaluate("SmsDesign.goScreen('appearance')");click('theme:dark');assert page.locator('.phone.dark').count()==1;click('theme:light')
  checks.append('Light and dark theme switching')
  page.evaluate("SmsDesign.goScreen('widgetsetup')");click('widgetsize:expanded');assert page.locator('.widget.expanded').count()==1
  checks.append('Widget size selection')
  page.goto(url+'?still=1');page.evaluate('document.fonts.ready');page.screenshot(path=str(OUT/'overview.png'),full_page=True)
  screens=page.evaluate('SmsDesign.SCREENS.map(s=>s.id)')
  overflows=[]
  page.set_viewport_size({'width':390,'height':844})
  for theme in ['light','dark']:
   for screen in screens:
    page.goto(url+f'?single=1&view=prototype&screen={screen}&theme={theme}&still=1')
    page.evaluate('document.fonts.ready')
    page.screenshot(path=str(OUT/'screens'/f'{screen}-{theme}.png'))
    bad=page.evaluate("""() => [...document.querySelectorAll('.phone-content,.sheet,.phone .card,.phone .smart-card')].filter(e=>e.scrollWidth>e.clientWidth+2).map(e=>({class:e.className,sw:e.scrollWidth,cw:e.clientWidth}))""")
    if bad:overflows.append({'screen':screen,'theme':theme,'elements':bad})
   print(f'Exported {len(screens)} {theme} screens',flush=True)
  page.set_viewport_size({'width':1280,'height':1000})
  for theme in ['light','dark']:
   page.goto(url+f'?view=atlas&export=1&theme={theme}&still=1');page.evaluate('document.fonts.ready')
   assert page.locator('.atlas-item').count()==24
   page.screenshot(path=str(OUT/f'screen-atlas-{theme}.png'),full_page=True)
  page.goto(url+'?view=widgets&export=1&still=1');page.screenshot(path=str(OUT/'widgets.png'),full_page=True)
  page.goto(url+'?view=handoff&still=1');page.screenshot(path=str(ROOT/'work'/'handoff-review.png'),full_page=True)
  for width in [360,720,1024]:
   page.set_viewport_size({'width':width,'height':1000})
   page.goto(url+'?view=prototype&still=1')
   assert page.evaluate('document.documentElement.scrollWidth<=innerWidth+2'),f'page overflows at {width}'
   page.screenshot(path=str(ROOT/'work'/f'prototype-{width}.png'),full_page=True)
  checks.append('Responsive prototype at 360, 720, and 1024 px')
  page.set_viewport_size({'width':1024,'height':768})
  page.goto((OUT/'motion.html').as_uri());page.evaluate('document.fonts.ready')
  for t in [.6,4,12,23]:
   page.evaluate('(t)=>draw(t)',t);page.screenshot(path=str(OUT/f'motion-still-{t}.png'))
  assert page.locator('.tile').count()==24
  checks.append('24 deterministic motion cards at four timeline positions')
  report={'checks':checks,'runtime_errors':errors,'horizontal_overflows':overflows,'screens_exported':48,'note':'Design prototype checks only. Android delivery, persistence, and launcher behavior are not implemented or tested.'}
  (OUT/'verification.json').write_text(json.dumps(report,indent=2),encoding='utf-8')
  print(json.dumps(report,indent=2),flush=True)
  browser.close()
  if errors or overflows:raise SystemExit('Design review found issues')
if __name__=='__main__':main()
