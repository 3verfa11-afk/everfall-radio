package ru.everfall.radio;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.LightningEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

/** Player and world events: placing, using, breaking radios and lightning strikes. */
public final class RadioEvents {
    public record Placement(RegistryKey<World> dimension, BlockPos pos) {}

    public record Strike(RegistryKey<World> dimension, int x, int y, int z) {}

    public static final Queue<Placement> PLACEMENTS = new ConcurrentLinkedQueue<>();
    public static final Queue<Strike> STRIKES = new ConcurrentLinkedQueue<>();

    private RadioEvents() {}

    public static void register() {
        UseBlockCallback.EVENT.register(RadioEvents::onUse);
        PlayerBlockBreakEvents.BEFORE.register(RadioEvents::onBreak);
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (entity instanceof LightningEntity) {
                STRIKES.add(new Strike(world.getRegistryKey(),
                        entity.getBlockX(), entity.getBlockY(), entity.getBlockZ()));
            }
        });
    }

    private static ActionResult onUse(net.minecraft.entity.player.PlayerEntity player, World world,
                                      Hand hand, BlockHitResult hit) {
        if (world.isClient || !(world instanceof ServerWorld serverWorld) || hand != Hand.MAIN_HAND) {
            return ActionResult.PASS;
        }
        ItemStack stack = player.getStackInHand(hand);

        // Remember where a radio item is about to be placed; the ticker registers it next tick if it worked.
        if (RadioItems.isRadio(stack)) {
            BlockPos target = new ItemPlacementContext(player, hand, stack, hit).getBlockPos();
            if (!serverWorld.getBlockState(target).isOf(Blocks.JUKEBOX)) {
                PLACEMENTS.add(new Placement(serverWorld.getRegistryKey(), target.toImmutable()));
            }
        }

        BlockPos clicked = hit.getBlockPos();
        RadioWorldState state = RadioWorldState.get(serverWorld);
        if (!state.isRadio(clicked)) return ActionResult.PASS;

        if (stack.isEmpty()) {
            RadioMode mode = state.getMode(clicked).toggled();
            state.setMode(clicked, mode);
            RadioNetwork.Node node = RadioNetwork.get(serverWorld.getRegistryKey(), clicked);
            if (node != null) node.mode = mode;
            if (player instanceof ServerPlayerEntity sp) {
                sp.sendMessage(Text.literal("Радио: режим — " + mode.display() + "."), true);
            }
            return ActionResult.SUCCESS;
        }
        // Discs must not go into a radio.
        if (stack.contains(DataComponentTypes.JUKEBOX_PLAYABLE)) return ActionResult.FAIL;
        return ActionResult.PASS;
    }

    private static boolean onBreak(World world, net.minecraft.entity.player.PlayerEntity player, BlockPos pos,
                                   net.minecraft.block.BlockState blockState,
                                   net.minecraft.block.entity.BlockEntity blockEntity) {
        if (!(world instanceof ServerWorld serverWorld)) return true;
        RadioWorldState state = RadioWorldState.get(serverWorld);
        if (!state.isRadio(pos)) return true;

        state.remove(pos);
        RadioNetwork.remove(serverWorld.getRegistryKey(), pos);
        if (!player.isCreative()) Block.dropStack(serverWorld, pos, RadioItems.radio());
        serverWorld.breakBlock(pos, false, player);
        return false; // we already broke it, vanilla must not drop a plain jukebox
    }
}
