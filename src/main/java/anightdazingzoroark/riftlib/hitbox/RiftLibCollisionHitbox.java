package anightdazingzoroark.riftlib.hitbox;

import anightdazingzoroark.riftlib.core.IAnimatable;
import anightdazingzoroark.riftlib.core.manager.AbstractAnimationDataAdvancedEntity;
import anightdazingzoroark.riftlib.model.AnimatedBoundingBox;
import net.minecraft.entity.Entity;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.AxisAlignedBB;
import org.jetbrains.annotations.NotNull;

import java.util.Arrays;

/** A named region of its owner's current pose. No world registration or entity ID. */
public class RiftLibCollisionHitbox<T extends Entity & IAnimatable<? extends AbstractAnimationDataAdvancedEntity<?, ?>> & IMultiHitboxUser<?>> implements IHitbox<T> {
    private final T parent;
    private final AnimatedBoundingBox boundingBox;
    private OrientedBox shape;
    private boolean disabled;

    public RiftLibCollisionHitbox(@NotNull T parent, @NotNull AnimatedBoundingBox boundingBox, @NotNull OrientedBox shape) {
        this.parent = parent;
        this.boundingBox = boundingBox;
        this.shape = shape;
    }

    @Override
    @NotNull
    public T getParent() {
        return this.parent;
    }

    @Override
    @NotNull
    public AnimatedBoundingBox getBoundingBox() {
        return this.boundingBox;
    }

    public boolean hasHitboxTag(@NotNull String name) {
        return Arrays.asList(this.boundingBox.getTags()).contains(name);
    }

    public void setDisabled(boolean value) {
        this.disabled = value;
    }

    public boolean isDisabled() {
        return this.disabled || !this.shape.hasVolume();
    }

    @NotNull
    public OrientedBox shape() {
        return this.shape;
    }

    public void setShape(@NotNull OrientedBox shape) {
        this.shape = shape;
    }

    @NotNull
    public AxisAlignedBB getEntityBoundingBox() {
        return this.shape.bounds();
    }

    @SuppressWarnings("unchecked")
    public float multiplier(@NotNull DamageSource source) {
        return ((IMultiHitboxUser<T>) this.parent).hitboxDamageMultiplier(this, source);
    }
}
