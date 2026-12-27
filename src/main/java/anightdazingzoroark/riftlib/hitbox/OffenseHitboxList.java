package anightdazingzoroark.riftlib.hitbox;

import anightdazingzoroark.riftlib.core.IAnimatable;
import anightdazingzoroark.riftlib.core.manager.AbstractAnimationDataAdvancedEntity;
import anightdazingzoroark.riftlib.model.AnimatedBoundingBox;
import net.minecraft.entity.Entity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Utility class to manage offense hitboxes on an IOffenseHitboxUser instance
 * */
public class OffenseHitboxList<T extends Entity & IAnimatable<? extends AbstractAnimationDataAdvancedEntity<?, ?>> & IOffenseHitboxUser<?>> {
    private final T owner;
    protected final Map<String, RiftLibOffenseHitbox<T>> active = new LinkedHashMap<>();

    public OffenseHitboxList(@NotNull T owner) {
        this.owner = owner;
    }

    public boolean createOffenseHitboxByName(@NotNull String name) {
        return this.createOffenseHitboxByName(name, -1, null);
    }

    public boolean createOffenseHitboxByName(@NotNull String name, int lifetime) {
        return this.createOffenseHitboxByName(name, lifetime, null);
    }

    public boolean createOffenseHitboxByName(@NotNull String name, @Nullable Consumer<Entity> hitEffect) {
        return this.createOffenseHitboxByName(name, -1, hitEffect);
    }

    public boolean createOffenseHitboxByName(@NotNull String name, int lifetime, @Nullable Consumer<Entity> hitEffect) {
        if (this.owner.world.isRemote || !this.owner.isEntityAlive()) return false;
        AnimatedBoundingBox box = this.owner.getAnimationData().getAnimatedBoundingBoxes().get(name);
        if (box == null) return false;
        this.activate(box, new HashSet<>(), lifetime, hitEffect);
        return true;
    }

    public boolean createOffenseHitboxesByTag(@NotNull String tag) {
        return this.createOffenseHitboxesByTag(tag, -1, null);
    }

    public boolean createOffenseHitboxesByTag(@NotNull String tag, int lifetime) {
        return this.createOffenseHitboxesByTag(tag, lifetime, null);
    }

    public boolean createOffenseHitboxesByTag(@NotNull String tag, @Nullable Consumer<Entity> hitEffect) {
        return this.createOffenseHitboxesByTag(tag, -1, hitEffect);
    }

    public boolean createOffenseHitboxesByTag(@NotNull String tag, int lifetime, @Nullable Consumer<Entity> hitEffect) {
        if (this.owner.world.isRemote || !this.owner.isEntityAlive()) return false;
        List<AnimatedBoundingBox> boxes = this.owner.getAnimationData().getAnimatedBoundingBoxesByTag().get(tag);
        if (boxes == null || boxes.isEmpty()) return false;
        Set<Integer> victims = new HashSet<>();
        for (AnimatedBoundingBox box : boxes) this.activate(box, victims, lifetime, hitEffect);
        return true;
    }

    private void activate(
            @NotNull AnimatedBoundingBox box, @NotNull Set<Integer> victims, int lifetime,
            @Nullable Consumer<Entity> hitEffect
    ) {
        RiftLibOffenseHitbox<T> attack = new RiftLibOffenseHitbox<>(this.owner, box, victims, lifetime, hitEffect);
        RiftLibOffenseHitbox<T> previous = this.active.put(box.getName(), attack);
        if (previous != null) previous.kill();
    }

    public boolean removeOffenseHitboxByName(@NotNull String name) {
        RiftLibOffenseHitbox<T> removed = this.active.remove(name);
        if (removed == null) return false;
        removed.kill();
        return true;
    }

    public boolean removeOffenseHitboxesByTag(@NotNull String tag) {
        return this.active.values().removeIf(attack -> {
            if (!Arrays.asList(attack.getBoundingBox().getTags()).contains(tag)) return false;
            attack.kill();
            return true;
        });
    }

    public void clear() {
        this.active.values().forEach(RiftLibOffenseHitbox::kill);
        this.active.clear();
    }
}
