package com.vishnu.networkbooster;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.wifi.WifiInfo;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;


import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

public class MainActivity extends Activity {
    private static final int BG = 0xFF0B1220, CARD = 0xFF172033, ACCENT = 0xFF22D3EE,
            TEXT = 0xFFF1F5F9, MUTED = 0xFF94A3B8, GOOD = 0xFF34D399, BAD = 0xFFF87171;

    private final Handler main = new Handler(Looper.getMainLooper());
    private Net net;
    private LinearLayout page;
    private boolean onHome = true;
    /** screen बदलने पर true हो जाता है, ताकि पुराना test रुक जाए */
    private AtomicBoolean cancelled = new AtomicBoolean();
    private boolean busy;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        net = new Net(this);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        showHome();
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {
                    Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, 1);
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (onHome) super.onBackPressed();
        else showHome();
    }

    @Override
    protected void onStop() {
        super.onStop();
        // ऐप पीछे जाने पर test और data खर्च बंद
        if (!onHome) showHome();
    }

    // ---------- UI के छोटे helper ----------

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void screen(String title, String subtitle) {
        cancelled.set(true);
        cancelled = new AtomicBoolean();
        main.removeCallbacksAndMessages(null);
        busy = false;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        onHome = false;
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(16), dp(20), dp(16), dp(24));
        scroll.addView(page);
        setContentView(scroll);
        text(page, title, 24, TEXT).setTypeface(Typeface.DEFAULT_BOLD);
        if (subtitle != null) text(page, subtitle, 14, MUTED);
    }

    private TextView text(LinearLayout parent, String value, int sp, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        view.setPadding(0, dp(3), 0, dp(3));
        parent.addView(view);
        return view;
    }

    private LinearLayout card() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(14), dp(16), dp(14));
        box.setBackground(rounded(CARD));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(12);
        page.addView(box, lp);
        return box;
    }

    private GradientDrawable rounded(int color) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(14));
        return shape;
    }

    private TextView button(String label, View.OnClickListener action) {
        TextView view = new TextView(this);
        view.setText(label);
        view.setTextSize(16);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setTextColor(BG);
        view.setGravity(android.view.Gravity.CENTER);
        view.setPadding(dp(12), dp(14), dp(12), dp(14));
        view.setBackground(rounded(ACCENT));
        view.setOnClickListener(action);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(12);
        page.addView(view, lp);
        return view;
    }

    private TextView row(LinearLayout box, String label, String value) {
        text(box, label, 13, MUTED);
        TextView v = text(box, value, 17, TEXT);
        v.setPadding(0, 0, 0, dp(8));
        return v;
    }

    private static String number(double value, String unit) {
        if (value < 0) return "—";
        return String.format(Locale.US, value < 10 ? "%.1f %s" : "%.0f %s", value, unit);
    }

    /** background में काम; screen बदल चुकी हो तो UI update नहीं होता। */
    private void ui(AtomicBoolean token, Runnable action) {
        main.post(() -> {
            if (!token.get()) action.run();
        });
    }

    private boolean startWork() {
        if (busy) return false;
        busy = true;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        return true;
    }

    private void endWork() {
        busy = false;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    // ---------- Home ----------

    private void showHome() {
        screen("Network Booster Pro", "अपने नेटवर्क की असली हालत जानें");
        onHome = true;
        menu("📊 Smart Network Analyzer", "नेटवर्क की पूरी जानकारी", v -> showAnalyzer());
        menu("📶 Signal Strength Monitor", "Signal live, dBm में", v -> showSignal());
        menu("⚡ Internet Speed Test", "Download, Upload, Ping, Jitter", v -> showSpeed());
        menu("📈 Network Stability Test", "इंटरनेट कट रहा है या स्थिर है", v -> showStability());
        menu("🩺 Auto Network Diagnosis", "समस्या कहाँ है", v -> showDiagnosis());
        menu("🏠 Room Signal Mapping", "घूमते हुए live network देखें", v -> showRoom());
        menu("🔄 Network दोबारा जोड़ें", "Android की settings के ज़रिए", v -> showOptimize());
    }

    private void menu(String title, String subtitle, View.OnClickListener action) {
        LinearLayout box = card();
        text(box, title, 18, TEXT).setTypeface(Typeface.DEFAULT_BOLD);
        text(box, subtitle, 13, MUTED);
        box.setOnClickListener(action);
    }

    // ---------- Analyzer ----------

    private void showAnalyzer() {
        screen("Network Analyzer", null);
        Net.Status s = net.status();
        LinearLayout box = card();
        if (!s.connected) {
            text(box, "कोई नेटवर्क जुड़ा नहीं है", 18, BAD);
        } else {
            row(box, "कनेक्शन", s.wifi ? "Wi-Fi" : s.mobile ? "Mobile data" : "अन्य");
            row(box, "इंटरनेट", s.validated ? "Android के अनुसार चल रहा है" : "पुष्टि नहीं हुई");
            if (s.wifi) {
                WifiInfo info = net.wifiInfo();
                if (info != null) {
                    String name = info.getSSID();
                    if (name != null && !name.contains("unknown")) row(box, "Wi-Fi का नाम", name.replace("\"", ""));
                    if (info.getLinkSpeed() > 0) row(box, "Link speed (router तक)", info.getLinkSpeed() + " Mbps");
                    if (info.getFrequency() > 0) {
                        int f = info.getFrequency();
                        row(box, "Band", (f < 3000 ? "2.4 GHz" : f < 5900 ? "5 GHz" : "6 GHz") + " (" + f + " MHz)");
                    }
                }
            } else {
                row(box, "Operator", net.operator());
            }
            int dbm = net.signalDbm(s.wifi);
            if (dbm != Logic.NO_SIGNAL) row(box, "Signal", dbm + " dBm — " + Logic.quality(dbm, s.wifi));
            row(box, "अनुमानित क्षमता (Android)", "↓ " + number(s.downKbps / 1000.0, "Mbps")
                    + "   ↑ " + number(s.upKbps / 1000.0, "Mbps"));
            row(box, "Data सीमित (metered)", s.metered ? "हाँ" : "नहीं");
            row(box, "VPN", s.vpn ? "चालू" : "बंद");
            if (!s.addresses.isEmpty()) row(box, "IP address", s.addresses);
            if (!s.dns.isEmpty()) row(box, "DNS", s.dns);
        }
        button("दोबारा जाँचें", v -> showAnalyzer());
    }

    // ---------- Signal monitor ----------

    private void showSignal() {
        screen("Signal Monitor", "हर सेकंड update होता है");
        LinearLayout box = card();
        TextView type = text(box, "", 14, MUTED);
        TextView value = text(box, "—", 48, ACCENT);
        TextView label = text(box, "", 18, TEXT);
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        box.addView(bar, new LinearLayout.LayoutParams(-1, dp(18)));
        TextView range = text(box, "", 13, MUTED);
        text(page, "Mobile signal के लिए Location की अनुमति दें और फ़ोन की Location चालू रखें।", 13, MUTED);
        final AtomicBoolean token = cancelled;
        final int[] minMax = {0, Integer.MIN_VALUE};
        final boolean[] lastWifi = {false};
        main.post(new Runnable() {
            @Override
            public void run() {
                if (token.get()) return;
                Net.Status s = net.status();
                if (s.wifi != lastWifi[0]) {
                    lastWifi[0] = s.wifi;
                    minMax[0] = 0;
                    minMax[1] = Integer.MIN_VALUE;
                }
                int dbm = net.signalDbm(s.wifi);
                type.setText(s.wifi ? "Wi-Fi" : "Mobile network — " + net.operator());
                value.setText(dbm == Logic.NO_SIGNAL ? "—" : dbm + " dBm");
                label.setText(Logic.quality(dbm, s.wifi));
                bar.setProgress(Logic.percent(dbm, s.wifi));
                if (dbm != Logic.NO_SIGNAL) {
                    minMax[0] = Math.min(minMax[0], dbm);
                    minMax[1] = Math.max(minMax[1], dbm);
                    range.setText("सबसे कम " + minMax[0] + " • सबसे ज़्यादा " + minMax[1] + " dBm");
                }
                main.postDelayed(this, 1000);
            }
        });
    }

    // ---------- Speed test ----------

    private void showSpeed() {
        screen("Speed Test", "एक test में लगभग 70 MB तक data लग सकता है (Cloudflare server)");
        LinearLayout box = card();
        TextView ping = row(box, "Ping", "—");
        TextView jitter = row(box, "Jitter", "—");
        TextView down = row(box, "Download", "—");
        TextView up = row(box, "Upload", "—");
        TextView status = text(page, "", 14, MUTED);
        button("Test शुरू करें", v -> {
            if (!startWork()) return;
            final AtomicBoolean token = cancelled;
            for (TextView t : new TextView[] {ping, jitter, down, up}) t.setText("—");
            status.setText("Ping जाँच रहे हैं…");
            new Thread(() -> {
                List<Double> pings = new ArrayList<>();
                Net.ping(); // पहली request में connection बनने का समय लगता है
                for (int i = 0; i < 8 && !token.get(); i++) pings.add(Net.ping());
                double average = Logic.average(pings);
                ui(token, () -> {
                    ping.setText(number(average, "ms"));
                    jitter.setText(number(Logic.jitter(pings), "ms"));
                });
                if (average < 0) {
                    ui(token, () -> {
                        status.setText("Server तक पहुँच नहीं हुई। इंटरनेट जाँचें।");
                        endWork();
                    });
                    return;
                }
                ui(token, () -> status.setText("Download जाँच रहे हैं…"));
                double d = Net.speed(false, 50_000_000, 8000, token, m -> ui(token, () -> down.setText(number(m, "Mbps"))));
                ui(token, () -> {
                    down.setText(number(d, "Mbps"));
                    status.setText("Upload जाँच रहे हैं…");
                });
                double u = Net.speed(true, 20_000_000, 8000, token, m -> ui(token, () -> up.setText(number(m, "Mbps"))));
                ui(token, () -> {
                    up.setText(number(u, "Mbps"));
                    status.setText("Test पूरा हुआ");
                    endWork();
                });
            }).start();
        });
    }

    // ---------- Stability ----------

    private void showStability() {
        screen("Stability Test", "लगभग 1 मिनट तक हर 2 सेकंड में जाँच (बहुत कम data)");
        LinearLayout box = card();
        TextView progress = row(box, "जाँच", "0 / 30");
        TextView loss = row(box, "विफल (packet loss जैसा)", "—");
        TextView ping = row(box, "औसत ping", "—");
        TextView jitter = row(box, "Jitter", "—");
        TextView dots = text(box, "", 20, TEXT);
        TextView verdict = text(page, "", 17, ACCENT);
        button("Test शुरू करें", v -> {
            if (!startWork()) return;
            final AtomicBoolean token = cancelled;
            dots.setText("");
            verdict.setText("");
            new Thread(() -> {
                List<Double> samples = new ArrayList<>();
                for (int i = 1; i <= 30 && !token.get(); i++) {
                    long started = System.currentTimeMillis();
                    double ms = Net.ping();
                    samples.add(ms);
                    List<Double> copy = new ArrayList<>(samples);
                    int count = i;
                    ui(token, () -> {
                        progress.setText(count + " / 30");
                        loss.setText(Logic.lossPercent(copy) + "%");
                        ping.setText(number(Logic.average(copy), "ms"));
                        jitter.setText(number(Logic.jitter(copy), "ms"));
                        dots.append(ms < 0 ? "✕ " : "● ");
                    });
                    try {
                        Thread.sleep(Math.max(0, 2000 - (System.currentTimeMillis() - started)));
                    } catch (InterruptedException e) {
                        break;
                    }
                }
                ui(token, () -> {
                    verdict.setText(Logic.stability(samples));
                    endWork();
                });
            }).start();
        });
    }

    // ---------- Diagnosis ----------

    private void showDiagnosis() {
        screen("Auto Diagnosis", "फ़ोन, Wi-Fi/Mobile network और इंटरनेट — एक-एक करके जाँच");
        LinearLayout box = card();
        TextView verdict = text(page, "", 17, ACCENT);
        button("जाँच शुरू करें", v -> {
            if (!startWork()) return;
            final AtomicBoolean token = cancelled;
            box.removeAllViews();
            verdict.setText("जाँच हो रही है…");
            Net.Status s = net.status();
            Logic.Checks c = new Logic.Checks();
            c.airplane = net.airplaneMode();
            c.connected = s.connected;
            c.wifi = s.wifi;
            c.vpn = s.vpn;
            c.captivePortal = s.captivePortal;
            c.signalDbm = s.connected ? net.signalDbm(s.wifi) : Logic.NO_SIGNAL;
            check(box, "Airplane mode बंद", !c.airplane);
            check(box, "नेटवर्क से जुड़ा", c.connected);
            new Thread(() -> {
                if (c.connected) {
                    if (c.wifi) c.gatewayReachable = Net.pingGateway(s.gateway);
                    c.ipReachable = Net.reachable("1.1.1.1", 443) || Net.reachable("8.8.8.8", 53);
                    c.dnsWorks = Net.dnsWorks();
                    c.webWorks = Net.ping() >= 0;
                }
                ui(token, () -> {
                    if (c.connected) {
                        if (c.gatewayReachable != null) check(box, "Router से जवाब", c.gatewayReachable);
                        check(box, "इंटरनेट server तक पहुँच", c.ipReachable);
                        check(box, "DNS", c.dnsWorks);
                        check(box, "Web request", c.webWorks);
                    }
                    verdict.setText(Logic.diagnose(c));
                    endWork();
                });
            }).start();
        });
    }

    private void check(LinearLayout box, String label, boolean ok) {
        text(box, (ok ? "✓  " : "✕  ") + label, 16, ok ? GOOD : BAD);
    }

    // ---------- Room Signal Mapping (live) ----------

    /** live scan में इतना data लगने पर अपने-आप रुकता है */
    private static final long LIVE_DATA_LIMIT = 100_000_000;

    private void showRoom() {
        screen("Live Room Scanner", "फ़ोन लेकर धीरे-धीरे घूमें। हर जगह 3-4 सेकंड रुकें।");
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        LinearLayout signalBox = card();
        TextView type = text(signalBox, "…", 22, TEXT);
        type.setTypeface(Typeface.DEFAULT_BOLD);
        TextView value = text(signalBox, "—", 48, ACCENT);
        TextView label = text(signalBox, "", 17, TEXT);
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        signalBox.addView(bar, new LinearLayout.LayoutParams(-1, dp(18)));
        TextView trend = text(signalBox, "", 18, MUTED);

        LinearLayout speedBox = card();
        TextView speed = row(speedBox, "अभी की net speed (अनुमान)", "जाँच रहे हैं…");
        TextView ping = row(speedBox, "Ping", "—");

        LinearLayout graphBox = card();
        text(graphBox, "पिछले 1 मिनट का signal (दायाँ = अभी)", 13, MUTED);
        SignalGraph graph = new SignalGraph(this);
        graphBox.addView(graph, new LinearLayout.LayoutParams(-1, dp(90)));

        LinearLayout bestBox = card();
        TextView bestSignal = row(bestBox, "सबसे अच्छा signal", "—");
        TextView bestSpeed = row(bestBox, "सबसे तेज़ speed", "—");

        TextView used = text(page, "", 13, MUTED);
        final AtomicBoolean token = cancelled;
        final AtomicBoolean paused = new AtomicBoolean();
        final AtomicLong bytes = new AtomicLong();
        /* [0] सबसे अच्छा dBm, [1] उसका समय, [2] सबसे तेज़ Mbps, [3] उसका समय */
        final double[] best = {Logic.NO_SIGNAL, 0, -1, 0};
        final String[] network = {""};
        final List<Integer> history = new ArrayList<>();

        TextView toggle = button("⏸ रोकें", null);
        toggle.setOnClickListener(v -> {
            paused.set(!paused.get());
            if (!paused.get()) bytes.set(0);
            toggle.setText(paused.get() ? "▶ फिर शुरू करें" : "⏸ रोकें");
        });
        button("नए कमरे के लिए reset करें", v -> showRoom());

        // signal: हर आधे सेकंड में, इसमें data खर्च नहीं होता
        main.post(new Runnable() {
            @Override
            public void run() {
                if (token.get()) return;
                main.postDelayed(this, 500);
                used.setText(String.format(Locale.US, "Speed जाँच में लगा data: %.1f MB (100 MB पर अपने-आप रुकेगा)",
                        bytes.get() / 1e6));
                if (paused.get()) return;
                Net.Status s = net.status();
                Net.Signal now = net.signal(s.wifi);
                String name = !s.connected ? "कोई network नहीं" : now.type;
                String kind = s.wifi ? "Wi-Fi" : "Mobile";
                if (!kind.equals(network[0])) {
                    // Wi-Fi और Mobile के आँकड़ों की आपस में तुलना नहीं होती
                    network[0] = kind;
                    history.clear();
                    best[0] = Logic.NO_SIGNAL;
                    best[2] = -1;
                }
                type.setText(name);
                value.setText(now.dbm == Logic.NO_SIGNAL ? "—" : now.dbm + " dBm");
                label.setText(Logic.quality(now.dbm, s.wifi));
                bar.setProgress(Logic.percent(now.dbm, s.wifi));
                history.add(now.dbm);
                if (history.size() > 120) history.remove(0);
                graph.show(history, s.wifi);
                int change = Logic.trend(history);
                trend.setText(change > 0 ? "⬆ पहले से बेहतर जगह" : change < 0 ? "⬇ पहले से कमज़ोर जगह" : "↔ लगभग वैसा ही");
                trend.setTextColor(change > 0 ? GOOD : change < 0 ? BAD : MUTED);
                long time = System.currentTimeMillis();
                if (now.dbm != Logic.NO_SIGNAL && now.dbm >= best[0]) {
                    best[0] = now.dbm;
                    best[1] = time;
                }
                if (best[0] != Logic.NO_SIGNAL) bestSignal.setText((int) best[0] + " dBm — " + ago(time, best[1]));
                bestSpeed.setText(best[2] < 0 ? "—" : number(best[2], "Mbps") + " — " + ago(time, best[3]));
            }
        });

        // speed: छोटे-छोटे download से
        new Thread(() -> {
            while (!token.get()) {
                if (!paused.get()) {
                    String before = network[0];
                    double ms = Net.ping();
                    double mbps = ms < 0 ? 0 : Math.max(0, Net.speed(false, 500_000, 1500, token, null, bytes));
                    ui(token, () -> {
                        if (paused.get()) return;
                        ping.setText(number(ms, "ms"));
                        speed.setText(ms < 0 ? "इंटरनेट नहीं मिल रहा" : number(mbps, "Mbps"));
                        if (before.equals(network[0]) && mbps > best[2] && mbps > 0) {
                            best[2] = mbps;
                            best[3] = System.currentTimeMillis();
                        }
                        if (bytes.get() >= LIVE_DATA_LIMIT) toggle.performClick();
                    });
                }
                try {
                    Thread.sleep(1500);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }).start();
    }

    private static String ago(long now, double then) {
        long seconds = (now - (long) then) / 1000;
        return seconds < 2 ? "अभी इसी जगह" : seconds + " सेकंड पहले";
    }

    /** हर sample की एक पट्टी; ऊँची पट्टी = अच्छा signal। */
    private final class SignalGraph extends View {
        private final Paint paint = new Paint();
        private List<Integer> samples = new ArrayList<>();
        private boolean wifi;

        SignalGraph(Context context) {
            super(context);
        }

        void show(List<Integer> values, boolean isWifi) {
            samples = values;
            wifi = isWifi;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float width = getWidth() / 120f;
            float start = getWidth() - samples.size() * width;
            for (int i = 0; i < samples.size(); i++) {
                int percent = Logic.percent(samples.get(i), wifi);
                paint.setColor(percent >= 60 ? GOOD : percent >= 35 ? ACCENT : BAD);
                float x = start + i * width;
                canvas.drawRect(x, getHeight() - Math.max(2, getHeight() * percent / 100f),
                        x + width * 0.8f, getHeight(), paint);
            }
        }
    }

    // ---------- Reconnect ----------

    private void showOptimize() {
        screen("Network दोबारा जोड़ें", "कोई ऐप signal को बढ़ा नहीं सकता। दोबारा जुड़ने से अटका हुआ कनेक्शन ठीक हो सकता है। Android इसके लिए आपको खुद switch दबाने देता है।");
        LinearLayout box = card();
        text(box, "1. Airplane mode 10 सेकंड चालू करके बंद करें\n2. Wi-Fi बंद करके दोबारा चालू करें\n3. Router 30 सेकंड के लिए बंद करें\n4. फिर भी दिक्कत हो तो Diagnosis चलाएँ", 16, TEXT);
        button("Internet / Wi-Fi panel", v -> openSettings(
                Build.VERSION.SDK_INT >= 29 ? "android.settings.panel.action.INTERNET_CONNECTIVITY"
                        : Settings.ACTION_WIFI_SETTINGS));
        button("Airplane mode settings", v -> openSettings(Settings.ACTION_AIRPLANE_MODE_SETTINGS));
        button("Mobile network settings", v -> openSettings(Settings.ACTION_DATA_ROAMING_SETTINGS));
    }

    private void openSettings(String action) {
        try {
            startActivity(new Intent(action));
        } catch (ActivityNotFoundException e) {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }
}
