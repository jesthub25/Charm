package org.jestron.charm;

import org.bukkit.ChatColor;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Metin, sure ve renk yardimcilari. Sunucunun dil ayarindan (tr_TR) etkilenmez. */
final class Text {

    static final int MAX_SECONDS = 24 * 60 * 60;

    private static final Pattern HEX = Pattern.compile("&#([0-9a-fA-F]{6})");
    private static final Pattern DURATION = Pattern.compile("(\\d{1,9})([a-z]*)");

    private Text() {
    }

    static String color(String text) {
        if (text.indexOf('&') < 0) return text;
        Matcher matcher = HEX.matcher(text);
        StringBuffer out = new StringBuffer();
        while (matcher.find()) {
            StringBuilder hex = new StringBuilder("&x");
            for (char ch : matcher.group(1).toCharArray()) hex.append('&').append(ch);
            matcher.appendReplacement(out, hex.toString());
        }
        matcher.appendTail(out);
        return ChatColor.translateAlternateColorCodes('&', out.toString());
    }

    /** Kucuk harfe cevirir ve Turkce harfleri sadelestirir: "SAĞ" -> "sag", "GÖĞÜS" -> "gogus". */
    static String fold(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            switch (ch) {
                case 'ı': case 'I': case 'İ': out.append('i'); break;
                case 'ğ': case 'Ğ': out.append('g'); break;
                case 'ü': case 'Ü': out.append('u'); break;
                case 'ş': case 'Ş': out.append('s'); break;
                case 'ö': case 'Ö': out.append('o'); break;
                case 'ç': case 'Ç': out.append('c'); break;
                default: out.append(Character.toLowerCase(ch));
            }
        }
        return out.toString();
    }

    /** "3", "3s", "3sn", "2m", "2dk", "1h", "1sa" -> saniye. Gecersizse -1. */
    static int parseSeconds(String input) {
        Matcher matcher = DURATION.matcher(fold(input));
        if (!matcher.matches()) return -1;
        long factor;
        switch (matcher.group(2)) {
            case "": case "s": case "sn": factor = 1; break;
            case "m": case "dk": factor = 60; break;
            case "h": case "sa": factor = 3600; break;
            default: return -1;
        }
        long seconds = Long.parseLong(matcher.group(1)) * factor;
        return seconds < 1 || seconds > MAX_SECONDS ? -1 : (int) seconds;
    }

    /** Tam sayi okur; gecersiz veya aralik disiysa -1 doner. */
    static int parseInt(String input, int min, int max) {
        try {
            int value = Integer.parseInt(input.trim());
            return value < min || value > max ? -1 : value;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    static String formatTicks(int ticks) {
        int seconds = Math.max(1, ticks / 20);
        int h = seconds / 3600, m = seconds % 3600 / 60, s = seconds % 60;
        StringBuilder out = new StringBuilder();
        if (h > 0) out.append(h).append("sa ");
        if (m > 0) out.append(m).append("dk ");
        if (s > 0 || out.length() == 0) out.append(s).append("sn");
        return out.toString().trim();
    }

    static String lower(String text) {
        return text.toLowerCase(Locale.ROOT);
    }
}
