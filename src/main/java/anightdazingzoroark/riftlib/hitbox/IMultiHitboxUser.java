package anightdazingzoroark.riftlib.hitbox;

import anightdazingzoroark.riftlib.core.IAnimatable;
import anightdazingzoroark.riftlib.core.manager.AbstractAnimationDataAdvancedEntity;
import net.minecraft.entity.Entity;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;
import org.jetbrains.annotations.NotNull;

public interface IMultiHitboxUser<T extends Entity & IAnimatable<? extends AbstractAnimationDataAdvancedEntity<?, ?>> & IMultiHitboxUser<?>> {
    /**
     * Get the parent. Must always return the entity its being implemented in.
     * */
    @NotNull
    T getMultiHitboxUser();

    /**
     * Get the multihitbox list, which is where hitboxes are stored and managed
     * */
    @NotNull
    MultiHitboxList<T> getMultiHitboxList();

    /**
     * Can be overriden to manage the damage multiplier of specific parts
     * */
    default float hitboxDamageMultiplier(RiftLibCollisionHitbox<T> collisionHitbox, DamageSource source) {
        return 1f;
    }

    default World getWorld() {
        return this.getMultiHitboxUser().world;
    }
}
