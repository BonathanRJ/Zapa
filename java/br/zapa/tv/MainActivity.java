package br.zapa.tv;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.webkit.*;
import java.io.InputStream;
import org.json.JSONArray;

/** Tela principal: a interface fica em assets/index.html. */
public class MainActivity extends Activity {
  private static final String HOST = "appassets.androidplatform.net";
  private WebView web;
  private Updater up;
  private int running;
  private long checked;
  private volatile boolean busy;
  private Updater.Result found;

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    up = new Updater(this);
    running = up.pick();
    web = new WebView(this);
    web.setBackgroundColor(0xff07262c);
    web.setVerticalScrollBarEnabled(false);
    web.setOverScrollMode(WebView.OVER_SCROLL_NEVER);
    WebSettings s = web.getSettings();
    s.setJavaScriptEnabled(true);
    s.setDomStorageEnabled(true);
    s.setAllowFileAccess(false);
    s.setTextZoom(100);
    s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW); // alguns logos ainda usam http
    web.addJavascriptInterface(new Bridge(), "Zapa");
    web.setWebViewClient(new WebViewClient() {
      @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
        if (!HOST.equals(r.getUrl().getHost())) return null;
        String p = r.getUrl().getLastPathSegment();
        try {
          InputStream in = up.open(running, p);
          String t = p.endsWith(".html") ? "text/html" : p.endsWith(".json") ? "application/json" : "font/woff2";
          return new WebResourceResponse(t, p.endsWith(".woff2") ? null : "utf-8", in);
        } catch (Exception e) {
          return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", null, null);
        }
      }
      // a interface nunca sai da própria página
      @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return true; }
    });
    setContentView(web);
    web.loadUrl("https://" + HOST + "/index.html");
  }

  @Override protected void onResume() {
    super.onResume();
    if (System.currentTimeMillis() - checked > 1800000) check(false);
    if (web == null || PlayerActivity.seen.isEmpty()) return;
    String js = "window.zapaSync&&zapaSync(" + new JSONArray(PlayerActivity.seen) + ","
        + new JSONArray(PlayerActivity.bad) + "," + new JSONArray(PlayerActivity.ok) + ")";
    PlayerActivity.seen.clear(); PlayerActivity.bad.clear(); PlayerActivity.ok.clear();
    web.evaluateJavascript(js, null);
  }

  @Override public void onBackPressed() {
    web.evaluateJavascript("!!(window.zapaBack&&zapaBack())", r -> { if (!"true".equals(r)) finish(); });
  }

  @Override protected void onDestroy() { web.destroy(); super.onDestroy(); }

  private void js(String s) { runOnUiThread(() -> { if (!isDestroyed()) web.evaluateJavascript(s, null); }); }

  private void check(boolean loud) {
    if (busy) return;
    busy = true;
    checked = System.currentTimeMillis();
    new Thread(() -> {
      try {
        Updater.Result r = up.check(running);
        found = r;
        if (r.apk > 0 || r.web > 0) js("window.zapaNew&&zapaNew(" + (r.apk > 0) + ")");
        else if (loud) js("zapaMsg('O Zapa já está na versão mais nova')");
      } catch (Exception e) {
        if (loud) js("zapaMsg('Não deu para procurar atualização agora')");
      } finally { busy = false; }
    }).start();
  }

  private void apply() {
    Updater.Result r = found;
    if (r == null) return;
    if (r.apk == 0) { running = up.pick(); web.clearHistory(); web.loadUrl("https://" + HOST + "/index.html"); return; }
    if (!getPackageManager().canRequestPackageInstalls()) { // só na primeira vez
      android.widget.Toast.makeText(this, "Autorize o Zapa, volte e toque de novo", android.widget.Toast.LENGTH_LONG).show();
      startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, android.net.Uri.parse("package:" + getPackageName())));
      return;
    }
    js("zapaMsg('Baixando a nova versão')");
    new Thread(() -> { try { up.install(r.apkInfo); } catch (Exception e) { js("zapaMsg('Não deu para baixar a atualização')"); } }).start();
  }

  /** Globo ao vivo: app oficial se instalado, senão o site. */
  private void openGloboplay() {
    Intent i = getPackageManager().getLaunchIntentForPackage("com.globo.globotv");
    if (i == null) i = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://globoplay.globo.com/"));
    try { startActivity(i); }
    catch (android.content.ActivityNotFoundException e) { android.widget.Toast.makeText(this, "Instale o Globoplay para ver a Globo", android.widget.Toast.LENGTH_LONG).show(); }
  }

  class Bridge {
    @JavascriptInterface public void ready() { up.ready(); }
    @JavascriptInterface public int version() { return running; }
    @JavascriptInterface public void check() { runOnUiThread(() -> MainActivity.this.check(true)); }
    @JavascriptInterface public void apply() { runOnUiThread(MainActivity.this::apply); }
    @JavascriptInterface public void globoplay() { runOnUiThread(MainActivity.this::openGloboplay); }
    @JavascriptInterface public void play(String list, int index) {
      runOnUiThread(() -> {
        PlayerActivity.list = list;
        PlayerActivity.start = index;
        startActivity(new Intent(MainActivity.this, PlayerActivity.class));
      });
    }
  }
}
