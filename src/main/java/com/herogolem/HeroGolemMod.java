package com.herogolem;

import com.herogolem.registry.ModEntities;
import com.herogolem.registry.ModItems;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

/**
 * วีรบุรุษ (Hero Golem) - Forge 1.20.1
 */
@Mod(HeroGolemMod.MODID)
public class HeroGolemMod {
    public static final String MODID = "hero_golem";

    public HeroGolemMod() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        ModEntities.ENTITIES.register(modBus);
        ModItems.ITEMS.register(modBus);
        ModItems.TABS.register(modBus);
    }
}
