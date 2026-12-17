package org.jestron.charm;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/** Eklentinin ana sinifi: parcalari kurar ve birbirine baglar. */
public final class Charm extends JavaPlugin {

    private static Charm instance;

    private Settings settings;
    private Messages messages;
    private CharmManager charmManager;
    private EffectEngine engine;
    private BukkitTask engineTask;

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        settings = new Settings(getConfig());
        messages = new Messages(this);

        charmManager = new CharmManager(new CharmStorage(this));
        charmManager.loadInitial();

        engine = new EffectEngine(this, charmManager);
        charmManager.setChangeListener(engine::requestRefreshAll);

        CharmCommand executor = new CharmCommand(this);
        PluginCommand command = getCommand("charm");
        if (command != null) {
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }

        PluginManager pm = getServer().getPluginManager();
        pm.registerEvents(engine, this);
        pm.registerEvents(new CharmMenuListener(this), this);
        pm.registerEvents(new CharmItemListener(this), this);

        startEngineTask();
        getLogger().info("Charm etkin: " + charmManager.size() + " charm yuklendi.");
    }

    @Override
    public void onDisable() {
        if (engine != null) engine.shutdown();
        if (charmManager != null) charmManager.close();
        CharmMenu.closeAll();
        instance = null;
    }

    /** Ayar, mesaj ve charm dosyalarini yeniden okur. charms.yml bozuksa false doner ve eski kayitlar korunur. */
    boolean reloadAll() {
        saveDefaultConfig();
        reloadConfig();
        settings = new Settings(getConfig());
        messages = new Messages(this);
        boolean ok = charmManager.reload();
        startEngineTask();
        engine.requestRefreshAll();
        return ok;
    }

    void refreshEffects() {
        engine.requestRefreshAll();
    }

    private void startEngineTask() {
        if (engineTask != null) engineTask.cancel();
        engineTask = getServer().getScheduler().runTaskTimer(this, engine, 20L, settings.interval);
    }

    public static Charm getInstance() {
        return instance;
    }

    public CharmManager getCharmManager() {
        return charmManager;
    }

    Settings settings() {
        return settings;
    }

    Messages messages() {
        return messages;
    }
}
