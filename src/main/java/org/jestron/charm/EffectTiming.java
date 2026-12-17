package org.jestron.charm;

/**
 * Efekt surelerinin hesabi (Bukkit'ten bagimsiz, test edilebilir).
 * <p>
 * Yenilenme/Zehir/Solma, kalan sure belli bir sayiya bolundugunde etki eder. Suresi her saniye basa sarilirsa
 * hic etki etmeyebilir veya normalden hizli etki eder; burada yenilemeler bu ritmi bozmayacak sekilde hizalanir.
 */
final class EffectTiming {

    private EffectTiming() {
    }

    /** Efektin kac tickte bir etki ettigi; surekli etki edenlerde 1. */
    static int period(String key, int amplifier) {
        int base;
        switch (key) {
            case "regeneration": base = 50; break;
            case "wither": base = 40; break;
            case "poison": base = 25; break;
            default: return 1;
        }
        return Math.max(1, amplifier > 30 ? 1 : base >> amplifier);
    }

    /** Kalan sure bu degere dusunce efekt yenilenir. Gece gorusu son 10 saniyede titredigi icin erken yenilenir. */
    static int refreshThreshold(String key, int interval) {
        int threshold = interval + 10;
        return key.equals("night_vision") ? Math.max(threshold, 200 + interval + 10) : threshold;
    }

    /** Efektin verilecegi sure: ayarlanan sure, ama iki kontrol arasinda bitmeyecek kadar uzun. */
    static int appliedDuration(int configured, int threshold, int interval) {
        return Math.max(configured, threshold + interval);
    }

    /** Ilk uygulama: esyayi tekrar tekrar alip birakarak aninda etki elde edilemez, once tam bir periyot beklenir. */
    static int initial(int duration, int period) {
        return period <= 1 ? duration : duration - duration % period + period - 1;
    }

    /** Yenileme: kalan sureye tam sayida periyot eklenir, ritim bozulmaz. */
    static int renewed(int remaining, int duration, int period) {
        if (period <= 1 || remaining <= 0) return duration;
        int steps = Math.max(1, (duration - remaining + period - 1) / period);
        return remaining + steps * period;
    }
}
