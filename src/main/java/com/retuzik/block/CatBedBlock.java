package com.retuzik.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Біле котяче ліжко — лише для Ретузіка. Без нього він не може по-справжньому заснути
 * (дрімати на землі не вміє), а якщо довго не спить — падає непритомний.
 * Звичайна подушка з бортиками: на неї можна стати, вона не займає весь блок.
 */
public class CatBedBlock extends Block {
    public static final MapCodec<CatBedBlock> CODEC = simpleCodec(CatBedBlock::new);
    private static final VoxelShape SHAPE = Shapes.or(
            Block.box(1, 0, 1, 15, 3, 15),
            Block.box(1, 3, 1, 15, 6, 3), Block.box(1, 3, 13, 15, 6, 15),
            Block.box(1, 3, 3, 3, 6, 13), Block.box(13, 3, 3, 15, 6, 13));

    public CatBedBlock(Properties props) {
        super(props);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return Block.box(1, 0, 1, 15, 3, 15);
    }
}
