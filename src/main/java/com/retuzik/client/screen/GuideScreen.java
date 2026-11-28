package com.retuzik.client.screen;

import com.retuzik.order.Order;
import com.retuzik.skill.Skill;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Довідник (клавіша G): усе про мод — керування, потреби, сон, емоції, доручення, навички
 * з деревами, знання, плани, дім, бій, робота, звʼязки «що на що впливає», сумісність з модами
 * й налаштування. Текст — у мовних файлах (retuzik.guide.*), розділи «Доручення» й «Навички»
 * складаються автоматично з того, що є в коді, тож довідник не відстає від мода.
 */
public class GuideScreen extends Screen {
    private record Section(String key, Item icon, int color) {}

    private static final List<Section> SECTIONS = List.of(
            new Section("basics", Items.STRING, 0xFF8CE06A),
            new Section("controls", Items.LEVER, 0xFF4FC3F7),
            new Section("needs", Items.BREAD, 0xFFFFA43B),
            new Section("sleep", Items.WHITE_WOOL, 0xFFE8ECF4),
            new Section("emotions", Items.POPPY, 0xFFFF7FBF),
            new Section("orders", Items.LEAD, 0xFF45C7B8),
            new Section("skills", Items.EXPERIENCE_BOTTLE, 0xFFFFC857),
            new Section("knowledge", Items.BOOK, 0xFF9B7BFF),
            new Section("plans", Items.MAP, 0xFF6EDC8C),
            new Section("home", Items.RED_BED, 0xFF7986CB),
            new Section("danger", Items.IRON_SWORD, 0xFFFF5A5A),
            new Section("work", Items.IRON_PICKAXE, 0xFFB5793A),
            new Section("links", Items.CHAIN, 0xFFB0BEC5),
            new Section("mods", Items.COMMAND_BLOCK, 0xFFAB47BC),
            new Section("settings", Items.COMPARATOR, 0xFF90A4AE));

    private static final int W = 420, H = 236, LIST_W = 118;

    private int left, top;
    private int selected;
    private float scroll, scrollTarget;
    private float listScroll;
    private long openedAt = Util.getMillis(), changedAt = Util.getMillis();
    private long lastFrame = Util.getMillis();
    private List<Line> lines = List.of();
    private int linesFor = -1;

    private record Line(FormattedCharSequence text, int color, int indent, boolean heading, ItemStack icon) {}

    public GuideScreen() {
        this(0);
    }

    public GuideScreen(int section) {
        super(Component.translatable("retuzik.guide.title"));
        this.selected = Mth.clamp(section, 0, SECTIONS.size() - 1);
    }

    @Override
    protected void init() {
        this.left = (this.width - W) / 2;
        this.top = (this.height - H) / 2;
        this.linesFor = -1;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        this.renderTransparentBackground(g);
    }

    private void select(int i) {
        if (i == this.selected || i < 0 || i >= SECTIONS.size()) return;
        this.selected = i;
        this.scroll = this.scrollTarget = 0;
        this.changedAt = Util.getMillis();
        this.linesFor = -1;
        if (this.minecraft != null) this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.0f));
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        for (int i = 0; i < SECTIONS.size(); i++) {
            int y = this.top + 30 + i * 13 - (int) this.listScroll;
            if (mx >= this.left + 4 && mx < this.left + LIST_W && my >= y && my < y + 12 && my > this.top + 26) {
                this.select(i);
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (mx < this.left + LIST_W) {
            this.listScroll = Mth.clamp(this.listScroll - (float) dy * 13, 0, Math.max(0, SECTIONS.size() * 13 - (H - 34)));
        } else {
            this.scrollTarget = Math.max(0, this.scrollTarget - (float) dy * 22);
        }
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_DOWN || key == GLFW.GLFW_KEY_S) {
            this.select(this.selected + 1);
            return true;
        }
        if (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_W) {
            this.select(this.selected - 1);
            return true;
        }
        if (key == GLFW.GLFW_KEY_PAGE_DOWN) {
            this.scrollTarget += H - 60;
            return true;
        }
        if (key == GLFW.GLFW_KEY_PAGE_UP) {
            this.scrollTarget = Math.max(0, this.scrollTarget - (H - 60));
            return true;
        }
        if (this.minecraft != null && com.retuzik.client.RetuzikClient.GUIDE_KEY.matches(key, scan)) {
            this.onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    // ------------------------------------------------------------ текст розділу
    private void build(int width) {
        List<Line> out = new ArrayList<>();
        Section s = SECTIONS.get(this.selected);
        String body = I18n.get("retuzik.guide." + s.key + ".body");
        for (String raw : body.split("\n")) this.addRaw(out, raw, s.color, width);
        if (s.key.equals("orders")) {
            for (Order o : Order.values()) {
                ItemStack icon = ItemStack.EMPTY;
                out.add(new Line(Component.translatable(o.langKey()).getVisualOrderText(), 0xFF45C7B8, 0, true, icon));
                for (FormattedCharSequence l : this.font.split(Component.translatable(o.langKey() + ".desc"), width - 10)) {
                    out.add(new Line(l, UiDraw.FG, 8, false, ItemStack.EMPTY));
                }
            }
        }
        if (s.key.equals("skills")) {
            for (Skill.Section sec : Skill.Section.values()) {
                out.add(new Line(Component.empty().getVisualOrderText(), 0, 0, false, ItemStack.EMPTY));
                out.add(new Line(Component.translatable(sec.langKey()).withStyle(st -> st.withBold(true)).getVisualOrderText(),
                        0xFF000000 | sec.color, 0, true, ItemStack.EMPTY));
                for (Skill sk : Skill.values()) {
                    if (sk.section != sec) continue;
                    int col = 0xFF000000 | sk.color;
                    out.add(new Line(Component.translatable(sk.langKey()).getVisualOrderText(), col, 4, true, new ItemStack(item(sk.icon))));
                    this.wrap(out, Component.translatable(sk.langKey() + ".desc"), UiDraw.FG, 12, width);
                    this.wrap(out, Component.translatable("retuzik.ui.train_label").append(" ")
                            .append(Component.translatable(sk.langKey() + ".train")), 0xFF9FE6B0, 12, width);
                    this.wrap(out, Component.translatable("retuzik.ui.per_level_label").append(" ")
                            .append(Component.translatable(sk.langKey() + ".per_level")), 0xFFFFE08A, 12, width);
                    for (Skill.Perk p : sk.perks) {
                        MutableComponent c = Component.literal("• ").append(Component.translatable("retuzik.ui.lvl_short", p.level()))
                                .append(" ").append(Component.translatable("retuzik.perk." + sk.key() + "." + p.key()).withColor(sk.color))
                                .append(" — ").append(Component.translatable("retuzik.perk." + sk.key() + "." + p.key() + ".desc"));
                        this.wrap(out, c, 0xFFC9D1E0, 16, width);
                    }
                }
            }
        }
        this.lines = out;
        this.linesFor = this.selected;
    }

    private void addRaw(List<Line> out, String raw, int color, int width) {
        if (raw.startsWith("# ")) {
            out.add(new Line(Component.empty().getVisualOrderText(), 0, 0, false, ItemStack.EMPTY));
            out.add(new Line(Component.literal(raw.substring(2)).withStyle(st -> st.withBold(true)).getVisualOrderText(), color, 0, true, ItemStack.EMPTY));
        } else if (raw.startsWith("- ")) {
            List<FormattedCharSequence> w = this.font.split(Component.literal("• " + raw.substring(2)), width - 10);
            for (int i = 0; i < w.size(); i++) out.add(new Line(w.get(i), UiDraw.FG, i == 0 ? 4 : 11, false, ItemStack.EMPTY));
        } else if (raw.isBlank()) {
            out.add(new Line(Component.empty().getVisualOrderText(), 0, 0, false, ItemStack.EMPTY));
        } else {
            this.wrap(out, Component.literal(raw), 0xFFD7DDEA, 0, width);
        }
    }

    private void wrap(List<Line> out, Component c, int color, int indent, int width) {
        for (FormattedCharSequence l : this.font.split(c, width - indent)) out.add(new Line(l, color, indent, false, ItemStack.EMPTY));
    }

    private static Item item(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id.contains(":") ? id : "minecraft:" + id);
        return rl == null ? Items.BARRIER : BuiltInRegistries.ITEM.get(rl);
    }

    // ------------------------------------------------------------ малювання
    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        long now = Util.getMillis();
        float dt = Math.min(0.1f, (now - this.lastFrame) / 1000f);
        this.lastFrame = now;
        this.renderBackground(g, mx, my, pt);
        Section sec = SECTIONS.get(this.selected);
        float open = UiDraw.easeOutBack(Math.min(1f, (now - this.openedAt) / 260f));
        int cx = this.left + W / 2, cy = this.top + H / 2;
        g.pose().pushPose();
        g.pose().translate(cx, cy + (1 - open) * 12, 0);
        float sc = 0.9f + 0.1f * open;
        g.pose().scale(sc, sc, 1);
        g.pose().translate(-cx, -cy, 0);

        UiDraw.window(g, this.left, this.top, W, H, sec.color);
        // заголовок
        UiDraw.hgradient(g, this.left + 1, this.top + 1, W - 2, 22, UiDraw.alpha(sec.color, 0.35f), UiDraw.alpha(sec.color, 0.04f));
        UiDraw.item(g, new ItemStack(Items.KNOWLEDGE_BOOK), this.left + 5, this.top + 4, 1f);
        g.drawString(this.font, this.title, this.left + 25, this.top + 8, 0xFFFFFFFF, true);
        Component hint = Component.translatable("retuzik.guide.hint");
        g.drawString(this.font, hint, this.left + W - 8 - this.font.width(hint), this.top + 8, UiDraw.DIM, false);
        g.fill(this.left + 1, this.top + 23, this.left + W - 1, this.top + 24, UiDraw.alpha(sec.color, 0.6f));

        // список розділів
        g.fill(this.left + 1, this.top + 24, this.left + LIST_W, this.top + H - 1, 0xFF10131A);
        g.enableScissor(this.left + 1, this.top + 25, this.left + LIST_W, this.top + H - 2);
        for (int i = 0; i < SECTIONS.size(); i++) {
            Section s = SECTIONS.get(i);
            int y = this.top + 30 + i * 13 - (int) this.listScroll;
            boolean hover = mx >= this.left + 4 && mx < this.left + LIST_W && my >= y && my < y + 12;
            if (i == this.selected) {
                UiDraw.round(g, this.left + 3, y - 1, LIST_W - 6, 13, UiDraw.alpha(s.color, 0.3f));
                g.fill(this.left + 1, y, this.left + 3, y + 11, s.color);
            } else if (hover) {
                UiDraw.round(g, this.left + 3, y - 1, LIST_W - 6, 13, UiDraw.alpha(s.color, 0.12f));
            }
            UiDraw.item(g, new ItemStack(s.icon), this.left + 5, y - 1, 0.75f);
            g.drawString(this.font, UiDraw.fit(this.font, Component.translatable("retuzik.guide." + s.key + ".title"), LIST_W - 26),
                    this.left + 19, y + 2, i == this.selected ? 0xFFFFFFFF : UiDraw.lighten(s.color, 0.3f), false);
        }
        g.disableScissor();

        // текст
        int tx = this.left + LIST_W + 8, ty = this.top + 28, tw = W - LIST_W - 16, th = H - 34;
        if (this.linesFor != this.selected) this.build(tw);
        int total = this.lines.size() * 10 + 4;
        this.scrollTarget = Mth.clamp(this.scrollTarget, 0, Math.max(0, total - th));
        this.scroll += (this.scrollTarget - this.scroll) * Math.min(1f, dt * 12f);
        float appear = UiDraw.easeOut(Math.min(1f, (now - this.changedAt) / 220f));
        g.enableScissor(tx - 2, ty, tx + tw + 2, ty + th);
        int y = ty - (int) this.scroll + (int) ((1 - appear) * 8);
        for (Line l : this.lines) {
            if (y > ty - 12 && y < ty + th) {
                int x = tx + l.indent;
                if (!l.icon.isEmpty()) {
                    UiDraw.item(g, l.icon, x, y - 2, 0.6875f);
                    x += 13;
                }
                if (l.heading) g.drawString(this.font, l.text, x, y, l.color, true);
                else g.drawString(this.font, l.text, x, y, l.color, false);
            }
            y += 10;
        }
        g.disableScissor();
        if (this.scroll > 1) g.fillGradient(tx - 2, ty, tx + tw + 2, ty + 8, 0xCC161A23, 0x00161A23);
        if (this.scroll < total - th - 1) g.fillGradient(tx - 2, ty + th - 8, tx + tw + 2, ty + th, 0x00161A23, 0xCC161A23);
        // смужка прокрутки
        if (total > th) {
            int bh = Math.max(12, th * th / total);
            int by = ty + (int) ((th - bh) * (this.scroll / Math.max(1, total - th)));
            g.fill(this.left + W - 5, ty, this.left + W - 3, ty + th, 0x33FFFFFF);
            g.fill(this.left + W - 5, by, this.left + W - 3, by + bh, UiDraw.alpha(sec.color, 0.9f));
        }
        if (open < 1f) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 450);
            g.fill(this.left - 2, this.top - 2, this.left + W + 2, this.top + H + 2, UiDraw.withAlpha(0x0A0C12, (int) ((1 - open) * 255)));
            g.pose().popPose();
        }
        g.pose().popPose();
    }
}
