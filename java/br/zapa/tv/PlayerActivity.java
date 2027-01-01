package br.zapa.tv;

import android.app.Activity;
import android.app.PictureInPictureParams;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.util.Rational;
import android.view.*;
import android.widget.*;
import androidx.media3.common.*;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import java.util.*;
import org.json.*;

/** Player em tela cheia: troca de fonte sozinho quando uma cai e passa de canal. */
public class PlayerActivity extends Activity {
  static String list;
  static int start;
  static final ArrayList<String> seen = new ArrayList<>();
  static final Set<String> bad = new LinkedHashSet<>(), ok = new LinkedHashSet<>();
  private static final int INK = 0xfff3f4ea, HOT = 0xffff6547;
  private static final long TIMEOUT = 14000;

  private final Handler h = new Handler(Looper.getMainLooper());
  private JSONArray chans = new JSONArray();
  private int cur, src;
  private boolean zoom;
  private float ratio = 16f / 9;
  private ExoPlayer player;
  private FrameLayout root, controls;
  private SurfaceView surface;
  private TextView title, subtitle, source;
  private ImageButton playBtn;
  private ProgressBar spin;
  private LinearLayout error;
  private final Runnable hide = () -> show(false);
  private final Runnable late = this::nextSource;

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    build();
    if (!read()) finish();
  }

  @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); if (read() && player != null) tune(cur); }

  private boolean read() {
    try { chans = new JSONArray(list); cur = start; return chans.length() > 0; }
    catch (Exception e) { return false; }
  }

  @Override protected void onStart() { super.onStart(); immersive(); if (chans.length() > 0) tune(cur); }

  @Override protected void onStop() {
    super.onStop();
    h.removeCallbacksAndMessages(null);
    release();
    if (Build.VERSION.SDK_INT >= 26 && wasPip) finish(); // fechou a janelinha
  }

  private void release() { if (player != null) { player.release(); player = null; } }
  private JSONObject chan() { return chans.optJSONObject(cur); }

  private void tune(int i) {
    cur = (i + chans.length()) % chans.length();
    src = 0;
    String id = chan().optString("id");
    seen.remove(id); seen.add(id);
    title.setText(chan().optString("n"));
    subtitle.setText(chan().optString("s"));
    open();
    show(true);
  }

  private void open() {
    release();
    h.removeCallbacks(late);
    error.setVisibility(View.GONE);
    spin.setVisibility(View.VISIBLE);
    JSONArray all = chan().optJSONArray("u"), s = all.optJSONArray(src);
    String url = s.optString(0), ua = s.optString(3), ref = s.optString(4), q = s.optString(1);
    source.setVisibility(all.length() > 1 ? View.VISIBLE : View.GONE);
    source.setText("Fonte " + (src + 1) + " de " + all.length() + (q.isEmpty() ? "" : " · " + q));

    DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
        .setAllowCrossProtocolRedirects(true).setConnectTimeoutMs(9000).setReadTimeoutMs(9000)
        .setUserAgent(ua.isEmpty() ? "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/130 Mobile Safari/537.36" : ua);
    if (!ref.isEmpty()) http.setDefaultRequestProperties(Collections.singletonMap("Referer", ref));
    player = new ExoPlayer.Builder(this)
        .setMediaSourceFactory(new DefaultMediaSourceFactory(new DefaultDataSource.Factory(this, http)))
        .setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
        .setHandleAudioBecomingNoisy(true).build();
    player.setVideoSurfaceView(surface);
    player.addListener(new Player.Listener() {
      @Override public void onPlaybackStateChanged(int st) {
        spin.setVisibility(st == Player.STATE_BUFFERING ? View.VISIBLE : View.GONE);
        if (st == Player.STATE_READY) { h.removeCallbacks(late); String id = chan().optString("id"); ok.add(id); bad.remove(id); }
        if (st == Player.STATE_ENDED) h.post(late);
      }
      @Override public void onIsPlayingChanged(boolean p) { playBtn.setImageResource(p ? R.drawable.pause : R.drawable.play); }
      @Override public void onVideoSizeChanged(VideoSize v) {
        if (v.height > 0) { ratio = v.width * v.pixelWidthHeightRatio / v.height; fit(); }
      }
      @Override public void onPlayerError(PlaybackException e) {
        if (e.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW && player != null) { player.seekToDefaultPosition(); player.prepare(); }
        else h.post(late);
      }
    });
    Uri uri = Uri.parse(url);
    MediaItem.Builder m = new MediaItem.Builder().setUri(uri);
    String p = String.valueOf(uri.getPath()).toLowerCase(Locale.ROOT);
    if (p.endsWith(".mpd")) m.setMimeType(MimeTypes.APPLICATION_MPD);
    else if (!p.matches(".*\\.(ts|mp4|mkv|flv|aac|mp3|webm)$")) m.setMimeType(MimeTypes.APPLICATION_M3U8);
    player.setMediaItem(m.build());
    player.setPlayWhenReady(true);
    player.prepare();
    h.postDelayed(late, TIMEOUT);
  }

  /** Tenta o próximo endereço do mesmo canal; sem mais nenhum, avisa. */
  private void nextSource() {
    h.removeCallbacks(late);
    if (player == null) return;
    if (src + 1 < chan().optJSONArray("u").length()) { src++; open(); return; }
    release();
    String id = chan().optString("id");
    bad.add(id); ok.remove(id);
    spin.setVisibility(View.GONE);
    show(false);
    if (!isInPictureInPictureMode()) error.setVisibility(View.VISIBLE);
  }

  // ---- tela ----
  private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

  private TextView text(float sp, int color, boolean bold) {
    TextView t = new TextView(this);
    t.setTextSize(sp); t.setTextColor(color);
    if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    t.setSingleLine(); t.setEllipsize(android.text.TextUtils.TruncateAt.END);
    return t;
  }

  private ImageButton icon(int res, String label, int size, Runnable r) {
    ImageButton i = new ImageButton(this);
    i.setImageResource(res); i.setContentDescription(label);
    android.util.TypedValue v = new android.util.TypedValue();
    getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, v, true);
    i.setBackgroundResource(v.resourceId);
    i.setLayoutParams(new LinearLayout.LayoutParams(dp(size), dp(size)));
    i.setOnClickListener(x -> { r.run(); if (controls.getVisibility() == View.VISIBLE) show(true); });
    return i;
  }

  private TextView pill(String s, int bg, int fg, Runnable r) {
    TextView t = text(15, fg, true);
    t.setText(s); t.setGravity(Gravity.CENTER); t.setPadding(dp(18), 0, dp(18), 0); t.setMinHeight(dp(46));
    GradientDrawable d = new GradientDrawable(); d.setColor(bg); d.setCornerRadius(dp(10)); t.setBackground(d);
    if (r != null) t.setOnClickListener(x -> r.run());
    return t;
  }

  private static FrameLayout.LayoutParams at(int w, int hh, int g) { return new FrameLayout.LayoutParams(w, hh, g); }

  private void build() {
    final int W = ViewGroup.LayoutParams.WRAP_CONTENT, M = ViewGroup.LayoutParams.MATCH_PARENT;
    root = new FrameLayout(this);
    root.setBackgroundColor(0xff000000);
    surface = new SurfaceView(this);
    root.addView(surface, at(M, M, Gravity.CENTER));
    root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> { if (r - l != or - ol || b - t != ob - ot) v.post(this::fit); });
    root.setOnClickListener(v -> show(controls.getVisibility() != View.VISIBLE));

    controls = new FrameLayout(this);
    controls.setBackgroundColor(0x80000000);
    controls.setPadding(dp(28), dp(12), dp(28), dp(12));

    LinearLayout top = new LinearLayout(this);
    top.setGravity(Gravity.CENTER_VERTICAL);
    top.addView(icon(R.drawable.back, "Voltar", 48, this::finish));
    LinearLayout names = new LinearLayout(this);
    names.setOrientation(LinearLayout.VERTICAL); names.setPadding(dp(10), 0, dp(10), 0);
    title = text(21, INK, true); subtitle = text(14, 0xffc5d2cd, false);
    names.addView(title); names.addView(subtitle);
    top.addView(names, new LinearLayout.LayoutParams(0, W, 1));
    top.addView(icon(R.drawable.zoom, "Preencher a tela", 48, () -> { zoom = !zoom; fit(); }));
    top.addView(icon(R.drawable.pip, "Janela flutuante", 48, this::pip));
    controls.addView(top, at(M, W, Gravity.TOP));

    LinearLayout mid = new LinearLayout(this);
    mid.setGravity(Gravity.CENTER);
    playBtn = icon(R.drawable.pause, "Tocar ou pausar", 84, this::toggle);
    mid.addView(icon(R.drawable.prev, "Canal anterior", 72, () -> tune(cur - 1)));
    Space s1 = new Space(this), s2 = new Space(this);
    mid.addView(s1, dp(36), 1); mid.addView(playBtn); mid.addView(s2, dp(36), 1);
    mid.addView(icon(R.drawable.next, "Próximo canal", 72, () -> tune(cur + 1)));
    controls.addView(mid, at(W, W, Gravity.CENTER));

    LinearLayout low = new LinearLayout(this);
    low.setGravity(Gravity.CENTER_VERTICAL);
    TextView live = text(14, 0xff07262c, true);
    live.setText("Ao vivo"); live.setPadding(dp(10), dp(4), dp(10), dp(4));
    GradientDrawable d = new GradientDrawable(); d.setColor(HOT); d.setCornerRadius(dp(6)); live.setBackground(d);
    low.addView(live);
    low.addView(new Space(this), new LinearLayout.LayoutParams(0, 1, 1));
    source = pill("", 0x33ffffff, INK, () -> { src = (src + 1) % chan().optJSONArray("u").length(); open(); show(true); });
    low.addView(source);
    controls.addView(low, at(M, W, Gravity.BOTTOM));

    spin = new ProgressBar(this);
    spin.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(HOT));
    root.addView(controls, at(M, M, Gravity.CENTER));
    root.addView(spin, at(dp(104), dp(104), Gravity.CENTER));

    error = new LinearLayout(this);
    error.setOrientation(LinearLayout.VERTICAL); error.setGravity(Gravity.CENTER);
    error.setBackgroundColor(0xff07262c); error.setClickable(true); error.setVisibility(View.GONE);
    TextView e1 = text(23, INK, true); e1.setText("Este canal está fora do ar agora");
    TextView e2 = text(15, 0xff9dbab9, false); e2.setText("Ele pode voltar mais tarde ou não abrir na sua região.");
    e2.setPadding(0, dp(6), 0, dp(22));
    error.addView(e1, W, W); error.addView(e2, W, W);
    LinearLayout row = new LinearLayout(this);
    row.addView(pill("Próximo canal", HOT, 0xff07262c, () -> tune(cur + 1)));
    row.addView(new Space(this), dp(10), 1);
    row.addView(pill("Tentar de novo", 0xff15484f, INK, () -> tune(cur)));
    row.addView(new Space(this), dp(10), 1);
    row.addView(pill("Voltar", 0xff15484f, INK, this::finish));
    error.addView(row, W, W);
    root.addView(error, at(M, M, Gravity.CENTER));
    setContentView(root);
  }

  private void toggle() {
    if (player == null) return;
    if (player.isPlaying()) player.pause();
    else { player.seekToDefaultPosition(); player.play(); } // volta para o ao vivo
  }

  private void show(boolean on) {
    h.removeCallbacks(hide);
    boolean v = on && !isInPictureInPictureMode();
    controls.setVisibility(v ? View.VISIBLE : View.GONE);
    if (v) h.postDelayed(hide, 4000); else immersive();
  }

  private void fit() {
    int w = root.getWidth(), hh = root.getHeight();
    if (w == 0 || hh == 0) return;
    boolean wide = (float) w / hh > ratio;
    if (zoom) wide = !wide;
    FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) surface.getLayoutParams();
    p.width = wide ? Math.round(hh * ratio) : w;
    p.height = wide ? hh : Math.round(w / ratio);
    surface.setLayoutParams(p);
  }

  @SuppressWarnings("deprecation") private void immersive() {
    getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
  }

  private boolean wasPip;
  private void pip() {
    try { show(false); enterPictureInPictureMode(new PictureInPictureParams.Builder().setAspectRatio(new Rational(16, 9)).build()); }
    catch (RuntimeException e) { Toast.makeText(this, "Este celular não permite a janela flutuante", Toast.LENGTH_SHORT).show(); }
  }
  @Override protected void onUserLeaveHint() { super.onUserLeaveHint(); if (player != null && player.isPlaying()) pip(); }
  @Override public void onPictureInPictureModeChanged(boolean on, Configuration c) {
    super.onPictureInPictureModeChanged(on, c);
    wasPip = on || wasPip;
    if (on) { show(false); error.setVisibility(View.GONE); }
    else h.postDelayed(() -> wasPip = false, 800);
  }
}
