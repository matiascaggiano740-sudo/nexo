import re,json,unicodedata,collections
def norm(s):
    s=unicodedata.normalize('NFKD',s).encode('ascii','ignore').decode().lower()
    return re.sub(r'[^a-z0-9]','',s)
def parse_all(path):
    s=open(path).read(); m=collections.defaultdict(list)
    for pkg,d in re.findall(r'<item[^>]*component="ComponentInfo\{([^/]+)/[^}]+}"[^>]*drawable="([^"]+)"',s):
        if d not in m[pkg]: m[pkg].append(d)
    return m
L=parse_all('lawnicons-develop/app/assets/appfilter.xml'); A=parse_all('arcticons-appfilter.xml')
arc=json.load(open('node_modules/@iconify-json/arcticons/icons.json'))
arcnames=set(arc['icons'])|set(arc.get('aliases',{}))
si=json.load(open('node_modules/@iconify-json/simple-icons/icons.json'))['icons']
logos=json.load(open('node_modules/@iconify-json/logos/icons.json'))['icons']
siList=json.load(open('node_modules/simple-icons/data/simple-icons.json'))
siHex={}
for it in siList:
    if it.get('hex'):
        siHex[norm(it['title'])]=it['hex']
        if it.get('slug'): siHex[it['slug']]=it['hex']; siHex[norm(it['slug'])]=it['hex']
siByNorm={norm(n):n for n in si}
for it in siList:
    n=norm(it['title']); slug=it.get('slug')
    if n and n not in siByNorm and slug in si: siByNorm[n]=slug
logosByNorm={}
for name in sorted(logos, key=lambda n:(0 if n.endswith('-icon') else 1, len(n))):
    n=norm(name)
    if n not in logosByNorm: logosByNorm[n]=name
OVER={
 'com.whatsapp':('whatsapp','whatsapp','whatsapp-icon'),'com.whatsapp.w4b':('whatsapp-business','whatsapp','whatsapp-icon'),
 'com.instagram.android':('instagram','instagram','instagram-icon'),'com.zhiliaoapp.musically':('tiktok','tiktok','tiktok-icon'),
 'com.google.android.youtube':('youtube','youtube','youtube-icon'),'com.android.chrome':('google-chrome','googlechrome','chrome'),
 'com.google.android.chrome':('google-chrome','googlechrome','chrome'),'com.google.android.gm':('googlemail','gmail','google-gmail-2020'),
 'com.google.android.apps.maps':('google-maps','googlemaps','google-maps'),'com.google.android.apps.photos':('google-photos','googlephotos','google-photos-2020'),
 'com.spotify.music':('spotify','spotify','spotify-icon'),'org.telegram.messenger':('telegram','telegram','telegram'),
 'com.facebook.katana':('facebook','facebook','facebook'),'com.facebook.orca':('facebook-messenger','messenger','messenger'),
 'com.twitter.android':('x-twitter','x',None),'com.x.android':('x-twitter','x',None),'com.netflix.mediaclient':('netflix','netflix','netflix-icon'),
 'com.android.vending':('google-play-store','googleplay','google-play-icon'),'com.google.android.finsky':('google-play-store','googleplay','google-play-icon'),
 'com.google.android.apps.docs':('google-drive','googledrive','google-drive-2020'),'com.google.android.apps.youtube.music':('youtube-music','youtubemusic',None),
 'com.mercadolibre':('mercado-libre',None,None),'com.mercadopago.wallet':('mercado-pago','mercadopago',None),
 'com.google.android.googlequicksearchbox':('google','google','google'),'com.google.android.apps.tachyon':('google-meet','googlemeet','google-meet-2020'),
 'com.google.android.dialer':('google-phone',None,None),'com.android.phone':('google-phone',None,None),
 'com.google.android.apps.messaging':('google-messages','googlemessages',None),'com.google.android.GoogleCamera':('google-camera',None,None),
 'com.android.camera2':('google-camera',None,None),'com.google.android.calendar':('google-calendar','googlecalendar','google-calendar-2020'),
 'com.android.calendar':('google-calendar','googlecalendar','google-calendar-2020'),'com.android.settings':('settings',None,None),
 'com.android.deskclock':('clock',None,None),'com.miui.gallery':('gallery',None,None),'com.miui.calculator':('calculator',None,None),
 'com.google.android.apps.docs.editors.docs':('google-docs','googledocs','google-docs-2020'),
 'com.google.android.apps.docs.editors.sheets':('google-sheets','googlesheets','google-sheets-2020'),
 'com.google.android.apps.docs.editors.slides':('google-slides','googleslides','google-slides-2020'),
 'com.google.android.keep':('google-keep','googlekeep','google-keep'),'com.google.android.apps.podcasts':('google-podcasts','googlepodcasts','google-podcasts'),
 'com.google.android.apps.magazines':('google-news','googlenews','google-news'),'com.google.android.apps.authenticator2':('google-authenticator','googleauthenticator','google-authenticator'),
 'com.google.android.apps.translate':('google-translate','googletranslate','google-translate'),'com.google.android.apps.nbu.files':('files-by-google','googlefiles','google-files'),
 'com.android.contacts':('contacts','googlecontacts',None),'com.google.android.contacts':('google-contacts','googlecontacts',None),
 'com.android.deskclock':('clock',None,None),'com.google.android.deskclock':('clock',None,None),
 'com.android.calculator2':('calculator','calculator',None),'com.google.android.calculator':('calculator','calculator',None),
 'com.android.gallery3d':('gallery',None,None),'com.google.android.apps.photosgo':('google-photos','googlephotos','google-photos-2020'),
 'com.rappi.android':('rappi',None,None),'com.pedidosya':('pedidosya',None,None),'com.cabify.rider':('cabify',None,None),
 'com.ubercab':('uber','uber',None),'com.didiglobal.passenger':('didi',None,None),'com.brubank':('brubank',None,None),
 'com.disney.disneyplus':('disney','disneyplus',None),'com.amazon.avod.thirdpartyclient':('prime-video','primevideo','prime-video'),
 'com.crunchyroll.crunchyroid':('crunchyroll','crunchyroll',None),'tv.twitch.android.app':('twitch','twitch','twitch'),
 'com.discord':('discord','discord','discord-icon'),'com.linkedin.android':('linkedin','linkedin','linkedin-icon'),
 'com.waze':('waze','waze',None),'com.airbnb.android':('airbnb','airbnb','airbnb-icon'),'com.booking':('booking',None,None),
 'com.instagram.barcelona':('threads','threads',None),'com.google.android.apps.bard':('google-gemini','googlegemini','google-gemini-icon'),
 'com.google.android.apps.youtube.kids':('youtube-kids','youtubekids','youtube-kids'),
 'com.google.android.play.games':('google-play-games','googleplaygames',None),'com.google.android.videos':('google-tv','googletv',None),
 'com.netflix.ninja':('netflix','netflix','netflix-icon'),'com.dropbox.android':('dropbox','dropbox','dropbox'),
 'com.microsoft.office.outlook':('outlook','microsoftoutlook','microsoft-outlook'),
 'com.microsoft.teams':('microsoft-teams','microsoftteams','microsoft-teams'),'com.skype.raider':('skype','skype','skype'),
 'com.google.android.apps.walletnfcrel':('google-wallet','googlewallet','google-wallet'),
 'com.paypal.android.p2pmobile':('paypal','paypal','paypal'),
 'com.mercadopago.wallet':('mercado-pago','mercadopago','mercadopago'),
 'com.banco.nacion.bna':('banco-de-la-nacion',None,None),'com.galicia.app':('banco-galicia',None,None),
 'com.santander.app':('santander',None,None),'com.bbva.nxt_arg':('bbva',None,None),'ar.com.uala.android':('uala',None,None),
 'com.lemon.cash':('lemon-cash',None,None),'com.farmacity':('farmacity',None,None),
 'com.zhiliaoapp.musically.go':('tiktok','tiktok','tiktok-icon'),'com.instagram.lite':('instagram-lite','instagram','instagram-icon'),
 'com.facebook.lite':('facebook-lite','facebook','facebook'),'com.facebook.mlite':('facebook-messenger-lite','messenger','messenger'),
 'com.whatsapp.w4b':('whatsapp-business','whatsapp','whatsapp-icon'),
}
def name_tokens(pkg):
    parts=re.split(r'[._]',pkg.lower())
    skip={'com','org','net','android','google','apps','app','mobile','launcher','client','messenger','music','lite','android','ar'}
    return [p for p in parts if p and p not in skip and len(p)>2]
def score(name, pkg):
    n=norm(name); best=0
    for tok in name_tokens(pkg):
        if tok in n or n in tok: best+=2
    return best + min(len(n),12)*0.01
def pick_arc(pkg):
    cands=[c for c in A.get(pkg,[]) if c in arcnames] + [c.replace('_','-') for c in A.get(pkg,[]) if c.replace('_','-') in arcnames]
    if not cands: return None
    return max(dict.fromkeys(cands), key=lambda c: score(c,pkg))
def pick_lawn(pkg):
    for c in L.get(pkg,[]):
        return c
    return None
def pick_si_from(name):
    n=norm(name)
    return siByNorm.get(n) or siByNorm.get(n.replace('google','')) or siByNorm.get(n+'icon')
def pick_logo_from(name):
    n=norm(name)
    return logosByNorm.get(n) or logosByNorm.get(n+'icon') or logosByNorm.get(n.replace('google',''))
packages=sorted(set(A)|set(L))
out={}
for p in packages:
    e={}
    if p in OVER:
        a,s,l=OVER[p]
        if a and a in arcnames: e['a']=a
        if s and s in si: e['s']=s
        if l and l in logos: e['l']=l
    else:
        a=pick_arc(p)
        if a: e['a']=a
        lawn=pick_lawn(p)
        for src in [lawn,a]:
            if not src: continue
            if 's' not in e:
                s=pick_si_from(src)
                if s and s in si: e['s']=s
            if 'l' not in e:
                lg=pick_logo_from(src)
                if lg and lg in logos: e['l']=lg
    if 's' in e:
        c=siHex.get(norm(e['s'])) or siHex.get(e['s'])
        if c: e['c']=c
    if e: out[p]=e
cnt=lambda k: sum(1 for v in out.values() if k in v)
print('packages',len(packages),'mapped',len(out),'arc',cnt('a'),'si',cnt('s'),'logo',cnt('l'))
print('unique arc',len({v['a'] for v in out.values() if 'a' in v}),'si',len({v['s'] for v in out.values() if 's' in v}),'logo',len({v['l'] for v in out.values() if 'l' in v}))
tests={'WhatsApp':'com.whatsapp','Instagram':'com.instagram.android','TikTok':'com.zhiliaoapp.musically','YouTube':'com.google.android.youtube','Chrome':'com.android.chrome','Gmail':'com.google.android.gm','Maps':'com.google.android.apps.maps','Photos':'com.google.android.apps.photos','Spotify':'com.spotify.music','Telegram':'org.telegram.messenger','Facebook':'com.facebook.katana','Messenger':'com.facebook.orca','X':'com.twitter.android','Netflix':'com.netflix.mediaclient','Play':'com.android.vending','Drive':'com.google.android.apps.docs','YT Music':'com.google.android.apps.youtube.music','MercadoLibre':'com.mercadolibre','Google':'com.google.android.googlequicksearchbox','Meet':'com.google.android.apps.tachyon','Phone':'com.google.android.dialer','Messages':'com.google.android.apps.messaging','Camera':'com.google.android.GoogleCamera','Calendar':'com.google.android.calendar','Settings':'com.android.settings','Clock':'com.android.deskclock','Gallery':'com.miui.gallery','Calculator':'com.miui.calculator','MercadoPago':'com.mercadopago.wallet','Rappi':'com.rappi.android','PedidosYa':'com.pedidosya','Cabify':'com.cabify.rider','Uber':'com.ubercab','Didi':'com.didiglobal.passenger','Brubank':'com.brubank','Disney':'com.disney.disneyplus','Prime':'com.amazon.avod.thirdpartyclient','Crunchyroll':'com.crunchyroll.crunchyroid','Twitch':'tv.twitch.android.app','Discord':'com.discord','LinkedIn':'com.linkedin.android','Waze':'com.waze','Airbnb':'com.airbnb.android'}
for k,p in tests.items(): print(f'{k:14}', out.get(p))
json.dump(out, open('packmap.json','w'), separators=(',',':'))
