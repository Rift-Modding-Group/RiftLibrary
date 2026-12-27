package anightdazingzoroark.riftlib.hitbox;

import com.google.common.base.Predicate;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;

/**
 * Query-only view. The parent keeps its ordinary movement and terrain collision box.
 * */
public class HitboxBounds extends AxisAlignedBB {
    private final Collection<? extends RiftLibCollisionHitbox<?>> parts;
    private final double padding;

    public HitboxBounds(@NotNull AxisAlignedBB bounds, @NotNull Collection<? extends RiftLibCollisionHitbox<?>> parts, double padding) {
        super(bounds.minX, bounds.minY, bounds.minZ, bounds.maxX, bounds.maxY, bounds.maxZ);
        this.parts = parts;
        this.padding = padding;
    }

    @NotNull
    public static AxisAlignedBB of(@NotNull Entity entity) {
        if (entity instanceof IMultiHitboxUser<?> user && user.getMultiHitboxList() != null) {
            HitboxBounds bounds = user.getMultiHitboxList().bounds();
            if (bounds != null) return bounds;
        }
        return entity.getEntityBoundingBox();
    }

    @NotNull
    public static List<Entity> candidates(
            @NotNull World world, @Nullable Entity excluded, @NotNull AxisAlignedBB area,
            @Nullable Predicate<? super Entity> filter
    ) {
        return includeParts(world, excluded, area, filter, world.getEntitiesInAABBexcluding(excluded, area, filter));
    }

    @NotNull
    public Collection<? extends RiftLibCollisionHitbox<?>> parts() {
        return this.parts;
    }

    /**
     * Include long limbs whose owner's movement box lies outside vanilla's search.
     * */
    @NotNull
    public static List<Entity> includeParts(
            @NotNull World world, @Nullable Entity excluded, @NotNull AxisAlignedBB area,
            @Nullable Predicate<? super Entity> filter, @NotNull List<Entity> candidates
    ) {
        for (Entity owner : HitboxTicker.owners(world)) {
            if (owner == excluded || owner.isDead || owner.world != world || !area.intersects(of(owner))
                    || candidates.contains(owner) || filter != null && !filter.apply(owner)) continue;
            candidates.add(owner);
        }
        return candidates;
    }

    @Override
    @NotNull
    public HitboxBounds grow(double amount) {
        return new HitboxBounds(super.grow(amount), this.parts, this.padding + amount);
    }

    @Override
    public boolean contains(@NotNull Vec3d point) {
        for (RiftLibCollisionHitbox<?> part : this.parts) {
            if (!part.isDisabled() && part.shape().contains(point, this.padding)) return true;
        }
        return false;
    }

    @Override
    public boolean intersects(@NotNull AxisAlignedBB box) {
        return this.intersectingPart(box) != null;
    }

    @Nullable
    public RiftLibCollisionHitbox<?> intersectingPart(@NotNull AxisAlignedBB box) {
        if (!super.intersects(box)) return null;
        AxisAlignedBB query = this.padding == 0D ? box : box.grow(this.padding);
        for (RiftLibCollisionHitbox<?> part : this.parts) {
            if (!part.isDisabled() && part.shape().intersects(query)) return part;
        }
        return null;
    }

    @Override
    @Nullable
    public RayTraceResult calculateIntercept(@NotNull Vec3d start, @NotNull Vec3d end) {
        RayTraceResult nearest = null;
        double distance = Double.MAX_VALUE;
        for (RiftLibCollisionHitbox<?> part : this.parts) {
            if (part.isDisabled()) continue;
            RayTraceResult hit = part.shape().intercept(start, end, this.padding);
            if (hit == null) continue;
            double d = hit.hitVec.squareDistanceTo(start);
            if (d >= distance) continue;
            distance = d;
            nearest = new RayTraceResult(part.getParent(), hit.hitVec);
            nearest.hitInfo = part;
        }
        return nearest;
    }
}
