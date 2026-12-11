const test=require('node:test'),assert=require('node:assert/strict'),C=require('../meal-core.js');
test('calendar uses complete local dates, handles month/year/leap transitions',()=>{assert.equal(C.shift('2026-12-31',1),'2027-01-01');assert.equal(C.shift('2028-02-28',1),'2028-02-29');assert.equal(C.validDate('2026-02-29'),false);assert.equal(C.week('2026-10-31')[0],'2026-10-26');});
test('unknown nutrients are excluded and marked incomplete; known zero stays known',()=>{const sum=C.totals([{nutrients:{kcal:0,protein:0}},{nutrients:{kcal:100,protein:null}},{nutrients:{kcal:null}}]);assert.deepEqual(sum.kcal,{value:100,known:2,total:3,complete:false});assert.equal(sum.protein.known,1);assert.equal(sum.protein.value,0);});
test('100g nutrition scales actual amount and retains missing fields',()=>{const n=C.scale({nutrients:{kcal:200,protein:10,sodium:null}},50);assert.equal(n.kcal,100);assert.equal(n.protein,5);assert.equal(n.sodium,null);assert.throws(()=>C.scale({nutrients:{}},-1));});
test('copy keeps original eaten entries, creates plans and prevents repeated copies',()=>{const a=[{id:'x',date:'2026-12-31',slot:'lunch',status:'eaten',name:'점심',nutrients:C.blankNutrients()}];assert.equal(C.copyDay(a,'2026-12-31','2027-01-01'),1);assert.equal(a[0].status,'eaten');assert.equal(a[1].status,'planned');assert.equal(C.copyDay(a,'2026-12-31','2027-01-01'),0);});
test('shopping merges identical name/unit only, adjusts servings and unchecks replenishment',()=>{const list=[];C.addGroceries(list,[{name:'두부',amount:100,unit:'g'}],2);list[0].checked=true;C.addGroceries(list,[{name:'두부',amount:50,unit:'g'},{name:'두부',amount:1,unit:'모'}]);assert.equal(list.length,2);assert.equal(list[0].amount,250);assert.equal(list[0].checked,false);assert.equal(list[1].amount,1);});
test('backup rejects malformed dates, duplicate IDs and unsafe photo payloads',()=>{
 const state=C.initial();
 assert.equal(C.validate(state).recipes.length,0);
 state.recipes.push({id:'recipe-1',title:'두부',servings:1,minutes:0,ingredients:[]});
 assert.equal(C.validate(state).recipes.length,1);
 for(const change of [
  s=>s.recipes.push(s.recipes[0]),
  s=>s.recipes[0].image='javascript:alert(1)',
  s=>s.entries.push({id:'x',date:'2026-99-01',slot:'lunch',status:'eaten',name:'x',nutrients:{}})
 ]){
  const invalid=structuredClone(state);
  change(invalid);
  assert.throws(()=>C.validate(invalid));
 }
});
test('official food reference survives a backup and later portion changes',()=>{
 const state=C.initial(),officialFood={name:'김밥',source:'공식 식품 영양정보',nutrients:{kcal:150,protein:4,sodium:null}};
 state.entries.push({id:'meal-1',date:'2026-12-11',slot:'lunch',status:'eaten',name:officialFood.name,grams:100,nutrients:C.scale(officialFood,100),officialFood});
 const restored=C.validate(JSON.parse(JSON.stringify(state))).entries[0];
 assert.deepEqual(C.scale(restored.officialFood,50),{kcal:75,protein:2,carbs:null,fat:null,fiber:null,sugar:null,sodium:null});
 state.entries[0].officialFood.nutrients.kcal=-1;
 assert.throws(()=>C.validate(state),/양은/);
});

test('food search matches reordered Korean food words, spacing and brands',()=>{
 const {searchFoods}=require('../www/food-search-worker.js');
 const foods=[
  ['채소 참치김밥','a',1,'어떤브랜드','가공식품'],
  ['김밥_채소','b',1,'','음식'],
  ['김밥','c',1,'','음식'],
  ['컵 즉석현미밥','d',1,'햇반','가공식품']
 ];
 assert.equal(searchFoods(foods,'채소 김밥').rows[0][1],'b');
 assert.equal(searchFoods(foods,'김밥채소').rows[0][1],'b');
 assert.equal(searchFoods(foods,'햇반 현미밥').rows[0][1],'d');
 assert.deepEqual(searchFoods(foods,'채소 김밥',1,1),{total:2,rows:[foods[0]]});
 assert.deepEqual(searchFoods(foods,'없는 음식'),{total:0,rows:[]});
});
