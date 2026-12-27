package id.kapalperang;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.SpawnEggItem;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

public class KapalPerang implements ModInitializer {
    public static Identifier id(String path) { return new Identifier("kapalperang", path); }

    public static final Identifier FIRE_PACKET = id("fire");
    public static final EntityType<WarshipEntity> WARSHIP = ship("warship");
    public static final EntityType<WarshipEntity> RIVAL = ship("rival_ship");
    public static final EntityType<ShellEntity> SHELL = Registry.register(Registries.ENTITY_TYPE, id("shell"),
            FabricEntityTypeBuilder.<ShellEntity>create(SpawnGroup.MISC, ShellEntity::new)
                    .dimensions(EntityDimensions.fixed(0.5f, 0.5f))
                    .trackRangeBlocks(128).trackedUpdateRate(1).build());

    public static final Block HATCH = Registry.register(Registries.BLOCK, id("hatch"),
            new Interior.HatchBlock(AbstractBlock.Settings.create().strength(-1.0f)));
    public static final Block CONSOLE = Registry.register(Registries.BLOCK, id("console"),
            new Interior.ConsoleBlock(AbstractBlock.Settings.create().strength(-1.0f).luminance(s -> 10)));

    private static EntityType<WarshipEntity> ship(String name) {
        return Registry.register(Registries.ENTITY_TYPE, id(name),
                FabricEntityTypeBuilder.<WarshipEntity>create(SpawnGroup.MISC, WarshipEntity::new)
                        .dimensions(EntityDimensions.fixed(5.0f, 3.0f))
                        .trackRangeBlocks(160).build());
    }

    @Override
    public void onInitialize() {
        for (EntityType<WarshipEntity> type : java.util.List.of(WARSHIP, RIVAL)) {
            FabricDefaultAttributeRegistry.register(type, MobEntity.createMobAttributes()
                    .add(EntityAttributes.GENERIC_MAX_HEALTH, 200.0)
                    .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 1.0));
        }
        Item friendly = Registry.register(Registries.ITEM, id("warship_egg"),
                new SpawnEggItem(WARSHIP, 0x6b7a8a, 0x22d3ee, new Item.Settings()));
        Item enemy = Registry.register(Registries.ITEM, id("rival_egg"),
                new SpawnEggItem(RIVAL, 0x3a2020, 0xef4444, new Item.Settings()));
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.SPAWN_EGGS).register(e -> {
            e.add(friendly);
            e.add(enemy);
        });

        // Server yang memutuskan boleh tembak atau tidak
        ServerPlayNetworking.registerGlobalReceiver(FIRE_PACKET, (server, player, handler, buf, sender) -> {
            int weapon = buf.readByte();
            server.execute(() -> {
                if (player.getVehicle() instanceof WarshipEntity s && s.getControllingPassenger() == player
                        && weapon >= 0 && weapon <= 2) {
                    s.fire(weapon, player.getRotationVec(1.0f));
                }
            });
        });
    }
}
