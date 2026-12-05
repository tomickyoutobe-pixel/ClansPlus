package dev.clans;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class ClanManager {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    public record Invite(String clanId, long expires) {}

    private final ClansPlugin plugin;
    private final File file;
    private final Map<String, Clan> clans = new LinkedHashMap<>();
    private final Map<UUID, String> byPlayer = new HashMap<>();
    private final Map<UUID, Invite> invites = new HashMap<>();
    private final Set<UUID> clanChat = new HashSet<>();

    public ClanManager(ClansPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "clans.yml");
    }

    // ---------- доступ ----------
    public Clan get(String name) { return name == null ? null : clans.get(name.toLowerCase(Locale.ROOT)); }
    public Clan getByPlayer(UUID u) { String id = byPlayer.get(u); return id == null ? null : clans.get(id); }
    public boolean exists(String name) { return get(name) != null; }
    public Collection<Clan> all() { return clans.values(); }
    public Map<UUID, Invite> invites() { return invites; }
    public Set<UUID> clanChat() { return clanChat; }

    public List<Clan> top() {
        List<Clan> list = new ArrayList<>(clans.values());
        list.sort(Comparator.comparingInt((Clan c) -> c.rating).reversed());
        return list;
    }

    // ---------- операции ----------
    public String validateName(String n) {
        int min = plugin.getConfig().getInt("name-length.min", 3);
        int max = plugin.getConfig().getInt("name-length.max", 16);
        if (n.length() < min || n.length() > max) return "Длина названия: от " + min + " до " + max + " символов.";
        if (!n.matches("[\\p{L}\\p{N}_]+")) return "Разрешены только буквы, цифры и _.";
        if (exists(n)) return "Клан с таким названием уже существует.";
        return null;
    }

    public Clan create(String plain, NameStyle style, UUID owner) {
        Clan c = new Clan(plain.toLowerCase(Locale.ROOT), plain);
        c.style = style;
        c.owner = owner;
        c.members.add(owner);
        clans.put(c.id, c);
        byPlayer.put(owner, c.id);
        save();
        return c;
    }

    public void join(Clan c, UUID u) {
        c.members.add(u);
        byPlayer.put(u, c.id);
        invites.remove(u);
        save();
    }

    public void leave(Clan c, UUID u) {
        c.members.remove(u);
        c.officers.remove(u);
        byPlayer.remove(u);
        clanChat.remove(u);
        save();
    }

    public void disband(Clan c) {
        for (UUID u : c.members) {
            byPlayer.remove(u);
            clanChat.remove(u);
        }
        clans.remove(c.id);
        plugin.wars().removeClan(c.id);
        save();
    }

    public void sendClanChat(Player from, Clan c, String text) {
        String role = c.isLeader(from.getUniqueId()) ? "★ " : c.isOfficer(from.getUniqueId()) ? "☆ " : "";
        Component msg = MM.deserialize("<dark_gray>[<gold>Клан-чат</gold>] </dark_gray>")
                .append(c.tag())
                .append(Component.text(" " + role + from.getName() + ": ", NamedTextColor.GRAY))
                .append(Component.text(text, NamedTextColor.YELLOW));
        c.broadcast(msg);
        Bukkit.getConsoleSender().sendMessage(msg);
    }

    // ---------- хранение ----------
    public void load() {
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = y.getConfigurationSection("clans");
        if (root == null) return;
        for (String id : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(id);
            if (s == null) continue;
            Clan c = new Clan(id, s.getString("name", id));
            c.owner = UUID.fromString(s.getString("owner", ""));
            for (String u : s.getStringList("members")) c.members.add(UUID.fromString(u));
            for (String u : s.getStringList("officers")) c.officers.add(UUID.fromString(u));
            c.rating = s.getInt("rating", 1000);
            c.wins = s.getInt("wins");
            c.losses = s.getInt("losses");
            c.kills = s.getInt("kills");
            c.created = s.getLong("created", System.currentTimeMillis());
            c.style = NameStyle.load(s.getConfigurationSection("style"));
            ConfigurationSection h = s.getConfigurationSection("home");
            if (h != null) {
                World w = Bukkit.getWorld(h.getString("world", ""));
                if (w != null) {
                    c.home = new Location(w, h.getDouble("x"), h.getDouble("y"), h.getDouble("z"),
                            (float) h.getDouble("yaw"), (float) h.getDouble("pitch"));
                }
            }
            clans.put(id, c);
            for (UUID u : c.members) byPlayer.put(u, id);
        }
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Clan c : clans.values()) {
            String p = "clans." + c.id;
            y.set(p + ".name", c.plain);
            y.set(p + ".owner", c.owner.toString());
            y.set(p + ".members", c.members.stream().map(UUID::toString).toList());
            y.set(p + ".officers", c.officers.stream().map(UUID::toString).toList());
            y.set(p + ".rating", c.rating);
            y.set(p + ".wins", c.wins);
            y.set(p + ".losses", c.losses);
            y.set(p + ".kills", c.kills);
            y.set(p + ".created", c.created);
            c.style.save(y.createSection(p + ".style"));
            if (c.home != null && c.home.getWorld() != null) {
                y.set(p + ".home.world", c.home.getWorld().getName());
                y.set(p + ".home.x", c.home.getX());
                y.set(p + ".home.y", c.home.getY());
                y.set(p + ".home.z", c.home.getZ());
                y.set(p + ".home.yaw", c.home.getYaw());
                y.set(p + ".home.pitch", c.home.getPitch());
            }
        }
        try {
            plugin.getDataFolder().mkdirs();
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("Не удалось сохранить clans.yml: " + e.getMessage());
        }
    }
}
