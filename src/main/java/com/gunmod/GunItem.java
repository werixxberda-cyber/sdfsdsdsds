package com.gunmod;

import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

public class GunItem extends Item {
    private final float damage;        // урон одной пули/дробинки
    private final int cooldownTicks;   // задержка между выстрелами
    private final int pellets;         // сколько лучей за выстрел
    private final double spread;       // разброс
    private final double range;        // дальность в блоках
    private final int ammoCost;        // патронов за выстрел
    private final SoundEvent shotSound;
    private final float shotPitch;

    public GunItem(Settings settings, float damage, int cooldownTicks, int pellets, double spread,
                   double range, int ammoCost, SoundEvent shotSound, float shotPitch) {
        super(settings);
        this.damage = damage;
        this.cooldownTicks = cooldownTicks;
        this.pellets = pellets;
        this.spread = spread;
        this.range = range;
        this.ammoCost = ammoCost;
        this.shotSound = shotSound;
        this.shotPitch = shotPitch;
    }

    @Override
    public ActionResult use(World world, PlayerEntity player, Hand hand) {
        ItemStack gun = player.getStackInHand(hand);
        boolean creative = player.isCreative();

        if (!creative && countAmmo(player) < ammoCost) {
            player.getItemCooldownManager().set(gun, 10);
            if (world instanceof ServerWorld) {
                world.playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.BLOCK_DISPENSER_FAIL, SoundCategory.PLAYERS, 0.8f, 1.6f);
                player.sendMessage(Text.translatable("message.gunmod.no_ammo"), true);
            }
            return ActionResult.FAIL;
        }

        player.getItemCooldownManager().set(gun, cooldownTicks);

        if (world instanceof ServerWorld serverWorld) {
            if (!creative) {
                takeAmmo(player, ammoCost);
            }
            shoot(serverWorld, player);
        }
        return ActionResult.SUCCESS;
    }

    private void shoot(ServerWorld world, PlayerEntity player) {
        world.playSound(null, player.getX(), player.getEyeY(), player.getZ(), shotSound,
                SoundCategory.PLAYERS, 1.0f, shotPitch + (world.getRandom().nextFloat() - 0.5f) * 0.1f);

        Vec3d start = player.getEyePos();
        Vec3d look = player.getRotationVec(1.0f);
        Map<LivingEntity, Float> hits = new LinkedHashMap<>();

        for (int i = 0; i < pellets; i++) {
            Vec3d dir = look;
            if (spread > 0) {
                dir = look.add(
                        world.getRandom().nextGaussian() * spread,
                        world.getRandom().nextGaussian() * spread,
                        world.getRandom().nextGaussian() * spread).normalize();
            }
            LivingEntity target = fireRay(world, player, start, dir, pellets == 1);
            if (target != null) {
                hits.merge(target, damage, Float::sum);
            }
        }

        // Урон по каждой цели считается один раз за выстрел (все дробинки суммируются)
        DamageSource source = world.getDamageSources().playerAttack(player);
        for (Map.Entry<LivingEntity, Float> hit : hits.entrySet()) {
            LivingEntity target = hit.getKey();
            target.timeUntilRegen = 0; // чтобы быстрые выстрелы не гасились кадрами неуязвимости
            target.damage(world, source, hit.getValue());
        }

        Vec3d muzzle = start.add(look.multiply(0.8));
        world.spawnParticles(ParticleTypes.SMOKE, muzzle.x, muzzle.y - 0.15, muzzle.z,
                4, 0.05, 0.05, 0.05, 0.01);
    }

    /** Пускает луч, возвращает пораженное существо (или null). */
    private LivingEntity fireRay(ServerWorld world, PlayerEntity player, Vec3d start, Vec3d dir, boolean tracer) {
        Vec3d end = start.add(dir.multiply(range));

        BlockHitResult blockHit = world.raycast(new RaycastContext(start, end,
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, player));
        boolean hitBlock = blockHit.getType() != HitResult.Type.MISS;
        if (hitBlock) {
            end = blockHit.getPos();
        }

        LivingEntity target = null;
        Vec3d targetPos = null;
        double best = Double.MAX_VALUE;
        Box area = new Box(start, end).expand(1.0);
        for (Entity entity : world.getOtherEntities(player, area,
                e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator())) {
            Optional<Vec3d> pos = entity.getBoundingBox().expand(0.1).raycast(start, end);
            if (pos.isPresent()) {
                double dist = start.squaredDistanceTo(pos.get());
                if (dist < best) {
                    best = dist;
                    target = (LivingEntity) entity;
                    targetPos = pos.get();
                }
            }
        }

        if (target != null) {
            end = targetPos;
            world.spawnParticles(ParticleTypes.CRIT, end.x, end.y, end.z, 6, 0.1, 0.1, 0.1, 0.2);
        } else if (hitBlock) {
            world.spawnParticles(ParticleTypes.SMOKE, end.x, end.y, end.z, 3, 0.05, 0.05, 0.05, 0.01);
        }

        if (tracer) {
            double length = start.distanceTo(end);
            for (double d = 2.0; d < length; d += 2.0) {
                Vec3d p = start.add(dir.multiply(d));
                world.spawnParticles(ParticleTypes.CRIT, p.x, p.y, p.z, 1, 0.0, 0.0, 0.0, 0.0);
            }
        }
        return target;
    }

    private static int countAmmo(PlayerEntity player) {
        PlayerInventory inv = player.getInventory();
        int total = 0;
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = inv.getStack(i);
            if (stack.isOf(ModItems.BULLET)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static void takeAmmo(PlayerEntity player, int amount) {
        PlayerInventory inv = player.getInventory();
        for (int i = 0; i < inv.size() && amount > 0; i++) {
            ItemStack stack = inv.getStack(i);
            if (stack.isOf(ModItems.BULLET)) {
                int take = Math.min(amount, stack.getCount());
                stack.decrement(take);
                amount -= take;
            }
        }
    }
}
