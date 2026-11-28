package com.retuzik.brain.activity;

import com.retuzik.brain.Activity;
import com.retuzik.brain.Brain;
import com.retuzik.dialogue.Speaker;
import com.retuzik.order.Order;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

/**
 * «Погодився — значить, робить». Якщо ти щось доручила (полювати, рубати, добувати, будувати), а
 * поруч для цього нічого немає, він не стоїть і не займається іншим, а йде шукати: обходить
 * околиці навколо тебе. Знайде — береться до справи; не знайде за хвилину — чесно каже, чому не
 * вийшло, і доручення знімається.
 */
public class SearchActivity extends Activity {
    private static final int GIVE_UP = 1400;
    private long sessionSince = -1;
    private long startedAt;
    @Nullable
    private BlockPos waypoint;
    private int waypointTicks;
    private int legs;

    public SearchActivity() {
        super("search", "шукає те, що ти просила");
    }

    /** Доручення, для яких має сенс піти пошукати. */
    public static boolean searchable(Order o) {
        return switch (o) {
            case HUNT, FISH, GATHER_FOOD, GATHER_WOOD, GATHER_ORE, GATHER_STONE -> true;
            default -> false;
        };
    }

    /** Заняття, яке справді виконує доручення. */
    public static boolean fulfils(@Nullable String act, Order o) {
        if (act == null) return false;
        return switch (o) {
            case HUNT -> act.equals("hunt");
            case FISH -> act.equals("hunt");
            case GATHER_FOOD -> act.equals("forage") || act.equals("hunt");
            case GATHER_WOOD -> act.equals("gather_wood");
            case GATHER_ORE -> act.equals("gather_ore");
            case GATHER_STONE -> act.equals("gather_stone");
            case BUILD_WALL, BUILD_SHELTER -> act.equals("build");
            case WALK -> act.equals("walk");
            default -> true;
        };
    }

    /** Що може ненадовго перервати доручення, не рахуючись «простоєм» (небезпека, їжа, речі). */
    public static boolean pause(@Nullable String act) {
        if (act == null) return false;
        return switch (act) {
            case "flee", "wary", "fight", "boss_evade", "food", "collect", "sleep", "shelter", "search", "deposit" -> true;
            default -> false;
        };
    }

    @Override
    public float score(Brain b) {
        Order o = b.order().order;
        if (!searchable(o) || b.perception.threat > 0.3f) return 0;
        return b.orderStall >= 100 ? 0.7f : 0f;
    }

    @Override
    public void start(Brain b) {
        long now = b.cat.level().getGameTime();
        if (this.sessionSince != b.order().since) {
            this.sessionSince = b.order().since;
            this.startedAt = now;
            this.legs = 0;
            b.cat.speaker().say(Speaker.Priority.NORMAL, "search.start." + b.order().order.key(), "search.start");
        }
        this.waypoint = null;
    }

    @Override
    public boolean tick(Brain b) {
        long now = b.cat.level().getGameTime();
        Order o = b.order().order;
        if (!searchable(o)) return false;
        if (now - this.startedAt > GIVE_UP) {
            // обійшов околиці — немає
            var job = b.cat.buildJob();
            if (o == Order.GATHER_STONE && job != null && job.gatheringMaterials) {
                if (b.cat.inventory().buildBlockSlot() >= 0) {
                    job.gatheringMaterials = false;
                    b.order().set(BuildActivity.orderFor(job.kind), b.order().issuer, now, null);
                    b.cat.speaker().say(Speaker.Priority.NORMAL, "build.resume");
                    b.orderStall = 0;
                    return false;
                }
                b.cat.setBuildJob(null);
                b.cat.speaker().say(Speaker.Priority.URGENT, "build.no_materials");
            }
            b.cat.failReason("search_" + o.key());
            b.cat.speaker().say(Speaker.Priority.URGENT, "search.give_up." + o.key(), "search.give_up");
            b.cat.clearOrder();
            b.orderStall = 0;
            return false;
        }
        if (this.waypoint == null || --this.waypointTicks <= 0
                || b.cat.position().distanceTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(this.waypoint)) < 2.5) {
            this.waypoint = this.nextWaypoint(b);
            this.waypointTicks = 200;
            this.legs++;
            if (this.waypoint == null) return false;
            b.cat.movement().moveTo(this.waypoint, b.speed(1.15), 1.5);
            if (this.legs % 3 == 0) b.cat.speaker().say(Speaker.Priority.CHATTER, "search.still");
        }
        // роззирається на ходу
        if (b.cat.tickCount % 30 == 0) {
            double a = b.cat.getRandom().nextDouble() * Math.PI * 2;
            b.cat.getLookControl().setLookAt(b.cat.getX() + Math.cos(a) * 6, b.cat.getEyeY(), b.cat.getZ() + Math.sin(a) * 6);
        }
        return true;
    }

    /** Наступна точка обходу: по колу навколо тебе (якщо ти поруч), щоразу трохи далі. */
    @Nullable
    private BlockPos nextWaypoint(Brain b) {
        Player issuer = b.order().issuer == null ? null : b.cat.level().getPlayerByUUID(b.order().issuer);
        var centre = issuer != null && issuer.distanceTo(b.cat) < 48 ? issuer.position() : b.cat.position();
        double r = Math.min(32, 12 + this.legs * 3);
        double ang = this.legs * 1.1 + b.cat.getRandom().nextDouble() * 0.6;
        int x = (int) Math.floor(centre.x + Math.cos(ang) * r), z = (int) Math.floor(centre.z + Math.sin(ang) * r);
        BlockPos p = b.cat.level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
        if (!b.cat.level().getFluidState(p.below()).isEmpty() && b.cat.skills().level(com.retuzik.skill.Skill.SWIMMING) < 1) {
            // вода — не туди
            ang += Math.PI;
            x = (int) Math.floor(centre.x + Math.cos(ang) * r);
            z = (int) Math.floor(centre.z + Math.sin(ang) * r);
            p = b.cat.level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
        }
        return p;
    }

    @Override
    public void stop(Brain b) {
        b.cat.movement().stop();
    }
}
