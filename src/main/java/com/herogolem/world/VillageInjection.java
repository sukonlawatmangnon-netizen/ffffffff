package com.herogolem.world;

import com.herogolem.HeroGolemMod;
import com.mojang.datafixers.util.Pair;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;

import java.util.ArrayList;
import java.util.List;

/**
 * Injects "hero_golem:village/hero_cave_entrance" into the house pools of every vanilla village.
 * It needs the access transformer in META-INF/accesstransformer.cfg (templates / rawTemplates are private).
 *
 * The piece is a visible stone-brick gate with a staircase that leads down into the Hero's sleeping chamber.
 */
public final class VillageInjection {
    private static final String[] VILLAGE_TYPES = {"plains", "desert", "savanna", "snowy", "taiga"};
    /** vanilla house pools have a total weight of roughly 60-100, so this gives a good chance per village. */
    private static final int WEIGHT = 8;
    private static final String PIECE = HeroGolemMod.MODID + ":village/hero_cave_entrance";

    private VillageInjection() {}

    public static void inject(MinecraftServer server) {
        Registry<StructureTemplatePool> pools = server.registryAccess().registryOrThrow(Registries.TEMPLATE_POOL);
        Registry<StructureProcessorList> processors = server.registryAccess().registryOrThrow(Registries.PROCESSOR_LIST);
        Holder<StructureProcessorList> empty = processors.getHolderOrThrow(
                ResourceKey.create(Registries.PROCESSOR_LIST, new ResourceLocation("minecraft", "empty")));

        for (String type : VILLAGE_TYPES) {
            addToPool(pools, empty, new ResourceLocation("minecraft", "village/" + type + "/houses"));
        }
    }

    private static void addToPool(Registry<StructureTemplatePool> pools, Holder<StructureProcessorList> processors,
                                  ResourceLocation poolId) {
        StructureTemplatePool pool = pools.get(poolId);
        if (pool == null) return;

        StructurePoolElement element = SinglePoolElement.legacy(PIECE, processors)
                .apply(StructureTemplatePool.Projection.RIGID);

        for (int i = 0; i < WEIGHT; i++) pool.templates.add(element);

        List<Pair<StructurePoolElement, Integer>> raw = new ArrayList<>(pool.rawTemplates);
        raw.add(Pair.of(element, WEIGHT));
        pool.rawTemplates = raw;
    }
}
