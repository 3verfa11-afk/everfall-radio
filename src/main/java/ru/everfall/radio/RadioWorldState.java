package ru.everfall.radio;

import net.minecraft.datafixer.DataFixTypes;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.PersistentState;

import java.util.HashMap;
import java.util.Map;

/** World-persistent registry of placed radio blocks and their modes. */
public final class RadioWorldState extends PersistentState {
    private static final String SAVE_ID = "everfall_radio_stations";

    private static final Type<RadioWorldState> TYPE = new Type<>(
            RadioWorldState::new,
            RadioWorldState::fromNbt,
            DataFixTypes.LEVEL
    );

    private final Map<Long, RadioMode> stations = new HashMap<>();

    public static RadioWorldState get(ServerWorld world) {
        return world.getPersistentStateManager().getOrCreate(TYPE, SAVE_ID);
    }

    public boolean isRadio(BlockPos pos) {
        return stations.containsKey(pos.asLong());
    }

    public RadioMode getMode(BlockPos pos) {
        return stations.get(pos.asLong());
    }

    public void register(BlockPos pos, RadioMode mode) {
        stations.put(pos.asLong(), mode);
        markDirty();
    }

    public void setMode(BlockPos pos, RadioMode mode) {
        if (stations.containsKey(pos.asLong())) {
            stations.put(pos.asLong(), mode);
            markDirty();
        }
    }

    public boolean remove(BlockPos pos) {
        boolean removed = stations.remove(pos.asLong()) != null;
        if (removed) markDirty();
        return removed;
    }

    /** Copy, safe to iterate while stations are removed. */
    public Map<Long, RadioMode> snapshot() {
        return new HashMap<>(stations);
    }

    private static RadioWorldState fromNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
        RadioWorldState state = new RadioWorldState();
        NbtList list = nbt.getList("Stations", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < list.size(); i++) {
            NbtCompound entry = list.getCompound(i);
            RadioMode mode = entry.getBoolean("Broadcast") ? RadioMode.BROADCAST : RadioMode.LISTEN;
            state.stations.put(entry.getLong("Pos"), mode);
        }
        return state;
    }

    @Override
    public NbtCompound writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
        NbtList list = new NbtList();
        for (Map.Entry<Long, RadioMode> station : stations.entrySet()) {
            NbtCompound entry = new NbtCompound();
            entry.putLong("Pos", station.getKey());
            entry.putBoolean("Broadcast", station.getValue() == RadioMode.BROADCAST);
            list.add(entry);
        }
        nbt.put("Stations", list);
        return nbt;
    }
}
