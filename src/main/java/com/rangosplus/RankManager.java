package com.rangosplus;

import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.PluginManager;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Almacena rangos y jugadores, calcula permisos efectivos y aplica la apariencia. */
public final class RankManager {

    private static final String TEAM_PREFIX = "rp";
    private static final String PERM_PREFIX = "rangosplus.player.";

    private final RangosPlugin plugin;
    private final Map<String, Rank> ranks = new ConcurrentHashMap<>();
    private final Map<UUID, PlayerData> players = new ConcurrentHashMap<>();
    private final Map<UUID, PermissionAttachment> attachments = new ConcurrentHashMap<>();
    private final File ranksFile;
    private final File playersFile;

    public RankManager(RangosPlugin plugin) {
        this.plugin = plugin;
        this.ranksFile = new File(plugin.getDataFolder(), "ranks.yml");
        this.playersFile = new File(plugin.getDataFolder(), "players.yml");
    }

    // ------------------------------------------------------------------
    //  Carga y guardado
    // ------------------------------------------------------------------

    public void load() {
        ranks.clear();
        players.clear();

        YamlConfiguration ry = YamlConfiguration.loadConfiguration(ranksFile);
        ConfigurationSection rs = ry.getConfigurationSection("ranks");
        if (rs != null) {
            for (String key : rs.getKeys(false)) {
                ConfigurationSection s = rs.getConfigurationSection(key);
                if (s == null) continue;
                Rank r = new Rank(key.toLowerCase());
                r.setDisplayName(s.getString("display-name", key));
                r.setPrefix(s.getString("prefix", ""));
                r.setSuffix(s.getString("suffix", ""));
                r.setNameColor(s.getString("name-color", "&f"));
                r.setChatColor(s.getString("chat-color", "&f"));
                r.setWeight(s.getInt("weight", 0));
                r.setDefaultRank(s.getBoolean("default", false));
                r.getPermissions().addAll(s.getStringList("permissions"));
                r.getParents().addAll(s.getStringList("parents"));
                ranks.put(r.getId(), r);
            }
        }

        YamlConfiguration py = YamlConfiguration.loadConfiguration(playersFile);
        ConfigurationSection ps = py.getConfigurationSection("players");
        if (ps != null) {
            for (String key : ps.getKeys(false)) {
                UUID uuid;
                try {
                    uuid = UUID.fromString(key);
                } catch (IllegalArgumentException e) {
                    continue;
                }
                ConfigurationSection s = ps.getConfigurationSection(key);
                if (s == null) continue;
                PlayerData d = new PlayerData();
                d.lastName = s.getString("name", "");
                d.rank = s.getString("rank");
                d.expires = s.getLong("expires", 0L);
                d.permissions.addAll(s.getStringList("permissions"));
                players.put(uuid, d);
            }
        }

        if (ensureDefaultRank()) {
            saveRanks();
        }
    }

    /** Garantiza que exista exactamente un rango por defecto. Devuelve true si cambio algo. */
    private boolean ensureDefaultRank() {
        boolean found = false;
        for (Rank r : ranks.values()) {
            if (r.isDefaultRank()) {
                if (found) r.setDefaultRank(false);
                found = true;
            }
        }
        if (found) return false;

        Rank def = ranks.get("default");
        if (def == null) {
            def = new Rank("default");
            def.setDisplayName("&7Jugador");
            def.setPrefix("&7[Jugador]");
            def.setNameColor("&7");
            def.setChatColor("&f");
            def.setWeight(0);
            ranks.put(def.getId(), def);
        }
        def.setDefaultRank(true);
        return true;
    }

    public synchronized void saveRanks() {
        YamlConfiguration y = new YamlConfiguration();
        for (Rank r : getRanksSorted()) {
            String p = "ranks." + r.getId() + ".";
            y.set(p + "display-name", r.getDisplayName());
            y.set(p + "prefix", r.getPrefix());
            y.set(p + "suffix", r.getSuffix());
            y.set(p + "name-color", r.getNameColor());
            y.set(p + "chat-color", r.getChatColor());
            y.set(p + "weight", r.getWeight());
            y.set(p + "default", r.isDefaultRank());
            y.set(p + "parents", new ArrayList<>(r.getParents()));
            y.set(p + "permissions", new ArrayList<>(r.getPermissions()));
        }
        try {
            plugin.getDataFolder().mkdirs();
            y.save(ranksFile);
        } catch (IOException e) {
            plugin.getLogger().severe("No se pudo guardar ranks.yml: " + e.getMessage());
        }
    }

    public synchronized void savePlayers() {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<UUID, PlayerData> e : players.entrySet()) {
            PlayerData d = e.getValue();
            if (d.rank == null && d.permissions.isEmpty()) continue;
            String p = "players." + e.getKey() + ".";
            y.set(p + "name", d.lastName);
            y.set(p + "rank", d.rank);
            y.set(p + "expires", d.expires);
            y.set(p + "permissions", new ArrayList<>(d.permissions));
        }
        try {
            plugin.getDataFolder().mkdirs();
            y.save(playersFile);
        } catch (IOException e) {
            plugin.getLogger().severe("No se pudo guardar players.yml: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------------
    //  Rangos
    // ------------------------------------------------------------------

    public Rank getRank(String id) {
        return id == null ? null : ranks.get(id.toLowerCase());
    }

    public List<Rank> getRanksSorted() {
        List<Rank> list = new ArrayList<>(ranks.values());
        list.sort(Comparator.comparingInt(Rank::getWeight).reversed().thenComparing(Rank::getId));
        return list;
    }

    public Rank getDefaultRank() {
        for (Rank r : ranks.values()) {
            if (r.isDefaultRank()) return r;
        }
        ensureDefaultRank();
        return ranks.get("default");
    }

    public void addRank(Rank rank) {
        ranks.put(rank.getId(), rank);
        saveRanks();
    }

    /** Borra un rango. Devuelve false si es el rango por defecto. */
    public boolean deleteRank(String id) {
        Rank r = getRank(id);
        if (r == null || r.isDefaultRank()) return false;
        ranks.remove(r.getId());
        for (Rank other : ranks.values()) {
            other.getParents().remove(r.getId());
        }
        for (PlayerData d : players.values()) {
            if (r.getId().equals(d.rank)) {
                d.rank = null;
                d.expires = 0;
            }
        }
        saveRanks();
        savePlayers();
        refreshAll();
        return true;
    }

    public void setDefault(Rank rank) {
        for (Rank r : ranks.values()) {
            r.setDefaultRank(r == rank);
        }
        saveRanks();
        refreshAll();
    }

    /** true si anadir "parentId" como padre de "rankId" crearia un ciclo. */
    public boolean wouldCycle(String rankId, String parentId) {
        return reaches(parentId, rankId, new HashSet<>());
    }

    private boolean reaches(String from, String target, Set<String> visited) {
        if (from.equals(target)) return true;
        if (!visited.add(from)) return false;
        Rank r = ranks.get(from);
        if (r == null) return false;
        for (String parent : r.getParents()) {
            if (reaches(parent, target, visited)) return true;
        }
        return false;
    }

    public int countAssigned(String rankId) {
        int n = 0;
        for (PlayerData d : players.values()) {
            if (rankId.equals(d.rank)) n++;
        }
        return n;
    }

    // ------------------------------------------------------------------
    //  Jugadores
    // ------------------------------------------------------------------

    public PlayerData getData(UUID uuid) {
        return players.get(uuid);
    }

    public PlayerData getOrCreateData(UUID uuid, String name) {
        PlayerData d = players.computeIfAbsent(uuid, k -> new PlayerData());
        if (name != null && !name.isEmpty()) d.lastName = name;
        return d;
    }

    /** Actualiza el ultimo nombre conocido de un jugador que ya tiene datos. */
    public void touch(Player player) {
        PlayerData d = players.get(player.getUniqueId());
        if (d != null && !player.getName().equals(d.lastName)) {
            d.lastName = player.getName();
            savePlayers();
        }
    }

    /** Rango efectivo (respeta caducidad); nunca devuelve null. */
    public Rank getRankOf(UUID uuid) {
        PlayerData d = players.get(uuid);
        if (d != null && d.rank != null) {
            boolean expired = d.expires > 0 && System.currentTimeMillis() >= d.expires;
            if (!expired) {
                Rank r = ranks.get(d.rank);
                if (r != null) return r;
            }
        }
        return getDefaultRank();
    }

    /** Asigna un rango. durationMillis <= 0 = permanente. */
    public void setPlayerRank(UUID uuid, String name, Rank rank, long durationMillis) {
        PlayerData d = getOrCreateData(uuid, name);
        d.rank = rank.getId();
        d.expires = durationMillis > 0 ? System.currentTimeMillis() + durationMillis : 0;
        savePlayers();
        refreshPlayer(uuid);
    }

    public void resetPlayerRank(UUID uuid, String name) {
        PlayerData d = getOrCreateData(uuid, name);
        d.rank = null;
        d.expires = 0;
        savePlayers();
        refreshPlayer(uuid);
    }

    public void refreshPlayer(UUID uuid) {
        Player online = Bukkit.getPlayer(uuid);
        if (online != null) {
            apply(online);
            cleanupTeams();
        }
    }

    /** Revisa rangos temporales caducados (se ejecuta periodicamente en el hilo principal). */
    public void checkExpirations() {
        long now = System.currentTimeMillis();
        boolean changed = false;
        for (Map.Entry<UUID, PlayerData> e : players.entrySet()) {
            PlayerData d = e.getValue();
            if (d.rank != null && d.expires > 0 && now >= d.expires) {
                d.rank = null;
                d.expires = 0;
                changed = true;
                Player online = Bukkit.getPlayer(e.getKey());
                if (online != null) {
                    apply(online);
                    Rank def = getDefaultRank();
                    online.sendMessage(plugin.msg("you-lost-rank", "{display}", def.getDisplayName()));
                }
            }
        }
        if (changed) {
            savePlayers();
            cleanupTeams();
        }
    }

    // ------------------------------------------------------------------
    //  Permisos efectivos
    // ------------------------------------------------------------------

    /** Permisos finales: herencia -> rango -> permisos propios del jugador. */
    public Map<String, Boolean> effectivePermissions(UUID uuid) {
        Map<String, Boolean> result = new LinkedHashMap<>();
        collect(getRankOf(uuid), result, new HashSet<>());
        PlayerData d = players.get(uuid);
        if (d != null) {
            for (String node : d.permissions) {
                applyNode(node, result);
            }
        }
        return result;
    }

    private void collect(Rank rank, Map<String, Boolean> result, Set<String> visited) {
        if (rank == null || !visited.add(rank.getId())) return;
        for (String parentId : rank.getParents()) {
            collect(ranks.get(parentId), result, visited);
        }
        for (String node : rank.getPermissions()) {
            applyNode(node, result);
        }
    }

    private void applyNode(String raw, Map<String, Boolean> result) {
        String node = raw == null ? "" : raw.trim().toLowerCase();
        if (node.isEmpty()) return;
        boolean value = true;
        if (node.startsWith("-") || node.startsWith("!")) {
            value = false;
            node = node.substring(1);
            if (node.isEmpty()) return;
        }
        if (node.equals("*")) {
            for (Permission p : Bukkit.getPluginManager().getPermissions()) {
                result.put(p.getName().toLowerCase(), value);
            }
            result.put("*", value);
        } else if (node.endsWith(".*")) {
            String start = node.substring(0, node.length() - 1); // conserva el punto final
            for (Permission p : Bukkit.getPluginManager().getPermissions()) {
                String name = p.getName().toLowerCase();
                if (name.startsWith(start)) result.put(name, value);
            }
            result.put(node, value);
        } else {
            result.put(node, value);
        }
    }

    // ------------------------------------------------------------------
    //  Aplicar a jugadores conectados
    // ------------------------------------------------------------------

    public void refreshAll() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            apply(p);
        }
        cleanupTeams();
    }

    public void apply(Player player) {
        applyPermissions(player);
        applyAppearance(player);
    }

    private void applyPermissions(Player player) {
        UUID uuid = player.getUniqueId();
        PluginManager pm = Bukkit.getPluginManager();
        String permName = PERM_PREFIX + uuid;

        PermissionAttachment old = attachments.remove(uuid);
        if (old != null) {
            try {
                player.removeAttachment(old);
            } catch (IllegalArgumentException ignored) {
                // ya no estaba
            }
        }
        pm.removePermission(permName);

        // Un unico permiso dinamico con todos los permisos como "hijos": es lo mas eficiente.
        Map<String, Boolean> children = new HashMap<>(effectivePermissions(uuid));
        pm.addPermission(new Permission(permName, PermissionDefault.FALSE, children));

        PermissionAttachment attachment = player.addAttachment(plugin);
        attachment.setPermission(permName, true);
        attachments.put(uuid, attachment);

        player.recalculatePermissions();
        player.updateCommands();
    }

    private void applyAppearance(Player player) {
        Rank rank = getRankOf(player.getUniqueId());
        if (rank == null) return;

        // Lista TAB
        if (plugin.getConfig().getBoolean("tablist", true)) {
            String format = plugin.getConfig().getString("format.tablist", "{prefix}{name}{suffix}");
            player.playerListName(TextUtil.color(fill(format, player, rank)));
        } else {
            player.playerListName(null);
        }

        // Nametag + orden del TAB mediante equipos del scoreboard principal
        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        String entry = player.getName();
        Team old = board.getEntryTeam(entry);

        if (!plugin.getConfig().getBoolean("nametag", true)) {
            if (old != null && old.getName().startsWith(TEAM_PREFIX)) old.removeEntry(entry);
            return;
        }

        String teamName = teamName(rank);
        Team team = board.getTeam(teamName);
        if (team == null) team = board.registerNewTeam(teamName);

        team.prefix(TextUtil.color(prefixText(rank)));
        team.suffix(TextUtil.color(suffixText(rank)));
        TextColor tc = TextUtil.colorOf(rank.getNameColor());
        team.color(tc == null ? NamedTextColor.WHITE : NamedTextColor.nearestTo(tc));

        if (old != null && !old.equals(team) && old.getName().startsWith(TEAM_PREFIX)) {
            old.removeEntry(entry);
        }
        if (!team.hasEntry(entry)) team.addEntry(entry);
    }

    /** Nombre del equipo: ordenado por peso (mayor primero) y unico por rango. */
    private String teamName(Rank rank) {
        int w = Math.max(0, Math.min(999, rank.getWeight()));
        return TEAM_PREFIX + String.format("%03d", 999 - w) + Integer.toUnsignedString(rank.getId().hashCode(), 36);
    }

    /** Borra equipos del plugin que se hayan quedado vacios. */
    public void cleanupTeams() {
        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        List<Team> toRemove = new ArrayList<>();
        for (Team t : board.getTeams()) {
            if (t.getName().startsWith(TEAM_PREFIX) && t.getEntries().isEmpty()) toRemove.add(t);
        }
        for (Team t : toRemove) {
            t.unregister();
        }
    }

    public static String prefixText(Rank rank) {
        return rank.getPrefix().isEmpty() ? "" : rank.getPrefix() + " ";
    }

    public static String suffixText(Rank rank) {
        return rank.getSuffix().isEmpty() ? "" : " &r" + rank.getSuffix();
    }

    /** Sustituye {prefix} {suffix} {name} {displayname} {rank} en una plantilla (sin tocar {message}). */
    public String fill(String template, Player player, Rank rank) {
        return template
                .replace("{prefix}", prefixText(rank))
                .replace("{suffix}", suffixText(rank))
                .replace("{name}", rank.getNameColor() + player.getName())
                .replace("{displayname}", rank.getDisplayName())
                .replace("{rank}", rank.getId());
    }

    // ------------------------------------------------------------------
    //  Salida y apagado
    // ------------------------------------------------------------------

    /** Limpia lo aplicado a un jugador que se desconecta. */
    public void cleanup(Player player) {
        UUID uuid = player.getUniqueId();
        PermissionAttachment att = attachments.remove(uuid);
        if (att != null) {
            try {
                player.removeAttachment(att);
            } catch (IllegalArgumentException ignored) {
                // nada
            }
        }
        Bukkit.getPluginManager().removePermission(PERM_PREFIX + uuid);

        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        Team team = board.getEntryTeam(player.getName());
        if (team != null && team.getName().startsWith(TEAM_PREFIX)) team.removeEntry(player.getName());
        cleanupTeams();
    }

    public void shutdown() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            cleanup(p);
            p.playerListName(null);
        }
        savePlayers();
        saveRanks();
    }
}
