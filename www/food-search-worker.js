function normalizeFoodText(value){
 return String(value??'').normalize('NFKC').toLowerCase().replace(/[^\p{L}\p{N}]+/gu,' ').trim();
}
function searchFoods(index,query,page=0,size=24){
 const terms=normalizeFoodText(query).split(' ').filter(Boolean);
 const start=page*size;
 if(!terms.length)return {total:index.length,rows:index.slice(start,start+size)};
 const exact=terms.join('');
 const buckets=Array.from({length:10},()=>[]);
 for(const row of index){
  const name=normalizeFoodText(row[0]);
  const compactName=name.replaceAll(' ','');
  const categoryOffset=row[4]==='음식'&&!row[3]?0:1;
  let score;
  if(compactName===exact)score=categoryOffset;
  else if(terms.every(term=>compactName.includes(term))){
   const words=name.split(' ');
   score=(terms.every(term=>words.includes(term))?2:4)+categoryOffset;
  }else{
   if(!row[3])continue;
   const maker=normalizeFoodText(row[3]).replaceAll(' ','');
   if(!terms.every(term=>compactName.includes(term)||maker.includes(term)))continue;
   score=6+categoryOffset;
  }
  buckets[score].push(row);
 }
 const total=buckets.reduce((sum,bucket)=>sum+bucket.length,0);
 return {total,rows:buckets.flat().slice(start,start+size)};
}
if(typeof module==='object'&&module.exports)module.exports={searchFoods};
if(typeof self==='object'){
 let indexPromise;
 let newest=0;
 self.onmessage=async ({data:{id,q,page=0,size=24}})=>{
  newest=id;
  try{
   if(!indexPromise)indexPromise=fetch('food-data/food-index.json').then(response=>{
    if(!response.ok)throw Error();
    return response.json();
   });
   const index=await indexPromise;
   if(id!==newest)return;
   self.postMessage({id,...searchFoods(index,q,page,size)});
  }catch{
   indexPromise=null;
   self.postMessage({id,error:true});
  }
 };
}
