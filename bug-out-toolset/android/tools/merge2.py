import json,sqlite3,collections,math
A='app/src/main/assets/hotspots.geojson'
d=json.load(open(A))
water=[f['geometry']['coordinates'] for f in d['features'] if f['properties']['cat']=='water']
def near(lon,lat,pts,m=100):
    k=math.cos(math.radians(lat))*111320
    return any(math.hypot((lon-p[0])*k,(lat-p[1])*111320)<m for p in pts)
c=sqlite3.connect('/workspace/bugout-work/bug-out-toolset/research/dfw/dfw_hotspots.sqlite')
cnt=collections.Counter()
for name,cat,lat,lon in c.execute("select name,category,lat,lon from hotspots where category in ('substation','water_pumping_station','water_wastewater_plant','water_water_tower','water_water_works')"):
    if cat=='substation': nc='substation'
    else:
        if near(lon,lat,water): cnt['dup_'+cat]+=1; continue
        nc='water'
    label=name or cat.replace('water_','').replace('_',' ')
    d['features'].append({'type':'Feature','geometry':{'type':'Point','coordinates':[round(lon,5),round(lat,5)]},
      'properties':{'cat':nc,'name':label,'src':'© OpenStreetMap contributors (ODbL), via Eve DFW DB 0b22259'}})
    water.append([lon,lat]) if nc=='water' else None; cnt[cat]+=1
json.dump(d,open(A,'w'),separators=(',',':'))
print(dict(cnt)); print(collections.Counter(f['properties']['cat'] for f in d['features']), len(d['features']))
