package com.zulia.launcher;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.AlarmClock;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.StringReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Zulia Clock Launcher (Ciudad Ojeda, Lagunillas Edition)
 * Optimizado para Samsung Galaxy A3 (2015) - Android 5.0+ (API 21+)
 * Incluye: Clima Ciudad Ojeda, Sismos Venezuela (USGS), Noticias VE + Mundo (RSS),
 * Guarimba Digital (@bowerytv -> NewPipe), OpenTune y Asistente Gemini API Gratis.
 */
public class MainActivity extends Activity implements TextToSpeech.OnInitListener {

    private static final int REQ_VOICE = 1001;
    private static final String PREFS_NAME = "zulia_launcher_prefs";
    private static final String KEY_GEMINI_API = "gemini_api_key";

    // Canal oficial de Guarimba Digital (Bowery Newsroom - Guarimba Digital)
    private static final String GUARIMBA_LIVE_URL = "https://www.youtube.com/@bowerytv/live";
    private static final String GUARIMBA_STREAMS_URL = "https://www.youtube.com/@bowerytv/streams";

    private WebView webView;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private final ExecutorService executor = Executors.newFixedThreadPool(3);

    @SuppressLint({"SetJavaScriptEnabled", "JavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        enterImmersiveMode();

        tts = new TextToSpeech(this, this);

        webView = new WebView(this);
        webView.setBackgroundColor(0xFF070B18);
        setContentView(webView);

        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setDatabaseEnabled(true);
        ws.setAllowFileAccess(true);
        ws.setMediaPlaybackRequiresUserGesture(false);
        ws.setCacheMode(WebSettings.LOAD_DEFAULT);

        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        webView.setWebViewClient(new WebViewClient());
        webView.setWebChromeClient(new WebChromeClient());
        webView.addJavascriptInterface(new AndroidBridge(), "AndroidBridge");

        webView.loadUrl("file:///android_asset/index.html");
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) enterImmersiveMode();
    }

    private void enterImmersiveMode() {
        View decor = getWindow().getDecorView();
        decor.setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        );
    }

    @Override
    public void onBackPressed() {
        if (webView != null) {
            webView.evaluateJavascript("window.onAndroidBack && window.onAndroidBack()", null);
        }
    }

    @Override
    public void onInit(int status) {
        if (status == TextToSpeech.SUCCESS) {
            int res = tts.setLanguage(new Locale("es", "VE"));
            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts.setLanguage(new Locale("es", "ES"));
            }
            ttsReady = true;
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_VOICE && resultCode == RESULT_OK && data != null) {
            ArrayList<String> results = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (results != null && !results.isEmpty()) {
                String spoken = escapeJs(results.get(0));
                webView.evaluateJavascript("window.onVoiceResult && window.onVoiceResult('" + spoken + "')", null);
            }
        }
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        super.onDestroy();
    }

    private String escapeJs(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("'", "\\'").replace("\n", " ").replace("\r", " ");
    }

    private String httpGet(String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(12000);
        conn.setInstanceFollowRedirects(true);
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 6.0; SM-A300M) AppleWebKit/537.36");
        try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append("\n");
            return sb.toString();
        } finally {
            conn.disconnect();
        }
    }

    private void evalJsOnUi(final String script) {
        runOnUiThread(() -> {
            if (webView != null) webView.evaluateJavascript(script, null);
        });
    }

    public class AndroidBridge {

        /**
         * Abre Guarimba Digital (@bowerytv): intenta detectar el streaming EN VIVO actual;
         * si no está en vivo en este instante, abre el streaming/video más reciente en NewPipe.
         */
        @JavascriptInterface
        public void openGuarimbaDigital(boolean preferLatestList) {
            executor.execute(() -> {
                String targetUrl = preferLatestList ? GUARIMBA_STREAMS_URL : GUARIMBA_LIVE_URL;
                if (!preferLatestList) {
                    try {
                        String html = httpGet(GUARIMBA_LIVE_URL);
                        // Si está en vivo, extraer el watch?v= exacto para que NewPipe reproduzca al instante
                        Matcher liveCheck = Pattern.compile("\"isLiveNow\":true").matcher(html);
                        Matcher vidMatcher = Pattern.compile("\"videoId\":\"([a-zA-Z0-9_-]{11})\"").matcher(html);
                        if (liveCheck.find() && vidMatcher.find()) {
                            targetUrl = "https://www.youtube.com/watch?v=" + vidMatcher.group(1);
                        } else {
                            // Si no está en vivo ahora, buscar el video más reciente de /streams
                            String streamsHtml = httpGet(GUARIMBA_STREAMS_URL);
                            Matcher latest = Pattern.compile("\"videoId\":\"([a-zA-Z0-9_-]{11})\"").matcher(streamsHtml);
                            if (latest.find()) {
                                targetUrl = "https://www.youtube.com/watch?v=" + latest.group(1);
                            } else {
                                targetUrl = GUARIMBA_STREAMS_URL;
                            }
                        }
                    } catch (Exception ignored) {
                        targetUrl = GUARIMBA_STREAMS_URL;
                    }
                }
                final String finalUrl = targetUrl;
                runOnUiThread(() -> openUrlInNewPipeOrYouTube(finalUrl));
            });
        }

        @JavascriptInterface
        public void openYouTube(String query) {
            runOnUiThread(() -> {
                String encoded = Uri.encode(query == null ? "" : query);
                String url = (query == null || query.isEmpty())
                        ? "https://www.youtube.com"
                        : "https://www.youtube.com/results?search_query=" + encoded;
                openUrlInNewPipeOrYouTube(url);
            });
        }

        private void openUrlInNewPipeOrYouTube(String url) {
            if (isPackageInstalled("org.schabi.newpipe")) {
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                i.setPackage("org.schabi.newpipe");
                startActivitySafe(i);
                return;
            }
            if (isPackageInstalled("com.google.android.youtube")) {
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                i.setPackage("com.google.android.youtube");
                startActivitySafe(i);
                return;
            }
            startActivitySafe(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        }

        /**
         * Abre OpenTune detectando automáticamente cualquiera de sus variantes de paquete
         */
        @JavascriptInterface
        public void openOpenTune() {
            runOnUiThread(() -> {
                String[] knownPkgs = {
                        "com.Arturo254.opentune",
                        "com.arturo254.opentune",
                        "com.opentune",
                        "com.dd3boh.outertune"
                };
                PackageManager pm = getPackageManager();
                for (String pkg : knownPkgs) {
                    Intent launch = pm.getLaunchIntentForPackage(pkg);
                    if (launch != null) {
                        startActivitySafe(launch);
                        return;
                    }
                }
                // Búsqueda dinámica por nombre de app
                Intent mainIntent = new Intent(Intent.ACTION_MAIN, null);
                mainIntent.addCategory(Intent.CATEGORY_LAUNCHER);
                for (ResolveInfo ri : pm.queryIntentActivities(mainIntent, 0)) {
                    String label = ri.loadLabel(pm).toString().toLowerCase(Locale.ROOT);
                    String pkg = ri.activityInfo.packageName.toLowerCase(Locale.ROOT);
                    if (label.contains("opentune") || pkg.contains("opentune")) {
                        Intent launch = pm.getLaunchIntentForPackage(ri.activityInfo.packageName);
                        if (launch != null) {
                            startActivitySafe(launch);
                            return;
                        }
                    }
                }
                Toast.makeText(MainActivity.this,
                        "OpenTune no está instalado aún en este teléfono", Toast.LENGTH_LONG).show();
            });
        }

        @JavascriptInterface
        public void openGeminiAppIfInstalled() {
            runOnUiThread(() -> {
                Intent i = getPackageManager().getLaunchIntentForPackage("com.google.android.apps.bard");
                if (i != null) startActivitySafe(i);
                else Toast.makeText(MainActivity.this,
                        "La app oficial de Gemini requiere Android 10+. Usa la Gemini API gratis aquí mismo.",
                        Toast.LENGTH_LONG).show();
            });
        }

        /**
         * Obtiene noticias reales de Venezuela (Google News VE) e Internacionales (BBC Mundo) sin CORS
         */
        @JavascriptInterface
        public void fetchNewsAsync() {
            executor.execute(() -> {
                JSONArray allNews = new JSONArray();
                parseRssInto("https://news.google.com/rss?hl=es-419&gl=VE&ceid=VE:es-419", "VE", 6, allNews);
                parseRssInto("https://feeds.bbci.co.uk/mundo/rss.xml", "MUNDO", 6, allNews);
                String json = escapeJs(allNews.toString());
                evalJsOnUi("window.onNewsLoaded && window.onNewsLoaded('" + json + "')");
            });
        }

        private void parseRssInto(String feedUrl, String tag, int maxItems, JSONArray out) {
            try {
                String xml = httpGet(feedUrl);
                XmlPullParserFactory factory = XmlPullParserFactory.newInstance();
                XmlPullParser parser = factory.newPullParser();
                parser.setInput(new StringReader(xml));
                int event = parser.getEventType();
                boolean insideItem = false;
                String title = null, link = null;
                int count = 0;

                while (event != XmlPullParser.END_DOCUMENT && count < maxItems) {
                    String name = parser.getName();
                    if (event == XmlPullParser.START_TAG) {
                        if ("item".equalsIgnoreCase(name)) {
                            insideItem = true; title = null; link = null;
                        } else if (insideItem && "title".equalsIgnoreCase(name)) {
                            title = parser.nextText();
                        } else if (insideItem && "link".equalsIgnoreCase(name)) {
                            link = parser.nextText();
                        }
                    } else if (event == XmlPullParser.END_TAG && "item".equalsIgnoreCase(name) && insideItem) {
                        if (title != null && !title.trim().isEmpty()) {
                            JSONObject o = new JSONObject();
                            o.put("tag", tag);
                            o.put("title", title.trim());
                            o.put("link", link == null ? "" : link.trim());
                            out.put(o);
                            count++;
                        }
                        insideItem = false;
                    }
                    event = parser.next();
                }
            } catch (Exception ignored) {}
        }

        /**
         * Obtiene sismos recientes en Venezuela (USGS GeoJSON API - 100% gratis)
         */
        @JavascriptInterface
        public void fetchEarthquakesAsync() {
            executor.execute(() -> {
                try {
                    String url = "https://earthquake.usgs.gov/fdsnws/event/1/query?format=geojson"
                            + "&minlatitude=0.5&maxlatitude=13.5&minlongitude=-74.0&maxlongitude=-59.0"
                            + "&orderby=time&limit=6";
                    String raw = httpGet(url);
                    String escaped = escapeJs(raw);
                    evalJsOnUi("window.onEarthquakesLoaded && window.onEarthquakesLoaded('" + escaped + "')");
                } catch (Exception ignored) {}
            });
        }

        /**
         * Asistente Gemini Gratis (Google AI Studio API) con capacidad de controlar las apps del Launcher
         */
        @JavascriptInterface
        public void saveGeminiApiKey(String key) {
            SharedPreferences sp = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            sp.edit().putString(KEY_GEMINI_API, key == null ? "" : key.trim()).apply();
        }

        @JavascriptInterface
        public boolean hasGeminiApiKey() {
            SharedPreferences sp = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            String k = sp.getString(KEY_GEMINI_API, "");
            return k != null && k.length() > 15;
        }

        @JavascriptInterface
        public void askGeminiAsync(String userPrompt, String contextSummary) {
            executor.execute(() -> {
                SharedPreferences sp = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
                String apiKey = sp.getString(KEY_GEMINI_API, "");
                if (apiKey == null || apiKey.trim().isEmpty()) {
                    evalJsOnUi("window.onGeminiError && window.onGeminiError('NO_KEY')");
                    return;
                }
                try {
                    String endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=" + Uri.encode(apiKey);
                    String sysInstruction = "Eres Mochi, un compañero animado alegre y conciso en Ciudad Ojeda, Lagunillas, Venezuela. "
                            + "Tienes búsqueda web en vivo (Google Search) para responder consultas actuales y buscar recetas paso a paso. "
                            + "Contexto actual: " + contextSummary + ". "
                            + "Responde SIEMPRE en JSON estricto sin markdown: "
                            + "{\"spoken\":\"resumen breve de 1 o 2 frases para leer en voz alta\","
                            + "\"display\":\"respuesta completa en texto limpio (ingredientes y pasos si es receta, o datos clave si es consulta web)\","
                            + "\"mood\":\"happy|thinking|shocked|idle\","
                            + "\"action\":\"NONE|OPEN_OPENTUNE|OPEN_GUARIMBA|OPEN_NEWPIPE|SET_ALARM|OPEN_SETTINGS|CATATUMBO\","
                            + "\"param\":\"consulta o HH:MM si aplica\"}.";

                    JSONObject body = new JSONObject();
                    JSONArray contents = new JSONArray();
                    JSONObject userMsg = new JSONObject();
                    JSONArray parts = new JSONArray();
                    parts.put(new JSONObject().put("text", sysInstruction + "\n\nUsuario pregunta: " + userPrompt));
                    userMsg.put("parts", parts);
                    contents.put(userMsg);
                    body.put("contents", contents);

                    // Activar Google Search Grounding GRATIS en Gemini API para consultas web y recetas reales
                    JSONArray tools = new JSONArray();
                    tools.put(new JSONObject().put("google_search", new JSONObject()));
                    body.put("tools", tools);

                    HttpURLConnection conn = (HttpURLConnection) new URL(endpoint).openConnection();
                    conn.setRequestMethod("POST");
                    conn.setConnectTimeout(15000);
                    conn.setReadTimeout(24000);
                    conn.setDoOutput(true);
                    conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                    try (OutputStream os = conn.getOutputStream()) {
                        os.write(body.toString().getBytes(StandardCharsets.UTF_8));
                    }

                    InputStream is = conn.getResponseCode() < 400 ? conn.getInputStream() : conn.getErrorStream();
                    BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line);
                    conn.disconnect();

                    JSONObject resp = new JSONObject(sb.toString());
                    String modelText = resp.getJSONArray("candidates")
                            .getJSONObject(0)
                            .getJSONObject("content")
                            .getJSONArray("parts")
                            .getJSONObject(0)
                            .getString("text")
                            .trim();

                    modelText = modelText.replace("```json", "").replace("```", "").trim();
                    int firstBrace = modelText.indexOf('{');
                    int lastBrace = modelText.lastIndexOf('}');
                    if (firstBrace >= 0 && lastBrace > firstBrace) {
                        modelText = modelText.substring(firstBrace, lastBrace + 1);
                    }
                    String escaped = escapeJs(modelText);
                    evalJsOnUi("window.onGeminiReply && window.onGeminiReply('" + escaped + "')");
                } catch (Exception e) {
                    evalJsOnUi("window.onGeminiError && window.onGeminiError('" + escapeJs(e.getMessage()) + "')");
                }
            });
        }

        @JavascriptInterface
        public void startVoiceRecognition() {
            runOnUiThread(() -> {
                Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-VE");
                intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Habla con Gemini (Ciudad Ojeda)...");
                try {
                    startActivityForResult(intent, REQ_VOICE);
                } catch (ActivityNotFoundException e) {
                    Toast.makeText(MainActivity.this,
                            "Instala Google Speech Services para reconocimiento de voz", Toast.LENGTH_SHORT).show();
                }
            });
        }

        @JavascriptInterface
        public void speak(String text) {
            if (ttsReady && text != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "zulia_tts");
                } else {
                    tts.speak(text, TextToSpeech.QUEUE_FLUSH, null);
                }
            }
        }

        @JavascriptInterface
        public void setAlarm(int hour, int minute) {
            runOnUiThread(() -> {
                Intent i = new Intent(AlarmClock.ACTION_SET_ALARM);
                i.putExtra(AlarmClock.EXTRA_HOUR, hour);
                i.putExtra(AlarmClock.EXTRA_MINUTES, minute);
                i.putExtra(AlarmClock.EXTRA_SKIP_UI, false);
                startActivitySafe(i);
            });
        }

        @JavascriptInterface
        public void openSettings() {
            runOnUiThread(() -> startActivitySafe(new Intent(Settings.ACTION_SETTINGS)));
        }

        @JavascriptInterface
        public void openAlarms() {
            runOnUiThread(() -> startActivitySafe(new Intent(AlarmClock.ACTION_SHOW_ALARMS)));
        }

        @JavascriptInterface
        public void openUrl(String url) {
            runOnUiThread(() -> startActivitySafe(new Intent(Intent.ACTION_VIEW, Uri.parse(url))));
        }

        @JavascriptInterface
        public void launchApp(String packageName) {
            runOnUiThread(() -> {
                Intent launch = getPackageManager().getLaunchIntentForPackage(packageName);
                if (launch != null) startActivitySafe(launch);
            });
        }

        @JavascriptInterface
        public String getInstalledAppsJson() {
            PackageManager pm = getPackageManager();
            Intent mainIntent = new Intent(Intent.ACTION_MAIN, null);
            mainIntent.addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> apps = pm.queryIntentActivities(mainIntent, 0);
            Collections.sort(apps, new Comparator<ResolveInfo>() {
                @Override
                public int compare(ResolveInfo a, ResolveInfo b) {
                    return a.loadLabel(pm).toString().compareToIgnoreCase(b.loadLabel(pm).toString());
                }
            });
            JSONArray arr = new JSONArray();
            for (ResolveInfo ri : apps) {
                String pkg = ri.activityInfo.packageName;
                if (pkg.equals(getPackageName())) continue;
                try {
                    JSONObject obj = new JSONObject();
                    obj.put("name", ri.loadLabel(pm).toString());
                    obj.put("pkg", pkg);
                    arr.put(obj);
                } catch (Exception ignored) {}
            }
            return arr.toString();
        }

        @JavascriptInterface
        public String getPowerStatus() {
            IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
            Intent bat = registerReceiver(null, filter);
            if (bat == null) return "⚡ Alimentación Directa";
            int level = bat.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = bat.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            int status = bat.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                    || status == BatteryManager.BATTERY_STATUS_FULL;
            int pct = scale > 0 ? (int) ((level / (float) scale) * 100f) : 100;
            return (charging ? "⚡ " : "🔋 ") + pct + "%";
        }

        private boolean isPackageInstalled(String pkg) {
            try {
                getPackageManager().getPackageInfo(pkg, 0);
                return true;
            } catch (Exception e) {
                return false;
            }
        }

        private void startActivitySafe(Intent intent) {
            try {
                startActivity(intent);
            } catch (Exception e) {
                Toast.makeText(MainActivity.this, "No se encontró la app instalada", Toast.LENGTH_SHORT).show();
            }
        }
    }
}
