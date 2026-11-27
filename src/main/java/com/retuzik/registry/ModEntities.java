package com.retuzik.registry;

import com.retuzik.RetuzikMod;
import com.retuzik.entity.RetuzikEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, RetuzikMod.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<RetuzikEntity>> RETUZIK =
            ENTITIES.register("retuzik", () -> EntityType.Builder.of(RetuzikEntity::new, MobCategory.CREATURE)
                    .sized(0.55f, 1.6f)
                    .eyeHeight(1.42f)
                    .clientTrackingRange(10)
                    .build("retuzik"));

    private ModEntities() {}

    public static void onAttributes(EntityAttributeCreationEvent event) {
        event.put(RETUZIK.get(), RetuzikEntity.createAttributes().build());
    }
}
