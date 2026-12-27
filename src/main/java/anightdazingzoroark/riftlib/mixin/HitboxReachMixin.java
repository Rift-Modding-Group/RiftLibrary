package anightdazingzoroark.riftlib.mixin;

import anightdazingzoroark.riftlib.hitbox.HitboxBounds;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(NetHandlerPlayServer.class)
public abstract class HitboxReachMixin {
    @WrapOperation(
            method = "processUseEntity",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/player/EntityPlayerMP;getDistanceSq(Lnet/minecraft/entity/Entity;)D"
            )
    )
    private double riftlib$partDistance(@NotNull EntityPlayerMP player, @NotNull Entity target, @NotNull Operation<Double> original) {
        AxisAlignedBB bounds = HitboxBounds.of(target);
        if (!(bounds instanceof HitboxBounds)) return original.call(player, target);
        if (player.isRidingSameEntity(target)) return Double.MAX_VALUE;
        Vec3d start = player.getPositionEyes(1F);
        Vec3d end = start.add(player.getLookVec().scale(6D));
        RayTraceResult hit = bounds.grow(target.getCollisionBorderSize()).calculateIntercept(start, end);
        if (hit == null || player.world.rayTraceBlocks(start, hit.hitVec, false, true, false) != null) return Double.MAX_VALUE;
        return start.squareDistanceTo(hit.hitVec);
    }
}
