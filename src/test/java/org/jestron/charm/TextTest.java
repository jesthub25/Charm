package org.jestron.charm;

import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextTest {

    @Test
    void sureler() {
        assertEquals(3, Text.parseSeconds("3"));
        assertEquals(3, Text.parseSeconds("3s"));
        assertEquals(3, Text.parseSeconds("3SN"));
        assertEquals(120, Text.parseSeconds("2m"));
        assertEquals(120, Text.parseSeconds("2dk"));
        assertEquals(86400, Text.parseSeconds("24h"));
        for (String bad : new String[]{"", "0", "0s", "-3", "3x", "s", "25h", "999999999h", "99999999999", "3 s"}) {
            assertEquals(-1, Text.parseSeconds(bad), bad);
        }
    }

    @Test
    void sureYazimi() {
        assertEquals("3sn", Text.formatTicks(60));
        assertEquals("1sn", Text.formatTicks(21));
        assertEquals("1dk 30sn", Text.formatTicks(1800));
        assertEquals("1sa", Text.formatTicks(72000));
    }

    @Test
    void sayilar() {
        assertEquals(5, Text.parseInt("5", 1, 10));
        assertEquals(-1, Text.parseInt("11", 1, 10));
        assertEquals(-1, Text.parseInt("abc", 1, 10));
        assertEquals(-1, Text.parseInt("99999999999", 1, 10));
    }

    @Test
    void turkceDilAyarindaBozulmaz() {
        Locale old = Locale.getDefault();
        Locale.setDefault(new Locale("tr", "TR"));
        try {
            assertEquals("invisibility", EffectTypes.normalize("INVISIBILITY"));
            assertEquals("strength", EffectTypes.normalize("minecraft:INCREASE_DAMAGE"));
            assertEquals("gogus", Text.fold("GÖĞÜS"));
            assertEquals("kaldir", Text.fold("KALDIR"));
            assertEquals("kaldir", Text.fold("kaldır"));
        } finally {
            Locale.setDefault(old);
        }
    }

    @Test
    void yerler() {
        assertEquals(EnumSet.of(CharmSlot.HAND), CharmSlot.parse("SAĞ"));
        assertEquals(EnumSet.of(CharmSlot.OFF_HAND), CharmSlot.parse("left"));
        assertEquals(EnumSet.of(CharmSlot.HAND, CharmSlot.OFF_HAND), CharmSlot.parse("iki"));
        assertEquals(EnumSet.of(CharmSlot.CHEST), CharmSlot.parse("göğüs"));
        assertTrue(CharmSlot.parse("xyz").isEmpty());
    }

    @Test
    void renkler() {
        assertEquals("§aMerhaba", Text.color("&aMerhaba"));
        assertEquals("§x§f§f§0§0§a§aX", Text.color("&#ff00aaX"));
        assertEquals("düz", Text.color("düz"));
    }
}
