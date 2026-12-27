package id.kapalperang;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import java.util.UUID;

public final class Interior {
    private static final RegistryKey<World> DIM = RegistryKey.of(RegistryKeys.WORLD, KapalPerang.id("interior"));

    public static void enter(ServerPlayerEntity player, WarshipEntity ship) {
        ServerWorld world = player.getServer().getWorld(DIM);
        if (world == null) {
            player.sendMessage(Text.literal("Dimensi interior tidak ditemukan"), true);
            return;
        }
        int h = ship.getUuid().hashCode();
        BlockPos o = new BlockPos((h & 1023) * 64, 64, ((h >>> 10) & 1023) * 64);
        if (world.getBlockState(o).isAir()) build(world, o);

        // Simpan jalan pulang di tag pemain (tetap ada setelah restart)
        player.getCommandTags().removeIf(t -> t.startsWith("kp;"));
        player.getCommandTags().add("kp;" + ship.getUuid() + ";"
                + player.getServerWorld().getRegistryKey().getValue() + ";"
                + ship.getX() + ";" + (ship.getY() + 4) + ";" + ship.getZ());
        player.stopRiding();
        player.teleport(world, o.getX() + 3.5, o.getY() + 1, o.getZ() + 5.5, -90, 0);
    }

    private static String[] ticket(PlayerEntity player) {
        return player.getCommandTags().stream().filter(t -> t.startsWith("kp;"))
                .findFirst().map(t -> t.split(";")).orElse(null);
    }

    private static Entity findShip(ServerPlayerEntity player, String[] t) {
        ServerWorld w = player.getServer().getWorld(
                RegistryKey.of(RegistryKeys.WORLD, new net.minecraft.util.Identifier(t[2])));
        return w == null ? null : w.getEntity(UUID.fromString(t[1]));
    }

    private static void exit(ServerPlayerEntity player) {
        String[] t = ticket(player);
        if (t == null) {
            var s = player.getServer().getOverworld().getLevelProperties();
            player.teleport(player.getServer().getOverworld(), s.getSpawnX(), s.getSpawnY(), s.getSpawnZ(), 0, 0);
            return;
        }
        ServerWorld w = player.getServer().getWorld(
                RegistryKey.of(RegistryKeys.WORLD, new net.minecraft.util.Identifier(t[2])));
        if (w == null) w = player.getServer().getOverworld();
        Entity ship = findShip(player, t);
        double x = ship != null ? ship.getX() : Double.parseDouble(t[3]);
        double y = ship != null ? ship.getY() + 4 : Double.parseDouble(t[4]);
        double z = ship != null ? ship.getZ() : Double.parseDouble(t[5]);
        player.teleport(w, x, y, z, player.getYaw(), 0);
    }

    // Ruang 17 x 11: anjungan di depan, ruang mesin di belakang
    private static void build(ServerWorld world, BlockPos o) {
        for (int x = 0; x <= 16; x++) for (int y = 0; y <= 5; y++) for (int z = 0; z <= 10; z++) {
            boolean shell = x == 0 || x == 16 || z == 0 || z == 10 || y == 5;
            boolean divider = x == 9 && !(z >= 4 && z <= 6 && y <= 3);
            Block b = y == 0 ? Blocks.GRAY_CONCRETE
                    : y == 5 && x % 3 == 2 && z % 3 == 2 ? Blocks.SEA_LANTERN
                    : shell || divider ? Blocks.LIGHT_GRAY_CONCRETE : Blocks.AIR;
            world.setBlockState(o.add(x, y, z), b.getDefaultState());
        }
        put(world, o, 1, 1, 5, KapalPerang.HATCH);
        // Anjungan
        for (int x = 2; x <= 7; x++) put(world, o, x, 2, 1, Blocks.BLACK_STAINED_GLASS);
        put(world, o, 3, 1, 1, Blocks.CARTOGRAPHY_TABLE);
        put(world, o, 4, 1, 1, Blocks.LECTERN);
        put(world, o, 5, 1, 1, Blocks.CRAFTING_TABLE);
        put(world, o, 3, 1, 9, Blocks.CHEST);
        put(world, o, 5, 1, 9, Blocks.SMOKER);
        for (int x = 6; x <= 8; x++) put(world, o, x, 1, 9, Blocks.BLUE_WOOL);
        // Ruang mesin
        for (int x = 11; x <= 14; x++) {
            put(world, o, x, 1, 1, Blocks.BLAST_FURNACE);
            put(world, o, x, 1, 9, Blocks.IRON_BLOCK);
        }
        put(world, o, 15, 1, 5, KapalPerang.CONSOLE);
        put(world, o, 15, 1, 3, Blocks.ANVIL);
        if (world.getBlockEntity(o.add(3, 1, 9)) instanceof ChestBlockEntity chest) {
            chest.setStack(0, new ItemStack(Items.IRON_INGOT, 32));
            chest.setStack(1, new ItemStack(Items.COOKED_BEEF, 32));
            chest.setStack(2, new ItemStack(Items.COAL, 32));
        }
    }

    private static void put(ServerWorld world, BlockPos o, int x, int y, int z, Block block) {
        world.setBlockState(o.add(x, y, z), block.getDefaultState());
    }

    public static class HatchBlock extends Block {
        public HatchBlock(Settings settings) { super(settings); }

        @Override
        public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player,
                                  Hand hand, BlockHitResult hit) {
            if (player instanceof ServerPlayerEntity p) exit(p);
            return ActionResult.success(world.isClient);
        }
    }

    public static class ConsoleBlock extends Block {
        public ConsoleBlock(Settings settings) { super(settings); }

        @Override
        public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player,
                                  Hand hand, BlockHitResult hit) {
            if (player instanceof ServerPlayerEntity p && hand == Hand.MAIN_HAND) repair(p, world, pos);
            return ActionResult.success(world.isClient);
        }

        private void repair(ServerPlayerEntity player, World world, BlockPos pos) {
            String[] t = ticket(player);
            Entity e = t == null ? null : findShip(player, t);
            if (!(e instanceof WarshipEntity ship)) {
                player.sendMessage(Text.literal("Kapal tidak terjangkau"), true);
                return;
            }
            ItemStack held = player.getMainHandStack();
            if (held.isOf(Items.IRON_INGOT) && ship.getHealth() < ship.getMaxHealth()) {
                held.decrement(1);
                ship.heal(25);
                world.playSound(null, pos, SoundEvents.ENTITY_IRON_GOLEM_REPAIR, SoundCategory.BLOCKS, 1, 1);
            }
            player.sendMessage(Text.literal("Lambung: " + (int) ship.getHealth() + "/"
                    + (int) ship.getMaxHealth() + " (pegang ingot besi untuk perbaiki)"), true);
        }
    }
}
