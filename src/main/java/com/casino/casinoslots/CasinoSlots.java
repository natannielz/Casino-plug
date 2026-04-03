package com.casino.casinoslots;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;

public class CasinoSlots extends JavaPlugin {

    private Economy economy;
    private double defaultBet;
    private List<Integer> betMultipliers;
    private Material backgroundMaterial;
    private Material reelPlaceholderMaterial;
    private Material[] symbolPool;
    private List<SlotOutcome> outcomes;
    private CasinoLogger casinoLogger;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadConfiguration();

        casinoLogger = new CasinoLogger(this);

        if (!setupEconomy()) {
            getLogger().severe("VaultUnlocked not found! Disabling CasinoSlots.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        SlotMachineGUI slotMachineGUI = new SlotMachineGUI(this);
        getCommand("slots").setExecutor(slotMachineGUI);
        getServer().getPluginManager().registerEvents(slotMachineGUI, this);

        getLogger().info("CasinoSlots enabled successfully!");
    }

    @Override
    public void onDisable() {
        if (casinoLogger != null) {
            casinoLogger.close();
        }
        getLogger().info("CasinoSlots disabled.");
    }

    /**
     * Public reload — called by /slots reload.
     */
    public void reloadConfiguration() {
        loadConfiguration();
        getLogger().info("Configuration reloaded.");
    }

    private void loadConfiguration() {
        reloadConfig();

        defaultBet = getConfig().getDouble("default-bet", 100.0);

        betMultipliers = getConfig().getIntegerList("allowed-bet-multipliers");
        if (betMultipliers.isEmpty()) {
            betMultipliers = List.of(1, 5, 10);
        }

        String bgName = getConfig().getString("gui.background", "GRAY_STAINED_GLASS_PANE");
        backgroundMaterial = Material.matchMaterial(bgName);
        if (backgroundMaterial == null) backgroundMaterial = Material.GRAY_STAINED_GLASS_PANE;

        String rpName = getConfig().getString("gui.reel-placeholder", "BLACK_STAINED_GLASS_PANE");
        reelPlaceholderMaterial = Material.matchMaterial(rpName);
        if (reelPlaceholderMaterial == null) reelPlaceholderMaterial = Material.BLACK_STAINED_GLASS_PANE;

        // Symbol pool
        List<String> symbolNames = getConfig().getStringList("symbols");
        List<Material> symbols = new ArrayList<>();
        for (String name : symbolNames) {
            Material mat = Material.matchMaterial(name);
            if (mat != null) symbols.add(mat);
        }
        if (symbols.isEmpty()) {
            symbols = List.of(Material.IRON_INGOT, Material.GOLD_INGOT, Material.EMERALD,
                    Material.NETHER_STAR, Material.DIAMOND, Material.REDSTONE,
                    Material.LAPIS_LAZULI, Material.COAL);
        }
        symbolPool = symbols.toArray(new Material[0]);

        // Outcomes
        outcomes = new ArrayList<>();
        ConfigurationSection outcomesSection = getConfig().getConfigurationSection("outcomes");
        if (outcomesSection != null) {
            for (String key : outcomesSection.getKeys(false)) {
                ConfigurationSection s = outcomesSection.getConfigurationSection(key);
                if (s == null) continue;

                int rangeStart = s.getInt("range-start");
                int rangeEnd = s.getInt("range-end");
                double multiplier = s.getDouble("multiplier");
                String displayName = s.getString("display-name", key);

                Material item = null;
                String itemName = s.getString("item");
                if (itemName != null) {
                    item = Material.matchMaterial(itemName);
                }

                outcomes.add(new SlotOutcome(key, rangeStart, rangeEnd, item, multiplier, displayName));
            }
        }

        if (outcomes.isEmpty()) {
            outcomes.add(new SlotOutcome("lose", 1, 550, null, 0.0, "No Win"));
            outcomes.add(new SlotOutcome("small-win", 551, 800, Material.IRON_INGOT, 2.0, "Small Win"));
            outcomes.add(new SlotOutcome("medium-win", 801, 920, Material.GOLD_INGOT, 3.0, "Medium Win"));
            outcomes.add(new SlotOutcome("big-win", 921, 990, Material.EMERALD, 10.0, "Big Win"));
            outcomes.add(new SlotOutcome("jackpot", 991, 1000, Material.NETHER_STAR, 50.0, "Jackpot"));
        }
    }

    private boolean setupEconomy() {
        if (getServer().getPluginManager().getPlugin("Vault") == null) {
            return false;
        }
        RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp == null) {
            return false;
        }
        economy = rsp.getProvider();
        return economy != null;
    }

    public Economy getEconomy() {
        return economy;
    }

    public double getDefaultBet() {
        return defaultBet;
    }

    public List<Integer> getBetMultipliers() {
        return betMultipliers;
    }

    public Material getBackgroundMaterial() {
        return backgroundMaterial;
    }

    public Material getReelPlaceholderMaterial() {
        return reelPlaceholderMaterial;
    }

    public Material[] getSymbolPool() {
        return symbolPool;
    }

    public List<SlotOutcome> getOutcomes() {
        return outcomes;
    }

    public CasinoLogger getCasinoLogger() {
        return casinoLogger;
    }

    public SlotOutcome resolveOutcome(int roll) {
        for (SlotOutcome outcome : outcomes) {
            if (roll >= outcome.getRangeStart() && roll <= outcome.getRangeEnd()) {
                return outcome;
            }
        }
        return outcomes.get(0);
    }
}
