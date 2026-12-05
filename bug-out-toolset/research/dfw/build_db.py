import json,sqlite3,math,collections
O="ODbL 1.0 (© OpenStreetMap contributors)"
rows=[]
def cat(t):
    a=t.get('amenity');m=t.get('man_made');s=t.get('shop');l=t.get('leisure')
    if a=='fire_station':return 'fire_station'
    if a=='police':return 'police'
    if a=='hospital':return 'hospital'
    if a=='school':return 'school'
    if a=='place_of_worship':return 'place_of_worship'
    if t.get('power')=='plant':return 'power_plant'
    if t.get('power')=='substation':return 'substation'
    if m in('water_works','wastewater_plant','pumping_station','water_tower'):return 'water_'+m
    if t.get('water') in('lake','reservoir'):return 'lake_reservoir'
    if t.get('emergency')=='shelter' or t.get('social_facility')=='shelter':return 'shelter'
    if a=='community_centre' or l=='sports_centre':return 'community_rec_center'
    if s:return 'big_box_store'
    if l=='stadium' or t.get('landuse')=='fairground':return 'stadium_fairground'
for e in json.load(open('raw/osm.json'))['elements']:
    t=e.get('tags',{});c=cat(t)
    if not c:continue
    if c=='community_rec_center' and t.get('amenity')=='social_facility':continue
    lat=e.get('lat') or e.get('center',{}).get('lat');lon=e.get('lon') or e.get('center',{}).get('lon')
    if lat is None:continue
    if c=='big_box_store' and t.get('shop') in('hardware',) and not t.get('brand'):continue
    addr=' '.join(x for x in [t.get('addr:housenumber'),t.get('addr:street'),t.get('addr:city'),t.get('addr:postcode')] if x)
    rows.append([t.get('name',''),c,lat,lon,addr,'OSM',f"{e['type']}/{e['id']}",O])
for f in ('raw/nces.json','raw/nces2.json'):
    for ft in json.load(open(f))['features']:
        a=ft['attributes'];rows.append([a['NAME'],'school',a['LAT'],a['LON'],f"{a['STREET']} {a['CITY']} {a['ZIP']}",'NCES EDGE public schools 2022-23',a['NCESSCH'],'Public domain (US Gov, NCES)'])
for ft in json.load(open('raw/eia.json'))['features']:
    a=ft['attributes'];g=ft['geometry'];rows.append([a['Plant_Name'],'power_plant',g['y'],g['x'],f"{a.get('Street_Add') or ''} {a.get('City') or ''}".strip(),'EIA-860 Power Plants (ArcGIS)',str(a['Plant_Code']),'Public domain (US Gov, EIA)'])
def d(a,b):
    return math.hypot((a[2]-b[2])*111000,(a[3]-b[3])*111000*math.cos(math.radians(a[2])))
R={'school':200,'power_plant':1000}
pri={'OSM':1}
keep=[];bycat=collections.defaultdict(list);dups=collections.Counter()
rows.sort(key=lambda r:pri.get(r[5],0))  # gov first
for r in rows:
    rad=R.get(r[1],100);dup=False
    for k in bycat[r[1]]:
        if abs(k[2]-r[2])<0.02 and d(k,r)<rad and (r[5]!=k[5] or (r[0] and r[0].lower()==k[0].lower())):
            dup=True;break
    if dup:dups[(r[1],r[5])]+=1;continue
    bycat[r[1]].append(r);keep.append(r)
db=sqlite3.connect('dfw_hotspots.sqlite');db.execute('drop table if exists hotspots')
db.execute('create table hotspots(id integer primary key,name text,category text,lat real,lon real,address text,source text,source_id text,license text)')
db.executemany('insert into hotspots(name,category,lat,lon,address,source,source_id,license) values(?,?,?,?,?,?,?,?)',keep);db.commit()
import os;os.makedirs('geojson',exist_ok=True)
F=['name','category','lat','lon','address','source','source_id','license']
for c,rs in bycat.items():
    json.dump({'type':'FeatureCollection','features':[{'type':'Feature','geometry':{'type':'Point','coordinates':[r[3],r[2]]},'properties':dict(zip(F,r))} for r in rs]},open(f'geojson/{c}.geojson','w'))
cnt=collections.Counter((r[1],r[5]) for r in keep)
for k in sorted(cnt):print(k[0],'|',k[1],'|',cnt[k])
print('dups removed',dict(dups));print('total',len(keep))
