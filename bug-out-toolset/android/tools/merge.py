import json,collections
A='app/src/main/assets/hotspots.geojson'
d=json.load(open('/workspace/pmt/hotspots.geojson'))
def pt(g):
    if not g: return None
    c=g['coordinates']
    if g['type']=='Point': return c
    flat=[]
    def walk(x):
        if isinstance(x[0],(int,float)): flat.append(x)
        else: [walk(y) for y in x]
    walk(c); return [sum(p[0] for p in flat)/len(flat), sum(p[1] for p in flat)/len(flat)]
F='/workspace/bugout/feeds/dfw/'
add=[];skip=collections.Counter()
for f in json.load(open(F+'power_plants.geojson'))['features']:
    p=f['properties']; add.append(('power',f"{p['Plant_Name']} ({p.get('PrimSource','')}, {p.get('Total_MW','?')} MW)",[p.get('Longitude'),p.get('Latitude')],'U.S. EIA-860 (public domain)'))
for f in json.load(open(F+'water.geojson'))['features']:
    p=f['properties']; add.append(('water',p.get('name') or p['man_made'].replace('_',' '),pt(f['geometry']),'© OpenStreetMap contributors (ODbL)'))
for f in json.load(open(F+'shelters.geojson'))['features']:
    p=f['properties']; c=[p.get('longitude'),p.get('latitude')]
    if c[1] is None: c=pt(f.get('geometry'))
    add.append(('nss_shelter',f"{(p.get('shelter_name') or 'Shelter').strip()} (cap {p.get('evacuation_capacity') or '?'}, {(p.get('shelter_status_code') or '').strip()})",c,'FEMA National Shelter System (public domain)'))
for cat,name,c,src in add:
    if not c or c[0] is None or c[1] is None: skip[cat]+=1; continue
    d['features'].append({'type':'Feature','geometry':{'type':'Point','coordinates':[round(c[0],5),round(c[1],5)]},'properties':{'cat':cat,'name':name,'src':src}})
json.dump(d,open(A,'w'),separators=(',',':'))
print(collections.Counter(f['properties']['cat'] for f in d['features']), len(d['features']), 'skipped', dict(skip))
