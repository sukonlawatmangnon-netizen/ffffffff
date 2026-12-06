package com.herogolem.registry;

import com.herogolem.HeroGolemMod;
import com.herogolem.entity.HeroGolemEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, HeroGolemMod.MODID);

    /** MISC category => never despawns naturally, never spawns naturally (only inside the village cave). */
    public static final RegistryObject<EntityType<HeroGolemEntity>> HERO_GOLEM = ENTITIES.register("hero_golem",
            () -> EntityType.Builder.<HeroGolemEntity>of(HeroGolemEntity::new, MobCategory.MISC)
                    .sized(1.4F, 2.7F)
                    .clientTrackingRange(10)
                    .build(HeroGolemMod.MODID + ":hero_golem"));

    private ModEntities() {}
}
