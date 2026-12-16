package ru.everfall.radio;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.block.Blocks;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;

import static net.minecraft.server.command.CommandManager.literal;

public final class RadioCommands {
    private RadioCommands() {}

    public static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(literal("radio")
                .then(literal("give")
                        .requires(source -> source.hasPermissionLevel(2))
                        .executes(ctx -> give(ctx.getSource())))
                .then(literal("inspect").executes(ctx -> inspect(ctx.getSource()))));
    }

    private static int give(ServerCommandSource source) throws CommandSyntaxException {
        ServerPlayerEntity player = source.getPlayerOrThrow();
        player.getInventory().offerOrDrop(RadioItems.radio());
        source.sendFeedback(() -> Text.literal("Радио выдано."), false);
        return 1;
    }

    private static int inspect(ServerCommandSource source) throws CommandSyntaxException {
        ServerPlayerEntity player = source.getPlayerOrThrow();
        ServerWorld world = player.getServerWorld();
        HitResult hit = player.raycast(6.0D, 0.0F, false);
        if (!(hit instanceof BlockHitResult blockHit)
                || !world.getBlockState(blockHit.getBlockPos()).isOf(Blocks.JUKEBOX)) {
            source.sendError(Text.literal("Наведи прицел на радио."));
            return 0;
        }
        BlockPos pos = blockHit.getBlockPos();
        RadioWorldState state = RadioWorldState.get(world);
        if (!state.isRadio(pos)) {
            source.sendError(Text.literal("Это обычный музыкальный автомат, не радио."));
            return 0;
        }

        RadioAntenna antenna = RadioAntenna.scan(world, pos);
        int channel = world.getReceivedRedstonePower(pos);
        String antennaText = antenna.tooMany() ? "слишком много громоотводов"
                : antenna.rods() == 0 ? "нет громоотводов"
                : antenna.blocked() ? "громоотводов: " + antenna.rods() + ", сигнал заблокирован блоками сверху"
                : "громоотводов: " + antenna.rods() + ", дальность " + antenna.range() + " блоков";
        String channelText = channel == 0 ? "выключено (нет редстоун-сигнала)" : "канал " + channel;
        source.sendFeedback(() -> Text.literal("Радио [" + pos.toShortString() + "]: режим — "
                + state.getMode(pos).display() + "; " + channelText + "; " + antennaText + "."), false);
        return 1;
    }
}
