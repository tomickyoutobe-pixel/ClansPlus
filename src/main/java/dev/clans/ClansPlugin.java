package dev.clans;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public class ClansPlugin extends JavaPlugin {

    private ClanManager clans;
    private WarManager wars;
    private MenuManager menus;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        clans = new ClanManager(this);
        clans.load();
        wars = new WarManager(this);
        menus = new MenuManager(this);

        getServer().getPluginManager().registerEvents(menus, this);
        getServer().getPluginManager().registerEvents(wars, this);
        getServer().getPluginManager().registerEvents(new ChatListener(this), this);

        ClanCommand executor = new ClanCommand(this);
        for (String name : new String[]{"clan", "cc"}) {
            PluginCommand cmd = getCommand(name);
            if (cmd != null) {
                cmd.setExecutor(executor);
                cmd.setTabCompleter(executor);
            }
        }
        getLogger().info("ClansPlus загружен. Кланов: " + clans.all().size());
    }

    @Override
    public void onDisable() {
        if (clans != null) clans.save();
    }

    public ClanManager clans() { return clans; }
    public WarManager wars() { return wars; }
    public MenuManager menus() { return menus; }
}
