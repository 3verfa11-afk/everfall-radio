package ru.everfall.radio.mixin;

import net.minecraft.block.BlockState;
import net.minecraft.block.JukeboxBlock;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.everfall.radio.RadioNetwork;

/** Registered radios output their received signal strength to comparators instead of the disc value. */
@Mixin(JukeboxBlock.class)
public abstract class JukeboxBlockMixin {
    @Inject(method = "getComparatorOutput", at = @At("HEAD"), cancellable = true)
    private void everfallradio$radioOutput(BlockState state, World world, BlockPos pos,
                                           CallbackInfoReturnable<Integer> cir) {
        if (world instanceof ServerWorld serverWorld) {
            Integer output = RadioNetwork.comparatorOutput(serverWorld.getRegistryKey(), pos);
            if (output != null) cir.setReturnValue(output);
        }
    }
}
