package anightdazingzoroark.riftlib.hitbox;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class HitboxTicker {
    private static final Map<World, List<Entity>> OWNERS = new ConcurrentHashMap<>();
    public static final ScopedValue<RiftLibCollisionHitbox<?>> STRUCK_PART = ScopedValue.newInstance();

    public static final ScopedValue<Map<Entity, RiftLibCollisionHitbox<?>>> RAY_PARTS = ScopedValue.newInstance();

    @NotNull
    public static List<Entity> owners(@NotNull World world) {
        return OWNERS.getOrDefault(world, List.of());
    }

    private static void tickWorld(@NotNull World world) {
        List<Entity> owners = new ArrayList<>();
        List<RiftLibOffenseHitbox<?>> attacks = new ArrayList<>();
        for (Entity entity : world.loadedEntityList) {
            if (entity instanceof IMultiHitboxUser<?> user && entity.isEntityAlive()) {
                user.getMultiHitboxList().updateHitboxes();
                owners.add(entity);
            }
            if (!world.isRemote && entity instanceof IOffenseHitboxUser<?> attacker) {
                OffenseHitboxList<?> hitboxes = attacker.getOffenseHitboxes();
                if (hitboxes.active.isEmpty()) continue;
                if (!entity.isEntityAlive()) hitboxes.clear();
                else attacks.addAll(hitboxes.active.values());
            }
        }
        OWNERS.put(world, List.copyOf(owners));
        // Snapshot before callbacks so a replacement cannot tick twice or be removed with its predecessor.
        for (RiftLibOffenseHitbox<?> attack : attacks) {
            attack.onUpdate();
            if (attack.isDead()) {
                attack.getParent().getOffenseHitboxes().active.remove(attack.getBoundingBox().getName(), attack);
            }
        }
    }

    public static class Server {
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void tickHitboxes(@NotNull TickEvent.WorldTickEvent event) {
            if (!event.side.isClient() && event.phase == TickEvent.Phase.END) tickWorld(event.world);
        }

        @SubscribeEvent
        public void onWorldUnload(@NotNull WorldEvent.Unload event) {
            OWNERS.remove(event.getWorld());
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void onHurt(@NotNull LivingHurtEvent event) {
            Entity target = event.getEntityLiving();
            if (!(target instanceof IMultiHitboxUser<?> user) || target.world.isRemote) return;
            HitboxBounds bounds = user.getMultiHitboxList().bounds();
            if (bounds == null) return;
            DamageSource source = event.getSource();
            Entity direct = source.getImmediateSource();
            if (direct == null || source.isExplosion()) return;
            if (target.isPassenger(direct) || source.getTrueSource() != null && target.isPassenger(source.getTrueSource())) {
                event.setCanceled(true);
                return;
            }
            RiftLibCollisionHitbox<?> part = STRUCK_PART.isBound() ? STRUCK_PART.get() : null;
            if (RAY_PARTS.isBound() && (part == null || part.getParent() != target)) part = RAY_PARTS.get().get(target);
            if (part == null || part.getParent() != target) {
                RayTraceResult hit;
                if (source.isProjectile()) {
                    Vec3d start = direct.getPositionVector();
                    hit = bounds.grow(0.3D).calculateIntercept(start, start.add(direct.motionX, direct.motionY, direct.motionZ));
                }
                else if (direct instanceof EntityPlayer player && "player".equals(source.getDamageType())) {
                    Vec3d start = player.getPositionEyes(1F);
                    hit = bounds.grow(target.getCollisionBorderSize()).calculateIntercept(start, start.add(player.getLookVec().scale(6D)));
                }
                else return;
                if (hit == null || !(hit.hitInfo instanceof RiftLibCollisionHitbox<?> selected)) return;
                part = selected;
            }
            event.setAmount(event.getAmount() * part.multiplier(source));
        }
    }

    @SideOnly(Side.CLIENT)
    public static class Client {
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void tickHitboxes(@NotNull TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END || Minecraft.getMinecraft().isGamePaused()) return;
            World world = Minecraft.getMinecraft().world;
            if (world != null) tickWorld(world);
        }
    }
}
