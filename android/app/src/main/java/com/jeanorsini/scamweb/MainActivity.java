package com.jeanorsini.scamweb;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.*;
import android.widget.*;
import java.util.Arrays;

public class MainActivity extends Activity {
    private static final String HOME = "https://scam-with-your-friends-web.jeanorsini.workers.dev/";
    private WebView web;
    private PermissionRequest audio;
    private FrameLayout root;
    private LinearLayout failure;
    private boolean trusted(Uri uri) {
        return uri != null && "https".equals(uri.getScheme()) && Uri.parse(HOME).getHost().equals(uri.getHost()) && (uri.getPort()==-1 || uri.getPort()==443);
    }
    private void immersive() {
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) { c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE); c.hide(WindowInsets.Type.systemBars()); }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(5894);
        }
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        immersive();
        root = new FrameLayout(this); root.setBackgroundColor(Color.BLACK);
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false); s.setAllowContentAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setMediaPlaybackRequiresUserGesture(true);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return !trusted(r.getUrl()); }
            @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) { if(r.isForMainFrame()) showFailure(); }
            @Override public void onReceivedHttpError(WebView v, WebResourceRequest r, WebResourceResponse e) { if(r.isForMainFrame() && e.getStatusCode()>=400) showFailure(); }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onPermissionRequest(PermissionRequest r) { runOnUiThread(() -> {
                if(!trusted(r.getOrigin()) || !Arrays.asList(r.getResources()).contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)) { r.deny(); return; }
                if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED) r.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
                else { if(audio!=null) audio.deny(); audio=r; requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},1); }
            }); }
            @Override public void onPermissionRequestCanceled(PermissionRequest r) { if(audio==r) audio=null; }
        });
        root.addView(web,new FrameLayout.LayoutParams(-1,-1));
        setContentView(root); web.loadUrl(HOME);
    }
    private void showFailure() {
        if(failure!=null) return;
        failure=new LinearLayout(this); failure.setOrientation(LinearLayout.VERTICAL); failure.setGravity(17); failure.setBackgroundColor(0xff171c22);
        TextView t=new TextView(this); t.setText("Servidor indisponível"); t.setTextSize(24); t.setTextColor(Color.WHITE); failure.addView(t);
        Button b=new Button(this); b.setText("Tentar novamente"); b.setOnClickListener(v->{root.removeView(failure); failure=null; web.loadUrl(HOME);}); failure.addView(b);
        root.addView(failure,new FrameLayout.LayoutParams(-1,-1));
    }
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g) { super.onRequestPermissionsResult(r,p,g); if(r==1 && audio!=null){ if(g.length>0 && g[0]==PackageManager.PERMISSION_GRANTED && trusted(audio.getOrigin())) audio.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE}); else audio.deny(); audio=null; } immersive(); }
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus); if(focus) immersive();}
    @Override public void onBackPressed(){if(web.canGoBack())web.goBack();else super.onBackPressed();}
    @Override protected void onDestroy(){if(audio!=null)audio.deny(); if(web!=null){web.destroy();} super.onDestroy();}
}
