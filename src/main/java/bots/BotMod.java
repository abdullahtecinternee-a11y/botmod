package bots;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.blocks.BlockStateArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

public class BotMod implements ModInitializer {
    private static final List<Bot> BOTS = new ArrayList<>();

    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> dispatcher.register(
            literal("bot").requires(s -> s.hasPermission(2))
                .then(literal("add").executes(c -> add(c, 1))
                    .then(argument("count", IntegerArgumentType.integer(1))
                        .executes(c -> add(c, IntegerArgumentType.getInteger(c, "count")))))
                .then(literal("remove").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    BOTS.removeIf(b -> {
                        if (!b.owner.equals(p.getUUID())) return false;
                        b.discard();
                        return true;
                    });
                    return say(c, "Bots removed");
                }))
                .then(simple("follow", Bot.Mode.FOLLOW))
                .then(simple("stay", Bot.Mode.STAY))
                .then(literal("come").executes(c -> order(c, Bot.Mode.GOTO,
                        c.getSource().getPlayerOrException().blockPosition(), null)))
                .then(literal("goto").then(argument("pos", BlockPosArgument.blockPos())
                        .executes(c -> order(c, Bot.Mode.GOTO, BlockPosArgument.getBlockPos(c, "pos"), null))))
                .then(literal("kill")
                        .then(simple("hostile", Bot.Mode.KILL_HOSTILE))
                        .then(simple("all", Bot.Mode.KILL_ALL)))
                .then(literal("mine").then(argument("block", BlockStateArgument.block(access))
                        .executes(c -> order(c, Bot.Mode.MINE, null,
                                BlockStateArgument.getBlock(c, "block").getState().getBlock()))))
        ));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> simple(String name, Bot.Mode mode) {
        return literal(name).executes(c -> order(c, mode, null, null));
    }

    private static int add(CommandContext<CommandSourceStack> c, int count) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        for (int i = 0; i < count; i++) {
            Bot bot = new Bot(c.getSource().getLevel());
            bot.owner = p.getUUID();
            bot.setPos(p.position());
            bot.setCustomName(Component.literal("Bot " + (BOTS.size() + 1)));
            bot.setCustomNameVisible(true);
            c.getSource().getLevel().addFreshEntity(bot);
            BOTS.add(bot);
        }
        return say(c, "Added " + count + " bot(s)");
    }

    private static int order(CommandContext<CommandSourceStack> c, Bot.Mode mode, BlockPos pos, Block block)
            throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        BOTS.removeIf(b -> b.isRemoved());
        int n = 0;
        for (Bot b : BOTS) {
            if (b.owner.equals(p.getUUID())) {
                b.order(mode, pos, block);
                n++;
            }
        }
        return say(c, "Order sent to " + n + " bot(s)");
    }

    private static int say(CommandContext<CommandSourceStack> c, String text) {
        c.getSource().sendSuccess(() -> Component.literal(text), false);
        return 1;
    }
}
