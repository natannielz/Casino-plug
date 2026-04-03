package com.casino.casinoslots;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryView;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class SlotMachineGUI implements CommandExecutor, Listener {

    private static final String INVENTORY_TITLE = "Casino Slots";
    private static final int[][] REEL_COLUMNS = {
            {2, 11, 20},
            {4, 13, 22},
            {6, 15, 24}
    };
    private static final int SPIN_BUTTON_SLOT = 35;
    private static final long COOLDOWN_MS = 2000L;

    private final CasinoSlots plugin;
    private final Map<UUID, SpinAnimation> activeSpins = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> playerBetIndex = new HashMap<>();
    private final Map<UUID, Long> spinCooldown = new ConcurrentHashMap<>();
    private final Set<Inventory> protectedInventories =
            Collections.newSetFromMap(Collections.synchronizedMap(new WeakHashMap<>()));

    public SlotMachineGUI(CasinoSlots plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("casinoslots.admin")) {
                sender.sendMessage(Component.text("No permission.", NamedTextColor.RED));
                return true;
            }

            plugin.reloadConfiguration();
            sender.sendMessage(Component.text("CasinoSlots config reloaded!", NamedTextColor.GREEN));
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Only players can use the slot machine!", NamedTextColor.RED));
            return true;
        }

        openSlotMachine(player);
        return true;
    }

    private void openSlotMachine(Player player) {
        playerBetIndex.put(player.getUniqueId(), 0);

        Inventory inventory = Bukkit.createInventory(
                null,
                36,
                Component.text(INVENTORY_TITLE, NamedTextColor.GOLD).decorate(TextDecoration.BOLD)
        );
        protectedInventories.add(inventory);

        ItemStack filler = createNamedItem(plugin.getBackgroundMaterial(), Component.empty());
        for (int slot = 0; slot < 36; slot++) {
            inventory.setItem(slot, filler);
        }

        ItemStack placeholder = createNamedItem(
                plugin.getReelPlaceholderMaterial(),
                Component.text("?", NamedTextColor.YELLOW).decorate(TextDecoration.BOLD)
        );
        for (int[] column : REEL_COLUMNS) {
            for (int slot : column) {
                inventory.setItem(slot, placeholder);
            }
        }

        updateBetButtons(inventory, player);
        updateSpinButton(inventory, player);
        player.openInventory(inventory);
    }

    private void updateBetButtons(Inventory inventory, Player player) {
        List<Integer> multipliers = plugin.getBetMultipliers();
        int selectedIndex = playerBetIndex.getOrDefault(player.getUniqueId(), 0);

        for (int i = 0; i < multipliers.size() && i < 7; i++) {
            int multiplier = multipliers.get(i);
            boolean selected = i == selectedIndex;

            Material material = selected ? Material.LIME_DYE : Material.GRAY_DYE;
            NamedTextColor color = selected ? NamedTextColor.GREEN : NamedTextColor.GRAY;
            String prefix = selected ? ">> " : "";
            String suffix = selected ? " <<" : "";
            double betValue = plugin.getDefaultBet() * multiplier;

            ItemStack button = new ItemStack(material);
            ItemMeta meta = button.getItemMeta();
            if (meta != null) {
                meta.displayName(Component.text(prefix + multiplier + "x Bet" + suffix, color)
                        .decorate(TextDecoration.BOLD));
                meta.lore(List.of(
                        Component.text("Bet: $" + String.format("%.2f", betValue), NamedTextColor.YELLOW)
                ));
                button.setItemMeta(meta);
            }
            inventory.setItem(27 + i, button);
        }
    }

    private void updateSpinButton(Inventory inventory, Player player) {
        double currentBet = getCurrentBet(player);
        ItemStack spinButton = new ItemStack(Material.TRIPWIRE_HOOK);
        ItemMeta meta = spinButton.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text("SPIN!", NamedTextColor.GREEN).decorate(TextDecoration.BOLD));
            meta.lore(List.of(
                    Component.text("Cost: $" + String.format("%.2f", currentBet), NamedTextColor.YELLOW),
                    Component.empty(),
                    Component.text("Click to spin the reels!", NamedTextColor.GRAY)
            ));
            spinButton.setItemMeta(meta);
        }
        inventory.setItem(SPIN_BUTTON_SLOT, spinButton);
    }

    private double getCurrentBet(Player player) {
        int index = playerBetIndex.getOrDefault(player.getUniqueId(), 0);
        List<Integer> multipliers = plugin.getBetMultipliers();
        int multiplier = (index >= 0 && index < multipliers.size()) ? multipliers.get(index) : 1;
        return plugin.getDefaultBet() * multiplier;
    }

    private boolean isCasinoInventory(InventoryView view) {
        return PlainTextComponentSerializer.plainText().serialize(view.title()).equals(INVENTORY_TITLE);
    }

    private boolean isProtectedInventory(Inventory inventory) {
        return inventory != null && protectedInventories.contains(inventory);
    }

    private void cleanupInventory(Inventory inventory) {
        if (inventory != null && inventory.getViewers().isEmpty()) {
            protectedInventories.remove(inventory);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryClick(InventoryClickEvent event) {
        Inventory topInventory = event.getView().getTopInventory();
        if (!isCasinoInventory(event.getView()) && !isProtectedInventory(topInventory)) {
            return;
        }

        event.setCancelled(true);
        event.setResult(InventoryClickEvent.Result.DENY);

        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }

        if (event.getClickedInventory() != topInventory) {
            return;
        }

        int slot = event.getRawSlot();
        List<Integer> multipliers = plugin.getBetMultipliers();
        if (slot >= 27 && slot < 27 + multipliers.size()) {
            if (activeSpins.containsKey(player.getUniqueId())) {
                player.sendMessage(Component.text("Can't change bet while spinning!", NamedTextColor.RED));
                return;
            }

            playerBetIndex.put(player.getUniqueId(), slot - 27);
            updateBetButtons(topInventory, player);
            updateSpinButton(topInventory, player);
            return;
        }

        if (slot != SPIN_BUTTON_SLOT) {
            return;
        }

        if (activeSpins.containsKey(player.getUniqueId())) {
            player.sendMessage(Component.text("The reels are still spinning!", NamedTextColor.RED));
            return;
        }

        long now = System.currentTimeMillis();
        Long cooldownUntil = spinCooldown.get(player.getUniqueId());
        if (cooldownUntil != null && now < cooldownUntil) {
            long remainingMillis = cooldownUntil - now;
            long remainingSeconds = (remainingMillis + 999L) / 1000L;
            player.sendMessage(Component.text(
                    "Please wait " + remainingSeconds + "s before spinning again!",
                    NamedTextColor.RED
            ));
            return;
        }

        double bet = getCurrentBet(player);
        if (plugin.getEconomy().getBalance(player) < bet) {
            player.sendMessage(Component.text(
                    "You don't have enough money! Need $" + String.format("%.2f", bet),
                    NamedTextColor.RED
            ));
            return;
        }

        plugin.getEconomy().withdrawPlayer(player, bet);
        player.sendMessage(Component.text(
                "Bet placed: $" + String.format("%.2f", bet) + " - Spinning!",
                NamedTextColor.GREEN
        ));

        int roll = ThreadLocalRandom.current().nextInt(1, 1001);
        SlotOutcome outcome = plugin.resolveOutcome(roll);
        Material[] finalItems = outcome.isLose()
                ? SlotOutcome.getRandomMismatchedItems(plugin.getSymbolPool())
                : new Material[]{outcome.getReelItem(), outcome.getReelItem(), outcome.getReelItem()};

        SpinAnimation animation = new SpinAnimation(
                plugin,
                player,
                topInventory,
                REEL_COLUMNS,
                finalItems,
                outcome,
                this,
                bet
        );
        activeSpins.put(player.getUniqueId(), animation);
        animation.runTaskTimer(plugin, 0L, 1L);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryDrag(InventoryDragEvent event) {
        Inventory topInventory = event.getView().getTopInventory();
        if (!isCasinoInventory(event.getView()) && !isProtectedInventory(topInventory)) {
            return;
        }

        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryMoveItem(InventoryMoveItemEvent event) {
        if (isProtectedInventory(event.getSource()) || isProtectedInventory(event.getDestination())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player) || !isProtectedInventory(event.getInventory())) {
            return;
        }

        if (!activeSpins.containsKey(player.getUniqueId())) {
            playerBetIndex.remove(player.getUniqueId());
        }

        Bukkit.getScheduler().runTask(plugin, () -> cleanupInventory(event.getInventory()));
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        if (!activeSpins.containsKey(event.getPlayer().getUniqueId())) {
            playerBetIndex.remove(event.getPlayer().getUniqueId());
        }
    }

    public void onSpinComplete(Player player, Inventory inventory) {
        activeSpins.remove(player.getUniqueId());
        spinCooldown.put(player.getUniqueId(), System.currentTimeMillis() + COOLDOWN_MS);
        playerBetIndex.remove(player.getUniqueId());
        cleanupInventory(inventory);
    }

    static ItemStack createNamedItem(Material material, Component name) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(name);
            item.setItemMeta(meta);
        }
        return item;
    }
}
