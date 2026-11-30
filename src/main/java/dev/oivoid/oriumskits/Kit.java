package dev.oivoid.oriumskits;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

public final class Kit {
    public final String name;
    public String display;
    public ItemStack icon = new ItemStack(Material.CHEST);
    /** 0 = sem recarga, -1 = única vez, >0 = segundos. */
    public long cooldown = 0;
    public String permission;
    /** null = usa o padrão do config.yml; true/false = sobrescreve para este kit. */
    public Boolean clearInventory = null;
    public List<ItemStack> items = new ArrayList<>();

    public Kit(String name) {
        this.name = name;
        this.display = "<#4FC3F7><bold>" + name;
        this.permission = "oriumskits.kit." + name;
    }
}
