package com.jeanorsini.scamweb;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.*;
import android.widget.*;
import java.util.Arrays;

public class MainActivity extends Activity {
    private static final String HOME = "https://scam-with-your-friends-web.jeanorsini.workers.dev/";
    private static final String TAG = "ScamWeb";
    private WebView web;
    private PermissionRequest audio;
    private GameSpeech speech;
    private FrameLayout root;
    private LinearLayout failure;

    private boolean trusted(Uri uri) {
        return uri != null && "https".equals(uri.getScheme()) && Uri.parse(HOME).getHost().equals(uri.getHost()) && (uri.getPort()==-1 || uri.getPort()==443);
    }

    private void immersive() {
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                c.hide(WindowInsets.Type.systemBars());
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        }
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        speech = new GameSpeech(this);
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        setContentView(root);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        immersive();
        root.post(this::startWeb);
    }

    private void startWeb() {
        if (isFinishing() || isDestroyed()) return;
        removeWeb();
        if (failure != null) { root.removeView(failure); failure = null; }
        try {
            web = new WebView(this);
            WebSettings s = web.getSettings();
            s.setJavaScriptEnabled(true);
            s.setDomStorageEnabled(true);
            s.setAllowFileAccess(false);
            s.setAllowContentAccess(false);
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
            s.setMediaPlaybackRequiresUserGesture(true);
            CookieManager.getInstance().setAcceptCookie(true);
            CookieManager.getInstance().setAcceptThirdPartyCookies(web, false);
            web.setWebViewClient(new WebViewClient() {
                @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return r.isForMainFrame() && !trusted(r.getUrl()); }
                @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                    if (v == web && r.isForMainFrame()) showFailure("Falha de conexão (" + e.getErrorCode() + ")");
                }
                @Override public void onReceivedHttpError(WebView v, WebResourceRequest r, WebResourceResponse e) {
                    if (v == web && r.isForMainFrame() && e.getStatusCode() >= 400) showFailure("Servidor respondeu HTTP " + e.getStatusCode());
                }
                @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail detail) {
                    Log.e(TAG, "WebView renderer stopped; crashed=" + detail.didCrash());
                    if (v == web) {
                        audio = null;
                        speech.cancelAll();
                        web = null;
                        root.removeView(v);
                        v.destroy();
                        showFailure(detail.didCrash() ? "O renderizador do Android falhou." : "O Android encerrou o renderizador.");
                    } else {
                        if (v.getParent() instanceof android.view.ViewGroup) ((android.view.ViewGroup)v.getParent()).removeView(v);
                        v.destroy();
                    }
                    return true;
                }
            });
            web.setWebChromeClient(new WebChromeClient() {
                @Override public void onPermissionRequest(PermissionRequest r) {
                    runOnUiThread(() -> {
                        if (!trusted(r.getOrigin()) || !Arrays.asList(r.getResources()).contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)) { r.deny(); return; }
                        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) r.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
                        else {
                            if (audio != null) audio.deny();
                            audio = r;
                            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
                        }
                    });
                }
                @Override public void onPermissionRequestCanceled(PermissionRequest r) { if (audio == r) audio = null; }
                @Override public boolean onConsoleMessage(ConsoleMessage m) {
                    if (m.messageLevel() == ConsoleMessage.MessageLevel.ERROR) Log.w(TAG, "Web console error at line " + m.lineNumber());
                    return true;
                }
            });
            web.setBackgroundColor(Color.BLACK);
            root.addView(web, new FrameLayout.LayoutParams(-1,-1));
            speech.attach(web, HOME);
            web.loadUrl(HOME);
        } catch (RuntimeException | LinkageError e) {
            Log.e(TAG, "WebView startup failed", e);
            removeWeb();
            showFailure("Não foi possível iniciar o WebView (" + e.getClass().getSimpleName() + ").");
        }
    }

    private void removeWeb() {
        if (speech != null) speech.cancelAll();
        if (audio != null) { try { audio.deny(); } catch (RuntimeException ignored) {} audio = null; }
        WebView old = web;
        web = null;
        if (old != null) {
            root.removeView(old);
            try { old.stopLoading(); old.destroy(); } catch (RuntimeException e) { Log.w(TAG, "WebView cleanup", e); }
        }
    }

    private void showFailure(String message) {
        if (failure != null || isFinishing() || isDestroyed()) return;
        failure = new LinearLayout(this);
        failure.setOrientation(LinearLayout.VERTICAL);
        failure.setGravity(Gravity.CENTER);
        int pad = (int)(24 * getResources().getDisplayMetrics().density);
        failure.setPadding(pad,pad,pad,pad);
        failure.setBackgroundColor(0xff171c22);
        TextView t = new TextView(this);
        t.setText(message); t.setTextSize(20); t.setTextColor(Color.WHITE); t.setGravity(Gravity.CENTER);
        failure.addView(t);
        Button retry = new Button(this);
        retry.setText("Tentar novamente"); retry.setOnClickListener(v -> startWeb());
        failure.addView(retry);
        Button browser = new Button(this);
        browser.setText("Abrir no navegador");
        browser.setOnClickListener(v -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(HOME))); }
            catch (RuntimeException e) { Toast.makeText(this,"Nenhum navegador disponível",Toast.LENGTH_LONG).show(); }
        });
        failure.addView(browser);
        root.addView(failure,new FrameLayout.LayoutParams(-1,-1));
    }

    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g) {
        super.onRequestPermissionsResult(r,p,g);
        if (r == GameSpeech.MIC_PERMISSION) { speech.permissionResult(g); return; }
        if (r == 1 && audio != null) {
            PermissionRequest a = audio; audio = null;
            try {
                if (g.length > 0 && g[0] == PackageManager.PERMISSION_GRANTED && trusted(a.getOrigin())) a.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
                else a.deny();
            } catch (RuntimeException e) { Log.w(TAG,"Microphone request ended",e); }
        }
        immersive();
    }
    @Override public void onWindowFocusChanged(boolean focus) { super.onWindowFocusChanged(focus); if (focus) immersive(); }
    @Override public void onBackPressed() { if (failure == null && web != null && web.canGoBack()) web.goBack(); else super.onBackPressed(); }
    @Override protected void onPause() { if (speech != null) speech.cancelAll(); super.onPause(); }
    @Override protected void onDestroy() { if (root != null) removeWeb(); if (speech != null) speech.close(); super.onDestroy(); }
}
