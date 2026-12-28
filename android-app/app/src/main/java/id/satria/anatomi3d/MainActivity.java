package id.satria.anatomi3d;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.content.Intent;
import android.net.Uri;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.widget.FrameLayout;

import java.util.Locale;

public class MainActivity extends Activity {
    private static final String APP_URL = "https://satria-anatomi-3d.ungaranrc007.workers.dev/";
    private WebView webView;
    private TextToSpeech textToSpeech;
    private boolean ttsReady = false;
    private String pendingSpeech = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.rgb(151, 12, 31));
        getWindow().setNavigationBarColor(Color.BLACK);
        getWindow().getDecorView().setSystemUiVisibility(0);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(16, 19, 24));
        webView = new WebView(this);
        webView.setBackgroundColor(Color.rgb(16, 19, 24));
        root.addView(webView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setLoadsImagesAutomatically(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);

        webView.addJavascriptInterface(new AndroidSpeechBridge(), "SatriaTTS");
        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return routeUrl(request.getUrl().toString());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return routeUrl(url);
            }
        });

        initializeTextToSpeech();
        if (savedInstanceState == null) {
            webView.loadUrl(APP_URL);
        } else {
            webView.restoreState(savedInstanceState);
        }
    }

    private void initializeTextToSpeech() {
        textToSpeech = new TextToSpeech(this, status -> {
            if (status != TextToSpeech.SUCCESS || textToSpeech == null) {
                notifyWeb("error");
                return;
            }
            int languageStatus = textToSpeech.setLanguage(new Locale("id", "ID"));
            if (languageStatus == TextToSpeech.LANG_MISSING_DATA) {
                notifyWeb("missing-language");
                return;
            }
            if (languageStatus == TextToSpeech.LANG_NOT_SUPPORTED) {
                notifyWeb("unsupported-language");
                return;
            }
            textToSpeech.setSpeechRate(0.88f);
            textToSpeech.setPitch(1.02f);
            textToSpeech.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String utteranceId) { notifyWeb("started"); }
                @Override public void onDone(String utteranceId) { notifyWeb("finished"); }
                @Override public void onError(String utteranceId) { notifyWeb("error"); }
                @Override public void onError(String utteranceId, int errorCode) { notifyWeb("error"); }
            });
            ttsReady = true;
            if (pendingSpeech != null) {
                String text = pendingSpeech;
                pendingSpeech = null;
                speakNow(text);
            }
        });
    }

    private void speakNow(String text) {
        if (textToSpeech == null || !ttsReady || text == null || text.trim().isEmpty()) {
            notifyWeb("error");
            return;
        }
        int result = textToSpeech.speak(text, TextToSpeech.QUEUE_FLUSH, null, "satria-anatomy-" + System.currentTimeMillis());
        if (result == TextToSpeech.ERROR) notifyWeb("error");
    }

    private void notifyWeb(String status) {
        runOnUiThread(() -> {
            if (webView != null) {
                webView.evaluateJavascript(
                    "if(window.onSatriaTtsStatus){window.onSatriaTtsStatus('" + status + "')}", null);
            }
        });
    }

    private class AndroidSpeechBridge {
        @JavascriptInterface
        public String getAppVersion() {
            try {
                return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            } catch (Exception e) {
                return "unknown";
            }
        }

        @JavascriptInterface
        public void speak(String text) {
            runOnUiThread(() -> {
                if (!ttsReady) {
                    pendingSpeech = text;
                    notifyWeb("preparing");
                } else {
                    speakNow(text);
                }
            });
        }

        @JavascriptInterface
        public void stop() {
            runOnUiThread(() -> {
                pendingSpeech = null;
                if (textToSpeech != null) textToSpeech.stop();
                notifyWeb("stopped");
            });
        }
    }

    private boolean routeUrl(String url) {
        if (url.startsWith(APP_URL) || url.startsWith("https://satria-anatomi-3d.ungaranrc007.workers.dev/")) {
            return false;
        }
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(intent);
        } catch (Exception ignored) { }
        return true;
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        if (webView != null) webView.saveState(outState);
        super.onSaveInstanceState(outState);
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (textToSpeech != null) {
            textToSpeech.stop();
            textToSpeech.shutdown();
            textToSpeech = null;
        }
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
