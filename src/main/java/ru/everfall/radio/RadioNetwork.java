package ru.everfall.radio;

import net.minecraft.registry.RegistryKey;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe snapshot of all radios and player positions.
 * The server thread writes it; the Simple Voice Chat audio threads only read it
 * (they must never touch the world directly).
 */
public final class RadioNetwork {
    private static final long STALE_MS = 400;

    public record NodeKey(RegistryKey<World> dimension, long pos) {}

    public record PlayerPos(RegistryKey<World> dimension, double x, double y, double z) {}

    public static final class Node {
        public final NodeKey key;
        public final ServerWorld world;
        public final BlockPos pos;
        public final double x, y, z;
        public volatile RadioMode mode = RadioMode.LISTEN;
        public volatile int channel;       // 0 = off, 1..15 = redstone level on the block
        public volatile int range;         // blocks, 0 if the antenna does not work
        public volatile boolean operational;
        public volatile int strength;      // 0..15, last received signal strength
        public volatile long lastHeardMs;
        public int lastComparatorOutput;   // server thread only

        Node(ServerWorld world, BlockPos pos) {
            this.world = world;
            this.pos = pos.toImmutable();
            this.key = new NodeKey(world.getRegistryKey(), pos.asLong());
            this.x = pos.getX() + 0.5;
            this.y = pos.getY() + 0.5;
            this.z = pos.getZ() + 0.5;
        }

        /** Called from the voice thread when audio reaches this radio. */
        public void hear(int newStrength) {
            long now = System.currentTimeMillis();
            if (now - lastHeardMs > 150 || newStrength >= strength) strength = newStrength;
            lastHeardMs = now;
        }

        public int currentOutput() {
            if (!operational) return 0;
            return System.currentTimeMillis() - lastHeardMs > STALE_MS ? 0 : strength;
        }
    }

    private static final Map<NodeKey, Node> NODES = new ConcurrentHashMap<>();
    private static volatile Map<UUID, PlayerPos> players = Map.of();

    private RadioNetwork() {}

    public static Node ensure(ServerWorld world, BlockPos pos) {
        return NODES.computeIfAbsent(new NodeKey(world.getRegistryKey(), pos.asLong()), k -> new Node(world, pos));
    }

    public static Node get(RegistryKey<World> dimension, BlockPos pos) {
        return NODES.get(new NodeKey(dimension, pos.asLong()));
    }

    public static void remove(RegistryKey<World> dimension, BlockPos pos) {
        NODES.remove(new NodeKey(dimension, pos.asLong()));
    }

    public static Collection<Node> nodes() {
        return NODES.values();
    }

    public static Map<UUID, PlayerPos> players() {
        return players;
    }

    public static void setPlayers(Map<UUID, PlayerPos> snapshot) {
        players = snapshot;
    }

    /** Output for a comparator, or null if there is no radio at this position (vanilla jukebox). */
    public static Integer comparatorOutput(RegistryKey<World> dimension, BlockPos pos) {
        Node node = get(dimension, pos);
        return node == null ? null : node.currentOutput();
    }

    /** Nearest working, broadcasting radio within the pickup radius of the player. */
    public static Node nearestTransmitter(PlayerPos player, double radius) {
        Node best = null;
        double bestDist = radius * radius;
        for (Node n : NODES.values()) {
            if (n.mode != RadioMode.BROADCAST || !n.operational || n.channel <= 0) continue;
            if (!n.key.dimension().equals(player.dimension())) continue;
            double dx = n.x - player.x(), dy = n.y - player.y(), dz = n.z - player.z();
            double d = dx * dx + dy * dy + dz * dz;
            if (d <= bestDist) {
                bestDist = d;
                best = n;
            }
        }
        return best;
    }
}
