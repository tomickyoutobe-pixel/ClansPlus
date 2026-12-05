package dev.clans;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.*;

public class ClanCommand implements CommandExecutor, TabCompleter {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final String P = "<gold><bold>Кланы</bold></gold> <dark_gray>»</dark_gray> ";
    private static final List<String> SUBS = List.of("create", "delete", "invite", "accept", "deny", "leave", "kick",
            "promote", "demote", "transfer", "sethome", "home", "chat", "info", "list", "top", "war", "style", "help");

    private final ClansPlugin plugin;
    private final ClanManager cm;

    public ClanCommand(ClansPlugin plugin) {
        this.plugin = plugin;
        this.cm = plugin.clans();
    }

    // ---------- утилиты ----------
    private void send(CommandSender s, String mini, TagResolver... r) {
        s.sendMessage(MM.deserialize(P + mini, r));
    }

    private static TagResolver u(String key, String value) { return Placeholder.unparsed(key, value); }

    private Clan mine(Player p) {
        Clan c = cm.getByPlayer(p.getUniqueId());
        if (c == null) send(p, "<red>Вы не состоите в клане.");
        return c;
    }

    private UUID memberByName(Clan c, String name) {
        for (UUID id : c.members) {
            OfflinePlayer op = Bukkit.getOfflinePlayer(id);
            if (name.equalsIgnoreCase(op.getName())) return id;
        }
        return null;
    }

    private String nameOf(UUID id) {
        String n = Bukkit.getOfflinePlayer(id).getName();
        return n == null ? "?" : n;
    }

    // ---------- обработка ----------
    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            send(sender, "<red>Только для игроков.");
            return true;
        }
        if (cmd.getName().equalsIgnoreCase("cc")) {
            chat(p, args, 0);
            return true;
        }
        if (args.length == 0) {
            help(p);
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "create", "создать" -> create(p, args);
            case "delete", "удалить" -> delete(p, args);
            case "invite", "пригласить" -> invite(p, args);
            case "accept", "принять" -> accept(p);
            case "deny", "отклонить" -> deny(p);
            case "leave", "выйти" -> leave(p);
            case "kick", "кик" -> kick(p, args);
            case "promote" -> role(p, args, true);
            case "demote" -> role(p, args, false);
            case "transfer" -> transfer(p, args);
            case "sethome" -> sethome(p);
            case "home" -> home(p);
            case "chat" -> chat(p, args, 1);
            case "info" -> info(p, args);
            case "list" -> list(p);
            case "top" -> top(p);
            case "war" -> war(p, args);
            case "style", "menu" -> style(p);
            case "admin" -> admin(p, args);
            default -> help(p);
        }
        return true;
    }

    private void help(Player p) {
        p.sendMessage(MM.deserialize("""
                <gold><bold>━━━ Кланы ━━━</bold></gold>
                <yellow>/clan create [название]</yellow> <gray>— создать клан (откроется меню оформления)</gray>
                <yellow>/clan style</yellow> <gray>— изменить оформление названия</gray>
                <yellow>/clan invite|kick|promote|demote|transfer [игрок]</yellow>
                <yellow>/clan accept | deny | leave | delete</yellow>
                <yellow>/clan sethome | home</yellow> <gray>— точка дома клана</gray>
                <yellow>/clan chat</yellow> <gray>(или /cc) — клановый чат</gray>
                <yellow>/clan war [клан] | accept | deny | status</yellow> <gray>— клановые войны</gray>
                <yellow>/clan info [клан] | list | top</yellow>"""));
    }

    // ---------- создание / удаление ----------
    private void create(Player p, String[] a) {
        if (cm.getByPlayer(p.getUniqueId()) != null) {
            send(p, "<red>Вы уже состоите в клане.");
            return;
        }
        if (a.length < 2) {
            send(p, "<gray>Использование: <white>/clan create [название]");
            return;
        }
        String err = cm.validateName(a[1]);
        if (err != null) {
            send(p, "<red><ph_e>", u("ph_e", err));
            return;
        }
        plugin.menus().openCreate(p, a[1]);
    }

    private void delete(Player p, String[] a) {
        Clan c = mine(p);
        if (c == null) return;
        if (!c.isLeader(p.getUniqueId())) {
            send(p, "<red>Только лидер может удалить клан.");
            return;
        }
        if (a.length < 2 || !a[1].equalsIgnoreCase("confirm")) {
            send(p, "<yellow>Для подтверждения введите: <white>/clan delete confirm");
            return;
        }
        Component msg = MM.deserialize(P + "<red>Клан <ph_c><red> был распущен.", Placeholder.component("ph_c", c.tag()));
        c.broadcast(msg);
        cm.disband(c);
    }

    private void style(Player p) {
        Clan c = mine(p);
        if (c == null) return;
        if (!c.isLeader(p.getUniqueId())) {
            send(p, "<red>Только лидер может менять оформление.");
            return;
        }
        plugin.menus().openEdit(p, c);
    }

    // ---------- участники ----------
    private void invite(Player p, String[] a) {
        Clan c = mine(p);
        if (c == null) return;
        if (!c.canManage(p.getUniqueId())) {
            send(p, "<red>Приглашать может лидер или офицер.");
            return;
        }
        if (a.length < 2) {
            send(p, "<gray>Использование: <white>/clan invite [игрок]");
            return;
        }
        Player t = Bukkit.getPlayerExact(a[1]);
        if (t == null) {
            send(p, "<red>Игрок не в сети.");
            return;
        }
        if (cm.getByPlayer(t.getUniqueId()) != null) {
            send(p, "<red>Игрок уже состоит в клане.");
            return;
        }
        if (c.members.size() >= plugin.getConfig().getInt("max-members", 20)) {
            send(p, "<red>В клане нет свободных мест.");
            return;
        }
        long exp = System.currentTimeMillis() + plugin.getConfig().getLong("invite-expire-seconds", 60) * 1000L;
        cm.invites().put(t.getUniqueId(), new ClanManager.Invite(c.id, exp));
        send(p, "<green>Приглашение отправлено игроку <white><ph_n></white>.", u("ph_n", t.getName()));
        t.sendMessage(MM.deserialize(P + "<gray>Клан </gray><ph_c><gray> приглашает вас! </gray>"
                        + "<click:run_command:'/clan accept'><green><bold>[Принять]</bold></green></click> "
                        + "<click:run_command:'/clan deny'><red>[Отклонить]</red></click>",
                Placeholder.component("ph_c", c.tag())));
    }

    private void accept(Player p) {
        ClanManager.Invite inv = cm.invites().get(p.getUniqueId());
        if (inv == null || inv.expires() < System.currentTimeMillis()) {
            cm.invites().remove(p.getUniqueId());
            send(p, "<red>У вас нет действующих приглашений.");
            return;
        }
        if (cm.getByPlayer(p.getUniqueId()) != null) {
            send(p, "<red>Вы уже состоите в клане.");
            return;
        }
        Clan c = cm.get(inv.clanId());
        if (c == null) {
            send(p, "<red>Этот клан больше не существует.");
            return;
        }
        if (c.members.size() >= plugin.getConfig().getInt("max-members", 20)) {
            send(p, "<red>В клане нет свободных мест.");
            return;
        }
        cm.join(c, p.getUniqueId());
        c.broadcast(MM.deserialize(P + "<green><ph_n> вступил в клан!", u("ph_n", p.getName())));
    }

    private void deny(Player p) {
        if (cm.invites().remove(p.getUniqueId()) != null) send(p, "<gray>Приглашение отклонено.");
        else send(p, "<red>У вас нет приглашений.");
    }

    private void leave(Player p) {
        Clan c = mine(p);
        if (c == null) return;
        if (c.isLeader(p.getUniqueId())) {
            send(p, "<red>Лидер не может выйти. Передайте клан (<white>/clan transfer</white>) или удалите (<white>/clan delete</white>).");
            return;
        }
        cm.leave(c, p.getUniqueId());
        send(p, "<gray>Вы покинули клан.");
        c.broadcast(MM.deserialize(P + "<yellow><ph_n> покинул клан.", u("ph_n", p.getName())));
    }

    private void kick(Player p, String[] a) {
        Clan c = mine(p);
        if (c == null) return;
        if (!c.canManage(p.getUniqueId())) {
            send(p, "<red>Исключать может лидер или офицер.");
            return;
        }
        if (a.length < 2) {
            send(p, "<gray>Использование: <white>/clan kick [игрок]");
            return;
        }
        UUID t = memberByName(c, a[1]);
        if (t == null) {
            send(p, "<red>Такого игрока нет в вашем клане.");
            return;
        }
        if (c.isLeader(t) || (c.isOfficer(t) && !c.isLeader(p.getUniqueId()))) {
            send(p, "<red>Вы не можете исключить этого игрока.");
            return;
        }
        cm.leave(c, t);
        c.broadcast(MM.deserialize(P + "<yellow><ph_n> исключён из клана.", u("ph_n", nameOf(t))));
        Player tp = Bukkit.getPlayer(t);
        if (tp != null) send(tp, "<red>Вы были исключены из клана.");
    }

    private void role(Player p, String[] a, boolean promote) {
        Clan c = mine(p);
        if (c == null) return;
        if (!c.isLeader(p.getUniqueId())) {
            send(p, "<red>Только лидер может менять роли.");
            return;
        }
        if (a.length < 2) {
            send(p, "<gray>Использование: <white>/clan " + (promote ? "promote" : "demote") + " [игрок]");
            return;
        }
        UUID t = memberByName(c, a[1]);
        if (t == null || c.isLeader(t)) {
            send(p, "<red>Игрок не найден или это лидер.");
            return;
        }
        if (promote) c.officers.add(t); else c.officers.remove(t);
        cm.save();
        c.broadcast(MM.deserialize(P + "<yellow><ph_n> теперь <ph_role>.", u("ph_n", nameOf(t)), u("ph_role", promote ? "офицер" : "участник")));
    }

    private void transfer(Player p, String[] a) {
        Clan c = mine(p);
        if (c == null) return;
        if (!c.isLeader(p.getUniqueId())) {
            send(p, "<red>Только лидер может передать клан.");
            return;
        }
        if (a.length < 2) {
            send(p, "<gray>Использование: <white>/clan transfer [игрок]");
            return;
        }
        UUID t = memberByName(c, a[1]);
        if (t == null || t.equals(p.getUniqueId())) {
            send(p, "<red>Игрок не найден.");
            return;
        }
        c.owner = t;
        c.officers.remove(t);
        c.officers.add(p.getUniqueId());
        cm.save();
        c.broadcast(MM.deserialize(P + "<gold><ph_n> стал новым лидером клана!", u("ph_n", nameOf(t))));
    }

    // ---------- дом ----------
    private void sethome(Player p) {
        Clan c = mine(p);
        if (c == null) return;
        if (!c.canManage(p.getUniqueId())) {
            send(p, "<red>Ставить дом может лидер или офицер.");
            return;
        }
        c.home = p.getLocation();
        cm.save();
        send(p, "<green>Дом клана установлен.");
    }

    private void home(Player p) {
        Clan c = mine(p);
        if (c == null) return;
        if (c.home == null || c.home.getWorld() == null) {
            send(p, "<red>Дом клана не установлен.");
            return;
        }
        int warmup = plugin.getConfig().getInt("home-warmup-seconds", 3);
        var start = p.getLocation();
        new BukkitRunnable() {
            int left = warmup;

            @Override
            public void run() {
                if (!p.isOnline()) { cancel(); return; }
                if (p.getWorld() != start.getWorld() || p.getLocation().distanceSquared(start) > 1.5) {
                    p.sendActionBar(Component.text("Телепортация отменена — вы сдвинулись", NamedTextColor.RED));
                    cancel();
                    return;
                }
                if (left <= 0) {
                    p.teleport(c.home);
                    p.sendActionBar(Component.text("Добро пожаловать домой!", NamedTextColor.GREEN));
                    cancel();
                    return;
                }
                p.sendActionBar(Component.text("Телепорт через " + left + " сек. Не двигайтесь!", NamedTextColor.YELLOW));
                left--;
            }
        }.runTaskTimer(plugin, 0L, 20L);
    }

    // ---------- чат ----------
    private void chat(Player p, String[] a, int from) {
        Clan c = mine(p);
        if (c == null) return;
        if (a.length <= from) {
            if (cm.clanChat().remove(p.getUniqueId())) send(p, "<gray>Клановый чат: <red>выключен</red> <gray>(пишете в общий)");
            else {
                cm.clanChat().add(p.getUniqueId());
                send(p, "<gray>Клановый чат: <green>включён</green> <gray>(все сообщения видит только клан)");
            }
            return;
        }
        cm.sendClanChat(p, c, String.join(" ", Arrays.copyOfRange(a, from, a.length)));
    }

    // ---------- информация ----------
    private void info(Player p, String[] a) {
        Clan c = a.length >= 2 ? cm.get(a[1]) : mine(p);
        if (c == null) {
            if (a.length >= 2) send(p, "<red>Клан не найден.");
            return;
        }
        List<Component> names = new ArrayList<>();
        for (UUID id : c.members) {
            boolean online = Bukkit.getPlayer(id) != null;
            String prefix = c.isLeader(id) ? "★ " : c.isOfficer(id) ? "☆ " : "";
            names.add(Component.text(prefix + nameOf(id), online ? NamedTextColor.GREEN : NamedTextColor.GRAY));
        }
        int pos = cm.top().indexOf(c) + 1;
        p.sendMessage(MM.deserialize("<dark_gray>━━━━━ </dark_gray><ph_c><dark_gray> ━━━━━</dark_gray>", Placeholder.component("ph_c", c.tag())));
        p.sendMessage(MM.deserialize("<gray>Рейтинг: <yellow><ph_r></yellow> <dark_gray>(#<ph_pos>)</dark_gray>  <gray>Победы: <green><ph_w></green>  Поражения: <red><ph_l></red>  Убийств: <white><ph_k></white>",
                u("ph_r", String.valueOf(c.rating)), u("ph_pos", String.valueOf(pos)), u("ph_w", String.valueOf(c.wins)),
                u("ph_l", String.valueOf(c.losses)), u("ph_k", String.valueOf(c.kills))));
        p.sendMessage(MM.deserialize("<gray>Участники <white>(<ph_n>/<ph_max>)</white>: <ph_list>",
                u("ph_n", String.valueOf(c.members.size())), u("ph_max", String.valueOf(plugin.getConfig().getInt("max-members", 20))),
                Placeholder.component("ph_list", Component.join(JoinConfiguration.commas(true), names))));
        WarManager.War w = plugin.wars().getWar(c.id);
        if (w != null) {
            Clan enemy = cm.get(w.other(c.id));
            if (enemy != null) {
                p.sendMessage(MM.deserialize("<red>⚔ В войне с </red><ph_e><gray> — счёт <white><ph_a> : <ph_b></white>",
                        Placeholder.component("ph_e", enemy.tag()), u("ph_a", String.valueOf(w.score(c.id))), u("ph_b", String.valueOf(w.score(enemy.id)))));
            }
        }
    }

    private void list(Player p) {
        if (cm.all().isEmpty()) {
            send(p, "<gray>Кланов пока нет.");
            return;
        }
        List<Component> tags = new ArrayList<>();
        for (Clan c : cm.all()) tags.add(c.tag());
        send(p, "<gray>Кланы (<ph_n>): <ph_l>", u("ph_n", String.valueOf(tags.size())),
                Placeholder.component("ph_l", Component.join(JoinConfiguration.commas(true), tags)));
    }

    private void top(Player p) {
        p.sendMessage(MM.deserialize("<gold><bold>━━━ Топ кланов ━━━</bold></gold>"));
        List<Clan> top = cm.top();
        for (int i = 0; i < Math.min(10, top.size()); i++) {
            Clan c = top.get(i);
            p.sendMessage(MM.deserialize("<yellow>#<ph_i></yellow> <ph_c> <dark_gray>—</dark_gray> <white><ph_r></white> <gray>(<ph_w>W / <ph_l>L)</gray>",
                    u("ph_i", String.valueOf(i + 1)), Placeholder.component("ph_c", c.tag()), u("ph_r", String.valueOf(c.rating)),
                    u("ph_w", String.valueOf(c.wins)), u("ph_l", String.valueOf(c.losses))));
        }
    }

    // ---------- войны ----------
    private void war(Player p, String[] a) {
        Clan c = mine(p);
        if (c == null) return;
        if (a.length < 2) {
            send(p, "<gray>Использование: <white>/clan war [клан]</white> | accept | deny | status");
            return;
        }
        WarManager wm = plugin.wars();
        switch (a[1].toLowerCase(Locale.ROOT)) {
            case "status" -> {
                WarManager.War w = wm.getWar(c.id);
                Clan enemy = w == null ? null : cm.get(w.other(c.id));
                if (w == null || enemy == null) {
                    send(p, "<gray>Ваш клан сейчас не воюет.");
                    return;
                }
                long sec = Math.max(0, (w.end - System.currentTimeMillis()) / 1000);
                send(p, "<red>⚔</red> <gray>против </gray><ph_e><gray> | счёт <white><ph_a> : <ph_b></white> | осталось <white><ph_m>:<ph_s></white>",
                        Placeholder.component("ph_e", enemy.tag()), u("ph_a", String.valueOf(w.score(c.id))),
                        u("ph_b", String.valueOf(w.score(enemy.id))), u("ph_m", String.valueOf(sec / 60)), u("ph_s", String.format("%02d", sec % 60)));
            }
            case "deny" -> {
                if (!c.canManage(p.getUniqueId())) { send(p, "<red>Нет прав."); return; }
                if (wm.pending(c.id) == null) { send(p, "<red>Нет входящих вызовов."); return; }
                wm.deny(c.id);
                send(p, "<gray>Вызов отклонён.");
            }
            case "accept" -> {
                if (!c.canManage(p.getUniqueId())) { send(p, "<red>Нет прав."); return; }
                WarManager.Challenge ch = wm.pending(c.id);
                Clan from = ch == null ? null : cm.get(ch.from());
                if (from == null) { send(p, "<red>Нет входящих вызовов."); return; }
                if (wm.getWar(c.id) != null || wm.getWar(from.id) != null) { send(p, "<red>Один из кланов уже воюет."); return; }
                wm.start(from, c);
            }
            default -> {
                if (!c.canManage(p.getUniqueId())) { send(p, "<red>Объявлять войну может лидер или офицер."); return; }
                Clan target = cm.get(a[1]);
                if (target == null) { send(p, "<red>Клан не найден."); return; }
                if (target == c) { send(p, "<red>Нельзя воевать с самим собой."); return; }
                if (wm.getWar(c.id) != null || wm.getWar(target.id) != null) { send(p, "<red>Один из кланов уже воюет."); return; }
                wm.challenge(c, target);
                send(p, "<green>Вызов отправлен клану <ph_t><green>.", Placeholder.component("ph_t", target.tag()));
                target.broadcast(MM.deserialize(P + "<red>⚔</red> <gray>Клан </gray><ph_c><gray> бросает вам вызов! </gray>"
                                + "<click:run_command:'/clan war accept'><green><bold>[Принять]</bold></green></click> "
                                + "<click:run_command:'/clan war deny'><red>[Отклонить]</red></click>",
                        Placeholder.component("ph_c", c.tag())));
            }
        }
    }

    // ---------- админ ----------
    private void admin(Player p, String[] a) {
        if (!p.hasPermission("clans.admin")) {
            send(p, "<red>Нет прав.");
            return;
        }
        if (a.length >= 3 && a[1].equalsIgnoreCase("delete")) {
            Clan c = cm.get(a[2]);
            if (c == null) { send(p, "<red>Клан не найден."); return; }
            cm.disband(c);
            send(p, "<green>Клан удалён.");
        } else {
            send(p, "<gray>Использование: <white>/clan admin delete [клан]");
        }
    }

    // ---------- Tab ----------
    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] a) {
        if (cmd.getName().equalsIgnoreCase("cc") || !(sender instanceof Player p)) return List.of();
        Clan mine = cm.getByPlayer(p.getUniqueId());
        if (a.length == 1) return filter(SUBS, a[0]);
        String sub = a[0].toLowerCase(Locale.ROOT);
        if (a.length == 2) {
            switch (sub) {
                case "invite" -> {
                    List<String> l = new ArrayList<>();
                    for (Player o : Bukkit.getOnlinePlayers()) if (cm.getByPlayer(o.getUniqueId()) == null) l.add(o.getName());
                    return filter(l, a[1]);
                }
                case "kick", "promote", "demote", "transfer" -> {
                    List<String> l = new ArrayList<>();
                    if (mine != null) for (UUID id : mine.members) l.add(nameOf(id));
                    return filter(l, a[1]);
                }
                case "info" -> { return filter(clanNames(), a[1]); }
                case "war" -> {
                    List<String> l = new ArrayList<>(clanNames());
                    l.addAll(List.of("accept", "deny", "status"));
                    return filter(l, a[1]);
                }
                case "delete" -> { return filter(List.of("confirm"), a[1]); }
                case "admin" -> { return filter(List.of("delete"), a[1]); }
                default -> { return List.of(); }
            }
        }
        if (a.length == 3 && sub.equals("admin")) return filter(clanNames(), a[2]);
        return List.of();
    }

    private List<String> clanNames() {
        List<String> l = new ArrayList<>();
        for (Clan c : cm.all()) l.add(c.plain);
        return l;
    }

    private List<String> filter(List<String> src, String prefix) {
        String pr = prefix.toLowerCase(Locale.ROOT);
        return src.stream().filter(s -> s.toLowerCase(Locale.ROOT).startsWith(pr)).sorted().toList();
    }
}
