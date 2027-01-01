# Gera assets/catalog.json a partir da API do iptv-org (streams, channels, logos).
import json,re,sys,collections
src,out=sys.argv[1:3]
L=lambda n:json.load(open(f'{src}/{n}.json'))
C={c['id']:c for c in L('channels')}
FAST=re.compile(r'(pluto\.tv|samsung|amagi|wurl|rakuten|plex|tubi|xumo|frequency\.stream|ottera|cdn-apple|stream\.ads)',re.I)
PAGO=re.compile(r"\b(hbo|cinemax|max prime|telecine|sportv|premiere|combate|espn|globo\w*|gnt|gloob\w*|viva|multishow|megapix|band ?sports|dazn|bein|sky|canal ?\+|canal ?plus|movistar|fox sports|eurosport|setanta|supersport|tnt|tbs|showtime|starz|amc|fx|axn|sony|warner|disney|nick\w*|cartoon network|cartoonito|boomerang|discovery|animal planet|nat ?geo|national geographic|history|h2|lifetime|a&e|a\+e|comedy central|mtv|paramount|universal|syfy|usa network|tcm|tooncast|star (channel|life|plus|sports|movies)|ziggo|viaplay|tsn|sportsnet|nfl|nba|mlb|nhl|wwe|ufc|arena sport|sport tv|digi sport|win sports|tyc sports|tudn|astro|colors|zee|hallmark|bravo|hgtv|food network|tlc|e!|fox news|cnn international|paramount|golf channel|willow|ten sports|sport ?\d?\+?\s?(hd|premium))\b",re.I)
IP=re.compile(r'^https?://\d+\.\d+\.\d+\.\d+')
logos=collections.defaultdict(list)
for l in L('logos'):
    if l['in_use'] and l['url'].startswith('http') and l['format']!='AVIF': logos[l['channel']].append(l)
OFICIAL=re.compile(r'ebc\.com\.br|camara\.gov\.br|tvcultura|portalcultura|procergs|cdnsimba|otteravision|dai\.google')
G=collections.defaultdict(list); drop=collections.Counter()
for s in L('streams'):
    c=C.get(s['channel'])
    if not c: drop['sem cadastro']+=1;continue
    if c['is_nsfw'] or 'xxx' in c['categories']: drop['adulto']+=1;continue
    if IP.match(s['url']): drop['servidor sem domínio']+=1;continue
    if PAGO.search(c['name']) and not FAST.search(s['url'].split('/')[2]): drop['canal pago']+=1;continue
    if re.search('globo',s['url'],re.I): drop['globo']+=1;continue
    G[s['channel']].append(s)
q=lambda s:int(re.sub(r'\D','',s['quality'] or '') or 0)
pen=lambda s:len(s['labels'])*2+(not s['url'].startswith('https'))
ch=[]
for id,ss in G.items():
    c=C[id]; ss.sort(key=lambda s:(not OFICIAL.search(s['url']),pen(s),-min(q(s),1080)))
    lg=sorted(logos[id],key=lambda l:(l['feed'] is not None,l['format']=='SVG',-min(l['width'] or 0,512)))
    ch.append([id,c['name'],c['country'],c['categories'],lg[0]['url'] if lg else '',
      [[s['url'],s['quality'] or '',1 if 'Geo-blocked' in s['labels'] else 2 if s['labels'] else 0,s['user_agent'] or '',s['referrer'] or ''] for s in ss[:5]]])
ch.sort(key=lambda c:(c[5][0][2]>0,not c[4],not c[5][0][0].startswith('https'),c[1].lower()))
json.dump(ch,open(out,'w'),ensure_ascii=False,separators=(',',':'))
print(len(ch),'canais;',sum(len(c[5]) for c in ch),'streams; removidos:',dict(drop))
print('BR:',*(f"{c[1]}<{c[5][0][0].split('/')[2]}>" for c in ch if c[2]=='BR' and re.search('CNN|Record|SBT|Band|Cultura|TV Brasil|Futura|Rede TV|Jovem|Times|UOL|Gazeta|Senado|AgroM|Arte|Terra|Ra Tim|Kids|Xsp|VEJA',c[1])),sep='\n ')
