import json,os,re,sys
neu=sys.argv[1]
d=json.load(open(neu+'/constants/enchants.json'));mx={}
for f in os.listdir(neu+'/items'):
    r=re.match(r'([A-Z0-9_]+);(\d+)\.json$',f)
    if r and json.load(open(neu+'/items/'+f)).get('itemid')=='minecraft:enchanted_book':
        k=r[1].lower(); mx[k]=max(mx.get(k,0),int(r[2]))
mx.update(looting=5,ultimate_duplex=5,champion=10,expertise=10,toxophilite=10,hecatomb=10,compact=10,cultivating=10,absorb=10)
# tiers only reachable with a special upgrade item (from SkyHelper-Networth)
up=dict(scavenger=6,pesterminator=6,luck_of_the_sea=7,piscary=7,frail=7,spiked_hook=7,charm=6,smite=7,ender_slayer=7,
  bane_of_arthropods=7,venomous=7,thorns=4,scuba=6,forest_pledge=6,karma=6,stealth=6,butcher=7,critical=7)
for k in list(mx):
    if k.startswith('turbo_'): up[k]=7
for k,v in up.items(): mx[k]=max(mx.get(k,0),v)
ren={'aiming':'dragon_tracer','turbo_coco':'turbo_cocoa','turbo_cactus':'turbo_cacti'}
n=lambda e:ren.get(e.lower(),e.lower())
cats={}
for c,v in d['enchants'].items():
    cats.setdefault(c.replace(' ','_'),set()).update(map(n,v))
cats['CARNIVAL_MASK']=cats.pop('CARNIVAL_MASK',set())
# also take each book's own "Applied To" list, which covers enchants the constants file misses
slots={'Sword':['SWORD'],'Longsword':['LONGSWORD'],'Gauntlet':['GAUNTLET'],'Bow':['BOW'],'Fishing Weapon':['FISHING_WEAPON'],
 'Fishing Rod':['FISHING_ROD'],'Axe':['AXE'],'Hoe':['FARMING_TOOL'],'Farming Tool':['FARMING_TOOL'],'Drill':['DRILL'],'Pickaxe':['PICKAXE'],
 'Shovel':['SHOVEL'],'Shears':['SHEARS'],'Vacuum':['VACUUM'],'Armor':['HELMET','CHESTPLATE','LEGGINGS','BOOTS','CARNIVAL_MASK'],
 'Helmet':['HELMET','CARNIVAL_MASK'],'Chestplate':['CHESTPLATE'],'Leggings':['LEGGINGS'],'Boots':['BOOTS'],'Necklace':['NECKLACE'],
 'Cloak':['CLOAK'],'Belt':['BELT'],'Gloves':['GLOVES'],'Bracelet':['BRACELET']}
for f in os.listdir(neu+'/items'):
    r=re.match(r'([A-Z0-9_]+);(\d+)\.json$',f)
    if not r or r[1]=='LOOTING_NEW': continue
    j=json.load(open(neu+'/items/'+f))
    if j.get('itemid')!='minecraft:enchanted_book': continue
    on=False
    for line in j['lore']:
        t=re.sub('\u00a7.','',line).strip()
        if t.startswith('Applied To'): on=True; continue
        if on:
            if not t.startswith('-'): on=False; continue
            for c in slots.get(t[1:].strip(),[]): cats.setdefault(c,set()).add(n(r[1]))
cats.setdefault('SWORD',set()).add('ultimate_jerry')
cats.setdefault('CHESTPLATE',set()).add('great_spook')
for c in ['HELMET','LEGGINGS','BOOTS']: cats.setdefault(c,set()).add('great_spook')
pools=[sorted({n(e) for e in p}) for p in d['enchant_pools'] if not any(e.startswith('ultimate_') for e in p)]
table={n(k):v for k,v in d['max_xp_table_levels'].items()}
mx={n(k):v for k,v in mx.items()}
json.dump({'categories':{c:sorted(v) for c,v in cats.items()},'max':mx,'pools':pools,'table':table,'upgrade_items':sorted(up)},
  open('src/main/resources/assets/maxcheck/enchants.json','w'))
