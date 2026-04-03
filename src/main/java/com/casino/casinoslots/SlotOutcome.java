package com.casino.casinoslots;

import org.bukkit.Material;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Represents a single slot machine outcome loaded from config.
 * No longer an enum — outcomes are defined dynamically in config.yml.
 */
public class SlotOutcome {

    private final String key;
    private final int rangeStart;
    private final int rangeEnd;
    private final Material reelItem;  // null for LOSE
    private final double multiplier;
    private final String displayName;

    public SlotOutcome(String key, int rangeStart, int rangeEnd, Material reelItem,
                       double multiplier, String displayName) {
        this.key = key;
        this.rangeStart = rangeStart;
        this.rangeEnd = rangeEnd;
        this.reelItem = reelItem;
        this.multiplier = multiplier;
        this.displayName = displayName;
    }

    public String getKey() {
        return key;
    }

    public int getRangeStart() {
        return rangeStart;
    }

    public int getRangeEnd() {
        return rangeEnd;
    }

    public Material getReelItem() {
        return reelItem;
    }

    public double getMultiplier() {
        return multiplier;
    }

    public String getDisplayName() {
        return displayName;
    }

    public boolean isLose() {
        return multiplier <= 0.0;
    }

    public boolean isJackpot() {
        return key.equalsIgnoreCase("jackpot");
    }

    public boolean isBigWin() {
        return key.equalsIgnoreCase("big-win");
    }

    /**
     * Pick 3 random materials from the pool that are NOT all the same.
     */
    public static Material[] getRandomMismatchedItems(Material[] pool) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Material[] result = new Material[3];
        result[0] = pool[random.nextInt(pool.length)];
        result[1] = pool[random.nextInt(pool.length)];
        result[2] = pool[random.nextInt(pool.length)];

        while (result[0] == result[1] && result[1] == result[2]) {
            result[2] = pool[random.nextInt(pool.length)];
        }
        return result;
    }
}
