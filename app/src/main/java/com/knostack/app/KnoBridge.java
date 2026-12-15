package com.knostack.app;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.StatFs;
import android.webkit.JavascriptInterface;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 提供给 WebView 的原生能力桥接。所有网络与文件操作都在原生层完成并留痕。 */
public class KnoBridge {
    private final MainActivity act;
    private final SharedPreferences prefs;
    private final ExecutorService pool = Executors.newCachedThreadPool();

    public KnoBridge(MainActivity act) {
        this.act = act;
        this.prefs = act.getSharedPreferences(ReminderScheduler.PREFS, Context.MODE_PRIVATE);
    }

    /* ---------------- 基础 ---------------- */

    @JavascriptInterface
    public void onReady() {
        act.onReady();
    }

    @JavascriptInterface
    public void setStatusBar(String mode) {
        act.applyStatusBar(mode);
    }

    @JavascriptInterface
    public void vibrate(int ms) {
        act.vibrate(ms);
    }

    @JavascriptInterface
    public void toast(final String msg) {
        act.runOnUiThread(new Runnable() {
            @Override public void run() {
                android.widget.Toast.makeText(act, msg, android.widget.Toast.LENGTH_SHORT).show();
            }
        });
    }

    @JavascriptInterface
    public String getDeviceInfo() {
        try {
            JSONObject o = new JSONObject();
            o.put("model", (Build.MANUFACTURER + " " + Build.MODEL).trim());
            o.put("android", Build.VERSION.RELEASE);
            o.put("sdk", Build.VERSION.SDK_INT);
            try {
                StatFs sf = new StatFs(act.getFilesDir().getPath());
                double gb = (double) sf.getAvailableBytes() / (1024d * 1024d * 1024d);
                o.put("freeGB", Math.round(gb * 10) / 10.0);
            } catch (Exception ignored) {}
            return o.toString();
        } catch (Exception e) {
            return "{}";
        }
    }

    /* ---------------- 密钥与隐私 ---------------- */

    @JavascriptInterface
    public boolean saveKey(String value) {
        return CryptoStore.save(act, value);
    }

    @JavascriptInterface
    public boolean hasKey() {
        return CryptoStore.has(act);
    }

    @JavascriptInterface
    public void clearKey() {
        CryptoStore.clear(act);
    }

    @JavascriptInterface
    public void setLocalOnly(boolean on) {
        prefs.edit().putBoolean("local_only", on).apply();
    }

    @JavascriptInterface
    public boolean isLocalOnly() {
        return prefs.getBoolean("local_only", false);
    }

    /* ---------------- 通知提醒 ---------------- */

    @JavascriptInterface
    public void scheduleReminder(int hour, int minute, boolean enabled) {
        ReminderScheduler.set(act, enabled, hour, minute);
    }

    @JavascriptInterface
    public boolean notificationsEnabled() {
        return act.notificationsEnabled();
    }

    @JavascriptInterface
    public void requestNotification(String reqId) {
        act.requestNotification(reqId);
    }

    /* ---------------- 文件 ---------------- */

    @JavascriptInterface
    public void pickFile(String reqId, String mode) {
        act.pickFile(reqId, mode);
    }

    @JavascriptInterface
    public void exportFile(String reqId, String filename, String mime, String content) {
        act.exportFile(reqId, filename, mime, content);
    }

    @JavascriptInterface
    public void shareText(final String text) {
        act.runOnUiThread(new Runnable() {
            @Override public void run() {
                try {
                    Intent i = new Intent(Intent.ACTION_SEND);
                    i.setType("text/plain");
                    i.putExtra(Intent.EXTRA_TEXT, text);
                    act.startActivity(Intent.createChooser(i, "分享给知栈"));
                } catch (Exception ignored) {}
            }
        });
    }

    /* ---------------- 云端模型（OpenAI 兼容） ---------------- */

    @JavascriptInterface
    public void testModel(final String reqId, final String baseUrl, final String model) {
        pool.execute(new Runnable() {
            @Override public void run() {
                JSONObject out = new JSONObject();
                long t0 = System.currentTimeMillis();
                try {
                    JSONObject r = callModel(baseUrl, model, "你是连通性测试助手。", "只回复 OK", 8);
                    out.put("reqId", reqId);
                    out.put("ok", true);
                    out.put("reply", r.optString("reply"));
                    out.put("tokens", r.optInt("tokens"));
                    out.put("model", r.optString("model"));
                    out.put("finishReason", r.optString("finishReason"));
                    out.put("ms", System.currentTimeMillis() - t0);
                } catch (Exception e) {
                    putError(out, reqId, e);
                }
                act.deliver("model", out);
            }
        });
    }

    @JavascriptInterface
    public void chat(final String reqId, final String baseUrl, final String model,
                     final String system, final String user) {
        pool.execute(new Runnable() {
            @Override public void run() {
                JSONObject out = new JSONObject();
                try {
                    JSONObject r = callModel(baseUrl, model, system, user, 320);
                    out.put("reqId", reqId);
                    out.put("ok", true);
                    out.put("reply", r.optString("reply"));
                    out.put("tokens", r.optInt("tokens"));
                    out.put("model", r.optString("model"));
                    out.put("finishReason", r.optString("finishReason"));
                } catch (Exception e) {
                    putError(out, reqId, e);
                }
                act.deliver("chat", out);
            }
        });
    }

    @JavascriptInterface
    public void generate(final String reqId, final String baseUrl, final String model,
                         final String system, final String user, final int maxTokens) {
        pool.execute(new Runnable() {
            @Override public void run() {
                JSONObject out = new JSONObject();
                try {
                    int mt = maxTokens <= 0 ? 900 : Math.min(maxTokens, 4000);
                    JSONObject r = callModel(baseUrl, model, system, user, mt);
                    out.put("reqId", reqId);
                    out.put("ok", true);
                    out.put("reply", r.optString("reply"));
                    out.put("tokens", r.optInt("tokens"));
                    out.put("model", r.optString("model"));
                    out.put("finishReason", r.optString("finishReason"));
                } catch (Exception e) {
                    putError(out, reqId, e);
                }
                act.deliver("generate", out);
            }
        });
    }

    private void putError(JSONObject out, String reqId, Exception e) {
        try {
            out.put("reqId", reqId);
            out.put("ok", false);
            String m = e.getMessage();
            if (e instanceof java.net.UnknownHostException
                    || (m != null && m.indexOf("Unable to resolve host") >= 0)) {
                m = "无法连接服务器，请检查网络或接口地址";
            } else if (e instanceof java.net.SocketTimeoutException
                    || (m != null && m.toLowerCase().indexOf("timed out") >= 0)) {
                m = "请求超时，请检查网络后重试";
            } else if (e instanceof javax.net.ssl.SSLException) {
                m = "HTTPS 握手失败，请检查网络环境或接口地址";
            } else if (e instanceof java.net.ConnectException) {
                m = "连接被拒绝，请检查 Base URL 或网络";
            }
            out.put("error", m == null || m.isEmpty() ? "请求失败" : m);
        } catch (Exception ignored) {}
    }

    private JSONObject callModel(String baseUrl, String model, String system, String user, int maxTokens) throws Exception {
        String key = CryptoStore.load(act);
        if (key == null || key.isEmpty()) throw new Exception("尚未保存 API Key");
        String base = baseUrl == null ? "" : baseUrl.trim();
        while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        if (!base.startsWith("http://") && !base.startsWith("https://")) {
            throw new Exception("Base URL 需要以 http:// 或 https:// 开头");
        }
        String endpoint = base.endsWith("/chat/completions") ? base : base + "/chat/completions";
        HttpURLConnection conn = (HttpURLConnection) new URL(endpoint).openConnection();
        conn.setConnectTimeout(20000);
        conn.setReadTimeout(60000);
        conn.setRequestMethod("POST");
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        conn.setRequestProperty("Authorization", "Bearer " + key);
        conn.setRequestProperty("Accept", "application/json");
        conn.setDoOutput(true);

        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("max_tokens", maxTokens);
        body.put("temperature", 0.4);
        body.put("stream", false);
        JSONArray msgs = new JSONArray();
        JSONObject m1 = new JSONObject();
        m1.put("role", "system");
        m1.put("content", system);
        msgs.put(m1);
        JSONObject m2 = new JSONObject();
        m2.put("role", "user");
        m2.put("content", user);
        msgs.put(m2);
        body.put("messages", msgs);

        byte[] payload = body.toString().getBytes("UTF-8");
        try (OutputStream os = conn.getOutputStream()) {
            os.write(payload);
            os.flush();
        }

        int code = conn.getResponseCode();
        InputStream is = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
        StringBuilder sb = new StringBuilder();
        if (is != null) {
            try (BufferedReader br = new BufferedReader(new InputStreamReader(is, "UTF-8"))) {
                char[] buf = new char[4096];
                int n;
                while ((n = br.read(buf)) > 0) {
                    sb.append(buf, 0, n);
                    if (sb.length() > 400000) break;
                }
            }
        }
        String raw = sb.toString();
        conn.disconnect();

        if (code < 200 || code >= 300) {
            String msg = raw;
            try {
                JSONObject ej = new JSONObject(raw);
                if (ej.has("error")) {
                    Object err = ej.get("error");
                    if (err instanceof JSONObject) msg = ((JSONObject) err).optString("message", raw);
                    else msg = String.valueOf(err);
                }
            } catch (Exception ignored) {}
            if (msg.length() > 180) msg = msg.substring(0, 180) + "…";
            String detail = msg.trim();
            if (detail.isEmpty()) {
                if (code == 401) detail = "API Key 无效或已失效";
                else if (code == 402) detail = "账户余额不足";
                else if (code == 403) detail = "没有访问权限";
                else if (code == 404) detail = "接口地址不存在，请检查 Base URL（通常以 /v1 结尾）";
                else if (code == 429) detail = "请求过于频繁或额度受限，请稍后重试";
                else if (code >= 500) detail = "服务商暂时不可用，请稍后重试";
                else detail = "请求失败";
            } else if (code == 401 && detail.toLowerCase().indexOf("authentication") >= 0) {
                detail = "API Key 无效或已失效";
            } else if (code == 402 && detail.indexOf("余额") < 0) {
                detail = "账户余额不足 · " + detail;
            }
            throw new Exception("HTTP " + code + " · " + detail);
        }

        JSONObject jo = new JSONObject(raw);
        JSONArray choices = jo.optJSONArray("choices");
        if (choices == null || choices.length() == 0) throw new Exception("接口返回不符合 OpenAI 兼容格式");
        JSONObject c0 = choices.getJSONObject(0);
        String content = "";
        if (c0.has("message") && c0.optJSONObject("message") != null) {
            JSONObject mo = c0.optJSONObject("message");
            content = mo.optString("content", "");
            if (content == null || content.trim().isEmpty()) {
                // 部分推理模型把正文放在 reasoning_content，仅在 content 为空时兜底
                content = mo.optString("reasoning_content", "");
            }
        } else if (c0.has("text")) {
            content = c0.optString("text", "");
        }
        content = content == null ? "" : content.trim();
        if (content.isEmpty()) throw new Exception("模型返回了空内容");

        JSONObject usage = jo.optJSONObject("usage");
        int tokens = usage != null ? usage.optInt("total_tokens", 0) : 0;
        if (tokens <= 0) {
            tokens = Math.max(1, (payload.length + content.getBytes("UTF-8").length) / 3);
        }
        String usedModel = jo.optString("model", "");
        if (usedModel == null || usedModel.isEmpty()) usedModel = model;

        JSONObject out = new JSONObject();
        out.put("ok", true);
        out.put("reply", content);
        out.put("tokens", tokens);
        out.put("model", usedModel);
        out.put("finishReason", c0.optString("finish_reason", ""));
        return out;
    }

    /* ---------------- 网页正文抓取（本机） ---------------- */

    @JavascriptInterface
    public void fetchUrl(final String reqId, final String rawUrl) {
        pool.execute(new Runnable() {
            @Override public void run() {
                JSONObject out = new JSONObject();
                try {
                    String u = rawUrl == null ? "" : rawUrl.trim();
                    if (!u.startsWith("http://") && !u.startsWith("https://")) {
                        throw new Exception("链接需要以 http:// 或 https:// 开头");
                    }
                    HttpURLConnection conn = (HttpURLConnection) new URL(u).openConnection();
                    conn.setInstanceFollowRedirects(true);
                    conn.setConnectTimeout(15000);
                    conn.setReadTimeout(25000);
                    conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) KnoStack/1.0");
                    conn.setRequestProperty("Accept", "text/html,application/xhtml+xml,text/plain;q=0.8");
                    conn.setRequestProperty("Accept-Encoding", "identity");
                    int code = conn.getResponseCode();
                    if (code < 200 || code >= 400) throw new Exception("HTTP " + code);
                    String ctype = conn.getContentType() == null ? "" : conn.getContentType().toLowerCase();
                    if (!(ctype.contains("html") || ctype.contains("text/plain") || ctype.isEmpty())) {
                        throw new Exception("暂只支持网页或纯文本链接");
                    }
                    InputStream in = conn.getInputStream();
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int n;
                    int total = 0;
                    while ((n = in.read(buf)) > 0) {
                        total += n;
                        if (total > 700000) break;
                        bos.write(buf, 0, n);
                    }
                    in.close();
                    conn.disconnect();
                    String raw = new String(bos.toByteArray(), "UTF-8");
                    String title = "";
                    Matcher tm = Pattern.compile("(?is)<title[^>]*>(.*?)</title>").matcher(raw);
                    if (tm.find()) title = cleanText(tm.group(1));
                    String text = htmlToText(raw);
                    if (text.length() > 20000) text = text.substring(0, 20000);
                    if (text.trim().isEmpty()) throw new Exception("这个页面没有可提取的正文");
                    if (title.isEmpty()) title = text.substring(0, Math.min(24, text.length()));
                    out.put("reqId", reqId);
                    out.put("ok", true);
                    out.put("title", title);
                    out.put("text", text);
                    out.put("chars", text.length());
                } catch (Exception e) {
                    putError(out, reqId, e);
                }
                act.deliver("urlfetch", out);
            }
        });
    }

    /* ---------------- 网络检索（必应公开结果页） ---------------- */

    @JavascriptInterface
    public void webSearch(final String reqId, final String query) {
        pool.execute(new Runnable() {
            @Override public void run() {
                JSONObject out = new JSONObject();
                try {
                    String q = query == null ? "" : query.trim();
                    if (q.isEmpty()) throw new Exception("请输入检索主题");
                    JSONArray results = searchBing(q);
                    if (results.length() == 0) throw new Exception("没有检索到结果，换个关键词试试，或粘贴链接直接抓取");
                    out.put("reqId", reqId);
                    out.put("ok", true);
                    out.put("results", results);
                } catch (Exception e) {
                    putError(out, reqId, e);
                }
                act.deliver("websearch", out);
            }
        });
    }

    private JSONArray searchBing(String q) throws Exception {
        String enc = java.net.URLEncoder.encode(q, "UTF-8");
        String[] bases = {"https://cn.bing.com/search?q=" + enc + "&setlang=zh-CN",
                "https://www.bing.com/search?q=" + enc + "&setlang=zh-CN"};
        Exception last = null;
        for (String base : bases) {
            try {
                String html = fetchSearchHtml(base);
                JSONArray arr = parseBingResults(html);
                if (arr.length() > 0) return arr;
            } catch (Exception e) {
                last = e;
            }
        }
        if (last != null) throw last;
        return new JSONArray();
    }

    private String fetchSearchHtml(String url) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setInstanceFollowRedirects(true);
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(25000);
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0 Safari/537.36");
        conn.setRequestProperty("Accept", "text/html,application/xhtml+xml;q=0.9,*/*;q=0.8");
        conn.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.6");
        conn.setRequestProperty("Accept-Encoding", "identity");
        int code = conn.getResponseCode();
        if (code < 200 || code >= 400) {
            conn.disconnect();
            throw new Exception("检索服务返回 HTTP " + code);
        }
        InputStream in = conn.getInputStream();
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n, total = 0;
        while ((n = in.read(buf)) > 0) {
            total += n;
            if (total > 800000) break;
            bos.write(buf, 0, n);
        }
        in.close();
        conn.disconnect();
        return new String(bos.toByteArray(), "UTF-8");
    }

    private JSONArray parseBingResults(String html) {
        JSONArray arr = new JSONArray();
        if (html == null || html.isEmpty()) return arr;
        String[] blocks = html.split("<li class=\"b_algo\"");
        Pattern pTitle = Pattern.compile("(?is)<a[^>]*href=\"(https?://[^\"]+)\"[^>]*>\\s*<h2[^>]*>(.*?)</h2>");
        Pattern pAlt = Pattern.compile("(?is)<h2[^>]*>\\s*<a[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>");
        Pattern pSnip = Pattern.compile("(?is)<p[^>]*>(.*?)</p>");
        Pattern pTag = Pattern.compile("(?s)<[^>]+>");
        for (int i = 1; i < blocks.length && arr.length() < 8; i++) {
            String b = blocks[i];
            Matcher m = pTitle.matcher(b);
            String url = null, title = null;
            if (m.find()) {
                url = m.group(1);
                title = m.group(2);
            } else {
                Matcher m2 = pAlt.matcher(b);
                if (m2.find()) {
                    url = m2.group(1);
                    title = m2.group(2);
                }
            }
            if (url == null || title == null) continue;
            url = cleanText(url);
            if (!url.startsWith("http://") && !url.startsWith("https://")) continue;
            if (url.contains("bing.com/aclick") || url.contains("go.microsoft.com")) continue;
            title = cleanText(pTag.matcher(title).replaceAll(" "));
            if (title.isEmpty()) title = url;
            String snippet = "";
            Matcher ms = pSnip.matcher(b);
            if (ms.find()) {
                snippet = cleanText(pTag.matcher(ms.group(1)).replaceAll(" "));
            }
            if (snippet.length() > 140) snippet = snippet.substring(0, 140) + "…";
            try {
                JSONObject o = new JSONObject();
                o.put("title", title);
                o.put("url", url);
                o.put("snippet", snippet);
                arr.put(o);
            } catch (Exception ignored) {}
        }
        return arr;
    }

    static String htmlToText(String html) {
        if (html == null) return "";
        String s = html.replaceAll("(?is)<script[^>]*>.*?</script>", " ")
                .replaceAll("(?is)<style[^>]*>.*?</style>", " ")
                .replaceAll("(?is)<noscript[^>]*>.*?</noscript>", " ")
                .replaceAll("(?is)<!--.*?-->", " ")
                .replaceAll("(?i)<(br|/p|/div|/li|/h[1-6]|/tr|/section|/article)[^>]*>", "\n")
                .replaceAll("(?s)<[^>]+>", " ");
        return cleanText(s);
    }

    static String cleanText(String s) {
        if (s == null) return "";
        String t = s.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")
                .replace("&mdash;", "—").replace("&hellip;", "…");
        t = t.replaceAll("[ \\t\\x0B\\f\\r]+", " ");
        t = t.replaceAll("\\n\\s*\\n+", "\n");
        return t.trim();
    }
}
