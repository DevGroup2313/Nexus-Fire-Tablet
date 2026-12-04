/*
   NEXUS  |  Copyright (c) 2026 Yannie D. Forest. All rights reserved.
   NO LICENCE IS GRANTED. No copying, adaptation, redistribution, reverse
   engineering or commercial use without the author's written permission.
   See LICENCE.txt.
*/
package com.yannieforest.nexus;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.Window;
import android.webkit.ConsoleMessage;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import androidx.webkit.WebViewAssetLoader;
import androidx.webkit.WebViewClientCompat;

/* Nexus for Fire tablets and Android: one web view holding the page the app carries (assets/nexus.html), served from
   the app itself at a fixed secure address (https://appassets.androidplatform.net), so the page keeps its settings on
   the device as it would on a web address. Nothing is fetched from the network. A link to another site opens in the
   device's browser. The page is given two things only: the press felt under a finger (NexusNative.touch), and the
   colour of the bars round it, which follow its day or night (NexusNative.look). */
public class MainActivity extends Activity {
    private static final String HOME = "appassets.androidplatform.net";
    private static final String PAGE = "https://" + HOME + "/assets/nexus.html";
    private static final String TAG = "NexusPage";
    private WebView web;
    private boolean selfTest;

    /* the page says its theme and its colour whenever they change; given to the page once it has loaded */
    private static final String LOOK_JS =
            "(function(){if(window.__nxLook)return;window.__nxLook=1;"
            + "function say(){try{var d=document.documentElement,b=document.body||d;"
            + "NexusNative.look(d.getAttribute('data-mode')==='night',getComputedStyle(b).backgroundColor);}catch(e){}}"
            + "function later(){say();setTimeout(say,700);}later();"
            + "try{new MutationObserver(later).observe(document.documentElement,{attributes:true,attributeFilter:['data-mode','data-pal']});}catch(e){}"
            + "})();";

    /* the cloud build starts the app with nexus_selftest: the page reports what it holds */
    private static final String SELFTEST_JS =
            "(function(){return {title:document.title,sound:typeof window.NXSound!=='undefined',"
            + "drawing:typeof window.NX3!=='undefined',app:(typeof window.NexusNative!=='undefined')?'android':'',"
            + "chars:document.documentElement.outerHTML.length};})()";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Intent start = getIntent();
        selfTest = start != null && start.getBooleanExtra("nexus_selftest", false);

        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setSupportMultipleWindows(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setTextZoom(100);
        web.setBackgroundColor(Color.parseColor("#EEF2FB"));
        // the owner's rule for every app in the family: no scroll bar is ever drawn; everything still scrolls
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);
        web.addJavascriptInterface(new Native(), "NexusNative");

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onConsoleMessage(ConsoleMessage m) {
                if (m.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                    Log.w(TAG, "page: " + m.message() + " (line " + m.lineNumber() + ")");
                }
                return true;
            }
        });

        final WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();
        web.setWebViewClient(new WebViewClientCompat() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return loader.shouldInterceptRequest(request.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                if (u != null && HOME.equals(u.getHost())) return false;
                openOutside(u);
                return true;
            }

            @Override
            public void onPageFinished(final WebView view, String url) {
                view.evaluateJavascript(LOOK_JS, null);
                if (selfTest) {
                    view.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            view.evaluateJavascript(SELFTEST_JS, value -> Log.i(TAG, "NEXUS_SELFTEST PAGE " + value));
                        }
                    }, 3000);
                }
            }
        });

        setContentView(web);
        if (savedInstanceState != null) web.restoreState(savedInstanceState);
        else web.loadUrl(PAGE);
    }

    private void openOutside(Uri u) {
        if (u == null) return;
        String sc = u.getScheme();
        if (sc == null || !(sc.equals("https") || sc.equals("http") || sc.equals("mailto"))) return;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, u));
        } catch (Exception ignored) {
        }
    }

    /* "rgb(21, 16, 29)" or "rgba(...)" to a colour; 0 for anything else, a transparent colour included */
    private static int cssColour(String css) {
        if (css == null || !css.startsWith("rgb")) return 0;
        String[] p = css.replaceAll("[^0-9.,]", "").split(",");
        if (p.length < 3) return 0;
        try {
            if (p.length >= 4 && Double.parseDouble(p[3]) <= 0.5) return 0;
            return Color.rgb((int) Math.round(Double.parseDouble(p[0])), (int) Math.round(Double.parseDouble(p[1])),
                    (int) Math.round(Double.parseDouble(p[2])));
        } catch (Exception e) {
            return 0;
        }
    }

    private void applyLook(boolean dark, String bg) {
        int c = cssColour(bg);
        if (c == 0) c = dark ? Color.parseColor("#0B101E") : Color.parseColor("#EEF2FB");
        Window w = getWindow();
        w.setStatusBarColor(c);
        w.setNavigationBarColor(c);
        w.getDecorView().setBackgroundColor(c);
        View decor = w.getDecorView();
        int f = decor.getSystemUiVisibility();
        if (dark) f &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        else f |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (Build.VERSION.SDK_INT >= 26) {
            if (dark) f &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            else f |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        decor.setSystemUiVisibility(f);
    }

    /* what the page may ask of the app */
    final class Native {
        /* a key pressed under a finger: the device's own firm press (her words, 4 December 2026: "the buttons feel
           empty with no heavy press"); a device with no motor, as most Fire tablets are, feels nothing */
        @JavascriptInterface
        public void touch() {
            final WebView w = web;
            if (w == null) return;
            w.post(new Runnable() {
                @Override
                public void run() {
                    w.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                }
            });
        }

        @JavascriptInterface
        public void look(final boolean dark, final String bg) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    applyLook(dark, bg);
                }
            });
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (web != null) web.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (web != null) web.saveState(out);
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
