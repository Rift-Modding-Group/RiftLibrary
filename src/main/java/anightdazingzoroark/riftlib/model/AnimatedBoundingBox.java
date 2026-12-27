package anightdazingzoroark.riftlib.model;

import anightdazingzoroark.riftlib.geo.GeoBone;
import anightdazingzoroark.riftlib.geo.GeoBoundingBox;
import anightdazingzoroark.riftlib.util.QuaternionUtils;
import anightdazingzoroark.riftlib.util.VectorUtils;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.AxisAlignedBB;
import anightdazingzoroark.riftlib.core.snapshot.BoneSnapshot;
import anightdazingzoroark.riftlib.util.MatrixStack;
import anightdazingzoroark.riftlib.hitbox.OrientedBox;
import javax.vecmath.Matrix4f;
import javax.vecmath.Point3f;
import javax.vecmath.Vector3f;
import java.util.Map;
import java.util.IdentityHashMap;
import java.util.function.Function;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.NonNull;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;

/**
 * Wrapper for GeoBoundingBox instances for transformations
 * and world space positions
 * */
public class AnimatedBoundingBox {
    @NotNull
    private final GeoBoundingBox boundingBox;

    public AnimatedBoundingBox(@NonNull GeoBoundingBox boundingBox) {
        this.boundingBox = boundingBox;
    }

    @NotNull
    public String getName() {
        return this.boundingBox.name;
    }

    public boolean canDoCollisions() {
        return this.boundingBox.canCollide;
    }

    @NotNull
    public String[] getTags() {
        return this.boundingBox.tags;
    }

    public float[] getModelSpaceSize() {
        float parentHorizontalScale = Math.max(this.boundingBox.parent.getScale().x, this.boundingBox.parent.getScale().z);
        float parentVerticalScale = this.boundingBox.parent.getScale().y;

        return new float[]{
                this.boundingBox.getSize()[0] * parentHorizontalScale,
                this.boundingBox.getSize()[1] * parentVerticalScale
        };
    }

    public float[] getUnscaledModelSpaceSize() {
        return this.boundingBox.getSize();
    }

    /**
     * Returns the model-space attachment point used by hitboxes.
     * */
    @NotNull
    public Vec3d getModelSpacePosition() {
        Vec3d boneDispOffset = this.getPositionOffsetFromBoneDisplacements();
        Vec3d boneRotOffset = this.getPositionOffsetFromBoneRotations();
        Vec3d locatorPos = this.getBoundingBoxPosition();

        return new Vec3d(
                locatorPos.x + boneDispOffset.x + boneRotOffset.x,
                locatorPos.y + boneDispOffset.y + boneRotOffset.y,
                locatorPos.z + boneDispOffset.z + boneRotOffset.z
        );
    }

    /** Full posed bounds, including all ancestor transforms and rotated extents. */
    @NotNull
    public AxisAlignedBB getWorldSpaceBounds(float scale, float yaw, @NotNull Vec3d position, @NotNull Map<String, BoneSnapshot> poses) {
        return this.getWorldSpaceBox(scale, yaw, position, poses).bounds();
    }

    @NotNull
    public OrientedBox getWorldSpaceBox(float scale, float yaw, @NotNull Vec3d position, @NotNull Map<String, BoneSnapshot> poses) {
        return this.getWorldSpaceBox(position, new Pose(scale, yaw, poses::get));
    }

    @NotNull
    public OrientedBox getWorldSpaceBox(@NotNull Vec3d position, @NotNull Pose pose) {
        float[] size = this.getUnscaledModelSpaceSize();
        Vector3f origin = this.boundingBox.getPosition();
        float width = size[0] / 32F;
        float height = size[1] / 32F;
        Point3f center = new Point3f(origin.x / 16F - width, origin.y / 16F + height, origin.z / 16F + width);
        Matrix4f model = pose.transform(this.boundingBox.parent);
        model.transform(center);
        return new OrientedBox(position.add(center.x, center.y, center.z),
                new Vec3d(model.m00 * width, model.m10 * width, model.m20 * width),
                new Vec3d(model.m01 * height, model.m11 * height, model.m21 * height),
                new Vec3d(model.m02 * width, model.m12 * width, model.m22 * width));
    }

    private Vec3d getPositionOffsetFromBoneDisplacements() {
        Vec3d toReturn = Vec3d.ZERO;
        GeoBone boneToTest = this.boundingBox.parent;

        while (boneToTest != null) {
            toReturn = toReturn.add(boneToTest.getPosition().x, boneToTest.getPosition().y, boneToTest.getPosition().z);
            boneToTest = boneToTest.parent;
        }
        return toReturn;
    }

    private Vec3d getPositionOffsetFromBoneRotations() {
        Vec3d locatorPos = this.getBoundingBoxPosition();
        Vec3d vecPos = locatorPos;

        List<GeoBone> chain = new ArrayList<>();
        for (GeoBone boneToTest = this.boundingBox.parent; boneToTest != null; boneToTest = boneToTest.parent) chain.add(boneToTest);

        //evaluate from child to parent. MatrixStack multiplies parent transforms before
        //child transforms, so the locator point is affected by child transforms first.
        for (GeoBone boneToTest : chain) {
            //get vector for direction from pivot to pos
            Vec3d vecPivot = new Vec3d(
                    boneToTest.getPivot().x,
                    boneToTest.getPivot().y,
                    boneToTest.getPivot().z
            );
            Vec3d vecDirection = vecPos.subtract(vecPivot);

            //create quaternion from current rotations, conjugate it too
            Quaternionf quatBoneRot = QuaternionUtils.createXYZQuaternion(
                    boneToTest.getRotation().x,
                    boneToTest.getRotation().y,
                    boneToTest.getRotation().z
            );
            quatBoneRot.normalize();

            Quaternionf quatBoneRotConj = new Quaternionf();
            quatBoneRot.conjugate(quatBoneRotConj);

            //rotate vecDirection
            Quaternionf quatVecDirection = VectorUtils.convertToQuaternion(vecDirection);
            Quaternionf temp = new Quaternionf();
            Quaternionf quatRotatedVecDirection = new Quaternionf();
            quatBoneRot.mul(quatVecDirection, temp);
            temp.mul(quatBoneRotConj, quatRotatedVecDirection);
            Vec3d rotatedVecDirection = VectorUtils.convertQuaternionToVec(quatRotatedVecDirection);

            //update vecPos
            vecPos = rotatedVecDirection.add(vecPivot);
        }

        return vecPos.subtract(locatorPos);
    }

    private Vec3d getBoundingBoxPosition() {
        float[] size = this.getUnscaledModelSpaceSize();
        return new Vec3d(
                -this.boundingBox.getPosition().x + size[0] / 2D,
                this.boundingBox.getPosition().y + size[1] / 2D,
                this.boundingBox.getPosition().z + size[0] / 2D
        );
    }

    /**
     * Shared only while posing one entity. Each ancestor transform is evaluated once.
     * */
    public static class Pose {
        private final MatrixStack matrices = new MatrixStack();
        private final Map<GeoBone, Matrix4f> transforms = new IdentityHashMap<>();
        private final Function<String, BoneSnapshot> snapshots;
        private final Matrix4f root;

        public Pose(float scale, float yaw, @NotNull Function<String, BoneSnapshot> snapshots) {
            this.snapshots = snapshots;
            this.matrices.rotateY((float) (Math.PI - Math.toRadians(yaw)));
            this.matrices.scale(scale, scale, scale);
            this.root = new Matrix4f(this.matrices.getModelMatrix());
        }

        @NotNull
        private Matrix4f transform(@NotNull GeoBone bone) {
            Matrix4f cached = this.transforms.get(bone);
            if (cached != null) return cached;
            Matrix4f parent = bone.parent == null ? this.root : this.transform(bone.parent);
            this.matrices.getModelMatrix().set(parent);
            BoneSnapshot pose = this.snapshots.apply(bone.getName());
            Vector3f displacement = bone.getPosition();
            Vector3f rotation = bone.getRotation();
            Vector3f boneScale = bone.getScale();
            if (pose != null) {
                displacement = pose.getPosition();
                rotation = pose.getRotation();
                boneScale = pose.getScale();
            }
            this.matrices.translate(-displacement.x / 16f, displacement.y / 16f, displacement.z / 16f);
            this.matrices.moveToPivot(bone);
            this.matrices.rotateZ(rotation.z);
            this.matrices.rotateY(rotation.y);
            this.matrices.rotateX(rotation.x);
            this.matrices.scale(boneScale.x, boneScale.y, boneScale.z);
            this.matrices.moveBackFromPivot(bone);
            Matrix4f result = new Matrix4f(this.matrices.getModelMatrix());
            this.transforms.put(bone, result);
            return result;
        }
    }
}
