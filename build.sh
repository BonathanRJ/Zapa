#!/bin/bash
# Compila sem Android Studio. D = pasta com app/, tools/ e fw/ (ver deps/build.gradle)
set -e
cd "$(dirname "$0")"; P=$PWD; D=${D:?defina D}; O=${O:-$P/out}; rm -rf $O; mkdir -p $O/{aar,res,gen,cls,dex}
FW=$(ls $D/fw/*.jar); [ -x $D/aapt2 ] || { unzip -oq $D/tools/aapt2*.jar aapt2 -d $D; chmod +x $D/aapt2; }
CP=; PK=; RES=()
for a in $D/app/*.aar; do n=$(basename $a .aar); mkdir $O/aar/$n; unzip -oq $a -d $O/aar/$n; [ -f $O/aar/$n/classes.jar ] && CP=$CP:$O/aar/$n/classes.jar
  if ls $O/aar/$n/res/* >/dev/null 2>&1; then $D/aapt2 compile --dir $O/aar/$n/res -o $O/res/$n.zip; RES+=($O/res/$n.zip); fi
  PK=$PK:$(grep -oP 'package="\K[^"]+' $O/aar/$n/AndroidManifest.xml | head -1); done
for j in $D/app/*.jar; do CP=$CP:$j; done
$D/aapt2 compile --dir res -o $O/res/00app.zip
$D/aapt2 link -o $O/base.apk -I $FW --manifest AndroidManifest.xml --auto-add-overlay --java $O/gen --extra-packages ${PK#:} -A assets --no-compress-regex '(woff2|arsc)$' $(printf -- '-R %s ' "${RES[@]}" $O/res/00app.zip)
javac -nowarn -source 11 -target 11 -cp $FW$CP -d $O/cls $(find java $O/gen -name '*.java') 2>&1 | grep -vE 'JAVA|warning|Note' || true
[ -f $O/cls/br/zapa/tv/PlayerActivity.class ]
java -cp $D/tools/r8*.jar com.android.tools.r8.D8 --release --min-api 26 --lib $FW --output $O/dex $(find $O/cls -name '*.class') $(echo $CP | tr ':' ' ')
python3 tools/pack.py $O/base.apk $O/dex $O/raw.apk
mkdir -p $O/sgn; javac -cp $(ls $D/tools/apksig*.jar) -d $O/sgn tools/Sign.java
java -cp $O/sgn:$(ls $D/tools/apksig*.jar) Sign $O/raw.apk ${KEY:-$P/zapa.p12} $O/Zapa.apk; ls -la $O/Zapa.apk
