package com.retuzik.client.screen;

import com.retuzik.entity.RetuzikEntity;
import com.retuzik.knowledge.KnowledgeCategory;
import com.retuzik.knowledge.Names;
import com.retuzik.network.CatActionPayload;
import com.retuzik.network.OrderPayload;
import com.retuzik.network.StatusCache;
import com.retuzik.order.Order;
import com.retuzik.skill.Skill;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Меню Ретузіка (Shift + ПКМ або клавіша R). Темне вікно з кольоровими розділами й анімаціями:
 * доручення по групах, стан, навички з деревами вмінь, знання, інвентар, журнал-таймлайн.
 * Усе малюється вручну (без ванільних кнопок), дані оновлюються з сервера раз на секунду.
 */
public class InteractionScreen extends Screen {
    private enum Tab {
        ORDERS(0xFF4FC3F7, Items.LEAD), STATUS(0xFFFF6F91, Items.GOLDEN_APPLE), SKILLS(0xFFFFC857, Items.EXPERIENCE_BOTTLE),
        KNOWLEDGE(0xFF9B7BFF, Items.BOOK), INVENTORY(0xFFF29E4C, Items.CHEST), JOURNAL(0xFF6EDC8C, Items.MAP),
        SETTINGS(0xFF90A4AE, Items.COMPARATOR);

        final int color;
        final ItemStack icon;

        Tab(int color, Item icon) {
            this.color = color;
            this.icon = new ItemStack(icon);
        }

        String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** Групи доручень у вкладці «Доручення». */
    private enum Group {
        MOVE(0xFF45C7B8, Order.COME, Order.FOLLOW, Order.STAY, Order.HOME, Order.EXPLORE, Order.WALK, Order.SCOUT),
        WORK(0xFFF2B33D, Order.GATHER_WOOD, Order.GATHER_ORE, Order.GATHER_STONE, Order.GATHER_FOOD, Order.FISH, Order.HUNT, Order.CRAFT),
        BUILD(0xFFB98CFF, Order.BUILD_WALL, Order.BUILD_SHELTER, Order.DEPOSIT),
        DEFEND(0xFFFF5A5A, Order.GUARD, Order.GUARD_HOME),
        CARE(0xFFFF7FBF, Order.GIVE_FOOD, Order.GIVE_ALL, Order.REST, Order.SLEEP, Order.QUIET, Order.SPEAK, Order.FREE);

        final int color;
        final Order[] orders;

        Group(int color, Order... orders) {
            this.color = color;
            this.orders = orders;
        }
    }

    private static final Map<Order, ItemStack> ORDER_ICONS = new EnumMap<>(Order.class);
    private static final Map<String, Integer> MOOD_COLORS = new HashMap<>();
    private static final Map<KnowledgeCategory, Object[]> KNOW_STYLE = new EnumMap<>(KnowledgeCategory.class);

    static {
        Object[][] o = {
                {Order.COME, Items.BELL}, {Order.FOLLOW, Items.LEAD}, {Order.STAY, Items.ARMOR_STAND}, {Order.HOME, Items.RED_BED},
                {Order.EXPLORE, Items.COMPASS}, {Order.SCOUT, Items.SPYGLASS}, {Order.GUARD, Items.IRON_SWORD}, {Order.GUARD_HOME, Items.SHIELD},
                {Order.GATHER_WOOD, Items.IRON_AXE}, {Order.GATHER_ORE, Items.IRON_PICKAXE}, {Order.GATHER_FOOD, Items.SWEET_BERRIES},
                {Order.FISH, Items.COD}, {Order.HUNT, Items.BEEF}, {Order.CRAFT, Items.CRAFTING_TABLE}, {Order.DEPOSIT, Items.CHEST},
                {Order.GIVE_FOOD, Items.BREAD}, {Order.GIVE_ALL, Items.BUNDLE}, {Order.REST, Items.CAMPFIRE}, {Order.GATHER_STONE, Items.STONE_PICKAXE}, {Order.WALK, Items.OAK_SAPLING},
                {Order.BUILD_WALL, Items.COBBLESTONE_WALL}, {Order.BUILD_SHELTER, Items.OAK_DOOR}, {Order.SLEEP, Items.WHITE_BED},
                {Order.QUIET, Items.WHITE_WOOL}, {Order.SPEAK, Items.NOTE_BLOCK}, {Order.FREE, Items.FEATHER}};
        for (Object[] e : o) ORDER_ICONS.put((Order) e[0], new ItemStack((Item) e[1]));

        Object[][] m = {{"neutral", 0xFF9AA5B1}, {"cute", 0xFFFF9EC7}, {"happy", 0xFFFFD166}, {"calm", 0xFF7FD1B9},
                {"curious", 0xFF6EC6FF}, {"scared", 0xFFB39DDB}, {"angry", 0xFFFF5A5A}, {"sad", 0xFF6C8EBF},
                {"tired", 0xFF8D99AE}, {"surprised", 0xFFFFB347}, {"annoyed", 0xFFE07A5F}, {"sleeping", 0xFF7986CB},
                {"hurt", 0xFFFF3B3B}, {"love", 0xFFFF6FAE}, {"offended", 0xFFC27BA0}, {"excited", 0xFFFFE066}};
        for (Object[] e : m) MOOD_COLORS.put((String) e[0], (Integer) e[1]);

        Object[][] k = {
                {KnowledgeCategory.ITEMS, Items.STICK, 0xFFB0BEC5, 120}, {KnowledgeCategory.BLOCKS, Items.GRASS_BLOCK, 0xFF8BC34A, 120},
                {KnowledgeCategory.MOBS, Items.EGG, 0xFFFFB74D, 40}, {KnowledgeCategory.BIOMES, Items.OAK_SAPLING, 0xFF66BB6A, 30},
                {KnowledgeCategory.DIMENSIONS, Items.ENDER_EYE, 0xFFAB47BC, 3}, {KnowledgeCategory.STRUCTURES, Items.STONE_BRICKS, 0xFF90A4AE, 12},
                {KnowledgeCategory.RECIPES, Items.CRAFTING_TABLE, 0xFFF2B33D, 60}, {KnowledgeCategory.TOOLS, Items.IRON_PICKAXE, 0xFF78909C, 20},
                {KnowledgeCategory.WEAPONS, Items.IRON_SWORD, 0xFFEF5350, 12}, {KnowledgeCategory.ARMOR, Items.IRON_CHESTPLATE, 0xFF9FA8DA, 16},
                {KnowledgeCategory.FOOD, Items.BREAD, 0xFFFFA726, 30}, {KnowledgeCategory.POTIONS, Items.BREWING_STAND, 0xFFEC407A, 15},
                {KnowledgeCategory.ENCHANTMENTS, Items.ENCHANTING_TABLE, 0xFF7E57C2, 10}, {KnowledgeCategory.RESOURCES, Items.DIAMOND, 0xFF4DD0E1, 25},
                {KnowledgeCategory.MECHANICS, Items.REDSTONE, 0xFFE53935, 15}, {KnowledgeCategory.DANGERS, Items.TNT, 0xFFFF7043, 25},
                {KnowledgeCategory.BOSSES, Items.DRAGON_HEAD, 0xFF8E24AA, 4}, {KnowledgeCategory.TRANSPORT, Items.MINECART, 0xFF8D6E63, 6},
                {KnowledgeCategory.FARMING, Items.WHEAT, 0xFFD4E157, 12}, {KnowledgeCategory.TRADE, Items.EMERALD, 0xFF43A047, 5},
                {KnowledgeCategory.EXPLORATION, Items.FILLED_MAP, 0xFF26A69A, 40}};
        for (Object[] e : k) KNOW_STYLE.put((KnowledgeCategory) e[0], new Object[]{new ItemStack((Item) e[1]), e[2], e[3]});
    }

    private static final int W = 410, H = 230, RAIL_W = 26;
    private static final int BTN_H = 13, BTN_STEP = 15;
    /** Кнопки-дії під списком «Робота»: поговорити, плани, вибачитися, рюкзак. */
    private static final String[] ACTIONS = {"talk", "plans", "apologize", "inventory"};

    private final RetuzikEntity cat;
    private Tab tab;
    private int left, top;
    private int refreshIn;
    private final long openedAt = Util.getMillis();
    private long tabAt = Util.getMillis();
    private float railY = -1;
    private long lastFrame = Util.getMillis();
    private float dt;

    // стан окремих вкладок
    private Skill selectedSkill = Skill.SURVIVAL;
    private float skillScroll, skillScrollTarget;
    private float journalScroll, journalScrollTarget;
    private float knowScroll, knowScrollTarget;
    private int knowMode; // 0 категорії, 1 рецепти, 2 відкриття
    private Order flashOrder;
    private long flashAt;
    private final Map<String, Float> anim = new HashMap<>();

    // кеш розібраних предметів інвентаря
    private CompoundTag parsedFrom;
    private final ItemStack[] backpack = new ItemStack[16];
    private final Map<EquipmentSlot, ItemStack> equipment = new EnumMap<>(EquipmentSlot.class);

    // підказка, яку покажемо поверх усього
    private List<FormattedCharSequence> tooltip;
    private ItemStack tooltipStack = ItemStack.EMPTY;

    public InteractionScreen(RetuzikEntity cat) {
        this(cat, 0);
    }

    /** tab — з якої вкладки відкрити (0 доручення, 1 стан, 2 навички, 3 знання, 4 журнал, 5 інвентар). */
    public InteractionScreen(RetuzikEntity cat, int tab) {
        super(cat.getName());
        this.cat = cat;
        int[] map = {0, 1, 2, 3, 5, 4, 6};
        Tab[] tabs = Tab.values();
        this.tab = tabs[map[Mth.clamp(tab, 0, 6)]];
    }

    @Override
    protected void init() {
        this.left = (this.width - W) / 2;
        this.top = (this.height - H) / 2;
        this.request();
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

    private void click() {
        if (this.minecraft != null) this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
    }

    private void switchTab(Tab t) {
        if (t == this.tab) return;
        this.tab = t;
        this.tabAt = Util.getMillis();
        this.click();
    }

    /** Плавне значення для анімацій (наведення, смужки). */
    private float smooth(String key, float target, float speed) {
        float cur = this.anim.getOrDefault(key, target);
        cur += (target - cur) * Math.min(1f, this.dt * speed);
        this.anim.put(key, cur);
        return cur;
    }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    /** Що він зараз робить — мовою гравця. */
    private static Component activity(CompoundTag d) {
        String id = d.getString("act");
        if (id.isEmpty()) return Component.literal(d.getString("activity"));
        return Component.translatableWithFallback("retuzik.activity." + id, d.getString("activity"));
    }

    private int moodColor(String expr) {
        return MOOD_COLORS.getOrDefault(expr, 0xFF9AA5B1);
    }

    // ================================================================= ввід
    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (Util.getMillis() - this.openedAt < 120) return true;
        // вкладки
        Tab[] tabs = Tab.values();
        for (int i = 0; i < tabs.length; i++) {
            if (in(mx, my, this.left + 3, this.top + 26 + i * 28, RAIL_W - 6, 24)) {
                this.switchTab(tabs[i]);
                return true;
            }
        }
        CompoundTag d = StatusCache.get(this.cat.getId());
        int cx = this.left + RAIL_W + 8, cy = this.top + 28;
        switch (this.tab) {
            case ORDERS -> {
                for (OrderButton b : this.orderButtons(cx, cy)) {
                    if (in(mx, my, b.x, b.y, b.w, BTN_H)) {
                        PacketDistributor.sendToServer(new OrderPayload(this.cat.getId(), b.order.key()));
                        this.flashOrder = b.order;
                        this.flashAt = Util.getMillis();
                        this.click();
                        this.refreshIn = 4;
                        return true;
                    }
                }
                int col = (W - RAIL_W - 16 - 8) / 3;
                int bx = cx + col + 4, by = cy + 12 + Group.WORK.orders.length * BTN_STEP + 6;
                for (int i = 0; i < ACTIONS.length; i++) {
                    if (in(mx, my, bx, by + i * 17, col, 15)) {
                        PacketDistributor.sendToServer(new CatActionPayload(this.cat.getId(), ACTIONS[i]));
                        this.flashAt = Util.getMillis();
                        this.flashOrder = null;
                        this.click();
                        this.refreshIn = 6;
                        return true;
                    }
                }
            }
            case SKILLS -> {
                int y = cy - (int) this.skillScroll;
                for (Skill.Section sec : Skill.Section.values()) {
                    y += 11;
                    for (Skill s : Skill.values()) {
                        if (s.section != sec) continue;
                        if (my >= cy && my < cy + 196 && in(mx, my, cx, y, 128, 14)) {
                            if (this.selectedSkill != s) {
                                this.selectedSkill = s;
                                this.anim.remove("skill_xp");
                                this.anim.put("skill_sel", 0f);
                                this.click();
                            }
                            return true;
                        }
                        y += 15;
                    }
                }
            }
            case KNOWLEDGE -> {
                int px = cx + W - RAIL_W - 16 - 3 * 64;
                for (int i = 0; i < 3; i++) {
                    if (in(mx, my, px + i * 64, cy - 1, 62, 13)) {
                        if (this.knowMode != i) {
                            this.knowMode = i;
                            this.knowScroll = this.knowScrollTarget = 0;
                            this.tabAt = Util.getMillis();
                            this.click();
                        }
                        return true;
                    }
                }
            }
            case INVENTORY -> {
                int bx = cx + 112, by = cy + 140;
                if (in(mx, my, bx, by, 112, 15)) {
                    PacketDistributor.sendToServer(new CatActionPayload(this.cat.getId(), "inventory"));
                    this.click();
                    return true;
                }
                if (in(mx, my, bx + 116, by, 58, 15)) {
                    PacketDistributor.sendToServer(new CatActionPayload(this.cat.getId(), "sort"));
                    this.tabAt = Util.getMillis();
                    this.click();
                    return true;
                }
            }
            case SETTINGS -> {
                if (this.clickSettings(d, mx, my, cx, cy)) return true;
            }
            default -> {
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        float step = (float) -dy * 24;
        switch (this.tab) {
            case SKILLS -> this.skillScrollTarget = Math.max(0, this.skillScrollTarget + step);
            case JOURNAL -> this.journalScrollTarget = Math.max(0, this.journalScrollTarget + step);
            case KNOWLEDGE -> this.knowScrollTarget = Math.max(0, this.knowScrollTarget + step);
            default -> {
            }
        }
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_7) {
            this.switchTab(Tab.values()[key - GLFW.GLFW_KEY_1]);
            return true;
        }
        if (key == GLFW.GLFW_KEY_TAB) {
            Tab[] t = Tab.values();
            this.switchTab(t[(this.tab.ordinal() + ((mods & GLFW.GLFW_MOD_SHIFT) != 0 ? t.length - 1 : 1)) % t.length]);
            return true;
        }
        if (this.minecraft != null && this.minecraft.options.keyInventory.matches(key, scan)) {
            this.onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    // ================================================================= малювання
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        this.renderTransparentBackground(g);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        long now = Util.getMillis();
        this.dt = Math.min(0.1f, (now - this.lastFrame) / 1000f);
        this.lastFrame = now;
        this.tooltip = null;
        this.tooltipStack = ItemStack.EMPTY;
        this.renderBackground(g, mouseX, mouseY, partial);

        CompoundTag d = StatusCache.get(this.cat.getId());
        String expr = d.contains("expr") ? d.getString("expr") : this.cat.getExpression().key();
        int mood = moodColor(expr);
        int accent = UiDraw.mix(this.tab.color, mood, 0.35f);

        // анімація відкриття: вікно «випливає» й трохи збільшується
        float open = UiDraw.easeOutBack(Math.min(1f, (now - this.openedAt) / 260f));
        float sc = 0.9f + 0.1f * open;
        int ccx = this.left + W / 2, ccy = this.top + H / 2;
        g.pose().pushPose();
        g.pose().translate(ccx, ccy + (1 - open) * 12, 0);
        g.pose().scale(sc, sc, 1);
        g.pose().translate(-ccx, -ccy, 0);

        UiDraw.window(g, this.left, this.top, W, H, UiDraw.alpha(accent, 0.85f));
        this.renderRail(g, mouseX, mouseY, now);
        this.renderHeader(g, d, expr, mood, now);

        int cx = this.left + RAIL_W + 8, cy = this.top + 28;
        float t = UiDraw.easeOut(Math.min(1f, (now - this.tabAt) / 220f));
        g.pose().pushPose();
        g.pose().translate((1 - t) * 14, 0, 0);
        if (!d.contains("hp")) {
            g.drawString(this.font, Component.translatable("retuzik.ui.loading"), cx, cy + 4, UiDraw.DIM, false);
        } else {
            switch (this.tab) {
                case ORDERS -> this.renderOrders(g, d, cx, cy, mouseX, mouseY, now);
                case STATUS -> this.renderStatus(g, d, cx, cy, mouseX, mouseY, now);
                case SKILLS -> this.renderSkills(g, d, cx, cy, mouseX, mouseY, now);
                case KNOWLEDGE -> this.renderKnowledge(g, d, cx, cy, mouseX, mouseY, now);
                case INVENTORY -> this.renderInventory(g, d, cx, cy, mouseX, mouseY, now);
                case JOURNAL -> this.renderJournal(g, d, cx, cy, mouseX, mouseY, now);
                case SETTINGS -> this.renderSettings(g, d, cx, cy, mouseX, mouseY, now);
            }
        }
        g.pose().popPose();
        // плавна поява нової вкладки — напівпрозорий шар фону поверх, що зникає
        if (t < 1f) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 400);
            g.fill(this.left + RAIL_W + 2, this.top + 24, this.left + W - 2, this.top + H - 2, UiDraw.alpha(UiDraw.BG, 1 - t));
            g.pose().popPose();
        }
        if (open < 1f) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 450);
            g.fill(this.left - 2, this.top - 2, this.left + W + 2, this.top + H + 2, UiDraw.withAlpha(0x0A0C12, (int) ((1 - Math.min(1, open)) * 255)));
            g.pose().popPose();
        }
        g.pose().popPose();

        if (open >= 1f) {
            if (!this.tooltipStack.isEmpty()) g.renderTooltip(this.font, this.tooltipStack, mouseX, mouseY);
            else if (this.tooltip != null) g.renderTooltip(this.font, this.tooltip, mouseX, mouseY);
        }
    }

    private void renderRail(GuiGraphics g, int mouseX, int mouseY, long now) {
        int x = this.left + 1, y = this.top + 1;
        g.fillGradient(x, y, x + RAIL_W, this.top + H - 1, 0xFF121620, 0xFF0C0F15);
        g.fill(x + RAIL_W, y, x + RAIL_W + 1, this.top + H - 1, UiDraw.LINE);
        // лапка-логотип
        UiDraw.item(g, new ItemStack(Items.STRING), x + 5, y + 4, 1f);
        Tab[] tabs = Tab.values();
        float targetY = this.top + 26 + this.tab.ordinal() * 28;
        if (this.railY < 0) this.railY = targetY;
        this.railY += (targetY - this.railY) * Math.min(1f, this.dt * 14f);
        // ковзна позначка вибраної вкладки
        UiDraw.round(g, this.left + 3, (int) this.railY, RAIL_W - 4, 24, UiDraw.alpha(this.tab.color, 0.25f));
        g.fill(this.left + 1, (int) this.railY + 3, this.left + 3, (int) this.railY + 21, this.tab.color);
        for (int i = 0; i < tabs.length; i++) {
            Tab t = tabs[i];
            int ty = this.top + 26 + i * 28;
            boolean hover = in(mouseX, mouseY, this.left + 3, ty, RAIL_W - 6, 24);
            float h = this.smooth("tab" + i, hover ? 1f : 0f, 12f);
            if (h > 0.02f && t != this.tab) UiDraw.round(g, this.left + 3, ty, RAIL_W - 4, 24, UiDraw.alpha(t.color, 0.15f * h));
            float bob = t == this.tab ? Mth.sin(now / 300f) * 1.2f : -h * 1.5f;
            g.pose().pushPose();
            g.pose().translate(0, bob, 0);
            UiDraw.item(g, t.icon, this.left + 6, ty + 4, 1f);
            g.pose().popPose();
            if (hover) {
                this.tooltip = List.of(Component.translatable("retuzik.ui.tab." + t.key()).withColor(t.color & 0xFFFFFF).getVisualOrderText(),
                        Component.literal("[" + (i + 1) + "]").withColor(0x8D96AB).getVisualOrderText());
            }
        }
    }

    private void renderHeader(GuiGraphics g, CompoundTag d, String expr, int mood, long now) {
        int x = this.left + RAIL_W + 2, y = this.top + 1, w = W - RAIL_W - 3;
        UiDraw.hgradient(g, x, y, w, 22, UiDraw.alpha(mood, 0.35f), UiDraw.alpha(this.tab.color, 0.08f));
        g.fill(x, y + 22, x + w, y + 23, UiDraw.alpha(this.tab.color, 0.6f));
        // імʼя з легким «диханням»
        float pulse = 0.5f + 0.5f * Mth.sin(now / 500f);
        g.drawString(this.font, this.title, x + 6, y + 7, UiDraw.mix(0xFFFFFFFF, UiDraw.lighten(mood, 0.4f), pulse * 0.4f), true);
        int nx = x + 10 + this.font.width(this.title);
        Component moodText = Component.translatable("retuzik.mood." + expr);
        nx += UiDraw.chip(g, this.font, moodText, nx, y + 5, mood) + 4;
        if (d.getBoolean("muted")) nx += UiDraw.chip(g, this.font, Component.translatable("retuzik.ui.muted"), nx, y + 5, 0xFF8D96AB) + 4;
        Component tabName = Component.translatable("retuzik.ui.tab." + this.tab.key());
        int tw = this.font.width(tabName);
        g.drawString(this.font, tabName, x + w - tw - 8, y + 7, this.tab.color, false);
        // чому щось не виходить (останні 2 хв)
        if (d.contains("fail")) {
            Component fc = Component.translatable("retuzik.fail." + d.getString("fail"));
            float pulse2 = 0.6f + 0.4f * Mth.sin(now / 250f);
            int fw = this.font.width(fc) + 8;
            if (nx + fw < x + w - tw - 16) {
                UiDraw.card(g, nx, y + 5, fw, 12, UiDraw.alpha(0xFFFF6B6B, 0.25f), UiDraw.alpha(0xFFFF6B6B, pulse2));
                g.drawString(this.font, fc, nx + 4, y + 7, 0xFFFFC2C2, false);
                nx += fw + 4;
            }
        }
        // що він зараз робить
        if (d.contains("activity")) {
            int room = x + w - tw - 16 - nx;
            if (room > 30) {
                g.drawString(this.font, UiDraw.fit(this.font, Component.translatable("retuzik.ui.now", activity(d)), room),
                        nx, y + 7, UiDraw.DIM, false);
            }
        }
    }

    // ================================================================= ДОРУЧЕННЯ
    private record OrderButton(Order order, Group group, int x, int y, int w) {}

    private List<OrderButton> orderButtons(int cx, int cy) {
        List<OrderButton> list = new ArrayList<>();
        int col = (W - RAIL_W - 16 - 8) / 3;
        int[] colX = {cx, cx + col + 4, cx + 2 * (col + 4)};
        int[] colY = {cy, cy, cy};
        Group[] place = {Group.MOVE, Group.WORK, Group.CARE, Group.DEFEND, Group.BUILD};
        int[] placeCol = {0, 1, 2, 0, 2};
        for (int gi = 0; gi < place.length; gi++) {
            Group gr = place[gi];
            int c = placeCol[gi];
            int y = colY[c] + 12;
            for (Order o : gr.orders) {
                list.add(new OrderButton(o, gr, colX[c], y, col));
                y += BTN_STEP;
            }
            colY[c] = y + 6;
        }
        return list;
    }

    private void renderOrders(GuiGraphics g, CompoundTag d, int cx, int cy, int mouseX, int mouseY, long now) {
        int col = (W - RAIL_W - 16 - 8) / 3;
        Order current = Order.byKey(d.getString("order"));
        List<OrderButton> buttons = this.orderButtons(cx, cy);
        // заголовки груп
        Group last = null;
        for (OrderButton b : buttons) {
            if (b.group != last) {
                last = b.group;
                int hy = b.y - 12;
                g.fill(b.x, hy + 3, b.x + 4, hy + 7, b.group.color);
                g.drawString(this.font, Component.translatable("retuzik.group." + b.group.name().toLowerCase(Locale.ROOT)),
                        b.x + 7, hy + 1, b.group.color, false);
                g.fill(b.x + 7 + this.font.width(Component.translatable("retuzik.group." + b.group.name().toLowerCase(Locale.ROOT))) + 4,
                        hy + 5, b.x + b.w, hy + 6, UiDraw.alpha(b.group.color, 0.3f));
            }
        }
        int i = 0;
        for (OrderButton b : buttons) {
            boolean hover = in(mouseX, mouseY, b.x, b.y, b.w, BTN_H);
            float h = this.smooth("ord" + b.order.key(), hover ? 1f : 0f, 14f);
            // каскадна поява кнопок
            float appear = UiDraw.easeOut(Math.min(1f, (now - this.tabAt - i * 18) / 200f));
            i++;
            if (appear <= 0) continue;
            int gc = b.group.color;
            boolean active = b.order == current && current != Order.FREE;
            int fill = UiDraw.mix(UiDraw.alpha(gc, 0.13f), UiDraw.alpha(gc, 0.36f), h);
            int border = UiDraw.alpha(gc, 0.45f + 0.45f * h);
            if (active) {
                float p = 0.6f + 0.4f * Mth.sin(now / 180f);
                border = UiDraw.alpha(UiDraw.lighten(gc, 0.3f), p);
                fill = UiDraw.alpha(gc, 0.42f);
            }
            int bx = b.x + (int) ((1 - appear) * 10) + (int) (h * 2);
            UiDraw.card(g, bx, b.y, b.w - (int) (h * 2), BTN_H, fill, border);
            if (this.flashOrder == b.order) {
                float f = 1 - (now - this.flashAt) / 350f;
                if (f > 0) UiDraw.round(g, bx + 1, b.y + 1, b.w - 2, BTN_H - 2, UiDraw.alpha(0xFFFFFFFF, 0.6f * f));
            }
            UiDraw.item(g, ORDER_ICONS.getOrDefault(b.order, ItemStack.EMPTY), bx + 2, b.y + 1, 0.6875f);
            g.drawString(this.font, UiDraw.fit(this.font, Component.translatable(b.order.langKey()), b.w - 20), bx + 16, b.y + 3,
                    active ? 0xFFFFFFFF : UiDraw.lighten(gc, 0.55f), false);
            if (active) g.fill(bx + b.w - 6, b.y + 5, bx + b.w - 3, b.y + 8, UiDraw.lighten(gc, 0.5f));
            if (hover) {
                List<FormattedCharSequence> tip = new ArrayList<>();
                tip.add(Component.translatable(b.order.langKey()).withColor(gc & 0xFFFFFF).getVisualOrderText());
                tip.addAll(this.font.split(Component.translatable(b.order.langKey() + ".desc").withColor(0xC9D1E0), 180));
                this.tooltip = tip;
            }
        }

        // колонка «Робота»: розмова, плани, вибачитися, рюкзак
        int bx = cx + col + 4, by = cy + 12 + Group.WORK.orders.length * BTN_STEP + 6;
        boolean offended = d.getBoolean("offended");
        this.actionButton(g, bx, by, col, Component.translatable("retuzik.ui.talk"), new ItemStack(Items.WRITABLE_BOOK), 0xFF6EC6FF, mouseX, mouseY, "talk");
        this.actionButton(g, bx, by + 17, col, Component.translatable("retuzik.ui.ask_plans"), new ItemStack(Items.MAP), 0xFF6EDC8C, mouseX, mouseY, "plans");
        int apColor = offended ? UiDraw.mix(0xFFFF7FBF, 0xFFFFFFFF, 0.25f + 0.25f * Mth.sin(now / 200f)) : 0xFFB0889E;
        this.actionButton(g, bx, by + 34, col, Component.translatable("retuzik.ui.apologize"), new ItemStack(Items.POPPY), apColor, mouseX, mouseY, "apologize");
        this.actionButton(g, bx, by + 51, col, Component.translatable("retuzik.ui.backpack"), new ItemStack(Items.CHEST), 0xFFF29E4C, mouseX, mouseY, "inv");
        if (in(mouseX, mouseY, bx, by + 17, col, 15)) this.tooltip = this.font.split(Component.translatable("retuzik.ui.ask_plans.tip"), 180);
        if (in(mouseX, mouseY, bx, by + 34, col, 15)) this.tooltip = this.font.split(Component.translatable(
                offended ? "retuzik.ui.apologize.tip_offended" : "retuzik.ui.apologize.tip"), 180);

        // колонка «Турбота»: портрет і остання репліка
        int px = cx + 2 * (col + 4), py = cy + 12 + Group.CARE.orders.length * BTN_STEP + 4;
        int ph = cy + H - 32 - py;
        UiDraw.card(g, px, py, col, ph, 0xFF111520, UiDraw.alpha(moodColor(d.getString("expr")), 0.6f));
        InventoryScreen.renderEntityInInventoryFollowsMouse(g, px + 1, py + 1, px + 44, py + ph - 1, 26, 0.0625f, mouseX, mouseY, this.cat);
        Component said = this.cat.getSpeech();
        List<FormattedCharSequence> lines = this.font.split(said == null || said.getString().isEmpty()
                ? Component.translatable("retuzik.ui.silent").withStyle(s -> s.withItalic(true)) : said, col - 50);
        int ly = py + 4;
        for (int k = 0; k < lines.size() && ly < py + ph - 9; k++, ly += 9) {
            g.pose().pushPose();
            g.pose().translate(px + 46, ly, 0);
            g.pose().scale(0.85f, 0.85f, 1);
            g.drawString(this.font, lines.get(k), 0, 0, 0xFFDDE3EE, false);
            g.pose().popPose();
        }
    }

    private void actionButton(GuiGraphics g, int x, int y, int w, Component text, ItemStack icon, int color, int mx, int my, String id) {
        boolean hover = in(mx, my, x, y, w, 15);
        float h = this.smooth("act" + id, hover ? 1f : 0f, 14f);
        UiDraw.card(g, x, y, w, 15, UiDraw.mix(UiDraw.alpha(color, 0.18f), UiDraw.alpha(color, 0.4f), h), UiDraw.alpha(color, 0.5f + 0.5f * h));
        UiDraw.item(g, icon, x + 3, y + 2, 0.6875f);
        g.drawString(this.font, UiDraw.fit(this.font, text, w - 22), x + 17, y + 4, UiDraw.lighten(color, 0.6f), false);
    }

    // ================================================================= СТАН
    private void renderStatus(GuiGraphics g, CompoundTag d, int cx, int cy, int mouseX, int mouseY, long now) {
        String expr = d.getString("expr");
        int mood = moodColor(expr);
        // портрет
        UiDraw.card(g, cx, cy, 96, 128, 0xFF0F131C, UiDraw.alpha(mood, 0.7f));
        g.fillGradient(cx + 1, cy + 1, cx + 95, cy + 127, UiDraw.alpha(mood, 0.18f), 0x00000000);
        InventoryScreen.renderEntityInInventoryFollowsMouse(g, cx + 1, cy + 1, cx + 95, cy + 127, 46, 0.0625f, mouseX, mouseY, this.cat);
        int ty = cy + 134;
        UiDraw.chip(g, this.font, Component.translatable("retuzik.mood." + expr), cx, ty, mood);
        List<FormattedCharSequence> now2 = this.font.split(Component.translatable("retuzik.ui.now", activity(d)), 96);
        for (int i = 0; i < Math.min(3, now2.size()); i++) g.drawString(this.font, now2.get(i), cx, ty + 16 + i * 10, UiDraw.DIM, false);
        if (d.getBoolean("offended")) UiDraw.chip(g, this.font, Component.translatable("retuzik.ui.offended"), cx, ty + 48, 0xFFC27BA0);

        // потреби
        int mx = cx + 104, mw = 134;
        this.section(g, mx, cy, mw, Component.translatable("retuzik.ui.needs"), 0xFFFF6F91);
        float shine = (now % 2400) / 2400f;
        this.statBar(g, mx, cy + 14, mw, "hp", Component.translatable("retuzik.ui.health"), d.getFloat("hp") / Math.max(1, d.getFloat("maxHp")), 0xFFFF4D5E, shine,
                String.format(Locale.ROOT, "%.0f/%.0f", d.getFloat("hp"), d.getFloat("maxHp")));
        this.statBar(g, mx, cy + 34, mw, "food", Component.translatable("retuzik.ui.satiety"), 1 - d.getFloat("hunger"), 0xFFFFA43B, shine, null);
        this.statBar(g, mx, cy + 54, mw, "energy", Component.translatable("retuzik.ui.energy"), 1 - d.getFloat("fatigue"), 0xFF4FA8FF, shine, null);
        this.statBar(g, mx, cy + 74, mw, "company", Component.translatable("retuzik.ui.company"), 1 - d.getFloat("lonely"), 0xFFB57BFF, shine, null);
        this.section(g, mx, cy + 96, mw, Component.translatable("retuzik.ui.relation"), 0xFFFF7FBF);
        this.statBar(g, mx, cy + 110, mw, "trust", Component.translatable("retuzik.ui.trust"), d.getFloat("trust"), 0xFF5FD27A, shine, null);
        this.statBar(g, mx, cy + 130, mw, "attach", Component.translatable("retuzik.ui.attachment"), d.getFloat("attach"), 0xFFFF7FBF, shine, null);
        // факти чипами
        int fy = cy + 154, fx = mx;
        Component home = !d.getBoolean("home") ? Component.translatable("retuzik.ui.home_no")
                : d.contains("homeDist") ? Component.translatable("retuzik.ui.home_yes", d.getInt("homeDist"))
                : Component.translatable("retuzik.ui.home_far");
        fx += this.iconChip(g, fx, fy, Items.RED_BED, home, 0xFF45C7B8) + 3;
        fy += 15;
        fx = mx;
        fx += this.iconChip(g, fx, fy, Items.IRON_CHESTPLATE, Component.literal(String.valueOf(d.getInt("armor"))), 0xFF9FA8DA) + 3;
        fx += this.iconChip(g, fx, fy, Items.IRON_SWORD, Component.literal(String.valueOf(d.getInt("kills"))), 0xFFFF5A5A) + 3;
        fx += this.iconChip(g, fx, fy, Items.CLOCK, Component.translatable("retuzik.ui.day", d.getLong("day")), 0xFFFFD166) + 3;
        fy += 15;
        this.iconChip(g, mx, fy, Items.FILLED_MAP, Component.translatable("retuzik.stage." + d.getInt("stage")), 0xFF6EDC8C);

        // характер
        int rx = cx + 246, rw = W - RAIL_W - 16 - 246;
        this.section(g, rx, cy, rw, Component.translatable("retuzik.ui.traits"), 0xFFFFC857);
        CompoundTag tr = d.getCompound("traits");
        String[] traits = {"courage", "curiosity", "sociability", "independence", "caution", "playfulness", "stubbornness", "patience"};
        int[] tc = {0xFFFF8A65, 0xFF6EC6FF, 0xFFFF7FBF, 0xFF9B7BFF, 0xFF4DB6AC, 0xFFFFD166, 0xFFE57373, 0xFF81C784};
        for (int i = 0; i < traits.length; i++) {
            int yy = cy + 14 + i * 15;
            UiDraw.small(g, this.font, Component.translatable("retuzik.trait." + traits[i]), rx, yy, UiDraw.DIM, 0.8f);
            float v = this.smooth("tr" + i, tr.getFloat(traits[i]), 4f);
            UiDraw.bar(g, rx, yy + 8, rw, 4, v, tc[i], -1);
        }
        // емоції — найсильніші
        int ey = cy + 14 + 8 * 15 + 4;
        this.section(g, rx, ey, rw, Component.translatable("retuzik.ui.emotions"), 0xFF6EC6FF);
        CompoundTag emo = d.getCompound("emo");
        List<String> keys = new ArrayList<>(emo.getAllKeys());
        keys.sort((a, b) -> Float.compare(emo.getFloat(b), emo.getFloat(a)));
        int ex = rx, eyy = ey + 14;
        for (int i = 0; i < Math.min(4, keys.size()); i++) {
            float v = emo.getFloat(keys.get(i));
            if (v < 0.08f) break;
            Component c = Component.translatable("retuzik.emotion." + keys.get(i));
            int w = this.font.width(c) + 8;
            if (ex + w > rx + rw) {
                ex = rx;
                eyy += 15;
            }
            int col = UiDraw.mix(0xFF6C8EBF, 0xFFFFD166, v);
            ex += UiDraw.chip(g, this.font, c, ex, eyy, col) + 3;
        }
    }

    private void section(GuiGraphics g, int x, int y, int w, Component title, int color) {
        g.drawString(this.font, title, x, y, color, false);
        int tw = this.font.width(title);
        UiDraw.hgradient(g, x + tw + 4, y + 4, w - tw - 4, 1, UiDraw.alpha(color, 0.6f), UiDraw.alpha(color, 0.02f));
    }

    private void statBar(GuiGraphics g, int x, int y, int w, String key, Component label, float v, int color, float shine, String value) {
        float sv = this.smooth("bar" + key, Mth.clamp(v, 0, 1), 5f);
        g.drawString(this.font, label, x, y, UiDraw.FG, false);
        String pct = value != null ? value : Math.round(sv * 100) + "%";
        g.drawString(this.font, pct, x + w - this.font.width(pct), y, UiDraw.lighten(color, 0.3f), false);
        int bc = sv < 0.25f ? UiDraw.mix(color, 0xFFFF3B3B, 0.5f + 0.5f * Mth.sin(Util.getMillis() / 150f)) : color;
        UiDraw.bar(g, x, y + 10, w, 6, sv, bc, shine);
    }

    private int iconChip(GuiGraphics g, int x, int y, Item icon, Component text, int color) {
        int w = this.font.width(text) + 20;
        UiDraw.card(g, x, y, w, 13, UiDraw.alpha(color, 0.16f), UiDraw.alpha(color, 0.6f));
        UiDraw.item(g, new ItemStack(icon), x + 2, y + 1, 0.6875f);
        g.drawString(this.font, text, x + 15, y + 3, UiDraw.lighten(color, 0.5f), false);
        return w;
    }

    // ================================================================= НАВИЧКИ
    private void renderSkills(GuiGraphics g, CompoundTag d, int cx, int cy, int mouseX, int mouseY, long now) {
        Map<String, int[]> lv = new HashMap<>();
        Map<String, Float> prog = new HashMap<>();
        ListTag sk = d.getList("skills", Tag.TAG_COMPOUND);
        for (int i = 0; i < sk.size(); i++) {
            CompoundTag s = sk.getCompound(i);
            lv.put(s.getString("k"), new int[]{s.getInt("lvl")});
            prog.put(s.getString("k"), s.getFloat("prog"));
        }
        // ---- список ліворуч по розділах
        int listH = H - 34;
        int total = Skill.Section.values().length * 11 + Skill.values().length * 15;
        this.skillScrollTarget = Mth.clamp(this.skillScrollTarget, 0, Math.max(0, total - listH));
        this.skillScroll += (this.skillScrollTarget - this.skillScroll) * Math.min(1f, this.dt * 12f);
        UiDraw.card(g, cx - 2, cy - 2, 132, listH + 4, 0xFF111520, UiDraw.LINE);
        g.enableScissor(cx - 1, cy - 1, cx + 129, cy + listH + 1);
        int y = cy - (int) this.skillScroll;
        int idx = 0;
        for (Skill.Section sec : Skill.Section.values()) {
            int sc = 0xFF000000 | sec.color;
            g.fill(cx + 1, y + 4, cx + 4, y + 7, sc);
            UiDraw.small(g, this.font, Component.translatable(sec.langKey()).withStyle(s -> s.withBold(true)), cx + 7, y + 2, sc, 0.8f);
            y += 11;
            for (Skill s : Skill.values()) {
                if (s.section != sec) continue;
                int col = 0xFF000000 | s.color;
                boolean sel = s == this.selectedSkill;
                boolean hover = in(mouseX, mouseY, cx, y, 128, 14) && mouseY >= cy && mouseY < cy + listH;
                float h = this.smooth("sk" + s.key(), sel ? 1f : hover ? 0.5f : 0f, 12f);
                float appear = UiDraw.easeOut(Math.min(1f, (now - this.tabAt - idx * 15) / 200f));
                idx++;
                if (h > 0.01f) UiDraw.round(g, cx, y, 128, 14, UiDraw.alpha(col, 0.28f * h));
                if (sel) g.fill(cx, y + 2, cx + 2, y + 12, col);
                int ox = (int) ((1 - appear) * 12);
                UiDraw.item(g, new ItemStack(item(s.icon)), cx + 3 + ox, y + 1, 0.75f);
                int level = lv.getOrDefault(s.key(), new int[]{0})[0];
                g.drawString(this.font, UiDraw.fit(this.font, Component.translatable(s.langKey()), 84), cx + 18 + ox, y + 3,
                        sel ? 0xFFFFFFFF : UiDraw.lighten(col, 0.45f), false);
                String ls = String.valueOf(level);
                int bw = Math.max(12, this.font.width(ls) + 6);
                UiDraw.card(g, cx + 126 - bw, y + 2, bw, 10, UiDraw.alpha(col, level > 0 ? 0.5f : 0.15f), UiDraw.alpha(col, 0.9f));
                g.drawString(this.font, ls, cx + 126 - bw + (bw - this.font.width(ls)) / 2, y + 3, 0xFFFFFFFF, false);
                y += 15;
            }
        }
        g.disableScissor();

        // ---- подробиці праворуч
        Skill s = this.selectedSkill;
        int col = 0xFF000000 | s.color;
        int dx = cx + 136, dw = W - RAIL_W - 16 - 136;
        float selT = this.smooth("skill_sel", 1f, 8f);
        g.pose().pushPose();
        g.pose().translate((1 - selT) * 10, 0, 0);
        int level = lv.getOrDefault(s.key(), new int[]{0})[0];
        // значок у кольоровому квадраті
        float bob = Mth.sin(now / 400f);
        UiDraw.card(g, dx, cy, 28, 28, UiDraw.alpha(col, 0.3f), col);
        UiDraw.item(g, new ItemStack(item(s.icon)), dx + 2, cy + 2 + (int) bob, 1.5f);
        g.pose().pushPose();
        g.pose().translate(dx + 34, cy + 1, 0);
        g.pose().scale(1.25f, 1.25f, 1);
        g.drawString(this.font, Component.translatable(s.langKey()), 0, 0, col, true);
        g.pose().popPose();
        Component lvText = Component.translatable("retuzik.ui.level_of", level, 10);
        g.drawString(this.font, lvText, dx + 34, cy + 14, UiDraw.FG, false);
        UiDraw.small(g, this.font, Component.translatable(s.section.langKey()), dx + 38 + this.font.width(lvText), cy + 15,
                0xFF000000 | s.section.color, 0.8f);
        float p = level >= 10 ? 1f : prog.getOrDefault(s.key(), 0f);
        float sp = this.smooth("skill_xp", p, 4f);
        UiDraw.bar(g, dx + 34, cy + 24, dw - 34 - 30, 5, sp, col, (now % 1800) / 1800f);
        String pct = level >= 10 ? "MAX" : Math.round(p * 100) + "%";
        g.drawString(this.font, pct, dx + dw - this.font.width(pct), cy + 22, UiDraw.lighten(col, 0.4f), false);
        g.drawString(this.font, UiDraw.fit(this.font, Component.translatable(s.langKey() + ".desc"), dw), dx, cy + 33, UiDraw.DIM, false);
        // як прокачати
        Component train = Component.translatable("retuzik.ui.train_label").withColor(0x6EDC8C).append(" ")
                .append(Component.translatable(s.langKey() + ".train").withColor(0xB9EFC8));
        List<FormattedCharSequence> tl = this.font.split(train, (int) (dw / 0.85f));
        for (int i = 0; i < Math.min(2, tl.size()); i++) {
            g.pose().pushPose();
            g.pose().translate(dx, cy + 43 + i * 8, 0);
            g.pose().scale(0.85f, 0.85f, 1);
            g.drawString(this.font, tl.get(i), 0, 0, 0xFFB9EFC8, false);
            g.pose().popPose();
        }
        // що дасть наступний рівень
        MutableComponent nextLv = Component.empty();
        if (level >= 10) {
            nextLv.append(Component.translatable("retuzik.ui.max_level").withColor(0xFFD166));
        } else {
            nextLv.append(Component.translatable("retuzik.ui.next_level", level + 1).withColor(0xFFD166)).append(" ");
            boolean any = false;
            for (Skill.Perk pk : s.perks) {
                if (pk.level() != level + 1) continue;
                if (any) nextLv.append(", ");
                nextLv.append(Component.translatable("retuzik.perk." + s.key() + "." + pk.key()).withColor(s.color));
                any = true;
            }
            if (any) nextLv.append(" + ");
            nextLv.append(Component.translatable(s.langKey() + ".per_level").withColor(0xE9EDF5));
        }
        g.pose().pushPose();
        g.pose().translate(dx, cy + 61, 0);
        g.pose().scale(0.85f, 0.85f, 1);
        g.drawString(this.font, UiDraw.fit(this.font, nextLv, (int) (dw / 0.85f)), 0, 0, 0xFFFFE08A, false);
        g.pose().popPose();
        if (in(mouseX, mouseY, dx, cy + 22, dw, 48)) {
            List<FormattedCharSequence> tip = new ArrayList<>();
            tip.addAll(this.font.split(train, 220));
            tip.addAll(this.font.split(nextLv, 220));
            this.tooltip = tip;
        }

        // ---- дерево вмінь
        int tx = dx, ty = cy + 72, tw = dw, th = H - 34 - 72;
        UiDraw.card(g, tx, ty, tw, th, 0xFF0E121B, UiDraw.alpha(col, 0.4f));
        for (int gx = tx + 6; gx < tx + tw - 2; gx += 10) {
            for (int gy = ty + 6; gy < ty + th - 2; gy += 10) g.fill(gx, gy, gx + 1, gy + 1, 0x22FFFFFF);
        }
        List<Skill.Perk> perks = s.perks;
        int n = perks.size();
        int[] depth = new int[n], row = new int[n];
        int[] maxRow = {0};
        for (int i = 0; i < n; i++) depth[i] = perks.get(i).parent() < 0 ? 0 : depth[perks.get(i).parent()] + 1;
        boolean[] placed = new boolean[n];
        for (int i = 0; i < n; i++) {
            if (perks.get(i).parent() >= 0) continue;
            if (i > 0) maxRow[0]++;
            this.layout(perks, i, maxRow[0], row, placed, maxRow);
        }
        int maxDepth = 0;
        for (int dd : depth) maxDepth = Math.max(maxDepth, dd);
        int stepX = Math.min(40, (tw - 30) / Math.max(1, maxDepth));
        int stepY = Math.min(32, (th - 34) / Math.max(1, maxRow[0]));
        int nodeY0 = ty + 8 + Math.max(0, (th - 30 - maxRow[0] * stepY - 22) / 2);
        int[] nx = new int[n], ny = new int[n];
        for (int i = 0; i < n; i++) {
            nx[i] = tx + 8 + depth[i] * stepX;
            ny[i] = nodeY0 + row[i] * stepY;
        }
        float grow = UiDraw.easeOut(Math.min(1f, (now - this.tabAt) / 500f)) * selT;
        // лінії
        for (int i = 0; i < n; i++) {
            int par = perks.get(i).parent();
            if (par < 0) continue;
            boolean on = level >= perks.get(i).level();
            int lc = on ? col : 0xFF3A4152;
            int x1 = nx[par] + 22, y1 = ny[par] + 11, x2 = nx[i], y2 = ny[i] + 11;
            int mid = (x1 + x2) / 2;
            int seg = (int) ((x2 - x1 + Math.abs(y2 - y1)) * grow);
            int a = Math.min(seg, mid - x1);
            g.fill(x1, y1 - 1, x1 + a, y1 + 1, lc);
            seg -= a;
            if (seg > 0) {
                int b = Math.min(seg, Math.abs(y2 - y1));
                int yy1 = Math.min(y1, y1 + (y2 > y1 ? b : -b)), yy2 = Math.max(y1, y1 + (y2 > y1 ? b : -b));
                g.fill(mid - 1, yy1 - 1, mid + 1, yy2 + 1, lc);
                seg -= b;
            }
            if (seg > 0) g.fill(mid, y2 - 1, Math.min(x2, mid + seg), y2 + 1, lc);
            // «енергія» біжить відкритими лініями
            if (on && grow >= 1f) {
                float f = ((now + i * 300) % 1400) / 1400f;
                int len = (mid - x1) + Math.abs(y2 - y1) + (x2 - mid);
                int pos = (int) (f * len);
                int px, py;
                if (pos < mid - x1) {
                    px = x1 + pos;
                    py = y1;
                } else if (pos < mid - x1 + Math.abs(y2 - y1)) {
                    px = mid;
                    py = y1 + (y2 > y1 ? 1 : -1) * (pos - (mid - x1));
                } else {
                    px = mid + pos - (mid - x1) - Math.abs(y2 - y1);
                    py = y2;
                }
                g.fill(px - 1, py - 1, px + 2, py + 2, UiDraw.lighten(col, 0.7f));
            }
        }
        // вузли
        int unlocked = 0;
        int nextIdx = -1;
        for (int i = 0; i < n; i++) {
            Skill.Perk pk = perks.get(i);
            boolean on = level >= pk.level();
            if (on) unlocked++;
            else if (nextIdx < 0 || pk.level() < perks.get(nextIdx).level()) {
                if (pk.parent() < 0 || level >= perks.get(pk.parent()).level()) nextIdx = i;
            }
        }
        for (int i = 0; i < n; i++) {
            Skill.Perk pk = perks.get(i);
            float ap = UiDraw.easeOutBack(Math.min(1f, (grow * 1.4f - depth[i] * 0.12f)));
            if (ap <= 0) continue;
            boolean on = level >= pk.level();
            boolean next = i == nextIdx;
            boolean hover = in(mouseX, mouseY, nx[i], ny[i], 22, 22);
            float h = this.smooth("perk" + s.key() + i, hover ? 1f : 0f, 14f);
            g.pose().pushPose();
            float scale = ap * (1 + 0.08f * h);
            g.pose().translate(nx[i] + 11, ny[i] + 11, 0);
            g.pose().scale(scale, scale, 1);
            g.pose().translate(-11, -11, 0);
            if (on) {
                float glow = 0.5f + 0.5f * Mth.sin(now / 350f + i);
                UiDraw.round(g, -2, -2, 26, 26, UiDraw.alpha(col, 0.18f + 0.15f * glow));
                UiDraw.card(g, 0, 0, 22, 22, UiDraw.mix(UiDraw.alpha(col, 0.35f), UiDraw.alpha(col, 0.55f), h), UiDraw.lighten(col, 0.2f));
            } else if (next) {
                float blink = 0.4f + 0.6f * (0.5f + 0.5f * Mth.sin(now / 220f));
                UiDraw.card(g, 0, 0, 22, 22, 0xFF1A1F2C, UiDraw.alpha(col, blink));
            } else {
                UiDraw.card(g, 0, 0, 22, 22, 0xFF161A24, 0xFF3A4152);
            }
            UiDraw.item(g, new ItemStack(item(pk.icon())), 3, 3, 1f);
            if (!on) {
                g.pose().pushPose();
                g.pose().translate(0, 0, 200);
                UiDraw.round(g, 1, 1, 20, 20, next ? 0x88000000 : 0xBB0A0C12);
                String req = String.valueOf(pk.level());
                g.drawString(this.font, req, 21 - this.font.width(req), 13, next ? UiDraw.lighten(col, 0.4f) : 0xFF8D96AB, true);
                g.pose().popPose();
            }
            g.pose().popPose();
            if (hover) {
                List<FormattedCharSequence> tip = new ArrayList<>();
                String pkey = "retuzik.perk." + s.key() + "." + pk.key();
                tip.add(Component.translatable(pkey).withColor(s.color).getVisualOrderText());
                tip.addAll(this.font.split(Component.translatable(pkey + ".desc").withColor(0xC9D1E0), 190));
                tip.add((on ? Component.translatable("retuzik.ui.perk_open").withColor(0x6EDC8C)
                        : Component.translatable("retuzik.ui.perk_locked", pk.level()).withColor(0xFF8A65)).getVisualOrderText());
                this.tooltip = tip;
            }
        }
        Component opened = Component.translatable("retuzik.ui.perks_open", unlocked, n);
        g.drawString(this.font, opened, tx + tw - this.font.width(opened) - 5, ty + th - 11, UiDraw.alpha(col, 0.9f), false);
        g.pose().popPose();
    }

    private void layout(List<Skill.Perk> perks, int i, int r, int[] row, boolean[] placed, int[] maxRow) {
        row[i] = r;
        placed[i] = true;
        boolean first = true;
        for (int c = 0; c < perks.size(); c++) {
            if (perks.get(c).parent() != i || placed[c]) continue;
            int cr = first ? r : ++maxRow[0];
            first = false;
            this.layout(perks, c, cr, row, placed, maxRow);
        }
    }

    private static Item item(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id.contains(":") ? id : "minecraft:" + id);
        return rl == null ? Items.BARRIER : BuiltInRegistries.ITEM.get(rl);
    }

    // ================================================================= ЗНАННЯ
    private void renderKnowledge(GuiGraphics g, CompoundTag d, int cx, int cy, int mouseX, int mouseY, long now) {
        int cw = W - RAIL_W - 16;
        // загальне число з «лічильником», що набігає
        float shown = this.smooth("know_total", d.getInt("knowTotal"), 3f);
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().scale(1.3f, 1.3f, 1);
        g.drawString(this.font, String.valueOf(Math.round(shown)), 0, 0, 0xFFB9A6FF, true);
        g.pose().popPose();
        g.drawString(this.font, Component.translatable("retuzik.ui.known_label"), cx + 4 + (int) (this.font.width(String.valueOf(Math.round(shown))) * 1.3f),
                cy + 2, UiDraw.DIM, false);
        String[] modes = {"retuzik.ui.know_categories", "retuzik.ui.recipes_tab", "retuzik.ui.discoveries"};
        int px = cx + cw - 3 * 64;
        for (int i = 0; i < 3; i++) {
            boolean sel = this.knowMode == i;
            boolean hover = in(mouseX, mouseY, px + i * 64, cy - 1, 62, 13);
            float h = this.smooth("km" + i, sel ? 1f : hover ? 0.5f : 0f, 12f);
            UiDraw.card(g, px + i * 64, cy - 1, 62, 13, UiDraw.alpha(0xFF9B7BFF, 0.12f + 0.4f * h), UiDraw.alpha(0xFF9B7BFF, 0.4f + 0.6f * h));
            Component c = Component.translatable(modes[i]);
            g.drawString(this.font, UiDraw.fit(this.font, c, 58), px + i * 64 + (62 - Math.min(58, this.font.width(c))) / 2, cy + 2,
                    sel ? 0xFFFFFFFF : 0xFFC9BCFF, false);
        }
        int top = cy + 16, h = H - 34 - 16;
        switch (this.knowMode) {
            case 0 -> this.renderCategories(g, d, cx, top, cw, mouseX, mouseY, now);
            case 1 -> this.renderRecipes(g, d, cx, top, cw, h, mouseX, mouseY);
            default -> this.renderDiscoveries(g, d, cx, top, cw, h, mouseX, mouseY);
        }
    }

    private void renderCategories(GuiGraphics g, CompoundTag d, int cx, int y0, int cw, int mouseX, int mouseY, long now) {
        CompoundTag kn = d.getCompound("know");
        KnowledgeCategory[] cats = KnowledgeCategory.values();
        int cardW = (cw - 6) / 3;
        for (int i = 0; i < cats.length; i++) {
            KnowledgeCategory c = cats[i];
            Object[] st = KNOW_STYLE.get(c);
            int color = (Integer) st[1];
            int target = (Integer) st[2];
            int x = cx + (i % 3) * (cardW + 3), y = y0 + (i / 3) * 25;
            float appear = UiDraw.easeOut(Math.min(1f, (now - this.tabAt - i * 14) / 220f));
            if (appear <= 0) continue;
            int count = kn.getInt(c.name());
            boolean hover = in(mouseX, mouseY, x, y, cardW, 22);
            float hv = this.smooth("kc" + i, hover ? 1f : 0f, 12f);
            int oy = (int) ((1 - appear) * 6);
            UiDraw.card(g, x, y + oy, cardW, 22, UiDraw.mix(UiDraw.CARD, UiDraw.alpha(color, 0.3f), 0.25f + 0.4f * hv),
                    UiDraw.alpha(color, count > 0 ? 0.7f : 0.25f));
            UiDraw.item(g, (ItemStack) st[0], x + 3, y + oy + 3, count > 0 ? 1f : 0.75f);
            if (count == 0) {
                g.pose().pushPose();
                g.pose().translate(0, 0, 200);
                g.fill(x + 3, y + oy + 3, x + 15, y + oy + 15, 0x990E121B);
                g.pose().popPose();
            }
            String cs = String.valueOf(count);
            g.drawString(this.font, UiDraw.fit(this.font, Component.translatable(c.langKey()), cardW - 26 - this.font.width(cs)),
                    x + 21, y + oy + 4, count > 0 ? UiDraw.FG : UiDraw.FAINT, false);
            g.drawString(this.font, cs, x + cardW - 4 - this.font.width(cs), y + oy + 4, UiDraw.lighten(color, 0.3f), false);
            float prog = (float) (Math.log1p(count) / Math.log1p(target));
            float sp = this.smooth("kp" + i, Math.min(1f, prog), 4f);
            UiDraw.bar(g, x + 21, y + oy + 15, cardW - 25, 3, sp, color, -1);
            if (hover) {
                this.tooltip = List.of(Component.translatable(c.langKey()).withColor(color & 0xFFFFFF).getVisualOrderText(),
                        Component.translatable("retuzik.ui.know_count", count).withColor(0xC9D1E0).getVisualOrderText());
            }
        }
    }

    private void renderRecipes(GuiGraphics g, CompoundTag d, int cx, int y0, int cw, int h, int mouseX, int mouseY) {
        ListTag rec = d.getList("recipes", Tag.TAG_STRING);
        if (rec.isEmpty()) {
            g.drawString(this.font, Component.translatable("retuzik.ui.no_recipes"), cx, y0 + 4, UiDraw.DIM, false);
            return;
        }
        int perRow = cw / 21;
        int rows = (rec.size() + perRow - 1) / perRow;
        this.knowScrollTarget = Mth.clamp(this.knowScrollTarget, 0, Math.max(0, rows * 21 - h));
        this.knowScroll += (this.knowScrollTarget - this.knowScroll) * Math.min(1f, this.dt * 12f);
        g.enableScissor(cx - 2, y0, cx + cw + 2, y0 + h);
        for (int i = 0; i < rec.size(); i++) {
            ResourceLocation id = ResourceLocation.tryParse(rec.getString(i));
            if (id == null) continue;
            ItemStack st = BuiltInRegistries.ITEM.get(id).getDefaultInstance();
            int x = cx + 2 + (i % perRow) * 21, y = y0 + 2 + (i / perRow) * 21 - (int) this.knowScroll;
            boolean hover = in(mouseX, mouseY, x - 2, y - 2, 20, 20) && mouseY >= y0 && mouseY < y0 + h;
            UiDraw.darkSlot(g, x, y, 0xFFF2B33D, hover);
            g.renderItem(st, x, y);
            if (hover) this.tooltipStack = st;
        }
        g.disableScissor();
    }

    private static final java.util.Set<String> DISCOVERY = java.util.Set.of("new_item", "new_block", "new_creature", "visited_biome",
            "entered_dimension", "found_structure", "learned_mechanic", "learned_recipe", "learned_mob", "found_rare", "met_boss");

    private void renderDiscoveries(GuiGraphics g, CompoundTag d, int cx, int y0, int cw, int h, int mouseX, int mouseY) {
        ListTag j = d.getList("journal", Tag.TAG_COMPOUND);
        List<CompoundTag> list = new ArrayList<>();
        for (int i = j.size() - 1; i >= 0; i--) if (DISCOVERY.contains(j.getCompound(i).getString("t"))) list.add(j.getCompound(i));
        if (list.isEmpty()) {
            g.drawString(this.font, Component.translatable("retuzik.ui.no_discoveries"), cx, y0 + 4, UiDraw.DIM, false);
            return;
        }
        int colW = (cw - 4) / 2;
        int rows = (list.size() + 1) / 2;
        this.knowScrollTarget = Mth.clamp(this.knowScrollTarget, 0, Math.max(0, rows * 20 - h));
        this.knowScroll += (this.knowScrollTarget - this.knowScroll) * Math.min(1f, this.dt * 12f);
        g.enableScissor(cx - 2, y0, cx + cw + 2, y0 + h);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag e = list.get(i);
            int x = cx + (i % 2) * (colW + 4), y = y0 + (i / 2) * 20 - (int) this.knowScroll;
            int color = journalColor(e.getString("t"));
            UiDraw.card(g, x, y, colW, 18, UiDraw.alpha(color, 0.14f), UiDraw.alpha(color, 0.5f));
            UiDraw.item(g, journalIcon(e.getString("t"), e.getString("s")), x + 2, y + 1, 1f);
            Component subj = subject(e.getString("t"), e.getString("s"));
            Component text = subj != null ? subj.copy() : Component.translatable("retuzik.journal." + e.getString("t"));
            g.drawString(this.font, UiDraw.fit(this.font, text, colW - 44), x + 21, y + 5, UiDraw.FG, false);
            String day = Component.translatable("retuzik.ui.day_short", e.getLong("d")).getString();
            g.drawString(this.font, day, x + colW - 4 - this.font.width(day), y + 5, UiDraw.alpha(color, 0.9f), false);
            if (in(mouseX, mouseY, x, y, colW, 18) && mouseY >= y0 && mouseY < y0 + h) {
                this.tooltip = List.of(Component.translatable("retuzik.journal." + e.getString("t")).withColor(color & 0xFFFFFF).getVisualOrderText(),
                        text.getVisualOrderText());
            }
        }
        g.disableScissor();
    }

    // ================================================================= ІНВЕНТАР
    private void parseInventory(CompoundTag d) {
        if (d == this.parsedFrom || this.minecraft == null || this.minecraft.level == null) return;
        this.parsedFrom = d;
        var regs = this.minecraft.level.registryAccess();
        java.util.Arrays.fill(this.backpack, ItemStack.EMPTY);
        ListTag inv = d.getList("inv", Tag.TAG_COMPOUND);
        for (int i = 0; i < inv.size(); i++) {
            CompoundTag x = inv.getCompound(i);
            int slot = x.getInt("i");
            if (slot >= 0 && slot < this.backpack.length) this.backpack[slot] = ItemStack.parseOptional(regs, x.getCompound("s"));
        }
        this.equipment.clear();
        CompoundTag eq = d.getCompound("equip");
        for (EquipmentSlot s : EquipmentSlot.values()) {
            if (eq.contains(s.getName())) this.equipment.put(s, ItemStack.parseOptional(regs, eq.getCompound(s.getName())));
        }
    }

    private void renderInventory(GuiGraphics g, CompoundTag d, int cx, int cy, int mouseX, int mouseY, long now) {
        this.parseInventory(d);
        int accent = Tab.INVENTORY.color;
        // спорядження навколо портрета
        this.section(g, cx, cy, 104, Component.translatable("retuzik.ui.equipment"), accent);
        int px = cx + 22, py = cy + 14;
        UiDraw.card(g, px, py, 62, 86, 0xFF0F131C, UiDraw.alpha(accent, 0.5f));
        InventoryScreen.renderEntityInInventoryFollowsMouse(g, px + 1, py + 1, px + 61, py + 85, 34, 0.0625f, mouseX, mouseY, this.cat);
        EquipmentSlot[] armor = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        Item[] ghosts = {Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS};
        for (int i = 0; i < 4; i++) this.equipSlot(g, cx + 2, py + 2 + i * 21, armor[i], ghosts[i], accent, mouseX, mouseY);
        this.equipSlot(g, px + 66, py + 2, EquipmentSlot.MAINHAND, Items.WOODEN_SWORD, accent, mouseX, mouseY);
        this.equipSlot(g, px + 66, py + 23, EquipmentSlot.OFFHAND, Items.TORCH, accent, mouseX, mouseY);

        // рюкзак 8×2
        int bx = cx + 112;
        this.section(g, bx, cy, W - RAIL_W - 16 - 112, Component.translatable("retuzik.ui.backpack"), accent);
        int used = 0, food = 0;
        for (int i = 0; i < 16; i++) {
            ItemStack st = this.backpack[i] == null ? ItemStack.EMPTY : this.backpack[i];
            int x = bx + 2 + (i % 8) * 22, y = cy + 16 + (i / 8) * 22;
            boolean hover = in(mouseX, mouseY, x - 2, y - 2, 20, 20);
            float appear = UiDraw.easeOutBack(Math.min(1f, (now - this.tabAt - i * 20) / 220f));
            g.pose().pushPose();
            g.pose().translate(x + 8, y + 8, 0);
            g.pose().scale(appear, appear, 1);
            g.pose().translate(-x - 8, -y - 8, 0);
            UiDraw.darkSlot(g, x, y, accent, hover);
            if (!st.isEmpty()) {
                used++;
                if (st.get(net.minecraft.core.component.DataComponents.FOOD) != null) food += st.getCount();
                g.renderItem(st, x, y);
                g.renderItemDecorations(this.font, st, x, y);
                if (hover) this.tooltipStack = st;
            }
            g.pose().popPose();
        }
        int sy = cy + 64;
        Component fill = Component.translatable("retuzik.ui.slots_used", used, 16);
        g.drawString(this.font, fill, bx, sy, UiDraw.FG, false);
        UiDraw.bar(g, bx, sy + 11, 174, 5, this.smooth("inv_fill", used / 16f, 5f), used >= 14 ? 0xFFFF5A5A : accent, (now % 2000) / 2000f);
        int cxp = bx;
        cxp += this.iconChip(g, cxp, sy + 22, Items.BREAD, Component.translatable("retuzik.ui.food_count", food), 0xFFFFA43B) + 3;
        this.iconChip(g, cxp, sy + 22, Items.IRON_CHESTPLATE, Component.literal(String.valueOf(d.getInt("armor"))), 0xFF9FA8DA);

        // підказка «як дати річ»
        int hy = sy + 42;
        float pulse = 0.5f + 0.5f * Mth.sin(now / 400f);
        UiDraw.card(g, bx, hy, 174, 30, UiDraw.alpha(0xFFFFD166, 0.12f), UiDraw.alpha(0xFFFFD166, 0.4f + 0.3f * pulse));
        UiDraw.item(g, new ItemStack(Items.DROPPER), bx + 3, hy + 7, 1f);
        List<FormattedCharSequence> hint = this.font.split(Component.translatable("retuzik.ui.give_hint"), 170);
        for (int i = 0; i < Math.min(3, hint.size()); i++) {
            g.pose().pushPose();
            g.pose().translate(bx + 22, hy + 3 + i * 8, 0);
            g.pose().scale(0.85f, 0.85f, 1);
            g.drawString(this.font, hint.get(i), 0, 0, 0xFFFFE8A8, false);
            g.pose().popPose();
        }
        // кнопка повного вікна (брати/класти речі)
        this.actionButton(g, bx, cy + 140, 112, Component.translatable("retuzik.ui.open_backpack"), new ItemStack(Items.CHEST), accent, mouseX, mouseY, "openinv");
        this.actionButton(g, bx + 116, cy + 140, 58, Component.translatable("retuzik.ui.sort"), new ItemStack(Items.HOPPER), 0xFF9FA8DA, mouseX, mouseY, "sort");
    }

    private void equipSlot(GuiGraphics g, int x, int y, EquipmentSlot slot, Item ghost, int accent, int mouseX, int mouseY) {
        ItemStack st = this.equipment.getOrDefault(slot, ItemStack.EMPTY);
        boolean hover = in(mouseX, mouseY, x - 2, y - 2, 20, 20);
        UiDraw.darkSlot(g, x, y, accent, hover);
        if (st.isEmpty()) {
            UiDraw.item(g, new ItemStack(ghost), x, y, 1f);
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            g.fill(x, y, x + 16, y + 16, 0xC0141824);
            g.pose().popPose();
            if (hover) this.tooltip = List.of(Component.translatable("retuzik.ui.slot." + slot.getName()).withColor(0x8D96AB).getVisualOrderText());
        } else {
            g.renderItem(st, x, y);
            g.renderItemDecorations(this.font, st, x, y);
            if (hover) this.tooltipStack = st;
        }
    }

    // ================================================================= НАЛАШТУВАННЯ
    private static final String[] TOGGLES = {"auto", "chest", "blocks", "portals", "sounds"};
    private static final float[] CHAT_STEPS = {0f, 0.5f, 1f, 1.5f, 2f};

    private void send(String action) {
        PacketDistributor.sendToServer(new CatActionPayload(this.cat.getId(), action));
        this.refreshIn = 3;
        this.click();
    }

    private boolean clickSettings(CompoundTag d, double mx, double my, int cx, int cy) {
        CompoundTag st = d.getCompound("settings");
        for (int i = 0; i < TOGGLES.length; i++) {
            if (in(mx, my, cx, cy + 14 + i * 18, 170, 16)) {
                this.send("set:" + TOGGLES[i] + ":" + !st.getBoolean(TOGGLES[i]));
                return true;
            }
        }
        int chy = cy + 14 + TOGGLES.length * 18 + 8;
        float chat = st.contains("chat") ? st.getFloat("chat") : 1f;
        int idx = 0;
        for (int i = 0; i < CHAT_STEPS.length; i++) if (Math.abs(CHAT_STEPS[i] - chat) < 0.01f) idx = i;
        if (in(mx, my, cx + 100, chy, 14, 14)) {
            this.send("set:chat:" + CHAT_STEPS[Math.max(0, idx - 1)]);
            return true;
        }
        if (in(mx, my, cx + 156, chy, 14, 14)) {
            this.send("set:chat:" + CHAT_STEPS[Math.min(CHAT_STEPS.length - 1, idx + 1)]);
            return true;
        }
        int rx = cx + 182, rw = W - RAIL_W - 16 - 182;
        CompoundTag w = st.getCompound("weights");
        var groups = com.retuzik.settings.CatSettings.Group.values();
        for (int i = 0; i < groups.length; i++) {
            int y = cy + 24 + i * 22;
            float v = w.contains(groups[i].key()) ? w.getFloat(groups[i].key()) : 1f;
            if (in(mx, my, rx, y + 9, 12, 12)) {
                this.send("set:w." + groups[i].key() + ":" + Math.max(0f, v - 0.25f));
                return true;
            }
            if (in(mx, my, rx + rw - 12, y + 9, 12, 12)) {
                this.send("set:w." + groups[i].key() + ":" + Math.min(2f, v + 0.25f));
                return true;
            }
        }
        return false;
    }

    private void renderSettings(GuiGraphics g, CompoundTag d, int cx, int cy, int mouseX, int mouseY, long now) {
        CompoundTag st = d.getCompound("settings");
        int accent = Tab.SETTINGS.color;
        this.section(g, cx, cy, 170, Component.translatable("retuzik.ui.behaviour"), 0xFFB0BEC5);
        for (int i = 0; i < TOGGLES.length; i++) {
            int y = cy + 14 + i * 18;
            boolean on = st.getBoolean(TOGGLES[i]);
            boolean hover = in(mouseX, mouseY, cx, y, 170, 16);
            float h = this.smooth("set" + i, hover ? 1f : 0f, 12f);
            float k = this.smooth("tog" + i, on ? 1f : 0f, 10f);
            UiDraw.card(g, cx, y, 170, 16, UiDraw.mix(UiDraw.CARD, UiDraw.CARD_HI, h), UiDraw.alpha(accent, 0.3f + 0.4f * h));
            // перемикач
            int tx = cx + 4, ty = y + 4;
            UiDraw.round(g, tx, ty, 18, 8, UiDraw.mix(0xFF3A4152, 0xFF5FD27A, k));
            int knob = tx + (int) (k * 10);
            UiDraw.round(g, knob, ty - 1, 8, 10, 0xFFE9EDF5);
            g.drawString(this.font, UiDraw.fit(this.font, Component.translatable("retuzik.ui.set." + TOGGLES[i]), 140), cx + 27, y + 4,
                    on ? UiDraw.FG : UiDraw.DIM, false);
            if (hover) this.tooltip = this.font.split(Component.translatable("retuzik.ui.set." + TOGGLES[i] + ".tip"), 200);
        }
        int chy = cy + 14 + TOGGLES.length * 18 + 8;
        float chat = st.contains("chat") ? st.getFloat("chat") : 1f;
        g.drawString(this.font, Component.translatable("retuzik.ui.set.chat"), cx, chy + 3, UiDraw.FG, false);
        this.stepButton(g, cx + 100, chy, "-", mouseX, mouseY, accent);
        String cv = chat == 0 ? Component.translatable("retuzik.ui.set.chat_off").getString() : "×" + chat;
        g.drawString(this.font, cv, cx + 128 + (14 - this.font.width(cv)) / 2, chy + 3, 0xFFFFE08A, false);
        this.stepButton(g, cx + 156, chy, "+", mouseX, mouseY, accent);
        UiDraw.small(g, this.font, Component.translatable("retuzik.ui.set.config_note"), cx, chy + 22, UiDraw.FAINT, 0.75f);

        int rx = cx + 182, rw = W - RAIL_W - 16 - 182;
        this.section(g, rx, cy, rw, Component.translatable("retuzik.ui.priorities"), 0xFFFFC857);
        UiDraw.small(g, this.font, Component.translatable("retuzik.ui.priorities.hint"), rx, cy + 12, UiDraw.DIM, 0.75f);
        CompoundTag w = st.getCompound("weights");
        int[] colors = {0xFFFF5A5A, 0xFFFFA43B, 0xFF7986CB, 0xFFB5793A, 0xFF4FD1C5, 0xFFFF7FBF};
        var groups = com.retuzik.settings.CatSettings.Group.values();
        for (int i = 0; i < groups.length; i++) {
            int y = cy + 24 + i * 22;
            float v = w.contains(groups[i].key()) ? w.getFloat(groups[i].key()) : 1f;
            Component name = Component.translatable("retuzik.ui.prio." + groups[i].key());
            g.drawString(this.font, name, rx, y, colors[i], false);
            String vs = v == 0 ? Component.translatable("retuzik.ui.prio.never").getString() : "×" + v;
            g.drawString(this.font, vs, rx + rw - this.font.width(vs), y, UiDraw.lighten(colors[i], 0.4f), false);
            this.stepButton(g, rx, y + 9, "-", mouseX, mouseY, colors[i]);
            UiDraw.bar(g, rx + 15, y + 12, rw - 30, 6, this.smooth("prio" + i, v / 2f, 8f), colors[i], -1);
            g.fill(rx + 15 + (rw - 30) / 2, y + 11, rx + 16 + (rw - 30) / 2, y + 19, 0x88FFFFFF);
            this.stepButton(g, rx + rw - 12, y + 9, "+", mouseX, mouseY, colors[i]);
            if (in(mouseX, mouseY, rx, y, rw, 20)) {
                this.tooltip = this.font.split(Component.translatable("retuzik.ui.prio." + groups[i].key() + ".tip"), 200);
            }
        }
    }

    private void stepButton(GuiGraphics g, int x, int y, String label, int mx, int my, int color) {
        boolean hover = in(mx, my, x, y, 12, 12);
        UiDraw.card(g, x, y, 12, 12, UiDraw.alpha(color, hover ? 0.5f : 0.2f), UiDraw.alpha(color, 0.8f));
        g.drawString(this.font, label, x + (12 - this.font.width(label)) / 2 + 1, y + 2, 0xFFFFFFFF, false);
    }

    // ================================================================= ЖУРНАЛ
    private void renderJournal(GuiGraphics g, CompoundTag d, int cx, int cy, int mouseX, int mouseY, long now) {
        ListTag j = d.getList("journal", Tag.TAG_COMPOUND);
        int cw = W - RAIL_W - 16, h = H - 34;
        // його захоплення
        ListTag hobbies = d.getList("hobbies", Tag.TAG_STRING);
        if (!hobbies.isEmpty()) {
            MutableComponent hl = Component.translatable("retuzik.ui.hobbies").append(" ");
            for (int i = 0; i < hobbies.size(); i++) {
                if (i > 0) hl.append(" · ");
                hl.append(Component.translatable("retuzik.hobby." + hobbies.getString(i)).withColor(0xFFC8A0));
            }
            UiDraw.item(g, new ItemStack(Items.POPPY), cx + 3, cy, 0.75f);
            g.drawString(this.font, UiDraw.fitComponent(this.font, hl, cw - 20), cx + 17, cy + 2, 0xFFFFB37A, false);
            cy += 14;
            h -= 14;
        }
        // плани, про які він розповів
        ListTag plans = d.getList("plans", Tag.TAG_COMPOUND);
        if (!plans.isEmpty()) {
            int ph = 14 + Math.min(3, plans.size()) * 20;
            UiDraw.card(g, cx, cy, cw, ph, UiDraw.alpha(0xFF6EDC8C, 0.1f), UiDraw.alpha(0xFF6EDC8C, 0.6f));
            UiDraw.item(g, new ItemStack(Items.MAP), cx + 3, cy + 1, 0.75f);
            g.drawString(this.font, Component.translatable("retuzik.ui.his_plans"), cx + 17, cy + 3, 0xFF9FF0B5, false);
            for (int i = 0; i < Math.min(3, plans.size()); i++) {
                CompoundTag p = plans.getCompound(i);
                Component line = planText(p);
                long left = p.getLong("deadline");
                String dl = Component.translatable("retuzik.ui.days_left", Math.max(0, left)).getString();
                int ry = cy + 13 + i * 20;
                g.drawString(this.font, Component.literal("• ").append(UiDraw.fitComponent(this.font, line, cw - 30 - this.font.width(dl))),
                        cx + 6, ry, UiDraw.FG, false);
                g.drawString(this.font, dl, cx + cw - 5 - this.font.width(dl), ry, 0xFF9FF0B5, false);
                // як допомогти здійснити план
                Component how = planHow(p);
                g.drawString(this.font, Component.literal("→ ").append(UiDraw.fitComponent(this.font, how, cw - 24)), cx + 12, ry + 9, 0xFF8FB8A0, false);
                if (in(mouseX, mouseY, cx, ry - 1, cw, 19)) this.tooltip = this.font.split(how, 220);
            }
            cy += ph + 4;
            h -= ph + 4;
        }
        if (j.isEmpty()) {
            UiDraw.item(g, new ItemStack(Items.WRITABLE_BOOK), cx + cw / 2 - 8, cy + 50, 1f);
            Component c = Component.translatable("retuzik.ui.journal_empty");
            g.drawString(this.font, c, cx + (cw - this.font.width(c)) / 2, cy + 72, UiDraw.DIM, false);
            return;
        }
        // рядки: заголовки днів і записи
        record Row(boolean day, CompoundTag e, long d) {}
        List<Row> rows = new ArrayList<>();
        long lastDay = -1;
        for (int i = j.size() - 1; i >= 0; i--) {
            CompoundTag e = j.getCompound(i);
            if (e.getLong("d") != lastDay) {
                lastDay = e.getLong("d");
                rows.add(new Row(true, null, lastDay));
            }
            rows.add(new Row(false, e, lastDay));
        }
        int total = 0;
        for (Row r : rows) total += r.day ? 16 : 18;
        this.journalScrollTarget = Mth.clamp(this.journalScrollTarget, 0, Math.max(0, total - h + 4));
        this.journalScroll += (this.journalScrollTarget - this.journalScroll) * Math.min(1f, this.dt * 10f);
        g.enableScissor(cx - 2, cy, cx + cw + 2, cy + h);
        int lineX = cx + 30;
        g.fill(lineX, cy, lineX + 2, cy + h, 0xFF2A3146);
        int y = cy + 2 - (int) this.journalScroll;
        int idx = 0;
        for (Row r : rows) {
            if (r.day) {
                if (y > cy - 16 && y < cy + h) {
                    Component c = Component.translatable("retuzik.ui.day", r.d);
                    int w = this.font.width(c) + 10;
                    UiDraw.card(g, lineX - w / 2 + 1, y, w, 13, 0xFF26304A, 0xFF6EDC8C);
                    g.drawString(this.font, c, lineX - w / 2 + 6, y + 3, 0xFFBFF5CF, false);
                }
                y += 16;
                continue;
            }
            CompoundTag e = r.e;
            if (y > cy - 18 && y < cy + h) {
                String type = e.getString("t");
                int color = journalColor(type);
                float appear = UiDraw.easeOut(Math.min(1f, (now - this.tabAt - idx * 25) / 240f));
                int ox = (int) ((1 - appear) * 16);
                boolean hover = in(mouseX, mouseY, cx, y, cw, 17) && mouseY >= cy && mouseY < cy + h;
                float hv = this.smooth("j" + idx, hover ? 1f : 0f, 12f);
                g.fill(lineX - 2, y + 6, lineX + 4, y + 12, color);
                g.fill(lineX - 1, y + 7, lineX + 3, y + 11, UiDraw.lighten(color, 0.5f));
                UiDraw.card(g, lineX + 8 + ox, y, cw - 40 - ox, 17, UiDraw.alpha(color, 0.10f + 0.18f * hv), UiDraw.alpha(color, 0.3f + 0.5f * hv));
                UiDraw.item(g, journalIcon(type, e.getString("s")), lineX + 10 + ox, y + 1, 0.9375f);
                Component text = Component.translatable("retuzik.journal." + type);
                Component subj = subject(type, e.getString("s"));
                String base = text.getString();
                if (subj != null) text = Component.literal(base.endsWith(":") ? base.substring(0, base.length() - 1) : base).append(": ").append(subj.copy().withColor(UiDraw.lighten(color, 0.4f) & 0xFFFFFF));
                g.drawString(this.font, UiDraw.fit(this.font, text, cw - 70), lineX + 28 + ox, y + 5, UiDraw.FG, false);
                if (hover) this.tooltip = this.font.split(text, 220);
            }
            idx++;
            y += 18;
        }
        g.disableScissor();
        // тінь-градієнти по краях прокрутки
        if (this.journalScroll > 1) g.fillGradient(cx - 2, cy, cx + cw + 2, cy + 8, 0xCC161A23, 0x00161A23);
        if (this.journalScroll < total - h) g.fillGradient(cx - 2, cy + h - 8, cx + cw + 2, cy + h, 0x00161A23, 0xCC161A23);
    }

    private static Component planText(CompoundTag p) {
        String type = p.getString("type");
        String target = p.getString("target");
        Component name = Component.empty();
        ResourceLocation id = ResourceLocation.tryParse(target);
        if (id != null && !target.isEmpty()) {
            name = switch (type) {
                case "see_biome" -> Names.biome(id);
                case "find_structure" -> Names.structure(id);
                case "visit_dim" -> Names.dimension(id);
                case "find_block" -> BuiltInRegistries.BLOCK.get(id).getName();
                case "see_mob", "catch_fish" -> BuiltInRegistries.ENTITY_TYPE.get(id).getDescription();
                case "collect" -> BuiltInRegistries.ITEM.get(id).getDescription();
                default -> Component.empty();
            };
        }
        MutableComponent c = Component.translatable("retuzik.plan." + type, name, p.getInt("amount"));
        if (type.equals("collect") || type.equals("catch_fish")) c.append(" (" + p.getInt("progress") + "/" + p.getInt("amount") + ")");
        return c;
    }

    /** Підказка, як здійснити план (або допомогти йому). */
    private static Component planHow(CompoundTag p) {
        String type = p.getString("type");
        String target = p.getString("target");
        ResourceLocation id = ResourceLocation.tryParse(target);
        Component tn = Component.empty();
        if (id != null && !target.isEmpty()) {
            tn = switch (type) {
                case "see_biome" -> Names.biome(id);
                case "find_structure" -> Names.structure(id);
                case "visit_dim" -> Names.dimension(id);
                case "find_block" -> BuiltInRegistries.BLOCK.get(id).getName();
                case "see_mob", "catch_fish" -> BuiltInRegistries.ENTITY_TYPE.get(id).getDescription();
                case "collect" -> BuiltInRegistries.ITEM.get(id).getDescription();
                default -> Component.empty();
            };
        }
        return Component.translatable("retuzik.plan.how." + type, tn, p.getInt("amount"));
    }

    private static int journalColor(String type) {
        return switch (type) {
            case "hurt", "hurt_by_player", "near_death", "fled", "player_hurt", "saw_mob" -> 0xFFFF6B6B;
            case "fed", "petted", "got_gift", "met_player", "player_returned" -> 0xFFFF8FC7;
            case "killed_mob", "boss_defeated", "met_boss", "raid" -> 0xFFFF9F43;
            case "visited_biome", "entered_dimension", "found_structure", "explored", "teleported" -> 0xFF4FD1C5;
            case "new_item", "new_block", "new_creature", "found_rare", "saw_animal" -> 0xFF9B7BFF;
            case "learned_mechanic", "learned_recipe", "learned_mob", "skill_up", "progress", "plan_done" -> 0xFFFFD166;
            case "chopped_tree", "mined_ore", "crafted", "hunted", "order_done", "ate_found_food", "ate_from_chest" -> 0xFF8BC34A;
            case "home_found", "slept_in_bed", "slept" -> 0xFF7986CB;
            default -> 0xFF8D96AB;
        };
    }

    private static ItemStack journalIcon(String type, String s) {
        try {
            if (s != null && s.startsWith("item:")) return BuiltInRegistries.ITEM.get(ResourceLocation.parse(s.substring(5))).getDefaultInstance();
            if (s != null && s.startsWith("recipe:")) return BuiltInRegistries.ITEM.get(ResourceLocation.parse(s.substring(7))).getDefaultInstance();
            if (s != null && s.startsWith("block:")) {
                ItemStack st = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(s.substring(6))).asItem().getDefaultInstance();
                if (!st.isEmpty()) return st;
            }
        } catch (RuntimeException ignored) {
        }
        Item i = switch (type) {
            case "met_player" -> Items.PLAYER_HEAD;
            case "fed" -> Items.COOKED_COD;
            case "petted" -> Items.POPPY;
            case "hurt", "hurt_by_player", "near_death" -> Items.REDSTONE;
            case "fled" -> Items.LEATHER_BOOTS;
            case "saw_mob", "player_hurt" -> Items.ZOMBIE_HEAD;
            case "saw_animal", "new_creature", "learned_mob" -> Items.EGG;
            case "ate_found_food", "ate_from_chest" -> Items.BREAD;
            case "slept", "slept_in_bed" -> Items.RED_BED;
            case "rain" -> Items.WATER_BUCKET;
            case "thunder" -> Items.LIGHTNING_ROD;
            case "night" -> Items.CLOCK;
            case "player_returned" -> Items.LEAD;
            case "explored" -> Items.COMPASS;
            case "teleported" -> Items.ENDER_PEARL;
            case "found_rare" -> Items.DIAMOND;
            case "visited_biome" -> Items.OAK_SAPLING;
            case "entered_dimension" -> Items.OBSIDIAN;
            case "found_structure" -> Items.STONE_BRICKS;
            case "learned_mechanic" -> Items.REDSTONE_TORCH;
            case "learned_recipe", "crafted" -> Items.CRAFTING_TABLE;
            case "progress" -> Items.FILLED_MAP;
            case "met_boss", "boss_defeated" -> Items.DRAGON_HEAD;
            case "raid" -> Items.CROSSBOW;
            case "home_found" -> Items.OAK_DOOR;
            case "killed_mob" -> Items.IRON_SWORD;
            case "chopped_tree" -> Items.OAK_LOG;
            case "mined_ore" -> Items.RAW_IRON;
            case "hunted" -> Items.BEEF;
            case "skill_up" -> Items.EXPERIENCE_BOTTLE;
            case "got_gift" -> Items.CAKE;
            case "order_done" -> Items.LIME_DYE;
            case "refused" -> Items.BARRIER;
            case "plan_done" -> Items.MAP;
            default -> Items.PAPER;
        };
        return new ItemStack(i);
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
                    if (sk != null && p.length > 1) return Component.translatable(sk.langKey()).append(" " + p[1]);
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
