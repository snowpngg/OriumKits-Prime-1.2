package dev.oivoid.oriumskits;

import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class OriumsKits extends JavaPlugin {
    private KitManager manager;
    private MenuManager menus;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        mergeConfigDefaults();
        manager = new KitManager(this);
        manager.load();
        menus = new MenuManager(this);
        getServer().getPluginManager().registerEvents(menus, this);
        KitCommand cmd = new KitCommand(this);
        PluginCommand pc = getCommand("kit");
        if (pc != null) {
            pc.setExecutor(cmd);
            pc.setTabCompleter(cmd);
        }
        getLogger().info("OriumsKits ativado - by oiVoid | " + manager.kits().size() + " kits carregados.");
    }

    @Override
    public void onDisable() {
        if (manager != null) {
            manager.saveKits();
            manager.saveData();
        }
    }

    public void reload() {
        reloadConfig();
        mergeConfigDefaults();
        manager.load();
    }

    /** Adiciona chaves novas do config.yml padrão sem sobrescrever nada que o dono já editou. */
    private void mergeConfigDefaults() {
        getConfig().options().copyDefaults(true);
        saveConfig();
    }

    public KitManager manager() { return manager; }
    public MenuManager menus() { return menus; }

    public String raw(String key, String... kv) {
        String s = getConfig().getString("messages." + key, "<red>Mensagem ausente: " + key);
        for (int i = 0; i + 1 < kv.length; i += 2) s = s.replace("{" + kv[i] + "}", kv[i + 1]);
        return s;
    }

    public Component msg(String key, String... kv) {
        return Util.mm(getConfig().getString("prefix", "") + raw(key, kv));
    }

    public void send(CommandSender s, String key, String... kv) {
        s.sendMessage(msg(key, kv));
    }

    public void sound(Player p, String key) {
        String s = getConfig().getString("sounds." + key);
        if (s != null && !s.isBlank()) p.playSound(p.getLocation(), s, 1f, 1f);
    }
}
