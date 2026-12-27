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

    public MultiHitboxList(@NotNull T multiHitboxUser, @NotNull AbstractAnimationDataAdvancedEntity<?, ?> animData) {
        this.multiHitboxUser = multiHitboxUser;
        this.animData = animData;
    }

    public void updateHitboxes() {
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
}
