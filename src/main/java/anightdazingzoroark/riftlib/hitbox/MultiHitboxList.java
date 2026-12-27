package anightdazingzoroark.riftlib.hitbox;

import anightdazingzoroark.riftlib.core.IAnimatable;
import anightdazingzoroark.riftlib.core.manager.AbstractAnimationDataAdvancedEntity;
import anightdazingzoroark.riftlib.model.AnimatedBoundingBox;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.Vec3d;
import net.minecraft.entity.Entity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.function.Consumer;


/**
 * Utility class to manage collisionHitboxes on an IMultiHitboxUser instance
 * */
public class MultiHitboxList<T extends Entity & IAnimatable<? extends AbstractAnimationDataAdvancedEntity<?, ?>> & IMultiHitboxUser<?>> {
    @NotNull
    private final T multiHitboxUser;
    @NotNull
    private final AbstractAnimationDataAdvancedEntity<?, ?> animData;
    private final Map<String, RiftLibCollisionHitbox<T>> collisionHitboxes = new LinkedHashMap<>();
    private HitboxBounds bounds;
    private final Map<String, List<RiftLibCollisionHitbox<T>>> collisionHitboxesByTag = new HashMap<>();
    private final Map<String, RiftLibOffenseHitbox<T>> offenseHitboxes = new HashMap<>();
    private final Map<String, List<RiftLibOffenseHitbox<T>>> offenseHitboxesByTag = new HashMap<>();

    public MultiHitboxList(@NotNull T multiHitboxUser, @NotNull AbstractAnimationDataAdvancedEntity<?, ?> animData) {
        this.multiHitboxUser = multiHitboxUser;
        this.animData = animData;
    }

    public void updateHitboxes() {
        this.updateCollisionHitboxes();
        this.updateOffenseHitboxes();
    }

    public void updateCollisionHitboxes() {
        if (this.animData.getBoundingBoxesRecentlyUpdated()) {
            this.collisionHitboxes.clear();
            this.collisionHitboxesByTag.clear();
        }
        Vec3d position = this.multiHitboxUser.getPositionVector();
        AnimatedBoundingBox.Pose pose = new AnimatedBoundingBox.Pose(this.animData.getScale(), this.animData.getModelYaw(),
                name -> {
                    if (!this.animData.getBoneSnapshotCollection().containsKey(name)) return null;
                    return this.animData.getBoneSnapshotCollection().get(name).getRight();
                });
        AxisAlignedBB union = null;
        for (AnimatedBoundingBox box : this.animData.getAnimatedBoundingBoxes().values()) {
            if (!box.canDoCollisions()) continue;
            OrientedBox shape = box.getWorldSpaceBox(position, pose);
            RiftLibCollisionHitbox<T> part = this.collisionHitboxes.get(box.getName());
            if (part == null) {
                part = new RiftLibCollisionHitbox<>(this.multiHitboxUser, box, shape);
                this.collisionHitboxes.put(box.getName(), part);
                for (String tag : box.getTags()) {
                    this.collisionHitboxesByTag.computeIfAbsent(tag, key -> new ArrayList<>()).add(part);
                }
            }
            else part.setShape(shape);
            union = union == null ? shape.bounds() : union.union(shape.bounds());
        }
        this.bounds = union == null ? null : new HitboxBounds(union, this.parts(), 0D);
    }

    public void updateOffenseHitboxes() {
        if (this.multiHitboxUser.world.isRemote) return;
        for (RiftLibOffenseHitbox<T> offenseHitbox : List.copyOf(this.offenseHitboxes.values())) {
            offenseHitbox.onUpdate();
        }
    }

    @Nullable
    public HitboxBounds bounds() {
        return this.bounds;
    }

    @NotNull
    public Collection<RiftLibCollisionHitbox<T>> parts() {
        return Collections.unmodifiableCollection(this.collisionHitboxes.values());
    }

    @NotNull
    public RiftLibCollisionHitbox<T> getCollisionHitboxByName(@NotNull String name) {
        RiftLibCollisionHitbox<T> collisionHitbox = this.collisionHitboxes.get(name);
        if (collisionHitbox == null) {
            throw new IllegalArgumentException("Given name " + name + " does not correspond to any collision hitbox on this entity!");
        }
        return collisionHitbox;
    }

    public boolean hasCollisionHitboxes() {
        return !this.collisionHitboxes.isEmpty();
    }

    public boolean hasCollisionHitboxByName(@NotNull String name) {
        return this.collisionHitboxes.containsKey(name);
    }

    @NotNull
    public List<RiftLibCollisionHitbox<T>> getCollisionHitboxesByTag(@NotNull String tagName) {
        List<RiftLibCollisionHitbox<T>> hitboxList = this.collisionHitboxesByTag.get(tagName);
        if (hitboxList == null) {
            throw new IllegalArgumentException("Given tag " + tagName + " does not correspond to any tags for collision collisionHitboxes on this entity!");
        }
        return List.copyOf(hitboxList);
    }

    /**
     * create an offense hitbox that lasts forever
     * */
    public boolean createOffenseHitboxByName(@NotNull String name) {
        return this.createOffenseHitboxByName(name, -1);
    }

    public boolean createOffenseHitboxByName(@NotNull String name, int maxLifetime) {
        return this.createOffenseHitboxByName(name, maxLifetime, null);
    }

    public boolean createOffenseHitboxByName(@NotNull String name, @Nullable Consumer<Entity> hitEffect) {
        return this.createOffenseHitboxByName(name, -1, hitEffect);
    }

    public boolean createOffenseHitboxByName(@NotNull String name, int maxLifetime, @Nullable Consumer<Entity> hitEffect) {
        for (AnimatedBoundingBox animatedBoundingBox : this.animData.getAnimatedBoundingBoxes().values()) {
            if (!animatedBoundingBox.getName().equals(name)) continue;
            this.createOffenseHitbox(animatedBoundingBox, new HashSet<>(), maxLifetime, hitEffect);
            return true;
        }
        return false;
    }

    /**
     * create offense hitboxes by tag that last forever
     * */
    public boolean createOffenseHitboxesByTag(@NotNull String tagName) {
        return this.createOffenseHitboxesByTag(tagName, -1);
    }

    public boolean createOffenseHitboxesByTag(@NotNull String tagName, int maxLifetime) {
        return this.createOffenseHitboxesByTag(tagName, maxLifetime, null);
    }

    public boolean createOffenseHitboxesByTag(@NotNull String tagName, @Nullable Consumer<Entity> hitEffect) {
        return this.createOffenseHitboxesByTag(tagName, -1, hitEffect);
    }

    public boolean createOffenseHitboxesByTag(@NotNull String tagName, int maxLifetime, @Nullable Consumer<Entity> hitEffect) {
        if (!this.animData.getAnimatedBoundingBoxesByTag().containsKey(tagName)) return false;

        List<AnimatedBoundingBox> animatedBoundingBoxes = this.animData.getAnimatedBoundingBoxesByTag().get(tagName);
        Set<Integer> alreadyHitEntities = new HashSet<>();
        for (AnimatedBoundingBox animatedBoundingBox : animatedBoundingBoxes) {
            this.createOffenseHitbox(animatedBoundingBox, alreadyHitEntities, maxLifetime, hitEffect);
        }
        return true;
    }

    private void createOffenseHitbox(
            @NotNull AnimatedBoundingBox animatedBoundingBox, @NotNull Set<Integer> alreadyHitEntities,
            int maxLifetime, @Nullable Consumer<Entity> hitEffect
    ) {
        RiftLibOffenseHitbox<T> offenseHitbox = new RiftLibOffenseHitbox<>(
                this.multiHitboxUser, animatedBoundingBox, alreadyHitEntities, maxLifetime, hitEffect
        );
        RiftLibOffenseHitbox<T> previous = this.offenseHitboxes.put(animatedBoundingBox.getName(), offenseHitbox);
        if (previous != null) {
            previous.kill();
            for (List<RiftLibOffenseHitbox<T>> entries : this.offenseHitboxesByTag.values()) entries.remove(previous);
        }
        for (String tag : animatedBoundingBox.getTags()) {
            this.offenseHitboxesByTag.computeIfAbsent(tag, key -> new ArrayList<>()).add(offenseHitbox);
        }
        offenseHitbox.onUpdate();
    }

    public boolean removeOffenseHitboxByName(@NotNull String name) {
        RiftLibOffenseHitbox<T> offenseHitbox = this.offenseHitboxes.remove(name);
        if (offenseHitbox == null) return false;
        offenseHitbox.onUpdate();
        offenseHitbox.kill();
        for (List<RiftLibOffenseHitbox<T>> offenseHitboxList : this.offenseHitboxesByTag.values()) {
            offenseHitboxList.remove(offenseHitbox);
        }
        return true;
    }

    public boolean removeOffenseHitboxesByTag(@NotNull String tagName) {
        List<RiftLibOffenseHitbox<T>> offenseHitboxList = this.offenseHitboxesByTag.remove(tagName);
        if (offenseHitboxList == null) return false;

        for (RiftLibOffenseHitbox<T> offenseHitbox : offenseHitboxList) {
            offenseHitbox.onUpdate();
            offenseHitbox.kill();
            this.offenseHitboxes.remove(offenseHitbox.getBoundingBox().getName(), offenseHitbox);
        }
        for (List<RiftLibOffenseHitbox<T>> entries : this.offenseHitboxesByTag.values()) entries.removeAll(offenseHitboxList);
        this.offenseHitboxesByTag.values().removeIf(List::isEmpty);
        return true;
    }
}
