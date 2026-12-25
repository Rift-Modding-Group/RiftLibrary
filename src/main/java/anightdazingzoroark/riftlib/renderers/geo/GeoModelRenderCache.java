package anightdazingzoroark.riftlib.renderers.geo;

import anightdazingzoroark.riftlib.core.IAnimatable;
import anightdazingzoroark.riftlib.geo.GeoBone;
import anightdazingzoroark.riftlib.geo.GeoModel;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.entity.Entity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;

/**
 * Client render-thread cache for per-entity model copies. Shared client models always animate normally.
 * */
public class GeoModelRenderCache {
    private static final Map<GeoModel, GeoModelRenderCache> models = new WeakHashMap<>();
    private final WeakReference<Policy<?>> owner;
    private final int entityId;
    private int interval;
    private int sampleTick;
    private int lastDataTick;
    @Nullable
    private Object poseKey;
    private boolean cacheGeometry;
    @Nullable
    private BufferBuilder.State vertices;

    private GeoModelRenderCache(@NotNull Policy<?> owner, int entityId) {
        this.owner = new WeakReference<>(owner);
        this.entityId = entityId;
    }

    /**
     * Call before drawing if the renderer changed bone visibility or other model-local geometry.
     * */
    public static void invalidateGeometry(@NotNull GeoModel model) {
        GeoModelRenderCache cache = models.get(model);
        if (cache != null) cache.vertices = null;
    }

    public static <A extends Entity & IAnimatable<?>> boolean reusePose(
            @NotNull Policy<A> renderer, @NotNull GeoModel model, @NotNull A entity,
            @Nullable Entity camera, boolean cameraPrepared
    ) {
        int interval = 0;
        if (!cameraPrepared && camera != null && camera.world == entity.world && entity.isAddedToWorld()
                && !entity.isBeingRidden() && !entity.isRiding() && entity.getAnimationData().isServerSynced()) {
            interval = renderer.getAnimationUpdateInterval(entity, entity.getDistanceSq(camera));
        }
        if (interval <= 0) {
            if (!models.isEmpty()) models.remove(model);
            return false;
        }

        int id = entity.getEntityId();
        GeoModelRenderCache cache = models.get(model);
        if (cache == null || cache.owner.get() != renderer || cache.entityId != id) {
            cache = new GeoModelRenderCache(renderer, id);
            models.put(model, cache);
        }
        // Stagger updates so a group entering view together does not always animate on the same tick.
        int tick = entity.ticksExisted;
        int sample = tick - Math.floorMod((long) tick + id, interval);
        Object key = renderer.getAnimationCacheKey(entity);
        boolean reuse = cache.interval == interval && cache.sampleTick == sample && Objects.equals(cache.poseKey, key);
        cache.cacheGeometry = renderer.canCacheGeometry(entity);
        if (!reuse || !cache.cacheGeometry) cache.vertices = null;
        // Movement trackers accumulate just the current tick's displacement, even on a held pose.
        if (reuse && cache.lastDataTick != tick) entity.getAnimationData().updateOnDataTick();
        cache.lastDataTick = tick;
        cache.interval = interval;
        cache.sampleTick = sample;
        cache.poseKey = key;
        return reuse;
    }

    /**
     * Called with an open model-space buffer. Glow passes can reuse the same snapshot within a frame.
     * */
    @Nullable
    public static BufferBuilder.State renderVertices(
            @NotNull IGeoRenderer<?> renderer, @NotNull GeoModel model, @NotNull BufferBuilder buffer,
            float red, float green, float blue, float alpha
    ) {
        GeoModelRenderCache cache = null;
        if (renderer instanceof Policy<?> && !models.isEmpty() && red == 1f && green == 1f && blue == 1f && alpha == 1f) {
            cache = models.get(model);
            if (cache != null && (cache.owner.get() != renderer || !cache.cacheGeometry)) cache = null;
        }
        if (cache != null && cache.vertices != null) {
            buffer.setVertexState(cache.vertices);
            return cache.vertices;
        }
        for (GeoBone bone : model.getTopLevelBones()) {
            renderer.renderRecursively(buffer, bone, red, green, blue, alpha);
        }
        if (cache == null && !renderer.makeTranslucencyGlow()) return null;
        BufferBuilder.State vertices = buffer.getVertexState();
        if (cache != null) cache.vertices = vertices;
        return vertices;
    }

    /**
     * Override these methods on living or nonliving entity renderers to opt in.
     * */
    public interface Policy<A extends Entity & IAnimatable<?>> {
        /** Return zero for full animation, or a positive number of client ticks between samples. */
        default int getAnimationUpdateInterval(@NotNull A entity, double distanceSq) {
            return 0;
        }

        /** Return an immutable value identifying the current pose. Do not retain the entity or model. */
        @Nullable
        default Object getAnimationCacheKey(@NotNull A entity) {
            return null;
        }

        /** Reuse untinted model-space vertices only while the sampled pose is unchanged. */
        default boolean canCacheGeometry(@NotNull A entity) {
            return false;
        }
    }
}
