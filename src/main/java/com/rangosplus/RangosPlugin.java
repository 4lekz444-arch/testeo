package com.rangosplus;

import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import net.kyori.adventure.text.Component;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.List;

public final class RangosPlugin extends JavaPlugin {

    private RankManager manager;
    private FileConfiguration messages;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadMessages();

        manager = new RankManager(this);
        manager.load();

        getServer().getPluginManager().registerEvents(new PlayerListener(this, manager), this);

        PluginCommand command = getCommand("rank");
        if (command != null) {
            RankCommand executor = new RankCommand(this, manager);
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }

        long period = Math.max(5, getConfig().getLong("expiry-check-seconds", 30)) * 20L;
        getServer().getScheduler().runTaskTimer(this, manager::checkExpirations, period, period);

        manager.refreshAll();
        getLogger().info("RangosPlus activado con " + manager.getRanksSorted().size() + " rangos.");
    }

    @Override
    public void onDisable() {
        if (manager != null) {
            manager.shutdown();
        }
    }

    /** Recarga config, mensajes y rangos desde disco. */
    public void reloadAll() {
        reloadConfig();
        loadMessages();
        manager.load();
        manager.refreshAll();
    }

    private void loadMessages() {
        File file = new File(getDataFolder(), "messages.yml");
        if (!file.exists()) {
            saveResource("messages.yml", false);
        }
        messages = YamlConfiguration.loadConfiguration(file);
        InputStream in = getResource("messages.yml");
        if (in != null) {
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                messages.setDefaults(YamlConfiguration.loadConfiguration(reader));
            } catch (IOException ignored) {
                // sin valores por defecto, se usa el archivo tal cual
            }
        }
    }

    /** Texto crudo de un mensaje con las sustituciones {clave} -> valor (pares). */
    public String raw(String key, String... replacements) {
        String text = messages.getString(key, "&cMensaje faltante: " + key);
        for (int i = 0; i + 1 < replacements.length; i += 2) {
            text = text.replace(replacements[i], replacements[i + 1]);
        }
        return text;
    }

    public List<String> rawList(String key) {
        return messages.getStringList(key);
    }

    /** Mensaje con el prefijo del plugin. */
    public Component msg(String key, String... replacements) {
        return TextUtil.color(messages.getString("prefix", "") + raw(key, replacements));
    }

    /** Mensaje sin prefijo. */
    public Component line(String key, String... replacements) {
        return TextUtil.color(raw(key, replacements));
    }

    public RankManager getManager() {
        return manager;
    }
}
