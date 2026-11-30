package dev.oivoid.oriumskits;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;

public final class MenuManager implements Listener {
    private static final int[] SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43};

    private final OriumsKits plugin;

    public MenuManager(OriumsKits plugin) { this.plugin = plugin; }

    public static final class Holder implements InventoryHolder {
        final boolean preview;
        int page;
        String kit;
        final Map<Integer, String> map = new HashMap<>();
        Inventory inv;

        Holder(boolean preview) { this.preview = preview; }

        @Override
        public Inventory getInventory() { return inv; }
    }

    private ItemStack pane(Material m) {
        ItemStack i = new ItemStack(m);
        ItemMeta mt = i.getItemMeta();
        mt.displayName(Component.text(" "));
        mt.setHideTooltip(true);
        i.setItemMeta(mt);
        return i;
    }

    private ItemStack item(Material m, String name, List<String> lore) {
        ItemStack i = new ItemStack(m);
        ItemMeta mt = i.getItemMeta();
        mt.displayName(Util.mm(name));
        if (lore != null && !lore.isEmpty()) mt.lore(lore.stream().map(Util::mm).toList());
        mt.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        i.setItemMeta(mt);
        return i;
    }

    private String cfg(String path) { return plugin.getConfig().getString("menu." + path, path); }

    private void frame(Inventory inv) {
        ItemStack border = pane(Material.LIGHT_BLUE_STAINED_GLASS_PANE);
        ItemStack corner = pane(Material.BLUE_STAINED_GLASS_PANE);
        for (int i = 0; i < 54; i++) {
            int r = i / 9, c = i % 9;
            if (r == 0 || r == 5 || c == 0 || c == 8) inv.setItem(i, border);
        }
        for (int i : new int[]{0, 8, 45, 53}) inv.setItem(i, corner);
    }

    private ItemStack icon(Player p, Kit k) {
        KitManager km = plugin.manager();
        boolean access = km.hasAccess(p, k);
        long left = (access && !p.hasPermission("oriumskits.bypass")) ? km.remaining(p.getUniqueId(), k) : 0;
        String status;
        if (!access) status = cfg("status-locked");
        else if (left == Long.MAX_VALUE) status = cfg("status-once");
        else if (left > 0) status = cfg("status-cooldown").replace("{tempo}", Util.format((left + 999) / 1000));
        else status = cfg("status-available");
        String recarga = k.cooldown == 0 ? "Sem recarga" : k.cooldown < 0 ? "Única vez" : Util.format(k.cooldown);

        List<Component> lore = new ArrayList<>();
        for (String line : plugin.getConfig().getStringList("menu.lore")) {
            lore.add(Util.mm(line.replace("{itens}", String.valueOf(k.items.size()))
                    .replace("{recarga}", recarga).replace("{status}", status)));
        }
        ItemStack it = k.icon.clone();
        it.setAmount(1);
        ItemMeta mt = it.getItemMeta();
        mt.displayName(Util.mm(k.display));
        mt.lore(lore);
        mt.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
        if (access && left == 0) mt.setEnchantmentGlintOverride(true);
        it.setItemMeta(mt);
        return it;
    }

    public void openList(Player p, int page) {
        KitManager km = plugin.manager();
        boolean showLocked = plugin.getConfig().getBoolean("menu.show-locked", true);
        List<Kit> vis = new ArrayList<>();
        int available = 0;
        for (Kit k : km.kits()) {
            boolean acc = km.hasAccess(p, k);
            if (acc) available++;
            if (showLocked || acc) vis.add(k);
        }
        int pages = Math.max(1, (int) Math.ceil(vis.size() / (double) SLOTS.length));
        page = Math.max(0, Math.min(page, pages - 1));

        Holder h = new Holder(false);
        h.page = page;
        Inventory inv = Bukkit.createInventory(h, 54,
                Util.mm(cfg("title").replace("{page}", String.valueOf(page + 1)).replace("{pages}", String.valueOf(pages))));
        h.inv = inv;
        frame(inv);

        List<String> infoLore = new ArrayList<>();
        for (String l : plugin.getConfig().getStringList("menu.info-lore"))
            infoLore.add(l.replace("{total}", String.valueOf(vis.size())).replace("{disponiveis}", String.valueOf(available)));
        inv.setItem(4, item(Material.NETHER_STAR, cfg("info-name"), infoLore));

        int start = page * SLOTS.length;
        for (int j = 0; j < SLOTS.length && start + j < vis.size(); j++) {
            Kit k = vis.get(start + j);
            inv.setItem(SLOTS[j], icon(p, k));
            h.map.put(SLOTS[j], k.name);
        }
        if (vis.isEmpty()) inv.setItem(22, item(Material.BARRIER, cfg("empty"), null));
        if (page > 0) inv.setItem(48, item(Material.ARROW, cfg("prev"), null));
        if (page < pages - 1) inv.setItem(50, item(Material.ARROW, cfg("next"), null));
        inv.setItem(49, item(Material.BARRIER, cfg("close"), null));
        p.openInventory(inv);
        plugin.sound(p, "open");
    }

    public void openPreview(Player p, Kit k, int backPage) {
        Holder h = new Holder(true);
        h.page = backPage;
        h.kit = k.name;
        Inventory inv = Bukkit.createInventory(h, 54, Util.mm(cfg("preview-title").replace("{kit}", k.display)));
        h.inv = inv;
        ItemStack border = pane(Material.LIGHT_BLUE_STAINED_GLASS_PANE);
        for (int i = 45; i < 54; i++) inv.setItem(i, border);
        for (int i = 0; i < k.items.size() && i < 45; i++) inv.setItem(i, k.items.get(i).clone());
        inv.setItem(49, item(Material.ARROW, cfg("back"), null));
        inv.setItem(53, item(Material.CHEST, cfg("claim"), null));
        p.openInventory(inv);
        plugin.sound(p, "click");
    }

    private void later(Runnable r) { Bukkit.getScheduler().runTask(plugin, r); }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Holder h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() == null || e.getClickedInventory() != e.getView().getTopInventory()) return;
        int slot = e.getRawSlot();
        ItemStack clicked = e.getCurrentItem();

        if (h.preview) {
            if (slot == 49) later(() -> openList(p, h.page));
            else if (slot == 53) {
                Kit k = plugin.manager().get(h.kit);
                if (k != null) plugin.manager().claim(p, k);
            }
            return;
        }
        if (clicked != null && clicked.getType() == Material.ARROW) {
            int target = slot == 48 ? h.page - 1 : h.page + 1;
            plugin.sound(p, "click");
            later(() -> openList(p, target));
            return;
        }
        if (slot == 49) {
            later(p::closeInventory);
            return;
        }
        String name = h.map.get(slot);
        if (name == null) return;
        Kit k = plugin.manager().get(name);
        if (k == null) return;
        if (e.isRightClick()) later(() -> openPreview(p, k, h.page));
        else {
            plugin.manager().claim(p, k);
            later(() -> openList(p, h.page));
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Holder) e.setCancelled(true);
    }
}
