package com.herogolem;

import com.herogolem.entity.HeroGolemEntity;
import com.herogolem.world.VillageInjection;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = HeroGolemMod.MODID)
public final class ForgeBusEvents {
    private ForgeBusEvents() {}

    /** Count the Hero's kills - one of the conditions for upgrading him. */
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        Entity killer = event.getSource().getEntity();
        if (killer instanceof HeroGolemEntity hero) hero.addKill();
    }

    /** Adds the "Hero's cave" to every vanilla village house pool. */
    @SubscribeEvent
    public static void onServerAboutToStart(ServerAboutToStartEvent event) {
        VillageInjection.inject(event.getServer());
    }
}
