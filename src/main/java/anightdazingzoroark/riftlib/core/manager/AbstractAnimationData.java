package anightdazingzoroark.riftlib.core.manager;

import anightdazingzoroark.riftlib.animation.AnimationTicker;
import anightdazingzoroark.riftlib.core.AnimatableRunValue;
import anightdazingzoroark.riftlib.core.IAnimatable;
import anightdazingzoroark.riftlib.core.util.Color;
import anightdazingzoroark.riftlib.core.controller.AnimationController;
import anightdazingzoroark.riftlib.core.controller.AnimationControllerState;
import anightdazingzoroark.riftlib.core.processor.IBone;
import anightdazingzoroark.riftlib.core.snapshot.BoneSnapshot;
import anightdazingzoroark.riftlib.geo.GeoLocator;
import anightdazingzoroark.riftlib.geo.GeoModel;
import anightdazingzoroark.riftlib.internalMessage.RiftLibApplyMessageEffect;
import anightdazingzoroark.riftlib.model.AnimatedLocator;
import anightdazingzoroark.riftlib.model.AnimatedGeoModel;
import anightdazingzoroark.riftlib.model.ServerModelRegistry;
import anightdazingzoroark.riftlib.molang.MolangParser;
import anightdazingzoroark.riftlib.molang.MolangScope;
import anightdazingzoroark.riftlib.molang.expressions.MolangExpression;
import anightdazingzoroark.riftlib.molang.math.IValue;
import anightdazingzoroark.riftlib.molang.math.MolangFunction;
import anightdazingzoroark.riftlib.particle.ParticleBuilder;
import anightdazingzoroark.riftlib.proxy.ServerProxy;
import anightdazingzoroark.riftlib.resource.client.RiftLibCacheClient;
import anightdazingzoroark.riftlib.resource.server.RiftLibCacheServer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.relauncher.Side;
import org.apache.commons.lang3.tuple.Pair;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * This class is to hold information pertaining to animation data for an animated object
 * */
public abstract class AbstractAnimationData<T, D extends AbstractAnimationData<T, D>> {
    @NotNull
    private final T holder;
    @NotNull
    private final IAnimatable<D> animatable;
    @NotNull
    private final Map<String, Pair<IBone, BoneSnapshot>> boneSnapshotCollection = new HashMap<>();
    @NotNull
    private final Map<String, AnimationController<?, ? extends D>> animationControllers = new HashMap<>();
    @NotNull
    private final Map<String, Double> initAnimationValues = new HashMap<>();
    @NotNull
    private final Map<String, Supplier<Double>> onUpdateAnimationValues = new HashMap<>();
    @NotNull
    private final Map<String, AnimatableRunValue> animationMessageEffects = new HashMap<>();
    @NotNull
    private final Map<String, GeoModel> modelCopies = new HashMap<>();
    @NotNull
    protected final Map<String, MolangFunction> molangQueries = new HashMap<>();
    @NotNull
    protected final Map<String, AnimatedLocator> animatedLocators = new HashMap<>();
    @NotNull
    private final Map<String, List<AnimatedLocator>> animatedLocatorsByTag = new HashMap<>();
    private int animatedLocatorTicker;
    @NotNull
    private final MolangParser parser;
    @NotNull
    private final MolangScope dataScope;
    private static final int MAX_CACHED_EXPRESSIONS = 256;
    @NotNull
    private final LinkedHashMap<String, MolangExpression> expressions = new LinkedHashMap<>(16, 0.75F, true);
    @Nullable
    protected GeoModel currentModel;
    public double tick;
    public boolean isFirstTick = true;
    public AnimationTicker clientTicker;
    public boolean shouldPlayWhilePaused = false;
    private boolean serverSynced;
    private boolean initialized;

    //time values meant for molang queries
    @NotNull
    private Color renderColor = Color.WHITE;

    public double animTime;
    public double deltaTime;
    public double lifeTime;

    public AbstractAnimationData(@NotNull T holder, @NotNull IAnimatable<D> animatable) {
        this(holder, animatable, FMLCommonHandler.instance().getSide().isClient()
                ? RiftLibCacheClient.getInstance().parser : RiftLibCacheServer.getInstance().parser);
    }

    @SuppressWarnings("unchecked")
    protected AbstractAnimationData(@NotNull T holder, @NotNull IAnimatable<D> animatable, @NotNull MolangParser parser) {
        this.holder = holder;
        this.animatable = animatable;
        this.dataScope = new MolangScope(null, animatable);
        this.parser = parser;
        this.createMolangQueries();
        animatable.initializeAnimationData((D) this);
        this.initAnimationVariables();
        this.initialized = true;
    }

    /**
     * Animation-driven vertex tint, reset before each animation evaluation.
     * */
    @NotNull
    public Color getRenderColor() {
        return this.renderColor;
    }

    public void setRenderColor(@NotNull Color color) {
        this.renderColor = color;
    }

    @NotNull
    public T getHolder() {
        return this.holder;
    }

    @NotNull
    public IAnimatable<D> getAnimatable() {
        return this.animatable;
    }

    //-----initialization methods start here-----
    /**
     * This registers animation controllers
     * */
    public void addAnimationController(@NotNull AnimationController<?, ? extends D> animationController) {
        String name = animationController.getName();
        if (name.isEmpty()) throw new IllegalStateException("Blank animation controller name is reserved for singleton animations!");
        this.animationControllers.put(animationController.getName(), animationController);
    }

    /**
     * Helper that registers an animation that will load the moment this entity starts rendering
     */
    public void addAnimation(@NotNull String animationName) {
        this.addAnimation(animationName, data -> true);
    }

    /**
     * Same as above w support for anim predicate
     */
    public void addAnimation(@NotNull String animationName, @NotNull Function<D, Boolean> animationPredicate) {
        AnimationController<?, ? extends D> animationController = this.animationControllers.computeIfAbsent(
                "", name -> new AnimationController<>(
                        this.animatable, name, "default", new AnimationControllerState<D>("default")
                )
        );
        animationController.getState("default").addAnimation(animationName, animationPredicate::apply);
    }

    /**
     * Helper that registers a particle effect that will load the moment this entity starts rendering
     */
    public void addParticleEffect(@NotNull String particleName, @NotNull String locatorName) {
        AnimationController<?, ? extends D> animationController = this.animationControllers.computeIfAbsent(
                "", name -> new AnimationController<>(
                        this.animatable, name, "default", new AnimationControllerState<D>("default")
                )
        );
        animationController.getState("default").addParticleEffect(particleName, locatorName);
    }

    /**
     * Same as above but with builder
     */
    public void addParticleEffect(@NotNull ParticleBuilder particleBuilder, @NotNull String locatorName) {
        AnimationController<?, ? extends D> animationController = this.animationControllers.computeIfAbsent(
                "", name -> new AnimationController<>(
                        this.animatable, name, "default", new AnimationControllerState<D>("default")
                )
        );
        animationController.getState("default").addParticleEffect(particleBuilder, locatorName);
    }

    /**
     * This only runs once and will run when this object just started rendering
     * This is meant for updating molang variables once.
     */
    public void addInitAnimationValue(@NotNull String name, double value) {
        this.initAnimationValues.put(name, value);
    }

    /**
     * This runs as long as the holder gets rendered on client or ticked on server
     * This is meant for updating molang variables repeatedly
     */
    public void addOnUpdateAnimationValue(@NotNull String name, @NotNull Supplier<Double> value) {
        this.onUpdateAnimationValues.put(name, value);
    }

    /**
     * This allows for running custom code from animations on the server or client
     */
    public void addAnimationMessageEffect(@NotNull String name, @NotNull AnimatableRunValue animMessageEffect) {
        this.animationMessageEffects.put(name, animMessageEffect);
    }
    //-----initialization methods end here-----

    public void createAnimatedObjects(GeoModel model) {
        //update animated locators based on the model
        if (this.currentModel != model) {
            this.animatedLocators.clear();
            this.animatedLocatorsByTag.clear();

            for (GeoLocator locator : model.getAllLocators()) {
                if (locator == null) continue;
                this.animatedLocators.put(locator.getName(), new AnimatedLocator(locator, this));
            }

            for (AnimatedLocator locator : this.animatedLocators.values()) {
                for (String tag : locator.getTags()) {
                    List<AnimatedLocator> taggedLocators = this.animatedLocatorsByTag.computeIfAbsent(tag, key -> new ArrayList<>());
                    if (!taggedLocators.contains(locator)) taggedLocators.add(locator);
                }
            }

            this.currentModel = model;
        }
    }

    //-----animated locator stuff starts here-----
    public void updateAnimatedLocators() {
        this.animatedLocatorTicker = 0;
        for (AnimatedLocator locator : this.animatedLocators.values()) locator.setUpdated(true);
    }

    public void tickAnimatedLocators() {
        if (this.animatedLocators.isEmpty()) return;
        if (this.animatedLocatorTicker < 5) {
            this.animatedLocatorTicker++;
        }
        else {
            for (AnimatedLocator locator : this.animatedLocators.values()) locator.setUpdated(false);
            this.animatedLocatorTicker = 0;
        }
    }

    @Nullable
    public AnimatedLocator getAnimatedLocator(@NotNull String name) {
        this.ensureAnimatedObjects();
        return this.animatedLocators.get(name);
    }

    @NotNull
    public Map<String, AnimatedLocator> getAnimatedLocators() {
        this.ensureAnimatedObjects();
        return this.animatedLocators;
    }

    @NotNull
    public Map<String, List<AnimatedLocator>> getAnimatedLocatorsByTag() {
        this.ensureAnimatedObjects();
        return this.animatedLocatorsByTag;
    }

    private void ensureAnimatedObjects() {
        if (!this.initialized || this.currentModel != null || this.animatable.getAnimationData() != this) return;
        AnimatedGeoModel<IAnimatable<D>> model = ServerModelRegistry.getServerModel(this.animatable);
        if (model != null) this.createAnimatedObjects(model.getModel(this.animatable));
    }

    public GeoModel getOrCreateModelCopy(String identifier, Supplier<GeoModel> modelSupplier) {
        GeoModel model = this.modelCopies.get(identifier);
        if (model != null) return model;

        model = modelSupplier.get();
        this.modelCopies.put(identifier, model);
        return model;
    }
    //-----animated locator stuff ends here-----

    /**
     * Helper flag to mark anim data as synced with server
     * */
    public boolean isServerSynced() {
        return this.serverSynced;
    }

    public void setServerSynced(boolean serverSynced) {
        this.serverSynced = serverSynced;
    }

    @NotNull
    public Map<String, Pair<IBone, BoneSnapshot>> getBoneSnapshotCollection() {
        return this.boneSnapshotCollection;
    }

    @NotNull
    public Map<String, AnimationController<?, ? extends D>> getAnimationControllers() {
        return this.animationControllers;
    }

    public Map<String, AnimatableRunValue> getAnimationMessageEffects() {
        return Map.copyOf(this.animationMessageEffects);
    }

    /**
     * Check if all animations in the current state in the given controller have reached the end of their play cycle
     * */
    public boolean allAnimationsFinished(String controllerName) {
        for (Map.Entry<String, AnimationController<?, ? extends D>> animationControllerEntry : this.animationControllers.entrySet()) {
            if (!(animationControllerEntry.getKey().equals(controllerName))) continue;
            return animationControllerEntry.getValue().allAnimationsFinished();
        }
        return false;
    }

    //-----anim variable related stuff starts here-----
    private void initAnimationVariables() {
        for (Map.Entry<String, Double> animatableValue : this.initAnimationValues.entrySet()) {
            this.setVariable(animatableValue.getKey(), animatableValue.getValue());
        }
    }

    public void updateAnimationVariables() {
        for (Map.Entry<String, Supplier<Double>> animatableValue : this.onUpdateAnimationValues.entrySet()) {
            this.setVariable(animatableValue.getKey(), animatableValue.getValue().get());
        }
    }

    /**
     * Set variable of course.
     * */
    public void setVariable(String variableName, double value) {
        this.parser.withScope(this.dataScope, () -> parser.setVariable(variableName, value));
    }

    /**
     * Get variable and return its value.
     * */
    public double getVariable(String name) {
        return Objects.requireNonNull(this.parser.withScope(this.dataScope, () -> this.parser.getVariable(name).get()));
    }

    public void parseExpression(@NotNull String expression) {
        this.evaluateExpression(expression);
    }

    public double evaluateExpression(@NotNull String expression) {
        return Objects.requireNonNull(this.parser.withScope(this.dataScope, () -> {
            try {
                MolangExpression parsed = this.expressions.get(expression);
                if (parsed == null) {
                    parsed = this.parser.parseExpression(expression, this);
                    if (this.expressions.size() >= MAX_CACHED_EXPRESSIONS) this.expressions.pollFirstEntry();
                    this.expressions.put(expression, parsed);
                }
                return parsed.get();
            }
            catch (Exception e) {
                throw new RuntimeException(e);
            }
        }));
    }
    //-----anim variable related stuff ends here-----

    /**
     * Helper for sending animation messages. Return value determines whether or not
     * it was able to send a message.
     * */
    public boolean sendMessage(@NotNull String messageName) {
        //ensure world exists
        if (this.getWorld() == null) return false;

        //get run value
        AnimatableRunValue effect = this.animationMessageEffects.get(messageName);
        if (effect == null) return false;

        //define return value and side order
        boolean toReturn = false;
        Side[] sideOrder = effect.sideOrder();
        if (sideOrder == null || sideOrder.length == 0) sideOrder = new Side[]{Side.CLIENT}; //client is presumed target if no side order is defined

        //iterate over all side orders
        for (Side side : sideOrder) {
            if (side == Side.SERVER) {
                if (this.getWorld().isRemote) {
                    if (ServerProxy.MESSAGE_WRAPPER == null) continue;
                    ServerProxy.MESSAGE_WRAPPER.sendToServer(new RiftLibApplyMessageEffect(this, messageName));
                }
                else effect.runValue().run();
                toReturn = true;
            }
            else if (side == Side.CLIENT) {
                if (this.getWorld().isRemote) effect.runValue().run();
                else {
                    if (ServerProxy.MESSAGE_WRAPPER == null) continue;
                    ServerProxy.MESSAGE_WRAPPER.sendToAll(new RiftLibApplyMessageEffect(this, messageName));
                }
                toReturn = true;
            }
        }

        return toReturn;
    }

    @NotNull
    public MolangParser getParser() {
        return this.parser;
    }

    @NotNull
    public MolangScope getDataScope() {
        return this.dataScope;
    }

    /**
     * This is for updating animation data while its animating
     * */
    public abstract void updateOnDataTick();

    /**
     * Determine the validity of the holder
     * */
    public abstract boolean isValid();

    /**
     * This is for sending animation data and identifying info from server to client
     * for server models.
     * */
    @NotNull
    public NBTTagCompound getNBT() {
        NBTTagCompound toReturn = new NBTTagCompound();
        toReturn.setDouble("Tick", this.tick);

        //setting molang variables
        NBTTagCompound molangVariablesNBT = new NBTTagCompound();
        for (Map.Entry<String, Double> entry : this.dataScope.getValues().entrySet()) {
            molangVariablesNBT.setDouble(entry.getKey(), entry.getValue());
        }
        toReturn.setTag("MolangVariables", molangVariablesNBT);

        NBTTagCompound controllerSpeeds = new NBTTagCompound();
        for (Map.Entry<String, AnimationController<?, ? extends D>> entry : this.animationControllers.entrySet()) {
            controllerSpeeds.setDouble(entry.getKey(), entry.getValue().getAnimationSpeed());
        }
        toReturn.setTag("AnimationControllerSpeeds", controllerSpeeds);

        return toReturn;
    }

    /**
     * This is for receiving animation data from server to client
     * for server models
     * */
    public void readNBT(@NotNull NBTTagCompound nbtTagCompound) {
        this.tick = nbtTagCompound.getDouble("Tick");

        //read and set molang variables from nbt
        NBTTagCompound variablesTag = nbtTagCompound.getCompoundTag("MolangVariables");
        Map<String, Double> values = new HashMap<>();
        for (String key : variablesTag.getKeySet()) {
            values.put(key, variablesTag.getDouble(key));
        }
        this.dataScope.replaceValues(values);

        NBTTagCompound controllerSpeeds = nbtTagCompound.getCompoundTag("AnimationControllerSpeeds");
        for (Map.Entry<String, AnimationController<?, ? extends D>> entry : this.animationControllers.entrySet()) {
            if (controllerSpeeds.hasKey(entry.getKey(), 99)) {
                entry.getValue().setAnimationSpeed(controllerSpeeds.getDouble(entry.getKey()));
            }
        }
    }

    //-----molang query related stuff starts here-----
    /**
     * Each AnimationData class is to have their own molang queries in addition to the ones here shared amongst all
     * */
    protected void createMolangQueries() {
        //-----for data specifically-----
        this.registerMolangQuery("anim_time", (values, animData) -> this.animTime);
        this.registerMolangQuery("delta_time", (values, animData) -> this.deltaTime);
        this.registerMolangQuery("life_time", (values, animData) -> this.lifeTime);
        //-----for world-----
        this.registerMolangQuery("actor_count", (values, animData) -> {
            World world = this.getWorld();
            if (world == null) return 0D;
            return (double) world.loadedEntityList.size();
        });
        this.registerMolangQuery("time_of_day", (values, animData) -> {
            World world = this.getWorld();
            if (world == null) return 0D;
            return world.getTotalWorldTime() / 24000D;
        });
        this.registerMolangQuery("moon_phase", (values, animData) -> {
            World world = this.getWorld();
            if (world == null) return 0D;
            return (double) world.getMoonPhase();
        });
    }

    protected void registerMolangQuery(String name, BiFunction<IValue[], AbstractAnimationData<?, ?>, ?> operation) {
        this.registerMolangQuery(name, 0, operation);
    }

    /**
     * Helper function to simplify creation of molang queries
     * */
    protected void registerMolangQuery(String name, int argCount, BiFunction<IValue[], AbstractAnimationData<?, ?>, ?> operation) {
        String queryName = "query." + name;
        this.molangQueries.put(queryName, new MolangFunction(queryName, argCount, operation));
    }

    public Map<String, MolangFunction> getMolangQueries() {
        return Map.copyOf(this.molangQueries);
    }
    //-----molang query related stuff ends here-----

    @Nullable
    public abstract World getWorld();
}
