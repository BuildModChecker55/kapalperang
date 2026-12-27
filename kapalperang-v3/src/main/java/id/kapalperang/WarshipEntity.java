package id.kapalperang;

import java.util.Comparator;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

public class WarshipEntity extends PathAwareEntity {
    public static final int GUN = 0, MISSILE = 1, TORPEDO = 2;
    private static final int[] COOLDOWN = {15, 80, 100};
    private final int[] ready = new int[3];
    private float throttle;

    public WarshipEntity(EntityType<? extends PathAwareEntity> type, World world) {
        super(type, world);
        setPersistent();
    }

    public boolean isRival() { return getType() == KapalPerang.RIVAL; }

    public boolean isEnemy(Entity e) {
        if (e == this || !e.isAlive()) return false;
        if (isRival()) {
            return e.getType() == KapalPerang.WARSHIP
                    || (e instanceof PlayerEntity p && !p.isCreative() && !p.isSpectator());
        }
        return e.getType() == KapalPerang.RIVAL || e instanceof HostileEntity;
    }

    public LivingEntity findTarget(double range) {
        return getWorld().getEntitiesByClass(LivingEntity.class, getBoundingBox().expand(range), this::isEnemy)
                .stream().min(Comparator.comparingDouble(e -> squaredDistanceTo(e))).orElse(null);
    }

    // ---------- Naik dan masuk ----------
    @Override
    protected ActionResult interactMob(PlayerEntity player, Hand hand) {
        if (isRival()) return ActionResult.PASS;
        if (!getWorld().isClient) {
            if (player.isSneaking()) Interior.enter((ServerPlayerEntity) player, this);
            else player.startRiding(this);
        }
        return ActionResult.success(getWorld().isClient);
    }

    @Override
    public LivingEntity getControllingPassenger() {
        return !isRival() && getFirstPassenger() instanceof PlayerEntity p ? p : null;
    }

    // Pemain duduk di atas anjungan
    @Override
    protected void updatePassengerPosition(Entity passenger, Entity.PositionUpdater updater) {
        if (!hasPassenger(passenger)) return;
        Vec3d f = Vec3d.fromPolar(0, getYaw()).multiply(2.0);
        updater.accept(passenger, getX() + f.x, getY() + 3.9, getZ() + f.z);
    }

    // Area kena tembak mengikuti bentuk kapal yang panjang
    public boolean hullContains(Vec3d p) {
        Vec3d f = Vec3d.fromPolar(0, getYaw());
        Vec3d d = p.subtract(getPos());
        double along = d.x * f.x + d.z * f.z, side = d.x * f.z - d.z * f.x;
        double top = along > -6 && along < 3.5 ? 4.5 : 2.0;
        return Math.abs(along) <= 10 && Math.abs(side) <= 1.3 && d.y >= 0 && d.y <= top;
    }

    // Supaya model tidak hilang saat titik tengahnya di luar layar
    @Override
    public net.minecraft.util.math.Box getVisibilityBoundingBox() {
        return getBoundingBox().expand(10, 6, 10);
    }

    // ---------- Gerak ----------
    private void setHeading(float yaw) {
        setYaw(yaw);
        bodyYaw = yaw;
        headYaw = yaw;
    }

    @Override
    protected void tickControlled(PlayerEntity player, Vec3d input) {
        super.tickControlled(player, input);
        setHeading(getYaw() - player.sidewaysSpeed * 3.0f);
    }

    @Override
    protected Vec3d getControlledMovementInput(PlayerEntity player, Vec3d input) {
        return new Vec3d(0, 0, player.forwardSpeed);
    }

    @Override
    public void travel(Vec3d input) {
        if (!isLogicalSideForUpdatingMovement()) return;
        double power = getControllingPassenger() != null ? input.z : throttle;
        double depth = getFluidHeight(FluidTags.WATER);
        double vy = !isTouchingWater() ? -0.3 : depth > 0.7 ? 0.08 : depth < 0.5 ? -0.04 : 0;
        // Di darat hampir tidak bisa jalan
        double speed = power * (isTouchingWater() ? 0.45 : 0.03);
        Vec3d forward = Vec3d.fromPolar(0, getYaw());
        setVelocity(forward.x * speed, vy, forward.z * speed);
        move(MovementType.SELF, getVelocity());
    }

    // ---------- Senjata ----------
    public void fire(int weapon, Vec3d aim) {
        if (!(getWorld() instanceof ServerWorld world) || age < ready[weapon]) return;
        ready[weapon] = age + COOLDOWN[weapon];
        Vec3d flat = new Vec3d(aim.x, 0, aim.z).normalize();
        if (weapon == GUN) {
            Vec3d fwd = Vec3d.fromPolar(0, getYaw());
            // Meriam depan atau belakang, tergantung arah bidik
            double mount = aim.x * fwd.x + aim.z * fwd.z >= 0 ? 8.0 : -11.0;
            Vec3d from = getPos().add(fwd.multiply(mount)).add(0, 2.2, 0);
            shoot(world, Items.FIRE_CHARGE, from, aim.multiply(2.5));
            world.spawnParticles(ParticleTypes.EXPLOSION, from.x, from.y, from.z, 2, 0.3, 0.3, 0.3, 0);
            world.spawnParticles(ParticleTypes.LARGE_SMOKE, from.x, from.y, from.z, 25, 0.5, 0.5, 0.5, 0.05);
            sound(SoundEvents.ENTITY_GENERIC_EXPLODE, 2.0f, 1.6f);
        } else if (weapon == MISSILE) {
            Vec3d from = getPos().add(Vec3d.fromPolar(0, getYaw()).multiply(4.5)).add(0, 2.5, 0);
            shoot(world, Items.FIREWORK_ROCKET, from, new Vec3d(flat.x * 0.3, 0.9, flat.z * 0.3));
            world.spawnParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, from.x, from.y - 1, from.z, 30, 1, 0.3, 1, 0.02);
            sound(SoundEvents.ENTITY_FIREWORK_ROCKET_LAUNCH, 4.0f, 0.6f);
        } else {
            Vec3d from = getPos().add(flat.multiply(11)).add(0, 0.1, 0);
            shoot(world, Items.PRISMARINE_SHARD, from, flat.multiply(0.8));
            world.spawnParticles(ParticleTypes.SPLASH, from.x, from.y + 0.6, from.z, 40, 0.5, 0.2, 0.5, 0.2);
            sound(SoundEvents.ENTITY_GENERIC_SPLASH, 3.0f, 0.7f);
        }
    }

    private void shoot(ServerWorld world, net.minecraft.item.Item kind, Vec3d from, Vec3d velocity) {
        ShellEntity shell = new ShellEntity(KapalPerang.SHELL, world);
        shell.setItem(new ItemStack(kind));
        shell.setOwner(this);
        shell.setPosition(from);
        shell.setVelocity(velocity);
        world.spawnEntity(shell);
    }

    private void sound(net.minecraft.sound.SoundEvent s, float volume, float pitch) {
        getWorld().playSound(null, getBlockPos(), s, SoundCategory.HOSTILE, volume, pitch);
    }

    // ---------- AI ----------
    @Override
    protected void mobTick() {
        super.mobTick();
        if (isRival()) rivalBrain();
        else if (age % 10 == 0) pointDefense();
    }

    private void rivalBrain() {
        LivingEntity t = findTarget(96);
        if (t == null) { throttle = 0; return; }
        double dx = t.getX() - getX(), dz = t.getZ() - getZ();
        float want = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0f;
        setHeading(getYaw() + MathHelper.clamp(MathHelper.wrapDegrees(want - getYaw()), -2.0f, 2.0f));
        throttle = dx * dx + dz * dz > 2304 ? 0.5f : 0.0f;
        Vec3d aim = t.getPos().add(0, 1, 0).subtract(getPos().add(0, 2, 0)).normalize();
        if (age % 50 == 0) fire(GUN, aim);
        if (age % 160 == 0) fire(MISSILE, aim);
        if (age % 220 == 80) fire(TORPEDO, aim);
    }

    // Turret otomatis: cegat misil musuh, lalu tembak musuh dekat
    private void pointDefense() {
        ServerWorld world = (ServerWorld) getWorld();
        for (ShellEntity s : world.getEntitiesByClass(ShellEntity.class, getBoundingBox().expand(20),
                m -> m.getStack().isOf(Items.FIREWORK_ROCKET)
                        && m.getOwner() instanceof WarshipEntity w && w.isRival())) {
            if (random.nextFloat() < 0.6f) {
                world.spawnParticles(ParticleTypes.EXPLOSION, s.getX(), s.getY(), s.getZ(), 3, 0.3, 0.3, 0.3, 0);
                sound(SoundEvents.ENTITY_GENERIC_EXPLODE, 1.0f, 1.8f);
                s.discard();
                return;
            }
        }
        LivingEntity t = findTarget(24);
        if (t == null) return;
        Vec3d from = getPos().add(Vec3d.fromPolar(0, getYaw()).multiply(-2.9)).add(0, 2.8, 0);
        Vec3d aim = t.getPos().add(0, t.getHeight() / 2, 0).subtract(from).normalize();
        shoot(world, Items.FIRE_CHARGE, from.add(aim.multiply(2)), aim.multiply(3.0));
    }

    // ---------- Nyawa ----------
    @Override
    public boolean damage(DamageSource source, float amount) {
        Entity attacker = source.getAttacker();
        if (source.isIn(DamageTypeTags.IS_DROWNING)) return false;
        if (attacker != null && (attacker == this || hasPassenger(attacker))) return false;
        return super.damage(source, amount);
    }

    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        if (getWorld() instanceof ServerWorld world) {
            world.spawnParticles(ParticleTypes.EXPLOSION_EMITTER, getX(), getY() + 2, getZ(), 5, 3, 1, 3, 0);
            sound(SoundEvents.ENTITY_GENERIC_EXPLODE, 6.0f, 0.5f);
            dropStack(new ItemStack(Items.IRON_BLOCK, 4));
        }
    }

    @Override
    public boolean isPushable() { return false; }

    @Override
    public boolean canImmediatelyDespawn(double distanceSquared) { return false; }
}
