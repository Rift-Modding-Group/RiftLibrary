package anightdazingzoroark.riftlib.mixin;

import anightdazingzoroark.riftlib.hitbox.HitboxBounds;
import anightdazingzoroark.riftlib.hitbox.IMultiHitboxUser;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.entity.projectile.ProjectileHelper;
import net.minecraft.world.World;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.AxisAlignedBB;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

@Mixin(ProjectileHelper.class)
public abstract class ProjectileHelperHitboxMixin {
    @WrapOperation(
            method = "forwardsRaycast",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/World;getEntitiesWithinAABBExcludingEntity(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/math/AxisAlignedBB;)Ljava/util/List;"
            )
    )
    private static List<Entity> riftlib$includeParts(
            @NotNull World world, Entity excluded, @NotNull AxisAlignedBB area,
            @NotNull Operation<List<Entity>> original
    ) {
        return HitboxBounds.includeParts(world, excluded, area, null, original.call(world, excluded, area));
    }

    @WrapOperation(
            method = "forwardsRaycast",
            at = @At(
                    value = "INVOKE", ordinal = 1,
                    target = "Lnet/minecraft/entity/Entity;getEntityBoundingBox()Lnet/minecraft/util/math/AxisAlignedBB;"
            )
    )
    private static AxisAlignedBB riftlib$targetBounds(@NotNull Entity target, @NotNull Operation<AxisAlignedBB> original) {
        return target instanceof IMultiHitboxUser<?> ? HitboxBounds.of(target) : original.call(target);
    }
}
