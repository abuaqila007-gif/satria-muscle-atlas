package id.satria.anatomi3d;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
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
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;

import java.util.Locale;
import java.net.HttpURLConnection;
import java.net.URL;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import org.json.JSONObject;

public class MainActivity extends Activity {
    private static final String APP_URL = "https://satria-anatomi-ecorche-test.ungaranrc007.workers.dev/";
    private static final String APP_BUILD = "1.4.2";
    private static final String UPDATE_URL = "https://satria-anatomi-3d.ungaranrc007.workers.dev/latest.json";
    private WebView webView;
    private FrameLayout fullscreenContainer;
    private View fullscreenView;
    private WebChromeClient.CustomViewCallback fullscreenCallback;
    private int savedSystemUiVisibility = 0;
    private boolean nativeFullscreen = false;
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
        fullscreenContainer = new FrameLayout(this);
        fullscreenContainer.setBackgroundColor(Color.BLACK);
        fullscreenContainer.setVisibility(View.GONE);
        root.addView(fullscreenContainer, new FrameLayout.LayoutParams(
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
        // Always request the current Cloudflare web app; do not reopen a stale WebView snapshot.
        settings.setCacheMode(WebSettings.LOAD_NO_CACHE);
        webView.clearCache(true);

        webView.addJavascriptInterface(new AndroidSpeechBridge(), "SatriaTTS");
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                if (fullscreenView != null) {
                    callback.onCustomViewHidden();
                    return;
                }
                fullscreenView = view;
                fullscreenCallback = callback;
                savedSystemUiVisibility = getWindow().getDecorView().getSystemUiVisibility();
                fullscreenContainer.addView(view, new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT));
                fullscreenContainer.setVisibility(View.VISIBLE);
                webView.setVisibility(View.GONE);
                getWindow().getDecorView().setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
            }

            @Override
            public void onHideCustomView() {
                hideFullscreenCustomView();
            }
        });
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
        checkForAppUpdate();
        // Do not restore a saved WebView page: it may point to an older cached app build.
        webView.clearHistory();
        webView.loadUrl(APP_URL + "?satria_build=" + APP_BUILD + "&refresh=" + System.currentTimeMillis());
    }


    private void enterNativeFullscreen() {
        nativeFullscreen = true;
        runOnUiThread(() -> {
            View decor = getWindow().getDecorView();
            savedSystemUiVisibility = decor.getSystemUiVisibility();
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                WindowInsetsController controller = getWindow().getInsetsController();
                if (controller != null) {
                    controller.setSystemBarsBehavior(
                            WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                    controller.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                }
            } else {
                decor.setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
            }
            if (webView != null) webView.evaluateJavascript(
                    "document.body.classList.add('satria-native-fullscreen');window.dispatchEvent(new Event('resize'));", null);
        });
    }

    private void exitNativeFullscreen() {
        nativeFullscreen = false;
        runOnUiThread(() -> {
            if (webView != null) webView.evaluateJavascript(
                    "document.body.classList.remove('satria-native-fullscreen');window.dispatchEvent(new Event('resize'));", null);
            View decor = getWindow().getDecorView();
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                WindowInsetsController controller = getWindow().getInsetsController();
                if (controller != null) controller.show(
                        WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
            } else {
                decor.setSystemUiVisibility(savedSystemUiVisibility);
            }
        });
    }

    private void hideFullscreenCustomView() {
        if (fullscreenView == null) return;
        fullscreenContainer.removeView(fullscreenView);
        fullscreenContainer.setVisibility(View.GONE);
        fullscreenView = null;
        webView.setVisibility(View.VISIBLE);
        getWindow().getDecorView().setSystemUiVisibility(savedSystemUiVisibility);
        if (fullscreenCallback != null) {
            fullscreenCallback.onCustomViewHidden();
            fullscreenCallback = null;
        }
    }

    private void checkForAppUpdate() {
        new Thread(() -> {
            HttpURLConnection connection = null;
            try {
                URL url = new URL(UPDATE_URL + "?t=" + System.currentTimeMillis());
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("GET");
                connection.setConnectTimeout(7000);
                connection.setReadTimeout(7000);
                connection.setUseCaches(false);
                connection.setRequestProperty("Cache-Control", "no-cache");
                if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) return;

                StringBuilder body = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(connection.getInputStream(), "UTF-8"))) {
                    String line;
                    while ((line = reader.readLine()) != null) body.append(line);
                }

                JSONObject update = new JSONObject(body.toString());
                int latestCode = update.optInt("versionCode", 0);
                String latestName = update.optString("versionName", "");
                String apkUrl = update.optString("apkUrl", "");
                String notes = update.optString("releaseNotes",
                        "Penyempurnaan fitur dan materi anatomi.");
                PackageInfo installed = getPackageManager().getPackageInfo(getPackageName(), 0);
                int installedCode = installed.versionCode;

                if (latestCode > installedCode && !latestName.isEmpty()
                        && apkUrl.startsWith("https://")) {
                    new Handler(Looper.getMainLooper()).post(() -> showUpdateDialog(latestName, notes, apkUrl));
                }
            } catch (Exception ignored) {
                // Update check is optional; never block the anatomy app from opening.
            } finally {
                if (connection != null) connection.disconnect();
            }
        }).start();
    }

    private void showUpdateDialog(String versionName, String notes, String apkUrl) {
        if (isFinishing() || isDestroyed()) return;
        new AlertDialog.Builder(this)
                .setTitle("Pembaruan SATRIA ANATOMI 3D")
                .setMessage("Versi terbaru " + versionName + " sudah tersedia.\\n\\n"
                        + notes + "\\n\\nUnduh APK untuk memasang pembaruan.")
                .setNegativeButton("Nanti saja", (dialog, which) -> dialog.dismiss())
                .setPositiveButton("Unduh update", (dialog, which) -> {
                    try {
                        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(apkUrl));
                        startActivity(intent);
                    } catch (Exception ignored) { }
                })
                .setCancelable(true)
                .show();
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
        public void enterFullscreen() {
            enterNativeFullscreen();
        }

        @JavascriptInterface
        public void exitFullscreen() {
            exitNativeFullscreen();
        }

        @JavascriptInterface
        public int getAppVersionCode() {
            try {
                PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
                return info.versionCode;
            } catch (Exception e) {
                return 0;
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
        if (url.startsWith(APP_URL) || url.startsWith("https://satria-anatomi-ecorche-test.ungaranrc007.workers.dev/")) {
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
        if (fullscreenView != null) {
            hideFullscreenCustomView();
        } else if (nativeFullscreen) {
            exitNativeFullscreen();
        } else if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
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
