package br.gabriel.p208launcher;

import android.Manifest;
import android.app.Activity;
import android.app.AppOpsManager;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.LinearGradient;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.media.AudioManager;
import android.media.ExifInterface;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.URL;
import java.net.URLEncoder;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * 208 Launcher v0.6 — tela inicial para central Android (Essgoo 10") do Peugeot 208 Griffe.
 * Home + dock de apps + gaveta + computador de bordo via OBD2/ELM327 Bluetooth (SPP).
 * Sem dependências externas (só framework Android), minSdk 26.
 */
public class MainActivity extends Activity {

    // ---------- estado / telemetria ----------
    static class Trip {
        double distanceKm = 0, fuelL = 0;
        long timeMs = 0;
        double avgKml() { return fuelL > 0.02 ? distanceKm / fuelL : 0; }
        double avgSpeed() { return timeMs > 1000 ? distanceKm / (timeMs / 3600000.0) : 0; }
    }

    static class Telemetry {
        volatile boolean connected = false, demo = false;
        volatile String status = "OBD2 desconectado";
        volatile double rpm = 0, speed = 0, coolant = Double.NaN, intake = Double.NaN;
        volatile double load = Double.NaN, map = Double.NaN, maf = Double.NaN;
        volatile double throttle = Double.NaN, voltage = Double.NaN, fuelLevel = Double.NaN;
        volatile double fuelFlowLh = 0, instantKml = 0;
        volatile double oilTemp = Double.NaN, ambient = Double.NaN, baro = Double.NaN;
        volatile double timing = Double.NaN, trimShort = Double.NaN, trimLong = Double.NaN;
        volatile double equivRatio = Double.NaN, catTemp = Double.NaN, milDistance = Double.NaN;
        volatile double rpmHz = 0;
        volatile String vin = null;
        volatile long lastUpdateMs = 0;
    }

    private final Telemetry tel = new Telemetry();
    private final Trip realTrip = new Trip();
    private final Trip refuelTrip = new Trip();
    private final Trip demoTrip = new Trip();
    private final List<Double> graph = Collections.synchronizedList(new ArrayList<Double>());

    private SharedPreferences prefs;
    private Handler ui;
    private float u = 1f; // unidade de escala (largura/1280)

    private FrameLayout root;
    private View homeView, obdView, drawerView, settingsView, remoteView;
    private volatile String currentScreenName = "home";
    private static RemoteServer activeRemoteServer;
    private static boolean keepRemoteAcrossRecreate = false;
    private ConnectivityManager connectivityManager;
    private ConnectivityManager.NetworkCallback wifiCallback;
    private volatile InetAddress wifiIpv4;
    private String lastRemoteStateJson = "";
    private String cachedQrUrl = "";
    private Bitmap cachedQrBitmap = null;
    private TextView brandTv, engineTitleTv, brightnessBtnTv, weatherTv;
    private ImageView brightnessIconIv, homeFuelIconIv, playBtnIv;
    private TextView homeAvgTv, homeInstantTv, homeTripTv, homeCostTv, homeIndicatorsTv, homeFuelTopTv;
    private TextView homeObdTagTv, homeLoadTv, homeLoadRpmTv, homeEthanolTv, homeGasolineTv, homeCalibTv;
    private final TextView[] statusLabelTvs = new TextView[4];
    private final TextView[] statusValueTvs = new TextView[4];
    private final BarView[] statusBars = new BarView[4];
    private final ImageView[] statusIconIvs = new ImageView[4];
    private TachView tachView;
    private ImageView musicIconIv;
    private TextView musicTitleTv, musicArtistTv;
    private BarView musicProgressBar;
    private String musicShownKey = "";
    private MiniChartView miniChart;
    private int screenW = 1280, screenH = 720;
    private Typeface fontDisplay, fontDisplayBold, fontBody, fontBodyBold, fontMono;
    private volatile boolean weatherFetching = false;
    private ImageView bgIv;
    private TextView clockTv, dateTv;
    private TextView obdStatusTv, obdInstantTv, obdInstantUnitTv, obdTripAvgTv;
    private TextView obdStripTv, fuelBtnTv, calibTv, btTestTargetTv;
    private BroadcastReceiver btDiscoveryReceiver, btPairingReceiver;
    private final List<BluetoothDevice> discoveredBtDevices = new ArrayList<BluetoothDevice>();
    private final TextView[] obdTripValueTvs = new TextView[7];
    private final TextView[] obdEngineValueTvs = new TextView[11];
    private GraphView graphView;
    private GridView drawerGrid;
    private String drawerQuery = "";
    private boolean showHiddenApps = false;
    private FrameLayout highwayOverlay;
    private TextView highwaySpeedTv, highwayUnitTv, highwayClockTv;

    // OBD
    private volatile boolean obdRunning = false;
    private volatile boolean wantDtc = false, wantClearDtc = false;
    private Thread obdThread;
    private ObdTransport obdTransport;
    private Runnable obdReconnectRunnable;
    private volatile double gpsSpeedKmh = Double.NaN;
    private volatile long gpsSpeedMs = 0;
    private LocationManager gpsManager;
    private LocationListener gpsListener;
    private final Set<Integer> supportedPids = new HashSet<Integer>();
    private final Set<Integer> unsupportedPids = new HashSet<Integer>();
    private boolean fastRespCount = true;
    private boolean mafUnsupported = false;
    private long lastIntegrateMs = 0;
    private double demoPhase = 0;

    private static final int REQ_BT = 42;
    private static final int REQ_PHOTO = 1001;
    private static final int REQ_LOCATION = 43;
    private static final int REQ_BACKUP_EXPORT = 1002;
    private static final int REQ_BACKUP_IMPORT = 1003;

    // ---------- ciclo de vida ----------
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("p208", MODE_PRIVATE);
        ui = new Handler(Looper.getMainLooper());
        if (prefs.getBoolean("keep_screen_on", true)) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        int w = getResources().getDisplayMetrics().widthPixels;
        int h = getResources().getDisplayMetrics().heightPixels;
        screenW = Math.max(w, 1);
        screenH = Math.max(h, 1);
        u = Math.max(0.55f, Math.min(w / 1280f, h / 720f));
        loadFonts();
        loadTrip();

        root = new FrameLayout(this);
        root.setBackgroundColor(bgColor());
        homeView = buildHome();
        obdView = buildObd();
        drawerView = buildDrawer();
        settingsView = buildSettings();
        remoteView = buildRemote();
        obdView.setVisibility(View.GONE);
        drawerView.setVisibility(View.GONE);
        settingsView.setVisibility(View.GONE);
        remoteView.setVisibility(View.GONE);
        root.addView(homeView);
        root.addView(obdView);
        root.addView(drawerView);
        root.addView(settingsView);
        root.addView(remoteView);
        highwayOverlay = buildHighwayOverlay();
        highwayOverlay.setVisibility(View.GONE);
        root.addView(highwayOverlay);
        setContentView(root);
        immersive();
        applyBrightness();

        keepRemoteAcrossRecreate = false;
        if (activeRemoteServer != null && activeRemoteServer.isRunning()) {
            activeRemoteServer.setCallback(remoteCallback);
        }
        registerWifiMonitor();

        ui.post(tickRunnable);
        startGpsSpeed();
        // Reconecta sozinho no último adaptador que funcionou.
        final String addr = prefs.getString("obd_mac", null);
        final String mode = prefs.getString("obd_mode", "spp");
        if (addr != null && prefs.getBoolean("obd_auto", true)) {
            ui.postDelayed(new Runnable() {
                @Override public void run() { connectObd(mode, addr, prefs.getString("obd_name", "OBD2")); }
            }, 1500);
        }
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        cancelObdReconnect();
        stopGpsSpeed();
        unregisterBtReceivers();
        unregisterWifiMonitor();
        if (keepRemoteAcrossRecreate) {
            if (activeRemoteServer != null) activeRemoteServer.setCallback(null);
        } else if (activeRemoteServer != null) {
            activeRemoteServer.stop();
            activeRemoteServer = null;
        }
        disconnectObd("OBD2 desconectado");
        ui.removeCallbacksAndMessages(null);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        showHome();
    }

    @Override protected void onResume() {
        super.onResume();
        immersive();
        applyBrightness();
    }

    @Override protected void onPause() {
        super.onPause();
        saveTrip();
    }

    @Override public void onBackPressed() {
        if (highwayOverlay != null && highwayOverlay.getVisibility() == View.VISIBLE) {
            highwayOverlay.setVisibility(View.GONE);
            applyBrightness();
            return;
        }
        if (obdView.getVisibility() == View.VISIBLE || drawerView.getVisibility() == View.VISIBLE
                || settingsView.getVisibility() == View.VISIBLE
                || (remoteView != null && remoteView.getVisibility() == View.VISIBLE)) {
            showHome();
        }
        // Na home de um launcher, "voltar" não faz nada.
    }

    private void immersive() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    // ---------- helpers de UI ----------
    private int px(float v) { return Math.round(v * u); }

    // ---------- tema claro/escuro (design system v0.5) ----------
    private boolean lightTheme() { return prefs.getBoolean("theme_light", true); }
    private int bgColor() { return lightTheme() ? Color.rgb(248, 249, 255) : Color.rgb(3, 20, 39); }
    private int surfaceColor() { return lightTheme() ? Color.WHITE : Color.rgb(11, 28, 48); }
    private int surfaceLowColor() { return lightTheme() ? Color.rgb(239, 244, 255) : Color.rgb(16, 32, 52); }
    private int surfaceVariantColor() { return withAlpha(secondaryColor(), lightTheme() ? 36 : 52); }
    private int onSurfaceColor() { return lightTheme() ? Color.rgb(11, 28, 48) : Color.rgb(211, 228, 254); }
    private int mutedColor() { return lightTheme() ? Color.rgb(74, 68, 85) : Color.rgb(204, 195, 215); }
    private int outlineVariantColor() { return lightTheme() ? Color.rgb(204, 195, 215) : Color.rgb(74, 68, 85); }
    // Cada cor de destaque tem sua paleta própria, calibrada pros dois temas:
    // no claro, tons escuros o bastante pra texto; no escuro, tons claros.
    private static final int[][] ACCENT_PALETTES = {
            // {destaque, primário claro, secundário claro, primário escuro, secundário escuro}
            {Color.rgb(124, 58, 237), Color.rgb(83, 0, 183), Color.rgb(113, 42, 226),
                    Color.rgb(211, 187, 255), Color.rgb(210, 187, 255)},   // roxo
            {Color.rgb(59, 130, 246), Color.rgb(29, 78, 216), Color.rgb(37, 99, 235),
                    Color.rgb(147, 197, 253), Color.rgb(96, 165, 250)},    // azul
            {Color.rgb(34, 197, 94), Color.rgb(22, 101, 52), Color.rgb(22, 163, 74),
                    Color.rgb(134, 239, 172), Color.rgb(74, 222, 128)},    // verde
            {Color.rgb(248, 113, 113), Color.rgb(185, 28, 28), Color.rgb(220, 38, 38),
                    Color.rgb(252, 165, 165), Color.rgb(248, 113, 113)},   // coral
            {Color.rgb(251, 146, 60), Color.rgb(154, 52, 18), Color.rgb(234, 88, 12),
                    Color.rgb(253, 186, 116), Color.rgb(251, 146, 60)},    // âmbar
            {Color.rgb(192, 132, 252), Color.rgb(126, 34, 206), Color.rgb(147, 51, 234),
                    Color.rgb(216, 180, 254), Color.rgb(192, 132, 252)},   // violeta
            {Color.rgb(45, 212, 191), Color.rgb(15, 118, 110), Color.rgb(13, 148, 136),
                    Color.rgb(94, 234, 212), Color.rgb(45, 212, 191)},     // teal
    };

    private int[] accentPalette() {
        int accent = accentColor();
        for (int[] palette : ACCENT_PALETTES) {
            if (palette[0] == accent) return palette;
        }
        return ACCENT_PALETTES[0];
    }

    private int primaryColor() { return accentPalette()[lightTheme() ? 1 : 3]; }
    private int secondaryColor() { return accentPalette()[lightTheme() ? 2 : 4]; }

    private int withAlpha(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }
    private int successColor() { return lightTheme() ? Color.rgb(21, 128, 61) : Color.rgb(74, 222, 128); }

    private void toggleTheme() {
        boolean light = !lightTheme();
        prefs.edit()
                .putBoolean("theme_light", light)
                .putBoolean("brightness_night_mode", !light)
                .putBoolean("brightness_auto", false)
                .apply();
        applyBrightness();
        recreateKeepingRemote();
    }

    private void recreateKeepingRemote() {
        if (activeRemoteServer != null && activeRemoteServer.isRunning()) {
            keepRemoteAcrossRecreate = true;
        }
        recreate();
    }

    private void loadFonts() {
        try { fontDisplay = Typeface.createFromAsset(getAssets(), "fonts/afacad_flux_600.ttf"); } catch (Exception e) { }
        try { fontDisplayBold = Typeface.createFromAsset(getAssets(), "fonts/afacad_flux_700.ttf"); } catch (Exception e) { }
        try { fontBody = Typeface.createFromAsset(getAssets(), "fonts/radio_canada_big_400.ttf"); } catch (Exception e) { }
        try { fontBodyBold = Typeface.createFromAsset(getAssets(), "fonts/radio_canada_big_600.ttf"); } catch (Exception e) { }
        try { fontMono = Typeface.createFromAsset(getAssets(), "fonts/source_code_pro_500.ttf"); } catch (Exception e) { }
    }

    private Typeface displayTypeface(boolean bold) {
        Typeface t = bold ? fontDisplayBold : fontDisplay;
        return t != null ? t : Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL);
    }

    private Typeface bodyTypeface(boolean bold) {
        Typeface t = bold ? fontBodyBold : fontBody;
        return t != null ? t : Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL);
    }

    private TextView tv(String text, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * u);
        t.setTextColor(color);
        t.setTypeface(bodyTypeface(bold));
        t.setFontFeatureSettings("tnum");
        t.setIncludeFontPadding(false);
        return t;
    }

    private TextView tvDisplay(String text, float size, int color, boolean bold) {
        TextView t = tv(text, size, color, bold);
        t.setTypeface(displayTypeface(bold));
        return t;
    }

    private GradientDrawable cardBg(int fill, int stroke, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(radius * u);
        if (stroke != 0) d.setStroke(Math.max(1, px(1)), stroke);
        return d;
    }

    private Drawable rippleBg(int fill, int stroke, float radius) {
        GradientDrawable content = cardBg(fill, stroke, radius);
        ColorStateList rippleColor = ColorStateList.valueOf(
                withAlpha(primaryColor(), lightTheme() ? 46 : 76));
        return new RippleDrawable(rippleColor, content, null);
    }

    private LinearLayout col() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        return l;
    }

    private LinearLayout.LayoutParams lp(int w, int h, float weight) {
        return new LinearLayout.LayoutParams(w, h, weight);
    }

    private View spacer(int w, int h) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(px(w), px(h)));
        return v;
    }

    private TextView chipButton(String label, View.OnClickListener click) {
        TextView b = tv(label, 17, onSurfaceColor(), true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(px(18), px(12), px(18), px(12));
        b.setBackground(rippleBg(surfaceColor(), outlineVariantColor(), 999));
        b.setElevation(px(2));
        b.setOnClickListener(click);
        b.setClickable(true);
        return b;
    }

    /** Cabeçalho padrão das telas internas, no mesmo padrão da home. */
    private LinearLayout screenHeader(String eyebrow, String title, View right) {
        LinearLayout top = row();
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(chipButton("‹  Voltar", new View.OnClickListener() {
            @Override public void onClick(View v) { showHome(); }
        }));
        top.addView(spacer(18, 1));
        LinearLayout titles = col();
        TextView eyebrowTv = tv(eyebrow, 13, primaryColor(), true);
        eyebrowTv.setLetterSpacing(0.08f);
        titles.addView(eyebrowTv);
        titles.addView(tvDisplay(title, 30, onSurfaceColor(), true));
        top.addView(titles, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        if (right != null) top.addView(right);
        return top;
    }

    private LinearLayout metricRow(String label, TextView[] values, int index, boolean divider) {
        LinearLayout rowView = row();
        rowView.setGravity(Gravity.CENTER_VERTICAL);
        rowView.setPadding(0, px(7), 0, px(7));
        rowView.addView(tv(label, 16, mutedColor(), false),
                lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        values[index] = tvDisplay("--", 18, onSurfaceColor(), true);
        rowView.addView(values[index]);
        LinearLayout wrap = col();
        wrap.addView(rowView);
        if (divider) {
            View line = new View(this);
            line.setBackgroundColor(outlineVariantColor());
            wrap.addView(line, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, px(1))));
        }
        return wrap;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    private String fmt(double v, int decimals) {
        if (Double.isNaN(v) || Double.isInfinite(v)) return "--";
        return String.format(Locale.forLanguageTag("pt-BR"), "%." + decimals + "f", v);
    }

    // ---------- HOME (cockpit v0.5) ----------
    private View buildHome() {
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(bgColor());

        // Barra superior
        clockTv = tvDisplay("--:--", 31, onSurfaceColor(), true);
        clockTv.setClickable(true);
        clockTv.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showHighwayMode(); }
        });
        place(frame, clockTv, 24, 13, 130, 42);
        weatherTv = tv("", 17, primaryColor(), true);
        weatherTv.setGravity(Gravity.CENTER_VERTICAL);
        weatherTv.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showForecast(); }
        });
        place(frame, weatherTv, 158, 16, 190, 36);
        dateTv = tv("", 16, mutedColor(), false);
        dateTv.setGravity(Gravity.CENTER_VERTICAL);
        place(frame, dateTv, 352, 16, 150, 36);

        brandTv = tvDisplay(carName(), 22, primaryColor(), true);
        brandTv.setGravity(Gravity.CENTER);
        brandTv.setLetterSpacing(0.14f);
        place(frame, brandTv, 440, 15, 400, 38);

        LinearLayout topInd = row();
        topInd.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
        homeIndicatorsTv = tv("", 15, mutedColor(), true);
        topInd.addView(homeIndicatorsTv);
        homeFuelIconIv = iconView(R.drawable.ic_fuel, primaryColor(), 16);
        homeFuelIconIv.setPadding(px(12), 0, px(4), 0);
        homeFuelIconIv.setVisibility(View.GONE);
        topInd.addView(homeFuelIconIv);
        homeFuelTopTv = tv("", 15, mutedColor(), true);
        homeFuelTopTv.setVisibility(View.GONE);
        topInd.addView(homeFuelTopTv);
        place(frame, topInd, 852, 16, 262, 36);

        LinearLayout brightnessPill = row();
        brightnessPill.setGravity(Gravity.CENTER);
        brightnessPill.setBackground(rippleBg(surfaceColor(), outlineVariantColor(), 999));
        brightnessIconIv = iconView(lightTheme() ? R.drawable.ic_sun : R.drawable.ic_moon, primaryColor(), 18);
        brightnessPill.addView(brightnessIconIv);
        brightnessBtnTv = tv(lightTheme() ? "Claro" : "Escuro", 16, onSurfaceColor(), true);
        brightnessBtnTv.setPadding(px(7), 0, 0, 0);
        brightnessPill.addView(brightnessBtnTv);
        brightnessPill.setClickable(true);
        brightnessPill.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggleTheme(); }
        });
        brightnessPill.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) { showSettings(); return true; }
        });
        place(frame, brightnessPill, 1128, 10, 128, 46);

        View divider = new View(this);
        divider.setBackgroundColor(outlineVariantColor());
        place(frame, divider, 0, 64, 1280, 1);

        // Coluna esquerda: computador OBD2
        LinearLayout leftCard = homeCard();
        leftCard.setPadding(px(20), px(16), px(20), px(14));
        leftCard.setClickable(true);
        leftCard.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showObd(); }
        });
        leftCard.addView(sectionLabel("⌖  COMPUTADOR OBD2"));
        homeObdTagTv = tv("○ OBD2 desconectado", 13, mutedColor(), true);
        homeObdTagTv.setPadding(0, px(3), 0, 0);
        leftCard.addView(homeObdTagTv);
        leftCard.addView(homeDivider());
        leftCard.addView(tv("Consumo médio", 16, mutedColor(), false));
        LinearLayout avgRow = row();
        avgRow.setGravity(Gravity.BOTTOM);
        homeAvgTv = tvDisplay("--", 50, onSurfaceColor(), true);
        avgRow.addView(homeAvgTv);
        TextView avgUnit = tv(" km/L", 19, primaryColor(), true);
        avgUnit.setPadding(0, 0, 0, px(7));
        avgRow.addView(avgUnit);
        leftCard.addView(avgRow);
        miniChart = new MiniChartView(this);
        leftCard.addView(miniChart, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, px(192)));
        leftCard.addView(homeDivider());
        LinearLayout instantRow = row();
        instantRow.setGravity(Gravity.CENTER_VERTICAL);
        instantRow.addView(tv("Instantâneo:  ", 16, mutedColor(), false));
        homeInstantTv = tv("-- km/L", 17, onSurfaceColor(), true);
        instantRow.addView(homeInstantTv, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        instantRow.addView(tv("›", 22, mutedColor(), false));
        leftCard.addView(instantRow);
        leftCard.addView(homeDivider());
        LinearLayout loadRow = row();
        loadRow.setGravity(Gravity.CENTER_VERTICAL);
        loadRow.addView(iconView(R.drawable.ic_gauge, primaryColor(), 24));
        TextView loadLabel = tv("  CARGA MOTOR", 13, mutedColor(), true);
        loadLabel.setLetterSpacing(0.06f);
        loadRow.addView(loadLabel, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        homeLoadTv = tvDisplay("--%", 24, onSurfaceColor(), true);
        loadRow.addView(homeLoadTv);
        leftCard.addView(loadRow);
        homeLoadRpmTv = tv("-- rpm", 14, mutedColor(), false);
        leftCard.addView(homeLoadRpmTv);
        place(frame, leftCard, 18, 80, 302, 512);

        // Coluna direita: status do veículo
        LinearLayout rightCard = homeCard();
        rightCard.setPadding(px(18), px(16), px(18), px(14));
        rightCard.addView(sectionLabel("STATUS DO VEÍCULO"));
        rightCard.addView(homeDivider());
        int[] icons = {R.drawable.ic_fuel, R.drawable.ic_battery,
                R.drawable.ic_engine, R.drawable.ic_oil};
        for (int i = 0; i < 4; i++) {
            LinearLayout sub = row();
            sub.setGravity(Gravity.CENTER_VERTICAL);
            sub.setPadding(px(12), px(8), px(14), px(8));
            sub.setBackground(cardBg(surfaceLowColor(), 0, 16));
            LinearLayout badge = row();
            badge.setGravity(Gravity.CENTER);
            badge.setBackground(cardBg(surfaceVariantColor(), 0, 12));
            statusIconIvs[i] = iconView(icons[i], primaryColor(), 24);
            badge.addView(statusIconIvs[i]);
            sub.addView(badge, new LinearLayout.LayoutParams(px(42), px(42)));
            sub.addView(spacer(12, 1));
            LinearLayout texts = col();
            LinearLayout topRow = row();
            statusLabelTvs[i] = tv("--", 13, mutedColor(), true);
            statusLabelTvs[i].setLetterSpacing(0.06f);
            topRow.addView(statusLabelTvs[i], lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            statusValueTvs[i] = tvDisplay("--", 20, onSurfaceColor(), true);
            topRow.addView(statusValueTvs[i]);
            texts.addView(topRow);
            statusBars[i] = new BarView(this);
            LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, px(6));
            barParams.topMargin = px(6);
            texts.addView(statusBars[i], barParams);
            sub.addView(texts, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, px(66));
            subParams.bottomMargin = px(9);
            rightCard.addView(sub, subParams);
        }
        rightCard.addView(homeDivider());
        rightCard.addView(sectionLabel("COMBUSTÍVEL"));
        LinearLayout fuelRow = row();
        fuelRow.setGravity(Gravity.CENTER);
        homeEthanolTv = fuelPill("ETANOL", true);
        fuelRow.addView(homeEthanolTv, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        fuelRow.addView(spacer(8, 1));
        homeGasolineTv = fuelPill("GASOLINA", false);
        fuelRow.addView(homeGasolineTv, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        rightCard.addView(fuelRow);
        homeCalibTv = tv("Calib. 100%", 13, mutedColor(), false);
        homeCalibTv.setGravity(Gravity.CENTER);
        homeCalibTv.setPadding(0, px(8), 0, 0);
        homeCalibTv.setClickable(true);
        homeCalibTv.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showObd(); }
        });
        rightCard.addView(homeCalibTv);
        place(frame, rightCard, 960, 80, 302, 512);

        // Centro: conta-giros + palco do carro
        tachView = new TachView(this);
        tachView.setClickable(true);
        tachView.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showObd(); }
        });
        tachView.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) { showHighwayMode(); return true; }
        });
        place(frame, tachView, 350, 60, 580, 380);


        bgIv = new ImageView(this);
        applyCarPhoto();
        place(frame, bgIv, 320, 340, 640, 212);

        // Faixa viagem | custo (acima da barra inferior)
        LinearLayout tripCard = stripCard(R.drawable.ic_route, "VIAGEM");
        homeTripTv = (TextView) tripCard.getTag();
        place(frame, tripCard, 400, 540, 170, 54);
        LinearLayout costCard = stripCard(R.drawable.ic_wallet, "CUSTO/KM");
        homeCostTv = (TextView) costCard.getTag();
        place(frame, costCard, 710, 540, 170, 54);

        // Barra inferior: pills de apps recentes + Rádio + Apps em cima,
        // volume + música + player + OBD2/Config embaixo.
        LinearLayout bottomPanel = col();
        bottomPanel.setBackground(cardBg(surfaceColor(), outlineVariantColor(), 0));
        bottomPanel.setPadding(px(16), px(8), px(16), px(8));
        LinearLayout pills = row();
        for (String[] recent : recentDockApps()) {
            pills.addView(appPill(recent[0], new String[]{recent[1]}, recent[1]),
                    lp(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
            pills.addView(spacer(10, 1));
        }
        pills.addView(musicShortcutPill(), lp(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        pills.addView(spacer(10, 1));
        pills.addView(iconLabelPill(R.drawable.ic_apps, "Apps", true, new View.OnClickListener() {
            @Override public void onClick(View v) { showDrawer(); }
        }), lp(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.9f));
        bottomPanel.addView(pills, lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 44));
        bottomPanel.addView(spacer(1, 8));

        LinearLayout controls = row();
        controls.setGravity(Gravity.CENTER_VERTICAL);
        controls.addView(volumeBtn(R.drawable.ic_volume_down, -1));
        controls.addView(spacer(8, 1));
        controls.addView(volumeBtn(R.drawable.ic_volume_mute, 0));
        controls.addView(spacer(8, 1));
        controls.addView(volumeBtn(R.drawable.ic_volume_up, 1));
        controls.addView(spacer(14, 1));
        controls.addView(buildMusicPill(), lp(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        controls.addView(spacer(14, 1));
        controls.addView(playerBtn(R.drawable.ic_prev, KeyEvent.KEYCODE_MEDIA_PREVIOUS));
        controls.addView(spacer(8, 1));
        View playBtn = playerBtn(R.drawable.ic_play, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
        playBtnIv = (ImageView) ((LinearLayout) playBtn).getChildAt(0);
        controls.addView(playBtn);
        controls.addView(spacer(8, 1));
        controls.addView(playerBtn(R.drawable.ic_next, KeyEvent.KEYCODE_MEDIA_NEXT));
        controls.addView(spacer(14, 1));
        controls.addView(iconLabelPill(R.drawable.ic_bluetooth, "Bluetooth", false, new View.OnClickListener() {
            @Override public void onClick(View v) { openBluetoothSettings(); }
        }), new LinearLayout.LayoutParams(px(130), ViewGroup.LayoutParams.MATCH_PARENT));
        controls.addView(spacer(8, 1));
        controls.addView(iconLabelPill(R.drawable.ic_plug, "OBD2", false, new View.OnClickListener() {
            @Override public void onClick(View v) { showObd(); }
        }), new LinearLayout.LayoutParams(px(104), ViewGroup.LayoutParams.MATCH_PARENT));
        controls.addView(spacer(8, 1));
        controls.addView(iconLabelPill(R.drawable.ic_gear, "Config", false, new View.OnClickListener() {
            @Override public void onClick(View v) { showSettings(); }
        }), new LinearLayout.LayoutParams(px(112), ViewGroup.LayoutParams.MATCH_PARENT));
        bottomPanel.addView(controls, lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 52));
        place(frame, bottomPanel, 0, 600, 1280, 120);


        return frame;
    }

    private void place(FrameLayout parent, View view, float x, float y, float w, float h) {
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                Math.round(w * screenW / 1280f), Math.round(h * screenH / 720f));
        params.leftMargin = Math.round(x * screenW / 1280f);
        params.topMargin = Math.round(y * screenH / 720f);
        parent.addView(view, params);
    }

    private LinearLayout homeCard() {
        LinearLayout card = col();
        card.setBackground(cardBg(surfaceColor(), outlineVariantColor(), 24));
        card.setElevation(px(3));
        return card;
    }

    private TextView sectionLabel(String text) {
        TextView t = tv(text, 14, primaryColor(), true);
        t.setLetterSpacing(0.07f);
        return t;
    }

    private View homeDivider() {
        View v = new View(this);
        v.setBackgroundColor(outlineVariantColor());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, px(1)));
        params.topMargin = px(10);
        params.bottomMargin = px(10);
        v.setLayoutParams(params);
        return v;
    }

    private LinearLayout centered(View view) {
        LinearLayout wrap = row();
        wrap.setGravity(Gravity.CENTER);
        wrap.addView(view);
        return wrap;
    }

    private TextView fuelPill(String label, final boolean ethanol) {
        TextView pill = tv(label, 15, mutedColor(), true);
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(px(22), px(7), px(22), px(7));
        pill.setClickable(true);
        pill.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                prefs.edit().putBoolean("fuel_ethanol", ethanol).apply();
                refreshUi();
            }
        });
        return pill;
    }

    private void styleFuelPills() {
        boolean ethanol = prefs.getBoolean("fuel_ethanol", true);
        if (homeEthanolTv != null) {
            homeEthanolTv.setTextColor(ethanol ? Color.WHITE : mutedColor());
            homeEthanolTv.setBackground(ethanol
                    ? cardBg(primaryColor(), 0, 999) : cardBg(Color.TRANSPARENT, 0, 999));
        }
        if (homeGasolineTv != null) {
            homeGasolineTv.setTextColor(!ethanol ? Color.WHITE : mutedColor());
            homeGasolineTv.setBackground(!ethanol
                    ? cardBg(primaryColor(), 0, 999) : cardBg(Color.TRANSPARENT, 0, 999));
        }
        if (homeCalibTv != null) {
            homeCalibTv.setText("Calib. " + fmt(prefs.getFloat("calibration", 1.0f) * 100, 0) + "%");
        }
    }

    /** Ícone vetorial próprio (docs/icons/*.svg), tingido na cor pedida. */
    private ImageView iconView(int resId, int color, int sizeDp) {
        ImageView iv = new ImageView(this);
        iv.setImageResource(resId);
        iv.setColorFilter(color);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setLayoutParams(new LinearLayout.LayoutParams(px(sizeDp), px(sizeDp)));
        return iv;
    }

    private LinearLayout stripCard(int iconRes, String label) {
        LinearLayout card = row();
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(px(14), px(8), px(12), px(8));
        card.setBackground(rippleBg(surfaceColor(), outlineVariantColor(), 16));
        card.setElevation(px(2));
        card.addView(iconView(iconRes, primaryColor(), 26));
        card.addView(spacer(10, 1));
        LinearLayout texts = col();
        TextView value = tvDisplay("--", 21, onSurfaceColor(), true);
        texts.addView(value);
        TextView labelTv = tv(label, 11, mutedColor(), true);
        labelTv.setLetterSpacing(0.08f);
        texts.addView(labelTv);
        card.addView(texts);
        card.setTag(value);
        card.setClickable(true);
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showObd(); }
        });
        return card;
    }

    private View buildMusicPill() {
        LinearLayout pill = row();
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(px(12), px(4), px(12), px(4));
        pill.setBackground(rippleBg(surfaceColor(), outlineVariantColor(), 14));

        musicIconIv = new ImageView(this);
        musicIconIv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        pill.addView(musicIconIv, new LinearLayout.LayoutParams(px(36), px(36)));
        pill.addView(spacer(10, 1));

        LinearLayout texts = col();
        musicTitleTv = tv("Nada tocando", 15, onSurfaceColor(), true);
        musicTitleTv.setSingleLine(true);
        musicTitleTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(musicTitleTv);
        musicArtistTv = tv("Música", 12, mutedColor(), false);
        musicArtistTv.setSingleLine(true);
        musicArtistTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(musicArtistTv);
        musicProgressBar = new BarView(this);
        musicProgressBar.setVisibility(View.GONE);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(2, px(3)));
        barLp.topMargin = px(3);
        texts.addView(musicProgressBar, barLp);
        texts.setClickable(true);
        texts.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openNowPlayingApp(); }
        });
        pill.addView(texts, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        pill.setClickable(true);
        pill.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openNowPlayingApp(); }
        });
        refreshNowPlaying();
        return pill;
    }

    private boolean isPinnedApp(String pkg) {
        if (pkg == null || pkg.isEmpty()) return false;
        for (String p : prefs.getString("pinned_apps", "").split(",")) {
            if (pkg.equals(p)) return true;
        }
        return false;
    }

    private View appPill(final String label, final String[] packages, final String searchTerm) {
        boolean pinned = packages != null && packages.length == 1
                && !"radio".equals(searchTerm) && isPinnedApp(packages[0]);
        LinearLayout pill = row();
        pill.setGravity(Gravity.CENTER);
        pill.setBackground(rippleBg(
                withAlpha(secondaryColor(), lightTheme() ? (pinned ? 42 : 26) : (pinned ? 64 : 44)),
                pinned ? withAlpha(primaryColor(), 190) : withAlpha(secondaryColor(), 90), 14));
        Drawable icon = resolveAppIcon(packages, searchTerm);
        if (icon == null) icon = getPackageManager().getDefaultActivityIcon();
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(icon);
        pill.addView(iv, new LinearLayout.LayoutParams(px(24), px(24)));
        TextView lt = tv((pinned ? "• " : "") + label.toUpperCase(Locale.ROOT), 14, onSurfaceColor(), true);
        lt.setPadding(px(8), 0, 0, 0);
        lt.setSingleLine(true);
        lt.setEllipsize(android.text.TextUtils.TruncateAt.END);
        pill.addView(lt);
        pill.setPadding(px(10), 0, px(10), 0);
        pill.setClickable(true);
        pill.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { launchPackageOrSearch(packages, searchTerm); }
        });
        if (packages != null && packages.length == 1 && !"radio".equals(searchTerm)) {
            pill.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    togglePinApp(packages[0], label);
                    return true;
                }
            });
        }
        return pill;
    }

    private View musicShortcutPill() {
        LinearLayout pill = row();
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(px(10), 0, px(10), 0);
        pill.setBackground(rippleBg(withAlpha(secondaryColor(), lightTheme() ? 26 : 44),
                withAlpha(secondaryColor(), 90), 14));
        Drawable icon = resolveDefaultMusicIcon();
        if (icon == null) icon = getPackageManager().getDefaultActivityIcon();
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(icon);
        pill.addView(iv, new LinearLayout.LayoutParams(px(24), px(24)));
        TextView lt = tv("MÚSICA", 14, onSurfaceColor(), true);
        lt.setPadding(px(8), 0, 0, 0);
        lt.setSingleLine(true);
        lt.setEllipsize(android.text.TextUtils.TruncateAt.END);
        pill.addView(lt);
        pill.setClickable(true);
        pill.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openDefaultMusicApp(); }
        });
        return pill;
    }

    private Drawable resolveDefaultMusicIcon() {
        try {
            Intent intent = Intent.makeMainSelectorActivity(
                    Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC);
            ResolveInfo ri = getPackageManager().resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY);
            if (ri != null && ri.activityInfo != null && !getPackageName().equals(ri.activityInfo.packageName)) {
                return ri.loadIcon(getPackageManager());
            }
        } catch (Exception ignored) { }
        return resolveAppIcon(new String[]{
                "com.android.car.media", "com.google.android.apps.youtube.music",
                "com.spotify.music", "com.android.music", "com.syu.music", "com.fyt.music"
        }, "music");
    }

    private void openDefaultMusicApp() {
        try {
            Intent intent = Intent.makeMainSelectorActivity(
                    Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ResolveInfo ri = getPackageManager().resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY);
            if (ri != null && ri.activityInfo != null && !getPackageName().equals(ri.activityInfo.packageName)) {
                startActivity(intent);
                recordLaunch(ri.activityInfo.packageName);
                return;
            }
        } catch (Exception ignored) { }
        String pkg = MediaListenerService.packageName;
        if (pkg != null) {
            Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
            if (i != null) { startActivity(i); recordLaunch(pkg); return; }
        }
        launchPackageOrSearch(new String[]{
                "com.android.car.media", "com.google.android.apps.youtube.music",
                "com.spotify.music", "com.android.music", "com.syu.music", "com.fyt.music"
        }, "music");
    }

    private void openBluetoothSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
            return;
        } catch (Exception ignored) { }
        if (!launchBySearch(new String[]{"bluetooth"})) {
            toast("Bluetooth não encontrado");
        }
    }

    private View iconLabelPill(int iconRes, String label, boolean uppercase, View.OnClickListener listener) {
        LinearLayout btn = row();
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(px(12), 0, px(12), 0);
        btn.setBackground(rippleBg(withAlpha(secondaryColor(), lightTheme() ? 26 : 44),
                withAlpha(secondaryColor(), 90), 14));
        btn.addView(iconView(iconRes, primaryColor(), 22));
        TextView lt = tv(uppercase ? label.toUpperCase(Locale.ROOT) : label, 14, onSurfaceColor(), true);
        lt.setPadding(px(8), 0, 0, 0);
        lt.setSingleLine(true);
        btn.addView(lt);
        btn.setClickable(true);
        btn.setOnClickListener(listener);
        return btn;
    }

    private View squareBtn(int iconRes, View.OnClickListener listener) {
        LinearLayout btn = row();
        btn.setGravity(Gravity.CENTER);
        btn.setBackground(rippleBg(withAlpha(secondaryColor(), lightTheme() ? 26 : 44),
                withAlpha(secondaryColor(), 90), 14));
        btn.addView(iconView(iconRes, primaryColor(), 24));
        btn.setClickable(true);
        btn.setOnClickListener(listener);
        btn.setLayoutParams(new LinearLayout.LayoutParams(px(54), ViewGroup.LayoutParams.MATCH_PARENT));
        return btn;
    }

    private View volumeBtn(int iconRes, final int direction) {
        return squareBtn(iconRes, new View.OnClickListener() {
            @Override public void onClick(View v) {
                AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
                if (am == null) return;
                if (direction == 0) {
                    boolean muted = am.isStreamMute(AudioManager.STREAM_MUSIC);
                    am.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                            muted ? AudioManager.ADJUST_UNMUTE : AudioManager.ADJUST_MUTE, 0);
                    toast(muted ? "Som ligado" : "Mudo");
                } else {
                    am.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                            direction > 0 ? AudioManager.ADJUST_RAISE
                                    : AudioManager.ADJUST_LOWER,
                            AudioManager.FLAG_SHOW_UI);
                }
            }
        });
    }

    private View playerBtn(int iconRes, final int keyCode) {
        return squareBtn(iconRes, new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (MediaListenerService.transport(keyCode)) return;
                AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
                if (am != null) {
                    am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, keyCode));
                    am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, keyCode));
                }
            }
        });
    }

    private boolean notificationAccessGranted() {
        try {
            String enabled = Settings.Secure.getString(getContentResolver(),
                    "enabled_notification_listeners");
            return enabled != null && enabled.contains(getPackageName());
        } catch (Exception e) {
            return false;
        }
    }

    private void openNotificationAccessSettings() {
        try {
            startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
        } catch (Exception e) {
            toast("Abra Configurações → Notificações → Acesso a notificações");
        }
    }

    private void openNowPlayingApp() {
        if (!notificationAccessGranted()) {
            toast("Conceda acesso a notificações pro launcher ver o que está tocando");
            openNotificationAccessSettings();
            return;
        }
        String pkg = MediaListenerService.packageName;
        if (pkg != null) {
            Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
            if (i != null) { startActivity(i); recordLaunch(pkg); return; }
        }
        launchPackageOrSearch(new String[]{"com.spotify.music"}, "spotify");
    }

    private void refreshNowPlaying() {
        if (playBtnIv != null) {
            playBtnIv.setImageResource(MediaListenerService.playing
                    ? R.drawable.ic_pause : R.drawable.ic_play);
            playBtnIv.setColorFilter(primaryColor());
        }
        if (musicProgressBar != null) {
            float prog = MediaListenerService.progress();
            if (prog >= 0f && MediaListenerService.title != null) {
                musicProgressBar.setVisibility(View.VISIBLE);
                musicProgressBar.fraction = prog;
                musicProgressBar.invalidate();
            } else {
                musicProgressBar.setVisibility(View.GONE);
            }
        }
        if (musicTitleTv == null) return;
        String title = MediaListenerService.title;
        String artist = MediaListenerService.artist;
        String app = MediaListenerService.appName;
        String key = title + "|" + artist + "|" + app + "|" + notificationAccessGranted();
        if (key.equals(musicShownKey)) return;
        musicShownKey = key;
        if (title != null) {
            musicTitleTv.setText(title);
            musicArtistTv.setText(artist != null
                    ? artist + (app != null ? " · " + app : "")
                    : (app != null ? app : ""));
            if (MediaListenerService.art != null) {
                musicIconIv.setImageBitmap(MediaListenerService.art);
            } else if (MediaListenerService.packageName != null) {
                try {
                    musicIconIv.setImageDrawable(getPackageManager()
                            .getApplicationIcon(MediaListenerService.packageName));
                } catch (Exception e) {
                    musicIconIv.setImageDrawable(getPackageManager().getDefaultActivityIcon());
                }
            }
        } else if (!notificationAccessGranted()) {
            musicTitleTv.setText("Música");
            musicArtistTv.setText("Toque pra ativar");
            musicIconIv.setImageDrawable(resolveAppIcon(
                    new String[]{"com.spotify.music"}, "spotify"));
            if (musicIconIv.getDrawable() == null) {
                musicIconIv.setImageDrawable(getPackageManager().getDefaultActivityIcon());
            }
        } else {
            musicTitleTv.setText("Nada tocando");
            musicArtistTv.setText(app != null ? app : "Qualquer player aparece aqui");
            musicIconIv.setImageDrawable(resolveAppIcon(
                    new String[]{"com.spotify.music"}, "spotify"));
            if (musicIconIv.getDrawable() == null) {
                musicIconIv.setImageDrawable(getPackageManager().getDefaultActivityIcon());
            }
        }
    }

    private TextView mediaBtn(String glyph, final int keyCode) {
        TextView b = tv(glyph, 19, onSurfaceColor(), true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(px(6), px(10), px(6), px(10));
        b.setClickable(true);
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (MediaListenerService.transport(keyCode)) return;
                AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
                if (am != null) {
                    am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, keyCode));
                    am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, keyCode));
                }
            }
        });
        return b;
    }

    // ---------- views customizadas do cockpit ----------
    class TachView extends View {
        private float displayRpm = 0f;
        private float displaySpeed = 0f;
        private long lastFrameMs = 0L;

        TachView(Context c) { super(c); }

        @Override protected void onDraw(Canvas canvas) {
            long nowMs = SystemClock.elapsedRealtime();
            float dt = lastFrameMs == 0L ? 0.016f : Math.min(0.1f, Math.max(0.001f, (nowMs - lastFrameMs) / 1000f));
            lastFrameMs = nowMs;
            boolean needNextFrame = false;
            float targetRpm = (float) Math.max(0, Math.min(8000, tel.rpm));
            float diff = targetRpm - displayRpm;
            if (Math.abs(diff) > 4f) {
                float alpha = 1f - (float) Math.exp(-dt * 18.0);
                displayRpm += diff * alpha;
                needNextFrame = true;
            } else {
                displayRpm = targetRpm;
            }

            boolean live = tel.connected || tel.demo;
            boolean gpsActive = !live && !Double.isNaN(gpsSpeedKmh)
                    && (SystemClock.elapsedRealtime() - gpsSpeedMs) < 10000;
            float targetSpeed = (float) (live ? tel.speed : (gpsActive ? gpsSpeedKmh : 0));
            float sDiff = targetSpeed - displaySpeed;
            if (Math.abs(sDiff) > 0.25f) {
                float sAlpha = 1f - (float) Math.exp(-dt * 16.0);
                displaySpeed += sDiff * sAlpha;
                needNextFrame = true;
            } else {
                displaySpeed = targetSpeed;
            }
            if (needNextFrame) postInvalidateOnAnimation();

            float w = getWidth(), h = getHeight();
            float cx = w / 2f, cy = h * 0.58f;
            float radius = Math.min(w * 0.36f, h * 0.54f);
            float stroke = px(17);
            RectF arc = new RectF(cx - radius, cy - radius, cx + radius, cy + radius);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(stroke);

            // Trilha 0..8 (210° de varredura, de 195° a -15°)
            paint.setColor(lightTheme() ? Color.argb(115, 204, 195, 215) : Color.argb(64, 149, 141, 161));
            canvas.drawArc(arc, 165, 210, false, paint);
            // Faixa final 6..8 (redline) sempre em vermelho calibrado
            int redlineColor = lightTheme() ? Color.rgb(184, 41, 61) : Color.rgb(215, 62, 78);
            paint.setColor(lightTheme() ? Color.argb(82, 200, 48, 60) : Color.argb(96, 224, 72, 84));
            canvas.drawArc(arc, 165 + 210f * 6 / 8, 210f * 2 / 8, false, paint);
            // Arco ativo 0 -> rpm/1000 na cor de destaque (suavizado 60 fps)
            double rpmK = Math.max(0, Math.min(8, displayRpm / 1000.0));
            if (rpmK > 0.02) {
                paint.setShader(new LinearGradient(cx - radius, cy, cx + radius, cy - radius,
                        primaryColor(), secondaryColor(), Shader.TileMode.CLAMP));
                canvas.drawArc(arc, 165, (float) (210 * rpmK / 8), false, paint);
                paint.setShader(null);
            }
            // Números 0..8 (6..8 em vermelho)
            paint.setStyle(Paint.Style.FILL);
            paint.setTextSize(px(21));
            paint.setTypeface(displayTypeface(true));
            paint.setTextAlign(Paint.Align.CENTER);
            for (int i = 0; i <= 8; i++) {
                paint.setColor(i >= 6 ? redlineColor : onSurfaceColor());
                double angle = Math.toRadians(165 + 210.0 * i / 8);
                float nx = cx + (float) Math.cos(angle) * (radius - px(38));
                float ny = cy + (float) Math.sin(angle) * (radius - px(38)) + px(7);
                canvas.drawText(String.valueOf(i), nx, ny, paint);
            }
            paint.setColor(mutedColor());
            paint.setTextSize(px(14));
            paint.setTypeface(bodyTypeface(false));
            canvas.drawText("1/MIN x 1000", cx, cy - radius * 0.60f, paint);

            double shownSpeed = displaySpeed;
            int speedLimit = prefs.getInt("speed_limit_kmh", 0);
            boolean overSpeed = speedLimit > 0 && (live || gpsActive) && targetSpeed > speedLimit;
            // Shift Light (EC5 manual): 0=off, 1=eco 2800rpm, 2=sport 5800rpm
            int shiftMode = prefs.getInt("shift_light_mode", 0);
            if (live && shiftMode > 0) {
                int shiftRpm = shiftMode == 1 ? 2800 : 5800;
                if (tel.rpm >= shiftRpm) {
                    paint.setColor(shiftMode == 1 ? successColor() : Color.rgb(210, 48, 60));
                    paint.setTextSize(px(13));
                    paint.setTypeface(bodyTypeface(true));
                    canvas.drawText("▲ MARCHA", cx, cy - radius * 0.72f, paint);
                }
            }
            paint.setColor(overSpeed ? Color.rgb(210, 48, 60) : onSurfaceColor());
            paint.setTextSize(px(76));
            paint.setTypeface(displayTypeface(true));
            canvas.drawText((live || gpsActive) ? fmt(shownSpeed, 0) : "0", cx, cy - radius * 0.16f, paint);
            paint.setTextSize(px(19));
            paint.setColor(overSpeed ? Color.rgb(210, 48, 60) : mutedColor());
            String unitTxt = overSpeed
                    ? "LIMITE " + speedLimit + " km/h"
                    : (gpsActive ? "km/h · GPS" : "km/h");
            canvas.drawText(unitTxt, cx, cy + radius * 0.02f, paint);

            String badge = engineName().split(" ")[0] + " · "
                    + (prefs.getBoolean("fuel_ethanol", true) ? "ETANOL" : "GASOLINA");
            paint.setTextSize(px(15));
            paint.setTypeface(bodyTypeface(true));
            float badgeW = paint.measureText(badge) + px(28);
            RectF badgeRect = new RectF(cx - badgeW / 2, cy + radius * 0.04f,
                    cx + badgeW / 2, cy + radius * 0.04f + px(30));
            paint.setColor(surfaceVariantColor());
            canvas.drawRoundRect(badgeRect, px(15), px(15), paint);
            paint.setColor(primaryColor());
            canvas.drawText(badge, cx, badgeRect.centerY() + px(5), paint);
        }
    }

    class MiniChartView extends View {
        MiniChartView(Context c) { super(c); }
        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
            grid.setColor(outlineVariantColor());
            grid.setStrokeWidth(1);
            for (int i = 1; i < 4; i++) canvas.drawLine(0, h * i / 4, w, h * i / 4, grid);
            List<Double> data;
            synchronized (graph) { data = new ArrayList<Double>(graph); }
            if (data.size() < 2) {
                Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
                t.setColor(mutedColor());
                t.setTextSize(px(14));
                t.setTypeface(bodyTypeface(false));
                canvas.drawText("Gráfico aparece com o OBD2 conectado", px(2), h / 2, t);
                return;
            }
            double max = 12;
            for (double v : data) max = Math.max(max, v);
            Path line = new Path();
            Path fill = new Path();
            float lastX = 0, lastY = 0;
            for (int i = 0; i < data.size(); i++) {
                float x = w * i / (float) (data.size() - 1);
                float y = h - (float) (Math.min(data.get(i), max) / max) * (h - px(14)) - px(4);
                if (i == 0) { line.moveTo(x, y); fill.moveTo(x, h); fill.lineTo(x, y); }
                else { line.lineTo(x, y); fill.lineTo(x, y); }
                lastX = x; lastY = y;
            }
            fill.lineTo(w, h);
            fill.close();
            Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            fillPaint.setShader(new LinearGradient(0, 0, 0, h,
                    withAlpha(secondaryColor(), 56), withAlpha(secondaryColor(), 0), Shader.TileMode.CLAMP));
            canvas.drawPath(fill, fillPaint);
            Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeWidth(px(3));
            linePaint.setStrokeCap(Paint.Cap.ROUND);
            linePaint.setColor(secondaryColor());
            canvas.drawPath(line, linePaint);
            Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
            dot.setColor(secondaryColor());
            canvas.drawCircle(lastX, lastY, px(6), dot);
        }
    }

    class BarView extends View {
        float fraction = 0;
        int barColor = 0;
        BarView(Context c) { super(c); }
        @Override protected void onDraw(Canvas canvas) {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(surfaceVariantColor());
            canvas.drawRoundRect(new RectF(0, 0, getWidth(), getHeight()),
                    getHeight() / 2f, getHeight() / 2f, p);
            float f = Math.max(0, Math.min(1, fraction));
            if (f > 0) {
                p.setColor(barColor != 0 ? barColor : primaryColor());
                canvas.drawRoundRect(new RectF(0, 0, getWidth() * f, getHeight()),
                        getHeight() / 2f, getHeight() / 2f, p);
            }
        }
    }


    private void addDockItem(LinearLayout dock, final String label, String glyph, int color,
                             final String[] packages, final String searchTerm) {
        LinearLayout item = row();
        item.setGravity(Gravity.CENTER);
        item.setPadding(px(4), px(6), px(4), px(6));
        item.setClickable(true);

        boolean internal = searchTerm != null && searchTerm.startsWith("__");
        Drawable appIcon = internal ? null : resolveAppIcon(packages, searchTerm);
        if (!internal) {
            // Ícone padrão do próprio app, sem redesenhar nada.
            if (appIcon == null) appIcon = getPackageManager().getDefaultActivityIcon();
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(appIcon);
            item.addView(iv, new LinearLayout.LayoutParams(px(30), px(30)));
        } else {
            int iconRes = "__obd__".equals(searchTerm) ? R.drawable.ic_plug
                    : "__apps__".equals(searchTerm) ? R.drawable.ic_apps
                    : R.drawable.ic_gear;
            LinearLayout g = row();
            g.setGravity(Gravity.CENTER);
            g.setBackground(cardBg(color, 0, 9));
            g.addView(iconView(iconRes, Color.WHITE, 20));
            item.addView(g, new LinearLayout.LayoutParams(px(30), px(30)));
        }
        TextView lt = tv(label, 16, onSurfaceColor(), true);
        lt.setGravity(Gravity.CENTER);
        lt.setPadding(px(7), 0, 0, 0);
        item.addView(lt);

        item.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if ("__obd__".equals(searchTerm)) showObd();
                else if ("__apps__".equals(searchTerm)) showDrawer();
                else if ("__settings__".equals(searchTerm)) {
                    showSettings();
                } else if ("bluetooth".equals(searchTerm)) {
                    if (!launchBySearch(new String[]{"bluetooth"})) {
                        try { startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); }
                        catch (Exception e) { toast("Bluetooth não encontrado"); }
                    }
                } else {
                    launchPackageOrSearch(packages, searchTerm);
                }
            }
        });
        dock.addView(item, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
    }

    /** Ícone padrão do app: por pacote conhecido ou procurando pelo nome. */
    private Drawable resolveAppIcon(String[] packages, String searchTerm) {
        if (packages != null) {
            for (String p : packages) {
                try { return getPackageManager().getApplicationIcon(p); }
                catch (Exception ignored) { }
            }
        }
        if (searchTerm != null) {
            for (ResolveInfo ri : launcherApps()) {
                String label = ri.loadLabel(getPackageManager()).toString().toLowerCase(Locale.ROOT);
                String pkg = ri.activityInfo.packageName.toLowerCase(Locale.ROOT);
                if (label.contains(searchTerm) || pkg.contains(searchTerm)) {
                    try { return ri.loadIcon(getPackageManager()); }
                    catch (Exception ignored) { }
                }
            }
        }
        return null;
    }

    // ---------- lançar apps ----------
    private void launchPackageOrSearch(String[] packages, String searchTerm) {
        if (packages != null) {
            for (String p : packages) {
                Intent i = getPackageManager().getLaunchIntentForPackage(p);
                if (i != null) { startActivity(i); recordLaunch(p); return; }
            }
        }
        if (searchTerm != null && launchBySearch(new String[]{searchTerm})) return;
        toast("App não encontrado nesta central");
    }

    private boolean launchBySearch(String[] terms) {
        List<ResolveInfo> apps = launcherApps();
        for (ResolveInfo ri : apps) {
            String label = ri.loadLabel(getPackageManager()).toString().toLowerCase(Locale.ROOT);
            String pkg = ri.activityInfo.packageName.toLowerCase(Locale.ROOT);
            for (String term : terms) {
                if (label.contains(term) || pkg.contains(term)) {
                    Intent i = new Intent(Intent.ACTION_MAIN);
                    i.setComponent(new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name));
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    try { startActivity(i); recordLaunch(ri.activityInfo.packageName); return true; } catch (Exception ignored) { }
                }
            }
        }
        return false;
    }

    // ---------- apps recentes (lado esquerdo do dock) ----------
    private void recordLaunch(String pkg) {
        if (pkg == null || pkg.equals(getPackageName())) return;
        List<String> recent = new ArrayList<>();
        recent.add(pkg);
        for (String old : prefs.getString("recent_apps", "").split(",")) {
            if (!old.isEmpty() && !recent.contains(old) && recent.size() < 8) recent.add(old);
        }
        StringBuilder sb = new StringBuilder();
        for (String r : recent) { if (sb.length() > 0) sb.append(","); sb.append(r); }
        prefs.edit().putString("recent_apps", sb.toString()).apply();
    }

    private boolean usageAccessGranted() {
        try {
            AppOpsManager ops = (AppOpsManager) getSystemService(APP_OPS_SERVICE);
            int mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(), getPackageName());
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (Exception e) { return false; }
    }

    /** 4 apps mais recentes: uso do sistema (se autorizado), senão o que foi
     *  aberto pelo próprio launcher; completa com os padrões. */
    private List<String[]> recentDockApps() {
        List<String> pkgs = new ArrayList<>();
        // 1. Apps fixados pelo usuário (toque longo na pill do footer)
        for (String pkg : prefs.getString("pinned_apps", "").split(",")) {
            if (pkg.isEmpty() || pkgs.contains(pkg)) continue;
            if (getPackageManager().getLaunchIntentForPackage(pkg) == null) continue;
            pkgs.add(pkg);
            if (pkgs.size() >= 4) break;
        }
        // 2. Recentes do sistema (UsageStats) se autorizado
        if (pkgs.size() < 4 && usageAccessGranted()) {
            try {
                UsageStatsManager usm = (UsageStatsManager) getSystemService(USAGE_STATS_SERVICE);
                long now = System.currentTimeMillis();
                List<UsageStats> stats = usm.queryUsageStats(
                        UsageStatsManager.INTERVAL_DAILY, now - 7L * 24 * 3600 * 1000, now);
                Collections.sort(stats, new Comparator<UsageStats>() {
                    @Override public int compare(UsageStats a, UsageStats b) {
                        return Long.compare(b.getLastTimeUsed(), a.getLastTimeUsed());
                    }
                });
                for (UsageStats st : stats) {
                    String pkg = st.getPackageName();
                    if (st.getLastTimeUsed() <= 0 || pkg.equals(getPackageName())) continue;
                    if (getPackageManager().getLaunchIntentForPackage(pkg) == null) continue;
                    if (!pkgs.contains(pkg)) pkgs.add(pkg);
                    if (pkgs.size() >= 4) break;
                }
            } catch (Exception ignored) { }
        }
        if (pkgs.size() < 4) {
            for (String pkg : prefs.getString("recent_apps", "").split(",")) {
                if (pkg.isEmpty() || pkgs.contains(pkg)) continue;
                if (getPackageManager().getLaunchIntentForPackage(pkg) == null) continue;
                pkgs.add(pkg);
                if (pkgs.size() >= 4) break;
            }
        }
        String[][] defaults = {
                {"Maps", "com.google.android.apps.maps"},
                {"Waze", "com.waze"},
                {"Spotify", "com.spotify.music"},
                {"CarPlay", "cn.com.zjinnova.zlink"}};
        List<String[]> out = new ArrayList<>();
        for (String pkg : pkgs) {
            String label = pkg;
            try {
                label = getPackageManager().getApplicationLabel(
                        getPackageManager().getApplicationInfo(pkg, 0)).toString();
            } catch (Exception ignored) { }
            if (label.length() > 10) label = label.substring(0, 10);
            out.add(new String[]{label, pkg});
        }
        for (String[] d : defaults) {
            if (out.size() >= 4) break;
            boolean present = false;
            for (String[] o : out) if (o[1].equals(d[1])) present = true;
            if (!present) out.add(d);
        }
        return out;
    }

    private List<ResolveInfo> launcherApps() {
        Intent main = new Intent(Intent.ACTION_MAIN, null);
        main.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> apps = getPackageManager().queryIntentActivities(main, 0);
        Collections.sort(apps, new Comparator<ResolveInfo>() {
            @Override public int compare(ResolveInfo a, ResolveInfo b) {
                return a.loadLabel(getPackageManager()).toString()
                        .compareToIgnoreCase(b.loadLabel(getPackageManager()).toString());
            }
        });
        return apps;
    }

    // ---------- gaveta de apps ----------
    private boolean isHiddenApp(String pkg) {
        if (pkg == null || pkg.isEmpty()) return false;
        for (String p : prefs.getString("hidden_apps", "").split(",")) {
            if (pkg.equals(p)) return true;
        }
        return false;
    }

    private void toggleHideApp(String pkg, String label) {
        List<String> hidden = new ArrayList<String>();
        for (String p : prefs.getString("hidden_apps", "").split(",")) {
            if (!p.isEmpty() && !hidden.contains(p)) hidden.add(p);
        }
        if (hidden.contains(pkg)) {
            hidden.remove(pkg);
            toast("Exibindo novamente: " + label);
        } else {
            hidden.add(pkg);
            toast("Ocultado da gaveta: " + label);
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < hidden.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(hidden.get(i));
        }
        prefs.edit().putString("hidden_apps", sb.toString()).apply();
        refreshDrawer();
    }

    private View buildDrawer() {
        LinearLayout frame = col();
        frame.setBackgroundColor(bgColor());
        frame.setPadding(px(30), px(20), px(30), px(18));

        LinearLayout rightTools = row();
        rightTools.setGravity(Gravity.CENTER_VERTICAL);
        EditText search = new EditText(this);
        search.setHint("Buscar app…");
        search.setSingleLine(true);
        search.setTextColor(onSurfaceColor());
        search.setHintTextColor(mutedColor());
        search.setTextSize(TypedValue.COMPLEX_UNIT_PX, 16 * u);
        search.setPadding(px(16), px(8), px(16), px(8));
        search.setBackground(cardBg(surfaceColor(), outlineVariantColor(), 999));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                drawerQuery = s == null ? "" : s.toString().trim().toLowerCase(Locale.ROOT);
                refreshDrawer();
            }
            @Override public void afterTextChanged(Editable s) { }
        });
        rightTools.addView(search, new LinearLayout.LayoutParams(px(240), px(44)));
        rightTools.addView(spacer(10, 1));
        final TextView hiddenBtn = chipButton(showHiddenApps ? "Ver normais" : "Ocultos", null);
        hiddenBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showHiddenApps = !showHiddenApps;
                hiddenBtn.setText(showHiddenApps ? "Ver normais" : "Ocultos");
                refreshDrawer();
            }
        });
        rightTools.addView(hiddenBtn);

        frame.addView(screenHeader("208 LAUNCHER", "Aplicativos", rightTools));
        frame.addView(spacer(1, 14));

        drawerGrid = new GridView(this);
        drawerGrid.setNumColumns(6);
        drawerGrid.setVerticalSpacing(px(14));
        drawerGrid.setHorizontalSpacing(px(14));
        frame.addView(drawerGrid, lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        return frame;
    }

    private void refreshDrawer() {
        List<ResolveInfo> all = launcherApps();
        final List<ResolveInfo> apps = new ArrayList<ResolveInfo>();
        for (ResolveInfo ri : all) {
            String pkg = ri.activityInfo.packageName;
            boolean hid = isHiddenApp(pkg);
            if (!showHiddenApps && hid) continue;
            if (showHiddenApps && !hid) continue;
            if (!drawerQuery.isEmpty()) {
                String lbl = ri.loadLabel(getPackageManager()).toString().toLowerCase(Locale.ROOT);
                if (!lbl.contains(drawerQuery) && !pkg.toLowerCase(Locale.ROOT).contains(drawerQuery)) continue;
            }
            apps.add(ri);
        }
        drawerGrid.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return apps.size(); }
            @Override public Object getItem(int i) { return apps.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View convert, ViewGroup parent) {
                ResolveInfo ri = apps.get(i);
                LinearLayout item = col();
                item.setGravity(Gravity.CENTER);
                item.setPadding(px(6), px(14), px(6), px(12));
                item.setBackground(rippleBg(surfaceColor(), outlineVariantColor(), 20));
                item.setElevation(px(2));
                ImageView iv = new ImageView(MainActivity.this);
                iv.setImageDrawable(ri.loadIcon(getPackageManager()));
                item.addView(iv, new LinearLayout.LayoutParams(px(58), px(58)));
                final String label = ri.loadLabel(getPackageManager()).toString();
                TextView lt = tv(label, 14, onSurfaceColor(), true);
                lt.setGravity(Gravity.CENTER);
                lt.setMaxLines(1);
                lt.setPadding(0, px(5), 0, 0);
                item.addView(lt);
                final String pkg = ri.activityInfo.packageName;
                final String cls = ri.activityInfo.name;
                item.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        Intent intent = new Intent(Intent.ACTION_MAIN);
                        intent.setComponent(new ComponentName(pkg, cls));
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        try { startActivity(intent); recordLaunch(pkg); } catch (Exception e) { toast("Não abriu o app"); }
                    }
                });
                item.setOnLongClickListener(new View.OnLongClickListener() {
                    @Override public boolean onLongClick(View v) {
                        toggleHideApp(pkg, label);
                        return true;
                    }
                });
                return item;
            }
        });
    }

    // ---------- navegação entre telas ----------
    private void showHome() {
        currentScreenName = "home";
        // Reconstrói pra dock refletir os apps recentes.
        root.removeView(homeView);
        homeView = buildHome();
        root.addView(homeView, 0);
        refreshUi();
        homeView.setVisibility(View.VISIBLE);
        obdView.setVisibility(View.GONE);
        drawerView.setVisibility(View.GONE);
        settingsView.setVisibility(View.GONE);
        if (remoteView != null) remoteView.setVisibility(View.GONE);
        immersive();
        pushRemoteStateIfChanged(false);
    }

    private void showSettings() {
        currentScreenName = "settings";
        // Reconstrói pra refletir valores atuais das preferências.
        root.removeView(settingsView);
        settingsView = buildSettings();
        root.addView(settingsView);
        homeView.setVisibility(View.GONE);
        obdView.setVisibility(View.GONE);
        drawerView.setVisibility(View.GONE);
        settingsView.setVisibility(View.VISIBLE);
        if (remoteView != null) remoteView.setVisibility(View.GONE);
        immersive();
        pushRemoteStateIfChanged(false);
    }

    private void showObd() {
        currentScreenName = "obd";
        homeView.setVisibility(View.GONE);
        obdView.setVisibility(View.VISIBLE);
        drawerView.setVisibility(View.GONE);
        settingsView.setVisibility(View.GONE);
        if (remoteView != null) remoteView.setVisibility(View.GONE);
        immersive();
        pushRemoteStateIfChanged(false);
    }

    private void showDrawer() {
        currentScreenName = "apps";
        refreshDrawer();
        homeView.setVisibility(View.GONE);
        obdView.setVisibility(View.GONE);
        drawerView.setVisibility(View.VISIBLE);
        settingsView.setVisibility(View.GONE);
        if (remoteView != null) remoteView.setVisibility(View.GONE);
        immersive();
        pushRemoteStateIfChanged(false);
    }

    private void showRemote() {
        currentScreenName = "remote";
        refreshWifiAddressNow();
        if (remoteView != null) root.removeView(remoteView);
        remoteView = buildRemote();
        root.addView(remoteView);
        homeView.setVisibility(View.GONE);
        obdView.setVisibility(View.GONE);
        drawerView.setVisibility(View.GONE);
        settingsView.setVisibility(View.GONE);
        remoteView.setVisibility(View.VISIBLE);
        immersive();
        pushRemoteStateIfChanged(false);
    }

    // ---------- tela OBD / computador de bordo ----------
    private View buildObd() {
        LinearLayout frame = col();
        frame.setBackgroundColor(bgColor());
        frame.setPadding(px(30), px(20), px(30), px(18));

        obdStatusTv = tv("○ Desconectado", 16, mutedColor(), true);
        obdStatusTv.setPadding(px(18), px(11), px(18), px(11));
        obdStatusTv.setBackground(cardBg(surfaceColor(), outlineVariantColor(), 999));
        obdStatusTv.setElevation(px(2));
        frame.addView(screenHeader("COMPUTADOR DE BORDO · OBD2", "Consumo e motor", obdStatusTv));
        frame.addView(spacer(1, 14));

        HorizontalScrollView actionsScroll = new HorizontalScrollView(this);
        actionsScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout actions = row();
        actions.addView(chipButton("Conectar OBD2", new View.OnClickListener() {
            @Override public void onClick(View v) { pickObdDevice(); }
        }));
        actions.addView(spacer(10, 1));
        actions.addView(chipButton("Modo demo", new View.OnClickListener() {
            @Override public void onClick(View v) { toggleDemo(); }
        }));
        actions.addView(spacer(10, 1));
        actions.addView(chipButton("Desconectar", new View.OnClickListener() {
            @Override public void onClick(View v) { disconnectObd("OBD2 desconectado"); }
        }));
        actions.addView(spacer(10, 1));
        fuelBtnTv = chipButton("", new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean ethanol = !prefs.getBoolean("fuel_ethanol", true);
                prefs.edit().putBoolean("fuel_ethanol", ethanol).apply();
                updateFuelButton();
            }
        });
        actions.addView(fuelBtnTv);
        actions.addView(spacer(10, 1));
        actions.addView(chipButton("Zerar viagem", new View.OnClickListener() {
            @Override public void onClick(View v) { confirmResetTrip(); }
        }));
        actions.addView(spacer(10, 1));
        actions.addView(chipButton("Abasteci", new View.OnClickListener() {
            @Override public void onClick(View v) { confirmResetRefuel(); }
        }));
        actions.addView(spacer(10, 1));
        actions.addView(chipButton("Histórico", new View.OnClickListener() {
            @Override public void onClick(View v) { showTripHistory(); }
        }));
        actions.addView(spacer(10, 1));
        actions.addView(chipButton("Etanol × Gas", new View.OnClickListener() {
            @Override public void onClick(View v) { showFuelAdviceDialog(); }
        }));
        actions.addView(spacer(10, 1));
        actions.addView(chipButton("Manutenção", new View.OnClickListener() {
            @Override public void onClick(View v) { showMaintenanceDialog(); }
        }));
        actions.addView(spacer(10, 1));
        actions.addView(chipButton("Ler falhas", new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (tel.connected) { wantDtc = true; toast("Lendo falhas…"); }
                else toast("Conecte o OBD2 primeiro");
            }
        }));
        actionsScroll.addView(actions);
        frame.addView(actionsScroll);
        frame.addView(spacer(1, 14));

        LinearLayout cards = row();
        // Instantâneo + gráfico
        LinearLayout instant = obdCard();
        instant.addView(sectionLabel("⌖  CONSUMO INSTANTÂNEO"));
        instant.addView(homeDivider());
        LinearLayout irow = row();
        irow.setGravity(Gravity.BOTTOM);
        obdInstantTv = tvDisplay("--", 64, onSurfaceColor(), true);
        obdInstantUnitTv = tv(" km/L", 22, primaryColor(), true);
        obdInstantUnitTv.setPadding(0, 0, 0, px(10));
        irow.addView(obdInstantTv);
        irow.addView(obdInstantUnitTv);
        instant.addView(irow);
        graphView = new GraphView(this);
        instant.addView(graphView, lp(ViewGroup.LayoutParams.MATCH_PARENT, px(120), 0));
        instant.addView(homeDivider());
        instant.addView(tv("Estimativa por MAP/MAF — calibre abaixo se divergir da bomba.",
                13, mutedColor(), false));
        cards.addView(instant, lp(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.25f));
        cards.addView(spacer(14, 1));

        // Viagem
        LinearLayout trip = obdCard();
        trip.addView(sectionLabel("VIAGEM ATUAL"));
        trip.addView(homeDivider());
        LinearLayout trow = row();
        trow.setGravity(Gravity.BOTTOM);
        obdTripAvgTv = tvDisplay("--", 64, onSurfaceColor(), true);
        TextView tu = tv(" km/L média", 20, primaryColor(), true);
        tu.setPadding(0, 0, 0, px(10));
        trow.addView(obdTripAvgTv);
        trow.addView(tu);
        trip.addView(trow);
        ScrollView tripScroll = new ScrollView(this);
        tripScroll.setVerticalScrollBarEnabled(false);
        LinearLayout tripMetrics = col();
        String[] tripLabels = {"Distância", "Combustível", "Tempo", "Vel. média",
                "Custo/km*", "Autonomia est.", "Desde abastec."};
        for (int i = 0; i < tripLabels.length; i++) {
            tripMetrics.addView(metricRow(tripLabels[i], obdTripValueTvs, i, i < tripLabels.length - 1));
        }
        tripScroll.addView(tripMetrics);
        trip.addView(tripScroll, lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        cards.addView(trip, lp(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        cards.addView(spacer(14, 1));

        // Motor
        LinearLayout engine = obdCard();
        engineTitleTv = sectionLabel("MOTOR · " + engineName());
        engine.addView(engineTitleTv);
        engine.addView(homeDivider());
        ScrollView engScroll = new ScrollView(this);
        engScroll.setVerticalScrollBarEnabled(false);
        LinearLayout engMetrics = col();
        String[] engineLabels = {"Rotação", "Temperatura", "Admissão", "Carga", "MAP",
                "Óleo", "Ambiente", "Avanço", "Trim curto/longo", "Bateria", "Tanque"};
        for (int i = 0; i < engineLabels.length; i++) {
            engMetrics.addView(metricRow(engineLabels[i], obdEngineValueTvs, i, i < engineLabels.length - 1));
        }
        engScroll.addView(engMetrics);
        engine.addView(engScroll, lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        cards.addView(engine, lp(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        frame.addView(cards, lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        frame.addView(spacer(1, 12));
        LinearLayout bottom = row();
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        bottom.setPadding(px(20), px(10), px(14), px(10));
        bottom.setBackground(cardBg(surfaceColor(), outlineVariantColor(), 16));
        bottom.setElevation(px(2));
        obdStripTv = tv("", 17, mutedColor(), true);
        bottom.addView(obdStripTv, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        bottom.addView(tv("Calibração consumo  ", 15, mutedColor(), false));
        bottom.addView(chipButton("−", new View.OnClickListener() {
            @Override public void onClick(View v) { adjustCalibration(-0.05f); }
        }));
        calibTv = tv("", 17, onSurfaceColor(), true);
        calibTv.setPadding(px(10), 0, px(10), 0);
        bottom.addView(calibTv);
        bottom.addView(chipButton("+", new View.OnClickListener() {
            @Override public void onClick(View v) { adjustCalibration(0.05f); }
        }));
        frame.addView(bottom);

        frame.addView(spacer(1, 8));
        LinearLayout btLab = col();
        btLab.setPadding(px(14), px(8), px(14), px(8));
        btLab.setBackground(cardBg(surfaceColor(), outlineVariantColor(), 16));
        btLab.setElevation(px(2));
        LinearLayout btHeader = row();
        btHeader.setGravity(Gravity.CENTER_VERTICAL);
        btHeader.addView(sectionLabel("CONEXÃO DIRETA BLUETOOTH (BYPASS ESSGOO)"),
                lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        btTestTargetTv = tv("", 13, mutedColor(), true);
        btHeader.addView(btTestTargetTv);
        btLab.addView(btHeader);
        btLab.addView(spacer(1, 6));
        HorizontalScrollView btScroll = new HorizontalScrollView(this);
        btScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout btBtns = row();
        btBtns.addView(chipButton("Buscar OBDII", new View.OnClickListener() {
            @Override public void onClick(View v) { startObdDiscovery(); }
        }));
        btBtns.addView(spacer(8, 1));
        btBtns.addView(chipButton("1. Inseguro UUID", new View.OnClickListener() {
            @Override public void onClick(View v) { runBtMethod("spp_insecure"); }
        }));
        btBtns.addView(spacer(8, 1));
        btBtns.addView(chipButton("2. Inseguro Ch1", new View.OnClickListener() {
            @Override public void onClick(View v) { runBtMethod("spp_insecure_ch1"); }
        }));
        btBtns.addView(spacer(8, 1));
        btBtns.addView(chipButton("3. Parear 1234", new View.OnClickListener() {
            @Override public void onClick(View v) { forcePairWithPin("1234"); }
        }));
        btBtns.addView(spacer(8, 1));
        btBtns.addView(chipButton("4. Parear 0000", new View.OnClickListener() {
            @Override public void onClick(View v) { forcePairWithPin("0000"); }
        }));
        btBtns.addView(spacer(8, 1));
        btBtns.addView(chipButton("5. SPP Ch1", new View.OnClickListener() {
            @Override public void onClick(View v) { runBtMethod("spp_ch1"); }
        }));
        btBtns.addView(spacer(8, 1));
        btBtns.addView(chipButton("6. BLE GATT", new View.OnClickListener() {
            @Override public void onClick(View v) { runBtMethod("ble"); }
        }));
        btBtns.addView(spacer(8, 1));
        btBtns.addView(chipButton("7. Tentar Todos", new View.OnClickListener() {
            @Override public void onClick(View v) { tryAllBtMethods(); }
        }));
        btScroll.addView(btBtns);
        btLab.addView(btScroll);
        frame.addView(btLab);
        updateBtTargetLabel();

        updateFuelButton();
        updateCalibrationLabel();
        return frame;
    }

    private LinearLayout obdCard() {
        LinearLayout card = col();
        card.setPadding(px(20), px(16), px(20), px(16));
        card.setBackground(cardBg(surfaceColor(), outlineVariantColor(), 24));
        card.setElevation(px(3));
        return card;
    }

    private void updateFuelButton() {
        if (fuelBtnTv != null) {
            fuelBtnTv.setText(prefs.getBoolean("fuel_ethanol", true) ? "Combustível: Etanol" : "Combustível: Gasolina");
        }
    }

    private float calibration() { return prefs.getFloat("calibration", 1.0f); }

    private void adjustCalibration(float delta) {
        float c = Math.max(0.6f, Math.min(1.6f, calibration() + delta));
        prefs.edit().putFloat("calibration", c).apply();
        updateCalibrationLabel();
    }

    private void updateCalibrationLabel() {
        if (calibTv != null) calibTv.setText(fmt(calibration() * 100, 0) + "%");
    }

    private void confirmResetTrip() {
        new AlertDialog.Builder(this)
                .setTitle("Zerar viagem?")
                .setMessage("A viagem atual será arquivada no histórico e os contadores voltam a zero.")
                .setPositiveButton("Zerar", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        if (!tel.demo) {
                            TripStore.archiveTrip(prefs, realTrip.distanceKm, realTrip.fuelL,
                                    realTrip.timeMs, fuelPrice(), prefs.getBoolean("fuel_ethanol", true));
                        }
                        Trip t = tel.demo ? demoTrip : realTrip;
                        t.distanceKm = 0; t.fuelL = 0; t.timeMs = 0;
                        synchronized (graph) { graph.clear(); }
                        saveTrip();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    class GraphView extends View {
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint grid = new Paint();
        GraphView(Context c) {
            super(c);
            line.setColor(secondaryColor());
            line.setStrokeWidth(Math.max(2f, 3f * u));
            line.setStyle(Paint.Style.STROKE);
            grid.setColor(outlineVariantColor());
            grid.setStrokeWidth(1f);
        }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth(), h = getHeight();
            for (int i = 1; i < 4; i++) canvas.drawLine(0, h * i / 4f, w, h * i / 4f, grid);
            List<Double> copy;
            synchronized (graph) { copy = new ArrayList<Double>(graph); }
            if (copy.size() < 2) return;
            double max = 20;
            Path p = new Path();
            for (int i = 0; i < copy.size(); i++) {
                float x = w * i / (float) (copy.size() - 1);
                double v = Math.max(0, Math.min(max, copy.get(i)));
                float y = h - (float) (v / max) * (h - px(8)) - px(4);
                if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
            }
            Path fill = new Path(p);
            fill.lineTo(w, h);
            fill.lineTo(0, h);
            fill.close();
            Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            fillPaint.setShader(new LinearGradient(0, 0, 0, h,
                    withAlpha(secondaryColor(), 56), withAlpha(secondaryColor(), 0), Shader.TileMode.CLAMP));
            canvas.drawPath(fill, fillPaint);
            line.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawPath(p, line);
        }
    }

    // ---------- atualização de tela (1x/s) + demo ----------
    private final Runnable tickRunnable = new Runnable() {
        @Override public void run() {
            if (tel.demo) stepDemo();
            refreshUi();
            ui.postDelayed(this, 500);
        }
    };

    private void refreshUi() {
        Date now = new Date();
        clockTv.setText(new SimpleDateFormat(prefs.getBoolean("clock_24h", true) ? "HH:mm" : "h:mm",
                Locale.forLanguageTag("pt-BR")).format(now));
        if (brandTv != null) brandTv.setText(carName());
        maybeAutoBrightness();
        if (brightnessBtnTv != null) {
            brightnessBtnTv.setText(lightTheme() ? "Claro" : "Escuro");
        }
        if (brightnessIconIv != null) {
            brightnessIconIv.setImageResource(lightTheme() ? R.drawable.ic_sun : R.drawable.ic_moon);
            brightnessIconIv.setColorFilter(primaryColor());
        }
        refreshWeatherLabel();
        refreshNowPlaying();
        if (prefs.getBoolean("weather_enabled", true)
                && System.currentTimeMillis() - prefs.getLong("weather_updated", 0) > 30 * 60 * 1000L) {
            fetchWeather(false);
        }
        if (engineTitleTv != null) engineTitleTv.setText("MOTOR · " + engineName());
        String date = new SimpleDateFormat("EEE, d MMM", Locale.forLanguageTag("pt-BR")).format(now);
        dateTv.setText(date.substring(0, 1).toUpperCase(Locale.forLanguageTag("pt-BR")) + date.substring(1));

        Trip trip = tel.demo ? demoTrip : realTrip;
        boolean live = tel.connected || tel.demo;
        if (homeAvgTv != null) {
            homeAvgTv.setText(trip.avgKml() > 0 ? fmt(trip.avgKml(), 1) : "--");
            homeInstantTv.setText(live
                    ? (tel.speed >= 3 ? fmt(tel.instantKml, 1) + " km/L" : fmt(tel.fuelFlowLh, 1) + " L/h")
                    : "-- km/L");
            homeTripTv.setText(fmt(trip.distanceKm, 1) + " km");
            homeCostTv.setText(trip.avgKml() > 0 ? "R$ " + fmt(fuelPrice() / trip.avgKml(), 2) : "--");
            homeObdTagTv.setText(tel.demo ? "● Modo demo"
                    : (tel.connected ? "● OBD2 conectado" : "○ OBD2 desconectado"));
            homeObdTagTv.setTextColor(live ? successColor() : mutedColor());
            homeIndicatorsTv.setText(live ? "● OBD2" : "○ OBD2");
            if (homeFuelIconIv != null && homeFuelTopTv != null) {
                boolean hasFuel = !Double.isNaN(tel.fuelLevel);
                homeFuelIconIv.setVisibility(hasFuel ? View.VISIBLE : View.GONE);
                homeFuelTopTv.setVisibility(hasFuel ? View.VISIBLE : View.GONE);
                if (hasFuel) homeFuelTopTv.setText(fmt(tel.fuelLevel, 0) + "%");
            }
            homeLoadTv.setText(Double.isNaN(tel.load) ? "--%" : fmt(tel.load, 0) + "%");
            homeLoadRpmTv.setText(fmt(tel.rpm, 0) + " rpm");
            styleFuelPills();
            updateStatusRows();
            if (tachView != null) tachView.invalidate();
            if (miniChart != null) miniChart.invalidate();
        }

        obdStatusTv.setText(tel.demo ? "● DEMO" : (tel.connected ? "● Conectado" : "○ " + tel.status));
        obdStatusTv.setTextColor(tel.connected || tel.demo ? successColor() : mutedColor());

        if (live && tel.speed >= 3) {
            obdInstantTv.setText(fmt(tel.instantKml, 1));
            obdInstantUnitTv.setText(" km/L");
        } else if (live) {
            obdInstantTv.setText(fmt(tel.fuelFlowLh, 1));
            obdInstantUnitTv.setText(" L/h");
        } else {
            obdInstantTv.setText("--");
            obdInstantUnitTv.setText(" km/L");
        }
        obdTripAvgTv.setText(trip.avgKml() > 0 ? fmt(trip.avgKml(), 1) : "--");
        long mins = trip.timeMs / 60000;
        if (obdTripValueTvs[0] != null) {
            obdTripValueTvs[0].setText(fmt(trip.distanceKm, 1) + " km");
            obdTripValueTvs[1].setText(fmt(trip.fuelL, 2) + " L");
            obdTripValueTvs[2].setText((mins / 60) + "h "
                    + String.format(Locale.ROOT, "%02d", mins % 60) + "min");
            obdTripValueTvs[3].setText(fmt(trip.avgSpeed(), 0) + " km/h");
            obdTripValueTvs[4].setText(trip.avgKml() > 0
                    ? "R$ " + fmt(fuelPrice() / trip.avgKml(), 2) : "--");
            double rangeKm = TripStore.estimateRangeKm(tel.fuelLevel,
                    trip.avgKml() > 0 ? trip.avgKml() : refuelTrip.avgKml());
            obdTripValueTvs[5].setText(Double.isNaN(rangeKm) ? "--" : "~" + fmt(rangeKm, 0) + " km");
            obdTripValueTvs[6].setText(refuelTrip.distanceKm >= 0.1
                    ? fmt(refuelTrip.distanceKm, 0) + " km · " + fmt(refuelTrip.avgKml(), 1) + " km/L"
                    : "--");
        }
        if (highwayOverlay != null && highwayOverlay.getVisibility() == View.VISIBLE) {
            boolean gpsActive = !live && !Double.isNaN(gpsSpeedKmh)
                    && (SystemClock.elapsedRealtime() - gpsSpeedMs) < 10000;
            double sp = live ? tel.speed : (gpsActive ? gpsSpeedKmh : 0);
            int limit = prefs.getInt("speed_limit_kmh", 0);
            boolean over = limit > 0 && (live || gpsActive) && sp > limit;
            highwaySpeedTv.setText((live || gpsActive) ? fmt(sp, 0) : "0");
            highwaySpeedTv.setTextColor(over ? Color.rgb(232, 82, 92) : Color.argb(230, 232, 240, 255));
            highwayUnitTv.setText(over ? "LIMITE " + limit + " km/h" : (gpsActive ? "km/h · GPS" : "km/h"));
            highwayUnitTv.setTextColor(over ? Color.rgb(232, 82, 92) : Color.argb(140, 204, 195, 215));
            if (clockTv != null) highwayClockTv.setText(clockTv.getText());
        }
        if (obdEngineValueTvs[0] != null) {
            String[] engineValues = {
                    fmt(tel.rpm, 0) + " rpm", fmt(tel.coolant, 0) + " °C",
                    fmt(tel.intake, 0) + " °C", fmt(tel.load, 0) + " %",
                    fmt(tel.map, 0) + " kPa", fmt(tel.oilTemp, 0) + " °C",
                    fmt(tel.ambient, 0) + " °C", fmt(tel.timing, 0) + " °",
                    fmt(tel.trimShort, 0) + "/" + fmt(tel.trimLong, 0) + " %",
                    fmt(tel.voltage, 1) + " V", fmt(tel.fuelLevel, 0) + " %"};
            for (int i = 0; i < engineValues.length; i++) {
                obdEngineValueTvs[i].setText(engineValues[i]);
            }
        }
        obdStripTv.setText(live
                ? "Velocidade " + fmt(tel.speed, 0) + " km/h   ·   Vazão " + fmt(tel.fuelFlowLh, 1)
                        + " L/h   ·   " + (prefs.getBoolean("fuel_ethanol", true) ? "Etanol" : "Gasolina")
                        + (tel.rpmHz > 0.5 ? "   ·   " + fmt(tel.rpmHz, 1) + " Hz" : "")
                : "Pareie o adaptador ELM327 no Bluetooth da central e toque em Conectar OBD2.");
        if (graphView != null) graphView.invalidate();
        pushRemoteStateIfChanged(false);
    }

    private void updateStatusRows() {
        if (statusLabelTvs[0] == null) return;
        int warnAmber = Color.rgb(217, 119, 6);
        int alertRed = Color.rgb(210, 48, 60);
        String alertMsg = null;

        if (!Double.isNaN(tel.fuelLevel)) {
            int c = tel.fuelLevel < 15 ? alertRed : (tel.fuelLevel < 25 ? warnAmber : 0);
            if (tel.fuelLevel < 15) alertMsg = "RESERVA";
            setStatusRow(0, "TANQUE", fmt(tel.fuelLevel, 0) + " %", tel.fuelLevel / 100, c);
        } else {
            setStatusRow(0, "ADMISSÃO", fmt(tel.intake, 0) + " °C", (tel.intake + 10) / 80, 0);
        }
        int batColor = 0;
        if (!Double.isNaN(tel.voltage) && (tel.voltage < 11.8 || tel.voltage > 14.9)) {
            batColor = alertRed;
            alertMsg = "BATERIA";
        }
        setStatusRow(1, "BATERIA", fmt(tel.voltage, 1) + " V", (tel.voltage - 11) / 4, batColor);

        int engColor = 0;
        if (!Double.isNaN(tel.coolant)) {
            if (tel.coolant > 102) { engColor = alertRed; alertMsg = "MOTOR QUENTE"; }
            else if (tel.coolant > 96) { engColor = warnAmber; }
        }
        setStatusRow(2, "MOTOR", fmt(tel.coolant, 0) + " °C", tel.coolant / 130, engColor);

        if (!Double.isNaN(tel.oilTemp)) {
            int oilColor = tel.oilTemp > 120 ? alertRed : (tel.oilTemp > 110 ? warnAmber : 0);
            setStatusRow(3, "TEMP. ÓLEO", fmt(tel.oilTemp, 0) + " °C", tel.oilTemp / 150, oilColor);
        } else {
            setStatusRow(3, "MAP", fmt(tel.map, 0) + " kPa", tel.map / 120, 0);
        }
        if (!Double.isNaN(tel.milDistance) && tel.milDistance > 0 && alertMsg == null) {
            alertMsg = "INJEÇÃO (MIL)";
        }
        if (alertMsg == null) {
            String maintAlert = MaintenanceStore.urgentAlert(prefs);
            if (maintAlert != null) alertMsg = maintAlert;
        }
        if (homeIndicatorsTv != null) {
            if (alertMsg != null) {
                homeIndicatorsTv.setText("● ALERTA: " + alertMsg);
                homeIndicatorsTv.setTextColor(alertRed);
            } else {
                boolean live = tel.connected || tel.demo;
                homeIndicatorsTv.setText(live ? "● OBD2" : "○ OBD2");
                homeIndicatorsTv.setTextColor(live ? successColor() : mutedColor());
            }
        }
    }

    private void setStatusRow(int i, String label, String value, double fraction, int alertColor) {
        statusLabelTvs[i].setText(label);
        int icon = R.drawable.ic_gauge;
        if (label.contains("TANQUE")) icon = R.drawable.ic_fuel;
        else if (label.contains("BATERIA")) icon = R.drawable.ic_battery;
        else if (label.contains("MOTOR")) icon = R.drawable.ic_engine;
        else if (label.contains("ÓLEO")) icon = R.drawable.ic_oil;
        else if (label.contains("ADMISS")) icon = R.drawable.ic_thermometer;
        if (statusIconIvs[i] != null) {
            statusIconIvs[i].setImageResource(icon);
            statusIconIvs[i].setColorFilter(alertColor != 0 ? alertColor : primaryColor());
        }
        statusValueTvs[i].setText(value);
        statusValueTvs[i].setTextColor(alertColor != 0 ? alertColor : onSurfaceColor());
        statusBars[i].fraction = Double.isNaN(fraction) ? 0 : (float) fraction;
        statusBars[i].barColor = alertColor;
        statusBars[i].invalidate();
    }

    private double fuelPrice() {
        // Editável nas configurações; padrão = referência Campinas dez/2026.
        return prefs.getBoolean("fuel_ethanol", true)
                ? prefs.getFloat("price_ethanol", 4.25f)
                : prefs.getFloat("price_gasoline", 6.42f);
    }

    private String carName() {
        return prefs.getString("car_name", "PEUGEOT 208 GRIFFE");
    }

    private String engineName() {
        return prefs.getString("engine_name", "EC5 1.6 16V");
    }

    private int accentColor() {
        return prefs.getInt("accent", Color.rgb(124, 58, 237));
    }

    private void toggleDemo() {
        if (tel.demo) {
            tel.demo = false;
            tel.status = "OBD2 desconectado";
            tel.speed = 0; tel.rpm = 0; tel.fuelFlowLh = 0; tel.instantKml = 0;
        } else {
            disconnectObd("Modo demo");
            tel.demo = true;
            demoTrip.distanceKm = 0; demoTrip.fuelL = 0; demoTrip.timeMs = 0;
            synchronized (graph) { graph.clear(); }
            toast("Modo demo: dados simulados, sem adaptador");
        }
    }

    private void stepDemo() {
        demoPhase += 0.5;
        double t = demoPhase;
        tel.speed = Math.max(0, 58 + 34 * Math.sin(t / 9.0) + 8 * Math.sin(t / 2.7));
        tel.rpm = 950 + tel.speed * 38 + 250 * Math.sin(t / 3.1);
        tel.coolant = 91;
        tel.oilTemp = 98;
        tel.ambient = 27;
        tel.intake = 34;
        tel.load = 28 + 22 * Math.max(0, Math.sin(t / 9.0 + 0.6));
        tel.map = 42 + tel.load * 0.55;
        tel.throttle = tel.load * 0.8;
        tel.voltage = 14.1;
        tel.fuelLevel = 62;
        computeConsumption();
        integrate(demoTrip, 500);
        pushGraph();
    }

    // ---------- consumo estimado ----------
    /**
     * Vazão de combustível a partir do fluxo de ar.
     * EC5 é speed-density (MAP), então sem MAF estimamos o ar por MAP+RPM+cilindrada.
     * Etanol hidratado: AFR estequiométrico ~9,0 e densidade ~789 g/L.
     * Gasolina C (E27): AFR ~12,8 e densidade ~745 g/L.
     * É estimativa: o fator de calibração na tela corrige pro seu carro/bomba.
     */
    private void computeConsumption() {
        boolean ethanol = prefs.getBoolean("fuel_ethanol", true);
        double afr = ethanol ? 9.0 : 12.8;
        double densityGL = ethanol ? 789.0 : 745.0;
        double airGs;
        if (!Double.isNaN(tel.maf) && tel.maf > 0) {
            airGs = tel.maf;
        } else if (!Double.isNaN(tel.map) && tel.rpm > 0) {
            double iatK = (Double.isNaN(tel.intake) ? 35 : tel.intake) + 273.15;
            double airDensity = tel.map * 1000.0 / (287.0 * iatK); // kg/m3 no coletor
            double volFlow = 0.001598 * (tel.rpm / 2.0) / 60.0;    // m3/s (4 tempos, 1.598 L)
            double ve = 0.82;                                       // eficiência volumétrica vs. pressão do coletor
            airGs = airDensity * volFlow * ve * 1000.0;
        } else {
            tel.fuelFlowLh = 0;
            tel.instantKml = 0;
            return;
        }
        if (tel.rpm < 300) { // motor desligado / cut-off parado
            tel.fuelFlowLh = 0;
            tel.instantKml = 0;
            return;
        }
        double fuelGs = airGs / afr;
        tel.fuelFlowLh = fuelGs * 3600.0 / densityGL * calibration();
        tel.instantKml = tel.fuelFlowLh > 0.05 ? tel.speed / tel.fuelFlowLh : 0;
    }

    private void integrate(Trip trip, long dtMs) {
        if (dtMs <= 0 || dtMs > 5000) return;
        trip.distanceKm += tel.speed * dtMs / 3600000.0;
        trip.fuelL += tel.fuelFlowLh * dtMs / 3600000.0;
        if (tel.rpm > 300 || tel.speed > 0) trip.timeMs += dtMs;
    }

    private void pushGraph() {
        synchronized (graph) {
            graph.add(tel.speed >= 3 ? tel.instantKml : 0);
            while (graph.size() > 90) graph.remove(0);
        }
    }

    private void loadTrip() {
        realTrip.distanceKm = prefs.getFloat("trip_km", 0);
        realTrip.fuelL = prefs.getFloat("trip_l", 0);
        realTrip.timeMs = prefs.getLong("trip_ms", 0);
        refuelTrip.distanceKm = prefs.getFloat("refuel_km", 0);
        refuelTrip.fuelL = prefs.getFloat("refuel_l", 0);
        refuelTrip.timeMs = prefs.getLong("refuel_ms", 0);
    }

    private void saveTrip() {
        prefs.edit()
                .putFloat("trip_km", (float) realTrip.distanceKm)
                .putFloat("trip_l", (float) realTrip.fuelL)
                .putLong("trip_ms", realTrip.timeMs)
                .putFloat("refuel_km", (float) refuelTrip.distanceKm)
                .putFloat("refuel_l", (float) refuelTrip.fuelL)
                .putLong("refuel_ms", refuelTrip.timeMs)
                .apply();
    }

    // ---------- velocidade via GPS (fallback quando OBD2 desconectado) ----------
    private void startGpsSpeed() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) return;
        try {
            gpsManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
            if (gpsManager == null) return;
            gpsListener = new LocationListener() {
                @Override public void onLocationChanged(Location loc) {
                    if (loc != null && loc.hasSpeed()) {
                        double kmh = loc.getSpeed() * 3.6;
                        gpsSpeedKmh = kmh < 1.5 ? 0 : kmh;
                        gpsSpeedMs = SystemClock.elapsedRealtime();
                    }
                }
                @Override public void onStatusChanged(String provider, int status, Bundle extras) { }
                @Override public void onProviderEnabled(String provider) { }
                @Override public void onProviderDisabled(String provider) { }
            };
            if (gpsManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                gpsManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 1f, gpsListener);
            }
        } catch (Exception ignored) { }
    }

    private void stopGpsSpeed() {
        if (gpsManager != null && gpsListener != null) {
            try { gpsManager.removeUpdates(gpsListener); } catch (Exception ignored) { }
        }
        gpsListener = null;
    }

    // ---------- OBD2 / ELM327 Bluetooth (SPP) ----------
    private boolean ensureBtPermission() {
        if (Build.VERSION.SDK_INT >= 31
                && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, REQ_BT);
            return false;
        }
        return true;
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code == REQ_BT && results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            pickObdDevice();
        } else if (code == REQ_BT) {
            toast("Sem permissão de Bluetooth não dá pra falar com o ELM327");
        } else if (code == REQ_LOCATION) {
            boolean granted = results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED;
            prefs.edit().putBoolean("weather_use_gps", granted).apply();
            if (granted) {
                startGpsSpeed();
                fetchWeather(true);
            } else toast("Sem permissão de localização; usando a cidade configurada");
            if (settingsView.getVisibility() == View.VISIBLE) showSettings();
        }
    }

    private void togglePinApp(String pkg, String label) {
        List<String> pinned = new ArrayList<String>();
        for (String p : prefs.getString("pinned_apps", "").split(",")) {
            if (!p.isEmpty() && !pinned.contains(p)) pinned.add(p);
        }
        if (pinned.contains(pkg)) {
            pinned.remove(pkg);
            toast("Desafixado do dock: " + label);
        } else {
            if (pinned.size() >= 4) pinned.remove(pinned.size() - 1);
            pinned.add(0, pkg);
            toast("Fixado no dock: " + label);
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < pinned.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(pinned.get(i));
        }
        prefs.edit().putString("pinned_apps", sb.toString()).apply();
        recreate();
    }

    private void confirmResetRefuel() {
        new AlertDialog.Builder(this)
                .setTitle("Registrar abastecimento?")
                .setMessage("Zera o contador \"Desde o abastecimento\" para acompanhar este tanque.")
                .setPositiveButton("Zerar tanque", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        refuelTrip.distanceKm = 0;
                        refuelTrip.fuelL = 0;
                        refuelTrip.timeMs = 0;
                        saveTrip();
                        refreshUi();
                        toast("Contador de abastecimento zerado");
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void showTripHistory() {
        final List<TripStore.TripRecord> list = TripStore.loadHistory(prefs);
        if (list.isEmpty()) {
            toast("Nenhuma viagem salva ainda (salva automaticamente ao zerar viagem >= 0,2 km)");
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (TripStore.TripRecord r : list) {
            long mins = r.timeMs / 60000;
            sb.append(r.formattedDate()).append(" · ")
                    .append(r.ethanol ? "Etanol" : "Gasolina").append("\n  ")
                    .append(fmt(r.distanceKm, 1)).append(" km · ")
                    .append(r.avgKml() > 0 ? fmt(r.avgKml(), 1) + " km/L" : "--").append(" · ")
                    .append(r.costPerKm > 0 ? "R$ " + fmt(r.costPerKm, 2) + "/km" : "--").append(" · ")
                    .append(mins).append(" min\n\n");
        }
        new AlertDialog.Builder(this)
                .setTitle("Histórico de viagens (" + list.size() + ")")
                .setMessage(sb.toString().trim())
                .setPositiveButton("Fechar", null)
                .setNeutralButton("Limpar histórico", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        TripStore.clearHistory(prefs);
                        toast("Histórico limpo");
                    }
                })
                .show();
    }

    private FrameLayout buildHighwayOverlay() {
        FrameLayout ov = new FrameLayout(this);
        ov.setBackgroundColor(Color.rgb(3, 5, 8));
        LinearLayout box = col();
        box.setGravity(Gravity.CENTER);
        highwayClockTv = tvDisplay("--:--", 38, Color.argb(170, 211, 228, 254), true);
        highwayClockTv.setGravity(Gravity.CENTER);
        box.addView(highwayClockTv);
        box.addView(spacer(1, 26));
        highwaySpeedTv = tvDisplay("0", 148, Color.argb(230, 232, 240, 255), true);
        highwaySpeedTv.setGravity(Gravity.CENTER);
        box.addView(highwaySpeedTv);
        highwayUnitTv = tv("km/h", 24, Color.argb(140, 204, 195, 215), false);
        highwayUnitTv.setGravity(Gravity.CENTER);
        box.addView(highwayUnitTv);
        box.addView(spacer(1, 44));
        TextView hint = tv("Modo Rodovia · toque na tela para voltar", 15, Color.argb(95, 204, 195, 215), false);
        hint.setGravity(Gravity.CENTER);
        box.addView(hint);
        ov.addView(box, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        ov.setClickable(true);
        ov.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                highwayOverlay.setVisibility(View.GONE);
                applyBrightness();
            }
        });
        return ov;
    }

    private void showHighwayMode() {
        if (highwayOverlay == null) return;
        highwayOverlay.setVisibility(View.VISIBLE);
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = Math.min(brightnessLevel(), 0.14f);
        getWindow().setAttributes(lp);
        refreshUi();
    }

    // ---------- conexão direta Bluetooth / bypass ROM Essgoo ----------
    private void unregisterBtReceivers() {
        if (btDiscoveryReceiver != null) {
            try { unregisterReceiver(btDiscoveryReceiver); } catch (Exception ignored) { }
            btDiscoveryReceiver = null;
        }
        if (btPairingReceiver != null) {
            try { unregisterReceiver(btPairingReceiver); } catch (Exception ignored) { }
            btPairingReceiver = null;
        }
    }

    private void updateBtTargetLabel() {
        if (btTestTargetTv == null) return;
        String mac = prefs.getString("obd_target_mac", prefs.getString("obd_mac", null));
        String name = prefs.getString("obd_target_name", prefs.getString("obd_name", "OBDII"));
        btTestTargetTv.setText(mac == null
                ? "Alvo: toque em Buscar OBDII"
                : "Alvo: " + name + " (" + mac + ")");
    }

    private String targetObdMac() {
        return prefs.getString("obd_target_mac", prefs.getString("obd_mac", null));
    }

    private String targetObdName() {
        return prefs.getString("obd_target_name", prefs.getString("obd_name", "OBDII"));
    }

    private boolean ensureBtDiscoveryPermission() {
        if (!ensureBtPermission()) return false;
        if (Build.VERSION.SDK_INT >= 31
                && checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.BLUETOOTH_CONNECT}, REQ_BT);
            return false;
        }
        if (Build.VERSION.SDK_INT < 31
                && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION);
            toast("Conceda localização para buscar dispositivos Bluetooth");
            return false;
        }
        return true;
    }

    private void startObdDiscovery() {
        if (!ensureBtDiscoveryPermission()) return;
        final BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null) { toast("Central sem Bluetooth"); return; }
        if (!adapter.isEnabled()) { toast("Ligue o Bluetooth da central primeiro"); return; }

        discoveredBtDevices.clear();
        try {
            Set<BluetoothDevice> bonded = adapter.getBondedDevices();
            if (bonded != null) {
                for (BluetoothDevice d : bonded) {
                    addDiscoveredUnique(d);
                }
            }
        } catch (SecurityException ignored) { }

        if (btDiscoveryReceiver != null) {
            try { unregisterReceiver(btDiscoveryReceiver); } catch (Exception ignored) { }
        }
        btDiscoveryReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                String act = intent.getAction();
                if (BluetoothDevice.ACTION_FOUND.equals(act)) {
                    BluetoothDevice dev = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                    if (dev != null) {
                        addDiscoveredUnique(dev);
                        String n = safeBtName(dev);
                        if (n != null && (n.toUpperCase(Locale.ROOT).contains("OBD")
                                || n.toUpperCase(Locale.ROOT).contains("ELM")
                                || n.toUpperCase(Locale.ROOT).contains("V-LINK"))) {
                            prefs.edit().putString("obd_target_mac", dev.getAddress())
                                    .putString("obd_target_name", n).apply();
                            updateBtTargetLabel();
                            toast("Encontrado: " + n + " (" + dev.getAddress() + ")");
                        }
                    }
                } else if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(act)) {
                    showDiscoveredPicker();
                }
            }
        };
        IntentFilter filter = new IntentFilter();
        filter.addAction(BluetoothDevice.ACTION_FOUND);
        filter.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
        registerReceiver(btDiscoveryReceiver, filter);

        try {
            if (adapter.isDiscovering()) adapter.cancelDiscovery();
            adapter.startDiscovery();
            toast("Buscando OBDII por 8s…");
            ui.postDelayed(new Runnable() {
                @Override public void run() {
                    try {
                        if (adapter.isDiscovering()) adapter.cancelDiscovery();
                    } catch (SecurityException ignored) { }
                }
            }, 8000);
        } catch (SecurityException e) {
            toast("Sem permissão para buscar Bluetooth");
        }
    }

    private void addDiscoveredUnique(BluetoothDevice dev) {
        if (dev == null || dev.getAddress() == null) return;
        for (BluetoothDevice d : discoveredBtDevices) {
            if (dev.getAddress().equals(d.getAddress())) return;
        }
        discoveredBtDevices.add(dev);
    }

    private String safeBtName(BluetoothDevice dev) {
        try { return dev.getName(); } catch (SecurityException e) { return null; }
    }

    private void showDiscoveredPicker() {
        final List<BluetoothDevice> list = new ArrayList<BluetoothDevice>(discoveredBtDevices);
        String[] labels = new String[list.size() + 1];
        for (int i = 0; i < list.size(); i++) {
            String n = safeBtName(list.get(i));
            labels[i] = (n == null || n.isEmpty() ? "Sem nome" : n) + "\n" + list.get(i).getAddress();
        }
        labels[list.size()] = "+ Digitar endereço MAC manualmente…";
        new AlertDialog.Builder(this)
                .setTitle("Dispositivos Bluetooth encontrados (" + list.size() + ")")
                .setItems(labels, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        if (which == list.size()) {
                            editManualObdMac();
                            return;
                        }
                        BluetoothDevice dev = list.get(which);
                        String n = safeBtName(dev);
                        if (n == null || n.isEmpty()) n = "OBDII";
                        prefs.edit().putString("obd_target_mac", dev.getAddress())
                                .putString("obd_target_name", n).apply();
                        updateBtTargetLabel();
                        toast("Alvo definido: " + n + " (" + dev.getAddress() + ")");
                    }
                })
                .setNegativeButton("Fechar", null)
                .show();
    }

    private void editManualObdMac() {
        final EditText input = new EditText(this);
        String cur = targetObdMac();
        if (cur != null) input.setText(cur);
        input.setHint("Ex.: 00:1D:A5:68:98:8B");
        new AlertDialog.Builder(this)
                .setTitle("Endereço MAC do OBDII")
                .setView(input)
                .setPositiveButton("Salvar", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        String mac = input.getText().toString().trim().toUpperCase(Locale.ROOT);
                        if (mac.length() < 11) { toast("MAC inválido"); return; }
                        prefs.edit().putString("obd_target_mac", mac)
                                .putString("obd_target_name", "OBDII").apply();
                        updateBtTargetLabel();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void runBtMethod(String mode) {
        String mac = targetObdMac();
        if (mac == null) {
            toast("Toque em Buscar OBDII primeiro para escolher o adaptador");
            startObdDiscovery();
            return;
        }
        toast("Testando método " + mode + " em " + mac + "…");
        connectObd(mode, mac, targetObdName());
    }

    private void forcePairWithPin(final String pin) {
        if (!ensureBtPermission()) return;
        final String mac = targetObdMac();
        if (mac == null) {
            toast("Toque em Buscar OBDII primeiro");
            startObdDiscovery();
            return;
        }
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null) { toast("Sem Bluetooth"); return; }
        final BluetoothDevice target = adapter.getRemoteDevice(mac);
        try { adapter.cancelDiscovery(); } catch (SecurityException ignored) { }

        if (btPairingReceiver != null) {
            try { unregisterReceiver(btPairingReceiver); } catch (Exception ignored) { }
        }
        btPairingReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                String act = intent.getAction();
                BluetoothDevice dev = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                if (dev == null || !mac.equalsIgnoreCase(dev.getAddress())) return;
                if (BluetoothDevice.ACTION_PAIRING_REQUEST.equals(act)) {
                    try {
                        dev.setPin(pin.getBytes("UTF-8"));
                        dev.setPairingConfirmation(true);
                        if (isOrderedBroadcast()) abortBroadcast();
                        postToast("PIN " + pin + " enviado para " + mac);
                    } catch (Exception e) {
                        postToast("Erro ao interceptar PIN: " + e.getMessage());
                    }
                } else if (BluetoothDevice.ACTION_BOND_STATE_CHANGED.equals(act)) {
                    int state = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.BOND_NONE);
                    if (state == BluetoothDevice.BOND_BONDED) {
                        postToast("Pareado com sucesso! Conectando SPP…");
                        connectObd("spp", mac, targetObdName());
                    } else if (state == BluetoothDevice.BOND_NONE) {
                        postToast("Pareamento com PIN " + pin + " recusado pela ROM/adaptador");
                    }
                }
            }
        };
        IntentFilter filter = new IntentFilter();
        filter.addAction(BluetoothDevice.ACTION_PAIRING_REQUEST);
        filter.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
        filter.setPriority(IntentFilter.SYSTEM_HIGH_PRIORITY);
        registerReceiver(btPairingReceiver, filter);

        try {
            boolean started = target.createBond();
            toast(started ? "Forçando pareamento com PIN " + pin + "…" : "createBond() retornou false (já pareado ou bloqueado)");
        } catch (SecurityException e) {
            toast("Sem permissão de pareamento Bluetooth");
        }
    }

    private void tryAllBtMethods() {
        if (!ensureBtPermission()) return;
        final String mac = targetObdMac();
        final String name = targetObdName();
        if (mac == null) {
            toast("Toque em Buscar OBDII primeiro");
            startObdDiscovery();
            return;
        }
        disconnectObd("Testando todos os métodos…");
        final String[] modes = {"spp_insecure", "spp_insecure_ch1", "ble", "spp_ch1", "spp"};
        new Thread(new Runnable() {
            @Override public void run() {
                BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
                if (adapter == null) { postToast("Sem Bluetooth"); return; }
                StringBuilder log = new StringBuilder();
                for (final String m : modes) {
                    tel.status = "Testando " + m + "…";
                    ObdTransport t = null;
                    try {
                        t = "ble".equals(m)
                                ? new ObdTransport.BleTransport(MainActivity.this, adapter, mac)
                                : new ObdTransport.SppTransport(adapter, mac, m);
                        t.close();
                        postToast("FUNCIONOU com " + m + "! Conectando…");
                        ui.post(new Runnable() {
                            @Override public void run() { connectObd(m, mac, name); }
                        });
                        return;
                    } catch (Exception e) {
                        if (t != null) t.close();
                        log.append("• ").append(m).append(": ")
                                .append(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage())
                                .append("\n");
                    }
                }
                tel.status = "Todos os métodos BT falharam";
                final String summary = log.toString().trim();
                ui.post(new Runnable() {
                    @Override public void run() {
                        new AlertDialog.Builder(MainActivity.this)
                                .setTitle("Resultado dos testes Bluetooth")
                                .setMessage(summary + "\n\nSe todos falharam, a ROM da central trava BT SPP para OBD2 — use adaptador OBD2 Wi-Fi.")
                                .setPositiveButton("Fechar", null)
                                .show();
                    }
                });
            }
        }, "bt-probe").start();
    }

    private void pickObdDevice() {
        String[] types = {
                "Bluetooth clássico (ELM327 SPP)",
                "Bluetooth Low Energy (ELM327 BLE)",
                "Wi-Fi (ELM327 TCP 192.168.0.10:35000)"
        };
        new AlertDialog.Builder(this)
                .setTitle("Tipo do adaptador OBD2")
                .setItems(types, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        if (which == 2) pickWifiObd();
                        else pickBtObd(which == 1 ? "ble" : "spp");
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void pickWifiObd() {
        final EditText input = new EditText(this);
        input.setText(prefs.getString("obd_wifi_addr", "192.168.0.10:35000"));
        input.setSelection(input.getText().length());
        new AlertDialog.Builder(this)
                .setTitle("Adaptador OBD2 Wi-Fi (IP:porta)")
                .setView(input)
                .setPositiveButton("Conectar", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        String addr = input.getText().toString().trim();
                        if (addr.isEmpty()) return;
                        prefs.edit().putString("obd_wifi_addr", addr).apply();
                        connectObd("wifi", addr, "Wi-Fi " + addr);
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void pickBtObd(final String mode) {
        if (!ensureBtPermission()) return;
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null) { toast("Esta central não expõe Bluetooth pro Android"); return; }
        if (!adapter.isEnabled()) { toast("Ligue o Bluetooth da central primeiro"); return; }
        Set<BluetoothDevice> bonded;
        try { bonded = adapter.getBondedDevices(); }
        catch (SecurityException e) { toast("Permissão de Bluetooth negada"); return; }
        if (bonded == null || bonded.isEmpty()) {
            toast("Nenhum aparelho pareado. Pareie o ELM327 (geralmente \"OBDII\", PIN 1234) no Bluetooth da central.");
            return;
        }
        final List<BluetoothDevice> devices = new ArrayList<BluetoothDevice>(bonded);
        String[] names = new String[devices.size()];
        for (int i = 0; i < devices.size(); i++) {
            String name;
            try { name = devices.get(i).getName(); } catch (SecurityException e) { name = null; }
            names[i] = (name == null ? "Sem nome" : name) + "\n" + devices.get(i).getAddress();
        }
        new AlertDialog.Builder(this)
                .setTitle("Escolha o adaptador OBD2 (" + mode.toUpperCase(Locale.ROOT) + ")")
                .setItems(names, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        BluetoothDevice dev = devices.get(which);
                        String name;
                        try { name = dev.getName(); } catch (SecurityException e) { name = "OBD2"; }
                        connectObd(mode, dev.getAddress(), name == null ? "OBD2" : name);
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void cancelObdReconnect() {
        if (obdReconnectRunnable != null) {
            ui.removeCallbacks(obdReconnectRunnable);
            obdReconnectRunnable = null;
        }
    }

    private void scheduleObdReconnect(final String mode, final String addr, final String name) {
        cancelObdReconnect();
        if (!prefs.getBoolean("obd_auto", true) || tel.demo) return;
        obdReconnectRunnable = new Runnable() {
            @Override public void run() {
                if (!tel.connected && !tel.demo && prefs.getBoolean("obd_auto", true)) {
                    connectObd(mode, addr, name);
                }
            }
        };
        ui.postDelayed(obdReconnectRunnable, 15000);
    }

    private void disconnectObd(String status) {
        cancelObdReconnect();
        obdRunning = false;
        tel.connected = false;
        tel.status = status;
        if (obdTransport != null) {
            obdTransport.close();
            obdTransport = null;
        }
        saveTrip();
    }

    private void connectObd(final String mode, final String addr, final String name) {
        if (!"wifi".equals(mode) && !ensureBtPermission()) return;
        tel.demo = false;
        disconnectObd("Conectando…");
        tel.status = "Conectando em " + name + "…";
        obdRunning = true;
        obdThread = new Thread(new Runnable() {
            @Override public void run() { obdLoop(mode, addr, name); }
        }, "obd");
        obdThread.start();
    }

    private void obdLoop(String mode, String addr, String name) {
        ObdTransport transport = null;
        try {
            if ("wifi".equals(mode)) {
                String[] parts = addr.split(":");
                String host = parts[0].trim();
                int port = parts.length > 1 ? Integer.parseInt(parts[1].trim()) : 35000;
                transport = new ObdTransport.WifiTransport(host, port);
            } else {
                BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
                if (adapter == null) { tel.status = "Sem Bluetooth"; return; }
                transport = "ble".equals(mode)
                        ? new ObdTransport.BleTransport(this, adapter, addr)
                        : new ObdTransport.SppTransport(adapter, addr, mode);
            }
        } catch (Exception e) {
            tel.connected = false;
            tel.status = "Não conectou no " + name;
            postToast("Não conectou no adaptador. Confira se está ligado/pareado e livre.");
            if (obdRunning) scheduleObdReconnect(mode, addr, name);
            return;
        }

        obdTransport = transport;
        try {
            InputStream in = transport.getInputStream();
            OutputStream out = transport.getOutputStream();

            sendCmd(out, in, "ATZ", 4000);      // reset
            sendCmd(out, in, "ATE0", 1000);     // eco desligado
            sendCmd(out, in, "ATL0", 1000);     // sem linefeed
            sendCmd(out, in, "ATS0", 1000);     // sem espaços
            sendCmd(out, in, "ATH0", 1000);     // sem headers
            sendCmd(out, in, "ATAT2", 1000);    // timing adaptativo agressivo (mais rápido)
            sendCmd(out, in, "ATST10", 1000);   // timeout interno ~64 ms em vez de 200 ms
            sendCmd(out, in, "ATSP0", 1000);    // protocolo automático
            supportedPids.clear();
            unsupportedPids.clear();
            String probe = sendCmd(out, in, "0100", 6000); // dispara a busca de protocolo
            parseSupported(probe, 0x00);
            if (supportedPids.contains(0x20)) parseSupported(sendCmd(out, in, "0120", 3000), 0x20);
            if (supportedPids.contains(0x40)) parseSupported(sendCmd(out, in, "0140", 3000), 0x40);
            mafUnsupported = !supportedPids.isEmpty() && !supportedPids.contains(0x10);
            // Testa sufixo "1" (1 resposta CAN) que elimina espera de 200 ms no ELM327.
            String fastProbe = sendCmd(out, in, "010C1", 800);
            fastRespCount = fastProbe != null && fastProbe.replaceAll("[^0-9A-Fa-f]", "")
                    .toUpperCase(Locale.ROOT).contains("410C");
            readVin(out, in);

            tel.connected = true;
            tel.status = "Conectado";
            prefs.edit().putString("obd_mac", addr).putString("obd_name", name)
                    .putString("obd_mode", mode).putBoolean("obd_auto", true).apply();
            postToast("OBD2 conectado: " + name + (fastRespCount ? " (modo rápido)" : ""));
            lastIntegrateMs = SystemClock.elapsedRealtime();

            int cycle = 0;
            int slowIdx = 0;
            long hzStartMs = SystemClock.elapsedRealtime();
            int hzCount = 0;
            while (obdRunning) {
                if (wantDtc) { wantDtc = false; readDtcs(out, in); }
                if (wantClearDtc) { wantClearDtc = false; sendCmd(out, in, "04", 3000); postToast("Falhas apagadas (se a ECU aceitou)"); }

                // RPM + velocidade em toda volta para painel fluido;
                // sensores lentos (temp, tanque, bateria, trims) 1 por vez a cada 4 voltas.
                queryPid(out, in, 0x0C); // RPM
                queryPid(out, in, 0x0D); // velocidade
                if (tachView != null) tachView.postInvalidateOnAnimation();
                hzCount++;
                long hzNow = SystemClock.elapsedRealtime();
                if (hzNow - hzStartMs >= 2000) {
                    tel.rpmHz = hzCount * 1000.0 / (hzNow - hzStartMs);
                    hzStartMs = hzNow;
                    hzCount = 0;
                }

                if (cycle % 4 == 0) {
                    switch (slowIdx % 14) {
                        case 0: queryPid(out, in, 0x0B); break; // MAP (consumo)
                        case 1: queryPid(out, in, 0x05); break; // temperatura motor
                        case 2: queryPid(out, in, 0x04); break; // carga motor
                        case 3: queryPid(out, in, 0x0F); break; // admissão
                        case 4: if (!mafUnsupported) queryPid(out, in, 0x10); break; // MAF
                        case 5: queryPid(out, in, 0x2F); break; // tanque
                        case 6: readVoltage(out, in); break;    // bateria ATRV
                        case 7: queryPid(out, in, 0x42); break; // tensão módulo
                        case 8: queryPid(out, in, 0x5C); break; // óleo
                        case 9: queryPid(out, in, 0x46); break; // ambiente
                        case 10: queryPid(out, in, 0x0E); break; // avanço
                        case 11: queryPid(out, in, 0x06); break; // trim curto
                        case 12: queryPid(out, in, 0x07); break; // trim longo
                        case 13: queryPid(out, in, 0x21); break; // km com MIL
                    }
                    slowIdx++;
                }
                cycle++;

                computeConsumption();
                long now = SystemClock.elapsedRealtime();
                long dt = now - lastIntegrateMs;
                double prevKm = realTrip.distanceKm;
                integrate(realTrip, dt);
                integrate(refuelTrip, dt);
                MaintenanceStore.addOdometerKm(prefs, realTrip.distanceKm - prevKm);
                lastIntegrateMs = now;
                tel.lastUpdateMs = now;
                pushGraph();
                if (cycle % 20 == 0) saveTrip();
            }
        } catch (Exception e) {
            if (obdRunning) {
                tel.status = "Reconectando OBD2…";
                postToast("Conexão OBD2 caiu — tentando reconectar em 15s.");
                scheduleObdReconnect(mode, addr, name);
            }
        } finally {
            tel.connected = false;
            transport.close();
            if (obdTransport == transport) obdTransport = null;
        }
    }

    private void postToast(final String s) {
        ui.post(new Runnable() {
            @Override public void run() { toast(s); }
        });
    }

    /** Envia comando e lê até o prompt '>' do ELM327 (ou timeout). */
    private String sendCmd(OutputStream out, InputStream in, String cmd, long timeoutMs) throws IOException {
        // Limpa resíduo anterior.
        while (in.available() > 0) { if (in.read() < 0) break; }
        out.write((cmd + "\r").getBytes("US-ASCII"));
        out.flush();
        StringBuilder sb = new StringBuilder();
        long deadline = SystemClock.elapsedRealtime() + timeoutMs;
        while (SystemClock.elapsedRealtime() < deadline) {
            int avail = in.available();
            if (avail > 0) {
                byte[] buf = new byte[Math.min(avail, 128)];
                int n = in.read(buf);
                if (n < 0) break;
                for (int i = 0; i < n; i++) {
                    char c = (char) (buf[i] & 0xFF);
                    if (c == '>') return sb.toString();
                    sb.append(c);
                }
            } else {
                try { Thread.sleep(2); } catch (InterruptedException e) { break; }
            }
        }
        return sb.toString();
    }

    /** Extrai os bytes de dados de uma resposta "41XX...." ignorando ruído. */
    private int[] parsePidData(String resp, int pid) {
        if (resp == null) return null;
        String hex = resp.replaceAll("[^0-9A-Fa-f]", "").toUpperCase(Locale.ROOT);
        String marker = String.format(Locale.ROOT, "41%02X", pid);
        int idx = hex.indexOf(marker);
        if (idx < 0) return null;
        String data = hex.substring(idx + 4);
        int n = data.length() / 2;
        int[] bytes = new int[n];
        for (int i = 0; i < n; i++) {
            try { bytes[i] = Integer.parseInt(data.substring(i * 2, i * 2 + 2), 16); }
            catch (NumberFormatException e) { return null; }
        }
        return bytes;
    }

    private void parseSupported(String resp, int base) {
        int[] b = parsePidData(resp, base);
        if (b == null || b.length < 4) return;
        for (int i = 0; i < 32; i++) {
            int byteIdx = i / 8, bit = 7 - (i % 8);
            if ((b[byteIdx] & (1 << bit)) != 0) supportedPids.add(base + i + 1);
        }
    }

    private void queryPid(OutputStream out, InputStream in, int pid) throws IOException {
        if (unsupportedPids.contains(pid)) return;
        if (!supportedPids.isEmpty() && !supportedPids.contains(pid)) return;
        String cmd = String.format(Locale.ROOT, fastRespCount ? "01%02X1" : "01%02X", pid);
        String resp = sendCmd(out, in, cmd, 500);
        if (resp.contains("NO DATA") || resp.contains("ERROR")) {
            if (pid == 0x10) mafUnsupported = true;
            if (pid != 0x0C && pid != 0x0D) unsupportedPids.add(pid);
            return;
        }
        int[] b = parsePidData(resp, pid);
        if (b == null || b.length == 0) return;
        switch (pid) {
            case 0x0C: if (b.length >= 2) tel.rpm = ((b[0] * 256) + b[1]) / 4.0; break;
            case 0x0D: tel.speed = b[0]; break;
            case 0x05: tel.coolant = b[0] - 40; break;
            case 0x0F: tel.intake = b[0] - 40; break;
            case 0x04: tel.load = b[0] * 100.0 / 255.0; break;
            case 0x11: tel.throttle = b[0] * 100.0 / 255.0; break;
            case 0x0B: tel.map = b[0]; break;
            case 0x10: if (b.length >= 2) tel.maf = ((b[0] * 256) + b[1]) / 100.0; break;
            case 0x2F: tel.fuelLevel = b[0] * 100.0 / 255.0; break;
            case 0x42: if (b.length >= 2) tel.voltage = ((b[0] * 256) + b[1]) / 1000.0; break;
            case 0x5C: tel.oilTemp = b[0] - 40; break;
            case 0x46: tel.ambient = b[0] - 40; break;
            case 0x33: tel.baro = b[0]; break;
            case 0x0E: tel.timing = b[0] / 2.0 - 64; break;
            case 0x06: tel.trimShort = (b[0] - 128) * 100.0 / 128.0; break;
            case 0x07: tel.trimLong = (b[0] - 128) * 100.0 / 128.0; break;
            case 0x44: if (b.length >= 2) tel.equivRatio = ((b[0] * 256) + b[1]) / 32768.0; break;
            case 0x3C: if (b.length >= 2) tel.catTemp = ((b[0] * 256) + b[1]) / 10.0 - 40; break;
            case 0x21: if (b.length >= 2) tel.milDistance = (b[0] * 256) + b[1]; break;
        }
    }

    private void readVoltage(OutputStream out, InputStream in) throws IOException {
        if (!Double.isNaN(tel.voltage) && tel.voltage > 5) return; // PID 42 já resolve
        String resp = sendCmd(out, in, "ATRV", 1000);
        try {
            String num = resp.replaceAll("[^0-9.]", "");
            if (num.length() > 0) tel.voltage = Double.parseDouble(num);
        } catch (Exception ignored) { }
    }

    private void readDtcs(OutputStream out, InputStream in) throws IOException {
        String resp = sendCmd(out, in, "03", 4000);
        String hex = resp.replaceAll("[^0-9A-Fa-f]", "").toUpperCase(Locale.ROOT);
        final List<String> codes = new ArrayList<String>();
        int idx = hex.indexOf("43");
        if (idx >= 0) {
            String data = hex.substring(idx + 2);
            // Alguns ELM incluem a contagem antes dos códigos; códigos 0000 são padding.
            for (int i = 0; i + 4 <= data.length(); i += 4) {
                String c = data.substring(i, i + 4);
                if ("0000".equals(c)) continue;
                int first = Character.digit(c.charAt(0), 16);
                char letter = "PCBU".charAt((first >> 2) & 3);
                codes.add(letter + (first & 3) + c.substring(1));
            }
        }
        ui.post(new Runnable() {
            @Override public void run() {
                AlertDialog.Builder builder = new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Falhas (DTC)")
                        .setMessage(codes.isEmpty()
                                ? "Nenhuma falha armazenada lida via OBD2 genérico."
                                : joinCodes(codes) + "\n\nCódigos genéricos OBD2. Falhas específicas Peugeot/Citroën podem exigir scanner PSA (DiagBox).");
                if (!codes.isEmpty()) {
                    builder.setPositiveButton("Apagar falhas", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int w) { wantClearDtc = true; }
                    });
                }
                builder.setNegativeButton("Fechar", null).show();
            }
        });
    }

    private String joinCodes(List<String> codes) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < codes.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(codes.get(i));
        }
        return sb.toString();
    }

    // ---------- configurações ----------
    private View buildSettings() {
        LinearLayout frame = col();
        frame.setBackgroundColor(bgColor());
        frame.setPadding(px(30), px(20), px(30), px(18));

        frame.addView(screenHeader("208 LAUNCHER", "Configurações", null));
        frame.addView(spacer(1, 14));

        ScrollView scroll = new ScrollView(this);
        LinearLayout list = col();
        scroll.addView(list);
        frame.addView(scroll, lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        // --- Carro ---
        list.addView(settingsSection("CARRO"));
        list.addView(settingRow("Nome do carro", carName(), new View.OnClickListener() {
            @Override public void onClick(View v) {
                editTextPref("Nome do carro", "car_name", carName(), false);
            }
        }));
        list.addView(settingRow("Motor", engineName(), new View.OnClickListener() {
            @Override public void onClick(View v) {
                editTextPref("Motor", "engine_name", engineName(), false);
            }
        }));
        list.addView(settingRow("Foto do carro",
                new File(getFilesDir(), "car_custom.jpg").exists() ? "Personalizada" : "Padrão (208 prata)",
                new View.OnClickListener() {
                    @Override public void onClick(View v) { pickCarPhoto(); }
                }));
        list.addView(settingRow("Restaurar foto padrão", "208 em estúdio", new View.OnClickListener() {
            @Override public void onClick(View v) {
                new File(getFilesDir(), "car_custom.jpg").delete();
                applyCarPhoto();
                showSettings();
                toast("Foto padrão restaurada");
            }
        }));
        list.addView(accentRow());
        list.addView(carColorRow());

        // --- Combustível e consumo ---
        list.addView(settingsSection("COMBUSTÍVEL E CONSUMO"));
        list.addView(settingRow("Combustível",
                prefs.getBoolean("fuel_ethanol", true) ? "Etanol" : "Gasolina",
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        prefs.edit().putBoolean("fuel_ethanol",
                                !prefs.getBoolean("fuel_ethanol", true)).apply();
                        updateFuelButton();
                        showSettings();
                    }
                }));
        list.addView(settingRow("Preço do etanol (R$/L)", fmt(prefs.getFloat("price_ethanol", 4.25f), 2),
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        editDecimalPref("Preço do etanol (R$/L)", "price_ethanol", 4.25f);
                    }
                }));
        list.addView(settingRow("Preço da gasolina (R$/L)", fmt(prefs.getFloat("price_gasoline", 6.42f), 2),
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        editDecimalPref("Preço da gasolina (R$/L)", "price_gasoline", 6.42f);
                    }
                }));
        list.addView(settingRow("Calibração do consumo", fmt(calibration() * 100, 0) + "%",
                new View.OnClickListener() {
                    @Override public void onClick(View v) { showObd(); }
                }));

        // --- OBD2 ---
        list.addView(settingsSection("OBD2"));
        list.addView(settingRow("Reconectar automaticamente",
                prefs.getBoolean("obd_auto", true) ? "Ligado" : "Desligado",
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        prefs.edit().putBoolean("obd_auto",
                                !prefs.getBoolean("obd_auto", true)).apply();
                        showSettings();
                    }
                }));
        String savedAdapter = prefs.getString("obd_name", null);
        list.addView(settingRow("Adaptador salvo",
                savedAdapter == null ? "Nenhum" : savedAdapter + " · toque pra esquecer",
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        prefs.edit().remove("obd_mac").remove("obd_name").apply();
                        disconnectObd("OBD2 desconectado");
                        showSettings();
                        toast("Adaptador esquecido");
                    }
                }));
        list.addView(settingRow("Dados do veículo (OBD2)", "VIN, PIDs e sensores",
                new View.OnClickListener() {
                    @Override public void onClick(View v) { showVehicleInfo(); }
                }));

        // --- Clima ---
        list.addView(settingsSection("CLIMA"));
        list.addView(settingRow("Mostrar clima na home",
                prefs.getBoolean("weather_enabled", true) ? "Ligado" : "Desligado",
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        prefs.edit().putBoolean("weather_enabled",
                                !prefs.getBoolean("weather_enabled", true)).apply();
                        showSettings();
                    }
                }));
        list.addView(settingRow("Cidade", prefs.getString("weather_city", "Valinhos"),
                new View.OnClickListener() {
                    @Override public void onClick(View v) { editCity(); }
                }));
        list.addView(settingRow("Usar GPS da central",
                prefs.getBoolean("weather_use_gps", false) ? "Ligado" : "Desligado",
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (prefs.getBoolean("weather_use_gps", false)) {
                            prefs.edit().putBoolean("weather_use_gps", false).apply();
                            fetchWeather(true);
                            showSettings();
                        } else if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                                == PackageManager.PERMISSION_GRANTED) {
                            prefs.edit().putBoolean("weather_use_gps", true).apply();
                            fetchWeather(true);
                            showSettings();
                        } else {
                            requestPermissions(new String[]{
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION);
                        }
                    }
                }));
        list.addView(settingRow("Atualizar clima agora",
                prefs.getLong("weather_updated", 0) == 0 ? "Nunca atualizado" : "Toque pra atualizar",
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        fetchWeather(true);
                        toast("Atualizando clima…");
                    }
                }));

        // --- Dock ---
        list.addView(settingsSection("DOCK"));
        list.addView(settingRow("Apps recentes no dock",
                usageAccessGranted() ? "Usando o histórico do sistema"
                        : "Toque pra autorizar (senão usa só o que abrir pelo launcher)",
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        try { startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)); }
                        catch (Exception e) { toast("Não abriu as configurações de uso"); }
                    }
                }));

        // --- Música ---
        list.addView(settingsSection("MÚSICA"));
        list.addView(settingRow("Detectar música tocando",
                notificationAccessGranted() ? "Ativado" : "Toque pra ativar",
                new View.OnClickListener() {
                    @Override public void onClick(View v) { openNotificationAccessSettings(); }
                }));

        // --- Tela ---
        list.addView(settingsSection("TELA"));
        list.addView(settingRow("Brilho (diurno/noturno)",
                lightTheme() ? "☀ Claro" : "☾ Escuro",
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        toggleBrightnessMode();
                        showSettings();
                    }
                }));
        list.addView(brightnessSliderRow("Brilho diurno", "brightness_day", 1.0f));
        list.addView(brightnessSliderRow("Brilho noturno", "brightness_night", 0.18f));
        list.addView(settingRow("Brilho automático por horário",
                prefs.getBoolean("brightness_auto", false) ? "Ligado (6h30–18h30 dia)" : "Desligado",
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        prefs.edit().putBoolean("brightness_auto",
                                !prefs.getBoolean("brightness_auto", false)).apply();
                        maybeAutoBrightness();
                        showSettings();
                    }
                }));
        list.addView(settingRow("Aplicar brilho ao sistema todo",
                Settings.System.canWrite(MainActivity.this) ? "Permitido" : "Toque pra permitir",
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (Settings.System.canWrite(MainActivity.this)) {
                            applyBrightness();
                            toast("Brilho do sistema aplicado");
                        } else {
                            try {
                                Intent intent = new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                                        Uri.parse("package:" + getPackageName()));
                                startActivity(intent);
                            } catch (Exception e) {
                                toast("A central não abriu essa permissão; o brilho vale só neste app");
                            }
                        }
                    }
                }));
        list.addView(settingRow("Manter tela ligada",
                prefs.getBoolean("keep_screen_on", true) ? "Ligado" : "Desligado",
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        boolean on = !prefs.getBoolean("keep_screen_on", true);
                        prefs.edit().putBoolean("keep_screen_on", on).apply();
                        if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                        showSettings();
                    }
                }));
        list.addView(settingRow("Relógio 24 horas",
                prefs.getBoolean("clock_24h", true) ? "24h" : "12h",
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        prefs.edit().putBoolean("clock_24h",
                                !prefs.getBoolean("clock_24h", true)).apply();
                        showSettings();
                    }
                }));

        // --- Direção & Manutenção ---
        list.addView(settingsSection("DIREÇÃO & MANUTENÇÃO"));
        int shiftMode = prefs.getInt("shift_light_mode", 0);
        String shiftLabel = shiftMode == 1 ? "Eco (2.800 rpm)"
                : (shiftMode == 2 ? "Esportivo (5.800 rpm)" : "Desligado");
        list.addView(settingRow("Shift Light (troca de marcha)", shiftLabel,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        int next = (prefs.getInt("shift_light_mode", 0) + 1) % 3;
                        prefs.edit().putInt("shift_light_mode", next).apply();
                        showSettings();
                    }
                }));
        int speedLimit = prefs.getInt("speed_limit_kmh", 0);
        list.addView(settingRow("Alerta de velocidade",
                speedLimit > 0 ? speedLimit + " km/h" : "Desligado",
                new View.OnClickListener() {
                    @Override public void onClick(View v) { pickSpeedLimit(); }
                }));
        list.addView(settingRow("Etanol vs Gasolina", "Comparar custo/km real",
                new View.OnClickListener() {
                    @Override public void onClick(View v) { showFuelAdviceDialog(); }
                }));
        String maintUrgent = MaintenanceStore.urgentAlert(prefs);
        list.addView(settingRow("Lembretes de manutenção",
                maintUrgent != null ? maintUrgent : "Óleo, filtros, correia, freios",
                new View.OnClickListener() {
                    @Override public void onClick(View v) { showMaintenanceDialog(); }
                }));

        // --- Controle remoto ---
        list.addView(settingsSection("CONTROLE REMOTO"));
        boolean remoteOn = activeRemoteServer != null && activeRemoteServer.isRunning();
        list.addView(settingRow("Controle pelo celular (Wi-Fi)",
                remoteOn ? "Ligado · " + activeRemoteServer.getBaseUrl() : "Desligado",
                new View.OnClickListener() {
                    @Override public void onClick(View v) { showRemote(); }
                }));

        // --- Sistema ---
        list.addView(settingsSection("SISTEMA"));
        list.addView(settingRow("Zerar viagem", fmt(realTrip.distanceKm, 1) + " km acumulados",
                new View.OnClickListener() {
                    @Override public void onClick(View v) { confirmResetTrip(); }
                }));
        list.addView(settingRow("Exportar backup (JSON)", "Salvar configurações e histórico",
                new View.OnClickListener() {
                    @Override public void onClick(View v) { startExportBackup(); }
                }));
        list.addView(settingRow("Restaurar backup (JSON)", "Importar arquivo salvo",
                new View.OnClickListener() {
                    @Override public void onClick(View v) { startImportBackup(); }
                }));
        list.addView(settingRow("Configurações do Android", "Wi-Fi, Bluetooth, apps padrão…",
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        try { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
                        catch (Exception e) { toast("Configurações não encontradas"); }
                    }
                }));
        list.addView(settingRow("Sobre esta central", "Android, resolução e versão do app",
                new View.OnClickListener() {
                    @Override public void onClick(View v) { showAbout(); }
                }));
        list.addView(spacer(1, 16));
        return frame;
    }

    private TextView settingsSection(String title) {
        TextView t = sectionLabel(title);
        t.setPadding(px(4), px(18), 0, px(8));
        return t;
    }

    private View settingRow(String label, String value, View.OnClickListener click) {
        LinearLayout rowView = row();
        rowView.setGravity(Gravity.CENTER_VERTICAL);
        rowView.setPadding(px(20), px(14), px(20), px(14));
        rowView.setBackground(rippleBg(surfaceColor(), outlineVariantColor(), 16));
        rowView.setElevation(px(2));
        rowView.setOnClickListener(click);
        rowView.setClickable(true);
        LinearLayout.LayoutParams params = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        params.bottomMargin = px(8);
        rowView.setLayoutParams(params);
        rowView.addView(tv(label, 19, onSurfaceColor(), false),
                lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        rowView.addView(tv(value, 17, mutedColor(), true));
        rowView.addView(tv("  ›", 22, mutedColor(), false));
        return rowView;
    }

    private View accentRow() {
        LinearLayout rowView = row();
        rowView.setGravity(Gravity.CENTER_VERTICAL);
        rowView.setPadding(px(20), px(12), px(20), px(12));
        rowView.setBackground(cardBg(surfaceColor(), outlineVariantColor(), 16));
        rowView.setElevation(px(2));
        LinearLayout.LayoutParams params = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        params.bottomMargin = px(8);
        rowView.setLayoutParams(params);
        rowView.addView(tv("Cor de destaque", 19, onSurfaceColor(), false),
                lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        int[] colors = new int[]{
                Color.rgb(124, 58, 237), Color.rgb(59, 130, 246), Color.rgb(34, 197, 94), Color.rgb(248, 113, 113),
                Color.rgb(251, 146, 60), Color.rgb(192, 132, 252), Color.rgb(45, 212, 191)};
        for (final int color : colors) {
            TextView swatch = tv(accentColor() == color ? "✓" : "", 18, Color.WHITE, true);
            swatch.setGravity(Gravity.CENTER);
            swatch.setBackground(cardBg(color, 0, 22));
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(px(44), px(44));
            sp.leftMargin = px(10);
            swatch.setLayoutParams(sp);
            swatch.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    prefs.edit().putInt("accent", color).apply();
                    recreate();
                }
            });
            rowView.addView(swatch);
        }
        return rowView;
    }

    private int carColor() {
        return prefs.getInt("car_color", Color.rgb(205, 209, 215)); // prata, o dele
    }

    private View carColorRow() {
        LinearLayout rowView = row();
        rowView.setGravity(Gravity.CENTER_VERTICAL);
        rowView.setPadding(px(20), px(12), px(20), px(12));
        rowView.setBackground(cardBg(surfaceColor(), outlineVariantColor(), 16));
        rowView.setElevation(px(2));
        LinearLayout.LayoutParams params = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        params.bottomMargin = px(8);
        rowView.setLayoutParams(params);
        rowView.addView(tv("Cor do carro", 19, onSurfaceColor(), false),
                lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        int[] colors = new int[]{
                Color.rgb(205, 209, 215), Color.rgb(245, 245, 244), Color.rgb(28, 28, 32),
                Color.rgb(100, 116, 139), Color.rgb(220, 38, 38), Color.rgb(37, 99, 235),
                Color.rgb(22, 163, 74), Color.rgb(250, 204, 21), Color.rgb(249, 115, 22),
                Color.rgb(124, 58, 237)};
        for (final int color : colors) {
            boolean light = Color.red(color) + Color.green(color) + Color.blue(color) > 560;
            TextView swatch = tv(carColor() == color ? "✓" : "", 18,
                    light ? Color.rgb(30, 41, 59) : Color.WHITE, true);
            swatch.setGravity(Gravity.CENTER);
            swatch.setBackground(cardBg(color, outlineVariantColor(), 22));
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(px(44), px(44));
            sp.leftMargin = px(10);
            swatch.setLayoutParams(sp);
            swatch.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    prefs.edit().putInt("car_color", color).apply();
                    recreate();
                }
            });
            rowView.addView(swatch);
        }
        return rowView;
    }

    private void editTextPref(final String title, final String key, String current, boolean numeric) {
        final EditText input = new EditText(this);
        input.setText(current);
        input.setSelection(current.length());
        input.setSingleLine(true);
        if (numeric) input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(input)
                .setPositiveButton("Salvar", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        String value = input.getText().toString().trim();
                        if (value.length() == 0) return;
                        prefs.edit().putString(key, value.toUpperCase(Locale.forLanguageTag("pt-BR"))).apply();
                        showSettings();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void editDecimalPref(final String title, final String key, float fallback) {
        final EditText input = new EditText(this);
        input.setText(fmt(prefs.getFloat(key, fallback), 2));
        input.setSelection(input.getText().length());
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(input)
                .setPositiveButton("Salvar", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        try {
                            float value = Float.parseFloat(
                                    input.getText().toString().trim().replace(',', '.'));
                            if (value > 0 && value < 30) {
                                prefs.edit().putFloat(key, value).apply();
                                showSettings();
                            } else toast("Preço fora do esperado");
                        } catch (Exception e) {
                            toast("Digite um número, ex.: 4,25");
                        }
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    // ---------- foto do carro ----------
    private void pickCarPhoto() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        try {
            startActivityForResult(intent, REQ_PHOTO);
        } catch (Exception e) {
            Intent fallback = new Intent(Intent.ACTION_GET_CONTENT);
            fallback.setType("image/*");
            try { startActivityForResult(fallback, REQ_PHOTO); }
            catch (Exception e2) { toast("Nenhum seletor de imagens nesta central"); }
        }
    }

    private void pickSpeedLimit() {
        final int[] limits = {0, 60, 80, 100, 110, 120};
        String[] labels = {"Desligado", "60 km/h", "80 km/h", "100 km/h", "110 km/h", "120 km/h"};
        new AlertDialog.Builder(this)
                .setTitle("Limite de alerta de velocidade")
                .setItems(labels, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        prefs.edit().putInt("speed_limit_kmh", limits[which]).apply();
                        showSettings();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void showFuelAdviceDialog() {
        double pEth = prefs.getFloat("price_ethanol", 4.25f);
        double pGas = prefs.getFloat("price_gasoline", 6.42f);
        new AlertDialog.Builder(this)
                .setTitle("Etanol vs Gasolina")
                .setMessage(TripStore.fuelAdvice(prefs, pEth, pGas))
                .setPositiveButton("Fechar", null)
                .show();
    }

    private void showMaintenanceDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Manutenção do 208")
                .setMessage(MaintenanceStore.summaryText(prefs))
                .setPositiveButton("Fechar", null)
                .setNeutralButton("Editar hodômetro", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { editOdometerDialog(); }
                })
                .setNegativeButton("Marcar revisão feita", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { pickMaintenanceDone(); }
                })
                .show();
    }

    private void editOdometerDialog() {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        long cur = Math.round(MaintenanceStore.currentOdometerKm(prefs));
        if (cur > 0) input.setText(String.valueOf(cur));
        input.setHint("Ex.: 98500");
        new AlertDialog.Builder(this)
                .setTitle("Hodômetro atual (km)")
                .setView(input)
                .setPositiveButton("Salvar", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        try {
                            double km = Double.parseDouble(input.getText().toString().trim());
                            MaintenanceStore.setOdometerKm(prefs, km);
                            showMaintenanceDialog();
                        } catch (Exception e) { toast("Número inválido"); }
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void pickMaintenanceDone() {
        final List<MaintenanceStore.Item> items = MaintenanceStore.loadItems(prefs);
        String[] names = new String[items.size()];
        for (int i = 0; i < items.size(); i++) {
            names[i] = items.get(i).name + " (+" + items.get(i).intervalKm + " km)";
        }
        new AlertDialog.Builder(this)
                .setTitle("Qual manutenção foi feita hoje?")
                .setItems(names, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        MaintenanceStore.markDone(prefs, items.get(which));
                        toast("Próxima revisão agendada");
                        showMaintenanceDialog();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void startExportBackup() {
        try {
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/json");
            intent.putExtra(Intent.EXTRA_TITLE, "208launcher-backup.json");
            startActivityForResult(intent, REQ_BACKUP_EXPORT);
        } catch (Exception e) {
            toast("Não foi possível abrir o seletor de arquivos");
        }
    }

    private void startImportBackup() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            startActivityForResult(intent, REQ_BACKUP_IMPORT);
        } catch (Exception e) {
            toast("Não foi possível abrir o seletor de arquivos");
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        if (requestCode == REQ_BACKUP_EXPORT) {
            try {
                OutputStream out = getContentResolver().openOutputStream(uri);
                if (out == null) throw new IOException("sem escrita");
                out.write(MaintenanceStore.exportPrefsJson(prefs).getBytes("UTF-8"));
                out.close();
                toast("Backup exportado com sucesso");
            } catch (Exception e) {
                toast("Erro ao exportar backup");
            }
            return;
        }
        if (requestCode == REQ_BACKUP_IMPORT) {
            try {
                InputStream in = getContentResolver().openInputStream(uri);
                if (in == null) throw new IOException("sem leitura");
                BufferedReader reader = new BufferedReader(new InputStreamReader(in, "UTF-8"));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) sb.append(line).append("\n");
                reader.close();
                int count = MaintenanceStore.importPrefsJson(prefs, sb.toString());
                loadTrip();
                toast("Backup restaurado (" + count + " itens)");
                recreate();
            } catch (Exception e) {
                toast("Arquivo de backup inválido");
            }
            return;
        }
        if (requestCode != REQ_PHOTO) return;
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    InputStream in = getContentResolver().openInputStream(uri);
                    if (in == null) throw new IOException("sem leitura");
                    BitmapFactory.Options bounds = new BitmapFactory.Options();
                    bounds.inJustDecodeBounds = true;
                    BitmapFactory.decodeStream(in, null, bounds);
                    in.close();
                    int sample = 1;
                    while (bounds.outWidth / (sample * 2) >= 1600) sample *= 2;
                    BitmapFactory.Options opts = new BitmapFactory.Options();
                    opts.inSampleSize = sample;
                    in = getContentResolver().openInputStream(uri);
                    Bitmap bitmap = BitmapFactory.decodeStream(in, null, opts);
                    in.close();
                    if (bitmap == null) throw new IOException("imagem inválida");
                    bitmap = rotateFromExif(uri, bitmap);
                    File outFile = new File(getFilesDir(), "car_custom.jpg");
                    FileOutputStream out = new FileOutputStream(outFile);
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out);
                    out.close();
                    ui.post(new Runnable() {
                        @Override public void run() {
                            applyCarPhoto();
                            showSettings();
                            toast("Foto do carro atualizada");
                        }
                    });
                } catch (final Exception e) {
                    ui.post(new Runnable() {
                        @Override public void run() { toast("Não consegui usar essa imagem"); }
                    });
                }
            }
        }, "photo").start();
    }

    private Bitmap rotateFromExif(Uri uri, Bitmap bitmap) {
        try {
            InputStream in = getContentResolver().openInputStream(uri);
            if (in == null) return bitmap;
            ExifInterface exif = new ExifInterface(in);
            int orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL);
            in.close();
            int degrees = 0;
            if (orientation == ExifInterface.ORIENTATION_ROTATE_90) degrees = 90;
            else if (orientation == ExifInterface.ORIENTATION_ROTATE_180) degrees = 180;
            else if (orientation == ExifInterface.ORIENTATION_ROTATE_270) degrees = 270;
            if (degrees == 0) return bitmap;
            Matrix matrix = new Matrix();
            matrix.postRotate(degrees);
            return Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true);
        } catch (Exception e) {
            return bitmap;
        }
    }

    private void applyCarPhoto() {
        if (bgIv == null) return;
        File custom = new File(getFilesDir(), "car_custom.jpg");
        if (custom.exists()) {
            Bitmap bitmap = BitmapFactory.decodeFile(custom.getAbsolutePath());
            if (bitmap != null) {
                bgIv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                bgIv.setColorFilter(null);
                bgIv.setImageBitmap(bitmap);
                return;
            }
        }
        bgIv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        bgIv.setColorFilter(null);
        // Modelo 3D estilo configuradora: carroceria gerada em vermelho
        // sólido pra ser repintada na cor do menu. Sem cor de destaque na cena.
        bgIv.setImageBitmap(recoloredModel());
    }

    private static Bitmap modelCache;
    private static String modelCacheKey;

    private Bitmap recoloredModel() {
        String key = (lightTheme() ? "light" : "dark") + carColor();
        if (modelCache != null && key.equals(modelCacheKey)) return modelCache;
        Bitmap src = BitmapFactory.decodeResource(getResources(), lightTheme()
                ? R.drawable.car_model_light : R.drawable.car_model_dark);
        if (src == null) return null;
        int w = src.getWidth(), h = src.getHeight();
        int[] pixels = new int[w * h];
        src.getPixels(pixels, 0, w, 0, 0, w, h);
        int car = carColor();
        for (int i = 0; i < pixels.length; i++) {
            int px = pixels[i];
            int r = Color.red(px), g = Color.green(px), b = Color.blue(px);
            boolean body = r > g + 16 && r > b + 16 && r > 42;
            if (!body) continue;
            int target = car;
            float lum = (0.299f * r + 0.587f * g + 0.114f * b) / 255f;
            // Luz de estúdio: sombra levantada + brilho especular nos
            // pontos altos, pra cor escura (preto) não virar silhueta.
            float shade = Math.min(1.5f, 0.55f + 1.05f * lum);
            int spec = body ? (int) (Math.max(0f, lum - 0.5f) * 190f) : 0;
            pixels[i] = Color.argb(Color.alpha(px),
                    Math.min(255, (int) (Color.red(target) * shade) + spec),
                    Math.min(255, (int) (Color.green(target) * shade) + spec),
                    Math.min(255, (int) (Color.blue(target) * shade) + spec));
        }
        modelCache = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888);
        modelCacheKey = key;
        return modelCache;
    }

    // ---------- informações do veículo / central ----------
    private void showVehicleInfo() {
        String vin = tel.vin != null ? tel.vin : prefs.getString("vin", null);
        StringBuilder sb = new StringBuilder();
        sb.append("VIN (chassi): ").append(vin == null ? "ainda não lido — conecte o OBD2" : vin).append("\n");
        sb.append("Adaptador: ").append(prefs.getString("obd_name", "nenhum salvo")).append("\n");
        sb.append("Status: ").append(tel.demo ? "demo" : (tel.connected ? "conectado" : tel.status)).append("\n");
        sb.append("PIDs suportados pela ECU: ")
                .append(supportedPids.isEmpty() ? "desconhecido (conecte pra ler)" : supportedPids.size()).append("\n\n");
        sb.append("Óleo ").append(fmt(tel.oilTemp, 0)).append(" °C · Ambiente ")
                .append(fmt(tel.ambient, 0)).append(" °C · Barométrica ").append(fmt(tel.baro, 0)).append(" kPa\n");
        sb.append("Avanço ").append(fmt(tel.timing, 1)).append("° · Trim curto/longo ")
                .append(fmt(tel.trimShort, 1)).append("/").append(fmt(tel.trimLong, 1)).append(" %\n");
        sb.append("Lambda comandado ").append(fmt(tel.equivRatio, 2))
                .append(" · Km com luz de injeção ").append(fmt(tel.milDistance, 0)).append("\n\n");
        sb.append("Via OBD2 genérico dá pra ler o que a ECU expõe nos PIDs padrão. ")
                .append("Dados de conforto (portas, ar-condicionado, comandos do volante) andam na rede CAN ")
                .append("interna e quem recebe é o adaptador CANBUS da central, por protocolo proprietário do ")
                .append("fabricante — app comum não tem acesso a isso sem conhecer a plataforma da Essgoo.");
        new AlertDialog.Builder(this)
                .setTitle("Dados do veículo")
                .setMessage(sb.toString())
                .setPositiveButton("Fechar", null)
                .show();
    }

    private String appVersionName() {
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            if (info != null && info.versionName != null) return info.versionName;
        } catch (Exception ignored) { }
        return "1.1.0";
    }

    private void showAbout() {
        int w = getResources().getDisplayMetrics().widthPixels;
        int h = getResources().getDisplayMetrics().heightPixels;
        String msg = "208 Launcher v" + appVersionName() + "\n"
                + "Central: " + Build.MANUFACTURER + " " + Build.MODEL + "\n"
                + "Android: " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")\n"
                + "Tela: " + w + "×" + h + " px\n"
                + "Carro: " + carName() + " · " + engineName();
        new AlertDialog.Builder(this)
                .setTitle("Sobre")
                .setMessage(msg)
                .setPositiveButton("Fechar", null)
                .show();
    }

    /** VIN via modo 09 PID 02; nem toda ECU responde. */
    private void readVin(OutputStream out, InputStream in) {
        try {
            String resp = sendCmd(out, in, "0902", 4000);
            String hex = resp.replaceAll("[^0-9A-Fa-f]", "").toUpperCase(Locale.ROOT);
            int idx = hex.indexOf("4902");
            if (idx < 0) return;
            String data = hex.substring(idx + 4);
            StringBuilder vin = new StringBuilder();
            for (int i = 0; i + 2 <= data.length() && vin.length() < 17; i += 2) {
                int code = Integer.parseInt(data.substring(i, i + 2), 16);
                if ((code >= 'A' && code <= 'Z') || (code >= '0' && code <= '9')) {
                    vin.append((char) code);
                }
            }
            if (vin.length() >= 11) {
                tel.vin = vin.toString();
                prefs.edit().putString("vin", tel.vin).apply();
            }
        } catch (Exception ignored) { }
    }

    // ---------- brilho diurno/noturno ----------
    private boolean isNightMode() {
        return prefs.getBoolean("brightness_night_mode", false);
    }

    private float brightnessLevel() {
        return isNightMode()
                ? prefs.getFloat("brightness_night", 0.18f)
                : prefs.getFloat("brightness_day", 1.0f);
    }

    private void toggleBrightnessMode() {
        // Tema e brilho andam juntos: Claro = diurno, Escuro = noturno.
        toggleTheme();
    }

    private void maybeAutoBrightness() {
        if (!prefs.getBoolean("brightness_auto", false)) return;
        java.util.Calendar cal = java.util.Calendar.getInstance();
        int minutes = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE);
        boolean night = minutes < 6 * 60 + 30 || minutes >= 18 * 60 + 30;
        if (night != isNightMode()) {
            prefs.edit().putBoolean("brightness_night_mode", night)
                    .putBoolean("theme_light", !night).apply();
            applyBrightness();
            recreate();
        }
    }

    /**
     * Brilho da janela (vale neste app, sem permissão) + brilho do sistema
     * quando o usuário concedeu "modificar configurações do sistema"
     * (vale pros outros apps também). Em central chinesa o segundo pode
     * não existir/não funcionar — aí fica só o da janela.
     */
    private void applyBrightness() {
        float level = Math.max(0.02f, Math.min(1.0f, brightnessLevel()));
        WindowManager.LayoutParams params = getWindow().getAttributes();
        params.screenBrightness = level;
        getWindow().setAttributes(params);
        try {
            if (Settings.System.canWrite(this)) {
                Settings.System.putInt(getContentResolver(),
                        Settings.System.SCREEN_BRIGHTNESS_MODE,
                        Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
                Settings.System.putInt(getContentResolver(),
                        Settings.System.SCREEN_BRIGHTNESS,
                        Math.max(1, Math.round(level * 255)));
            }
        } catch (Exception ignored) { }
    }

    private View brightnessSliderRow(String label, final String key, final float fallback) {
        LinearLayout rowView = row();
        rowView.setGravity(Gravity.CENTER_VERTICAL);
        rowView.setPadding(px(20), px(10), px(20), px(10));
        rowView.setBackground(cardBg(surfaceColor(), outlineVariantColor(), 16));
        rowView.setElevation(px(2));
        LinearLayout.LayoutParams params = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        params.bottomMargin = px(8);
        rowView.setLayoutParams(params);
        rowView.addView(tv(label, 19, onSurfaceColor(), false),
                lp(px(240), ViewGroup.LayoutParams.WRAP_CONTENT, 0));
        final TextView valueTv = tv(fmt(prefs.getFloat(key, fallback) * 100, 0) + "%",
                17, mutedColor(), true);
        SeekBar seek = new SeekBar(this);
        seek.setMax(98);
        seek.setProgress(Math.round(prefs.getFloat(key, fallback) * 100) - 2);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                float level = (progress + 2) / 100f;
                valueTv.setText(fmt(level * 100, 0) + "%");
                if (fromUser) {
                    prefs.edit().putFloat(key, level).apply();
                    applyBrightness();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        rowView.addView(seek, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        rowView.addView(spacer(14, 1));
        rowView.addView(valueTv);
        return rowView;
    }

    // ---------- clima (Open-Meteo, sem chave de API) ----------
    private void refreshWeatherLabel() {
        if (weatherTv == null) return;
        if (!prefs.getBoolean("weather_enabled", true)) {
            weatherTv.setVisibility(View.GONE);
            return;
        }
        weatherTv.setVisibility(View.VISIBLE);
        long updated = prefs.getLong("weather_updated", 0);
        if (updated == 0) {
            weatherTv.setText("☁ -- °C");
            return;
        }
        int code = prefs.getInt("weather_code", -1);
        weatherTv.setText(weatherIcon(code) + " " + fmt(prefs.getFloat("weather_temp", 0), 0) + " °C");
    }

    private String weatherIcon(int code) {
        if (code == 0) return "☀";
        if (code == 1 || code == 2) return "⛅";
        if (code == 3) return "☁";
        if (code == 45 || code == 48) return "≋";
        if (code >= 51 && code <= 67) return "☂";
        if (code >= 71 && code <= 77) return "❄";
        if (code >= 80 && code <= 82) return "☂";
        if (code >= 95) return "⚡";
        return "☁";
    }

    private String weatherDescription(int code) {
        if (code == 0) return "Céu limpo";
        if (code == 1) return "Predominantemente limpo";
        if (code == 2) return "Parcialmente nublado";
        if (code == 3) return "Nublado";
        if (code == 45 || code == 48) return "Névoa";
        if (code >= 51 && code <= 57) return "Garoa";
        if (code >= 61 && code <= 67) return "Chuva";
        if (code >= 71 && code <= 77) return "Neve";
        if (code >= 80 && code <= 82) return "Pancadas de chuva";
        if (code >= 95) return "Tempestade";
        return "Tempo variável";
    }

    private void editCity() {
        final EditText input = new EditText(this);
        input.setText(prefs.getString("weather_city", "Valinhos"));
        input.setSelection(input.getText().length());
        input.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle("Cidade do clima")
                .setView(input)
                .setPositiveButton("Salvar", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        String city = input.getText().toString().trim();
                        if (city.length() == 0) return;
                        prefs.edit().putString("weather_city", city)
                                .remove("weather_lat").remove("weather_lon")
                                .putBoolean("weather_use_gps", false)
                                .apply();
                        fetchWeather(true);
                        showSettings();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void showForecast() {
        if (prefs.getLong("weather_updated", 0) == 0) {
            fetchWeather(true);
            toast("Buscando clima… (precisa de internet)");
            return;
        }
        String updated = new SimpleDateFormat("HH:mm", Locale.forLanguageTag("pt-BR"))
                .format(new Date(prefs.getLong("weather_updated", 0)));
        String msg = weatherIcon(prefs.getInt("weather_code", -1)) + " "
                + fmt(prefs.getFloat("weather_temp", 0), 0) + "°C · "
                + weatherDescription(prefs.getInt("weather_code", -1)) + "\n"
                + "Hoje: máx " + fmt(prefs.getFloat("weather_max", 0), 0) + "° · mín "
                + fmt(prefs.getFloat("weather_min", 0), 0) + "° · chuva "
                + prefs.getInt("weather_rain", 0) + "%\n\n"
                + prefs.getString("weather_hours", "") + "\n"
                + prefs.getString("weather_tomorrow", "") + "\n\n"
                + "Atualizado às " + updated + " · fonte Open-Meteo";
        new AlertDialog.Builder(this)
                .setTitle("Tempo em " + prefs.getString("weather_label",
                        prefs.getString("weather_city", "Valinhos")))
                .setMessage(msg)
                .setPositiveButton("Fechar", null)
                .setNeutralButton("Atualizar", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { fetchWeather(true); }
                })
                .show();
    }

    private void fetchWeather(final boolean force) {
        if (weatherFetching) return;
        if (!force && System.currentTimeMillis() - prefs.getLong("weather_updated", 0) < 30 * 60 * 1000L) return;
        weatherFetching = true;
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    double lat, lon;
                    String label;
                    Location gps = prefs.getBoolean("weather_use_gps", false) ? lastKnownLocation() : null;
                    if (gps != null) {
                        lat = gps.getLatitude();
                        lon = gps.getLongitude();
                        label = "Local atual";
                    } else if (prefs.contains("weather_lat")) {
                        lat = prefs.getFloat("weather_lat", 0);
                        lon = prefs.getFloat("weather_lon", 0);
                        label = prefs.getString("weather_city", "Valinhos");
                    } else {
                        String city = prefs.getString("weather_city", "Valinhos");
                        JSONObject geo = httpJson("https://geocoding-api.open-meteo.com/v1/search?name="
                                + URLEncoder.encode(city, "UTF-8")
                                + "&count=1&language=pt&format=json");
                        JSONArray results = geo.optJSONArray("results");
                        if (results == null || results.length() == 0) throw new IOException("cidade não encontrada");
                        JSONObject place = results.getJSONObject(0);
                        lat = place.getDouble("latitude");
                        lon = place.getDouble("longitude");
                        label = place.optString("name", city);
                        prefs.edit().putFloat("weather_lat", (float) lat)
                                .putFloat("weather_lon", (float) lon).apply();
                    }

                    JSONObject data = httpJson("https://api.open-meteo.com/v1/forecast?latitude=" + lat
                            + "&longitude=" + lon
                            + "&current=temperature_2m,weather_code,is_day"
                            + "&hourly=temperature_2m,precipitation_probability,weather_code"
                            + "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max,weather_code"
                            + "&timezone=auto&forecast_days=2");
                    JSONObject current = data.getJSONObject("current");
                    JSONObject daily = data.getJSONObject("daily");
                    JSONObject hourly = data.getJSONObject("hourly");

                    // Próximas horas a partir da hora atual (de 3 em 3h).
                    JSONArray times = hourly.getJSONArray("time");
                    JSONArray temps = hourly.getJSONArray("temperature_2m");
                    JSONArray rains = hourly.optJSONArray("precipitation_probability");
                    JSONArray codes = hourly.getJSONArray("weather_code");
                    String currentTime = current.optString("time", "");
                    int start = 0;
                    for (int i = 0; i < times.length(); i++) {
                        if (times.getString(i).compareTo(currentTime) >= 0) { start = i; break; }
                    }
                    StringBuilder hours = new StringBuilder("Próximas horas:\n");
                    for (int i = start; i < Math.min(times.length(), start + 13); i += 3) {
                        String hour = times.getString(i).substring(11, 16);
                        hours.append(hour).append("  ")
                                .append(weatherIcon(codes.getInt(i))).append(" ")
                                .append(fmt(temps.getDouble(i), 0)).append("°");
                        if (rains != null && !rains.isNull(i)) {
                            hours.append(" · chuva ").append(rains.getInt(i)).append("%");
                        }
                        hours.append("\n");
                    }
                    String tomorrow = "";
                    if (daily.getJSONArray("temperature_2m_max").length() > 1) {
                        tomorrow = "Amanhã: " + weatherIcon(daily.getJSONArray("weather_code").getInt(1))
                                + " máx " + fmt(daily.getJSONArray("temperature_2m_max").getDouble(1), 0)
                                + "° · mín " + fmt(daily.getJSONArray("temperature_2m_min").getDouble(1), 0)
                                + "° · chuva " + daily.getJSONArray("precipitation_probability_max").getInt(1) + "%";
                    }

                    prefs.edit()
                            .putFloat("weather_temp", (float) current.getDouble("temperature_2m"))
                            .putInt("weather_code", current.getInt("weather_code"))
                            .putFloat("weather_max", (float) daily.getJSONArray("temperature_2m_max").getDouble(0))
                            .putFloat("weather_min", (float) daily.getJSONArray("temperature_2m_min").getDouble(0))
                            .putInt("weather_rain", daily.getJSONArray("precipitation_probability_max").getInt(0))
                            .putString("weather_label", label)
                            .putString("weather_hours", hours.toString().trim())
                            .putString("weather_tomorrow", tomorrow)
                            .putLong("weather_updated", System.currentTimeMillis())
                            .apply();
                } catch (Exception e) {
                    // Sem internet: mantém o último clima em cache, sem incomodar.
                    if (force) postToast("Não consegui atualizar o clima (sem internet?)");
                } finally {
                    weatherFetching = false;
                }
            }
        }, "weather").start();
    }

    private Location lastKnownLocation() {
        try {
            if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                    != PackageManager.PERMISSION_GRANTED
                    && checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                    != PackageManager.PERMISSION_GRANTED) return null;
            LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
            if (lm == null) return null;
            Location best = null;
            for (String provider : lm.getProviders(true)) {
                Location loc = lm.getLastKnownLocation(provider);
                if (loc != null && (best == null || loc.getTime() > best.getTime())) best = loc;
            }
            return best;
        } catch (Exception e) {
            return null;
        }
    }

    private JSONObject httpJson(String url) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(8000);
        conn.setRequestProperty("User-Agent", "208Launcher/0.6.0");
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(conn.getInputStream(), "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) sb.append(line);
        reader.close();
        conn.disconnect();
        return new JSONObject(sb.toString());
    }

    // ---------- controle remoto web (HTTP + SSE na rede local) ----------
    private final RemoteServer.Callback remoteCallback = new RemoteServer.Callback() {
        @Override public String getStateJson() {
            return buildRemoteStateJson();
        }

        @Override public void onCommand(final String cmd, final JSONObject payload) {
            ui.post(new Runnable() {
                @Override public void run() {
                    handleRemoteCommand(cmd, payload);
                }
            });
        }

        @Override public void onClientJoined(final String ip) {
            ui.post(new Runnable() {
                @Override public void run() {
                    toast("Controle remoto conectado: " + ip);
                }
            });
        }

        @Override public void onClientsChanged() {
            ui.post(new Runnable() {
                @Override public void run() {
                    if (remoteView != null && remoteView.getVisibility() == View.VISIBLE) {
                        showRemote();
                    }
                }
            });
        }
    };

    private View buildRemote() {
        LinearLayout frame = col();
        frame.setBackgroundColor(bgColor());
        frame.setPadding(px(30), px(20), px(30), px(18));

        boolean running = activeRemoteServer != null && activeRemoteServer.isRunning();
        InetAddress ipAddr = wifiIpv4;

        TextView statusPill = tv(running ? "● Ligado" : (ipAddr != null ? "○ Desligado" : "○ Sem Wi-Fi"),
                16, running ? successColor() : mutedColor(), true);
        statusPill.setPadding(px(18), px(11), px(18), px(11));
        statusPill.setBackground(cardBg(surfaceColor(), outlineVariantColor(), 999));
        statusPill.setElevation(px(2));
        frame.addView(screenHeader("CONTROLE REMOTO", "Acesso pelo celular", statusPill));
        frame.addView(spacer(1, 18));

        if (ipAddr == null) {
            LinearLayout card = col();
            card.setBackground(cardBg(surfaceColor(), outlineVariantColor(), 24));
            card.setPadding(px(28), px(28), px(28), px(28));
            card.setElevation(px(2));
            card.addView(tvDisplay("A central não está em nenhuma rede Wi-Fi", 26, onSurfaceColor(), true));
            card.addView(spacer(1, 10));
            card.addView(tv("Ative o Acesso Pessoal (hotspot) no celular e conecte a central nessa rede Wi-Fi. "
                    + "Assim que conectar, o QR code aparecerá aqui automaticamente.", 17, mutedColor(), false));
            card.addView(spacer(1, 22));
            LinearLayout btns = row();
            btns.addView(chipButton("Conectar ao Wi-Fi", new View.OnClickListener() {
                @Override public void onClick(View v) {
                    try { startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS)); }
                    catch (Exception e) { toast("Não abriu as configurações de Wi-Fi"); }
                }
            }));
            btns.addView(spacer(12, 1));
            btns.addView(chipButton("Verificar novamente", new View.OnClickListener() {
                @Override public void onClick(View v) { showRemote(); }
            }));
            card.addView(btns);
            frame.addView(card, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0));
            return frame;
        }

        if (!running) {
            LinearLayout card = col();
            card.setBackground(cardBg(surfaceColor(), outlineVariantColor(), 24));
            card.setPadding(px(28), px(28), px(28), px(28));
            card.setElevation(px(2));
            card.addView(tvDisplay("Pronto para parear", 26, onSurfaceColor(), true));
            card.addView(spacer(1, 8));
            card.addView(tv("Wi-Fi ativo · IP da central: " + ipAddr.getHostAddress(), 17, primaryColor(), true));
            card.addView(spacer(1, 12));
            card.addView(tv("Ligue o controle remoto para gerar um QR code de sessão. "
                    + "Quando desligado, nenhuma porta fica aberta.", 17, mutedColor(), false));
            card.addView(spacer(1, 22));
            LinearLayout btns = row();
            TextView startBtn = chipButton("Ligar controle remoto", new View.OnClickListener() {
                @Override public void onClick(View v) { startRemoteServer(); }
            });
            startBtn.setBackground(rippleBg(withAlpha(primaryColor(), lightTheme() ? 32 : 56), primaryColor(), 999));
            btns.addView(startBtn);
            btns.addView(spacer(12, 1));
            btns.addView(chipButton("Trocar Wi-Fi", new View.OnClickListener() {
                @Override public void onClick(View v) {
                    try { startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS)); }
                    catch (Exception e) { toast("Não abriu as configurações de Wi-Fi"); }
                }
            }));
            card.addView(btns);
            frame.addView(card, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0));
            return frame;
        }

        // Estado conectado + servidor ligado: QR à esquerda, clientes à direita
        LinearLayout cols = row();
        frame.addView(cols, lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        LinearLayout left = col();
        left.setBackground(cardBg(surfaceColor(), outlineVariantColor(), 24));
        left.setPadding(px(24), px(22), px(24), px(22));
        left.setGravity(Gravity.CENTER_HORIZONTAL);
        left.setElevation(px(2));

        String pairUrl = activeRemoteServer.getPairUrl();
        Bitmap qrBmp = getOrBuildQrBitmap(pairUrl, px(240));
        if (qrBmp != null) {
            FrameLayout qrWrap = new FrameLayout(this);
            qrWrap.setBackground(cardBg(Color.WHITE, outlineVariantColor(), 18));
            qrWrap.setPadding(px(12), px(12), px(12), px(12));
            ImageView qrIv = new ImageView(this);
            qrIv.setImageBitmap(qrBmp);
            qrIv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            qrWrap.addView(qrIv, new FrameLayout.LayoutParams(px(240), px(240)));
            left.addView(qrWrap);
        }
        left.addView(spacer(1, 14));
        TextView urlTv = tv(activeRemoteServer.getBaseUrl(), 18, onSurfaceColor(), true);
        if (fontMono != null) urlTv.setTypeface(fontMono);
        left.addView(urlTv);
        left.addView(spacer(1, 4));
        left.addView(tv("Escaneie o QR com a câmera do celular na mesma rede Wi-Fi", 14, mutedColor(), false));
        left.addView(spacer(1, 16));

        LinearLayout actions = row();
        actions.addView(chipButton("Gerar novo QR", new View.OnClickListener() {
            @Override public void onClick(View v) { rotateRemoteQr(); }
        }));
        actions.addView(spacer(10, 1));
        actions.addView(chipButton("Desligar", new View.OnClickListener() {
            @Override public void onClick(View v) { stopRemoteServer(); }
        }));
        left.addView(actions);
        cols.addView(left, lp(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.05f));
        cols.addView(spacer(16, 1));

        LinearLayout right = col();
        right.setBackground(cardBg(surfaceColor(), outlineVariantColor(), 24));
        right.setPadding(px(24), px(22), px(24), px(22));
        right.setElevation(px(2));

        List<RemoteServer.ClientInfo> clients = activeRemoteServer.getConnectedClients();
        TextView rightTitle = tv("DISPOSITIVOS CONECTADOS (" + clients.size() + ")", 13, primaryColor(), true);
        rightTitle.setLetterSpacing(0.08f);
        right.addView(rightTitle);
        right.addView(spacer(1, 14));

        ScrollView clientScroll = new ScrollView(this);
        LinearLayout clientList = col();
        clientScroll.addView(clientList);
        if (clients.isEmpty()) {
            clientList.addView(tv("Nenhum celular conectado ainda.", 17, onSurfaceColor(), true));
            clientList.addView(spacer(1, 6));
            clientList.addView(tv("Aponte a câmera do celular para o QR code ao lado. "
                    + "Sem o token do QR, nenhum aparelho na rede consegue controlar a central.",
                    15, mutedColor(), false));
        } else {
            SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm:ss", Locale.forLanguageTag("pt-BR"));
            for (RemoteServer.ClientInfo c : clients) {
                LinearLayout item = row();
                item.setGravity(Gravity.CENTER_VERTICAL);
                item.setPadding(px(16), px(12), px(16), px(12));
                item.setBackground(cardBg(surfaceLowColor(), outlineVariantColor(), 14));
                LinearLayout.LayoutParams ipLp = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 0);
                ipLp.bottomMargin = px(8);
                item.setLayoutParams(ipLp);
                TextView ipTv = tv(c.ip, 17, onSurfaceColor(), true);
                if (fontMono != null) ipTv.setTypeface(fontMono);
                item.addView(ipTv, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                item.addView(tv("desde " + timeFmt.format(new Date(c.connectedAtMs)), 14, mutedColor(), false));
                clientList.addView(item);
            }
        }
        right.addView(clientScroll, lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        right.addView(spacer(1, 12));
        right.addView(tv("Comandos ativos: volume, mídia, telas (Home/OBD2/Apps/Config) e tema Claro/Escuro.",
                14, mutedColor(), false));
        cols.addView(right, lp(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        return frame;
    }

    private Bitmap getOrBuildQrBitmap(String url, int sizePx) {
        if (url == null || url.isEmpty()) return null;
        if (url.equals(cachedQrUrl) && cachedQrBitmap != null && !cachedQrBitmap.isRecycled()) {
            return cachedQrBitmap;
        }
        try {
            cachedQrBitmap = QrCodeEncoder.encodeToBitmap(url, sizePx);
            cachedQrUrl = url;
            return cachedQrBitmap;
        } catch (Exception e) {
            return null;
        }
    }

    private void startRemoteServer() {
        refreshWifiAddressNow();
        InetAddress addr = wifiIpv4;
        if (addr == null) {
            toast("Conecte a central a uma rede Wi-Fi primeiro");
            showRemote();
            return;
        }
        try {
            byte[] html = readAssetBytes("remote.html");
            if (activeRemoteServer != null) activeRemoteServer.stop();
            RemoteServer server = new RemoteServer(html, remoteCallback);
            server.start(addr);
            activeRemoteServer = server;
            lastRemoteStateJson = "";
            toast("Controle remoto ligado em " + server.getBaseUrl());
            showRemote();
        } catch (Exception e) {
            toast("Erro ao ligar controle remoto: " + e.getMessage());
        }
    }

    private void stopRemoteServer() {
        if (activeRemoteServer != null) {
            activeRemoteServer.stop();
            activeRemoteServer = null;
        }
        cachedQrUrl = "";
        cachedQrBitmap = null;
        lastRemoteStateJson = "";
        toast("Controle remoto desligado");
        if (remoteView != null && remoteView.getVisibility() == View.VISIBLE) {
            showRemote();
        }
    }

    private void rotateRemoteQr() {
        if (activeRemoteServer == null || !activeRemoteServer.isRunning()) return;
        activeRemoteServer.rotateToken();
        cachedQrUrl = "";
        cachedQrBitmap = null;
        toast("Novo QR gerado — dispositivos anteriores desconectados");
        showRemote();
    }

    private byte[] readAssetBytes(String assetName) throws IOException {
        InputStream in = getAssets().open(assetName);
        try {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    private void registerWifiMonitor() {
        try {
            connectivityManager = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (connectivityManager == null) return;
            refreshWifiAddressNow();
            wifiCallback = new ConnectivityManager.NetworkCallback() {
                @Override public void onAvailable(Network network) {
                    updateWifiFromNetwork(network);
                }

                @Override public void onLinkPropertiesChanged(Network network, LinkProperties lp) {
                    onWifiAddressChanged(extractIpv4(lp));
                }

                @Override public void onLost(Network network) {
                    refreshWifiAddressNow();
                }
            };
            NetworkRequest req = new NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .build();
            connectivityManager.registerNetworkCallback(req, wifiCallback);
        } catch (Exception ignored) { }
    }

    private void unregisterWifiMonitor() {
        if (connectivityManager != null && wifiCallback != null) {
            try { connectivityManager.unregisterNetworkCallback(wifiCallback); }
            catch (Exception ignored) { }
            wifiCallback = null;
        }
    }

    private void refreshWifiAddressNow() {
        if (connectivityManager == null) {
            connectivityManager = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        }
        InetAddress found = null;
        if (connectivityManager != null) {
            try {
                for (Network n : connectivityManager.getAllNetworks()) {
                    NetworkCapabilities caps = connectivityManager.getNetworkCapabilities(n);
                    if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                        found = extractIpv4(connectivityManager.getLinkProperties(n));
                        if (found != null) break;
                    }
                }
            } catch (Exception ignored) { }
        }
        onWifiAddressChanged(found);
    }

    private void updateWifiFromNetwork(Network network) {
        if (connectivityManager == null || network == null) return;
        try {
            onWifiAddressChanged(extractIpv4(connectivityManager.getLinkProperties(network)));
        } catch (Exception ignored) { }
    }

    private static InetAddress extractIpv4(LinkProperties lp) {
        if (lp == null) return null;
        for (LinkAddress la : lp.getLinkAddresses()) {
            InetAddress addr = la.getAddress();
            if (addr instanceof Inet4Address && !addr.isLoopbackAddress()) {
                return addr;
            }
        }
        return null;
    }

    private void onWifiAddressChanged(final InetAddress newAddr) {
        InetAddress prev = wifiIpv4;
        String prevIp = prev != null ? prev.getHostAddress() : null;
        String newIp = newAddr != null ? newAddr.getHostAddress() : null;
        wifiIpv4 = newAddr;
        if (prevIp == null ? newIp == null : prevIp.equals(newIp)) return;

        ui.post(new Runnable() {
            @Override public void run() {
                if (activeRemoteServer != null && activeRemoteServer.isRunning()) {
                    if (newAddr == null) {
                        activeRemoteServer.stop();
                        activeRemoteServer = null;
                        cachedQrUrl = "";
                        cachedQrBitmap = null;
                        toast("Wi-Fi desconectado — controle remoto desligado");
                    } else if (!newAddr.getHostAddress().equals(activeRemoteServer.getHostIp())) {
                        try {
                            activeRemoteServer.start(newAddr);
                            cachedQrUrl = "";
                            cachedQrBitmap = null;
                            toast("IP mudou — QR code atualizado");
                        } catch (Exception e) {
                            activeRemoteServer.stop();
                            activeRemoteServer = null;
                        }
                    }
                }
                if (remoteView != null && remoteView.getVisibility() == View.VISIBLE) {
                    showRemote();
                }
            }
        });
    }

    private void handleRemoteCommand(String cmd, JSONObject payload) {
        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if ("volume.set".equals(cmd) && am != null) {
            int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            int target = Math.max(0, Math.min(max, payload.optInt("value", 0)));
            am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0);
        } else if ("volume.step".equals(cmd) && am != null) {
            int step = payload.optInt("value", 0);
            if (step != 0) {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                        step > 0 ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER,
                        AudioManager.FLAG_SHOW_UI);
            }
        } else if ("volume.mute".equals(cmd) && am != null) {
            boolean muted = am.isStreamMute(AudioManager.STREAM_MUSIC);
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                    muted ? AudioManager.ADJUST_UNMUTE : AudioManager.ADJUST_MUTE, 0);
        } else if ("media.playPause".equals(cmd)) {
            dispatchMediaAction(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
        } else if ("media.next".equals(cmd)) {
            dispatchMediaAction(KeyEvent.KEYCODE_MEDIA_NEXT);
        } else if ("media.previous".equals(cmd)) {
            dispatchMediaAction(KeyEvent.KEYCODE_MEDIA_PREVIOUS);
        } else if ("screen.show".equals(cmd)) {
            String target = payload.optString("value", "home");
            if (highwayOverlay != null && highwayOverlay.getVisibility() == View.VISIBLE) {
                highwayOverlay.setVisibility(View.GONE);
            }
            if ("home".equals(target)) showHome();
            else if ("obd".equals(target)) showObd();
            else if ("apps".equals(target)) showDrawer();
            else if ("settings".equals(target)) showSettings();
        } else if ("theme.set".equals(cmd)) {
            String target = payload.optString("value", "");
            boolean wantLight = "light".equals(target);
            if (("light".equals(target) || "dark".equals(target)) && wantLight != lightTheme()) {
                toggleTheme();
                return;
            }
        }
        pushRemoteStateIfChanged(true);
    }

    private void dispatchMediaAction(int keyCode) {
        if (MediaListenerService.transport(keyCode)) return;
        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if (am != null) {
            am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, keyCode));
            am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, keyCode));
        }
    }

    private String buildRemoteStateJson() {
        try {
            JSONObject rootObj = new JSONObject();
            AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                rootObj.put("volume", am.getStreamVolume(AudioManager.STREAM_MUSIC));
                rootObj.put("maxVolume", am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
                rootObj.put("muted", am.isStreamMute(AudioManager.STREAM_MUSIC));
            } else {
                rootObj.put("volume", 0);
                rootObj.put("maxVolume", 15);
                rootObj.put("muted", false);
            }
            JSONObject media = new JSONObject();
            media.put("title", MediaListenerService.title != null ? MediaListenerService.title : "");
            media.put("artist", MediaListenerService.artist != null ? MediaListenerService.artist : "");
            media.put("app", MediaListenerService.appName != null ? MediaListenerService.appName : "");
            media.put("playing", MediaListenerService.playing);
            rootObj.put("media", media);
            rootObj.put("theme", lightTheme() ? "light" : "dark");
            rootObj.put("screen", currentScreenName);
            rootObj.put("accent", String.format(Locale.US, "#%06X", (0xFFFFFF & primaryColor())));
            rootObj.put("version", appVersionName());
            return rootObj.toString();
        } catch (Exception e) {
            return "{}";
        }
    }

    private void pushRemoteStateIfChanged(boolean force) {
        RemoteServer server = activeRemoteServer;
        if (server == null || !server.isRunning()) return;
        String json = buildRemoteStateJson();
        if (force || !json.equals(lastRemoteStateJson)) {
            lastRemoteStateJson = json;
            server.broadcastState(json);
        }
    }

}
