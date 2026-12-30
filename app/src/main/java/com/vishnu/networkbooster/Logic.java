package com.vishnu.networkbooster;

import java.util.List;

/** Android से अलग हिसाब-किताब, ताकि इसे कंप्यूटर पर भी test किया जा सके। */
final class Logic {
    static final int NO_SIGNAL = Integer.MIN_VALUE;

    private Logic() {}

    static String quality(int dbm, boolean wifi) {
        if (dbm == NO_SIGNAL) return "पता नहीं";
        int[] t = wifi ? new int[] {-55, -67, -75} : new int[] {-85, -100, -110};
        if (dbm >= t[0]) return "बहुत अच्छा";
        if (dbm >= t[1]) return "ठीक";
        if (dbm >= t[2]) return "कमज़ोर";
        return "बहुत कमज़ोर";
    }

    /** dBm को 0..100 में बदलता है। */
    static int percent(int dbm, boolean wifi) {
        if (dbm == NO_SIGNAL) return 0;
        int min = wifi ? -90 : -125;
        int max = wifi ? -40 : -70;
        return Math.max(0, Math.min(100, (dbm - min) * 100 / (max - min)));
    }

    /** विफल sample -1 होता है और औसत में नहीं गिना जाता। कोई sample न हो तो -1। */
    static double average(List<Double> samples) {
        double sum = 0;
        int n = 0;
        for (double s : samples) {
            if (s >= 0) { sum += s; n++; }
        }
        return n == 0 ? -1 : sum / n;
    }

    /** लगातार दो सफल ping के बीच का औसत फ़र्क। */
    static double jitter(List<Double> samples) {
        double sum = 0, previous = -1;
        int n = 0;
        for (double s : samples) {
            if (s < 0) continue;
            if (previous >= 0) { sum += Math.abs(s - previous); n++; }
            previous = s;
        }
        return n == 0 ? -1 : sum / n;
    }

    static int lossPercent(List<Double> samples) {
        if (samples.isEmpty()) return 0;
        int lost = 0;
        for (double s : samples) if (s < 0) lost++;
        return Math.round(lost * 100f / samples.size());
    }

    static String stability(List<Double> samples) {
        int loss = lossPercent(samples);
        double jitter = jitter(samples);
        if (loss == 100) return "इंटरनेट बिल्कुल नहीं चल रहा";
        if (loss > 10) return "अस्थिर — इंटरनेट बार-बार कट रहा है";
        if (loss > 0 || jitter > 30) return "थोड़ा अस्थिर — call या game में अटक सकता है";
        return "स्थिर — कनेक्शन ठीक चल रहा है";
    }

    static String generation(String cellClass) {
        switch (cellClass) {
            case "CellInfoNr": return "5G";
            case "CellInfoLte": return "4G (LTE)";
            case "CellInfoWcdma":
            case "CellInfoTdscdma": return "3G";
            case "CellInfoGsm":
            case "CellInfoCdma": return "2G";
            default: return "Mobile network";
        }
    }

    /** पिछले 3 सेकंड बनाम उससे पहले के 5 सेकंड (हर 0.3 सेकंड का sample)। 1 बेहतर, -1 कमज़ोर, 0 वैसा ही। */
    static int trend(List<Integer> history) {
        int size = history.size();
        if (size < 27) return 0;
        double recent = mean(history.subList(size - 10, size));
        double earlier = mean(history.subList(size - 27, size - 10));
        if (recent == 0 || earlier == 0) return 0;
        return recent - earlier >= 3 ? 1 : earlier - recent >= 3 ? -1 : 0;
    }

    /** NO_SIGNAL को छोड़कर औसत; कुछ न हो तो 0 (असली dBm हमेशा ऋणात्मक होता है)। */
    private static double mean(List<Integer> values) {
        double sum = 0;
        int n = 0;
        for (int v : values) {
            if (v != NO_SIGNAL) { sum += v; n++; }
        }
        return n == 0 ? 0 : sum / n;
    }

    /** graph का {नीचे, ऊपर}; कम से कम minSpan चौड़ा। कोई मान न हो तो null। */
    static double[] range(List<Double> values, double minSpan) {
        double low = Double.MAX_VALUE, high = -Double.MAX_VALUE;
        for (double v : values) {
            if (Double.isNaN(v)) continue;
            low = Math.min(low, v);
            high = Math.max(high, v);
        }
        if (low > high) return null;
        double span = Math.max(minSpan, (high - low) * 1.2);
        double bottom = (low + high - span) / 2;
        if (low >= 0) bottom = Math.max(0, bottom); // speed शून्य से नीचे नहीं
        return new double[] {bottom, bottom + span};
    }

    static final class Checks {
        boolean airplane, connected, wifi, captivePortal, vpn;
        int signalDbm = NO_SIGNAL;
        /** null = router से जवाब जाँचा नहीं जा सका */
        Boolean gatewayReachable;
        boolean ipReachable, dnsWorks, webWorks;
    }

    static String diagnose(Checks c) {
        if (c.airplane && !c.connected) {
            return "समस्या फ़ोन की setting में है: Airplane mode चालू है। उसे बंद करें।";
        }
        if (!c.connected) {
            return "फ़ोन किसी नेटवर्क से जुड़ा ही नहीं है। Wi-Fi या Mobile data चालू करें।";
        }
        if (c.captivePortal) {
            return "इस Wi-Fi में login करना बाकी है। Browser खोलकर login पेज पूरा करें।";
        }
        String weak = "";
        if (c.signalDbm != NO_SIGNAL && percent(c.signalDbm, c.wifi) < 35) {
            weak = "\n\nसाथ ही signal कमज़ोर है — "
                    + (c.wifi ? "router के पास जाकर देखें।" : "खिड़की के पास या बाहर जाकर देखें।");
        }
        if (c.webWorks) {
            return "इंटरनेट चल रहा है।" + (weak.isEmpty() ? " कोई बड़ी समस्या नहीं मिली।" : weak);
        }
        if (c.ipReachable && !c.dnsWorks) {
            return "संभावित कारण: DNS की दिक्कत। Settings में Private DNS को Automatic करें या network दोबारा जोड़ें।" + weak;
        }
        if (c.vpn) {
            return "संभावित कारण: VPN। उसे बंद करके दोबारा जाँचें।" + weak;
        }
        if (c.ipReachable) {
            return "इंटरनेट आधा चल रहा है: server तक पहुँच है पर web पेज नहीं खुल रहा। थोड़ी देर बाद दोबारा जाँचें।" + weak;
        }
        if (c.wifi) {
            if (Boolean.TRUE.equals(c.gatewayReachable)) {
                return "संभावित कारण: Wi-Fi ठीक है, पर router के आगे इंटरनेट बंद है। Router restart करें या internet provider से पूछें।" + weak;
            }
            return "संभावित कारण: फ़ोन और router के बीच दिक्कत। Wi-Fi दोबारा जोड़ें या router restart करें।" + weak;
        }
        return "संभावित कारण: Mobile network की दिक्कत (data खत्म, कमज़ोर coverage या operator की खराबी)। Data balance और APN जाँचें।" + weak;
    }
}
