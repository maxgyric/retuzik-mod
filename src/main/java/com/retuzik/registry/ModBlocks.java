package com.retuzik.registry;

import com.retuzik.RetuzikMod;
import com.retuzik.block.CatBedBlock;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(RetuzikMod.MOD_ID);

    public static final DeferredBlock<CatBedBlock> CAT_BED = BLOCKS.register("cat_bed",
            () -> new CatBedBlock(BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).strength(0.3f)
                    .sound(SoundType.WOOL).noOcclusion().ignitedByLava()));

    public static final DeferredItem<BlockItem> CAT_BED_ITEM = ModItems.ITEMS.registerSimpleBlockItem("cat_bed", CAT_BED);

    public static final DeferredItem<com.retuzik.item.CatBellItem> BELL = ModItems.ITEMS.register("bell",
            () -> new com.retuzik.item.CatBellItem(new Item.Properties().stacksTo(1)));

    private ModBlocks() {}

    /** Тягнемо клас, щоб предмет зареєструвався разом із ModItems. */
    public static void init() {}
}
