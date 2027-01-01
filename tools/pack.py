import sys,zipfile,glob
b,d,o=sys.argv[1:4]
with zipfile.ZipFile(b) as i,zipfile.ZipFile(o,'w',zipfile.ZIP_DEFLATED) as z:
    def add(n,data,t):
        e=zipfile.ZipInfo(n,(2026,1,1,0,0,0));e.compress_type=t
        if t==zipfile.ZIP_STORED:
            pad=-(z.fp.tell()+30+len(n.encode()))%4
            e.extra=b'\0'*pad
        z.writestr(e,data)
    for x in i.infolist(): add(x.filename,i.read(x),x.compress_type)
    for f in sorted(glob.glob(d+'/*.dex')): add(f.split('/')[-1],open(f,'rb').read(),zipfile.ZIP_DEFLATED)
