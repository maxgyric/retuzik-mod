package com.retuzik.work;

import com.retuzik.config.RetuzikConfig;
import com.retuzik.entity.RetuzikEntity;
import com.retuzik.knowledge.ContentClassifier;
import com.retuzik.knowledge.Knowledge;
import com.retuzik.skill.Skill;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Ламає блок «як гравець»: та сама формула швидкості (сила інструмента / твердість),
 * тріщини на блоці, помахи рукою, знос інструмента, правила «потрібен правильний інструмент» —
 * без нього блок ламається, але нічого не випадає (і Ретузік робить висновок).
 * Здобич кладе собі в рюкзак, що не влізло — падає поруч.
 */
public final class BlockBreaker {
    public enum Result { WORKING, DONE, FAILED }

    private final RetuzikEntity cat;
    @Nullable
    private BlockPos target;
    private BlockState targetState;
    private float progress;
    private int lastStage = -1;
    private int swingTimer;
    /** Останнє: чи щось випало (для висновку «без кирки не вийде»). */
    public boolean lastDropped;

    public BlockBreaker(RetuzikEntity cat) {
        this.cat = cat;
    }

    public void start(BlockPos pos) {
        this.cancel();
        this.target = pos.immutable();
        this.targetState = this.cat.level().getBlockState(pos);
        this.progress = 0;
        this.lastStage = -1;
    }

    @Nullable
    public BlockPos target() {
        return this.target;
    }

    public void cancel() {
        if (this.target != null) this.cat.level().destroyBlockProgress(this.cat.getId(), this.target, -1);
        this.target = null;
        this.progress = 0;
    }

    /** Наскільки за тік просувається злам (формула гравця, без бонусів зілля). */
    public static float speedPerTick(RetuzikEntity cat, BlockState state, BlockPos pos) {
        float hardness = state.getDestroySpeed(cat.level(), pos);
        if (hardness < 0) return 0; // незламний
        if (hardness == 0) return 1;
        ItemStack tool = cat.getMainHandItem();
        float speed = Math.max(1f, tool.getDestroySpeed(state));
        boolean correct = !state.requiresCorrectToolForDrops() || tool.isCorrectToolForDrops(state);
        speed *= 1f + 0.06f * cat.skills().level(Skill.GATHERING);
        if (com.retuzik.skill.SkillEffects.has(cat, Skill.GATHERING, "swift")) speed *= 1.2f;
        if (cat.isInWater()) speed /= 5f;
        return speed / hardness / (correct ? 30f : 100f);
    }

    public Result tick() {
        if (this.target == null) return Result.FAILED;
        if (!RetuzikConfig.flag(RetuzikConfig.BREAK_BLOCKS, true)) return Result.FAILED;
        var level = this.cat.level();
        BlockState state = level.getBlockState(this.target);
        if (state.isAir() || state.getBlock() != this.targetState.getBlock()) {
            this.cancel();
            return Result.FAILED;
        }
        if (this.cat.getEyePosition().distanceToSqr(Vec3.atCenterOf(this.target)) > 4.8 * 4.8) return Result.FAILED;
        this.cat.getLookControl().setLookAt(Vec3.atCenterOf(this.target));
        if (--this.swingTimer <= 0) {
            this.swingTimer = 5;
            this.cat.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        }
        float sp = speedPerTick(this.cat, state, this.target);
        if (sp <= 0) {
            this.cancel();
            return Result.FAILED;
        }
        this.progress += sp;
        int stage = (int) Math.min(9, this.progress * 10);
        if (stage != this.lastStage) {
            this.lastStage = stage;
            level.destroyBlockProgress(this.cat.getId(), this.target, stage);
        }
        if (this.progress < 1f) return Result.WORKING;
        this.finish(state);
        return Result.DONE;
    }

    private void finish(BlockState state) {
        BlockPos pos = this.target;
        this.target = null;
        var level = this.cat.level();
        level.destroyBlockProgress(this.cat.getId(), pos, -1);
        ItemStack tool = this.cat.getMainHandItem();
        boolean canDrop = !state.requiresCorrectToolForDrops() || tool.isCorrectToolForDrops(state);
        this.lastDropped = false;
        if (level instanceof ServerLevel sl) {
            BlockEntity be = level.getBlockEntity(pos);
            List<ItemStack> drops = canDrop ? Block.getDrops(state, sl, pos, be, this.cat, tool) : List.of();
            level.destroyBlock(pos, false, this.cat, 512);
            for (ItemStack d : drops) {
                if (d.isEmpty()) continue;
                this.lastDropped = true;
                ItemStack left = this.cat.inventory().add(d.copy());
                if (!left.isEmpty()) {
                    ItemEntity ie = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, left);
                    ie.setDefaultPickUpDelay();
                    level.addFreshEntity(ie);
                }
                this.cat.knowledge().touch(ContentClassifier.itemKey(d.getItem()), Knowledge.Contact.EXAMINED, this.cat.learning());
            }
        }
        if (!tool.isEmpty() && tool.isDamageableItem()) tool.hurtAndBreak(1, this.cat, EquipmentSlot.MAINHAND);
        this.cat.knowledge().touch(ContentClassifier.blockKey(state.getBlock()), Knowledge.Contact.USED, this.cat.learning());
    }
}
