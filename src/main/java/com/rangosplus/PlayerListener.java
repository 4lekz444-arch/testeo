package com.rangosplus;

import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.ServerLoadEvent;

public final class PlayerListener implements Listener {

    private final RangosPlugin plugin;
    private final RankManager manager;

    public PlayerListener(RangosPlugin plugin, RankManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        manager.touch(player);
        manager.apply(player);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        manager.cleanup(event.getPlayer());
    }

    /** Cuando todos los plugins han cargado sus permisos, recalcula comodines (*, plugin.*). */
    @EventHandler
    public void onServerLoad(ServerLoadEvent event) {
        manager.refreshAll();
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onChat(AsyncChatEvent event) {
        if (!plugin.getConfig().getBoolean("chat", true)) {
            return;
        }
        Rank rank = manager.getRankOf(event.getPlayer().getUniqueId());
        if (rank == null) {
            return;
        }
        event.renderer(ChatRenderer.viewerUnaware((source, sourceDisplayName, message) ->
                render(source, rank, message)));
    }

    private Component render(Player source, Rank rank, Component message) {
        String format = plugin.getConfig().getString("format.chat", "{prefix}{name}{suffix}&8 » {message}");
        String filled = manager.fill(format, source, rank);

        String before = filled;
        String after = "";
        int index = filled.indexOf("{message}");
        if (index >= 0) {
            before = filled.substring(0, index);
            after = filled.substring(index + "{message}".length());
        }

        Component body = message;
        if (source.hasPermission("rangos.chat.color")) {
            String plain = PlainTextComponentSerializer.plainText().serialize(message);
            body = TextUtil.color(plain);
        }
        TextColor chatColor = TextUtil.colorOf(rank.getChatColor());
        if (chatColor != null) {
            body = body.colorIfAbsent(chatColor);
        }
        return TextUtil.color(before).append(body).append(TextUtil.color(after));
    }
}
