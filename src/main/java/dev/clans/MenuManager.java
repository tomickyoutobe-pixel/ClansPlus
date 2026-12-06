package dev.clans;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Меню оформления названия клана (создание и редактирование). */
public class MenuManager implements Listener {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    record Col(String name, String hex, Material mat) {}

    static final List<Col> PALETTE = List.of(
            new Col("Чёрный", "#000000", Material.BLACK_WOOL),
            new Col("Тёмно-синий", "#0000AA", Material.BLUE_WOOL),
            new Col("Тёмно-зелёный", "#00AA00", Material.GREEN_WOOL),
            new Col("Бирюзовый", "#00AAAA", Material.CYAN_WOOL),
            new Col("Тёмно-красный", "#AA0000", Material.RED_WOOL),
            new Col("Фиолетовый", "#AA00AA", Material.PURPLE_WOOL),
            new Col("Золотой", "#FFAA00", Material.ORANGE_WOOL),
            new Col("Серый", "#AAAAAA", Material.LIGHT_GRAY_WOOL),
            new Col("Тёмно-серый", "#555555", Material.GRAY_WOOL),
            new Col("Синий", "#5555FF", Material.LAPIS_BLOCK),
            new Col("Салатовый", "#55FF55", Material.LIME_WOOL),
            new Col("Голубой", "#55FFFF", Material.LIGHT_BLUE_WOOL),
            new Col("Красный", "#FF5555", Material.PINK_WOOL),
            new Col("Розовый", "#FF55FF", Material.MAGENTA_WOOL),
            new Col("Жёлтый", "#FFFF55", Material.YELLOW_WOOL),
            new Col("Белый", "#FFFFFF", Material.WHITE_WOOL)
    );
    static final int[] PAL_SLOTS = {18, 19, 20, 21, 22, 23, 24, 25, 27, 28, 29, 30, 31, 32, 33, 34};

    static final int SLOT_PREVIEW = 4;
    static final int SLOT_BOLD = 10, SLOT_ITALIC = 11, SLOT_UNDER = 12, SLOT_STRIKE = 13;
    static final int SLOT_MODE = 15;
    static final int SLOT_G1 = 37, SLOT_G2 = 38, SLOT_G3 = 39, SLOT_HEX = 41;
    static final int SLOT_CANCEL = 45, SLOT_OK = 49;

    public static class Session {
        final String plain;
        final Clan editing;      // null = создание нового клана
        final NameStyle style;
        int slot = 0;            // какой цвет градиента сейчас редактируется (0..2)

        public Session(String plain, Clan editing, NameStyle style) {
            this.plain = plain;
            this.editing = editing;
            this.style = style;
        }
    }

    static class Holder implements InventoryHolder {
        final Session s;
        Inventory inv;
        Holder(Session s) { this.s = s; }
        @Override public Inventory getInventory() { return inv; }
    }

    private final ClansPlugin plugin;
    private final Map<java.util.UUID, Session> hexWaiting = new ConcurrentHashMap<>();

    public MenuManager(ClansPlugin plugin) {
        this.plugin = plugin;
    }

    // ---------- открытие ----------
    public void openCreate(Player p, String name) {
        open(p, new Session(name, null, new NameStyle()));
    }

    public void openEdit(Player p, Clan clan) {
        open(p, new Session(clan.plain, clan, clan.style.copy()));
    }

    private void open(Player p, Session s) {
        Holder h = new Holder(s);
        Inventory inv = Bukkit.createInventory(h, 54,
                Component.text(s.editing == null ? "Создание клана: " : "Оформление клана: ", NamedTextColor.DARK_GRAY)
                        .append(Component.text(s.plain, NamedTextColor.BLACK)));
        h.inv = inv;
        render(inv, s);
        p.openInventory(inv);
    }

    // ---------- отрисовка ----------
    private static Component t(String s, NamedTextColor c) { return Component.text(s, c); }

    private ItemStack item(Material m, Component name, Component... lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(name.decoration(TextDecoration.ITALIC, false));
        if (lore.length > 0) {
            meta.lore(Arrays.stream(lore).map(l -> l.decoration(TextDecoration.ITALIC, false)).toList());
        }
        it.setItemMeta(meta);
        return it;
    }

    private ItemStack glow(ItemStack it, boolean on) {
        if (on) {
            ItemMeta m = it.getItemMeta();
            m.setEnchantmentGlintOverride(true);
            it.setItemMeta(m);
        }
        return it;
    }

    private ItemStack toggle(Material m, String label, boolean on) {
        return glow(item(m,
                t(label + ": ", NamedTextColor.YELLOW).append(on ? t("ВКЛ", NamedTextColor.GREEN) : t("ВЫКЛ", NamedTextColor.RED)),
                t("Нажмите, чтобы переключить", NamedTextColor.GRAY)), on);
    }

    private ItemStack leather(String hex, Component name, Component... lore) {
        ItemStack it = item(Material.LEATHER_CHESTPLATE, name, lore);
        LeatherArmorMeta m = (LeatherArmorMeta) it.getItemMeta();
        m.setColor(Color.fromRGB(Integer.parseInt(hex.substring(1), 16)));
        m.addItemFlags(ItemFlag.HIDE_DYE, ItemFlag.HIDE_ATTRIBUTES);
        it.setItemMeta(m);
        return it;
    }

    private void render(Inventory inv, Session s) {
        NameStyle st = s.style;
        ItemStack pane = item(Material.BLACK_STAINED_GLASS_PANE, Component.text(" "));
        for (int i = 0; i < inv.getSize(); i++) inv.setItem(i, pane);

        // превью
        Component preview = MM.deserialize(st.mini(s.plain));
        inv.setItem(SLOT_PREVIEW, item(Material.NAME_TAG, Component.empty().append(preview),
                t("Так будет выглядеть ваш клан", NamedTextColor.GRAY)));

        // стили
        inv.setItem(SLOT_BOLD, toggle(Material.ANVIL, "Жирный", st.bold));
        inv.setItem(SLOT_ITALIC, toggle(Material.FEATHER, "Курсив", st.italic));
        inv.setItem(SLOT_UNDER, toggle(Material.STRING, "Подчёркнутый", st.underlined));
        inv.setItem(SLOT_STRIKE, toggle(Material.SHEARS, "Зачёркнутый", st.strikethrough));

        // режим
        inv.setItem(SLOT_MODE, glow(item(st.gradient ? Material.AMETHYST_SHARD : Material.WHITE_DYE,
                t("Режим: ", NamedTextColor.YELLOW).append(t(st.gradient ? "Градиент" : "Один цвет", NamedTextColor.AQUA)),
                t("Нажмите для переключения", NamedTextColor.GRAY),
                t("Градиент: 2–3 цвета", NamedTextColor.DARK_GRAY)), st.gradient));

        // палитра
        String selected = st.gradient ? st.grad[s.slot] : st.solid;
        for (int i = 0; i < PALETTE.size(); i++) {
            Col c = PALETTE.get(i);
            ItemStack it = item(c.mat(), Component.text(c.name(), TextColor.fromHexString(c.hex())),
                    t(c.hex(), NamedTextColor.DARK_GRAY),
                    t("Нажмите, чтобы выбрать", NamedTextColor.GRAY));
            inv.setItem(PAL_SLOTS[i], glow(it, c.hex().equalsIgnoreCase(selected)));
        }

        // выбор цветов градиента
        for (int i = 0; i < 3; i++) {
            int slot = SLOT_G1 + i;
            String col = st.grad[i];
            if (!st.gradient) {
                inv.setItem(slot, item(Material.GRAY_STAINED_GLASS_PANE, t("Цвет " + (i + 1), NamedTextColor.DARK_GRAY),
                        t("Доступно в режиме градиента", NamedTextColor.GRAY)));
            } else if (col == null) {
                inv.setItem(slot, item(Material.LIGHT_GRAY_DYE, t("Цвет 3 (необязательно)", NamedTextColor.GRAY),
                        t("ЛКМ — добавить третий цвет", NamedTextColor.DARK_GRAY)));
            } else {
                Component name = Component.text("Цвет " + (i + 1), TextColor.fromHexString(col));
                ItemStack it = i == 2
                        ? leather(col, name, t(col, NamedTextColor.DARK_GRAY), t("ЛКМ — редактировать", NamedTextColor.GRAY), t("ПКМ — убрать цвет", NamedTextColor.RED))
                        : leather(col, name, t(col, NamedTextColor.DARK_GRAY), t("ЛКМ — редактировать", NamedTextColor.GRAY));
                inv.setItem(slot, glow(it, s.slot == i));
            }
        }

        inv.setItem(SLOT_HEX, item(Material.PAPER, t("Свой HEX-цвет", NamedTextColor.GOLD),
                t("Нажмите и впишите в чат", NamedTextColor.GRAY), t("например #FF8800", NamedTextColor.DARK_GRAY)));

        inv.setItem(SLOT_CANCEL, item(Material.BARRIER, t("Отмена", NamedTextColor.RED)));
        inv.setItem(SLOT_OK, item(Material.EMERALD_BLOCK, t(s.editing == null ? "Создать клан" : "Сохранить", NamedTextColor.GREEN),
                t("Нажмите для подтверждения", NamedTextColor.GRAY)));
    }

    // ---------- клики ----------
    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Holder h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() != e.getInventory()) return;

        Session s = h.s;
        NameStyle st = s.style;
        int slot = e.getRawSlot();
        boolean right = e.getClick() == ClickType.RIGHT || e.getClick() == ClickType.SHIFT_RIGHT;

        switch (slot) {
            case SLOT_BOLD -> st.bold = !st.bold;
            case SLOT_ITALIC -> st.italic = !st.italic;
            case SLOT_UNDER -> st.underlined = !st.underlined;
            case SLOT_STRIKE -> st.strikethrough = !st.strikethrough;
            case SLOT_MODE -> st.gradient = !st.gradient;
            case SLOT_G1, SLOT_G2 -> {
                if (st.gradient) s.slot = slot - SLOT_G1;
            }
            case SLOT_G3 -> {
                if (st.gradient) {
                    if (right && st.grad[2] != null) {
                        st.grad[2] = null;
                        if (s.slot == 2) s.slot = 1;
                    } else {
                        if (st.grad[2] == null) st.grad[2] = "#55FF55";
                        s.slot = 2;
                    }
                }
            }
            case SLOT_HEX -> {
                hexWaiting.put(p.getUniqueId(), s);
                Runnable closeTask = () -> p.closeInventory();
                Bukkit.getScheduler().runTask(plugin, closeTask);
                p.sendMessage(MM.deserialize("<gold>Кланы</gold> <dark_gray>»</dark_gray> <gray>Введите цвет в чат в формате <white>#RRGGBB</white> или <red>отмена</red>.</gray>"));
                return;
            }
            case SLOT_CANCEL -> {
                p.closeInventory();
                return;
            }
            case SLOT_OK -> {
                confirm(p, s);
                return;
            }
            default -> {
                for (int i = 0; i < PAL_SLOTS.length; i++) {
                    if (PAL_SLOTS[i] == slot) {
                        String hex = PALETTE.get(i).hex();
                        if (st.gradient) st.grad[s.slot] = hex;
                        else st.solid = hex;
                        break;
                    }
                }
            }
        }
        render(h.inv, s);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Holder) e.setCancelled(true);
    }

    private void confirm(Player p, Session s) {
        ClanManager cm = plugin.clans();
        if (s.editing == null) {
            String err = cm.validateName(s.plain);
            if (err == null && cm.getByPlayer(p.getUniqueId()) != null) err = "Вы уже состоите в клане.";
            if (err != null) {
                p.closeInventory();
                p.sendMessage(Component.text(err, NamedTextColor.RED));
                return;
            }
            Clan c = cm.create(s.plain, s.style.copy(), p.getUniqueId());
            p.closeInventory();
            Bukkit.broadcast(MM.deserialize("<gold>Кланы</gold> <dark_gray>»</dark_gray> <gray>Игрок <white><ph_p></white> создал клан </gray><ph_c><gray>!</gray>",
                    net.kyori.adventure.text.minimessage.tag.resolver.Placeholder.unparsed("ph_p", p.getName()),
                    net.kyori.adventure.text.minimessage.tag.resolver.Placeholder.component("ph_c", c.tag())));
        } else {
            if (plugin.clans().get(s.editing.id) != s.editing) {
                p.closeInventory();
                return;
            }
            s.editing.style = s.style.copy();
            cm.save();
            p.closeInventory();
            p.sendMessage(MM.deserialize("<gold>Кланы</gold> <dark_gray>»</dark_gray> <green>Оформление сохранено:</green> <ph_c>",
                    net.kyori.adventure.text.minimessage.tag.resolver.Placeholder.component("ph_c", s.editing.tag())));
        }
    }

    // ---------- ввод HEX через чат ----------
    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent e) {
        Player p = e.getPlayer();
        Session s = hexWaiting.get(p.getUniqueId());
        if (s == null) return;
        e.setCancelled(true);
        String text = PlainTextComponentSerializer.plainText().serialize(e.message()).trim();
        Bukkit.getScheduler().runTask(plugin, () -> {
            hexWaiting.remove(p.getUniqueId());
            if (text.matches("#?[0-9a-fA-F]{6}")) {
                String hex = "#" + text.replace("#", "").toUpperCase();
                if (s.style.gradient) s.style.grad[s.slot] = hex;
                else s.style.solid = hex;
            } else if (!text.equalsIgnoreCase("отмена") && !text.equalsIgnoreCase("cancel")) {
                p.sendMessage(Component.text("Неверный формат цвета. Меню открыто снова.", NamedTextColor.RED));
            }
            if (p.isOnline()) open(p, s);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        hexWaiting.remove(e.getPlayer().getUniqueId());
    }
}
