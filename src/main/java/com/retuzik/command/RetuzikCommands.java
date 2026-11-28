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

    private static final List<String> SETTABLE = buildSettable();

    private static List<String> buildSettable() {
        List<String> l = new java.util.ArrayList<>(List.of("hunger", "fatigue", "loneliness", "trust", "attachment"));
        for (com.retuzik.mind.Emotion e : com.retuzik.mind.Emotion.values()) l.add(e.key());
        return l;
    }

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
                .then(Commands.literal("info").executes(RetuzikCommands::info))
                .then(Commands.literal("chat")
                        .then(Commands.literal("on").executes(c -> chat(c, true)))
                        .then(Commands.literal("off").executes(c -> chat(c, false))))
                .then(Commands.literal("say")
                        .then(Commands.argument("category", StringArgumentType.greedyString())
                                .executes(RetuzikCommands::sayCategory)))
                .then(Commands.literal("journal").executes(RetuzikCommands::journal))
                .then(Commands.literal("order")
                        .then(Commands.argument("order", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                        Arrays.stream(com.retuzik.order.Order.values()).map(com.retuzik.order.Order::key), b))
                                .executes(RetuzikCommands::order)))
                .then(Commands.literal("skill")
                        .then(Commands.argument("skill", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                        Arrays.stream(com.retuzik.skill.Skill.values()).map(com.retuzik.skill.Skill::key), b))
                                .then(Commands.argument("level", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 10))
                                        .executes(RetuzikCommands::skill))))
                .then(Commands.literal("learn")
                        .then(Commands.argument("key", StringArgumentType.greedyString())
                                .executes(RetuzikCommands::learn)))
                .then(Commands.literal("status").executes(RetuzikCommands::status))
                .then(Commands.literal("home")
                        .then(Commands.literal("here").executes(RetuzikCommands::homeHere))
                        .then(Commands.literal("forget").executes(RetuzikCommands::homeForget)))
                .then(Commands.literal("set")
                        .then(Commands.argument("what", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(SETTABLE, b))
                                .then(Commands.argument("value", com.mojang.brigadier.arguments.FloatArgumentType.floatArg(0, 1))
                                        .executes(RetuzikCommands::setValue)))));
    }

    private static int order(CommandContext<CommandSourceStack> c) {
        RetuzikEntity cat = nearest(c.getSource());
        var o = com.retuzik.order.Order.byKey(StringArgumentType.getString(c, "order"));
        if (cat == null || o == null || !(c.getSource().getEntity() instanceof net.minecraft.server.level.ServerPlayer sp)) {
            c.getSource().sendFailure(Component.literal("Немає Ретузіка поруч або невідоме доручення"));
            return 0;
        }
        cat.receiveOrder(sp, o);
        c.getSource().sendSuccess(() -> Component.literal("Доручення: " + o.key() + " → зараз: " + cat.orderState().order.key()), false);
        return 1;
    }

    private static int skill(CommandContext<CommandSourceStack> c) {
        RetuzikEntity cat = nearest(c.getSource());
        var s = com.retuzik.skill.Skill.byKey(StringArgumentType.getString(c, "skill"));
        if (cat == null || s == null) return 0;
        int lvl = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "level");
        cat.skills().setLevel(s, lvl);
        c.getSource().sendSuccess(() -> Component.translatable(s.langKey()).append(" = " + lvl), false);
        return 1;
    }

    /** Для перевірки: одразу «навчити» (напр. recipe:minecraft:wooden_pickaxe). */
    private static int learn(CommandContext<CommandSourceStack> c) {
        RetuzikEntity cat = nearest(c.getSource());
        if (cat == null) return 0;
        String key = StringArgumentType.getString(c, "key").trim();
        cat.knowledge().raise(key, com.retuzik.knowledge.KnowledgeLevel.PURPOSE);
        c.getSource().sendSuccess(() -> Component.literal("Знає: " + key), false);
        return 1;
    }

    private static int status(CommandContext<CommandSourceStack> c) {
        RetuzikEntity cat = nearest(c.getSource());
        if (cat == null) return 0;
        StringBuilder sb = new StringBuilder("Ретузік: ");
        sb.append("знає ").append(cat.knowledge().size()).append(" речей; навички:");
        for (var s : com.retuzik.skill.Skill.values()) sb.append(' ').append(s.key()).append('=').append(cat.skills().level(s));
        var home = cat.places().home();
        sb.append("; дім: ").append(home == null ? "немає" : home.pos().toShortString());
        sb.append("; доручення: ").append(cat.orderState().order.key());
        sb.append("; рюкзак вільно: ").append(cat.inventory().freeSlots());
        c.getSource().sendSuccess(() -> Component.literal(sb.toString()), false);
        return 1;
    }

    private static int homeHere(CommandContext<CommandSourceStack> c) {
        RetuzikEntity cat = nearest(c.getSource());
        if (cat == null) return 0;
        cat.places().remember(com.retuzik.memory.Places.Kind.HOME, cat.level().dimension(), net.minecraft.core.BlockPos.containing(c.getSource().getPosition()));
        c.getSource().sendSuccess(() -> Component.literal("Дім тут"), false);
        return 1;
    }

    private static int homeForget(CommandContext<CommandSourceStack> c) {
        RetuzikEntity cat = nearest(c.getSource());
        if (cat == null) return 0;
        cat.places().clear(com.retuzik.memory.Places.Kind.HOME);
        c.getSource().sendSuccess(() -> Component.literal("Дім забуто"), false);
        return 1;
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
        var m = cat.mind();
        var n = m.needs;
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.ROOT, "§eРетузік§r: здоровʼя %.0f/%.0f, зараз %s, вираз %s%s%n",
                cat.getHealth(), cat.getMaxHealth(), cat.brain().currentLabel(), cat.getExpression().key(),
                cat.getExpressionOverride() != null ? " (вручну)" : ""));
        sb.append(String.format(Locale.ROOT, "Потреби: голод %.2f, втома %.2f, самотність %.2f%n",
                n.hunger, n.fatigue, n.loneliness));
        sb.append("Емоції:");
        for (com.retuzik.mind.Emotion e : com.retuzik.mind.Emotion.values()) {
            float v = m.emotions.get(e);
            if (v > 0.05f) sb.append(String.format(Locale.ROOT, " %s %.2f", e.label, v));
        }
        sb.append('\n');
        if (c.getSource().getEntity() instanceof net.minecraft.world.entity.player.Player p) {
            var r = m.relationship(p);
            sb.append(String.format(Locale.ROOT, "До тебе: довіра %.2f, привʼязаність %.2f, годував %d раз(и), гладив %d%n",
                    r.trust, r.attachment, r.timesFed, r.timesPetted));
        }
        sb.append("Характер: ").append(m.personality().describe()).append('\n');
        sb.append(String.format(Locale.ROOT, "Рух: %s; складних місць %d, застрягань %d, телепортів %d",
                cat.movement().status(), cat.getNavMemory().hardSpotCount(), cat.getNavMemory().stuckEvents(),
                cat.getNavMemory().teleports()));
        String text = sb.toString();
        c.getSource().sendSuccess(() -> Component.literal(text), false);
        return 1;
    }

    private static int chat(CommandContext<CommandSourceStack> c, boolean on) {
        RetuzikEntity cat = nearest(c.getSource());
        if (cat == null) return fail(c.getSource());
        cat.setSpeechToChat(on);
        c.getSource().sendSuccess(() -> Component.literal(on ? "Репліки дублюються в чат." : "Репліки лише над головою."), false);
        return 1;
    }

    private static int sayCategory(CommandContext<CommandSourceStack> c) {
        RetuzikEntity cat = nearest(c.getSource());
        if (cat == null) return fail(c.getSource());
        String cat0 = StringArgumentType.getString(c, "category");
        boolean ok = cat.speaker().say(com.retuzik.dialogue.Speaker.Priority.URGENT, cat0);
        if (!ok) {
            c.getSource().sendFailure(Component.literal("Немає доречної репліки в «" + cat0 + "» (або кулдаун). Категорій: "
                    + com.retuzik.dialogue.DialogueLibrary.categories() + ", реплік: " + com.retuzik.dialogue.DialogueLibrary.totalLines()));
            return 0;
        }
        return 1;
    }

    private static int journal(CommandContext<CommandSourceStack> c) {
        RetuzikEntity cat = nearest(c.getSource());
        if (cat == null) return fail(c.getSource());
        var j = cat.memory().journal();
        StringBuilder sb = new StringBuilder("§eЖурнал пригод Ретузіка§r (" + j.size() + " записів):");
        for (int i = Math.max(0, j.size() - 12); i < j.size(); i++) {
            var e = j.get(i);
            long day = e.time() / 24000 + 1;
            sb.append("\n День ").append(day).append(": ").append(e.type().label);
            if (!e.subject().isEmpty() && e.subject().length() < 30) sb.append(" (").append(e.subject()).append(")");
        }
        String text = sb.toString();
        c.getSource().sendSuccess(() -> Component.literal(text), false);
        return 1;
    }

    private static int setValue(CommandContext<CommandSourceStack> c) {
        RetuzikEntity cat = nearest(c.getSource());
        if (cat == null) return fail(c.getSource());
        String what = StringArgumentType.getString(c, "what");
        float v = com.mojang.brigadier.arguments.FloatArgumentType.getFloat(c, "value");
        var m = cat.mind();
        switch (what) {
            case "hunger" -> m.needs.hunger = v;
            case "fatigue" -> m.needs.fatigue = v;
            case "loneliness" -> m.needs.loneliness = v;
            case "trust", "attachment" -> {
                if (!(c.getSource().getEntity() instanceof net.minecraft.world.entity.player.Player p)) {
                    c.getSource().sendFailure(Component.literal("Стосунки задаються від імені гравця."));
                    return 0;
                }
                var r = m.relationship(p);
                if (what.equals("trust")) r.trust = v; else r.attachment = v;
            }
            default -> {
                com.retuzik.mind.Emotion e = null;
                for (com.retuzik.mind.Emotion x : com.retuzik.mind.Emotion.values()) if (x.key().equals(what)) e = x;
                if (e == null) {
                    c.getSource().sendFailure(Component.literal("Невідомо: " + what));
                    return 0;
                }
                m.emotions.set(e, v);
            }
        }
        c.getSource().sendSuccess(() -> Component.literal(what + " = " + v), false);
        return 1;
    }

}
