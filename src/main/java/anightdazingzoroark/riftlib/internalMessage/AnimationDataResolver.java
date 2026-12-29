package anightdazingzoroark.riftlib.internalMessage;

import anightdazingzoroark.riftlib.core.IAnimatable;
import anightdazingzoroark.riftlib.core.manager.AbstractAnimationData;
import anightdazingzoroark.riftlib.item.AnimatedItemStackHolder;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumHand;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Constructor;

public class AnimationDataResolver {
    @Nullable
    public static AbstractAnimationData<?, ?> resolveNBTAsData(@Nullable World world, @NotNull NBTTagCompound nbtTagCompound) {
        if (world == null) return null;

        String targetType = nbtTagCompound.getString("AnimationTargetType");

        //anything commented out will be dealt with later :tm:
        return switch (targetType) {
            case "Entity" -> resolveEntity(world, nbtTagCompound.getInteger("EntityID"));
            case "Projectile" -> resolveEntity(world, nbtTagCompound.getInteger("ProjectileID"));
            case "TileEntity" -> {
                if (world.provider.getDimension() != nbtTagCompound.getInteger("Dimension")) yield null;
                BlockPos pos = BlockPos.fromLong(nbtTagCompound.getLong("BlockPos"));
                if (!world.isBlockLoaded(pos)) yield null;
                TileEntity tile = world.getTileEntity(pos);
                if (tile == null || tile.isInvalid() || !(tile instanceof IAnimatable<?> animatable)) yield null;
                if (!nbtTagCompound.getString("TileEntity").equals(String.valueOf(TileEntity.getKey(tile.getClass())))) yield null;
                yield animatable.getAnimationData();
            }
            //case "Armor" -> resolveArmor(world, nbtTagCompound);
            //case "ItemStack" -> resolveItemStack(world, nbtTagCompound);
            default -> null;
        };
    }

    private static AbstractAnimationData<?, ?> resolveEntity(@NotNull World world, int entityId) {
        Entity entity = world.getEntityByID(entityId);
        if (!(entity instanceof IAnimatable<?> animatable)) return null;
        return animatable.getAnimationData();
    }

    /*
    private static AbstractAnimationData<?, ?> resolveItemStack(@NotNull World world, @NotNull NBTTagCompound nbtTagCompound) {
        int entityHolderID = nbtTagCompound.getInteger("EntityHolderID");
        int handIndex = nbtTagCompound.getByte("EntityHolderHand");
        if (entityHolderID < 0 || handIndex < 0 || handIndex >= EnumHand.values().length) return null;

        Entity holderEntity = world.getEntityByID(entityHolderID);
        if (!(holderEntity instanceof EntityLivingBase entityHolder)) return null;

        EnumHand hand = EnumHand.values()[handIndex];
        ItemStack serverStack = entityHolder.getHeldItem(hand);
        if (serverStack.isEmpty()) return null;

        ItemStack expectedStack = new ItemStack(nbtTagCompound.getCompoundTag("Stack"));
        if (!isSameStack(serverStack, expectedStack)) return null;

        return this.createItemStackHolder(world, serverStack.copy());
    }

    private AnimatedItemStackHolder createItemStackHolder(@NotNull World world, ItemStack stack) {
        String holderClassName = this.targetData.getString("HolderClass");
        if (holderClassName.isEmpty()) return null;

        try {
            Class<?> rawHolderClass = Class.forName(holderClassName);
            Class<? extends AnimatedItemStackHolder> holderClass = rawHolderClass.asSubclass(AnimatedItemStackHolder.class);
            Constructor<? extends AnimatedItemStackHolder> constructor = holderClass.getDeclaredConstructor(ItemStack.class);
            constructor.setAccessible(true);
            return constructor.newInstance(stack);
        }
        catch (ReflectiveOperationException | ClassCastException e) {
            return null;
        }
    }

    private static boolean isSameStack(ItemStack first, ItemStack second) {
        return !first.isEmpty()
                && !second.isEmpty()
                && ItemStack.areItemsEqual(first, second)
                && ItemStack.areItemStackTagsEqual(first, second);
    }
     */
}
