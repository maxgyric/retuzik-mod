package com.retuzik.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.retuzik.entity.Expression;
import com.retuzik.entity.RetuzikEntity;
import com.retuzik.registry.ModEntities;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Команди для перевірки (потрібні «Чити: Увімкнено»). Діють на найближчого Ретузіка в радіусі 32 блоків.
 *   /retuzik expression <вираз|auto>  — показати емоцію на мордочці
 *   /retuzik anim <дія>               — програти одноразову анімацію
 *   /retuzik info
 */
public final class RetuzikCommands {
    private RetuzikCommands() {}

    public static void register(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
        List<String> expressions = new java.util.ArrayList<>(Arrays.stream(Expression.values()).map(Expression::key).toList());
        expressions.add("auto");

        d.register(Commands.literal("retuzik")
                .requires(src -> src.hasPermission(2))
                .then(Commands.literal("expression")
                        .then(Commands.argument("name", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(expressions, b))
                                .executes(RetuzikCommands::expression)))
                .then(Commands.literal("anim")
                        .then(Commands.argument("name", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(RetuzikEntity.ACTIONS, b))
                                .executes(RetuzikCommands::anim)))
                .then(Commands.literal("goto")
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .executes(RetuzikCommands::gotoPos)))
                .then(Commands.literal("come").executes(RetuzikCommands::come))
                .then(Commands.literal("info").executes(RetuzikCommands::info)));
    }

    @Nullable
    private static RetuzikEntity nearest(CommandSourceStack src) {
        Vec3 pos = src.getPosition();
        return src.getLevel().getEntities(ModEntities.RETUZIK.get(), new AABB(pos, pos).inflate(32), e -> true)
                .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(pos))).orElse(null);
    }

    private static int fail(CommandSourceStack src) {
        src.sendFailure(Component.literal("Поруч немає Ретузіка (шукаю в радіусі 32 блоків)."));
        return 0;
    }

    private static int expression(CommandContext<CommandSourceStack> c) {
        RetuzikEntity cat = nearest(c.getSource());
        if (cat == null) return fail(c.getSource());
        String name = StringArgumentType.getString(c, "name").toLowerCase(Locale.ROOT);
        if (name.equals("auto")) {
            cat.setExpressionOverride(null);
            c.getSource().sendSuccess(() -> Component.literal("Мордочка знову живе своїм життям."), false);
            return 1;
        }
        Expression e = Expression.byKey(name);
        if (e == null) {
            c.getSource().sendFailure(Component.literal("Невідомий вираз: " + name));
            return 0;
        }
        cat.setExpressionOverride(e);
        c.getSource().sendSuccess(() -> Component.literal("Вираз: " + e.key()), false);
        return 1;
    }

    private static int anim(CommandContext<CommandSourceStack> c) {
        RetuzikEntity cat = nearest(c.getSource());
        if (cat == null) return fail(c.getSource());
        String name = StringArgumentType.getString(c, "name");
        if (!RetuzikEntity.ACTIONS.contains(name)) {
            c.getSource().sendFailure(Component.literal("Невідома дія: " + name));
            return 0;
        }
        cat.triggerAction(name);
        return 1;
    }

    private static int gotoPos(CommandContext<CommandSourceStack> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        RetuzikEntity cat = nearest(c.getSource());
        if (cat == null) return fail(c.getSource());
        net.minecraft.core.BlockPos pos = BlockPosArgument.getLoadedBlockPos(c, "pos");
        cat.commandMoveTo(pos);
        c.getSource().sendSuccess(() -> Component.literal("Ретузік іде до " + pos.toShortString()), false);
        return 1;
    }

    private static int come(CommandContext<CommandSourceStack> c) {
        RetuzikEntity cat = nearest(c.getSource());
        if (cat == null) return fail(c.getSource());
        cat.commandMoveTo(net.minecraft.core.BlockPos.containing(c.getSource().getPosition()));
        c.getSource().sendSuccess(() -> Component.literal("Ретузік іде до тебе"), false);
        return 1;
    }

    private static int info(CommandContext<CommandSourceStack> c) {
        RetuzikEntity cat = nearest(c.getSource());
        if (cat == null) return fail(c.getSource());
        String text = String.format(Locale.ROOT,
                "Ретузік: здоровʼя %.1f/%.1f, вираз %s%s, рух: %s, складних місць: %d, застрягань: %d, телепортів: %d",
                cat.getHealth(), cat.getMaxHealth(), cat.getExpression().key(),
                cat.getExpressionOverride() != null ? " (вручну)" : "", cat.movement().status(),
                cat.getNavMemory().hardSpotCount(), cat.getNavMemory().stuckEvents(), cat.getNavMemory().teleports());
        c.getSource().sendSuccess(() -> Component.literal(text), false);
        return 1;
    }
}
