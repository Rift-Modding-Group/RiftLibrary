package anightdazingzoroark.riftlib.core.manager;

import anightdazingzoroark.riftlib.core.IAnimatable;
import anightdazingzoroark.riftlib.molang.MolangParser;
import anightdazingzoroark.riftlib.molang.utils.Interpolations;
import anightdazingzoroark.riftlib.util.MiscUtils;
import anightdazingzoroark.riftlib.util.MolangUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.NonNull;

import java.util.function.Function;

/**
 * Common entity animation data, including projectile queries and locators.
 * */
public abstract class AbstractAnimationDataEntity<T extends Entity, D extends AbstractAnimationDataEntity<T, D>> extends AbstractAnimationData<T, D> {
    @NonNull
    private final MovementDistanceTracker movementDistance = new MovementDistanceTracker();
    private Function<T, Float> holderScale;

    public AbstractAnimationDataEntity(@NonNull T holder, @NotNull IAnimatable<D> animatable) {
        super(holder, animatable);
    }

    protected AbstractAnimationDataEntity(@NotNull T holder, @NotNull IAnimatable<D> animatable, @NotNull MolangParser parser) {
        super(holder, animatable, parser);
    }

    @Override
    public void updateOnDataTick() {
        this.movementDistance.update(this.getHolder().ticksExisted, this.getHorizontalSpeed());
    }

    @Override
    public boolean isValid() {
        return this.getHolder().isEntityAlive();
    }

    public boolean isMoving() {
        return this.getHorizontalSpeed() > 0;
    }

    public double getHorizontalSpeed() {
        return MiscUtils.getEntityHorizontalSpeed(this.getHolder());
    }

    public double getVerticalSpeed() {
        return MiscUtils.getEntityVerticalSpeed(this.getHolder());
    }

    public void setScale(float value) {
        this.setScale(entity -> value);
    }

    public void setScale(@NotNull Function<T, Float> holderScale) {
        this.holderScale = holderScale;
    }

    /**
     * The basis of model scaling of the entity.
     * */
    public float getScale() {
        return this.holderScale == null ? 1f : this.holderScale.apply(this.getHolder());
    }

    @Override
    protected void createMolangQueries() {
        super.createMolangQueries();
        this.registerMolangQuery("modified_distance_moved", (values, animData) -> {
            float partialTicks = 1f;
            if (this.getWorld() != null && this.getWorld().isRemote) {
                partialTicks = Minecraft.getMinecraft().getRenderPartialTicks();
            }
            return this.movementDistance.getDistance(partialTicks);
        });
        this.registerMolangQuery("distance_from_camera", (values, animData) -> {
            if (this.getWorld() == null || !this.getWorld().isRemote) return 0D;

            Entity camera = Minecraft.getMinecraft().getRenderViewEntity();
            if (camera == null) return 0D;

            float partialTick = Minecraft.getMinecraft().getRenderPartialTicks();
            Vec3d entityCamera = new Vec3d(
                    Interpolations.lerp(camera.prevPosX, camera.posX, partialTick),
                    Interpolations.lerp(camera.prevPosY, camera.posY, partialTick),
                    Interpolations.lerp(camera.prevPosZ, camera.posZ, partialTick)
            );
            Vec3d entityPosition = new Vec3d(
                    Interpolations.lerp(this.getHolder().prevPosX, this.getHolder().posX, partialTick),
                    Interpolations.lerp(this.getHolder().prevPosY, this.getHolder().posY, partialTick),
                    Interpolations.lerp(this.getHolder().prevPosZ, this.getHolder().posZ, partialTick)
            );
            return entityCamera.add(ActiveRenderInfo.getCameraPosition()).distanceTo(entityPosition);
        });
        this.registerMolangQuery("is_on_ground", (values, animData) -> {
            return MolangUtils.booleanToDouble(this.getHolder().onGround);
        });
        this.registerMolangQuery("is_in_water", (values, animData) -> {
            return MolangUtils.booleanToDouble(this.getHolder().isInWater());
        });
        this.registerMolangQuery("is_in_water_or_rain", (values, animData) -> {
            return MolangUtils.booleanToDouble(this.getHolder().isWet());
        });
        this.registerMolangQuery("is_on_fire", (values, animData) -> {
            return MolangUtils.booleanToDouble(this.getHolder().isBurning());
        });
        this.registerMolangQuery("ground_speed", (values, animData) -> this.getHorizontalSpeed());
        this.registerMolangQuery("vertical_speed", (values, animData) -> this.getVerticalSpeed());
        this.registerMolangQuery("yaw_speed", (values, animData) -> {
            if (this.getWorld() == null || !this.getWorld().isRemote) {
                return (double) (this.getHolder().rotationYaw - this.getHolder().prevRotationYaw);
            }
            float partialTick = Minecraft.getMinecraft().getRenderPartialTicks();
            float currentEntityYaw = Interpolations.lerpYaw(this.getHolder().prevRotationYaw, this.getHolder().rotationYaw, partialTick);
            float prevEntityYaw = Interpolations.lerpYaw(this.getHolder().prevRotationYaw, this.getHolder().rotationYaw, partialTick - 0.1f);
            return (double) (currentEntityYaw - prevEntityYaw);
        });
        this.registerMolangQuery("is_riding", (values, animData) -> {
            return MolangUtils.booleanToDouble(this.getHolder().isRiding());
        });
        this.registerMolangQuery("width", (values, animData) -> {
            return (double) this.getHolder().width;
        });
        this.registerMolangQuery("height", (values, animData) -> {
            return (double) this.getHolder().height;
        });
    }

    @Override
    public World getWorld() {
        return this.getHolder().world;
    }

    /**
     * Track total horizontal displacement since being loaded, for query.modified_distance_moved
     */
    protected static class MovementDistanceTracker {
        private boolean initialized;
        private int lastTick;
        private double previousDistance;
        private double distance;

        protected void update(int tick, double displacement) {
            if (this.initialized && tick == this.lastTick) return;

            this.initialized = true;
            this.lastTick = tick;
            this.previousDistance = this.distance;
            this.distance += displacement;
        }

        protected double getDistance(float partialTicks) {
            return this.previousDistance + (this.distance - this.previousDistance) * Math.clamp(partialTicks, 0f, 1f);
        }
    }
}
