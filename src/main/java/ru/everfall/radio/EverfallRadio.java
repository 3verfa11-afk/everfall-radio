package ru.everfall.radio;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class EverfallRadio implements ModInitializer {
    public static final String MOD_ID = "everfallradio";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        RadioConfig.get();
        CommandRegistrationCallback.EVENT.register(
                (dispatcher, registryAccess, environment) -> RadioCommands.register(dispatcher));
        RadioEvents.register();
        RadioTicker.register();
        LOGGER.info("EVERFALL Radio 0.7.0 initialized (Fabric server, MineShield-style radio block).");
    }
}
