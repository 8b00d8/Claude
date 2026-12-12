const {chromium}=require('playwright');
(async()=>{const b=await chromium.launch();const p=await b.newPage({viewport:{width:960,height:540},deviceScaleFactor:1});
const errs=[];p.on('pageerror',e=>errs.push(e.message));
await p.goto('file://'+require('path').resolve(__dirname,'../web-preview')+'/index.html?shot=1');await p.waitForTimeout(1500);
const ids=await p.evaluate(()=>SKINS.map(s=>s.id));
for(const id of ids){await p.evaluate(i=>applySkin(i),id);await p.waitForTimeout(900);
 await p.screenshot({path:require('path').resolve(__dirname,'../web-preview/themes',id+'.jpg'),type:'jpeg',quality:80});}
console.log(ids.length, errs.join('\n')||'no errors');await b.close();})();
