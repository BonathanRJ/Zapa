# Zapa (protótipo 0.2)
App Android para canais ao vivo do iptv-org.
- assets/index.html: interface; assets/catalog.json: canais já filtrados
- java/: tela principal e player (Media3/ExoPlayer)
- tools/catalogo.py PASTA SAIDA: recria o catálogo a partir de streams.json, channels.json e logos.json da API do iptv-org
- Compilar (Linux): em deps/, `gradle get_app get_tools get_fw`; depois `D=$PWD/deps/out bash build.sh`
- zapa.p12: assinatura. Guarde: sem ela, uma versão nova não instala por cima desta.

## Publicar atualização
1. Mudou interface ou canais: some 1 em assets/web.txt. Mudou java/, res/ ou o manifesto: some 1 também em versionCode.
2. Compile com build.sh (a assinatura zapa.p12 fica fora do repositório).
3. `python3 tools/publicar.py CAMINHO/Zapa.apk`, commit e push. O app lê update/version.json.
