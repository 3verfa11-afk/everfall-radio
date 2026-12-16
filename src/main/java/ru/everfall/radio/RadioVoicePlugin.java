package ru.everfall.radio;

import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.audiochannel.LocationalAudioChannel;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import de.maxhenkel.voicechat.api.opus.OpusDecoder;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Voice routing: a player speaking next to a broadcasting radio is re-played by every
 * listening radio on the same channel (redstone level) that is within the transmitter's range.
 * Runs on Simple Voice Chat threads, so it only reads {@link RadioNetwork} snapshots.
 */
public final class RadioVoicePlugin implements VoicechatPlugin {
    private record ChannelKey(UUID sender, RadioNetwork.NodeKey receiver) {}

    private static volatile VoicechatServerApi serverApi;
    private static final Map<ChannelKey, LocationalAudioChannel> CHANNELS = new ConcurrentHashMap<>();
    private static final Map<UUID, OpusDecoder> DECODERS = new ConcurrentHashMap<>();

    @Override
    public String getPluginId() {
        return "everfallradio";
    }

    @Override
    public void initialize(VoicechatApi api) {
        // The server API is captured once the server-started event fires.
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(VoicechatServerStartedEvent.class, e -> serverApi = e.getVoicechat());
        registration.registerEvent(MicrophonePacketEvent.class, this::onMicrophonePacket);
    }

    private void onMicrophonePacket(MicrophonePacketEvent event) {
        VoicechatServerApi api = serverApi;
        VoicechatConnection connection = event.getSenderConnection();
        if (api == null || connection == null) return;

        byte[] opus = event.getPacket().getOpusEncodedData();
        if (opus == null || opus.length == 0) return; // end of transmission

        UUID sender = connection.getPlayer().getUuid();
        RadioNetwork.PlayerPos player = RadioNetwork.players().get(sender);
        if (player == null) return;

        RadioConfig cfg = RadioConfig.get();
        RadioNetwork.Node tx = RadioNetwork.nearestTransmitter(player, cfg.micPickupRadius);
        if (tx == null) return;

        double loudness = loudness(api, sender, opus);
        double rangeSq = (double) tx.range * tx.range;

        for (RadioNetwork.Node rx : RadioNetwork.nodes()) {
            if (rx == tx || rx.mode != RadioMode.LISTEN || !rx.operational) continue;
            if (rx.channel != tx.channel) continue;
            if (!rx.key.dimension().equals(tx.key.dimension())) continue;

            double dx = rx.x - tx.x, dy = rx.y - tx.y, dz = rx.z - tx.z;
            double distSq = dx * dx + dy * dy + dz * dz;
            if (distSq > rangeSq) continue;

            LocationalAudioChannel channel = channelFor(api, sender, rx, cfg);
            if (channel == null) continue;
            channel.send(opus);

            // Quieter voice and a farther transmitter give a weaker comparator signal.
            double proximity = 1.0 - Math.sqrt(distSq) / tx.range;
            int strength = (int) Math.ceil(15.0 * proximity * loudness);
            if (loudness > 0.02) strength = Math.max(1, strength);
            rx.hear(Math.max(0, Math.min(15, strength)));
        }
    }

    private static LocationalAudioChannel channelFor(VoicechatServerApi api, UUID sender,
                                                     RadioNetwork.Node rx, RadioConfig cfg) {
        ChannelKey key = new ChannelKey(sender, rx.key);
        LocationalAudioChannel existing = CHANNELS.get(key);
        if (existing != null && !existing.isClosed()) return existing;

        LocationalAudioChannel created = api.createLocationalAudioChannel(
                UUID.randomUUID(), api.fromServerLevel(rx.world), api.createPosition(rx.x, rx.y, rx.z));
        if (created == null) return null;
        created.setDistance(cfg.speakerRadius);
        CHANNELS.put(key, created);
        return created;
    }

    /** Rough 0..1 loudness of one Opus frame. */
    private static double loudness(VoicechatServerApi api, UUID sender, byte[] opus) {
        OpusDecoder decoder = DECODERS.computeIfAbsent(sender, id -> api.createDecoder());
        short[] pcm;
        synchronized (decoder) {
            pcm = decoder.decode(opus);
        }
        if (pcm == null || pcm.length == 0) return 0;
        double sum = 0;
        for (short s : pcm) sum += (double) s * s;
        double rms = Math.sqrt(sum / pcm.length) / 32768.0;
        return Math.min(1.0, rms * 4.0);
    }

    /** Drops audio channels and decoders of players who left or radios that no longer exist. */
    public static void prune(Set<UUID> onlinePlayers) {
        CHANNELS.keySet().removeIf(k -> !onlinePlayers.contains(k.sender())
                || RadioNetwork.nodes().stream().noneMatch(n -> n.key.equals(k.receiver())));
        DECODERS.keySet().removeIf(id -> !onlinePlayers.contains(id));
    }
}
