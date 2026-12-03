package anightdazingzoroark.riftlib.model;

import anightdazingzoroark.riftlib.core.manager.AbstractAnimationData;
import anightdazingzoroark.riftlib.geo.GeoBone;
import anightdazingzoroark.riftlib.geo.GeoLocator;
import anightdazingzoroark.riftlib.particle.ParticleInformation;
import anightdazingzoroark.riftlib.particle.ParticleTicker;
import anightdazingzoroark.riftlib.particle.RiftLibParticleEmitter;
import anightdazingzoroark.riftlib.util.QuaternionUtils;
import anightdazingzoroark.riftlib.util.MatrixStack;
import net.minecraft.client.Minecraft;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.jetbrains.annotations.NotNull;
import org.joml.Quaternionf;

import javax.vecmath.Vector4f;
import java.util.ArrayList;
import java.util.List;

/**
 * This is a wrapper for GeoLocator that allows for things
 * such as quaternions or world space positions.
 * */
public class AnimatedLocator {
    private final GeoLocator locator;
    private final AbstractAnimationData<?, ?> animationData;
    //---world space stuff---
    @NotNull
    private Vec3d worldSpacePos = new Vec3d(0, 0, 0);
    @NotNull
    private Quaternionf worldSpaceYXZQuaternion = new Quaternionf();
    private boolean isUpdated = true;

    public AnimatedLocator(GeoLocator geoLocator, AbstractAnimationData<?, ?> animationData) {
        this.locator = geoLocator;
        this.animationData = animationData;
    }

    public void setUpdated(boolean value) {
        this.isUpdated = value;
    }

    public boolean isUpdated() {
        return this.isUpdated;
    }

    public boolean isValid() {
        return this.animationData.isValid();
    }

    @NotNull
    public AbstractAnimationData<?, ?> getAnimationData() {
        return this.animationData;
    }

    public String getName() {
        return this.locator.name;
    }

    @NotNull
    public String[] getTags() {
        return this.locator.tags;
    }

    //-----model space stuff starts here-----
    @NotNull
    public Vec3d getModelSpacePosition() {
        List<GeoBone> parents = new ArrayList<>();
        for (GeoBone bone = this.locator.parent; bone != null; bone = bone.parent) parents.add(bone);
        MatrixStack matrices = new MatrixStack();
        for (GeoBone bone : parents.reversed()) {
            matrices.translate(bone);
            matrices.moveToPivot(bone);
            matrices.rotate(bone);
            matrices.scale(bone);
            matrices.moveBackFromPivot(bone);
        }
        Vector4f point = new Vector4f(
                this.locator.getPosition().x / 16f,
                this.locator.getPosition().y / 16f,
                this.locator.getPosition().z / 16f, 1f
        );
        matrices.getModelMatrix().transform(point);
        return new Vec3d(point.x * 16D, point.y * 16D, point.z * 16D);
    }

    @NotNull
    public Quaternionf getModelSpaceYXZQuaternion() {
        Quaternionf toReturn = new Quaternionf(0, 0, 0, 1);

        //setup for getting from ancestor -> from child
        ArrayList<GeoBone> chain = new ArrayList<>();
        for (GeoBone boneToTest = this.locator.parent; boneToTest != null; boneToTest = boneToTest.parent) chain.add(boneToTest);

        //multiply rotation quaternions in each chain
        for (int i = chain.size() - 1; i >= 0; i--) {
            GeoBone boneToTest = chain.get(i);
            Quaternionf quatBone = QuaternionUtils.createYXZQuaternion(
                    boneToTest.getRotation().x,
                    boneToTest.getRotation().y,
                    boneToTest.getRotation().z
            );

            quatBone.normalize();

            toReturn.mul(quatBone);
        }

        //now apply the locator's rotation
        Quaternionf quatLocator = QuaternionUtils.createYXZQuaternion(
                this.locator.getRotation().x,
                this.locator.getRotation().y,
                this.locator.getRotation().z
        );

        quatLocator.normalize();

        toReturn.mul(quatLocator);

        //normalize and return
        toReturn.normalize();

        return toReturn;
    }
    //-----model space stuff ends here-----

    //-----world space stuff starts here-----
    @SideOnly(Side.CLIENT)
    public void setWorldSpacePosition(double x, double y, double z) {
        this.worldSpacePos = new Vec3d(x, y, z);
    }

    /**
     * This is the position of this locator in world space. It is completely
     * different per client, and thus is only meant for used for particles.
     * */
    @SideOnly(Side.CLIENT)
    public Vec3d getWorldSpacePosition() {
        return this.worldSpacePos;
    }

    @SideOnly(Side.CLIENT)
    public void setWorldSpaceYXZQuaternion(@NotNull Quaternionf quaternion) {
        this.worldSpaceYXZQuaternion = quaternion;
    }

    /**
     * This is the quaternion for rotations of this locator in world space.
     * It is completely different per client, and thus is only meant for
     * used for particles.
     * */
    @SideOnly(Side.CLIENT)
    @NotNull
    public Quaternionf getWorldSpaceYXZQuaternion() {
        return this.worldSpaceYXZQuaternion;
    }
    //-----world space stuff ends here-----

    public RiftLibParticleEmitter createParticleEmitter(ParticleInformation builder) {
        RiftLibParticleEmitter emitterToAdd = new RiftLibParticleEmitter(builder, Minecraft.getMinecraft().world, this);
        ParticleTicker.EMITTER_LIST.add(emitterToAdd);
        return emitterToAdd;
    }
}
