package id.kapalperang;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.thrown.ThrownItemEntity;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

// Satu kelas untuk peluru, misil, torpedo. Jenisnya dilihat dari item.
public class ShellEntity extends ThrownItemEntity {
    public ShellEntity(EntityType<? extends ShellEntity> type, World world) { super(type, world); }

    @Override
    protected Item getDefaultItem() { return Items.FIRE_CHARGE; }

    private boolean isMissile() { return getStack().isOf(Items.FIREWORK_ROCKET); }
    private boolean isTorpedo() { return getStack().isOf(Items.PRISMARINE_SHARD); }

    @Override
    protected float getGravity() {
        if (isMissile()) return 0.0f;
        if (isTorpedo()) return isTouchingWater() ? 0.0f : 0.05f;
        return 0.03f;
    }

    @Override
    public void tick() {
        Vec3d before = getVelocity();
        if (getWorld() instanceof ServerWorld world && hitHull(world, before)) return;
        super.tick();
        if (isRemoved()) return;

        if (isTorpedo()) {
            Vec3d flat = new Vec3d(before.x, 0, before.z).normalize().multiply(0.8);
            setVelocity(flat.x, isTouchingWater() ? 0 : getVelocity().y, flat.z);
        } else if (isMissile()) {
            Vec3d next = before;
            if (age > 10 && getOwner() instanceof WarshipEntity ship) {
                LivingEntity t = ship.findTarget(128);
                if (t != null) {
                    Vec3d want = t.getPos().add(0, 1, 0).subtract(getPos()).normalize().multiply(1.2);
                    next = before.multiply(0.8).add(want.multiply(0.2));
                }
            }
            setVelocity(next);
        }

        if (getWorld() instanceof ServerWorld world) {
            if (isMissile()) {
                world.spawnParticles(ParticleTypes.FLAME, getX(), getY(), getZ(), 4, 0.1, 0.1, 0.1, 0.01);
                world.spawnParticles(ParticleTypes.LARGE_SMOKE, getX(), getY(), getZ(), 3, 0.1, 0.1, 0.1, 0.01);
            } else if (isTorpedo()) {
                world.spawnParticles(ParticleTypes.BUBBLE, getX(), getY(), getZ(), 8, 0.2, 0.1, 0.2, 0.05);
                world.spawnParticles(ParticleTypes.SPLASH, getX(), getY() + 0.7, getZ(), 6, 0.2, 0, 0.2, 0);
            } else {
                world.spawnParticles(ParticleTypes.SMOKE, getX(), getY(), getZ(), 2, 0, 0, 0, 0);
            }
            if (age > 200) discard();
        }
    }

    @Override
    protected boolean canHit(Entity e) {
        Entity owner = getOwner();
        return super.canHit(e) && e != owner && (owner == null || !owner.getPassengerList().contains(e));
    }

    private float power() { return isTorpedo() ? 5.0f : isMissile() ? 4.0f : 2.0f; }

    private boolean hitHull(ServerWorld world, Vec3d velocity) {
        for (WarshipEntity ship : world.getEntitiesByClass(WarshipEntity.class,
                getBoundingBox().expand(16), this::canHit)) {
            for (int i = 1; i <= 6; i++) {
                Vec3d p = getPos().add(velocity.multiply(i / 6.0));
                if (ship.hullContains(p)) {
                    setPosition(p);
                    ship.damage(getDamageSources().thrown(this, getOwner()), power() * 6);
                    detonate(world);
                    return true;
                }
            }
        }
        return false;
    }

    private void detonate(ServerWorld world) {
        world.spawnParticles(ParticleTypes.EXPLOSION_EMITTER, getX(), getY(), getZ(), 1, 0, 0, 0, 0);
        // NONE = ledakan tidak merusak blok
        world.createExplosion(this, getX(), getY(), getZ(), power(), World.ExplosionSourceType.NONE);
        discard();
    }

    @Override
    protected void onCollision(HitResult hit) {
        super.onCollision(hit);
        if (getWorld() instanceof ServerWorld world && !isRemoved()) detonate(world);
    }
}
