package vn.viettv;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Base64;
import android.view.View;
import android.webkit.*;
import java.io.ByteArrayOutputStream;
import java.util.*;
import org.json.*;

public class MainActivity extends Activity {
  static final String HOME = "file:///android_asset/index.html";
  WebView web;

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    web = new WebView(this);
    WebSettings s = web.getSettings();
    s.setJavaScriptEnabled(true);
    s.setDomStorageEnabled(true);
    s.setMediaPlaybackRequiresUserGesture(false);
    s.setAllowFileAccess(true);
    s.setAllowUniversalAccessFromFileURLs(true); // VNTV loads playlists from other sites
    s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
    web.setWebChromeClient(new WebChromeClient());
    web.setWebViewClient(new WebViewClient() {
      // only bundled pages may open here, so websites never get the Android bridge
      @Override public boolean shouldOverrideUrlLoading(WebView v, String url) {
        return !url.startsWith("file:///android_asset/");
      }
    });
    web.addJavascriptInterface(new Bridge(), "Android");
    setContentView(web);
    web.loadUrl(HOME);
  }

  @Override public void onWindowFocusChanged(boolean f) {
    super.onWindowFocusChanged(f);
    if (f) web.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION);
  }

  void js(String code) { web.evaluateJavascript(code, null); }

  @Override protected void onResume() { super.onResume(); js("window.refreshApps&&refreshApps()"); }
  @Override protected void onPause() { js("var v=document.querySelector('video');v&&v.pause()"); super.onPause(); }

  @Override protected void onNewIntent(Intent i) { // Home button
    super.onNewIntent(i);
    web.loadUrl(HOME);
  }

  @Override public void onBackPressed() {
    // let the page close its own panel first; otherwise leave VNTV for the home screen
    web.evaluateJavascript("!document.dispatchEvent(new KeyboardEvent('keydown',{key:'Escape',bubbles:true,cancelable:true}))",
        used -> { if (!"true".equals(used) && !HOME.equals(web.getUrl())) web.loadUrl(HOME); });
  }

  void open(Intent i) {
    try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) { }
  }

  class Bridge {
    @JavascriptInterface public String getApps() {
      PackageManager pm = getPackageManager();
      Map<String, JSONObject> found = new HashMap<>();
      for (String cat : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
        for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat), 0)) {
          String p = r.activityInfo.packageName;
          if (p.equals(getPackageName()) || found.containsKey(p)) continue;
          try {
            found.put(p, new JSONObject().put("id", p).put("name", r.loadLabel(pm).toString()).put("icon", png(r.loadIcon(pm))));
          } catch (JSONException ignored) { }
        }
      }
      return new JSONArray(found.values()).toString();
    }

    String png(Drawable d) {
      Bitmap bm = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
      d.setBounds(0, 0, 96, 96);
      d.draw(new Canvas(bm));
      ByteArrayOutputStream o = new ByteArrayOutputStream();
      bm.compress(Bitmap.CompressFormat.PNG, 100, o);
      return "data:image/png;base64," + Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP);
    }

    @JavascriptInterface public String getBackgrounds() {
      JSONArray a = new JSONArray();
      try {
        for (String f : getAssets().list("bg_images"))
          if (f.toLowerCase().matches(".*\\.(jpg|jpeg|png|webp)")) a.put(f);
      } catch (Exception ignored) { }
      return a.toString();
    }

    @JavascriptInterface public void launchApp(String p) {
      runOnUiThread(() -> {
        PackageManager pm = getPackageManager();
        Intent i = pm.getLeanbackLaunchIntentForPackage(p);
        if (i == null) i = pm.getLaunchIntentForPackage(p);
        if (i != null) open(i);
      });
    }

    @JavascriptInterface public void openSettings(String action) {
      runOnUiThread(() -> open(new Intent("home".equals(action) ? Settings.ACTION_HOME_SETTINGS : Settings.ACTION_SETTINGS)));
    }

    @JavascriptInterface public void playExternal(String url, String name) {
      runOnUiThread(() -> open(new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(url), "video/*").putExtra("title", name)));
    }
  }
}
