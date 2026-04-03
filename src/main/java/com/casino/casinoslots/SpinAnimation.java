package com.casino.casinoslots;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.Material;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.concurrent.ThreadLocalRandom;

public class SpinAnimation extends BukkitRunnable {

    private static final int[] STOP_AT = {12, 16, 20};
    private static final int TOTAL_SPIN_STEPS = STOP_AT[STOP_AT.length - 1];

    private final CasinoSlots plugin;
    private final Player player;
    private final Inventory inventory;
    private final int[][] reelColumns;
    private final Material[] finalItems;
    private final SlotOutcome outcome;
    private final SlotMachineGUI gui;
    private final double bet;
    private final Material[][] columnState = new Material[3][3];
    private final boolean[] stopped = new boolean[3];

    private int elapsedTicks = 0;
    private int completedSteps = 0;
    private int nextSpinTick = 0;
    private int spinInterval = 1;

    public SpinAnimation(CasinoSlots plugin, Player player, Inventory inventory,
                         int[][] reelColumns, Material[] finalItems, SlotOutcome outcome,
                         SlotMachineGUI gui, double bet) {
        this.plugin = plugin;
        this.player = player;
        this.inventory = inventory;
        this.reelColumns = reelColumns;
        this.finalItems = finalItems;
        this.outcome = outcome;
        this.gui = gui;
        this.bet = bet;

        Material[] pool = plugin.getSymbolPool();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int column = 0; column < 3; column++) {
            for (int row = 0; row < 3; row++) {
                columnState[column][row] = pool[random.nextInt(pool.length)];
            }
        }
    }

    @Override
    public void run() {
        elapsedTicks++;
        if (elapsedTicks < nextSpinTick) {
            return;
        }

        completedSteps++;
        boolean playerViewing = player.isOnline() && player.getOpenInventory().getTopInventory().equals(inventory);
        Material[] pool = plugin.getSymbolPool();
        ThreadLocalRandom random = ThreadLocalRandom.current();

        for (int column = 0; column < 3; column++) {
            if (completedSteps >= STOP_AT[column] && !stopped[column]) {
                stopped[column] = true;
                columnState[column][0] = pool[random.nextInt(pool.length)];
                columnState[column][1] = finalItems[column];
                columnState[column][2] = pool[random.nextInt(pool.length)];

                if (playerViewing) {
                    renderColumn(column);
                    player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, 2.0f);
                }
                continue;
            }

            if (stopped[column]) {
                continue;
            }

            columnState[column][2] = columnState[column][1];
            columnState[column][1] = columnState[column][0];
            columnState[column][0] = pool[random.nextInt(pool.length)];

            if (playerViewing) {
                renderColumn(column);
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.3f, getTensionPitch());
            }
        }

        if (completedSteps >= TOTAL_SPIN_STEPS) {
            cancel();
            handleResult();
            gui.onSpinComplete(player, inventory);
            return;
        }

        spinInterval = getSpinIntervalForStep(completedSteps);
        nextSpinTick = elapsedTicks + spinInterval;
    }

    private int getSpinIntervalForStep(int step) {
        if (step < 6) {
            return 1;
        }
        if (step < 11) {
            return 2;
        }
        if (step < 15) {
            return 3;
        }
        if (step < 18) {
            return 4;
        }
        return 5;
    }

    private float getTensionPitch() {
        int minInterval = 1;
        int maxInterval = 5;
        float progress = (float) (spinInterval - minInterval) / (maxInterval - minInterval);
        progress = Math.max(0.0f, Math.min(1.0f, progress));
        return 1.0f + progress;
    }

    private void renderColumn(int column) {
        for (int row = 0; row < 3; row++) {
            int slot = reelColumns[column][row];
            inventory.setItem(slot, createReelItem(columnState[column][row]));
        }
    }

    private void handleResult() {
        double payout = bet * outcome.getMultiplier();
        if (payout > 0) {
            plugin.getEconomy().depositPlayer(player, payout);
        }

        double newBalance = plugin.getEconomy().getBalance(player);
        plugin.getCasinoLogger().logSpin(player, bet, outcome, newBalance);

        if (!player.isOnline()) {
            if (payout > 0) {
                plugin.getLogger().info(player.getName() + " won $" + String.format("%.2f", payout)
                        + " (" + outcome.getDisplayName() + ") while offline - deposited.");
            }
            return;
        }

        if (payout > 0) {
            Component message;
            if (outcome.isJackpot()) {
                message = Component.text("JACKPOT! ", NamedTextColor.LIGHT_PURPLE)
                        .decorate(TextDecoration.BOLD, TextDecoration.OBFUSCATED)
                        .append(Component.text("You won $" + String.format("%.2f", payout) + "!")
                                .color(NamedTextColor.GOLD)
                                .decoration(TextDecoration.OBFUSCATED, false)
                                .decorate(TextDecoration.BOLD));

                Component broadcast = Component.text(player.getName(), NamedTextColor.GOLD)
                        .decorate(TextDecoration.BOLD)
                        .append(Component.text(" hit the ", NamedTextColor.YELLOW)
                                .decoration(TextDecoration.BOLD, false))
                        .append(Component.text("JACKPOT", NamedTextColor.LIGHT_PURPLE)
                                .decorate(TextDecoration.BOLD))
                        .append(Component.text(" and won ", NamedTextColor.YELLOW)
                                .decoration(TextDecoration.BOLD, false))
                        .append(Component.text("$" + String.format("%.2f", payout), NamedTextColor.GOLD)
                                .decorate(TextDecoration.BOLD))
                        .append(Component.text("!", NamedTextColor.YELLOW)
                                .decoration(TextDecoration.BOLD, false));
                plugin.getServer().broadcast(broadcast);
                spawnCelebrationFireworks(player, 3);
            } else if (outcome.isBigWin()) {
                message = Component.text("BIG WIN! ", NamedTextColor.GREEN)
                        .decorate(TextDecoration.BOLD)
                        .append(Component.text("You won $" + String.format("%.2f", payout) + "!",
                                NamedTextColor.GREEN)
                                .decoration(TextDecoration.BOLD, false));
                spawnCelebrationFireworks(player, 1);
            } else if (outcome.getMultiplier() >= 3.0) {
                message = Component.text("Nice! ", NamedTextColor.GOLD)
                        .decorate(TextDecoration.BOLD)
                        .append(Component.text("You won $" + String.format("%.2f", payout) + "!",
                                NamedTextColor.GOLD)
                                .decoration(TextDecoration.BOLD, false));
            } else {
                message = Component.text("You won $" + String.format("%.2f", payout) + "!",
                        NamedTextColor.YELLOW);
            }

            player.sendMessage(message);
            player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f);
            return;
        }

        player.sendMessage(Component.text("Better luck next time!", NamedTextColor.RED));
        player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
    }

    private void spawnCelebrationFireworks(Player player, int count) {
        for (int i = 0; i < count; i++) {
            new BukkitRunnable() {
                @Override
                public void run() {
                    if (!player.isOnline()) {
                        return;
                    }

                    Location spawnLocation = player.getLocation().add(
                            ThreadLocalRandom.current().nextDouble(-2, 2),
                            0,
                            ThreadLocalRandom.current().nextDouble(-2, 2)
                    );
                    Firework firework = (Firework) player.getWorld()
                            .spawnEntity(spawnLocation, EntityType.FIREWORK_ROCKET);
                    FireworkMeta meta = firework.getFireworkMeta();
                    meta.addEffect(FireworkEffect.builder()
                            .with(FireworkEffect.Type.BALL_LARGE)
                            .withColor(Color.YELLOW, Color.PURPLE, Color.AQUA)
                            .withFade(Color.WHITE)
                            .flicker(true)
                            .trail(true)
                            .build());
                    meta.setPower(0);
                    firework.setFireworkMeta(meta);
                    firework.detonate();
                }
            }.runTaskLater(plugin, i * 10L);
        }
    }

    static ItemStack createReelItem(Material material) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            NamedTextColor color = switch (material) {
                case NETHER_STAR -> NamedTextColor.LIGHT_PURPLE;
                case EMERALD -> NamedTextColor.GREEN;
                case GOLD_INGOT -> NamedTextColor.GOLD;
                case DIAMOND -> NamedTextColor.AQUA;
                case IRON_INGOT -> NamedTextColor.WHITE;
                case REDSTONE -> NamedTextColor.RED;
                case LAPIS_LAZULI -> NamedTextColor.BLUE;
                case COAL -> NamedTextColor.DARK_GRAY;
                default -> NamedTextColor.WHITE;
            };
            String name = switch (material) {
                case NETHER_STAR -> "Nether Star";
                case EMERALD -> "Emerald";
                case GOLD_INGOT -> "Gold Ingot";
                case DIAMOND -> "Diamond";
                case IRON_INGOT -> "Iron Ingot";
                case REDSTONE -> "Redstone";
                case LAPIS_LAZULI -> "Lapis Lazuli";
                case COAL -> "Coal";
                default -> material.name().replace('_', ' ');
            };
            meta.displayName(Component.text(name, color).decorate(TextDecoration.BOLD));
            item.setItemMeta(meta);
        }
        return item;
    }
}
