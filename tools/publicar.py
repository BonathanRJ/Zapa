# Monta update/ para o app baixar. Uso: publicar.py APK  (suba assets/web.txt a cada mudança; versionCode só quando mudar java/ ou res/)
import hashlib,json,os,re,shutil,sys
os.chdir(os.path.dirname(__file__)+'/..');os.makedirs('update',exist_ok=True)
h=lambda f:hashlib.sha256(open(f,'rb').read()).hexdigest()
F=['index.html','catalog.json','f.woff2','fx.woff2']
for f in F: shutil.copy('assets/'+f,'update/'+f)
shutil.copy(sys.argv[1],'update/Zapa.apk')
code=int(re.search(r'versionCode="(\d+)"',open('AndroidManifest.xml').read())[1])
json.dump({'web':int(open('assets/web.txt').read()),'minApp':3,'files':{f:h('assets/'+f) for f in F},'apk':{'code':code,'sha':h('update/Zapa.apk')}},open('update/version.json','w'),indent=1)
print(open('update/version.json').read())
