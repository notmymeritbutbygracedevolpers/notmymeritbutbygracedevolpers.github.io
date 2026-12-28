// A small stand-in for the services of Google, so that the script for the sheet can be tried without an account.
const fs=require('fs'),vm=require('vm'),crypto=require('crypto');
function Sheet(name){this.name=name;this.rows=[];this.format={};}
Sheet.prototype={getName(){return this.name},getLastColumn(){return Math.max(0,...this.rows.map(r=>{let n=r.length;while(n&&r[n-1]==='')n--;return n}))},getMaxRows(){return 1000},setFrozenRows(){},
 getRange(r,c,h,w){h=h||1;w=w||1;const s=this;const g={setNumberFormat(){return g},setFontWeight(){return g},getSheet(){return s},getRow(){return r},getLastRow(){return r+h-1},
  setValues(v){if(v.length!==h||v.some(x=>x.length!==w))throw new Error('size '+v.length+'x'+v[0].length+' for '+h+'x'+w);v.forEach((row,i)=>row.forEach((x,j)=>{while(s.rows.length<r+i)s.rows.push([]);const R=s.rows[r+i-1];while(R.length<c+j)R.push('');if(typeof x!=='string')throw new Error('not text: '+x);R[c+j-1]=x}));return g},
  setValue(x){return g.setValues([[x]])},getDisplayValues(){return Array.from({length:h},(_,i)=>Array.from({length:w},(_,j)=>((s.rows[r+i-1]||[])[c+j-1])??''))}};return g},
 getDataRange(){return this.getRange(1,1,Math.max(1,this.rows.length),Math.max(1,this.getLastColumn()))}};
function make(script){
 const sheets={},props={},files=[];let ids=0;
 const book={getSheetByName:n=>sheets[n]||null,insertSheet:n=>sheets[n]=new Sheet(n),getName:()=>'Test sheet',getUrl:()=>'https://sheet'};
 const folder=(name,up)=>{const f={name,up,kids:[],files:[],getName:()=>name,getFoldersByName:n=>it(f.kids.filter(k=>k.name===n)),createFolder:n=>{const k=folder(n,f);f.kids.push(k);return k},createFile:b=>{const x={id:'file'+(++ids),blob:b,up:f,trashed:false,getId:()=>x.id,getUrl:()=>'https://drive/'+x.id,getName:()=>b.name,getBlob:()=>b,getParents:()=>it([f]),setTrashed(t){x.trashed=t}};f.files.push(x);files.push(x);return x},getParents:()=>it(up?[up]:[])};return f};
 const it=a=>{let i=0;return{hasNext:()=>i<a.length,next:()=>a[i++]}};const drive=folder('My Drive',null);
 const blob=(data,mime,name)=>({data:Buffer.from(data),mime,name,getBytes(){return this.data},getContentType(){return this.mime},getDataAsString(){return this.data.toString('utf8')}});
 const ctx={console,JSON,Math,Date,Object,Number,String,Error,SpreadsheetApp:{getActiveSpreadsheet:()=>book},PropertiesService:{getScriptProperties:()=>({getProperty:k=>props[k]??null,setProperty:(k,v)=>{props[k]=v}})},LockService:{getScriptLock:()=>({tryLock:()=>true,releaseLock(){}})},
  ContentService:{MimeType:{JSON:'json'},createTextOutput:t=>({text:t,setMimeType(){return this}})},HtmlService:{createHtmlOutput:t=>({html:t,setTitle(){return this},addMetaTag(){return this}})},
  Utilities:{getUuid:()=>crypto.randomUUID(),newBlob:(d,m,n)=>blob(d,m,n),base64Decode:s=>Buffer.from(s,'base64'),base64Encode:b=>Buffer.from(b).toString('base64'),ungzip:b=>blob(require('zlib').gunzipSync(b.data))},
  DriveApp:{getFoldersByName:n=>it(drive.kids.filter(k=>k.name===n)),createFolder:n=>drive.createFolder(n),getFileById:id=>{const f=files.find(f=>f.id===id);if(!f)throw new Error('no such file');return f}}};
 vm.createContext(ctx);vm.runInContext(script,ctx);return{ctx,sheets,files,drive,post:o=>JSON.parse(ctx.doPost({postData:{contents:typeof o==='string'?o:JSON.stringify(o)}}).text)};
}
module.exports={make};
