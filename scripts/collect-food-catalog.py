from pathlib import Path
import json,urllib.request,time,concurrent.futures,math
ROOT=Path(r'C:/Users/sadase/Desktop/app만들기/건강어플')
KEYS=json.loads((ROOT/'settings/food-api.json').read_text())
OUT=ROOT/'food-data';OUT.mkdir(exist_ok=True)
def get(url):
 for attempt in range(4):
  try:
   with urllib.request.urlopen(url,timeout=90) as f:return json.load(f)
  except Exception:
   if attempt==3:raise RuntimeError('Official API request failed (URL redacted)') from None
   time.sleep(attempt+1)
def save(name,obj):
 p=OUT/name;p.write_text(json.dumps(obj,ensure_ascii=False,separators=(',',':')),encoding='utf-8')
recipes=[]
for start in (1,1001):
 d=get('https://openapi.foodsafetykorea.go.kr/api/'+KEYS['recipe']+'/COOKRCP01/json/'+str(start)+'/'+str(start+999))['COOKRCP01']
 assert d['RESULT']['CODE']=='INFO-000'
 recipes+=d.get('row',[])
save('recipes.json',recipes)
base='https://apis.data.go.kr/1471000/FoodNtrCpntDbInfo03/getFoodNtrCpntDbInq03?serviceKey='+KEYS['nutrition']+'&type=json&numOfRows=500&pageNo='
def page(n):
 p=OUT/('foods-'+str(n)+'.json')
 if p.exists():return len(json.loads(p.read_text('utf-8')))
 d=get(base+str(n));assert d['header']['resultCode']=='00'
 rows=d['body']['items'];rows=[{k:r.get(k) for k in ['FOOD_CD','FOOD_NM_KR','DB_GRP_NM','FOOD_CAT1_NM','SERVING_SIZE','AMT_NUM1','AMT_NUM3','AMT_NUM4','AMT_NUM6','AMT_NUM7','AMT_NUM8','AMT_NUM13','MAKER_NM','SUB_REF_NAME','UPDATE_DATE']} for r in rows]
 save(p.name,rows);return len(rows)
d=get(base+'1');total=int(d['body']['totalCount']);pages=math.ceil(total/500)
count=0
with concurrent.futures.ThreadPoolExecutor(max_workers=6) as pool:
 for i,n in enumerate(pool.map(page,range(1,pages+1)),1):
  count+=n
  if i%25==0:print('Nutrition pages',i,'/',pages,flush=True)
assert count==total
index=[]
for n in range(1,pages+1):
 for r in json.loads((OUT/('foods-'+str(n)+'.json')).read_text('utf-8')):index.append([r['FOOD_NM_KR'],r['FOOD_CD'],n,r['MAKER_NM'] or '',r['DB_GRP_NM'] or ''])
save('food-index.json',index)
save('manifest.json',{'collectedAt':time.strftime('%Y-%m-%d'),'recipes':len(recipes),'foods':count,'pages':pages,'source':'식품의약품안전처','nutritionSource':'https://www.data.go.kr/data/15127578/openapi.do','recipeSource':'https://www.foodsafetykorea.go.kr/api/newDatasetDetail.do?svc_no=COOKRCP01'})
print('COMPLETE',len(recipes),count,flush=True)

