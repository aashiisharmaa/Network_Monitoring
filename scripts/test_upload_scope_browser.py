"""Synthetic browser check: file selectors and alarm filter requests stay scoped."""
from urllib.parse import urlsplit, parse_qs
from playwright.sync_api import sync_playwright, expect

calls = []
uploads = [
    {'id': 11, 'fileName': 'alarm_named_kpi.csv', 'remarks': '[kpi] upload'},
    {'id': 12, 'fileName': 'kpi_named_site.csv', 'remarks': '[site] upload'},
    {'id': 13, 'fileName': 'site_named_alarm.csv', 'remarks': '[alarm] upload'},
]

def api(route):
    req = route.request
    parsed = urlsplit(req.url)
    path = parsed.path.removeprefix('/api/v1/').lstrip('/')
    headers = {'Access-Control-Allow-Origin': 'http://localhost:5173', 'Access-Control-Allow-Headers': '*', 'Access-Control-Allow-Methods': 'GET,POST,OPTIONS'}
    if req.method == 'OPTIONS':
        route.fulfill(status=204, headers=headers); return
    query = parse_qs(parsed.query)
    calls.append((path, query))
    payload = {'success': True, 'data': []}
    if path == 'upload/uploads/history': payload['data'] = uploads
    elif path == 'upload/site-data':
        payload.update(data=[{'id': 1, 'Site_Name': 'SITE_ONLY', 'Cell_Name': 'CELL_1', 'lat': 1, 'lon': 2}], pagination={'totalCount': 1, 'totalPages': 1, 'hasNextPage': False})
    elif path == 'upload/alarm-data': payload['pagination'] = {'totalCount': 0}
    elif path == 'sites/summary': payload['data'] = {'data': []}
    elif path == 'sites/intelligence': payload['data'] = {'data': []}
    elif path == 'site-prediction/recommendations': payload['data'] = {'data': []}
    elif path == 'site-prediction/summary': payload['data'] = {}
    elif path == 'alarms/summary': payload['data'] = {}
    elif path == 'alarms': payload['data'] = {'items': [], 'total': 0}
    elif path == 'dashboard/stats': payload['data'] = {'totalCells': 1, 'totalSites': 1}
    elif path == 'kpi/dynamic/summary': payload = {'success': True, 'metrics': []}
    route.fulfill(json=payload, headers=headers)

with sync_playwright() as p:
    browser = p.chromium.launch(channel='chrome', headless=True)
    context = browser.new_context()
    context.add_init_script("localStorage.setItem('authToken','synthetic-token');localStorage.setItem('user',JSON.stringify({id:1,role:'SUPER_ADMIN',companyId:1,email:'qa@example.test'}));")
    context.route('http://localhost:3001/**', api)
    page = context.new_page()
    page.goto('http://localhost:5173/')
    kpi = page.get_by_label('KPI file scope')
    expect(kpi).to_have_value('11')
    assert kpi.locator('option').count() == 1
    page.goto('http://localhost:5173/sites')
    select = page.get_by_label('Site upload file')
    expect(select).to_have_value('12')
    assert select.locator('option').count() == 1
    expect(page.get_by_text('SITE_ONLY', exact=True)).to_be_visible()
    assert any(path == 'upload/site-data' and query.get('fileId') == ['12'] for path, query in calls)
    page.goto('http://localhost:5173/alarms')
    expect(page.get_by_text('Uploaded Alarm Rows', exact=True)).to_be_visible()
    alarm_select = page.locator('select').first
    expect(alarm_select).to_have_value('13')
    assert alarm_select.locator('option').count() == 1
    page.get_by_label('Circle or area').fill('MUM')
    page.get_by_label('Alarm from date').fill('2024-10-01')
    page.get_by_label('Alarm to date').fill('2024-10-08')
    page.wait_for_function("""() => document.querySelector('input[aria-label="Alarm to date"]').value === '2024-10-08'""")
    for _ in range(40):
        if any(path == 'upload/alarm-data' and q.get('fileId') == ['13'] and q.get('circle') == ['MUM'] and q.get('endDate') == ['2024-10-08T23:59:59.999999999'] for path, q in calls): break
        page.wait_for_timeout(100)
    else: raise AssertionError('Alarm request did not preserve file, area and date scope')
    browser.close()
print('Synthetic upload-scope browser checks passed')
