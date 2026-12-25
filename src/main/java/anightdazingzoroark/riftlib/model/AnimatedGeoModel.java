package anightdazingzoroark.riftlib.model;

import java.util.*;

import anightdazingzoroark.riftlib.RiftLib;
import anightdazingzoroark.riftlib.block.AnimatedBlockStateHolder;
import anightdazingzoroark.riftlib.core.IAnimatable;
import anightdazingzoroark.riftlib.core.manager.AbstractAnimationData;

import anightdazingzoroark.riftlib.internalMessage.RiftLibTickClientFromServer;
import anightdazingzoroark.riftlib.proxy.ServerProxy;
import net.minecraft.client.Minecraft;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.MinecraftForge;
import anightdazingzoroark.riftlib.animation.AnimationTicker;
import anightdazingzoroark.riftlib.core.IAnimatableModel;
import anightdazingzoroark.riftlib.core.builder.Animation;
import anightdazingzoroark.riftlib.core.processor.AnimationProcessor;
import anightdazingzoroark.riftlib.core.processor.IBone;
import anightdazingzoroark.riftlib.geo.GeoBone;
import anightdazingzoroark.riftlib.geo.GeoLocator;
import anightdazingzoroark.riftlib.geo.GeoModel;
import anightdazingzoroark.riftlib.model.provider.GeoModelProvider;
import anightdazingzoroark.riftlib.resource.client.RiftLibCacheClient;
import anightdazingzoroark.riftlib.resource.server.RiftLibCacheServer;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

@SuppressWarnings({"unchecked" })
public abstract class AnimatedGeoModel<T extends IAnimatable<?>> extends GeoModelProvider<T> implements IAnimatableModel<T> {
	private static final long MAX_SERVER_SYNC_PREDICTION_TICKS = 3L;
	private final AnimationProcessor animationProcessor;
	//only relevant for server side models
	private final Map<AbstractAnimationData<?, ?>, ServerTickCheckpoint> serverTickCheckpoints = new WeakHashMap<>();
	protected GeoModel currentModel;

	protected AnimatedGeoModel() {
		this.animationProcessor = new AnimationProcessor();
	}

    /** Registers a server model on both physical sides during mod initialization. */
    public static <A extends IAnimatable<?>> void registerServerModel(
            @NotNull Class<A> animatableClass, @NotNull java.util.function.Supplier<? extends AnimatedGeoModel<A>> modelFactory
    ) {
        ServerModelRegistry.registerServerModel(animatableClass, modelFactory);
    }

	//-----client only stuff starts here-----
	@SideOnly(Side.CLIENT)
	@Override
	public void setClientAnimations(T entity) {
		// Each animation has it's own collection of animations (called the
		// EntityAnimationManager), which allows for multiple independent animations
		AbstractAnimationData<?, ?> animData = this.getAnimationData(entity);

		//helper flag for checking for server model
		IAnimatable<?> animatable = animData.getAnimatable();
        boolean registeredServerModel = ServerModelRegistry.hasServerModel(animatable);
        boolean hasServerModel = registeredServerModel || animData.isServerSynced();
		GeoModel model = this.getModel(entity);
		List<IBone> modelRenderers = this.getModelRenderers(model);
		this.createAndUpdateAnimatedLocators(entity);

		if (registeredServerModel && !animData.isServerSynced()) return;

		//if there is no server model, the client will be the main authority in
		//ticking animations.
		if (!hasServerModel /*&& !(entity instanceof AnimatedBlockStateHolder)*/ && animData.clientTicker == null) {
			AnimationTicker ticker = new AnimationTicker(animData);
			animData.clientTicker = ticker;
			MinecraftForge.EVENT_BUS.register(ticker);
		}

		//update the seek time as long as the game is not paused (unless
		//explicitly set in the anim data)
		if (!Minecraft.getMinecraft().isGamePaused() || animData.shouldPlayWhilePaused) {
			float partialTicks = Minecraft.getMinecraft().getRenderPartialTicks();
			this.seekTime = hasServerModel ?
					this.getServerSyncedSeekTime(animData, partialTicks) :
					animData.tick + partialTicks;
		}
		else this.seekTime = animData.tick;

		//update molang related information while the entity is rendered and game is not
		//paused (unless explicitly set in the anim data)
		if (!Minecraft.getMinecraft().isGamePaused() || animData.shouldPlayWhilePaused) {
			if (!hasServerModel) animData.updateAnimationVariables();
			animData.updateOnDataTick();
		}

		//process animations
		if (!modelRenderers.isEmpty()) {
			this.animationProcessor.tickAnimation(
					animatable, modelRenderers, this.seekTime,
					this.shouldCrashOnMissing,
					true
			);
		}
	}

	@SideOnly(Side.CLIENT)
	@SuppressWarnings("unchecked")
	public void prepareClientAnimationPose(IAnimatable<?> entity) {
		T typedEntity = (T) entity;
		this.setClientAnimations(typedEntity);
		this.createAndUpdateAnimatedLocators(typedEntity);
	}

	/**
	 * Keep locators current on held poses. Full updates still dispatch to the original override.
	 * */
	@SideOnly(Side.CLIENT)
	public void prepareClientAnimationPose(@NotNull T entity, boolean reusePose) {
		if (reusePose) this.createAndUpdateAnimatedLocators(entity);
		else this.prepareClientAnimationPose(entity);
	}

	@SideOnly(Side.CLIENT)
	private double getServerSyncedSeekTime(AbstractAnimationData<?, ?> animData, float partialTicks) {
		ServerTickCheckpoint checkpoint = this.serverTickCheckpoints.computeIfAbsent(
				animData, data -> new ServerTickCheckpoint(data.tick, this.getClientWorldTime(data))
		);

		if (animData.tick > checkpoint.serverTick) {
			checkpoint.serverTick = animData.tick;
			checkpoint.clientWorldTime = this.getClientWorldTime(animData);
		}

		long elapsedClientTicks = Math.clamp(
				this.getClientWorldTime(animData) - checkpoint.clientWorldTime, 0L,
                MAX_SERVER_SYNC_PREDICTION_TICKS
		);
		double seekTime = checkpoint.serverTick + elapsedClientTicks + partialTicks;

		checkpoint.lastSeekTime = Math.max(seekTime, checkpoint.lastSeekTime);
		return checkpoint.lastSeekTime;
	}

	@SideOnly(Side.CLIENT)
	private long getClientWorldTime(AbstractAnimationData<?, ?> animData) {
		return animData.getWorld() != null ? animData.getWorld().getTotalWorldTime() : 0L;
	}
	//-----client only stuff ends here-----

	//-----server only stuff starts here-----
	public void setServerAnimations(T entity) {
		AbstractAnimationData<?, ?> animData = entity.getAnimationData();
		animData.setServerSynced(true);

		//model is set here
		GeoModel model = this.getServerSyncedModel(animData, this.getModelIdentifier(entity));
		if (model != this.currentModel) this.setCurrentModel(model);
		List<IBone> modelRenderers = this.getModelRenderers(model);

		//create and update locators on the model
		this.createAndUpdateAnimatedLocators(entity);

		//tick anim data
		animData.tick++;
		animData.tickAnimatedLocators();
		animData.updateAnimationVariables();
		animData.updateOnDataTick();

		//send tick to all clients after the server has advanced the model
		ServerProxy.SERVER_MODEL_MESSAGE_WRAPPER.sendToAll(new RiftLibTickClientFromServer(animData));

		//process animations
		if (!modelRenderers.isEmpty()) {
			this.animationProcessor.tickAnimation(
					entity, modelRenderers, animData.tick,
					this.shouldCrashOnMissing,
					false
			);
		}
	}

	public void prepareServerSyncedAnimationData(T entity) {
		this.createAndUpdateAnimatedLocators(entity);
	}
	//-----server only stuff ends here-----

	public void createAndUpdateAnimatedLocators(T entity) {
		AbstractAnimationData<?, ?> animData = this.getAnimationData(entity);
		animData.createAnimatedObjects(this.getModel(entity));
		animData.updateAnimatedLocators();
	}

	public GeoModel getModel(T object) {
		AbstractAnimationData<?, ?> animData = this.getAnimationData(object);
		String identifier = this.getModelIdentifier(object);
		if (animData.getHolder() instanceof TileEntity || ServerModelRegistry.hasServerModel(object) || animData.isServerSynced()) {
			GeoModel model = this.getServerSyncedModel(animData, identifier);
			if (model != this.currentModel) this.setCurrentModel(model);
			return model;
		}
		return this.getModel(identifier);
	}

    private AbstractAnimationData<?, ?> getAnimationData(T object) {
        if (object instanceof AnimatedBlockStateHolder holder
                && holder.getTileEntity() instanceof IAnimatable<?> tile
                && !ServerModelRegistry.hasServerModel(tile)) return tile.getAnimationData();
        return object.getAnimationData();
    }

	@Override
	public GeoModel getModel(@NotNull String identifier) {
		GeoModel model = super.getModel(identifier);
		if (model == null) throw new IllegalCallerException("Could not find model of identifier "+identifier);

		//change current model
		if (model != this.currentModel) this.setCurrentModel(model);

		return model;
	}

	private GeoModel getServerSyncedModel(AbstractAnimationData<?, ?> animData, String identifier) {
		return animData.getOrCreateModelCopy(identifier, () -> {
			GeoModel sharedModel = super.getModel(identifier);
			if (sharedModel == null) throw new IllegalCallerException("Could not find model of identifier "+identifier);

			return sharedModel.copy();
		});
	}

	@Override
	@Nullable
	public Animation getAnimations(@NotNull String name, IAnimatable<?> animatable) {
		Map<String, Animation> animations = FMLCommonHandler.instance().getSide().isClient() ?
				RiftLibCacheClient.getInstance().getAnimations().get(this.getModId()) : RiftLibCacheServer.getInstance().getAnimations().get(this.getModId());
		return animations.get(name);
	}

	@Override
	public AnimationProcessor getAnimationProcessor() {
		return this.animationProcessor;
	}

	@Override
	public IBone getBone(String boneName) {
		for (IBone bone : this.getModelRenderers(this.currentModel)) {
			if (bone.getName().equals(boneName)) return bone;
		}

		RiftLib.LOGGER.warn("Cannot find bone {}.", boneName);
		return null;
	}

	@Override
	@NotNull
	public List<IBone> getBonesByTag(@NotNull String tag) {
		if (this.currentModel == null) return List.of();
		return List.copyOf(this.currentModel.getBonesByTag(tag));
	}

	private void setCurrentModel(GeoModel model) {
		this.getModelRenderers(model);
		this.currentModel = model;
	}

	private List<IBone> getModelRenderers(GeoModel model) {
		List<IBone> modelRenderers = new ArrayList<>();
		if (model == null) return modelRenderers;

		for (GeoBone bone : model.getTopLevelBones()) {
			this.collectModelRenderers(bone, modelRenderers);
		}
		return modelRenderers;
	}

	private void collectModelRenderers(GeoBone bone, List<IBone> modelRenderers) {
		this.addModelRenderer(bone, modelRenderers);

		for (GeoLocator childLocator : bone.childLocators) {
			this.addModelRenderer(childLocator, modelRenderers);
		}

		for (GeoBone childBone : bone.childBones) {
			this.collectModelRenderers(childBone, modelRenderers);
		}
	}

	private void addModelRenderer(IBone modelRenderer, List<IBone> modelRenderers) {
		modelRenderer.saveInitialSnapshot();
		modelRenderers.add(modelRenderer);
	}

	private static class ServerTickCheckpoint {
		private double serverTick;
		private long clientWorldTime;
		private double lastSeekTime;

		private ServerTickCheckpoint(double serverTick, long clientWorldTime) {
			this.serverTick = serverTick;
			this.clientWorldTime = clientWorldTime;
			this.lastSeekTime = serverTick;
		}
	}
}
