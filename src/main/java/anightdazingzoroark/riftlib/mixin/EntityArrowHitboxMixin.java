package anightdazingzoroark.riftlib.mixin;

import anightdazingzoroark.riftlib.hitbox.HitboxBounds;
import anightdazingzoroark.riftlib.hitbox.IMultiHitboxUser;
import com.google.common.base.Predicate;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.world.World;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.AxisAlignedBB;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

@Mixin(EntityArrow.class)
public abstract class EntityArrowHitboxMixin {
    @WrapOperation(
            method = "findEntityOnPath",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/World;getEntitiesInAABBexcluding(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/math/AxisAlignedBB;Lcom/google/common/base/Predicate;)Ljava/util/List;"
            )
    )
    private List<Entity> riftlib$includeParts(
            @NotNull World world, Entity excluded, @NotNull AxisAlignedBB area,
            Predicate<? super Entity> filter, @NotNull Operation<List<Entity>> original
    ) {
        return HitboxBounds.includeParts(world, excluded, area, filter, original.call(world, excluded, area, filter));
    }

    @WrapOperation(
            method = "findEntityOnPath",
            at = @At(
                    value = "INVOKE", ordinal = 0,
                    target = "Lnet/minecraft/entity/Entity;getEntityBoundingBox()Lnet/minecraft/util/math/AxisAlignedBB;"
            )
    )
    private AxisAlignedBB riftlib$targetBounds(@NotNull Entity target, @NotNull Operation<AxisAlignedBB> original) {
        return target instanceof IMultiHitboxUser<?> ? HitboxBounds.of(target) : original.call(target);
    }
}
