"""Coverage audit: python3 tools/audit.py <NotEnoughUpdates-REPO> <SkyHelper-Networth>"""
import json,os,re,sys
neu,sh=sys.argv[1:]
code=open('src/main/java/dev/maxcheck/Checklist.java').read()
ench=json.load(open('src/main/resources/assets/maxcheck/enchants.json'))
listed={e for v in ench['categories'].values() for e in v}
ren={'aiming':'dragon_tracer','turbo_coco':'turbo_cocoa','turbo_cactus':'turbo_cacti'}
books={re.sub(r';\d+\.json$','',f).lower() for f in os.listdir(neu+'/items') if re.match(r'[A-Z0-9_]+;\d+\.json$',f)
       and json.load(open(neu+'/items/'+f)).get('itemid')=='minecraft:enchanted_book'}
print('Enchant books:',len(books),'| not in any item category:',sorted(ren.get(b,b) for b in books if ren.get(b,b) not in listed))
print('Listed enchants with no known max:',sorted(listed-set(ench['max'])))
done,missing=[],[]
for f in sorted(os.listdir(sh+'/calculators/handlers')):
    src=open(sh+'/calculators/handlers/'+f).read()
    keys=set(re.findall(r'extraAttributes\.(\w+)',src))
    if f=='DrillParts.js': keys={'drill_part_engine'}
    if f=='RodParts.js': keys={'sinker'}
    if f=='Prestige.js': keys={'prestige'}
    (done if any('"%s"'%k in code for k in keys) else missing).append(f[:-3])
print('SkyHelper handlers covered:',len(done),'of',len(done)+len(missing))
print('Not covered:',missing)
OUT={'DroneMods':'pet','PetCandy':'pet','PetItem':'pet','SoulboundPetSkin':'pet','Enrichment':'accessory','PulseRingThunder':'accessory',
 'NewYearCakeBag':'bag contents','PocketSackInASack':'sack','Pickonimbus':'durability, not an upgrade'}
print('Deliberately out of scope:',{k:OUT[k] for k in missing if k in OUT})
print('UNEXPLAINED GAPS:',[k for k in missing if k not in OUT])
