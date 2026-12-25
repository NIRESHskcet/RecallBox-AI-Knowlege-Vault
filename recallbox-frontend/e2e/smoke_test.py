# Playwright smoke + responsive test. Run: npm run build && npx vite preview --port 4173 (mock mode), then: python3 e2e/smoke_test.py
from playwright.sync_api import sync_playwright
import json
BASE='http://127.0.0.1:4173'
W=[1440,1280,768,393,320]
res={'overflow':[], 'errors':[], 'steps':[]}
def step(n, ok, extra=''): res['steps'].append((n, 'PASS' if ok else 'FAIL', extra))
with sync_playwright() as p:
    b=p.chromium.launch()
    ctx=b.new_context(viewport={'width':1440,'height':900}); pg=ctx.new_page()
    pg.on('console', lambda m: res['errors'].append(m.text) if m.type=='error' and 'fonts.g' not in m.text and 'ERR_' not in m.text else None)
    pg.on('pageerror', lambda e: res['errors'].append(str(e)))
    pg.goto(BASE+'/app'); pg.wait_for_url('**/login'); step('protected route redirects to /login', True)
    pg.get_by_role('button', name='Continue with Google').click()
    pg.wait_for_url('**/app', timeout=8000); step('mock Google login -> /app', True)
    pg.wait_for_selector('text=Recently Saved Resources'); pg.wait_for_selector('article')
    step('dashboard lists recent resources', pg.locator('article').count()>=5, str(pg.locator('article').count()))
    # quick save
    pg.fill('input[aria-label="URL to save"]','https://example.com/new-article'); pg.get_by_role('button',name='Save',exact=True).click()
    pg.wait_for_selector('text=Saved. Extraction has been queued.'); step('save URL creates resource (QUEUED)', pg.locator('text=Queued').count()>0 or pg.locator('text=Processing').count()>0)
    # duplicate
    pg.wait_for_timeout(600)
    pg.fill('input[aria-label="URL to save"]','https://example.com/new-article'); pg.get_by_role('button',name='Save',exact=True).click()
    pg.wait_for_selector('text=already saved'); step('duplicate URL handled (409)', True)
    # invalid
    pg.fill('input[aria-label="URL to save"]','nope'); pg.get_by_role('button',name='Save',exact=True).click()
    step('invalid URL validation', pg.locator('text=valid http').count()>0)
    # favorite toggle
    star=pg.locator('article').first.locator('button[aria-pressed]')
    before=star.get_attribute('aria-pressed'); star.click(); pg.wait_for_timeout(500)
    step('favorite toggle', star.get_attribute('aria-pressed')!=before)
    # detail
    pg.locator('article h3 a').nth(1).click(); pg.wait_for_selector('text=AI summary'); step('resource detail opens', True)
    pg.get_by_role('button',name='Edit').click(); pg.fill('#ed-title','Edited title X'); pg.get_by_role('button',name='Save changes').click()
    pg.wait_for_selector('h1:has-text("Edited title X")'); step('edit resource title', True)
    # collections + panel
    pg.goto(BASE+'/app/collections'); pg.wait_for_selector('h2 a'); pg.locator('h2 a').first.click()
    pg.wait_for_selector('text=Collection view'); step('collection panel opens', True)
    pg.get_by_role('button',name='Add resource').click(); pg.wait_for_selector('text=Add resources')
    pg.wait_for_selector('input[type=checkbox]', timeout=5000); boxes=pg.locator('input[type=checkbox]'); n=boxes.count()
    if n: boxes.first.check(); pg.get_by_role('button',name='Add 1 selected').click(); pg.wait_for_selector('text=Added 1 resource')
    step('add resource to collection', n>0)
    pg.get_by_role('button',name='Done').click()
    pg.get_by_role('button',name='Create Collection').click(); pg.fill('#cc-name','Test Collection'); pg.get_by_role('button',name='Create',exact=True).click()
    pg.wait_for_selector('text=Collection created.'); step('create collection', True)
    # favorites
    pg.goto(BASE+'/app/favorites'); pg.wait_for_selector('article'); step('favorites list', pg.locator('article').count()>0)
    # search keyword & semantic
    pg.goto(BASE+'/app/search?q=design'); pg.wait_for_selector('article'); step('keyword search', True)
    pg.goto(BASE+'/app/search?q=embeddings&mode=semantic'); pg.wait_for_selector('text=Similarity'); step('semantic search (mock)', True)
    pg.goto(BASE+'/app/search?q=zzzzqq'); pg.wait_for_selector('text=No results'); step('search empty state', True)
    # assistant
    pg.goto(BASE+'/app/assistant'); pg.fill('textarea[aria-label="Your question"]','What do I know about embeddings?'); pg.keyboard.press('Enter')
    pg.wait_for_selector('text=Sources', timeout=8000); step('assistant answer with sources', True)
    # settings theme
    pg.goto(BASE+'/app/settings'); pg.get_by_role('radio',name='Dark Low-light focus mode').click(); pg.wait_for_timeout(200)
    step('dark theme applies', pg.evaluate("document.documentElement.classList.contains('dark')"))
    pg.get_by_role('radio',name='Light Daylight studio canvas').click()
    # logout confirmation
    pg.get_by_role('button',name='Logout').first.click(); pg.wait_for_selector('text=Are you sure you want to log out?'); pg.get_by_role('button',name='Log out').click()
    pg.wait_for_url('**/login'); step('logout via confirmation', True)
    # responsive sweep (re-login)
    pg.get_by_role('button', name='Continue with Google').click(); pg.wait_for_url('**/app/**')
    routes=['/','/login','/register','/app','/app/collections','/app/favorites','/app/search?q=design','/app/assistant','/app/profile','/app/settings']
    first=None
    for w in W:
        pg.set_viewport_size({'width':w,'height':900})
        for r in routes:
            pg.goto(BASE+r); pg.wait_for_timeout(450)
            if r in ('/login','/register') : 
                pass
            sw=pg.evaluate("document.documentElement.scrollWidth"); cw=pg.evaluate("document.documentElement.clientWidth")
            if sw>cw+1: res['overflow'].append((w,r,sw,cw))
            if r in ('/app','/app/collections','/','/app/profile') and w in (1440,393,320):
                pg.screenshot(path=f"/tmp/shots/{w}_{r.strip('/').replace('/','_') or 'landing'}.png")
        # collection panel + detail at width
        pg.goto(BASE+'/app/collections'); pg.wait_for_selector('h2 a'); pg.locator('h2 a').first.click(); pg.wait_for_timeout(500)
        sw=pg.evaluate("document.documentElement.scrollWidth"); cw=pg.evaluate("document.documentElement.clientWidth")
        if sw>cw+1: res['overflow'].append((w,'collection panel',sw,cw))
        if w in (1440,320): pg.screenshot(path=f"/tmp/shots/{w}_panel.png")
        pg.goto(BASE+'/app'); pg.wait_for_selector('article h3 a'); pg.locator('article h3 a').first.click(); pg.wait_for_selector('text=AI summary'); pg.wait_for_timeout(300)
        sw=pg.evaluate("document.documentElement.scrollWidth"); cw=pg.evaluate("document.documentElement.clientWidth")
        if sw>cw+1: res['overflow'].append((w,'detail',sw,cw))
    pg.set_viewport_size({'width':393,'height':800}); pg.goto(BASE+'/app'); pg.get_by_role('button',name='Open menu').click(); pg.locator('nav[aria-label="Primary"]').last.wait_for(state='visible'); step('mobile drawer opens', True)
    pg.screenshot(path='/tmp/shots/393_drawer.png')
    b.close()
for s in res['steps']: print(*s)
print('OVERFLOW', res['overflow']); print('ERRORS', res['errors'][:8])
