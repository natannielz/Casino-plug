package com.casino.casinoslots;

import org.bukkit.entity.Player;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.logging.FileHandler;
import java.util.logging.Formatter;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

public class CasinoLogger {

    private static final DateTimeFormatter TIMESTAMP_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final Logger logger;
    private FileHandler fileHandler;

    public CasinoLogger(CasinoSlots plugin) {
        logger = Logger.getLogger("CasinoSlots-Transactions");
        logger.setUseParentHandlers(false);
        for (Handler handler : logger.getHandlers()) {
            handler.close();
            logger.removeHandler(handler);
        }

        try {
            Path logDirectory = plugin.getDataFolder().toPath();
            Files.createDirectories(logDirectory);

            Path logFile = logDirectory.resolve("casino_transactions.log");
            fileHandler = new FileHandler(logFile.toString(), true);
            fileHandler.setFormatter(new Formatter() {
                @Override
                public String format(LogRecord record) {
                    return record.getMessage() + System.lineSeparator();
                }
            });
            logger.addHandler(fileHandler);
        } catch (IOException exception) {
            plugin.getLogger().severe("Failed to initialize casino transaction log: " + exception.getMessage());
        }
    }

    public void logSpin(Player player, double bet, SlotOutcome outcome, double newBalance) {
        String entry = String.format(
                "[%s] [%s] | Bet: $%.2f | Outcome: %s | Multiplier: %.1f | New Balance: $%.2f",
                LocalDateTime.now().format(TIMESTAMP_FORMAT),
                player.getName(),
                bet,
                outcome.getMultiplier() > 0 ? "Win" : "Loss",
                outcome.getMultiplier(),
                newBalance
        );
        logger.info(entry);
    }

    public void close() {
        if (fileHandler != null) {
            fileHandler.close();
        }
    }
}
