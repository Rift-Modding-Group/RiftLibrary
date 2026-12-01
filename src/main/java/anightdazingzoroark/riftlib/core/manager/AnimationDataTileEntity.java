package anightdazingzoroark.riftlib.core.manager;

import anightdazingzoroark.riftlib.core.IAnimatable;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Animation data for tile entities.
 * */
public class AnimationDataTileEntity extends AbstractAnimationData<TileEntity, AnimationDataTileEntity> {
    public AnimationDataTileEntity(@NotNull TileEntity holder) {
        super(holder, getAnimatable(holder));
    }

    @Override
    public void updateOnDataTick() {}

    @Override
    public boolean isValid() {
        TileEntity holder = this.getHolder();
        World world = this.getWorld();
        return !holder.isInvalid() && world != null && world.isBlockLoaded(holder.getPos()) && world.getTileEntity(holder.getPos()) == holder;
    }

    @Override
    @NotNull
    public NBTTagCompound getNBT() {
        NBTTagCompound tag = super.getNBT();
        tag.setString("AnimationTargetType", "TileEntity");
        tag.setLong("BlockPos", this.getHolder().getPos().toLong());
        tag.setString("TileEntity", TileEntity.getKey(this.getHolder().getClass()).toString());
        tag.setInteger("Dimension", this.getWorld().provider.getDimension());
        return tag;
    }

    @Override
    @Nullable
    public World getWorld() {
        return this.getHolder().getWorld();
    }

    @SuppressWarnings("unchecked")
    @NotNull
    private static IAnimatable<AnimationDataTileEntity> getAnimatable(@NotNull TileEntity holder) {
        if (holder instanceof IAnimatable<?> animatable) return (IAnimatable<AnimationDataTileEntity>) animatable;
        throw new IllegalArgumentException("AnimationDataTileEntity holder must implement IAnimatable");
    }
}
