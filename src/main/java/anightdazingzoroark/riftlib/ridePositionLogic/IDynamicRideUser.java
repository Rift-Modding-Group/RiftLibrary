package anightdazingzoroark.riftlib.ridePositionLogic;

import anightdazingzoroark.riftlib.core.IAnimatable;
import anightdazingzoroark.riftlib.core.manager.AbstractAnimationDataEntity;
import anightdazingzoroark.riftlib.molang.utils.Interpolations;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public interface IDynamicRideUser<T extends Entity & IAnimatable<? extends AbstractAnimationDataEntity<?, ?>>> {
    /**
     * Get the parent. Must always return the entity its being implemented in.
     * */
    @NotNull
    T getDynamicRideUser();

    /**
     * The ride position list is very important, it uses the AnimatedLocators of an IAnimatable
     * to define where a rider will go to upon riding.
     * */
    @NotNull
    DynamicRidePosList ridePosList();

    /**
     * Get the locator names for non-controlling passenger positions in passenger order.
     */
    @NotNull
    List<String> locatorRidePositions();

    /**
     * Get the locator name for the controlling passenger position, or null when there is none.
     */
    @Nullable
    String locatorControllerPosition();

    /**
     * Call from {@link Entity#updatePassenger(Entity)} to position a rider using the animated seats.
     */
    default void updateDynamicPassenger(@NotNull Entity passenger) {
        //---make sure to only update for true passengers---
        if (!this.getDynamicRideUser().isPassenger(passenger)) return;

        //---dismount passenger if ded---
        if (!this.getDynamicRideUser().isEntityAlive()) {
            passenger.dismountRidingEntity();
            return;
        }

        //---update positions, plus do not update if there's no valid positions---
        this.ridePosList().updatePositions();
        if (this.ridePosList().isEmpty()) return;

        //---start with the controller seat first---
        Entity controller = this.getDynamicRideUser().getControllingPassenger();
        Vec3d controllerPos = this.ridePosList().getControllerWorldPos();
        if (controllerPos != null && controller != null && controller.equals(passenger)) {
            if (this.canRotateMounted()) {
                this.getDynamicRideUser().rotationYaw = passenger.rotationYaw;
                this.getDynamicRideUser().rotationPitch = passenger.rotationPitch * 0.5f;
                this.getDynamicRideUser().setRotation(this.getDynamicRideUser().rotationYaw, this.getDynamicRideUser().rotationPitch);
                if (this.getDynamicRideUser() instanceof EntityLivingBase livingMount) {
                    // Let the head lead the turn while the body catches up, as with vanilla living entities.
                    float bodyYaw = Interpolations.lerpYaw(livingMount.prevRenderYawOffset, livingMount.rotationYaw, 0.3f);
                    float headYaw = MathHelper.wrapDegrees(livingMount.rotationYaw - bodyYaw);
                    livingMount.renderYawOffset = livingMount.rotationYaw - Math.clamp(headYaw, -75f, 75f);
                    if (Math.abs(headYaw) < 0.1f) livingMount.renderYawOffset = livingMount.rotationYaw;
                    livingMount.rotationYawHead = passenger.rotationYaw;
                }
            }

            this.applyRidePosition(passenger, controllerPos);

            if (passenger instanceof EntityLivingBase livingPassenger) {
                livingPassenger.renderYawOffset = this.getDynamicRideUser().rotationYaw;
                if (this.getDynamicRideUser() instanceof EntityLivingBase livingMount) {
                    livingPassenger.renderYawOffset = livingMount.renderYawOffset;
                }
            }
        }
        //---now deal with other positions for other passengers---
        else {
            List<Vec3d> otherPositions = this.ridePosList().getPassengerWorldPositions();
            int passengerPosIndex = this.getPassengerPositionIndex(passenger);

            if (passengerPosIndex >= 0 && passengerPosIndex < otherPositions.size()) {
                this.applyRidePosition(passenger, otherPositions.get(passengerPosIndex));
            }
        }
    }

    default int getPassengerPositionIndex(Entity passenger) {
        Entity controller = this.getDynamicRideUser().getControllingPassenger();
        int passengerPosIndex = 0;

        for (Entity currentPassenger : this.getDynamicRideUser().getPassengers()) {
            if (currentPassenger.equals(controller)) continue;
            if (currentPassenger.equals(passenger)) return passengerPosIndex;
            passengerPosIndex++;
        }

        return -1;
    }

    default void applyRidePosition(Entity passenger, Vec3d ridePos) {
        passenger.setPosition(ridePos.x, ridePos.y + this.passengerOffset(passenger), ridePos.z);
    }

    default float passengerOffset(Entity entity) {
        if (entity instanceof EntityPlayer) return -0.6f;
        return 0f;
    }

    default boolean canRotateMounted() {
        return true;
    }

    /**
     * Pitch used by head-rotation queries while this entity is being ridden.
     * Override when a mounted action follows the controller's input directly.
     */
    default float getRenderPitch(float partialTicks) {
        return Interpolations.lerp(
                this.getDynamicRideUser().prevRotationPitch,
                this.getDynamicRideUser().rotationPitch,
                partialTicks
        );
    }

    default float getRenderYaw(float partialTicks) {
        if (this.getDynamicRideUser() instanceof EntityLivingBase livingMount) {
            return Interpolations.lerpYaw(livingMount.prevRenderYawOffset, livingMount.renderYawOffset, partialTicks);
        }
        Entity controller = this.getDynamicRideUser().getControllingPassenger();
        if (this.canRotateMounted() && controller != null) {
            return Interpolations.lerpYaw(controller.prevRotationYaw, controller.rotationYaw, partialTicks);
        }
        return Interpolations.lerpYaw(
                this.getDynamicRideUser().prevRotationYaw,
                this.getDynamicRideUser().rotationYaw,
                partialTicks
        );
    }

    /**
     * @deprecated Use {@link #updateDynamicPassenger(Entity)} to avoid Minecraft method remapping.
     */
    @Deprecated
    default void updatePassenger(@NotNull Entity passenger) {
        this.updateDynamicPassenger(passenger);
    }
}
