package com.vishnu.networkbooster;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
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
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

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
        menu("🏠 Room Signal Mapping", "कमरे में सबसे अच्छी जगह खोजें", v -> showRoom());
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

    // ---------- Room Signal Mapping ----------

    private SharedPreferences prefs() {
        return getSharedPreferences("room", MODE_PRIVATE);
    }

    private JSONArray spots() {
        try {
            return new JSONArray(prefs().getString("spots", "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    /** उसी नाम और नेटवर्क की पुरानी reading बदल देता है। */
    private void saveSpot(JSONObject spot) {
        JSONArray old = spots(), updated = new JSONArray();
        for (int i = 0; i < old.length(); i++) {
            JSONObject o = old.optJSONObject(i);
            if (o == null || (o.optString("name").equals(spot.optString("name"))
                    && o.optString("network").equals(spot.optString("network")))) continue;
            updated.put(o);
        }
        updated.put(spot);
        prefs().edit().putString("spots", updated.toString()).apply();
    }

    private void showRoom() {
        screen("Room Signal Mapping", "जिस जगह हैं वहाँ खड़े रहें और उसका बटन दबाएँ। हर reading में लगभग 5 MB तक data लगता है।");
        TextView status = text(page, "", 15, ACCENT);
        for (String name : new String[] {"बेड के पास", "खिड़की के पास", "कमरे के बाहर"}) {
            button("📍 " + name, v -> measure(name, status));
        }
        button("➕ अपनी जगह का नाम लिखें", v -> {
            EditText input = new EditText(this);
            input.setHint("जैसे: रसोई, छत");
            new AlertDialog.Builder(this)
                    .setTitle("जगह का नाम")
                    .setView(input)
                    .setPositiveButton("जाँचें", (d, w) -> {
                        String name = input.getText().toString().trim();
                        if (!name.isEmpty()) measure(name, status);
                    })
                    .setNegativeButton("रद्द", null)
                    .show();
        });
        results("Wi-Fi", true);
        results("Mobile", false);
        if (spots().length() > 0) {
            button("सारी readings मिटाएँ", v -> new AlertDialog.Builder(this)
                    .setMessage("सारी readings मिटा दें?")
                    .setPositiveButton("हाँ", (d, w) -> {
                        prefs().edit().remove("spots").apply();
                        showRoom();
                    })
                    .setNegativeButton("नहीं", null)
                    .show());
        }
    }

    private void measure(String name, TextView status) {
        Net.Status s = net.status();
        if (!s.connected || !(s.wifi || s.mobile)) {
            status.setText("पहले Wi-Fi या Mobile data से जुड़ें।");
            return;
        }
        if (!startWork()) return;
        final AtomicBoolean token = cancelled;
        final boolean wifi = s.wifi;
        status.setText(name + ": जाँच हो रही है, वहीं रुकें…");
        new Thread(() -> {
            List<Double> signals = new ArrayList<>(), pings = new ArrayList<>();
            Net.ping();
            for (int i = 0; i < 5 && !token.get(); i++) {
                int dbm = net.signalDbm(wifi);
                // average() ऋणात्मक मान छोड़ता है, इसलिए dBm को धनात्मक करके रखते हैं
                if (dbm != Logic.NO_SIGNAL) signals.add((double) -dbm);
                pings.add(Net.ping());
                try {
                    Thread.sleep(600);
                } catch (InterruptedException e) {
                    break;
                }
            }
            double mbps = Net.speed(false, 5_000_000, 5000, token, null);
            double signal = Logic.average(signals);
            ui(token, () -> {
                endWork();
                Net.Status now = net.status();
                if (now.wifi != wifi) {
                    status.setText("जाँच के बीच नेटवर्क बदल गया। दोबारा जाँचें।");
                    return;
                }
                try {
                    JSONObject spot = new JSONObject();
                    spot.put("name", name);
                    spot.put("network", wifi ? "Wi-Fi" : "Mobile");
                    spot.put("dbm", signal < 0 ? Logic.NO_SIGNAL : (int) -Math.round(signal));
                    spot.put("ping", Logic.average(pings));
                    spot.put("mbps", mbps);
                    saveSpot(spot);
                    showRoom();
                } catch (JSONException e) {
                    status.setText("Reading save नहीं हो सकी।");
                }
            });
        }).start();
    }

    private void results(String network, boolean wifi) {
        JSONArray all = spots();
        List<JSONObject> list = new ArrayList<>();
        double bestMbps = 0;
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o != null && network.equals(o.optString("network"))) {
                list.add(o);
                bestMbps = Math.max(bestMbps, o.optDouble("mbps", -1));
            }
        }
        if (list.isEmpty()) return;
        final double best = bestMbps;
        list.sort((a, b) -> Double.compare(spotScore(b, wifi, best), spotScore(a, wifi, best)));
        TextView heading = text(page, network + " — सबसे अच्छी जगह ऊपर", 18, TEXT);
        heading.setPadding(0, dp(20), 0, 0);
        for (int i = 0; i < list.size(); i++) {
            JSONObject o = list.get(i);
            int dbm = o.optInt("dbm", Logic.NO_SIGNAL);
            LinearLayout box = card();
            boolean winner = i == 0 && list.size() > 1;
            text(box, (winner ? "🏆 " : "") + o.optString("name"), 17, winner ? GOOD : TEXT);
            text(box, "Signal: " + (dbm == Logic.NO_SIGNAL ? "—" : dbm + " dBm (" + Logic.quality(dbm, wifi) + ")"), 14, MUTED);
            text(box, "Download: " + number(o.optDouble("mbps", -1), "Mbps")
                    + "   Ping: " + number(o.optDouble("ping", -1), "ms"), 14, MUTED);
        }
    }

    private static double spotScore(JSONObject o, boolean wifi, double bestMbps) {
        return Logic.score(Logic.percent(o.optInt("dbm", Logic.NO_SIGNAL), wifi),
                o.optDouble("mbps", -1), o.optDouble("ping", -1), true, bestMbps);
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
