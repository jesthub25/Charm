package org.jestron.charm;

import org.bukkit.command.CommandSender;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** messages.yml. Dosyada eksik olan satirlar icin jar icindeki varsayilanlar kullanilir. */
final class Messages {

    private final YamlConfiguration config = new YamlConfiguration();
    private final String prefix;

    Messages(Charm plugin) {
        File file = new File(plugin.getDataFolder(), "messages.yml");
        if (!file.exists()) plugin.saveResource("messages.yml", false);
        try {
            config.load(file);
        } catch (IOException | InvalidConfigurationException e) {
            plugin.getLogger().warning("messages.yml okunamadi, varsayilan mesajlar kullaniliyor: " + e.getMessage());
        }
        try (InputStream in = plugin.getResource("messages.yml")) {
            if (in != null) {
                config.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8)));
            }
        } catch (IOException ignored) {
            // Jar ici akis kapatilirken olusan hata onemsizdir.
        }
        prefix = Text.color(raw("onek"));
    }

    private String raw(String key) {
        String value = config.getString(key);
        return value == null ? "" : value;
    }

    /** @param pairs "ad", "deger", "ad", "deger" ... seklinde yer tutucular */
    String get(String key, String... pairs) {
        return fill(Text.color(raw(key)), pairs);
    }

    List<String> list(String key, String... pairs) {
        List<String> out = new ArrayList<>();
        for (String line : config.getStringList(key)) out.add(fill(Text.color(line), pairs));
        return out;
    }

    void send(CommandSender to, String key, String... pairs) {
        String text = get(key, pairs);
        if (!text.isEmpty()) to.sendMessage(prefix + text);
    }

    /** On eksiz gonderir (liste ve yardim satirlari). */
    void sendPlain(CommandSender to, String key, String... pairs) {
        String text = get(key, pairs);
        if (!text.isEmpty()) to.sendMessage(text);
    }

    String effectName(CharmEffect effect) {
        String name = raw("efektler." + effect.getKey());
        return name.isEmpty() ? effect.getKey() : Text.color(name);
    }

    String slotName(CharmSlot slot) {
        String name = raw("yerler." + slot.name());
        return name.isEmpty() ? slot.name() : Text.color(name);
    }

    String status(CharmData charm) {
        return get(charm.isActive() ? "durum-aktif" : "durum-pasif");
    }

    String effectLine(String key, CharmEffect effect) {
        return get(key,
                "efekt", effectName(effect),
                "seviye", Integer.toString(effect.getAmplifier() + 1),
                "sure", Text.formatTicks(effect.getDurationTicks()),
                "yer", slotName(effect.getSlot()));
    }

    private static String fill(String text, String... pairs) {
        for (int i = 0; i + 1 < pairs.length; i += 2) text = text.replace('{' + pairs[i] + '}', pairs[i + 1]);
        return text;
    }
}
