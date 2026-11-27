package com.retuzik.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.retuzik.entity.BodyPose;
import com.retuzik.entity.Expression;
import com.retuzik.entity.RetuzikEntity;
import com.retuzik.registry.ModEntities;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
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
 *   /retuzik pose <stand|sit|lie|sleep>
 *   /retuzik anim <дія>               — програти одноразову анімацію
 *   /retuzik info
 */
public final class RetuzikCommands {
    private RetuzikCommands() {}

    public static void register(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
        List<String> expressions = new java.util.ArrayList<>(Arrays.stream(Expression.values()).map(Expression::key).toList());
        expressions.add("auto");
        List<String> poses = Arrays.stream(BodyPose.values()).map(p -> p.name().toLowerCase(Locale.ROOT)).toList();

        d.register(Commands.literal("retuzik")
                .requires(src -> src.hasPermission(2))
                .then(Commands.literal("expression")
                        .then(Commands.argument("name", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(expressions, b))
                                .executes(RetuzikCommands::expression)))
                .then(Commands.literal("pose")
                        .then(Commands.argument("name", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(poses, b))
                                .executes(RetuzikCommands::pose)))
                .then(Commands.literal("anim")
                        .then(Commands.argument("name", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(RetuzikEntity.ACTIONS, b))
                                .executes(RetuzikCommands::anim)))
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

    private static int pose(CommandContext<CommandSourceStack> c) {
        RetuzikEntity cat = nearest(c.getSource());
        if (cat == null) return fail(c.getSource());
        String name = StringArgumentType.getString(c, "name").toUpperCase(Locale.ROOT);
        BodyPose p;
        try {
            p = BodyPose.valueOf(name);
        } catch (IllegalArgumentException ex) {
            c.getSource().sendFailure(Component.literal("Невідома поза: " + name));
            return 0;
        }
        cat.requestPose(p);
        c.getSource().sendSuccess(() -> Component.literal("Поза: " + p.name().toLowerCase(Locale.ROOT)), false);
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

    private static int info(CommandContext<CommandSourceStack> c) {
        RetuzikEntity cat = nearest(c.getSource());
        if (cat == null) return fail(c.getSource());
        String text = String.format(Locale.ROOT, "Ретузік: здоровʼя %.1f/%.1f, поза %s, вираз %s%s",
                cat.getHealth(), cat.getMaxHealth(),
                cat.getBodyPose().name().toLowerCase(Locale.ROOT), cat.getExpression().key(),
                cat.getExpressionOverride() != null ? " (вручну)" : "");
        c.getSource().sendSuccess(() -> Component.literal(text), false);
        return 1;
    }
}
