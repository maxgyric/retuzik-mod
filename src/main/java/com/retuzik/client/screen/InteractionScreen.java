package com.retuzik.client.screen;

import com.retuzik.entity.RetuzikEntity;
import com.retuzik.knowledge.KnowledgeCategory;
import com.retuzik.knowledge.Names;
import com.retuzik.network.CatActionPayload;
import com.retuzik.network.OrderPayload;
import com.retuzik.network.StatusCache;
import com.retuzik.order.Order;
import com.retuzik.skill.Skill;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Меню взаємодії з Ретузіком (Shift + ПКМ порожньою рукою або клавіша меню).
 * Вкладки: доручення, стан, навички, знання про світ, журнал пригод.
 * Дані приходять із сервера (StatusPayload) і оновлюються раз на секунду, поки меню відкрите.
 */
public class InteractionScreen extends Screen {
    private enum Tab { ORDERS, STATUS, SKILLS, KNOWLEDGE, JOURNAL }

    private static final int W = 330, H = 222;
    private static final Order[] ORDERS = {Order.COME, Order.FOLLOW, Order.STAY, Order.HOME, Order.EXPLORE,
            Order.GATHER_WOOD, Order.GATHER_ORE, Order.GUARD, Order.HUNT, Order.CRAFT, Order.REST, Order.FREE};

    private final RetuzikEntity cat;
    private Tab tab = Tab.ORDERS;
    private int left, top;
    private int refreshIn;
    private int scroll;

    public InteractionScreen(RetuzikEntity cat) {
        this(cat, 0);
    }

    /** tab — з якої вкладки відкрити (0 доручення, 1 стан, 2 навички, 3 знання, 4 журнал). */
    public InteractionScreen(RetuzikEntity cat, int tab) {
        super(cat.getName());
        this.cat = cat;
        this.tab = Tab.values()[Math.max(0, Math.min(Tab.values().length - 1, tab))];
    }

    @Override
    protected void init() {
        this.left = (this.width - W) / 2;
        this.top = (this.height - H) / 2;
        this.clearWidgets();
        int tx = this.left + 6;
        for (Tab t : Tab.values()) {
            Component label = Component.translatable("retuzik.ui.tab." + t.name().toLowerCase(Locale.ROOT));
            int w = this.font.width(label) + 12;
            Button b = Button.builder(label, btn -> {
                this.tab = t;
                this.scroll = 0;
                this.init();
            }).bounds(tx, this.top + 6, w, 18).build();
            b.active = this.tab != t;
            this.addRenderableWidget(b);
            tx += w + 2;
        }
        if (this.tab == Tab.ORDERS) {
            int bx = this.left + 8, by = this.top + 30;
            for (int i = 0; i < ORDERS.length; i++) {
                Order o = ORDERS[i];
                int col = i % 2, row = i / 2;
                this.addRenderableWidget(Button.builder(Component.translatable(o.langKey()), btn -> this.send(o))
                        .bounds(bx + col * 102, by + row * 22, 100, 20).build());
            }
            int y2 = by + 6 * 22 + 6;
            this.addRenderableWidget(Button.builder(Component.translatable("retuzik.ui.inventory"), btn -> {
                PacketDistributor.sendToServer(new CatActionPayload(this.cat.getId(), "inventory"));
            }).bounds(bx, y2, 100, 20).build());
            this.addRenderableWidget(Button.builder(Component.translatable("retuzik.ui.talk"), btn -> {
                PacketDistributor.sendToServer(new CatActionPayload(this.cat.getId(), "talk"));
            }).bounds(bx + 102, y2, 100, 20).build());
        }
        this.request();
    }

    private void send(Order o) {
        PacketDistributor.sendToServer(new OrderPayload(this.cat.getId(), o.key()));
    }

    private void request() {
        PacketDistributor.sendToServer(new CatActionPayload(this.cat.getId(), "status"));
        this.refreshIn = 20;
    }

    @Override
    public void tick() {
        if (!this.cat.isAlive() || this.minecraft == null || this.minecraft.player == null
                || this.cat.distanceToSqr(this.minecraft.player) > 24 * 24) {
            this.onClose();
            return;
        }
        if (--this.refreshIn <= 0) this.request();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        this.scroll = Math.max(0, this.scroll - (int) Math.signum(dy) * 3);
        return true;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        this.renderTransparentBackground(g);
        UiDraw.panel(g, this.left, this.top, W, H);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        CompoundTag d = StatusCache.get(this.cat.getId());
        boolean loaded = d.contains("hp");
        int x = this.left + 8, y = this.top + 30;
        if (!loaded) {
            g.drawString(this.font, Component.translatable("retuzik.ui.loading"), x, y, UiDraw.TEXT, false);
            return;
        }
        switch (this.tab) {
            case ORDERS -> this.renderOrders(g, d, mouseX, mouseY);
            case STATUS -> this.renderStatus(g, d, x, y);
            case SKILLS -> this.renderSkills(g, d, x, y, mouseX, mouseY);
            case KNOWLEDGE -> this.renderKnowledge(g, d, x, y);
            case JOURNAL -> this.renderJournal(g, d, x, y);
        }
    }

    // ------------------------------------------------------------ вкладки
    private void renderOrders(GuiGraphics g, CompoundTag d, int mouseX, int mouseY) {
        int px = this.left + 214, py = this.top + 30;
        UiDraw.inset(g, px, py, 108, 112);
        InventoryScreen.renderEntityInInventoryFollowsMouse(g, px + 1, py + 1, px + 107, py + 111, 44, 0.0625f,
                mouseX, mouseY, this.cat);
        int ty = py + 116;
        g.drawString(this.font, Component.translatable("retuzik.ui.mood",
                Component.translatable("retuzik.mood." + d.getString("expr"))), px, ty, UiDraw.TEXT, false);
        List<FormattedCharSequence> now = this.font.split(Component.translatable("retuzik.ui.now", d.getString("activity")), 108);
        for (int i = 0; i < Math.min(2, now.size()); i++) g.drawString(this.font, now.get(i), px, ty + 11 + i * 10, UiDraw.TEXT, false);
        Order o = Order.byKey(d.getString("order"));
        if (o != null && o != Order.FREE) {
            g.drawString(this.font, Component.translatable("retuzik.ui.order_now", Component.translatable(o.langKey())),
                    px, ty + 33, UiDraw.ACCENT, false);
        }
    }

    private void renderStatus(GuiGraphics g, CompoundTag d, int x, int y) {
        int w = 150;
        UiDraw.bar(g, this.font, x, y, w, Component.translatable("retuzik.ui.health"), d.getFloat("hp") / Math.max(1, d.getFloat("maxHp")), 0xFFD9443F);
        UiDraw.bar(g, this.font, x, y + 12, w, Component.translatable("retuzik.ui.satiety"), 1 - d.getFloat("hunger"), 0xFFC98B3B);
        UiDraw.bar(g, this.font, x, y + 24, w, Component.translatable("retuzik.ui.energy"), 1 - d.getFloat("fatigue"), 0xFF4F9CD9);
        UiDraw.bar(g, this.font, x, y + 36, w, Component.translatable("retuzik.ui.company"), 1 - d.getFloat("lonely"), 0xFFB26BD1);
        UiDraw.bar(g, this.font, x, y + 52, w, Component.translatable("retuzik.ui.trust"), d.getFloat("trust"), UiDraw.ACCENT);
        UiDraw.bar(g, this.font, x, y + 64, w, Component.translatable("retuzik.ui.attachment"), d.getFloat("attach"), 0xFFE07BA8);
        int ty = y + 82;
        g.drawString(this.font, Component.translatable("retuzik.ui.mood", Component.translatable("retuzik.mood." + d.getString("expr"))), x, ty, UiDraw.TEXT, false);
        g.drawString(this.font, Component.translatable("retuzik.ui.now", d.getString("activity")), x, ty + 11, UiDraw.TEXT, false);
        Component home = !d.getBoolean("home") ? Component.translatable("retuzik.ui.home_no")
                : d.contains("homeDist") ? Component.translatable("retuzik.ui.home_yes", d.getInt("homeDist"))
                : Component.translatable("retuzik.ui.home_far");
        g.drawString(this.font, home, x, ty + 22, UiDraw.TEXT, false);
        g.drawString(this.font, Component.translatable("retuzik.ui.armor", d.getInt("armor")).append("   ")
                .append(Component.translatable("retuzik.ui.kills", d.getInt("kills"))), x, ty + 33, UiDraw.TEXT, false);
        g.drawString(this.font, Component.translatable("retuzik.ui.stage",
                Component.translatable("retuzik.stage." + d.getInt("stage"))), x, ty + 44, UiDraw.TEXT, false);
        g.drawString(this.font, Component.translatable("retuzik.ui.day", d.getLong("day")), x, ty + 55, UiDraw.TEXT, false);

        int rx = x + 166;
        g.drawString(this.font, Component.translatable("retuzik.ui.traits"), rx, y, UiDraw.TEXT, false);
        CompoundTag tr = d.getCompound("traits");
        int i = 0;
        for (String k : List.of("courage", "curiosity", "sociability", "independence", "caution", "playfulness", "stubbornness", "patience")) {
            UiDraw.bar(g, this.font, rx, y + 12 + i * 12, 150, Component.translatable("retuzik.trait." + k), tr.getFloat(k), 0xFF8A8A8A);
            i++;
        }
    }

    private void renderSkills(GuiGraphics g, CompoundTag d, int x, int y, int mouseX, int mouseY) {
        ListTag sk = d.getList("skills", Tag.TAG_COMPOUND);
        Component hover = null;
        for (int i = 0; i < sk.size(); i++) {
            CompoundTag s = sk.getCompound(i);
            String k = s.getString("k");
            int ry = y + i * 22;
            MutableComponent name = Component.translatable("retuzik.skill." + k).append("  ")
                    .append(Component.translatable("retuzik.ui.level", s.getInt("lvl")));
            UiDraw.bar(g, this.font, x, ry, 310, name, s.getInt("lvl") >= 10 ? 1f : s.getFloat("prog"), UiDraw.ACCENT);
            List<FormattedCharSequence> desc = this.font.split(Component.translatable("retuzik.skill." + k + ".desc"), 310);
            if (!desc.isEmpty()) g.drawString(this.font, desc.get(0), x, ry + 10, 0xFF6A6A6A, false);
            if (mouseX >= x && mouseX < x + 310 && mouseY >= ry && mouseY < ry + 20) hover = Component.translatable("retuzik.skill." + k + ".desc");
        }
        if (hover != null) g.renderTooltip(this.font, this.font.split(hover, 220), mouseX, mouseY);
    }

    private void renderKnowledge(GuiGraphics g, CompoundTag d, int x, int y) {
        CompoundTag kn = d.getCompound("know");
        g.drawString(this.font, Component.translatable("retuzik.ui.known_total", d.getInt("knowTotal")), x, y, UiDraw.ACCENT, false);
        KnowledgeCategory[] cats = KnowledgeCategory.values();
        for (int i = 0; i < cats.length; i++) {
            int col = i % 3, row = i / 3;
            KnowledgeCategory c = cats[i];
            Component line = Component.translatable(c.langKey()).append(": " + kn.getInt(c.name()));
            g.drawString(this.font, line, x + col * 105, y + 14 + row * 11, UiDraw.TEXT, false);
        }
        int ry = y + 14 + 7 * 11 + 6;
        g.drawString(this.font, Component.translatable("retuzik.ui.recipes"), x, ry, UiDraw.TEXT, false);
        ListTag rec = d.getList("recipes", Tag.TAG_STRING);
        if (rec.isEmpty()) {
            g.drawString(this.font, Component.translatable("retuzik.ui.no_recipes"), x, ry + 11, 0xFF6A6A6A, false);
            return;
        }
        for (int i = 0; i < Math.min(rec.size(), 30); i++) {
            ResourceLocation id = ResourceLocation.tryParse(rec.getString(i));
            if (id == null) continue;
            var item = BuiltInRegistries.ITEM.get(id);
            int col = i % 15, row = i / 15;
            g.renderItem(item.getDefaultInstance(), x + col * 20, ry + 11 + row * 18);
        }
    }

    private void renderJournal(GuiGraphics g, CompoundTag d, int x, int y) {
        ListTag j = d.getList("journal", Tag.TAG_COMPOUND);
        if (j.isEmpty()) {
            g.drawString(this.font, Component.translatable("retuzik.ui.journal_empty"), x, y, UiDraw.TEXT, false);
            return;
        }
        List<FormattedCharSequence> lines = new ArrayList<>();
        for (int i = j.size() - 1; i >= 0; i--) {
            CompoundTag e = j.getCompound(i);
            MutableComponent c = Component.translatable("retuzik.ui.day", e.getLong("d")).append(": ")
                    .append(Component.translatable("retuzik.journal." + e.getString("t")));
            Component subj = subject(e.getString("t"), e.getString("s"));
            if (subj != null) c.append(" ").append(subj);
            lines.addAll(this.font.split(c, W - 20));
        }
        int maxLines = (H - 40) / 10;
        this.scroll = Math.min(this.scroll, Math.max(0, lines.size() - maxLines));
        for (int i = 0; i < maxLines && i + this.scroll < lines.size(); i++) {
            g.drawString(this.font, lines.get(i + this.scroll), x, y + i * 10, UiDraw.TEXT, false);
        }
    }

    /** Назва «предмета» запису журналу мовою гравця. */
    private static Component subject(String type, String s) {
        if (s == null || s.isEmpty()) return null;
        try {
            if (s.startsWith("item:")) return BuiltInRegistries.ITEM.get(ResourceLocation.parse(s.substring(5))).getDescription();
            if (s.startsWith("block:")) return BuiltInRegistries.BLOCK.get(ResourceLocation.parse(s.substring(6))).getName();
            if (s.startsWith("mob:")) return BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(s.substring(4))).getDescription();
            if (s.startsWith("recipe:")) return BuiltInRegistries.ITEM.get(ResourceLocation.parse(s.substring(7))).getDescription();
            switch (type) {
                case "visited_biome" -> {
                    return Names.biome(ResourceLocation.parse(s));
                }
                case "entered_dimension" -> {
                    return Names.dimension(ResourceLocation.parse(s));
                }
                case "found_structure" -> {
                    return Names.structure(ResourceLocation.parse(s));
                }
                case "killed_mob" -> {
                    return BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(s)).getDescription();
                }
                case "met_boss", "boss_defeated" -> {
                    return Component.translatable("retuzik.boss." + s);
                }
                case "learned_mechanic" -> {
                    return Component.translatable("retuzik.mech." + s);
                }
                case "skill_up" -> {
                    String[] p = s.split(":");
                    Skill sk = Skill.byKey(p[0]);
                    if (sk != null && p.length > 1) {
                        return Component.translatable("retuzik.skill." + sk.key()).append(" " + p[1]);
                    }
                    return null;
                }
                case "progress" -> {
                    return Component.translatable("retuzik.stage." + s);
                }
                case "fled", "saw_mob", "saw_animal", "hunted" -> {
                    String id = s.contains(".") ? s.replace('.', ':') : "minecraft:" + s;
                    return BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(id)).getDescription();
                }
                default -> {
                    return null;
                }
            }
        } catch (RuntimeException e) {
            return null;
        }
    }
}
