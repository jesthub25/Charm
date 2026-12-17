package org.jestron.charm;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EffectTimingTest {

    /** Esyayi surekli elde tutan bir oyuncuyu tick tick oynatir ve etki sayisini doner. */
    private static int simulate(String key, int amplifier, int configured, int interval, int ticks) {
        int period = EffectTiming.period(key, amplifier);
        int threshold = EffectTiming.refreshThreshold(key, interval);
        int target = EffectTiming.appliedDuration(configured, threshold, interval);
        int remaining = 0, hits = 0;
        for (int t = 0; t < ticks; t++) {
            if (t % interval == 0 && remaining <= threshold) {
                remaining = remaining == 0 ? EffectTiming.initial(target, period) : EffectTiming.renewed(remaining, target, period);
            }
            assertTrue(remaining > 0, key + " kesildi, tick " + t);
            if (remaining % period == 0) hits++;
            remaining--;
        }
        return hits;
    }

    @Test
    void periyodikEfektlerNormalHizdaCalisir() {
        for (int interval : new int[]{5, 20, 33, 100}) {
            for (int seconds : new int[]{1, 3, 5, 10, 60}) {
                for (int amplifier = 0; amplifier < 5; amplifier++) {
                    for (String key : new String[]{"regeneration", "poison", "wither"}) {
                        int period = EffectTiming.period(key, amplifier);
                        assertEquals(6000 / period, simulate(key, amplifier, seconds * 20, interval, 6000), 1,
                                key + " " + amplifier + " " + seconds + "s/" + interval);
                    }
                }
            }
        }
    }

    @Test
    void geceGorusuTitremez() {
        int interval = 20;
        int threshold = EffectTiming.refreshThreshold("night_vision", interval);
        // En kotu durumda efekt esigin hemen ustundeyken bir kontrol daha beklenir.
        assertTrue(threshold + 1 - interval > 200);
        assertTrue(EffectTiming.appliedDuration(60, threshold, interval) > threshold);
    }

    @Test
    void yuksekSeviyedeTasmaOlmaz() {
        assertEquals(1, EffectTiming.period("regeneration", 127));
        assertEquals(1, EffectTiming.period("speed", 0));
    }
}
