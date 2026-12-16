package ru.everfall.radio;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

/** Antenna state of a radio: 1..N lightning rods on top, nothing solid above them. */
public record RadioAntenna(int rods, boolean tooMany, boolean blocked) {

    public boolean operational() {
        return rods >= 1 && !tooMany && !blocked;
    }

    public int range() {
        return operational() ? RadioConfig.get().rangeForRods(rods) : 0;
    }

    /** Must be called only for a loaded chunk (the whole column lies in the radio's chunk). */
    public static RadioAntenna scan(ServerWorld world, BlockPos radioPos) {
        int max = RadioConfig.get().maxRods();
        int rods = 0;
        while (rods <= max && world.getBlockState(radioPos.up(rods + 1)).isOf(Blocks.LIGHTNING_ROD)) {
            rods++;
        }
        boolean tooMany = rods > max;
        if (rods == 0 || tooMany) return new RadioAntenna(rods, tooMany, false);

        boolean blocked = false;
        BlockPos.Mutable cursor = new BlockPos.Mutable();
        for (int y = radioPos.getY() + rods + 1; y < world.getTopY(); y++) {
            cursor.set(radioPos.getX(), y, radioPos.getZ());
            BlockState state = world.getBlockState(cursor);
            // Slabs and other partial blocks let the signal through; full cubes block it.
            if (!state.isAir() && state.isFullCube(world, cursor)) {
                blocked = true;
                break;
            }
        }
        return new RadioAntenna(rods, false, blocked);
    }
}
