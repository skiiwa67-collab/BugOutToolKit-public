// Bug-Out Toolset v1 prototype. Primary: resource clusters + vetted group egress. Family = secondary toggle.
const W=40,H=30,S=10,COL={supply:'#3c3',equipment:'#39f',vehicle:'#fa0',skill:'#a5f'};
const SCEN={riots:{n:'Riots',m:2},nuclear:{n:'Nuclear (worst case)',m:4,plume:1},pandemic:{n:'Pandemic',m:2},grid:{n:'Grid attack',m:1},water:{n:'Water attack',m:2},emp:{n:'EMP',m:1,noEngine:1}};
const SPEED={foot:5,bike:15,engine:40};// km/h
const seed={items:[
 {id:1,type:'supply',name:'Water 20L',qty:4,x:6,y:5,owner:'me'},{id:2,type:'equipment',name:'Radio/Starlink kit',qty:1,x:6,y:5,owner:'me'},
 {id:3,type:'vehicle',name:'Dirt bike',qty:1,x:7,y:6,owner:'Sam'},{id:4,type:'skill',name:'EMT',qty:1,x:7,y:6,owner:'Sam'},
 {id:5,type:'supply',name:'Food (7 day)',qty:3,x:30,y:8,owner:'Lee'},{id:6,type:'skill',name:'Mechanic',qty:1,x:30,y:8,owner:'Lee'}],
 group:{members:['me','Sam'],start:[6,5],dest:[36,26]},family:[['me','Lee']],
 auth:{src:'Engine 12 (fire)',tier:'A3',via:[24,24],t:Date.now()-3*60000},
 reports:[{kind:'Road blocked by crowd',src:'Lee',tier:'A0',t:Date.now()-12*60000},{kind:'Exit via south road',src:'Engine 12 (fire)',tier:'A3',t:Date.now()-3*60000}],
 hazards:{riots:[[20,14,5]],nuclear:[[18,10,4]],pandemic:[[22,18,4]],grid:[[15,20,3]],water:[[25,12,4]],emp:[[20,15,3]]}};
let st=JSON.parse(localStorage.getItem('bugout')||'null')||seed;if(!st.auth){st.auth=seed.auth;st.reports=seed.reports}
const ui={famFirst:0,authLost:0,lostAt:0,choice:'suggested',ground:null,solo:0};const ago=t=>Math.round((Date.now()-t)/60000)+'m ago';
const save=()=>localStorage.setItem('bugout',JSON.stringify(st));
const $=s=>document.querySelector(s),svg=$('#map');
const layers={clusters:1,hazards:1,route:1,family:0};
for(const k in SCEN)$('#scenario').add(new Option(SCEN[k].n,k));
function hazards(){const sc=$('#scenario').value,h=(st.hazards[sc]||[]).map(a=>({x:a[0],y:a[1],r:a[2]}));
 if(SCEN[sc].plume)h.forEach(z=>{for(let i=1;i<=4;i++)h.push({x:z.x+i*3,y:z.y+i*2,r:z.r*0.8,plume:1})});// wind to SE
 return h}
function blocked(x,y,hz,m){return hz.some(z=>Math.hypot(x-z.x,y-z.y)<z.r+m)}
function astar(a,b,hz,m){const k=(x,y)=>x+','+y,open=[[0,a[0],a[1]]],g={[k(...a)]:0},from={};
 while(open.length){open.sort((p,q)=>p[0]-q[0]);const[,x,y]=open.shift();if(x==b[0]&&y==b[1]){const p=[[x,y]];let c=k(x,y);while(from[c]){p.unshift(from[c]);c=k(...from[c])}return p}
 for(const[dx,dy]of[[1,0],[-1,0],[0,1],[0,-1],[1,1],[-1,-1],[1,-1],[-1,1]]){const nx=x+dx,ny=y+dy;if(nx<0||ny<0||nx>=W||ny>=H||blocked(nx,ny,hz,m))continue;
 const ng=g[k(x,y)]+Math.hypot(dx,dy);if(ng<(g[k(nx,ny)]??1e9)){g[k(nx,ny)]=ng;from[k(nx,ny)]=[x,y];open.push([ng+Math.hypot(b[0]-nx,b[1]-ny),nx,ny])}}}return null}
function route(){const sc=$('#scenario').value,hz=hazards(),m=SCEN[sc].m,{start,dest}=st.group;let tier=$('#tier').value,note='';
 if(SCEN[sc].noEngine&&tier=='engine'){tier='bike';note=' (EMP: engine assumed dead, using bike)'}
 const fam=famPos(),via=ui.choice=='override'?null:(ui.famFirst&&fam?fam:st.auth.via),leg=(mm)=>{if(!via)return astar(start,dest,hz,mm);if(blocked(via[0],via[1],hz,mm))return null;const a=astar(start,via,hz,mm),b=a&&astar(via,dest,hz,mm);return b&&a.concat(b.slice(1))};
 let p=leg(m),status='VETTED';if(!p){p=leg(0);status=p?'CAUTION':'BLOCKED'}
 const km=p?p.reduce((s,c,i)=>i?s+Math.hypot(c[0]-p[i-1][0],c[1]-p[i-1][1])*0.5:0,0):0;
 return{p,status,km,eta:km/SPEED[tier]*60,tier,note,via}}
function clusters(){const c={};st.items.forEach(i=>{const k=i.x+','+i.y;(c[k]=c[k]||{x:i.x,y:i.y,items:[]}).items.push(i)});return Object.values(c)}
const el=(t,a)=>{const e=document.createElementNS('http://www.w3.org/2000/svg',t);for(const k in a)e.setAttribute(k,a[k]);svg.appendChild(e);return e};
function draw(){svg.innerHTML='';const r=route();window.lastRoute=r;
 if(layers.hazards)hazards().forEach(z=>el('circle',{cx:z.x*S,cy:z.y*S,r:z.r*S,fill:z.plume?'#f806':'#f008',stroke:'#f44'}));
 if(layers.route&&r.p)el('polyline',{points:r.p.map(c=>c[0]*S+','+c[1]*S).join(' '),fill:'none',stroke:r.status=='VETTED'?'#4c4':'#fc0','stroke-width':r.via?8:4,'stroke-dasharray':ui.authLost&&r.via?'10 4':''});
 if(r.via&&layers.route)el('text',{x:r.via[0]*S+8,y:r.via[1]*S-6,fill:'#fff','font-size':11}).textContent=authLabel();
 el('text',{x:st.group.dest[0]*S-10,y:st.group.dest[1]*S+20,fill:'#fff','font-size':12}).textContent='SAFE';
 if(layers.clusters)clusters().forEach(c=>{const t=c.items[0].type;el('circle',{cx:c.x*S,cy:c.y*S,r:6+c.items.length*3,fill:COL[t],opacity:.85,class:'cluster'});
  el('text',{x:c.x*S+12,y:c.y*S,fill:'#fff','font-size':10}).textContent=c.items.map(i=>i.name).join(', ')});
 if(layers.family){const pos=o=>{const i=st.items.find(i=>i.owner==o);return i&&[i.x*S,i.y*S]};st.family.forEach(([a,b])=>{const p=pos(a),q=pos(b);if(p&&q)el('line',{x1:p[0],y1:p[1],x2:q[0],y2:q[1],stroke:'#f6c','stroke-dasharray':'4 4'})})}
 const g=ui.ground?`<br><b class="VETTED">GO, ground-confirmed</b> by ${ui.ground.who} ${ago(ui.ground.t)}`:'';
 const solo=ui.solo?`<br><b class="CAUTION">Going my own way</b>: higher risk (no group resources, no shared route updates). Your choice is never blocked. <button id="rejoin">Rejoin</button>`:'';
 $('#status').innerHTML=`${ui.solo?'Solo':'Group: '+st.group.members.join(', ')} · ${r.tier}${r.note}<br>${ui.choice=='override'?'OVERRIDE (your own route)':'Suggested'}: <b class="${r.status}">${r.status}</b> · ${r.km.toFixed(1)} km · ETA ${Math.round(r.eta)} min${r.via?' · main path: '+authLabel():''}${g}${solo}
 <br><button id="confirm">Confirm</button> <button id="override">${ui.choice=='override'?'Use suggested':'Override'}</button> <button id="leave">Leave group, go my own way</button>`;
 $('#confirm').onclick=()=>{ui.ground={who:'me (A0)',t:Date.now()};draw()};
 $('#override').onclick=()=>{ui.choice=ui.choice=='override'?'suggested':'override';ui.ground=null;draw()};
 $('#leave').onclick=()=>{ui.solo=1;draw()};if($('#rejoin'))$('#rejoin').onclick=()=>{ui.solo=0;draw()}}
function famPos(){const f=st.family.find(l=>l.includes('me'));const o=f&&f.find(x=>x!='me'),i=o&&st.items.find(i=>i.owner==o);return i&&[i.x,i.y]}
function authLabel(){const a=st.auth;if(ui.famFirst&&famPos()){const o=st.family.find(l=>l.includes('me')).find(x=>x!='me');return `A1 family: meet ${o} first (overrides group)`}return ui.authLost?`last authority ${a.tier} ${a.src} ${ago(ui.lostAt)}`:`${a.tier} ${a.src} (${ago(a.t)})`}
const panels={
 inv:()=>`<table>${st.items.map(i=>`<tr><td>${i.type}</td><td>${i.name}</td><td>${i.qty}</td><td>${i.owner}</td></tr>`).join('')}</table>
 <form id="add"><select name="type"><option>supply</option><option>equipment</option><option>vehicle</option><option>skill</option></select><input name="name" placeholder="Item" required><input name="qty" type="number" value="1" style="width:4em"><button>Add here</button></form>`,
 grp:()=>`Circumstance group (moves as one unit): ${st.group.members.join(', ')}<br>Pooled: ${st.items.filter(i=>st.group.members.includes(i.owner)).map(i=>i.name).join(', ')}<br><i>Join via Bluetooth/hotspot: needs native helper (next step)</i>`,
 ppl:()=>`<b>Where are my people</b> (secondary): ${st.family.map(f=>f.join(' ↔ ')).join(', ')}. Toggle the Family layer to show the lines.<br><label><input type="checkbox" id="fam" ${ui.famFirst?'checked':''}> Family first (A1): my route meets my family before the safe zone, overriding the group's route for family members only</label>`,
 rep:()=>`<b>Reports</b><table>${st.reports.map(r=>`<tr><td>${r.kind}</td><td>${r.src}</td><td>${r.tier}</td><td>${ago(r.t)}</td></tr>`).join('')}</table>`,
 drl:()=>`<label><input type="checkbox" id="lose" ${ui.authLost?'checked':''}> Simulate authority lost</label> <button id="d8">Run D8 authority loss</button> <button id="d2">Run D2 route vetting</button> <button id="reset">Reset data</button><pre id="dlog"></pre>`};
function show(p){$('#panel').innerHTML=panels[p]();
 if(p=='inv')$('#add').onsubmit=e=>{e.preventDefault();const f=new FormData(e.target);st.items.push({id:Date.now(),type:f.get('type'),name:f.get('name'),qty:+f.get('qty'),x:st.group.start[0],y:st.group.start[1],owner:'me'});save();draw();show('inv')};
 if(p=='ppl')$('#fam').onchange=e=>{ui.famFirst=e.target.checked;layers.family=ui.famFirst||layers.family;draw()};
 if(p=='drl'){$('#lose').onchange=e=>{ui.authLost=e.target.checked;ui.lostAt=Date.now();draw()};$('#d8').onclick=()=>$('#dlog').textContent=drillD8();$('#d2').onclick=()=>$('#dlog').textContent=drillD2();$('#reset').onclick=()=>{st=JSON.parse(JSON.stringify(seed));save();draw()}}}
function drillD2(){const out=[];for(const k in SCEN){$('#scenario').value=k;const r=route(),hz=hazards();const clear=r.p&&r.p.every(c=>!blocked(c[0],c[1],hz,0));out.push(`${k}: ${r.status} ${clear?'PASS':'FAIL'} clears hazards`)}draw();return out.join('\n')}
function drillD8(){$('#scenario').value='riots';ui.authLost=0;const a=route();ui.authLost=1;ui.lostAt=Date.now()-2*60000;const b=route();draw();
 const keep=JSON.stringify(a.p)==JSON.stringify(b.p),lbl=$('#status').textContent.includes('last authority'),ov=(ui.choice='override',route().via===null);ui.choice='suggested';ui.authLost=0;ui.famFirst=1;const fr=route(),fp=famPos(),famOk=fr.p&&fr.p.some(c=>c[0]==fp[0]&&c[1]==fp[1]);ui.famFirst=0;draw();
 return `D8 authority loss: path kept ${keep?'PASS':'FAIL'} | label "last authority Nm ago" ${lbl?'PASS':'FAIL'} | override still allowed ${ov?'PASS':'FAIL'} | A1 family-first route meets family ${famOk?'PASS':'FAIL'}`}
window.drillD2=drillD2;
document.querySelectorAll('nav button').forEach(b=>b.onclick=()=>show(b.dataset.p));
document.querySelectorAll('#layers input').forEach(i=>i.onchange=()=>{layers[i.dataset.l]=i.checked;draw()});
['scenario','tier'].forEach(id=>$('#'+id).onchange=draw);
$('#drill').onchange=e=>$('#banner').hidden=!e.target.checked;
$('#go').onclick=()=>{layers.route=1;draw();alert(($('#drill').checked?'DRILL: ':'')+'Follow the '+window.lastRoute.status+' route with your group.')};
if('serviceWorker'in navigator&&location.protocol!='file:')navigator.serviceWorker.register('sw.js');
draw();
if(location.hash=='#selftest')document.body.setAttribute('data-selftest',drillD2().replace(/\n/g,' | ')+' || '+drillD8());
