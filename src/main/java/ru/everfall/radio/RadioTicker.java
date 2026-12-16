package ru.everfall.radio;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.Blocks;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Server-thread housekeeping: placement, lightning, antenna/redstone scan, comparator updates. */
public final class RadioTicker {
    private static int tickCounter;

    private RadioTicker() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(RadioTicker::onEndTick);
    }

    private static void onEndTick(MinecraftServer server) {
        processPlacements(server);
        processStrikes(server);

        RadioConfig cfg = RadioConfig.get();
        if (++tickCounter % cfg.scanIntervalTicks != 0) return;

        publishPlayers(server);
        for (ServerWorld world : server.getWorlds()) {
            scanWorld(world);
        }
        if (tickCounter % 600 < cfg.scanIntervalTicks) {
            RadioVoicePlugin.prune(RadioNetwork.players().keySet());
        }
    }

    private static void publishPlayers(MinecraftServer server) {
        Map<UUID, RadioNetwork.PlayerPos> snapshot = new HashMap<>();
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            snapshot.put(p.getUuid(), new RadioNetwork.PlayerPos(
                    p.getServerWorld().getRegistryKey(), p.getX(), p.getEyeY(), p.getZ()));
        }
        RadioNetwork.setPlayers(Map.copyOf(snapshot));
    }

    private static void processPlacements(MinecraftServer server) {
        RadioEvents.Placement placement;
        while ((placement = RadioEvents.PLACEMENTS.poll()) != null) {
            ServerWorld world = server.getWorld(placement.dimension());
            if (world == null) continue;
            BlockPos pos = placement.pos();
            if (!world.getBlockState(pos).isOf(Blocks.JUKEBOX)) continue; // placement failed
            RadioWorldState state = RadioWorldState.get(world);
            if (state.isRadio(pos)) continue;
            state.register(pos, RadioMode.LISTEN);
            RadioNetwork.ensure(world, pos).mode = RadioMode.LISTEN;
        }
    }

    private static void processStrikes(MinecraftServer server) {
        RadioEvents.Strike strike;
        while ((strike = RadioEvents.STRIKES.poll()) != null) {
            ServerWorld world = server.getWorld(strike.dimension());
            if (world == null) continue;
            int maxRods = RadioConfig.get().maxRods();
            for (long packed : RadioWorldState.get(world).snapshot().keySet()) {
                BlockPos pos = BlockPos.fromLong(packed);
                if (pos.getX() != strike.x() || pos.getZ() != strike.z()) continue;
                if (strike.y() <= pos.getY() || strike.y() > pos.getY() + maxRods + 2) continue;
                if (!world.isChunkLoaded(pos)) continue;
                if (RadioAntenna.scan(world, pos).rods() < 1) continue;
                burn(world, pos);
            }
        }
    }

    /** Lightning hit the antenna: the radio is destroyed and leaves a burnt radio (smelts to a netherite ingot). */
    public static void burn(ServerWorld world, BlockPos pos) {
        RadioWorldState.get(world).remove(pos);
        RadioNetwork.remove(world.getRegistryKey(), pos);
        world.breakBlock(pos, false);
        net.minecraft.block.Block.dropStack(world, pos, RadioItems.burnt());
        world.spawnParticles(ParticleTypes.LARGE_SMOKE,
                pos.getX() + 0.5, pos.getY() + 0.7, pos.getZ() + 0.5, 25, 0.3, 0.3, 0.3, 0.02);
        world.playSound(null, pos, SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.BLOCKS, 1.0f, 0.8f);
    }

    private static void scanWorld(ServerWorld world) {
        RadioWorldState state = RadioWorldState.get(world);
        for (Map.Entry<Long, RadioMode> entry : state.snapshot().entrySet()) {
            BlockPos pos = BlockPos.fromLong(entry.getKey());
            RadioNetwork.Node node = RadioNetwork.ensure(world, pos);

            if (!world.isChunkLoaded(pos)) {
                node.operational = false; // unloaded chunk: keep the record, never force-load
                continue;
            }
            if (!world.getBlockState(pos).isOf(Blocks.JUKEBOX)) {
                state.remove(pos);
                RadioNetwork.remove(world.getRegistryKey(), pos);
                continue;
            }

            RadioAntenna antenna = RadioAntenna.scan(world, pos);
            node.mode = entry.getValue();
            node.range = antenna.range();
            node.channel = world.getReceivedRedstonePower(pos);
            node.operational = antenna.operational();

            int output = node.currentOutput();
            if (output != node.lastComparatorOutput) {
                node.lastComparatorOutput = output;
                world.updateComparators(pos, Blocks.JUKEBOX);
            }
        }
    }
}
