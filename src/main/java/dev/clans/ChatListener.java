package dev.clans;

import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

public class ChatListener implements Listener {

    private final ClansPlugin plugin;

    public ChatListener(ClansPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        Player p = e.getPlayer();
        ClanManager cm = plugin.clans();
        Clan c = cm.getByPlayer(p.getUniqueId());
        if (c == null) {
            cm.clanChat().remove(p.getUniqueId());
            return;
        }

        // режим клан-чата
        if (cm.clanChat().contains(p.getUniqueId())) {
            e.setCancelled(true);
            String text = PlainTextComponentSerializer.plainText().serialize(e.message());
            Bukkit.getScheduler().runTask(plugin, () -> cm.sendClanChat(p, c, text));
            return;
        }

        // префикс клана в общем чате
        if (plugin.getConfig().getBoolean("chat-prefix", true)) {
            Component tag = c.tag();
            e.renderer(ChatRenderer.viewerUnaware((src, name, msg) ->
                    Component.text("[", NamedTextColor.DARK_GRAY)
                            .append(tag)
                            .append(Component.text("] ", NamedTextColor.DARK_GRAY))
                            .append(name)
                            .append(Component.text(": ", NamedTextColor.GRAY))
                            .append(msg)));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        plugin.clans().clanChat().remove(e.getPlayer().getUniqueId());
    }
}
