package com.vishnu.networkbooster;

import java.util.Arrays;

public class LogicTest {
    static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    public static void main(String[] args) {
        check(Logic.quality(-50, true).equals("बहुत अच्छा"), "wifi quality");
        check(Logic.quality(-115, false).equals("बहुत कमज़ोर"), "mobile quality");
        check(Logic.percent(-200, true) == 0 && Logic.percent(-10, true) == 100, "percent bounds");
        check(Logic.average(Arrays.asList(10.0, -1.0, 20.0)) == 15, "average skips failures");
        check(Logic.jitter(Arrays.asList(10.0, -1.0, 16.0, 14.0)) == 4, "jitter");
        check(Logic.lossPercent(Arrays.asList(1.0, -1.0, 1.0, 1.0)) == 25, "loss");
        check(Logic.stability(Arrays.asList(-1.0, -1.0)).contains("बिल्कुल"), "all lost");
        check(Logic.generation("CellInfoLte").startsWith("4G"), "generation");
        java.util.List<Integer> walk = new java.util.ArrayList<>();
        for (int i = 0; i < 17; i++) walk.add(-105);
        for (int i = 0; i < 10; i++) walk.add(-95);
        check(Logic.trend(walk) == 1, "trend up");
        java.util.Collections.reverse(walk);
        check(Logic.trend(walk) == -1, "trend down");

        double[] r = Logic.range(Arrays.asList(-102.0, Double.NaN, -100.0), 10);
        check(r[0] == -106 && r[1] == -96, "graph zoom");
        check(Logic.range(Arrays.asList(0.0, 1.0), 4)[0] == 0, "graph floor");

        Logic.Checks c = new Logic.Checks();
        check(Logic.diagnose(c).contains("जुड़ा ही नहीं"), "no network");
        c.airplane = true;
        check(Logic.diagnose(c).contains("Airplane"), "airplane");
        c.airplane = false;
        c.connected = true;
        c.wifi = true;
        c.gatewayReachable = true;
        check(Logic.diagnose(c).contains("router के आगे"), "upstream");
        c.gatewayReachable = false;
        check(Logic.diagnose(c).contains("फ़ोन और router के बीच"), "local wifi");
        c.ipReachable = true;
        check(Logic.diagnose(c).contains("DNS"), "dns");
        c.webWorks = true;
        check(Logic.diagnose(c).startsWith("इंटरनेट चल रहा है"), "working");
        System.out.println("सारे tests पास");
    }
}
