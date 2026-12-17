package org.jestron.charm;

import org.bukkit.potion.PotionEffectType;

/** Bir charm'in tek bir efekti. Degismez. */
public final class CharmEffect {

    static final int MAX_AMPLIFIER = 127;
    static final int MAX_DURATION_TICKS = Text.MAX_SECONDS * 20;

    private final PotionEffectType type;
    private final String key;
    private final int durationTicks;
    private final int amplifier;
    private final CharmSlot slot;

    public CharmEffect(PotionEffectType type, int durationTicks, int amplifier, CharmSlot slot) {
        this.type = type;
        this.key = EffectTypes.key(type);
        this.durationTicks = Math.max(1, Math.min(MAX_DURATION_TICKS, durationTicks));
        this.amplifier = Math.max(0, Math.min(MAX_AMPLIFIER, amplifier));
        this.slot = slot;
    }

    /** "strength:60:0:HAND" (1.0'daki "INCREASE_DAMAGE:60:0:HAND" da gecerlidir). */
    static CharmEffect deserialize(String text) {
        String[] parts = text.split(":");
        int n = parts.length;
        if (n < 4) throw new IllegalArgumentException("eksik alan");
        PotionEffectType type = EffectTypes.find(parts[n - 4]);
        if (type == null) throw new IllegalArgumentException("bilinmeyen efekt " + parts[n - 4]);
        return new CharmEffect(type, Integer.parseInt(parts[n - 3].trim()), Integer.parseInt(parts[n - 2].trim()),
                CharmSlot.valueOf(parts[n - 1].trim()));
    }

    public String serialize() {
        return key + ':' + durationTicks + ':' + amplifier + ':' + slot.name();
    }

    boolean sameTarget(CharmEffect other) {
        return slot == other.slot && key.equals(other.key);
    }

    /** Ayni tur iki charm'dan gelirse seviyesi yuksek, esitse suresi uzun olan kazanir. */
    static CharmEffect stronger(CharmEffect a, CharmEffect b) {
        if (a.amplifier != b.amplifier) return a.amplifier > b.amplifier ? a : b;
        return b.durationTicks > a.durationTicks ? b : a;
    }

    public PotionEffectType getType() {
        return type;
    }

    public String getKey() {
        return key;
    }

    public int getDurationTicks() {
        return durationTicks;
    }

    public int getAmplifier() {
        return amplifier;
    }

    public CharmSlot getSlot() {
        return slot;
    }
}
