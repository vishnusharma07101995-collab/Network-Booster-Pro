package com.vishnu.networkbooster;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.RouteInfo;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.provider.Settings;
import android.telephony.CellInfo;
import android.telephony.PhoneStateListener;
import android.telephony.SignalStrength;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/** फ़ोन से नेटवर्क की जानकारी और इंटरनेट की जाँच। */
final class Net {
    private static final String SERVER = "https://speed.cloudflare.com";

    private final Context context;
    private final ConnectivityManager connectivity;
    private final WifiManager wifiManager;
    private final TelephonyManager telephony;

    Net(Context context) {
        this.context = context.getApplicationContext();
        connectivity = (ConnectivityManager) this.context.getSystemService(Context.CONNECTIVITY_SERVICE);
        wifiManager = (WifiManager) this.context.getSystemService(Context.WIFI_SERVICE);
        telephony = (TelephonyManager) this.context.getSystemService(Context.TELEPHONY_SERVICE);
    }

    static final class Status {
        boolean connected, wifi, mobile, vpn, validated, captivePortal, metered;
        int downKbps, upKbps;
        String addresses = "", dns = "", gateway;
    }

    Status status() {
        Status s = new Status();
        Network network = connectivity.getActiveNetwork();
        if (network == null) return s;
        NetworkCapabilities caps = connectivity.getNetworkCapabilities(network);
        if (caps == null) return s;
        s.connected = true;
        s.wifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
        s.mobile = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR);
        s.vpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
        s.validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        s.captivePortal = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL);
        s.metered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED);
        s.downKbps = caps.getLinkDownstreamBandwidthKbps();
        s.upKbps = caps.getLinkUpstreamBandwidthKbps();
        LinkProperties link = connectivity.getLinkProperties(network);
        if (link != null) {
            StringBuilder a = new StringBuilder(), d = new StringBuilder();
            for (Object o : link.getLinkAddresses()) {
                String text = String.valueOf(o);
                if (text.startsWith("fe80")) continue;
                if (a.length() > 0) a.append('\n');
                a.append(text);
            }
            for (InetAddress address : link.getDnsServers()) {
                if (d.length() > 0) d.append('\n');
                d.append(address.getHostAddress());
            }
            for (RouteInfo route : link.getRoutes()) {
                InetAddress g = route.getGateway();
                if (route.isDefaultRoute() && g instanceof Inet4Address && !g.isAnyLocalAddress()) {
                    s.gateway = g.getHostAddress();
                }
            }
            s.addresses = a.toString();
            s.dns = d.toString();
        }
        return s;
    }

    @SuppressWarnings("deprecation")
    WifiInfo wifiInfo() {
        return wifiManager.getConnectionInfo();
    }

    boolean airplaneMode() {
        return Settings.Global.getInt(context.getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 0) == 1;
    }

    String operator() {
        String name = telephony == null ? null : telephony.getNetworkOperatorName();
        return name == null || name.isEmpty() ? "पता नहीं" : name;
    }

    static final class Signal {
        int dbm = Logic.NO_SIGNAL;
        String type = "Mobile network";
    }

    /** चालू नेटवर्क का signal dBm में; न मिले तो Logic.NO_SIGNAL। */
    int signalDbm(boolean wifi) {
        return signal(wifi).dbm;
    }

    /** modem से सीधे आया ताज़ा signal: हर technology का dBm */
    private final Map<String, Integer> live = new LinkedHashMap<>();
    private PhoneStateListener listener;
    private TelephonyManager listening;

    /** getAllCellInfo पुराना (cached) मान दे सकता है, इसलिए बदलाव होते ही खबर लेते हैं। Main thread से बुलाएँ। */
    @SuppressWarnings("deprecation")
    void startListening() {
        if (telephony == null || listener != null) return;
        listening = dataTelephony();
        listener = new PhoneStateListener() {
            @Override
            public void onSignalStrengthsChanged(SignalStrength strength) {
                live.clear();
                try {
                    // Android 10+ का method
                    List<?> parts = (List<?>) SignalStrength.class.getMethod("getCellSignalStrengths").invoke(strength);
                    for (Object part : parts) {
                        int dbm = (Integer) part.getClass().getMethod("getDbm").invoke(part);
                        if (dbm < 0 && dbm > -150) {
                            String kind = part.getClass().getSimpleName().replace("CellSignalStrength", "CellInfo");
                            live.put(Logic.generation(kind), dbm);
                        }
                    }
                } catch (ReflectiveOperationException e) {
                    live.clear(); // पुराने Android पर cell info से ही पढ़ेंगे
                }
            }
        };
        listening.listen(listener, PhoneStateListener.LISTEN_SIGNAL_STRENGTHS);
    }

    @SuppressWarnings("deprecation")
    void stopListening() {
        if (listener != null) listening.listen(listener, PhoneStateListener.LISTEN_NONE);
        listener = null;
        live.clear();
    }

    /** signal और network का प्रकार (Wi-Fi band या 2G/3G/4G/5G)। */
    Signal signal(boolean wifi) {
        Signal result = new Signal();
        if (wifi) {
            result.type = "Wi-Fi";
            WifiInfo info = wifiInfo();
            if (info == null) return result;
            int f = info.getFrequency();
            if (f > 0) result.type += f < 3000 ? " 2.4 GHz" : f < 5900 ? " 5 GHz" : " 6 GHz";
            int rssi = info.getRssi();
            if (rssi > -127 && rssi < 0) result.dbm = rssi;
            return result;
        }
        readCells(result);
        if (!live.isEmpty()) {
            Map.Entry<String, Integer> first = live.entrySet().iterator().next();
            if (result.dbm == Logic.NO_SIGNAL) result.type = first.getKey();
            Integer same = null;
            for (Map.Entry<String, Integer> e : live.entrySet()) {
                if (result.type.startsWith(e.getKey())) same = e.getValue();
            }
            result.dbm = same != null ? same : first.getValue();
        }
        return result;
    }

    private void readCells(Signal result) {
        try {
            List<CellInfo> cells = telephony.getAllCellInfo();
            if (cells == null) return;
            String dataSim = dataOperatorCode();
            boolean bestMatches = false, nrNearby = false;
            String bestType = null;
            for (CellInfo cell : cells) {
                // class का नाम technology बताता है, जैसे CellInfoLte
                String kind = cell.getClass().getSimpleName();
                if (!cell.isRegistered()) {
                    if (kind.equals("CellInfoNr")) nrNearby = true;
                    continue;
                }
                // हर technology की class अलग है, पर method के नाम एक जैसे हैं
                Object strength = cell.getClass().getMethod("getCellSignalStrength").invoke(cell);
                int dbm = (Integer) strength.getClass().getMethod("getDbm").invoke(strength);
                if (dbm >= 0 || dbm <= -150) continue;
                // दो SIM हों तो data वाली SIM को पहले रखें
                boolean matches = dataSim.equals(cellOperatorCode(cell));
                if (result.dbm == Logic.NO_SIGNAL || (matches && !bestMatches)
                        || (matches == bestMatches && dbm > result.dbm)) {
                    result.dbm = dbm;
                    bestMatches = matches;
                    bestType = Logic.generation(kind);
                }
            }
            if (bestType != null) {
                result.type = bestType;
                if (nrNearby && bestType.startsWith("4G")) result.type += " (पास में 5G भी)";
            }
        } catch (SecurityException e) {
            return;
        } catch (ReflectiveOperationException e) {
            return;
        }
    }

    private String dataOperatorCode() {
        return String.valueOf(dataTelephony().getNetworkOperator());
    }

    private TelephonyManager dataTelephony() {
        TelephonyManager data = telephony;
        try {
            // Android 7+ के methods; reflection से ताकि पुराने android.jar पर भी build हो
            int id = (Integer) SubscriptionManager.class.getMethod("getDefaultDataSubscriptionId").invoke(null);
            if (id >= 0) {
                data = (TelephonyManager) TelephonyManager.class
                        .getMethod("createForSubscriptionId", int.class).invoke(telephony, id);
            }
        } catch (ReflectiveOperationException e) {
            data = telephony;
        }
        return data;
    }

    private static String cellOperatorCode(CellInfo cell) {
        try {
            Object identity = cell.getClass().getMethod("getCellIdentity").invoke(cell);
            Object mcc = identity.getClass().getMethod("getMccString").invoke(identity);
            Object mnc = identity.getClass().getMethod("getMncString").invoke(identity);
            return String.valueOf(mcc) + mnc;
        } catch (ReflectiveOperationException e) {
            return ""; // पुराने Android पर यह method नहीं है
        }
    }

    private static HttpURLConnection open(String url) throws java.io.IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(4000);
        c.setReadTimeout(4000);
        c.setUseCaches(false);
        return c;
    }

    private static void drain(InputStream in) throws java.io.IOException {
        byte[] buffer = new byte[4096];
        while (in.read(buffer) != -1) { /* खाली करें */ }
        in.close();
    }

    /** एक छोटी request का समय (ms)। विफल हो तो -1। */
    static double ping() {
        try {
            long start = System.nanoTime();
            HttpURLConnection c = open(SERVER + "/__down?bytes=0");
            if (c.getResponseCode() != 200) return -1;
            drain(c.getInputStream());
            return (System.nanoTime() - start) / 1e6;
        } catch (java.io.IOException e) {
            return -1;
        }
    }

    interface Progress {
        void update(double mbps);
    }

    /** Download या upload speed (Mbps)। समय या data की सीमा पर रुकता है। विफल हो तो -1। */
    static double speed(final boolean upload, final long maxBytes, final int millis,
                        final AtomicBoolean cancelled, Progress progress) {
        return speed(upload, maxBytes, millis, cancelled, progress, null);
    }

    static double speed(final boolean upload, final long maxBytes, final int millis,
                        final AtomicBoolean cancelled, Progress progress, AtomicLong used) {
        final AtomicLong total = new AtomicLong();
        final long start = System.nanoTime();
        final long deadline = start + millis * 1000000L;
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            Thread t = new Thread(() -> {
                byte[] buffer = new byte[16 * 1024];
                while (!cancelled.get() && total.get() < maxBytes && System.nanoTime() < deadline) {
                    try {
                        if (upload) {
                            HttpURLConnection c = open(SERVER + "/__up");
                            c.setDoOutput(true);
                            c.setRequestMethod("POST");
                            int size = 256 * 1024;
                            c.setFixedLengthStreamingMode(size);
                            OutputStream out = c.getOutputStream();
                            for (int sent = 0; sent < size; sent += buffer.length) out.write(buffer);
                            out.close();
                            if (c.getResponseCode() != 200) return;
                            drain(c.getInputStream());
                            total.addAndGet(size);
                        } else {
                            HttpURLConnection c = open(SERVER + "/__down?bytes=2000000");
                            if (c.getResponseCode() != 200) return;
                            InputStream in = c.getInputStream();
                            int n;
                            while ((n = in.read(buffer)) != -1) {
                                total.addAndGet(n);
                                if (cancelled.get() || total.get() >= maxBytes
                                        || System.nanoTime() >= deadline) break;
                            }
                            in.close();
                        }
                    } catch (java.io.IOException e) {
                        return;
                    }
                }
            });
            t.start();
            threads.add(t);
        }
        for (Thread t : threads) {
            while (t.isAlive()) {
                try {
                    t.join(200);
                } catch (InterruptedException e) {
                    cancelled.set(true);
                }
                if (progress != null && total.get() > 0) progress.update(mbps(total.get(), start));
            }
        }
        if (used != null) used.addAndGet(total.get());
        return total.get() == 0 ? -1 : mbps(total.get(), start);
    }

    private static double mbps(long bytes, long startNanos) {
        return bytes * 8.0 / ((System.nanoTime() - startNanos) / 1e9) / 1e6;
    }

    static boolean reachable(String ip, int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(ip, port), 3000);
            return true;
        } catch (java.io.IOException e) {
            return false;
        }
    }

    static boolean dnsWorks() {
        try {
            InetAddress.getByName("www.google.com");
            return true;
        } catch (java.io.IOException e) {
            return false;
        }
    }

    /** Router को ping करता है। जाँच ही न हो सके तो null। */
    static Boolean pingGateway(String gateway) {
        if (gateway == null) return null;
        try {
            Process p = new ProcessBuilder("/system/bin/ping", "-c", "3", "-W", "2", gateway)
                    .redirectErrorStream(true).start();
            BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream()));
            while (reader.readLine() != null) { /* पूरा output पढ़ें */ }
            return p.waitFor() == 0;
        } catch (java.io.IOException e) {
            return null;
        } catch (InterruptedException e) {
            return null;
        }
    }
}
