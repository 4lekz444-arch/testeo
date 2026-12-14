package com.rangosplus;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.permissions.Permission;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

public final class RankCommand implements TabExecutor {

    private static final Pattern ID_PATTERN = Pattern.compile("[a-z0-9_-]{1,16}");
    private static final List<String> SUBS = List.of(
            "help", "create", "delete", "clone", "list", "info", "set", "default",
            "perm", "parent", "give", "take", "user", "reload");
    private static final List<String> FIELDS = List.of(
            "prefix", "suffix", "displayname", "namecolor", "chatcolor", "weight");

    private final RangosPlugin plugin;
    private final RankManager manager;

    public RankCommand(RangosPlugin plugin, RankManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    // ------------------------------------------------------------------
    //  Utilidades
    // ------------------------------------------------------------------

    private void send(CommandSender to, String key, String... repl) {
        to.sendMessage(plugin.msg(key, repl));
    }

    private void usage(CommandSender to, String usage) {
        send(to, "usage", "{usage}", usage);
    }

    private static String join(String[] args, int from) {
        return String.join(" ", Arrays.copyOfRange(args, from, args.length));
    }

    private Rank needRank(CommandSender sender, String id) {
        Rank r = manager.getRank(id);
        if (r == null) send(sender, "rank-not-found", "{rank}", id);
        return r;
    }

    private OfflinePlayer findPlayer(CommandSender sender, String name) {
        Player online = Bukkit.getPlayerExact(name);
        OfflinePlayer target = online != null ? online : Bukkit.getOfflinePlayerIfCached(name);
        if (target == null) send(sender, "player-not-found", "{player}", name);
        return target;
    }

    private static String normalizeNode(String node) {
        String n = node.trim().toLowerCase(Locale.ROOT);
        if (n.startsWith("!")) n = "-" + n.substring(1);
        return n;
    }

    private static String listOrNone(Collection<String> items) {
        return items.isEmpty() ? "ninguno" : String.join(", ", items);
    }

    // ------------------------------------------------------------------
    //  Comando
    // ------------------------------------------------------------------

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("rangos.admin")) {
            send(sender, "no-permission");
            return true;
        }
        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            for (String line : plugin.rawList("help")) {
                sender.sendMessage(TextUtil.color(line));
            }
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "create" -> create(sender, args);
            case "delete", "remove" -> delete(sender, args);
            case "clone" -> cloneRank(sender, args);
            case "list" -> list(sender);
            case "info" -> info(sender, args);
            case "set" -> set(sender, args);
            case "default" -> setDefault(sender, args);
            case "perm", "permission" -> perm(sender, args);
            case "parent", "inherit" -> parent(sender, args);
            case "give" -> give(sender, args);
            case "take" -> take(sender, args);
            case "user" -> user(sender, args);
            case "reload" -> {
                plugin.reloadAll();
                send(sender, "reloaded");
            }
            default -> send(sender, "unknown-sub");
        }
        return true;
    }

    private void create(CommandSender sender, String[] args) {
        if (args.length < 2) {
            usage(sender, "/rank create <id> [nombre visible]");
            return;
        }
        String id = args[1].toLowerCase(Locale.ROOT);
        if (!ID_PATTERN.matcher(id).matches()) {
            send(sender, "invalid-id");
            return;
        }
        if (manager.getRank(id) != null) {
            send(sender, "rank-exists", "{rank}", id);
            return;
        }
        Rank rank = new Rank(id);
        if (args.length > 2) rank.setDisplayName(join(args, 2));
        manager.addRank(rank);
        send(sender, "rank-created", "{rank}", id);
    }

    private void delete(CommandSender sender, String[] args) {
        if (args.length < 2) {
            usage(sender, "/rank delete <id>");
            return;
        }
        Rank rank = needRank(sender, args[1]);
        if (rank == null) return;
        if (!manager.deleteRank(rank.getId())) {
            send(sender, "rank-delete-default");
            return;
        }
        send(sender, "rank-deleted", "{rank}", rank.getId());
    }

    private void cloneRank(CommandSender sender, String[] args) {
        if (args.length < 3) {
            usage(sender, "/rank clone <id> <nuevo>");
            return;
        }
        Rank src = needRank(sender, args[1]);
        if (src == null) return;
        String id = args[2].toLowerCase(Locale.ROOT);
        if (!ID_PATTERN.matcher(id).matches()) {
            send(sender, "invalid-id");
            return;
        }
        if (manager.getRank(id) != null) {
            send(sender, "rank-exists", "{rank}", id);
            return;
        }
        Rank copy = new Rank(id);
        copy.setDisplayName(src.getDisplayName());
        copy.setPrefix(src.getPrefix());
        copy.setSuffix(src.getSuffix());
        copy.setNameColor(src.getNameColor());
        copy.setChatColor(src.getChatColor());
        copy.setWeight(src.getWeight());
        copy.getPermissions().addAll(src.getPermissions());
        copy.getParents().addAll(src.getParents());
        manager.addRank(copy);
        send(sender, "rank-cloned", "{rank}", src.getId(), "{new}", id);
    }

    private void list(CommandSender sender) {
        sender.sendMessage(plugin.line("list-header"));
        for (Rank r : manager.getRanksSorted()) {
            sender.sendMessage(plugin.line("list-line",
                    "{id}", r.getId(),
                    "{weight}", String.valueOf(r.getWeight()),
                    "{prefix}", RankManager.prefixText(r),
                    "{name}", r.getNameColor() + r.getDisplayName(),
                    "{count}", String.valueOf(manager.countAssigned(r.getId())),
                    "{default}", r.isDefaultRank() ? plugin.raw("list-default-tag") : ""));
        }
    }

    private void info(CommandSender sender, String[] args) {
        if (args.length < 2) {
            usage(sender, "/rank info <id>");
            return;
        }
        Rank r = needRank(sender, args[1]);
        if (r == null) return;
        sender.sendMessage(plugin.line("info-header", "{id}", r.getId()));
        for (String line : plugin.rawList("info-lines")) {
            sender.sendMessage(TextUtil.color(line
                    .replace("{display}", r.getDisplayName())
                    .replace("{prefix}", r.getPrefix().isEmpty() ? "(vacio)" : r.getPrefix())
                    .replace("{suffix}", r.getSuffix().isEmpty() ? "(vacio)" : r.getSuffix())
                    .replace("{namecolor}", r.getNameColor())
                    .replace("{chatcolor}", r.getChatColor())
                    .replace("{weight}", String.valueOf(r.getWeight()))
                    .replace("{default}", r.isDefaultRank() ? "si" : "no")
                    .replace("{parents}", listOrNone(r.getParents()))
                    .replace("{count}", String.valueOf(r.getPermissions().size()))
                    .replace("{perms}", listOrNone(r.getPermissions()))));
        }
    }

    private void set(CommandSender sender, String[] args) {
        if (args.length < 4) {
            usage(sender, "/rank set <id> <prefix|suffix|displayname|namecolor|chatcolor|weight> <valor>");
            return;
        }
        Rank r = needRank(sender, args[1]);
        if (r == null) return;
        String field = args[2].toLowerCase(Locale.ROOT);
        String value = join(args, 3).trim();
        String shown;

        switch (field) {
            case "prefix" -> {
                r.setPrefix(isClear(value) ? "" : value);
                shown = r.getPrefix().isEmpty() ? "(vacio)" : r.getPrefix();
            }
            case "suffix" -> {
                r.setSuffix(isClear(value) ? "" : value);
                shown = r.getSuffix().isEmpty() ? "(vacio)" : r.getSuffix();
            }
            case "displayname", "display", "nombre" -> {
                r.setDisplayName(value);
                shown = value;
                field = "displayname";
            }
            case "namecolor", "colornombre", "color" -> {
                String color = TextUtil.normalizeColor(value);
                if (color == null) {
                    send(sender, "invalid-color", "{value}", value);
                    return;
                }
                r.setNameColor(color);
                shown = color + "ejemplo";
                field = "namecolor";
            }
            case "chatcolor", "colorchat" -> {
                String color = TextUtil.normalizeColor(value);
                if (color == null) {
                    send(sender, "invalid-color", "{value}", value);
                    return;
                }
                r.setChatColor(color);
                shown = color + "ejemplo";
                field = "chatcolor";
            }
            case "weight", "peso", "prioridad" -> {
                int weight;
                try {
                    weight = Integer.parseInt(value);
                } catch (NumberFormatException e) {
                    send(sender, "invalid-number", "{value}", value);
                    return;
                }
                r.setWeight(weight);
                shown = String.valueOf(weight);
                field = "weight";
            }
            default -> {
                usage(sender, "/rank set <id> <prefix|suffix|displayname|namecolor|chatcolor|weight> <valor>");
                return;
            }
        }
        manager.saveRanks();
        manager.refreshAll();
        send(sender, "rank-updated", "{rank}", r.getId(), "{field}", field, "{value}", shown);
    }

    private static boolean isClear(String value) {
        return value.equalsIgnoreCase("none") || value.equals("-") || value.equalsIgnoreCase("null");
    }

    private void setDefault(CommandSender sender, String[] args) {
        if (args.length < 2) {
            usage(sender, "/rank default <id>");
            return;
        }
        Rank r = needRank(sender, args[1]);
        if (r == null) return;
        manager.setDefault(r);
        send(sender, "rank-default-set", "{rank}", r.getId());
    }

    // ---- permisos de rango ----

    private void perm(CommandSender sender, String[] args) {
        if (args.length < 3) {
            usage(sender, "/rank perm <id> <add|remove|list> [permiso]");
            return;
        }
        Rank r = needRank(sender, args[1]);
        if (r == null) return;
        String op = args[2].toLowerCase(Locale.ROOT);

        switch (op) {
            case "list" -> {
                if (r.getPermissions().isEmpty()) {
                    send(sender, "perm-empty", "{target}", r.getId());
                    return;
                }
                for (String node : r.getPermissions()) {
                    sender.sendMessage(TextUtil.color("&8- &f" + node));
                }
            }
            case "add" -> {
                if (args.length < 4) {
                    usage(sender, "/rank perm <id> add <permiso>");
                    return;
                }
                String node = normalizeNode(args[3]);
                if (r.getPermissions().contains(node)) {
                    send(sender, "perm-already", "{target}", r.getId(), "{perm}", node);
                    return;
                }
                r.getPermissions().add(node);
                manager.saveRanks();
                manager.refreshAll();
                send(sender, "perm-added", "{target}", r.getId(), "{perm}", node);
            }
            case "remove", "del" -> {
                if (args.length < 4) {
                    usage(sender, "/rank perm <id> remove <permiso>");
                    return;
                }
                String node = normalizeNode(args[3]);
                if (!r.getPermissions().remove(node)) {
                    send(sender, "perm-missing", "{target}", r.getId(), "{perm}", node);
                    return;
                }
                manager.saveRanks();
                manager.refreshAll();
                send(sender, "perm-removed", "{target}", r.getId(), "{perm}", node);
            }
            default -> usage(sender, "/rank perm <id> <add|remove|list> [permiso]");
        }
    }

    // ---- herencia ----

    private void parent(CommandSender sender, String[] args) {
        if (args.length < 3) {
            usage(sender, "/rank parent <id> <add|remove|list> [rango]");
            return;
        }
        Rank r = needRank(sender, args[1]);
        if (r == null) return;
        String op = args[2].toLowerCase(Locale.ROOT);

        switch (op) {
            case "list" -> sender.sendMessage(TextUtil.color("&7Hereda de: &f" + listOrNone(r.getParents())));
            case "add" -> {
                if (args.length < 4) {
                    usage(sender, "/rank parent <id> add <rango>");
                    return;
                }
                Rank p = needRank(sender, args[3]);
                if (p == null) return;
                if (r.getParents().contains(p.getId())) {
                    send(sender, "parent-already", "{rank}", r.getId(), "{parent}", p.getId());
                    return;
                }
                if (manager.wouldCycle(r.getId(), p.getId())) {
                    send(sender, "parent-cycle");
                    return;
                }
                r.getParents().add(p.getId());
                manager.saveRanks();
                manager.refreshAll();
                send(sender, "parent-added", "{rank}", r.getId(), "{parent}", p.getId());
            }
            case "remove", "del" -> {
                if (args.length < 4) {
                    usage(sender, "/rank parent <id> remove <rango>");
                    return;
                }
                String pid = args[3].toLowerCase(Locale.ROOT);
                if (!r.getParents().remove(pid)) {
                    send(sender, "parent-missing", "{rank}", r.getId(), "{parent}", pid);
                    return;
                }
                manager.saveRanks();
                manager.refreshAll();
                send(sender, "parent-removed", "{rank}", r.getId(), "{parent}", pid);
            }
            default -> usage(sender, "/rank parent <id> <add|remove|list> [rango]");
        }
    }

    // ---- jugadores ----

    private void give(CommandSender sender, String[] args) {
        if (args.length < 3) {
            usage(sender, "/rank give <jugador> <rango> [duracion]");
            return;
        }
        OfflinePlayer target = findPlayer(sender, args[1]);
        if (target == null) return;
        Rank rank = needRank(sender, args[2]);
        if (rank == null) return;

        long duration = 0;
        if (args.length > 3) {
            duration = TextUtil.parseDuration(args[3]);
            if (duration < 0) {
                send(sender, "invalid-duration", "{value}", args[3]);
                return;
            }
        }
        String name = target.getName() != null ? target.getName() : args[1];
        manager.setPlayerRank(target.getUniqueId(), name, rank, duration);

        String suffix = duration > 0
                ? plugin.raw("duration-suffix", "{time}", TextUtil.formatDuration(duration)) : "";
        send(sender, "given", "{rank}", rank.getId(), "{player}", name, "{duration}", suffix);

        Player online = Bukkit.getPlayer(target.getUniqueId());
        if (online != null && !online.equals(sender)) {
            online.sendMessage(plugin.msg("you-got-rank", "{display}", rank.getDisplayName(), "{duration}", suffix));
        }
    }

    private void take(CommandSender sender, String[] args) {
        if (args.length < 2) {
            usage(sender, "/rank take <jugador>");
            return;
        }
        OfflinePlayer target = findPlayer(sender, args[1]);
        if (target == null) return;
        String name = target.getName() != null ? target.getName() : args[1];
        manager.resetPlayerRank(target.getUniqueId(), name);
        send(sender, "taken", "{player}", name);
    }

    private void user(CommandSender sender, String[] args) {
        if (args.length < 3) {
            usage(sender, "/rank user <jugador> <info|perm> ...");
            return;
        }
        OfflinePlayer target = findPlayer(sender, args[1]);
        if (target == null) return;
        UUID uuid = target.getUniqueId();
        String name = target.getName() != null ? target.getName() : args[1];

        switch (args[2].toLowerCase(Locale.ROOT)) {
            case "info" -> userInfo(sender, uuid, name);
            case "perm", "permission" -> {
                if (args.length < 4) {
                    usage(sender, "/rank user <jugador> perm <add|remove|list> [permiso]");
                    return;
                }
                PlayerData data = manager.getOrCreateData(uuid, name);
                switch (args[3].toLowerCase(Locale.ROOT)) {
                    case "list" -> {
                        if (data.permissions.isEmpty()) {
                            send(sender, "perm-empty", "{target}", name);
                            return;
                        }
                        for (String node : data.permissions) {
                            sender.sendMessage(TextUtil.color("&8- &f" + node));
                        }
                    }
                    case "add" -> {
                        if (args.length < 5) {
                            usage(sender, "/rank user <jugador> perm add <permiso>");
                            return;
                        }
                        String node = normalizeNode(args[4]);
                        if (data.permissions.contains(node)) {
                            send(sender, "perm-already", "{target}", name, "{perm}", node);
                            return;
                        }
                        data.permissions.add(node);
                        manager.savePlayers();
                        manager.refreshPlayer(uuid);
                        send(sender, "perm-added", "{target}", name, "{perm}", node);
                    }
                    case "remove", "del" -> {
                        if (args.length < 5) {
                            usage(sender, "/rank user <jugador> perm remove <permiso>");
                            return;
                        }
                        String node = normalizeNode(args[4]);
                        if (!data.permissions.remove(node)) {
                            send(sender, "perm-missing", "{target}", name, "{perm}", node);
                            return;
                        }
                        manager.savePlayers();
                        manager.refreshPlayer(uuid);
                        send(sender, "perm-removed", "{target}", name, "{perm}", node);
                    }
                    default -> usage(sender, "/rank user <jugador> perm <add|remove|list> [permiso]");
                }
            }
            default -> usage(sender, "/rank user <jugador> <info|perm> ...");
        }
    }

    private void userInfo(CommandSender sender, UUID uuid, String name) {
        Rank rank = manager.getRankOf(uuid);
        PlayerData data = manager.getData(uuid);
        String expires = "nunca";
        if (data != null && data.rank != null && data.expires > 0) {
            expires = TextUtil.formatDuration(data.expires - System.currentTimeMillis());
        }
        List<String> own = data == null ? List.of() : data.permissions;
        int total = manager.effectivePermissions(uuid).size();

        sender.sendMessage(plugin.line("user-info-header", "{player}", name));
        for (String line : plugin.rawList("user-info-lines")) {
            sender.sendMessage(TextUtil.color(line
                    .replace("{display}", rank.getDisplayName())
                    .replace("{id}", rank.getId())
                    .replace("{expires}", expires)
                    .replace("{perms}", listOrNone(own))
                    .replace("{total}", String.valueOf(total))));
        }
    }

    // ------------------------------------------------------------------
    //  Autocompletado
    // ------------------------------------------------------------------

    private static List<String> filter(Collection<String> options, String typed) {
        String t = typed.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String o : options) {
            if (o.toLowerCase(Locale.ROOT).startsWith(t)) out.add(o);
            if (out.size() >= 60) break;
        }
        return out;
    }

    private List<String> rankIds() {
        List<String> ids = new ArrayList<>();
        for (Rank r : manager.getRanksSorted()) ids.add(r.getId());
        return ids;
    }

    private List<String> onlineNames() {
        List<String> names = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) names.add(p.getName());
        return names;
    }

    private List<String> knownPermissions() {
        List<String> names = new ArrayList<>();
        for (Permission p : Bukkit.getPluginManager().getPermissions()) names.add(p.getName());
        names.add("*");
        return names;
    }

    private List<String> colorSuggestions() {
        List<String> out = new ArrayList<>(NamedTextColor.NAMES.keys());
        out.add("#ff8800");
        return out;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("rangos.admin")) return List.of();
        if (args.length == 1) return filter(SUBS, args[0]);

        String sub = args[0].toLowerCase(Locale.ROOT);
        String last = args[args.length - 1];
        int n = args.length;

        switch (sub) {
            case "delete", "remove", "info", "default", "clone" -> {
                if (n == 2) return filter(rankIds(), last);
            }
            case "set" -> {
                if (n == 2) return filter(rankIds(), last);
                if (n == 3) return filter(FIELDS, last);
                if (n == 4) {
                    String f = args[2].toLowerCase(Locale.ROOT);
                    if (f.equals("namecolor") || f.equals("chatcolor")) return filter(colorSuggestions(), last);
                    if (f.equals("prefix") || f.equals("suffix")) return filter(List.of("none"), last);
                }
            }
            case "perm", "permission" -> {
                if (n == 2) return filter(rankIds(), last);
                if (n == 3) return filter(List.of("add", "remove", "list"), last);
                if (n == 4) {
                    Rank r = manager.getRank(args[1]);
                    String op = args[2].toLowerCase(Locale.ROOT);
                    if (op.equals("add")) return filter(knownPermissions(), last);
                    if (op.equals("remove") && r != null) return filter(r.getPermissions(), last);
                }
            }
            case "parent", "inherit" -> {
                if (n == 2) return filter(rankIds(), last);
                if (n == 3) return filter(List.of("add", "remove", "list"), last);
                if (n == 4) {
                    Rank r = manager.getRank(args[1]);
                    String op = args[2].toLowerCase(Locale.ROOT);
                    if (op.equals("add")) {
                        List<String> ids = rankIds();
                        ids.remove(args[1].toLowerCase(Locale.ROOT));
                        return filter(ids, last);
                    }
                    if (op.equals("remove") && r != null) return filter(r.getParents(), last);
                }
            }
            case "give" -> {
                if (n == 2) return filter(onlineNames(), last);
                if (n == 3) return filter(rankIds(), last);
                if (n == 4) return filter(List.of("1h", "12h", "1d", "7d", "30d"), last);
            }
            case "take" -> {
                if (n == 2) return filter(onlineNames(), last);
            }
            case "user" -> {
                if (n == 2) return filter(onlineNames(), last);
                if (n == 3) return filter(List.of("info", "perm"), last);
                if (n == 4 && args[2].equalsIgnoreCase("perm")) return filter(List.of("add", "remove", "list"), last);
                if (n == 5 && args[2].equalsIgnoreCase("perm")) {
                    String op = args[3].toLowerCase(Locale.ROOT);
                    if (op.equals("add")) return filter(knownPermissions(), last);
                    if (op.equals("remove")) {
                        OfflinePlayer t = Bukkit.getPlayerExact(args[1]);
                        if (t == null) t = Bukkit.getOfflinePlayerIfCached(args[1]);
                        if (t != null) {
                            PlayerData d = manager.getData(t.getUniqueId());
                            if (d != null) return filter(d.permissions, last);
                        }
                    }
                }
            }
            default -> { }
        }
        return List.of();
    }
}
