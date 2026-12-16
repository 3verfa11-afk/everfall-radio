package ru.everfall.radio;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/** Server config: config/everfallradio.json (created with defaults on first start). */
public final class RadioConfig {
    /** Signal range in blocks, indexed by lightning rod count (1..N rods => rangeByRods[0..N-1]). */
    public int[] rangeByRods = {24, 48, 96, 160, 256};
    /** How often radios are re-scanned (antenna, redstone channel, comparator), in game ticks. */
    public int scanIntervalTicks = 5;
    /** A broadcasting radio picks up voices of players within this many blocks. */
    public int micPickupRadius = 6;
    /** A listening radio plays the received voice for players within this many blocks. */
    public int speakerRadius = 16;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static volatile RadioConfig instance;

    public static RadioConfig get() {
        RadioConfig c = instance;
        if (c == null) {
            synchronized (RadioConfig.class) {
                c = instance;
                if (c == null) {
                    c = load();
                    instance = c;
                }
            }
        }
        return c;
    }

    public int maxRods() {
        return rangeByRods.length;
    }

    public int rangeForRods(int rods) {
        if (rods < 1) return 0;
        return rangeByRods[Math.min(rods, rangeByRods.length) - 1];
    }

    private static RadioConfig load() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve("everfallradio.json");
        RadioConfig cfg = new RadioConfig();
        if (Files.exists(path)) {
            try (Reader reader = Files.newBufferedReader(path)) {
                RadioConfig read = GSON.fromJson(reader, RadioConfig.class);
                if (read != null) cfg = read;
            } catch (IOException | JsonParseException e) {
                EverfallRadio.LOGGER.warn("Could not read {}, using defaults: {}", path, e.toString());
            }
        }
        cfg.sanitize();
        try {
            Files.writeString(path, GSON.toJson(cfg));
        } catch (IOException e) {
            EverfallRadio.LOGGER.warn("Could not write {}: {}", path, e.toString());
        }
        return cfg;
    }

    private void sanitize() {
        if (rangeByRods == null || rangeByRods.length < 1 || rangeByRods.length > 16) {
            rangeByRods = new RadioConfig().rangeByRods;
        }
        for (int i = 0; i < rangeByRods.length; i++) {
            rangeByRods[i] = Math.max(8, Math.min(rangeByRods[i], 4096));
        }
        Arrays.sort(rangeByRods);
        scanIntervalTicks = Math.max(1, Math.min(scanIntervalTicks, 100));
        micPickupRadius = Math.max(1, Math.min(micPickupRadius, 32));
        speakerRadius = Math.max(4, Math.min(speakerRadius, 64));
    }
}
