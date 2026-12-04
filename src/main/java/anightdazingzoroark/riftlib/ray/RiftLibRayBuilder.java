package anightdazingzoroark.riftlib.ray;

import anightdazingzoroark.riftlib.ray.rayShape.impact.RiftLibImpactShape;
import anightdazingzoroark.riftlib.ray.rayShape.impact.RiftLibRaySphereImpactShape;
import anightdazingzoroark.riftlib.ray.rayShape.motion.RiftLibRayMotionShape;
import anightdazingzoroark.riftlib.ray.rayShape.motion.RiftLibRayStraightMotionShape;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import java.util.function.Supplier;

/**
 * Named ray definition to pass into {@link RiftLibRayHelper#createRay}.
 * Define builders once on both logical sides, before creating rays, using unique
 * names (preferably prefixed with the mod ID). Callbacks must use their supplied
 * entity rather than capturing a particular entity instance.
 */
public class RiftLibRayBuilder {
    @NotNull
    private static final Map<String, RiftLibRayBuilder> builders = new ConcurrentHashMap<>();
    @NotNull
    private final String name;

    private boolean motionDefined;
    private boolean hasMotion = true;
    private boolean hasImpact;
    private boolean startsWithImpact;

    private boolean segmentsFollowParentDirection;
    private boolean onlyOneSegment;
    private boolean canPhaseThroughSolids;

    @NotNull
    private Supplier<RiftLibRayMotionShape> movementShape = () -> new RiftLibRayStraightMotionShape(1D);
    @NotNull
    private Supplier<RiftLibImpactShape> impactShape = RiftLibRaySphereImpactShape::new;

    private double motionSpeed = 1D;
    private double maxMotionDistance = 16D;
    private int impactCreationInterval = 1;

    @NotNull
    private BiFunction<Entity, BlockPos, Boolean> blockBreakCheck = (rayCreator, pos) -> false;

    /**
     * Receives nonempty hit results on the server only.
     */
    @NotNull
    public HitHandler hitHandler = (rayCreator, originPos, rayHitResult) -> {};

    public RiftLibRayBuilder(@NotNull String name) {
        Objects.requireNonNull(name, "Ray name must not be null");
        if (name.isBlank()) throw new IllegalArgumentException("Ray name must not be blank");
        this.name = name;
        builders.put(name, this);
    }

    @NotNull
    public String getName() {
        return this.name;
    }

    @Nullable
    public static RiftLibRayBuilder getByName(@NotNull String name) {
        return builders.get(name);
    }

    @NotNull
    public RiftLibRayBuilder setHitHandler(@NotNull HitHandler hitHandler) {
        this.hitHandler = Objects.requireNonNull(hitHandler, "Ray hit handler must not be null");
        return this;
    }

    /**
     * Use this to make the ray only move, no impacts
     * */
    @NotNull
    public RiftLibRayBuilder setMotionOnly() {
        this.setMotionDefinedFlag();
        this.hasMotion = true;
        this.hasImpact = false;
        this.startsWithImpact = false;
        return this;
    }

    /**
     * Use this to make the ray move, then make an impact on hitting an unbreakable block
     * */
    @NotNull
    public RiftLibRayBuilder setMotionThenImpact() {
        this.setMotionDefinedFlag();
        this.hasMotion = true;
        this.hasImpact = true;
        this.startsWithImpact = false;
        return this;
    }

    /**
     * Use this to make the ray create impacts without moving. The ray creates
     * impacts until it is ended unless {@link #setOnlyOneSegment()} is used.
     */
    @NotNull
    public RiftLibRayBuilder setImpactOnly() {
        this.setMotionDefinedFlag();
        this.hasMotion = false;
        this.hasImpact = true;
        this.startsWithImpact = true;
        return this;
    }

    private void setMotionDefinedFlag() {
        if (this.motionDefined) throw new IllegalStateException("This ray's motion is already defined!");
        this.motionDefined = true;
    }

    public boolean getHasMotion() {
        return this.hasMotion;
    }

    public boolean getHasImpact() {
        return this.hasImpact;
    }

    public boolean getStartsWithImpact() {
        return this.startsWithImpact;
    }

    /**
     * Make it so that the segments made by the ray follow the yaw of the creator
     * */
    @NotNull
    public RiftLibRayBuilder setSegmentsFollowParentDirection() {
        this.segmentsFollowParentDirection = true;
        return this;
    }

    public boolean getSegmentsFollowParentDirection() {
        return this.segmentsFollowParentDirection;
    }

    /**
     * Define shape when in motion
     * */
    @NotNull
    public RiftLibRayBuilder setMovementShape(@NotNull Supplier<RiftLibRayMotionShape> movementShape) {
        this.movementShape = movementShape;
        return this;
    }

    @NotNull
    public Supplier<RiftLibRayMotionShape> getMovementShape() {
        return this.movementShape;
    }

    /**
     * Define shape when impacting
     * */
    @NotNull
    public RiftLibRayBuilder setImpactShape(@NotNull Supplier<RiftLibImpactShape> impactShape) {
        this.impactShape = impactShape;
        return this;
    }

    @NotNull
    public Supplier<RiftLibImpactShape> getImpactShape() {
        return this.impactShape;
    }

    /**
     * Define overall speed of the ray
     * */
    @NotNull
    public RiftLibRayBuilder setMotionSpeed(double motionSpeed) {
        this.motionSpeed = motionSpeed;
        return this;
    }

    public double getMotionSpeed() {
        return this.motionSpeed;
    }

    /**
     * Define the overall distance the ray can travel
     * */
    @NotNull
    public RiftLibRayBuilder setMaxMotionDistance(double maxMotionDistance) {
        this.maxMotionDistance = maxMotionDistance;
        return this;
    }

    public double getMaxMotionDistance() {
        return this.maxMotionDistance;
    }

    /**
     * Define the number of ticks between impacts created by an impact-only ray.
     * An interval of {@code 1} creates an impact every tick.
     */
    @NotNull
    public RiftLibRayBuilder setImpactCreationInterval(int impactCreationInterval) {
        if (impactCreationInterval < 1) {
            throw new IllegalArgumentException("Impact creation interval must be at least 1 tick!");
        }
        this.impactCreationInterval = impactCreationInterval;
        return this;
    }

    public int getImpactCreationInterval() {
        return this.impactCreationInterval;
    }

    /**
     * Make it so the ray makes only one segment. For an impact-only ray, this
     * creates one impact and then ends the ray after that impact finishes.
     */
    @NotNull
    public RiftLibRayBuilder setOnlyOneSegment() {
        this.onlyOneSegment = true;
        return this;
    }

    public boolean getOnlyOneSegment() {
        return this.onlyOneSegment;
    }

    /**
     * Let moving rays and expanding impacts pass through solid blocks without
     * breaking them. Solid blocks do not trigger a motion ray's impact phase.
     */
    @NotNull
    public RiftLibRayBuilder setCanPhaseThroughSolids() {
        this.canPhaseThroughSolids = true;
        return this;
    }

    public boolean getCanPhaseThroughSolids() {
        return this.canPhaseThroughSolids;
    }

    /**
     * Create a block break check
     * */
    @NotNull
    public RiftLibRayBuilder setBlockBreakCheck(@NotNull BiFunction<Entity, BlockPos, Boolean> canBreakBlock) {
        this.blockBreakCheck = canBreakBlock;
        return this;
    }

    @NotNull
    public BiFunction<Entity, BlockPos, Boolean> getBlockBreakCheck() {
        return this.blockBreakCheck;
    }

    public boolean isValid() {
        return this.hasMotion || this.hasImpact;
    }

    @FunctionalInterface
    public interface HitHandler {
        void apply(@NotNull Entity rayCreator, @NotNull BlockPos originPos, @NotNull RiftLibRay.RayHitResult rayHitResult);
    }
}
