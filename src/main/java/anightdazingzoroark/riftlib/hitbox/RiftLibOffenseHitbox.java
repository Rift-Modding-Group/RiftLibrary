package anightdazingzoroark.riftlib.hitbox;

import anightdazingzoroark.riftlib.model.AnimatedBoundingBox;
import anightdazingzoroark.riftlib.core.IAnimatable;
import anightdazingzoroark.riftlib.core.manager.AbstractAnimationDataAdvancedEntity;
import anightdazingzoroark.riftlib.model.AnimationPoseSampler;
import anightdazingzoroark.riftlib.core.snapshot.BoneSnapshot;
import anightdazingzoroark.riftlib.molang.utils.Interpolations;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.MultiPartEntityPart;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * A server-side swept attack volume, independent of multipart collision entities.
 * */
public class RiftLibOffenseHitbox<T extends Entity & IAnimatable<? extends AbstractAnimationDataAdvancedEntity<?, ?>>> implements IHitbox<T> {
    @NotNull
    private final T parent;
    @NotNull
    private final Consumer<Entity> attack;
    @NotNull
    private final AnimatedBoundingBox boundingBox;
    private final Set<Integer> alreadyHitEntities;
    private final int maxLifetime; //max time the offense hitbox stays in ticks, -1 means its forever
    @Nullable
    private final Consumer<Entity> hitEffect;
    private Map<String, BoneSnapshot> previousPose;
    private Vec3d previousPosition;
    private float previousYaw;
    private float previousScale;
    private boolean isDead;
    private int lifetime;

    public RiftLibOffenseHitbox(
            @NotNull T parent, @NotNull AnimatedBoundingBox boundingBox, @NotNull Set<Integer> alreadyHitEntities,
            int maxLifetime, @Nullable Consumer<Entity> hitEffect
    ) {
        this(parent, boundingBox, alreadyHitEntities, maxLifetime, target -> {
            if (parent instanceof IMultiHitboxUser<?> multipart) multipart.attackEntityWithHitbox(target);
            else if (parent instanceof EntityLivingBase living) living.attackEntityAsMob(target);
        }, hitEffect);
    }

    public RiftLibOffenseHitbox(
            @NotNull T parent, @NotNull AnimatedBoundingBox boundingBox, @NotNull Set<Integer> alreadyHitEntities,
            int maxLifetime, @NotNull Consumer<Entity> attack, @Nullable Consumer<Entity> hitEffect
    ) {
        this.parent = parent;
        this.boundingBox = boundingBox;
        this.alreadyHitEntities = alreadyHitEntities;
        this.maxLifetime = maxLifetime;
        this.attack = attack;
        this.hitEffect = hitEffect;
    }

    /**
     * Only ever update on server
     * */
    public void onUpdate() {
        //-----dont update further when dead-----
        if (this.isDead || this.parent.world.isRemote) return;
        if (!this.parent.isEntityAlive()) {
            this.kill();
            return;
        }

        //count down based on max timeline, kill when it expires
        if (this.maxLifetime > -1) {
            if (this.lifetime <= this.maxLifetime) this.lifetime++;
            else {
                this.kill();
                return;
            }
        }

        //sample the posed volume between server ticks instead of skipping a fast jaw/tail sweep.
        Entity parentEntity = this.parent;
        AbstractAnimationDataAdvancedEntity<?, ?> animationData = this.parent.getAnimationData();
        Map<String, BoneSnapshot> pose = AnimationPoseSampler.capture(animationData);
        Vec3d position = parentEntity.getPositionVector();
        float yaw = animationData.getModelYaw();
        float scale = animationData.getScale();
        List<OrientedBox> samples = new ArrayList<>();
        for (int step = this.previousPose == null ? 4 : 0; step <= 4; step++) {
            float progress = step / 4f;
            Map<String, BoneSnapshot> samplePose = pose;
            Vec3d samplePosition = position;
            float sampleYaw = yaw;
            float sampleScale = scale;
            if (this.previousPose != null) {
                samplePose = AnimationPoseSampler.interpolate(this.previousPose, pose, progress);
                samplePosition = new Vec3d(
                        Interpolations.lerp(this.previousPosition.x, position.x, progress),
                        Interpolations.lerp(this.previousPosition.y, position.y, progress),
                        Interpolations.lerp(this.previousPosition.z, position.z, progress));
                sampleYaw = Interpolations.lerpYaw(this.previousYaw, yaw, progress);
                sampleScale = Interpolations.lerp(this.previousScale, scale, progress);
            }
            samples.add(this.boundingBox.getWorldSpaceBox(sampleScale, sampleYaw, samplePosition, samplePose));
        }
        AxisAlignedBB hitboxAABB = samples.getFirst().bounds();
        for (OrientedBox sample : samples) hitboxAABB = hitboxAABB.union(sample.bounds());

        List<Entity> candidates = this.parent.world.getEntitiesWithinAABB(Entity.class, hitboxAABB,
                entity -> entity != null && entity != parentEntity
                        && !(entity instanceof MultiPartEntityPart part && part.parent == parentEntity));

        candidates = HitboxBounds.includeParts(this.parent.world, parentEntity, hitboxAABB, null, candidates);

        //-----apply damage to hit entities-----
        for (Entity target : candidates) {
            RiftLibCollisionHitbox<?> struck = null;
            if (target instanceof IMultiHitboxUser<?> user && user.getMultiHitboxList().hasCollisionHitboxes()) {
                search:
                for (OrientedBox sample : samples) {
                    for (RiftLibCollisionHitbox<?> part : user.getMultiHitboxList().parts()) {
                        if (!part.isDisabled() && part.shape().intersects(sample)) {
                            struck = part;
                            break search;
                        }
                    }
                }
                if (struck == null) continue;
            }
            else if (samples.stream().noneMatch(sample -> sample.intersects(target.getEntityBoundingBox()))) continue;
            Entity victim = target;
            if (target instanceof MultiPartEntityPart part && part.parent instanceof Entity entity) victim = entity;
            if (!this.alreadyHitEntities.add(victim.getEntityId())) continue;
            if (struck == null) this.attack.accept(target);
            else ScopedValue.where(HitboxTicker.STRUCK_PART, struck).run(() -> this.attack.accept(target));
            if (this.hitEffect != null) this.hitEffect.accept(target);
        }
        this.previousPose = pose;
        this.previousPosition = position;
        this.previousYaw = yaw;
        this.previousScale = scale;
    }

    public void kill() {
        this.isDead = true;
    }

    public boolean isDead() {
        return this.isDead;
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
}
