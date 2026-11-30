package dev.oivoid.oriumskits;

import net.kyori.adventure.title.Title;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.util.*;

public final class KitManager {
    private final OriumsKits plugin;
    private final Map<String, Kit> kits = new LinkedHashMap<>();
    private final Map<UUID, Map<String, Long>> claims = new HashMap<>();
    private final Map<UUID, Map<String, Long>> grants = new HashMap<>();
    private final File kitsFile, dataFile;

    public KitManager(OriumsKits plugin) {
        this.plugin = plugin;
        this.kitsFile = new File(plugin.getDataFolder(), "kits.yml");
        this.dataFile = new File(plugin.getDataFolder(), "data.yml");
    }

    public void load() {
        kits.clear();
        claims.clear();
        grants.clear();
        plugin.getDataFolder().mkdirs();
        YamlConfiguration y = YamlConfiguration.loadConfiguration(kitsFile);
        ConfigurationSection sec = y.getConfigurationSection("kits");
        if (sec != null) {
            for (String n : sec.getKeys(false)) {
                ConfigurationSection s = sec.getConfigurationSection(n);
                if (s == null) continue;
                Kit k = new Kit(n);
                k.display = s.getString("display", k.display);
                ItemStack ic = s.getItemStack("icon");
                if (ic != null) k.icon = ic;
                k.cooldown = s.getLong("cooldown", 0);
                k.permission = s.getString("permission", k.permission);
                if (s.contains("clear-inventory")) k.clearInventory = s.getBoolean("clear-inventory");
                for (Object o : s.getList("items", new ArrayList<>())) {
                    if (o instanceof ItemStack i) k.items.add(i);
                }
                kits.put(n, k);
            }
        }
        YamlConfiguration d = YamlConfiguration.loadConfiguration(dataFile);
        readMap(d, "claims", claims);
        readMap(d, "grants", grants);
    }

    private void readMap(YamlConfiguration d, String root, Map<UUID, Map<String, Long>> out) {
        ConfigurationSection s = d.getConfigurationSection(root);
        if (s == null) return;
        for (String u : s.getKeys(false)) {
            ConfigurationSection us = s.getConfigurationSection(u);
            if (us == null) continue;
            UUID id;
            try { id = UUID.fromString(u); } catch (IllegalArgumentException e) { continue; }
            Map<String, Long> m = new HashMap<>();
            for (String k : us.getKeys(false)) m.put(k, us.getLong(k));
            out.put(id, m);
        }
    }

    public void saveKits() {
        YamlConfiguration y = new YamlConfiguration();
        for (Kit k : kits.values()) {
            String p = "kits." + k.name + ".";
            y.set(p + "display", k.display);
            y.set(p + "icon", k.icon);
            y.set(p + "cooldown", k.cooldown);
            y.set(p + "permission", k.permission);
            if (k.clearInventory != null) y.set(p + "clear-inventory", k.clearInventory);
            y.set(p + "items", k.items);
        }
        try { y.save(kitsFile); } catch (IOException e) { plugin.getLogger().severe("Falha ao salvar kits.yml: " + e.getMessage()); }
    }

    public void saveData() {
        YamlConfiguration d = new YamlConfiguration();
        write(d, "claims", claims);
        write(d, "grants", grants);
        try { d.save(dataFile); } catch (IOException e) { plugin.getLogger().severe("Falha ao salvar data.yml: " + e.getMessage()); }
    }

    private void write(YamlConfiguration d, String root, Map<UUID, Map<String, Long>> src) {
        for (Map.Entry<UUID, Map<String, Long>> e : src.entrySet())
            for (Map.Entry<String, Long> k : e.getValue().entrySet())
                d.set(root + "." + e.getKey() + "." + k.getKey(), k.getValue());
    }

    public Collection<Kit> kits() { return kits.values(); }
    public Kit get(String name) { return kits.get(name.toLowerCase(Locale.ROOT)); }
    public List<String> names() { return new ArrayList<>(kits.keySet()); }

    public void add(Kit k) { kits.put(k.name, k); saveKits(); }

    public void remove(Kit k) {
        kits.remove(k.name);
        claims.values().forEach(m -> m.remove(k.name));
        grants.values().forEach(m -> m.remove(k.name));
        saveKits();
        saveData();
    }

    public List<ItemStack> snapshot(Player p) {
        List<ItemStack> l = new ArrayList<>();
        PlayerInventory inv = p.getInventory();
        for (ItemStack i : inv.getStorageContents()) add(l, i);
        for (ItemStack i : inv.getArmorContents()) add(l, i);
        add(l, inv.getItemInOffHand());
        return l;
    }

    private void add(List<ItemStack> l, ItemStack i) {
        if (i != null && !i.getType().isAir()) l.add(i.clone());
    }

    public boolean hasGrant(UUID id, Kit k) {
        Map<String, Long> m = grants.get(id);
        if (m == null) return false;
        Long exp = m.get(k.name);
        if (exp == null) return false;
        if (exp != -1 && exp < System.currentTimeMillis()) {
            m.remove(k.name);
            saveData();
            return false;
        }
        return true;
    }

    public boolean hasAccess(Player p, Kit k) {
        return p.hasPermission("oriumskits.admin") || p.hasPermission(k.permission)
                || p.hasPermission("oriumskits.kit.*") || hasGrant(p.getUniqueId(), k);
    }

    /** Milissegundos restantes; 0 = disponível; Long.MAX_VALUE = única vez já usada. */
    public long remaining(UUID id, Kit k) {
        Map<String, Long> m = claims.get(id);
        Long last = m == null ? null : m.get(k.name);
        if (last == null) return 0;
        if (k.cooldown < 0) return Long.MAX_VALUE;
        if (k.cooldown == 0) return 0;
        return Math.max(0, last + k.cooldown * 1000 - System.currentTimeMillis());
    }

    public void grant(UUID id, Kit k, long expiry) {
        grants.computeIfAbsent(id, x -> new HashMap<>()).put(k.name, expiry);
        saveData();
    }

    public boolean revoke(UUID id, Kit k) {
        Map<String, Long> m = grants.get(id);
        boolean r = m != null && m.remove(k.name) != null;
        if (r) saveData();
        return r;
    }

    public void resetCooldown(UUID id, Kit k) {
        Map<String, Long> m = claims.get(id);
        if (m != null && m.remove(k.name) != null) saveData();
    }

    private static boolean empty(ItemStack i) {
        return i == null || i.getType().isAir();
    }

    /** Tenta equipar o item no slot de armadura / mão secundária (totem). Retorna true se equipou. */
    private boolean equip(PlayerInventory inv, ItemStack item) {
        Material m = item.getType();
        if (m == Material.TOTEM_OF_UNDYING) {
            if (empty(inv.getItemInOffHand())) {
                inv.setItemInOffHand(item);
                return true;
            }
            return false;
        }
        EquipmentSlot slot;
        try { slot = m.getEquipmentSlot(); } catch (Throwable t) { return false; }
        switch (slot) {
            case HEAD -> { if (empty(inv.getHelmet())) { inv.setHelmet(item); return true; } }
            case CHEST -> { if (empty(inv.getChestplate())) { inv.setChestplate(item); return true; } }
            case LEGS -> { if (empty(inv.getLeggings())) { inv.setLeggings(item); return true; } }
            case FEET -> { if (empty(inv.getBoots())) { inv.setBoots(item); return true; } }
            default -> { }
        }
        return false;
    }

    /** Decide se o inventário deve ser limpo: o valor do kit tem prioridade sobre o config.yml. */
    public boolean shouldClear(Kit k, String configKey) {
        if (k.clearInventory != null) return k.clearInventory;
        return plugin.getConfig().getBoolean(configKey, true);
    }

    private void wipe(PlayerInventory inv) {
        inv.clear();
        inv.setArmorContents(new ItemStack[4]);
        inv.setItemInOffHand(null);
    }

    /**
     * Entrega os itens do kit. Se {@code clear} for true, o inventário inteiro
     * (mochila, hotbar, armadura e mão secundária) é limpo ANTES de colocar o kit.
     * Retorna true se algum item não coube e caiu no chão.
     */
    public boolean give(Player p, Kit k, boolean clear) {
        boolean dropped = false;
        PlayerInventory inv = p.getInventory();
        if (clear) wipe(inv);
        for (ItemStack i : k.items) {
            ItemStack item = i.clone();
            // Armadura e totem vão direto para o slot próprio (funciona com inventário cheio).
            if (equip(inv, item)) continue;
            Map<Integer, ItemStack> left = inv.addItem(item);
            for (ItemStack r : left.values()) {
                p.getWorld().dropItemNaturally(p.getLocation(), r);
                dropped = true;
            }
        }
        p.updateInventory();
        return dropped;
    }

    public void claim(Player p, Kit k) {
        if (!hasAccess(p, k)) {
            plugin.send(p, "no-access");
            plugin.sound(p, "error");
            return;
        }
        boolean bypass = p.hasPermission("oriumskits.bypass");
        long left = bypass ? 0 : remaining(p.getUniqueId(), k);
        if (left == Long.MAX_VALUE) {
            plugin.send(p, "once");
            plugin.sound(p, "error");
            return;
        }
        if (left > 0) {
            plugin.send(p, "cooldown", "tempo", Util.format((left + 999) / 1000));
            plugin.sound(p, "error");
            return;
        }
        boolean clear = shouldClear(k, "claim.clear-inventory");
        boolean dropped = give(p, k, clear);
        if (clear && plugin.getConfig().getBoolean("claim.notify-clear", true)) plugin.send(p, "cleared");
        if (!bypass) {
            claims.computeIfAbsent(p.getUniqueId(), x -> new HashMap<>()).put(k.name, System.currentTimeMillis());
            saveData();
        }
        if (plugin.getConfig().getBoolean("log-claims", true))
            plugin.getLogger().info(p.getName() + " resgatou o kit '" + k.name + "'" + (clear ? " (inventário limpo)" : "") + ".");
        plugin.send(p, "claimed", "kit", k.display);
        if (dropped) plugin.send(p, "dropped");
        p.showTitle(Title.title(
                Util.mm(plugin.raw("claim-title")),
                Util.mm(plugin.raw("claim-subtitle", "kit", k.display)),
                Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(1500), Duration.ofMillis(400))));
        plugin.sound(p, "success");
    }
}
