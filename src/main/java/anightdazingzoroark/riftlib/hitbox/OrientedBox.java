package anightdazingzoroark.riftlib.hitbox;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Half edges retain non-uniform scale, including shear inherited from animated ancestors.
 * */
public class OrientedBox {
    private static final Vec3d[] WORLD_AXES = {new Vec3d(1, 0, 0), new Vec3d(0, 1, 0), new Vec3d(0, 0, 1)};
    private final Vec3d center;
    private final Vec3d[] edges;
    private final Vec3d[] normals;
    private final double[] radii;
    private final AxisAlignedBB bounds;

    public OrientedBox(@NotNull Vec3d center, @NotNull Vec3d x, @NotNull Vec3d y, @NotNull Vec3d z) {
        this.center = center;
        this.edges = new Vec3d[]{x, y, z};
        this.normals = new Vec3d[]{y.crossProduct(z), z.crossProduct(x), x.crossProduct(y)};
        this.radii = new double[3];
        for (int i = 0; i < 3; i++) {
            double length = this.normals[i].length();
            if (length > 0D) this.normals[i] = this.normals[i].scale(1D / length);
            this.radii[i] = Math.abs(this.edges[i].dotProduct(this.normals[i]));
        }
        this.bounds = new AxisAlignedBB(center, center).grow(
                Math.abs(x.x) + Math.abs(y.x) + Math.abs(z.x),
                Math.abs(x.y) + Math.abs(y.y) + Math.abs(z.y),
                Math.abs(x.z) + Math.abs(y.z) + Math.abs(z.z));
    }

    @NotNull
    public AxisAlignedBB bounds() {
        return this.bounds;
    }

    public boolean hasVolume() {
        return this.radii[0] > 0D && this.radii[1] > 0D && this.radii[2] > 0D;
    }

    public boolean contains(@NotNull Vec3d point, double padding) {
        Vec3d offset = point.subtract(this.center);
        for (int i = 0; i < 3; i++) {
            if (Math.abs(offset.dotProduct(this.normals[i])) > this.radii[i] + padding) return false;
        }
        return this.hasVolume();
    }

    @Nullable
    public RayTraceResult intercept(@NotNull Vec3d start, @NotNull Vec3d end, double padding) {
        if (!this.hasVolume()) return null;
        Vec3d direction = end.subtract(start);
        Vec3d offset = start.subtract(this.center);
        double near = 0D;
        double far = 1D;
        EnumFacing side = EnumFacing.UP;
        for (int i = 0; i < 3; i++) {
            Vec3d normal = this.normals[i];
            double origin = offset.dotProduct(normal);
            double speed = direction.dotProduct(normal);
            double radius = this.radii[i] + padding;
            if (Math.abs(speed) < 1E-12D) {
                if (Math.abs(origin) > radius) return null;
                continue;
            }
            double a = (-radius - origin) / speed;
            double b = (radius - origin) / speed;
            if (Math.min(a, b) > near) {
                near = Math.min(a, b);
                float sign = speed > 0D ? -1F : 1F;
                side = EnumFacing.getFacingFromVector((float) normal.x * sign, (float) normal.y * sign, (float) normal.z * sign);
            }
            far = Math.min(far, Math.max(a, b));
            if (near > far) return null;
        }
        Vec3d point = start.add(direction.scale(near));
        return new RayTraceResult(point, side, new BlockPos(point));
    }

    @NotNull
    public Vec3d corner(int index) {
        Vec3d point = this.center;
        for (int i = 0; i < 3; i++) {
            if ((index & 1 << i) == 0) point = point.subtract(this.edges[i]);
            else point = point.add(this.edges[i]);
        }
        return point;
    }

    public boolean intersects(@NotNull OrientedBox other) {
        if (!this.hasVolume() || !other.hasVolume() || !this.bounds.intersects(other.bounds)) return false;
        Vec3d offset = other.center.subtract(this.center);
        for (int i = 0; i < 3; i++) {
            if (this.separated(other, offset, this.normals[i]) || this.separated(other, offset, other.normals[i])) return false;
            for (Vec3d edge : other.edges) {
                if (this.separated(other, offset, this.edges[i].crossProduct(edge))) return false;
            }
        }
        return true;
    }

    private boolean separated(@NotNull OrientedBox other, @NotNull Vec3d offset, @NotNull Vec3d axis) {
        return Math.abs(axis.dotProduct(offset)) > this.radius(axis) + other.radius(axis);
    }

    private double radius(@NotNull Vec3d axis) {
        return Math.abs(axis.dotProduct(this.edges[0])) + Math.abs(axis.dotProduct(this.edges[1])) + Math.abs(axis.dotProduct(this.edges[2]));
    }

    public boolean intersects(@NotNull AxisAlignedBB box) {
        return this.sweep(box, Vec3d.ZERO) <= 1D;
    }

    /** Clip the interval of overlap along all 15 separating axes. Values over one denote a miss. */
    public double sweep(@NotNull AxisAlignedBB box, @NotNull Vec3d movement) {
        if (!this.hasVolume() || !this.bounds.intersects(box.expand(movement.x, movement.y, movement.z))) return 2D;
        Vec3d offset = box.getCenter().subtract(this.center);
        Vec3d half = new Vec3d(box.maxX - box.minX, box.maxY - box.minY, box.maxZ - box.minZ).scale(0.5D);
        double near = 0D;
        double far = 1D;
        for (int i = 0; i < 15; i++) {
            Vec3d axis;
            if (i < 3) axis = WORLD_AXES[i];
            else if (i < 6) axis = this.normals[i - 3];
            else axis = this.edges[(i - 6) / 3].crossProduct(WORLD_AXES[i % 3]);
            double origin = axis.dotProduct(offset);
            double speed = axis.dotProduct(movement);
            double radius = this.radius(axis) + Math.abs(axis.x) * half.x + Math.abs(axis.y) * half.y + Math.abs(axis.z) * half.z;
            if (Math.abs(speed) < 1E-12D) {
                if (Math.abs(origin) > radius) return 2D;
                continue;
            }
            double a = (-radius - origin) / speed;
            double b = (radius - origin) / speed;
            near = Math.max(near, Math.min(a, b));
            far = Math.min(far, Math.max(a, b));
            if (near > far) return 2D;
        }
        return near;
    }
}
