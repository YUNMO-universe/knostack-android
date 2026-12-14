package com.knostack.app;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.View;
import android.view.Window;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.OutputStream;

public class MainActivity extends Activity {
    private static final int REQ_PICK = 101;
    private static final int REQ_EXPORT = 102;
    private static final int REQ_NOTIF_PERM = 103;
    private static final String ASSET_HOST = "appassets.knostack.local";

    private WebView web;
    private boolean pageReady = false;
    private String pendingShare = null;

    private String pickReqId = null;
    private String pickMode = "doc";
    private String exportReqId = null;
    private String exportContent = null;
    private String permReqId = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        Window w = getWindow();
        w.getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        w.setStatusBarColor(Color.parseColor("#F5F1E8"));
        w.setNavigationBarColor(Color.parseColor("#FFFCF5"));

        web = findViewById(R.id.web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setTextZoom(100);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setDefaultTextEncodingName("utf-8");
        web.setBackgroundColor(Color.parseColor("#F5F1E8"));
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                if (u != null && ASSET_HOST.equals(u.getHost())) {
                    String path = u.getPath();
                    if (path == null || path.isEmpty() || "/".equals(path)) path = "/index.html";
                    try {
                        InputStream is = getAssets().open("www" + path);
                        String mime = "application/javascript";
                        if (path.endsWith(".html")) mime = "text/html";
                        else if (path.endsWith(".css")) mime = "text/css";
                        else if (path.endsWith(".svg")) mime = "image/svg+xml";
                        else if (path.endsWith(".json")) mime = "application/json";
                        return new WebResourceResponse(mime, "utf-8", is);
                    } catch (Exception e) {
                        return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found",
                                null, new ByteArrayInputStream(new byte[0]));
                    }
                }
                return super.shouldInterceptRequest(view, request);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                String scheme = u.getScheme();
                if ("http".equals(scheme) || "https".equals(scheme)) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, u));
                    } catch (Exception ignored) {}
                    return true;
                }
                return false;
            }
        });
        web.addJavascriptInterface(new KnoBridge(this), "KnoNative");

        handleIntent(getIntent());
        web.loadUrl("https://" + ASSET_HOST + "/index.html");
    }

    /* ---------------- 与 JS 通信 ---------------- */

    public void deliver(final String type, final JSONObject payload) {
        final String js = "window.__native && window.__native(" + JSONObject.quote(type) + "," + payload.toString() + ");";
        runOnUiThread(new Runnable() {
            @Override public void run() {
                if (web != null) web.evaluateJavascript(js, null);
            }
        });
    }

    public void onReady() {
        pageReady = true;
        if (pendingShare != null) {
            sendShare(pendingShare);
            pendingShare = null;
        }
    }

    private void sendShare(String text) {
        try {
            JSONObject o = new JSONObject();
            o.put("text", text);
            deliver("shareIn", o);
        } catch (Exception ignored) {}
    }

    private void handleIntent(Intent intent) {
        if (intent == null) return;
        if (Intent.ACTION_SEND.equals(intent.getAction())) {
            String text = intent.getStringExtra(Intent.EXTRA_TEXT);
            if (text != null && !text.trim().isEmpty()) {
                if (pageReady) sendShare(text);
                else pendingShare = text;
            }
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    /* ---------------- 状态栏与触感 ---------------- */

    public void applyStatusBar(final String mode) {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                Window w = getWindow();
                View decor = w.getDecorView();
                int flags = decor.getSystemUiVisibility();
                if ("light".equals(mode)) {
                    w.setStatusBarColor(Color.parseColor("#1B4D3F"));
                    flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                } else {
                    w.setStatusBarColor(Color.parseColor("#F5F1E8"));
                    flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                }
                decor.setSystemUiVisibility(flags);
            }
        });
    }

    public void vibrate(final int ms) {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                try {
                    Vibrator v = (Vibrator) getSystemService(VIBRATOR_SERVICE);
                    if (v == null || !v.hasVibrator()) return;
                    if (Build.VERSION.SDK_INT >= 26) {
                        v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
                    } else {
                        v.vibrate(ms);
                    }
                } catch (Exception ignored) {}
            }
        });
    }

    /* ---------------- 文件选择与导出 ---------------- */

    public void pickFile(final String reqId, final String mode) {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                pickReqId = reqId;
                pickMode = mode == null ? "doc" : mode;
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                try {
                    startActivityForResult(i, REQ_PICK);
                } catch (Exception e) {
                    pickReqId = null;
                    deliverSimple("file", reqId, false, "无法打开系统文件选择器：" + e.getMessage());
                }
            }
        });
    }

    public void exportFile(final String reqId, final String filename, final String mime, final String content) {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                exportReqId = reqId;
                exportContent = content;
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType(mime == null || mime.isEmpty() ? "application/octet-stream" : mime);
                i.putExtra(Intent.EXTRA_TITLE, filename);
                try {
                    startActivityForResult(i, REQ_EXPORT);
                } catch (Exception e) {
                    exportReqId = null;
                    exportContent = null;
                    deliverSimple("export", reqId, false, "无法打开系统文件选择器：" + e.getMessage());
                }
            }
        });
    }

    private void deliverSimple(String type, String reqId, boolean ok, String msg) {
        try {
            JSONObject o = new JSONObject();
            o.put("reqId", reqId);
            o.put("ok", ok);
            if (!ok) {
                if ("cancel".equals(msg)) o.put("cancel", true);
                else o.put("error", msg == null ? "未知错误" : msg);
            }
            deliver(type, o);
        } catch (Exception ignored) {}
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_NOTIF_PERM) {
            String reqId = permReqId;
            permReqId = null;
            if (reqId != null) deliverNotification(reqId, notificationsEnabled());
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == REQ_PICK) {
            final String reqId = pickReqId;
            final String mode = pickMode;
            pickReqId = null;
            if (reqId == null) return;
            if (resultCode != RESULT_OK || data == null || data.getData() == null) {
                deliverSimple("file", reqId, false, "cancel");
                return;
            }
            final Uri uri = data.getData();
            new Thread(new Runnable() {
                @Override public void run() {
                    JSONObject res = DocReader.read(MainActivity.this, uri, mode);
                    try {
                        res.put("reqId", reqId);
                    } catch (Exception ignored) {}
                    deliver("file", res);
                }
            }).start();
            return;
        }

        if (requestCode == REQ_EXPORT) {
            final String reqId = exportReqId;
            final String content = exportContent;
            exportReqId = null;
            exportContent = null;
            if (reqId == null) return;
            if (resultCode != RESULT_OK || data == null || data.getData() == null) {
                deliverSimple("export", reqId, false, "cancel");
                return;
            }
            final Uri uri = data.getData();
            new Thread(new Runnable() {
                @Override public void run() {
                    try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                        if (os == null) throw new Exception("无法写入文件");
                        os.write((content == null ? "" : content).getBytes("UTF-8"));
                        os.flush();
                        JSONObject o = new JSONObject();
                        o.put("reqId", reqId);
                        o.put("ok", true);
                        deliver("export", o);
                    } catch (Exception e) {
                        deliverSimple("export", reqId, false,
                                e.getMessage() == null ? "写入失败" : e.getMessage());
                    }
                }
            }).start();
        }

        if (requestCode == REQ_NOTIF_PERM) {
            final String reqId = permReqId;
            permReqId = null;
            if (reqId == null) return;
            deliverNotification(reqId, notificationsEnabled());
        }
    }

    /* ---------------- 通知权限 ---------------- */

    public boolean notificationsEnabled() {
        try {
            if (Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            return nm == null || nm.areNotificationsEnabled();
        } catch (Exception e) {
            return false;
        }
    }

    private void deliverNotification(String reqId, boolean granted) {
        try {
            JSONObject o = new JSONObject();
            o.put("reqId", reqId);
            o.put("ok", true);
            o.put("granted", granted);
            deliver("notification", o);
        } catch (Exception ignored) {}
    }

    public void requestNotification(final String reqId) {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                if (notificationsEnabled()) {
                    deliverNotification(reqId, true);
                    return;
                }
                if (Build.VERSION.SDK_INT >= 33
                        && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    permReqId = reqId;
                    try {
                        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF_PERM);
                    } catch (Exception e) {
                        permReqId = null;
                        deliverNotification(reqId, false);
                    }
                    return;
                }
                // 低版本系统里通知被用户在系统设置中关闭
                deliverNotification(reqId, false);
            }
        });
    }

    /* ---------------- 返回键 ---------------- */

    @Override
    public void onBackPressed() {
        if (web == null) {
            super.onBackPressed();
            return;
        }
        web.evaluateJavascript("(window.__handleBack && window.__handleBack()) ? 1 : 0",
                new ValueCallback<String>() {
                    @Override public void onReceiveValue(String value) {
                        if (!"1".equals(value)) {
                            MainActivity.super.onBackPressed();
                        }
                    }
                });
    }
}
