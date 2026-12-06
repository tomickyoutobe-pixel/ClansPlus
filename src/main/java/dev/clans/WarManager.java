package dev.clans;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;

import java.util.*;

public class WarManager implements Listener {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    public record Challenge(String from, long expires) {}

    public static class War {
        public final String a, b;
        public int scoreA, scoreB;
        public final long end;

        War(String a, String b, long end) { this.a = a; this.b = b; this.end = end; }

        public boolean has(String id) { return a.equals(id) || b.equals(id); }
        public String other(String id) { return a.equals(id) ? b : a; }
        public int score(String id) { return a.equals(id) ? scoreA : scoreB; }
        void add(String id) { if (a.equals(id)) scoreA++; else scoreB++; }
    }

    private final ClansPlugin plugin;
    private final Map<String, Challenge> challenges = new HashMap<>(); // ключ = id клана-цели
    private final List<War> wars = new ArrayList<>();

    public WarManager(ClansPlugin plugin) {
        this.plugin = plugin;
        plugin.getServer().getScheduler().runTaskTimer(plugin, () -> tick(), 20L, 20L);
    }

    public War getWar(String clanId) {
        for (War w : wars) if (w.has(clanId)) return w;
        return null;
    }

    public Challenge pending(String targetId) {
        Challenge c = challenges.get(targetId);
        if (c != null && c.expires() < System.currentTimeMillis()) {
            challenges.remove(targetId);
            return null;
        }
        return c;
    }

    public void challenge(Clan from, Clan to) {
        long exp = System.currentTimeMillis() + plugin.getConfig().getLong("war.challenge-expire-seconds", 60) * 1000L;
        challenges.put(to.id, new Challenge(from.id, exp));
    }

    public void deny(String targetId) { challenges.remove(targetId); }

    public void start(Clan a, Clan b) {
        challenges.remove(a.id);
        challenges.remove(b.id);
        long minutes = plugin.getConfig().getLong("war.duration-minutes", 15);
        War w = new War(a.id, b.id, System.currentTimeMillis() + minutes * 60_000L);
        wars.add(w);
        Component msgA = MM.deserialize("<red><bold>⚔ ВОЙНА!</bold></red> <gray>Ваш клан против <ph_enemy></gray><gray>. Длительность: <white><ph_m> мин.</white></gray>",
                Placeholder.component("ph_enemy", b.tag()), Placeholder.unparsed("ph_m", String.valueOf(minutes)));
        Component msgB = MM.deserialize("<red><bold>⚔ ВОЙНА!</bold></red> <gray>Ваш клан против <ph_enemy></gray><gray>. Длительность: <white><ph_m> мин.</white></gray>",
                Placeholder.component("ph_enemy", a.tag()), Placeholder.unparsed("ph_m", String.valueOf(minutes)));
        a.broadcast(msgA);
        b.broadcast(msgB);
    }

    public void removeClan(String id) {
        wars.removeIf(w -> w.has(id));
        challenges.remove(id);
        challenges.values().removeIf(c -> c.from().equals(id));
    }

    private void tick() {
        long now = System.currentTimeMillis();
        challenges.values().removeIf(c -> c.expires() < now);
        for (War w : new ArrayList<>(wars)) {
            if (now >= w.end) finish(w);
        }
    }

    private void finish(War w) {
        wars.remove(w);
        ClanManager cm = plugin.clans();
        Clan a = cm.get(w.a), b = cm.get(w.b);
        if (a == null || b == null) return;

        int win = plugin.getConfig().getInt("war.win-rating", 25);
        int lose = plugin.getConfig().getInt("war.lose-rating", 20);

        Component result;
        if (w.scoreA == w.scoreB) {
            result = MM.deserialize("<yellow><bold>Война закончилась вничью</bold></yellow> <gray>(<ph_a> : <ph_b>)</gray>",
                    Placeholder.unparsed("ph_a", String.valueOf(w.scoreA)), Placeholder.unparsed("ph_b", String.valueOf(w.scoreB)));
        } else {
            Clan winner = w.scoreA > w.scoreB ? a : b;
            Clan loser = winner == a ? b : a;
            winner.rating += win;
            winner.wins++;
            loser.rating = Math.max(0, loser.rating - lose);
            loser.losses++;
            result = MM.deserialize("<gold><bold>Война окончена!</bold></gold> <gray>Победил клан </gray><ph_winner><gray> со счётом <white><ph_a> : <ph_b></white> (<green>+<ph_win></green> / <red>-<ph_lose></red> рейтинга)</gray>",
                    Placeholder.component("ph_winner", winner.tag()),
                    Placeholder.unparsed("ph_a", String.valueOf(Math.max(w.scoreA, w.scoreB))),
                    Placeholder.unparsed("ph_b", String.valueOf(Math.min(w.scoreA, w.scoreB))),
                    Placeholder.unparsed("ph_win", String.valueOf(win)),
                    Placeholder.unparsed("ph_lose", String.valueOf(lose)));
        }
        a.broadcast(result);
        b.broadcast(result);
        cm.save();
    }

    // ---------- события ----------
    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player victim = e.getEntity();
        Player killer = victim.getKiller();
        if (killer == null) return;
        ClanManager cm = plugin.clans();
        Clan cv = cm.getByPlayer(victim.getUniqueId());
        Clan ck = cm.getByPlayer(killer.getUniqueId());
        if (cv == null || ck == null || cv == ck) return;
        War w = getWar(ck.id);
        if (w == null || !w.other(ck.id).equals(cv.id)) return;

        w.add(ck.id);
        ck.kills++;
        ck.rating += plugin.getConfig().getInt("war.kill-rating", 1);
        cm.save();

        Component score = MM.deserialize("<red>⚔</red> <white><ph_k></white> <gray>убил</gray> <white><ph_v></white> <dark_gray>|</dark_gray> <gray>Счёт: <white><ph_a> : <ph_b></white>",
                Placeholder.unparsed("ph_k", killer.getName()), Placeholder.unparsed("ph_v", victim.getName()),
                Placeholder.unparsed("ph_a", String.valueOf(w.scoreA)), Placeholder.unparsed("ph_b", String.valueOf(w.scoreB)));
        ck.broadcast(score);
        cv.broadcast(score);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (plugin.getConfig().getBoolean("friendly-fire", false)) return;
        if (!(e.getEntity() instanceof Player victim)) return;
        Player attacker = null;
        if (e.getDamager() instanceof Player pl) attacker = pl;
        else if (e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player sh) attacker = sh;
        if (attacker == null || attacker == victim) return;
        Clan ca = plugin.clans().getByPlayer(attacker.getUniqueId());
        Clan cv = plugin.clans().getByPlayer(victim.getUniqueId());
        if (ca != null && ca == cv) e.setCancelled(true);
    }
}
