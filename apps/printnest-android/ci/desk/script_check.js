// Tries the script for the Google Sheet by itself. Usage: node ci/desk/script_check.js
const {make}=require('./fake.js'),fs=require('fs'),assert=require('assert');
const src=fs.readFileSync(__dirname+'/../../core/hub/src/main/resources/app/printnest/hub/sheet.gs','utf8');
const T={Clients:['name','phones'],Ledger:['book','name','income']};const key='k'.repeat(32);
const zipped=require('zlib').gzipSync('<h1>Desk \u20b9</h1>').toString('base64');
const g=make(src.replace('@KEY@',key).replace('@TABLES@',JSON.stringify(T)).replace('@DESK@',zipped));
assert.equal(g.ctx.doGet().html,'<h1>Desk \u20b9</h1>');
assert.deepEqual(g.post('rubbish'),{ok:false,error:'unreadable'});assert.deepEqual(g.post({key:'x',action:'sync'}),{ok:false,error:'key'});assert.deepEqual(g.post({key,action:'nothing'}),{ok:false,error:'action'});
assert.equal(g.post({key,action:'hello'}).name,'Test sheet');
let a=g.post({key,action:'sync',since:0,rows:{Clients:[{id:'1',name:'Anna',phones:'9',changed:'100',gone:''}],Ledger:[{id:'l1',book:'b',name:'x',income:'7371',changed:'100',gone:''},{id:'l2',book:'b',name:'y',income:'5',changed:'100',gone:''}]}});
assert.equal(a.ok,true);assert.deepEqual(a.rows,{});assert.equal(g.sheets.Ledger.rows.length,3);
// another device asks for everything
let b=g.post({key,action:'sync',since:0});assert.equal(b.rows.Clients.length,1);assert.equal(b.rows.Ledger.length,2);assert.equal(b.rows.Clients[0].name,'Anna');assert.ok(!('stamp' in b.rows.Clients[0]));assert.ok(b.stamp>a.stamp);
// nothing new
assert.deepEqual(g.post({key,action:'sync',since:b.stamp}).rows,{});
// a newer change of the second device reaches the first one
let c=g.post({key,action:'sync',since:b.stamp,rows:{Clients:[{id:'1',name:'Anna Paul',phones:'9',changed:'200',gone:''}]}});assert.deepEqual(c.rows,{});
let d=g.post({key,action:'sync',since:a.stamp});assert.equal(d.rows.Clients[0].name,'Anna Paul');assert.equal(d.rows.Ledger,undefined);
// an older change loses, and the sender gets the newer version
let e=g.post({key,action:'sync',since:c.stamp+1e9,rows:{Clients:[{id:'1',name:'Old',changed:'150'}]}});assert.equal(e.rows.Clients[0].name,'Anna Paul');
// a line typed by hand, and one that is changed by hand
g.sheets.Clients.rows.push(['','Typed by hand','8','','','']);let f=g.post({key,action:'sync',since:d.stamp});assert.equal(f.rows.Clients.length,1);assert.equal(f.rows.Clients[0].name,'Typed by hand');assert.ok(f.rows.Clients[0].id.length>20);
g.sheets.Clients.rows[1][1]='Anna P';g.ctx.onEdit({range:g.sheets.Clients.getRange(2,2)});let h=g.post({key,action:'sync',since:f.stamp});
// the stamp of an edit is the clock, the stamp of a request may already be a little ahead
if(!h.rows.Clients){console.log('edit in the same moment is not seen');process.exit(1)}
assert.equal(h.rows.Clients[0].name,'Anna P');assert.ok(Number(h.rows.Clients[0].changed)>1e12);
// a new column of a later version
const g2=make(src.replace('@KEY@',key).replace('@TABLES@',JSON.stringify({Clients:['name','phones','mail']})).replace('@DESK@',''));g2.sheets.Clients=g.sheets.Clients;let i=g2.post({key,action:'sync',since:0,rows:{Clients:[{id:'9',name:'New',phones:'1',mail:'m@x',changed:'1'}]}});assert.equal(i.ok,true);assert.equal(g2.post({key,action:'sync',since:0}).rows.Clients.find(r=>r.id==='9').mail,'m@x');
// files
let p=g.post({key,action:'put',client:'Anna / Paul',name:'rc.jpg',mime:'image/jpeg',data:Buffer.from('abc').toString('base64')});assert.ok(p.ok&&p.id);let q=g.post({key,action:'get',id:p.id});assert.equal(Buffer.from(q.data,'base64').toString(),'abc');assert.equal(q.mime,'image/jpeg');
const other=g.drive.createFile({name:'private.txt',data:Buffer.from('x'),getBytes(){return this.data},getContentType(){return 't'}});assert.equal(g.post({key,action:'get',id:other.getId()}).ok,false);assert.equal(g.post({key,action:'bin',id:p.id}).ok,true);assert.ok(g.files[0].trashed);
// a line without a stamp was written by the page in Claude
g.sheets.Clients.rows[1][1]='Anna in Claude';g.sheets.Clients.rows[1][g.sheets.Clients.rows[0].indexOf('stamp')]='';let k=g.post({key,action:'sync',since:h.stamp});assert.equal(k.rows.Clients[0].name,'Anna in Claude');assert.deepEqual(g.post({key,action:'sync',since:k.stamp}).rows,{});
console.log('SHEET SCRIPT CHECK PASSED');
