package dev.clans;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

public class Clan {

    public final String id;      // название в нижнем регистре (ключ)
    public final String plain;   // название как ввёл игрок
    public NameStyle style = new NameStyle();
    public UUID owner;
    public final Set<UUID> members = new LinkedHashSet<>();
    public final Set<UUID> officers = new LinkedHashSet<>();
    public Location home;
    public int rating = 1000;
    public int wins, losses, kills;
    public long created = System.currentTimeMillis();

    public Clan(String id, String plain) {
        this.id = id;
        this.plain = plain;
    }

    /** Красивое название клана (с цветом/градиентом/стилями). */
    public Component tag() {
        return MiniMessage.miniMessage().deserialize(style.mini(plain));
    }

    public boolean isLeader(UUID u) { return u.equals(owner); }
    public boolean isOfficer(UUID u) { return officers.contains(u); }
    public boolean canManage(UUID u) { return isLeader(u) || isOfficer(u); }

    public void broadcast(Component c) {
        for (UUID u : members) {
            Player p = Bukkit.getPlayer(u);
            if (p != null) p.sendMessage(c);
        }
    }
}
