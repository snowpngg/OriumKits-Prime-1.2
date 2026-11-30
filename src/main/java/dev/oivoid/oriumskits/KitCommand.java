package dev.oivoid.oriumskits;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.*;
import java.util.regex.Pattern;

public final class KitCommand implements CommandExecutor, TabCompleter {
    private static final Set<String> ADMIN = Set.of("criar", "deletar", "atualizar", "icone", "cooldown", "nome",
            "permissao", "limpar", "dar", "setar", "tirar", "resetar", "reload");
    private static final Set<String> RESERVED = new HashSet<>(List.of("ver", "lista", "ajuda", "help"));
    private static final List<String> KIT_ARG = List.of("deletar", "atualizar", "icone", "cooldown", "nome", "permissao", "limpar", "ver");
    private static final List<String> PLAYER_ARG = List.of("dar", "setar", "tirar", "resetar");
    private static final Pattern NAME = Pattern.compile("^[a-zA-Z0-9_-]{1,24}$");

    static { RESERVED.addAll(ADMIN); }

    private final OriumsKits plugin;
    private final KitManager km;

    public KitCommand(OriumsKits plugin) {
        this.plugin = plugin;
        this.km = plugin.manager();
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (a.length == 0) {
            if (s instanceof Player p) plugin.menus().openList(p, 0);
            else help(s);
            return true;
        }
        String sub = a[0].toLowerCase(Locale.ROOT);
        if (ADMIN.contains(sub)) {
            if (!s.hasPermission("oriumskits.admin")) { plugin.send(s, "no-permission"); return true; }
            admin(s, sub, a);
            return true;
        }
        switch (sub) {
            case "ajuda", "help" -> help(s);
            case "lista" -> list(s);
            case "ver" -> {
                if (!(s instanceof Player p)) { plugin.send(s, "player-only"); break; }
                if (a.length < 2) { plugin.send(s, "kit-not-found"); break; }
                Kit k = kit(s, a[1]);
                if (k != null) plugin.menus().openPreview(p, k, 0);
            }
            default -> {
                Kit k = km.get(sub);
                if (k == null) plugin.send(s, "kit-not-found");
                else if (s instanceof Player p) km.claim(p, k);
                else plugin.send(s, "player-only");
            }
        }
        return true;
    }

    private void help(CommandSender s) {
        for (String l : plugin.getConfig().getStringList("messages.help")) s.sendMessage(Util.mm(l));
        if (s.hasPermission("oriumskits.admin"))
            for (String l : plugin.getConfig().getStringList("messages.help-admin")) s.sendMessage(Util.mm(l));
    }

    private void list(CommandSender s) {
        if (km.kits().isEmpty()) { plugin.send(s, "list-empty"); return; }
        plugin.send(s, "list-header", "total", String.valueOf(km.kits().size()));
        for (Kit k : km.kits()) {
            String st = "Admin";
            if (s instanceof Player p) {
                if (!km.hasAccess(p, k)) st = "<red>Bloqueado";
                else {
                    long left = km.remaining(p.getUniqueId(), k);
                    st = left == 0 || p.hasPermission("oriumskits.bypass") ? "<green>Disponível"
                            : left == Long.MAX_VALUE ? "<red>Já resgatado" : "<yellow>" + Util.format((left + 999) / 1000);
                }
            }
            s.sendMessage(Util.mm(plugin.raw("list-entry", "kit", k.display, "status", st)));
        }
    }

    private Kit kit(CommandSender s, String name) {
        Kit k = km.get(name);
        if (k == null) plugin.send(s, "kit-not-found");
        return k;
    }

    private OfflinePlayer target(CommandSender s, String name) {
        Player o = Bukkit.getPlayerExact(name);
        if (o != null) return o;
        OfflinePlayer off = Bukkit.getOfflinePlayerIfCached(name);
        if (off == null) plugin.send(s, "player-not-found");
        return off;
    }

    private void admin(CommandSender s, String sub, String[] a) {
        if (sub.equals("reload")) {
            plugin.reload();
            plugin.send(s, "reloaded");
            return;
        }
        if (a.length < 2) { help(s); return; }

        if (PLAYER_ARG.contains(sub)) {
            if (a.length < 3) { help(s); return; }
            Kit k = kit(s, a[2]);
            if (k == null) return;
            OfflinePlayer t = target(s, a[1]);
            if (t == null) return;
            String pn = t.getName() == null ? a[1] : t.getName();
            Player online = t.getPlayer();
            switch (sub) {
                case "dar" -> {
                    if (online == null) { plugin.send(s, "player-not-found"); return; }
                    km.give(online, k, km.shouldClear(k, "claim.clear-on-give"));
                    plugin.send(s, "given", "kit", k.display, "player", pn);
                    plugin.send(online, "given-target", "kit", k.display);
                }
                case "setar" -> {
                    long exp = -1;
                    String tempo = "permanente";
                    if (a.length > 3) {
                        long sec = Util.parseTime(a[3]);
                        if (sec <= 0) { plugin.send(s, "invalid-time"); return; }
                        exp = System.currentTimeMillis() + sec * 1000;
                        tempo = Util.format(sec);
                    }
                    km.grant(t.getUniqueId(), k, exp);
                    plugin.send(s, "granted", "kit", k.display, "player", pn, "tempo", tempo);
                    if (online != null) plugin.send(online, "granted-target", "kit", k.display, "tempo", tempo);
                }
                case "tirar" -> {
                    if (!km.revoke(t.getUniqueId(), k)) { plugin.send(s, "not-granted"); return; }
                    plugin.send(s, "revoked", "kit", k.display, "player", pn);
                    if (online != null) plugin.send(online, "revoked-target", "kit", k.display);
                }
                default -> {
                    km.resetCooldown(t.getUniqueId(), k);
                    plugin.send(s, "reset", "kit", k.display, "player", pn);
                }
            }
            return;
        }

        if (sub.equals("criar")) {
            if (!(s instanceof Player p)) { plugin.send(s, "player-only"); return; }
            String name = a[1].toLowerCase(Locale.ROOT);
            if (!NAME.matcher(name).matches() || RESERVED.contains(name)) { plugin.send(s, "invalid-name"); return; }
            if (km.get(name) != null) { plugin.send(s, "kit-exists"); return; }
            List<ItemStack> items = km.snapshot(p);
            if (items.isEmpty()) { plugin.send(s, "empty-inventory"); return; }
            Kit k = new Kit(name);
            k.items = items;
            ItemStack hand = p.getInventory().getItemInMainHand();
            k.icon = !hand.getType().isAir() ? new ItemStack(hand.getType()) : new ItemStack(items.get(0).getType());
            if (a.length > 2) {
                long sec = parseCd(a[2]);
                if (sec < -1) { plugin.send(s, "invalid-time"); return; }
                k.cooldown = sec;
            }
            km.add(k);
            plugin.send(s, "created", "kit", k.display, "itens", String.valueOf(items.size()));
            return;
        }

        Kit k = kit(s, a[1]);
        if (k == null) return;
        switch (sub) {
            case "deletar" -> {
                km.remove(k);
                plugin.send(s, "deleted", "kit", k.display);
            }
            case "atualizar" -> {
                if (!(s instanceof Player p)) { plugin.send(s, "player-only"); return; }
                List<ItemStack> items = km.snapshot(p);
                if (items.isEmpty()) { plugin.send(s, "empty-inventory"); return; }
                k.items = items;
                km.saveKits();
                plugin.send(s, "updated", "kit", k.display);
            }
            case "icone" -> {
                if (!(s instanceof Player p)) { plugin.send(s, "player-only"); return; }
                ItemStack hand = p.getInventory().getItemInMainHand();
                if (hand.getType().isAir()) { plugin.send(s, "hold-item"); return; }
                k.icon = new ItemStack(hand.getType());
                km.saveKits();
                plugin.send(s, "icon-set", "kit", k.display);
            }
            case "cooldown" -> {
                if (a.length < 3) { help(s); return; }
                long sec = parseCd(a[2]);
                if (sec < -1) { plugin.send(s, "invalid-time"); return; }
                k.cooldown = sec;
                km.saveKits();
                plugin.send(s, "cooldown-set", "kit", k.display, "tempo",
                        sec == 0 ? "sem recarga" : sec < 0 ? "única vez" : Util.format(sec));
            }
            case "nome" -> {
                if (a.length < 3) { help(s); return; }
                k.display = String.join(" ", Arrays.copyOfRange(a, 2, a.length));
                km.saveKits();
                plugin.send(s, "name-set", "kit", k.display);
            }
            case "permissao" -> {
                if (a.length < 3) { help(s); return; }
                k.permission = a[2].equalsIgnoreCase("padrao") ? "oriumskits.kit." + k.name : a[2];
                km.saveKits();
                plugin.send(s, "perm-set", "kit", k.display, "perm", k.permission);
            }
            case "limpar" -> {
                if (a.length < 3) { help(s); return; }
                String v = a[2].toLowerCase(Locale.ROOT);
                String shown;
                switch (v) {
                    case "sim", "true", "on" -> { k.clearInventory = true; shown = "Sim"; }
                    case "nao", "não", "false", "off" -> { k.clearInventory = false; shown = "Não"; }
                    case "padrao", "padrão", "default" -> { k.clearInventory = null; shown = "Padrão do config.yml"; }
                    default -> { help(s); return; }
                }
                km.saveKits();
                plugin.send(s, "clear-set", "kit", k.display, "valor", shown);
            }
            default -> help(s);
        }
    }

    /** -1 = única vez; 0 = sem recarga; >0 segundos; -2 = inválido. */
    private long parseCd(String in) {
        String l = in.toLowerCase(Locale.ROOT);
        if (l.equals("unica") || l.equals("única") || l.equals("once")) return -1;
        if (l.equals("nenhum") || l.equals("0")) return 0;
        long v = Util.parseTime(l);
        return v < 0 ? -2 : v;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        boolean adm = s.hasPermission("oriumskits.admin");
        List<String> out = new ArrayList<>();
        if (a.length == 1) {
            out.addAll(List.of("ver", "lista", "ajuda"));
            if (adm) out.addAll(ADMIN);
            for (Kit k : km.kits()) {
                if (!(s instanceof Player pl) || km.hasAccess(pl, k)) out.add(k.name);
            }
        } else {
            String sub = a[0].toLowerCase(Locale.ROOT);
            if (a.length == 2 && sub.equals("ver")) out.addAll(km.names());
            else if (adm && a.length == 2 && KIT_ARG.contains(sub)) out.addAll(km.names());
            else if (adm && a.length == 2 && PLAYER_ARG.contains(sub))
                Bukkit.getOnlinePlayers().forEach(op -> out.add(op.getName()));
            else if (adm && a.length == 3 && PLAYER_ARG.contains(sub)) out.addAll(km.names());
            else if (adm && a.length == 3 && sub.equals("cooldown")) out.addAll(List.of("unica", "0", "30m", "1h", "1d"));
            else if (adm && a.length == 3 && sub.equals("permissao")) out.add("padrao");
            else if (adm && a.length == 3 && sub.equals("limpar")) out.addAll(List.of("sim", "nao", "padrao"));
            else if (adm && a.length == 4 && sub.equals("setar")) out.addAll(List.of("1h", "1d", "7d", "30d"));
            else if (adm && a.length == 3 && sub.equals("criar")) out.addAll(List.of("unica", "30m", "1h", "1d"));
        }
        String last = a[a.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(x -> !x.toLowerCase(Locale.ROOT).startsWith(last));
        Collections.sort(out);
        return out;
    }
}
