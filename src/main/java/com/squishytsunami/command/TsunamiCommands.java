package com.squishytsunami.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.squishytsunami.registry.ModFluids;
import com.squishytsunami.registry.SquishyFluid;
import com.squishytsunami.wave.TsunamiWave;
import com.squishytsunami.wave.WaveManager;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collection;
import java.util.List;

/**
 * /squishytsunami summon <color> [targets] [width] [height] [distance]
 *     4 tsunamis are born 200 blocks away from each target, one from each direction (N/E/S/W),
 *     50 blocks tall by default. They rush toward the player, flood the area around them for a
 *     moment and then drain away fast. Waves never enter the shelter of a covered player.
 * /squishytsunami wave <color> [width] [height] [distance]
 *     One tsunami 2 blocks in front of you, rolling away in the direction you face (for tests).
 * /squishytsunami stop
 *     Stops all waves and removes their fluid.
 */
public class TsunamiCommands {
    /**
     * The wave moves SLICES_PER_STEP blocks every TICKS_PER_STEP ticks: 2 blocks / 5 ticks = 8 blocks/second
     * (~25 s from 200 blocks away). Jumping 2 blocks at a time halves the number of chunk updates the
     * clients have to rebuild per second compared to moving 1 block at a time at the same speed.
     */
    private static final int TICKS_PER_STEP = 5;
    private static final int SLICES_PER_STEP = 2;
    /** Default distance from the player at which the 4 waves are born. */
    private static final int SPAWN_DISTANCE = 200;
    /** The waves stop this many blocks past the player: the area around the player gets flooded. */
    private static final int OVERSHOOT = 8;
    /** Default wave width (blocks along the wave front). Cost grows with width x height. */
    private static final int DEFAULT_WIDTH = 28;
    private static final int DEFAULT_HEIGHT = 50;

    private static final SuggestionProvider<CommandSourceStack> COLORS =
            (ctx, builder) -> SharedSuggestionProvider.suggest(ModFluids.keys(), builder);

    /** Call once from the mod initializer. */
    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) -> registerCommands(dispatcher));
        ServerTickEvents.END_SERVER_TICK.register(server -> WaveManager.tick());
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> WaveManager.stopAll());
    }

    private static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("squishytsunami")
                .requires(src -> src.hasPermission(2));

        root.then(Commands.literal("summon")
                .then(Commands.argument("color", StringArgumentType.word()).suggests(COLORS)
                        .executes(c -> summon(c, List.of(c.getSource().getPlayerOrException()),
                                DEFAULT_WIDTH, DEFAULT_HEIGHT, SPAWN_DISTANCE))
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(c -> summon(c, EntityArgument.getPlayers(c, "targets"),
                                        DEFAULT_WIDTH, DEFAULT_HEIGHT, SPAWN_DISTANCE))
                                .then(Commands.argument("width", IntegerArgumentType.integer(3, 128))
                                        .executes(c -> summon(c, EntityArgument.getPlayers(c, "targets"),
                                                IntegerArgumentType.getInteger(c, "width"),
                                                DEFAULT_HEIGHT, SPAWN_DISTANCE))
                                        .then(Commands.argument("height", IntegerArgumentType.integer(1, 100))
                                                .executes(c -> summon(c, EntityArgument.getPlayers(c, "targets"),
                                                        IntegerArgumentType.getInteger(c, "width"),
                                                        IntegerArgumentType.getInteger(c, "height"),
                                                        SPAWN_DISTANCE))
                                                .then(Commands.argument("distance", IntegerArgumentType.integer(20, 400))
                                                        .executes(c -> summon(c, EntityArgument.getPlayers(c, "targets"),
                                                                IntegerArgumentType.getInteger(c, "width"),
                                                                IntegerArgumentType.getInteger(c, "height"),
                                                                IntegerArgumentType.getInteger(c, "distance")))))))));

        root.then(Commands.literal("wave")
                .then(Commands.argument("color", StringArgumentType.word()).suggests(COLORS)
                        .executes(c -> wave(c, DEFAULT_WIDTH, DEFAULT_HEIGHT, 150))
                        .then(Commands.argument("width", IntegerArgumentType.integer(1, 128))
                                .executes(c -> wave(c, IntegerArgumentType.getInteger(c, "width"), DEFAULT_HEIGHT, 150))
                                .then(Commands.argument("height", IntegerArgumentType.integer(1, 100))
                                        .executes(c -> wave(c, IntegerArgumentType.getInteger(c, "width"),
                                                IntegerArgumentType.getInteger(c, "height"), 150))
                                        .then(Commands.argument("distance", IntegerArgumentType.integer(1, 400))
                                                .executes(c -> wave(c, IntegerArgumentType.getInteger(c, "width"),
                                                        IntegerArgumentType.getInteger(c, "height"),
                                                        IntegerArgumentType.getInteger(c, "distance"))))))));

        root.then(Commands.literal("stop").executes(c -> {
            int n = WaveManager.stopAll();
            c.getSource().sendSuccess(() -> Component.literal("Stopped " + n + " squishy tsunami wave(s)."), true);
            return n;
        }));

        dispatcher.register(root);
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
                              int width, int height, int distance) throws CommandSyntaxException {
        SquishyFluid f = color(ctx);
        if (f == null) return 0;
        int count = 0;
        for (ServerPlayer player : targets) {
            ServerLevel level = player.serverLevel();
            BlockPos base = player.blockPosition();
            for (Direction from : Direction.Plane.HORIZONTAL) {
                BlockPos origin = base.relative(from, distance);
                WaveManager.add(new TsunamiWave(level, origin, from.getOpposite(), f, width, height,
                        distance + OVERSHOOT, TICKS_PER_STEP, SLICES_PER_STEP));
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
        WaveManager.add(new TsunamiWave(src.getLevel(), origin, dir, f, width, height, distance, TICKS_PER_STEP, SLICES_PER_STEP));
        src.sendSuccess(() -> Component.literal("A " + f.key + " squishy tsunami rolls " + dir.getName() + "!"), true);
        return 1;
    }
}
