package com.still.drawing.rebuild;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.content.ContentValues;
import android.provider.MediaStore;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import java.io.OutputStream;

public final class MainActivity extends Activity {
  private ValueCallback<Uri[]> picker;
  private WebView view;
  @Override public void onCreate(Bundle state) {
    super.onCreate(state);
    view = new WebView(this);
    view.getSettings().setJavaScriptEnabled(true);
    view.getSettings().setAllowFileAccess(false);
    view.getSettings().setAllowContentAccess(true);
    view.addJavascriptInterface(new SaveArtwork(), "StillAndroid");
    view.setWebViewClient(new WebViewClient() {
      @Override public boolean shouldOverrideUrlLoading(WebView v, android.webkit.WebResourceRequest request) { return true; }
      @Override public android.webkit.WebResourceResponse shouldInterceptRequest(WebView v, android.webkit.WebResourceRequest request) {
        Uri uri = request.getUrl();
        if ("https".equals(uri.getScheme()) && "appassets.androidplatform.net".equals(uri.getHost()) && "/assets/index.html".equals(uri.getPath())) {
          try { return new android.webkit.WebResourceResponse("text/html", "utf-8", getAssets().open("index.html")); } catch (java.io.IOException e) { return null; }
        }
        return new android.webkit.WebResourceResponse("text/plain", "utf-8", 403, "Blocked", java.util.Collections.emptyMap(), new java.io.ByteArrayInputStream(new byte[0]));
      }
    });
    view.setWebChromeClient(new WebChromeClient() {
      @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> callback, FileChooserParams params) {
        if (picker != null) picker.onReceiveValue(null);
        picker = callback;
        try { startActivityForResult(params.createIntent(), 41); return true; }
        catch (Exception e) { picker = null; return false; }
      }
    });
    setContentView(view);
    view.loadUrl("https://appassets.androidplatform.net/assets/index.html");
  }
  @Override protected void onActivityResult(int request, int result, Intent data) {
    super.onActivityResult(request, result, data);
    if (request == 41 && picker != null) { picker.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result, data)); picker = null; }
  }
  private final class SaveArtwork {
    @JavascriptInterface public void save(String data) {
      if (!data.startsWith("data:image/png;base64,") || data.length() > 30000000) return;
      Uri uri = null;
      try {
        byte[] bytes = Base64.decode(data.substring(data.indexOf(',') + 1), Base64.DEFAULT);
        ContentValues values = new ContentValues();
        values.put(MediaStore.Images.Media.DISPLAY_NAME, "Still-" + System.currentTimeMillis() + ".png");
        values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
        values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Still");
        values.put(MediaStore.Images.Media.IS_PENDING, 1);
        uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
        if (uri == null) throw new java.io.IOException("Cannot create image");
        try (OutputStream out = getContentResolver().openOutputStream(uri)) { if (out == null) throw new java.io.IOException("Cannot open image"); out.write(bytes); }
        ContentValues done = new ContentValues(); done.put(MediaStore.Images.Media.IS_PENDING, 0); getContentResolver().update(uri, done, null, null);
        runOnUiThread(new Runnable() { public void run() { Toast.makeText(MainActivity.this, "Saved to Pictures/Still", Toast.LENGTH_LONG).show(); } });
      } catch (Exception e) { if (uri != null) getContentResolver().delete(uri, null, null); runOnUiThread(new Runnable() { public void run() { Toast.makeText(MainActivity.this, "Could not save image", Toast.LENGTH_LONG).show(); } }); }
    }
  }
}
