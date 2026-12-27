package anightdazingzoroark.riftlib.hitbox;

import anightdazingzoroark.riftlib.core.IAnimatable;
import anightdazingzoroark.riftlib.core.manager.AbstractAnimationDataAdvancedEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import org.jetbrains.annotations.NotNull;

public interface IOffenseHitboxUser<T extends Entity & IAnimatable<? extends AbstractAnimationDataAdvancedEntity<?, ?>> & IOffenseHitboxUser<?>> {
    /**
     * Get the offense hitbox list, which is where offense hitboxes are stored and managed
     * */
    @NotNull
    OffenseHitboxList<T> getOffenseHitboxes();

    default void attackEntityWithHitbox(@NotNull Entity target) {
        if (this instanceof EntityLivingBase living) living.attackEntityAsMob(target);
    }
}
