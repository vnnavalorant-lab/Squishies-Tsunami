package com.squishytsunami.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.squishytsunami.SquishyTsunamiMod;
import com.squishytsunami.registry.ModFluids;
import com.squishytsunami.registry.SquishyFluid;
import com.squishytsunami.wave.TsunamiWave;
import com.squishytsunami.wave.WaveManager;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Collection;
import java.util.List;

/**
 * /squishytsunami summon <color> [targets] [width] [height]
 *     4 waves spawn 20 blocks away from each target, one from each direction (N/E/S/W),
 *     rush toward the player and then dissolve. Sheltered players (solid roof) are not hurt.
 * /squishytsunami wave <color> [width] [height] [distance]
 *     One wave 2 blocks in front of you, rolling away in the direction you face.
 * /squishytsunami stop
 *     Stops all waves and removes their fluid.
 */
@Mod.EventBusSubscriber(modid = SquishyTsunamiMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class TsunamiCommands {
    /** Ticks per block the wave advances (5 = 4 blocks/second, so ~5 s from spawn to player). */
    private static final int TICKS_PER_STEP = 5;
    /** Distance from the player at which the 4 waves are born. */
    private static final int SPAWN_DISTANCE = 20;
    /** How many blocks past the player the waves keep rolling before dissolving. */
    private static final int OVERSHOOT = 10;
    private static final int DEFAULT_WIDTH = 17;
    private static final int DEFAULT_HEIGHT = 7;

    private static final SuggestionProvider<CommandSourceStack> COLORS =
            (ctx, builder) -> SharedSuggestionProvider.suggest(ModFluids.keys(), builder);

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("squishytsunami")
                .requires(src -> src.hasPermission(2));

        root.then(Commands.literal("summon")
                .then(Commands.argument("color", StringArgumentType.word()).suggests(COLORS)
                        .executes(c -> summon(c, List.of(c.getSource().getPlayerOrException()),
                                DEFAULT_WIDTH, DEFAULT_HEIGHT))
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(c -> summon(c, EntityArgument.getPlayers(c, "targets"),
                                        DEFAULT_WIDTH, DEFAULT_HEIGHT))
                                .then(Commands.argument("width", IntegerArgumentType.integer(3, 64))
                                        .executes(c -> summon(c, EntityArgument.getPlayers(c, "targets"),
                                                IntegerArgumentType.getInteger(c, "width"), DEFAULT_HEIGHT))
                                        .then(Commands.argument("height", IntegerArgumentType.integer(1, 32))
                                                .executes(c -> summon(c, EntityArgument.getPlayers(c, "targets"),
                                                        IntegerArgumentType.getInteger(c, "width"),
                                                        IntegerArgumentType.getInteger(c, "height"))))))));

        root.then(Commands.literal("wave")
                .then(Commands.argument("color", StringArgumentType.word()).suggests(COLORS)
                        .executes(c -> wave(c, 15, 6, 60))
                        .then(Commands.argument("width", IntegerArgumentType.integer(1, 64))
                                .executes(c -> wave(c, IntegerArgumentType.getInteger(c, "width"), 6, 60))
                                .then(Commands.argument("height", IntegerArgumentType.integer(1, 32))
                                        .executes(c -> wave(c, IntegerArgumentType.getInteger(c, "width"),
                                                IntegerArgumentType.getInteger(c, "height"), 60))
                                        .then(Commands.argument("distance", IntegerArgumentType.integer(1, 256))
                                                .executes(c -> wave(c, IntegerArgumentType.getInteger(c, "width"),
                                                        IntegerArgumentType.getInteger(c, "height"),
                                                        IntegerArgumentType.getInteger(c, "distance"))))))));

        root.then(Commands.literal("stop").executes(c -> {
            int n = WaveManager.stopAll();
            c.getSource().sendSuccess(() -> Component.literal("Stopped " + n + " squishy tsunami wave(s)."), true);
            return n;
        }));

        event.getDispatcher().register(root);
    }

    private static SquishyFluid color(CommandContext<CommandSourceStack> ctx) {
        String key = StringArgumentType.getString(ctx, "color").toLowerCase();
        SquishyFluid f = ModFluids.byKey(key);
        if (f == null) {
            ctx.getSource().sendFailure(Component.literal(
                    "Unknown color '" + key + "'. Use: " + String.join(", ", ModFluids.keys())));
        }
        return f;
    }

    private static int summon(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> targets,
                              int width, int height) throws CommandSyntaxException {
        SquishyFluid f = color(ctx);
        if (f == null) return 0;
        int count = 0;
        for (ServerPlayer player : targets) {
            ServerLevel level = player.serverLevel();
            BlockPos base = player.blockPosition();
            for (Direction from : Direction.Plane.HORIZONTAL) {
                BlockPos origin = base.relative(from, SPAWN_DISTANCE);
                WaveManager.add(new TsunamiWave(level, origin, from.getOpposite(), f, width, height,
                        SPAWN_DISTANCE + OVERSHOOT + 1, TICKS_PER_STEP));
            }
            player.displayClientMessage(Component.literal("A squishy tsunami is coming from all sides! Find shelter!"), true);
            count++;
        }
        final int n = count;
        ctx.getSource().sendSuccess(() -> Component.literal(
                "Summoned a " + f.key + " squishy tsunami (4 waves) for " + n + " player(s)."), true);
        return count;
    }

    private static int wave(CommandContext<CommandSourceStack> ctx, int width, int height, int distance) {
        SquishyFluid f = color(ctx);
        if (f == null) return 0;
        CommandSourceStack src = ctx.getSource();
        Direction dir = Direction.fromYRot(src.getRotation().y);
        BlockPos origin = BlockPos.containing(src.getPosition()).relative(dir, 2);
        WaveManager.add(new TsunamiWave(src.getLevel(), origin, dir, f, width, height, distance, TICKS_PER_STEP));
        src.sendSuccess(() -> Component.literal("A " + f.key + " squishy tsunami rolls " + dir.getName() + "!"), true);
        return 1;
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            WaveManager.tick();
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        WaveManager.stopAll();
    }
}
