package com.example.npcmod;

import com.example.npcmod.entity.NpcEntity;
import com.example.npcmod.item.PathfinderItem;
import com.example.npcmod.item.WandItem;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.SpawnEggItem;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.registry.Registry;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.nio.file.Path;

public class NpcMod implements ModInitializer {
    public static final String ID = "npcmod";
    public static final Logger LOG = LogManager.getLogger(ID);

    public static final EntityType<NpcEntity> NPC = Registry.register(Registry.ENTITY_TYPE, id("npc"),
            FabricEntityTypeBuilder.create(SpawnGroup.MISC, NpcEntity::new)
                    .dimensions(EntityDimensions.fixed(0.6F, 1.8F))
                    .trackRangeBlocks(80)
                    .build());

    public static final Item WAND = new WandItem(new Item.Settings().group(ItemGroup.MISC).maxCount(1));
    public static final Item PATHFINDER = new PathfinderItem(new Item.Settings().group(ItemGroup.MISC).maxCount(1));
    public static final Item NPC_EGG = new SpawnEggItem(NPC, 0x6B4F3A, 0xE8C39E, new Item.Settings().group(ItemGroup.MISC));

    public static Identifier id(String path) { return new Identifier(ID, path); }

    /** Корень серверных данных мода. */
    public static Path serverDir() { return FabricLoader.getInstance().getConfigDir().resolve(ID).resolve("server"); }

    /** Редактировать NPC могут операторы и игроки в творческом режиме. */
    public static boolean canEdit(ServerPlayerEntity p) { return p.hasPermissionLevel(2) || p.isCreative(); }

    @Override
    public void onInitialize() {
        FabricDefaultAttributeRegistry.register(NPC, NpcEntity.createNpcAttributes());
        Registry.register(Registry.ITEM, id("wand"), WAND);
        Registry.register(Registry.ITEM, id("pathfinder"), PATHFINDER);
        Registry.register(Registry.ITEM, id("npc_spawn_egg"), NPC_EGG);
        RouteStore.load();
        NpcNet.registerServer();
    }
}
