package com.novaai.app;

import android.app.Activity;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends Activity {
    private WebView web;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(android.graphics.Color.rgb(9, 13, 28));
        getWindow().setNavigationBarColor(android.graphics.Color.rgb(9, 13, 28));
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        web.setWebViewClient(new WebViewClient());
        web.addJavascriptInterface(new AiBridge(), "NovaNative");
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");
    }

    public class AiBridge {
        @JavascriptInterface public void generate(String apiKey, String prompt, String requestId) {
            worker.execute(() -> {
                String answer = "";
                String error = "";
                HttpURLConnection conn = null;
                try {
                    URL url = new URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=" + apiKey);
                    conn = (HttpURLConnection) url.openConnection();
                    conn.setRequestMethod("POST");
                    conn.setConnectTimeout(20000);
                    conn.setReadTimeout(60000);
                    conn.setDoOutput(true);
                    conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                    JSONObject part = new JSONObject().put("text", prompt);
                    JSONArray parts = new JSONArray().put(part);
                    JSONObject body = new JSONObject().put("contents", new JSONArray().put(new JSONObject().put("parts", parts)));
                    try (OutputStream os = conn.getOutputStream()) { os.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
                    int status = conn.getResponseCode();
                    BufferedReader reader = new BufferedReader(new InputStreamReader(status >= 200 && status < 300 ? conn.getInputStream() : conn.getErrorStream(), StandardCharsets.UTF_8));
                    StringBuilder out = new StringBuilder(); String line;
                    while ((line = reader.readLine()) != null) out.append(line);
                    JSONObject json = new JSONObject(out.toString());
                    if (status >= 200 && status < 300) {
                        answer = json.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).optString("text", "No response text.");
                    } else {
                        error = json.optJSONObject("error") != null ? json.getJSONObject("error").optString("message", "API request failed.") : "API request failed (" + status + ").";
                    }
                } catch (Exception e) { error = e.getMessage() == null ? "Network error." : e.getMessage(); }
                finally { if (conn != null) conn.disconnect(); }
                final String a = answer, e = error;
                runOnUiThread(() -> {
                    if (web != null) web.evaluateJavascript("window.onNovaResult(" + JSONObject.quote(requestId) + "," + JSONObject.quote(a) + "," + JSONObject.quote(e) + ")", null);
                });
            });
        }
    }

    @Override public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack(); else super.onBackPressed();
    }
    @Override protected void onDestroy() { worker.shutdownNow(); if (web != null) web.destroy(); super.onDestroy(); }
}
