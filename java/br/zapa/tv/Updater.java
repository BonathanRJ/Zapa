package br.zapa.tv;

import android.app.PendingIntent;
import android.content.*;
import android.content.pm.PackageInstaller;
import android.os.Build;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.Iterator;
import org.json.JSONObject;

/**
 * Atualização pela internet. Interface e canais (web) baixam e trocam sozinhos;
 * mudança na parte Android vem como APK, instalado pelo próprio app.
 */
class Updater {
  static String base = "https://raw.githubusercontent.com/BonathanRJ/Zapa/main/update/";
  private final Context c;
  private final SharedPreferences p;
  final int bundled;

  Updater(Context ctx) {
    c = ctx.getApplicationContext();
    p = c.getSharedPreferences("update", Context.MODE_PRIVATE);
    int b = 0;
    try (InputStream in = c.getAssets().open("web.txt")) { b = Integer.parseInt(new String(all(in), StandardCharsets.UTF_8).trim()); }
    catch (Exception ignored) { }
    bundled = b;
  }

  /** Chamar ao abrir: versão que não chegou a carregar duas vezes é descartada. */
  int pick() {
    int w = p.getInt("web", 0);
    if (w <= bundled || !dir(w).isDirectory()) return bundled;
    int tries = p.getInt("tries", 0);
    if (tries >= 2) { p.edit().putInt("bad", w).remove("web").remove("tries").commit(); wipe(dir(w)); return bundled; }
    p.edit().putInt("tries", tries + 1).commit();
    return w;
  }
  void ready() { p.edit().remove("tries").apply(); }

  InputStream open(int web, String name) throws IOException {
    File f = new File(dir(web), name);
    return web > bundled && f.isFile() ? new FileInputStream(f) : c.getAssets().open(name);
  }

  static class Result { int web; int apk; JSONObject apkInfo; }

  /** Roda fora da tela principal. Devolve o que há de novo, já baixado no caso da interface. */
  Result check(int running) throws Exception {
    JSONObject v = new JSONObject(new String(get(base + "version.json?t=" + System.currentTimeMillis() / 60000), StandardCharsets.UTF_8));
    Result r = new Result();
    JSONObject a = v.optJSONObject("apk");
    if (a != null && a.getInt("code") > code()) { r.apk = a.getInt("code"); r.apkInfo = a; }
    int w = v.getInt("web");
    if (w > running && w != p.getInt("bad", 0) && v.optInt("minApp", 1) <= code()) {
      if (w != p.getInt("web", 0) || !dir(w).isDirectory()) download(w, v.getJSONObject("files"));
      r.web = w;
    }
    return r;
  }

  private void download(int w, JSONObject files) throws Exception {
    File tmp = new File(c.getFilesDir(), "web-tmp");
    wipe(tmp); tmp.mkdirs();
    for (Iterator<String> i = files.keys(); i.hasNext(); ) {
      String n = i.next();
      if (!n.matches("[A-Za-z0-9_-]+\\.(html|json|woff2)")) throw new IOException("nome inválido");
      byte[] d = get(base + n + "?v=" + w);
      if (!sha(d).equals(files.getString(n))) throw new IOException("arquivo incompleto: " + n);
      try (FileOutputStream o = new FileOutputStream(new File(tmp, n))) { o.write(d); }
    }
    wipe(dir(w));
    if (!tmp.renameTo(dir(w))) throw new IOException("sem espaço");
    int old = p.getInt("web", 0);
    p.edit().putInt("web", w).remove("tries").commit();
    File[] all = c.getFilesDir().listFiles((d, n) -> n.startsWith("web-"));
    if (all != null) for (File f : all) if (!f.equals(dir(w)) && !f.equals(dir(old))) wipe(f);
  }

  void install(JSONObject a) throws Exception {
    byte[] d = get(base + "Zapa.apk?v=" + a.getInt("code"));
    if (!sha(d).equals(a.getString("sha"))) throw new IOException("arquivo incompleto");
    PackageInstaller pi = c.getPackageManager().getPackageInstaller();
    PackageInstaller.SessionParams sp = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
    sp.setAppPackageName(c.getPackageName());
    if (Build.VERSION.SDK_INT >= 31) sp.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
    int id = pi.createSession(sp);
    try (PackageInstaller.Session s = pi.openSession(id)) {
      try (OutputStream o = s.openWrite("zapa", 0, d.length)) { o.write(d); s.fsync(o); }
      int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
      s.commit(PendingIntent.getBroadcast(c, id, new Intent(c, InstallReceiver.class), fl).getIntentSender());
    }
  }

  long code() throws Exception {
    android.content.pm.PackageInfo i = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
    return Build.VERSION.SDK_INT >= 28 ? i.getLongVersionCode() : i.versionCode;
  }

  private File dir(int w) { return new File(c.getFilesDir(), "web-" + w); }
  private static void wipe(File f) { File[] l = f.listFiles(); if (l != null) for (File x : l) wipe(x); f.delete(); }
  private static byte[] all(InputStream in) throws IOException {
    ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[16384]; int n;
    while ((n = in.read(b)) > 0) o.write(b, 0, n);
    return o.toByteArray();
  }
  private static byte[] get(String u) throws IOException {
    HttpURLConnection h = (HttpURLConnection) new URL(u).openConnection();
    h.setConnectTimeout(10000); h.setReadTimeout(20000); h.setUseCaches(false);
    try { if (h.getResponseCode() != 200) throw new IOException("HTTP " + h.getResponseCode()); return all(h.getInputStream()); }
    finally { h.disconnect(); }
  }
  static String sha(byte[] d) throws Exception {
    StringBuilder s = new StringBuilder();
    for (byte b : MessageDigest.getInstance("SHA-256").digest(d)) s.append(String.format("%02x", b));
    return s.toString();
  }
}
