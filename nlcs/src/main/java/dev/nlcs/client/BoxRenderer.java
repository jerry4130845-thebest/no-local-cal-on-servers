package dev.nlcs.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Sheep;
import net.neoforged.neoforge.client.event.RenderLivingEvent;

final class BoxRenderer {
    private static final ResourceLocation WHITE = ResourceLocation.withDefaultNamespace("textures/block/white_concrete.png");
    // Bits of each corner index select +X, top, +Z. Last three fields are outward normals.
    private static final int[][] FACES = {
        {1,3,7,5, 1,0,0}, {0,4,6,2, -1,0,0}, {2,6,7,3, 0,1,0},
        {0,1,5,4, 0,-1,0}, {4,5,7,6, 0,0,1}, {0,2,3,1, 0,0,-1}
    };
    private boolean tried;
    private MethodHandle parent;

    boolean namesAvailable(Metrics metrics) {
        if (!tried) {
            tried = true;
            try {
                var lookup = MethodHandles.privateLookupIn(LivingEntityRenderer.class, MethodHandles.lookup());
                var type = MethodType.methodType(void.class, Entity.class, float.class, float.class,
                        PoseStack.class, MultiBufferSource.class, int.class);
                parent = lookup.findSpecial(EntityRenderer.class, "render", type, LivingEntityRenderer.class);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
                metrics.warn("vanilla name path unavailable", failure);
            }
        }
        return parent != null;
    }

    private static int tint(LivingEntity e) {
        if (e instanceof Cow) return 0xFF997B66;
        if (e instanceof Sheep) return 0xFFD3D0C4;
        if (e instanceof Pig) return 0xFFD39D99;
        if (e instanceof Chicken) return 0xFFDAD3A7;
        return 0xFF81A5BC;
    }

    void draw(RenderLivingEvent.Pre<?, ?> event, LivingEntity e, boolean player, Metrics metrics) throws Throwable {
        PoseStack stack = event.getPoseStack();
        MultiBufferSource buffers = event.getMultiBufferSource();
        int light = event.getPackedLight();
        float half = e.getBbWidth() * 0.5f, height = e.getBbHeight();
        if (!(half > 0 && height > 0 && half < 8 && height < 16)) { metrics.skip("protected"); return; }
        int color = tint(e);
        // The dispatcher has already translated this pose to the interpolated entity position.
        stack.pushPose();
        try {
            PoseStack.Pose pose = stack.last();
            VertexConsumer out = buffers.getBuffer(RenderType.entitySolid(WHITE));
            // Nothing below can safely fall back to another model after buffer writes begin.
            event.setCanceled(true);
            for (int[] face : FACES) {
                for (int i = 0; i < 4; i++) {
                    int v = face[i];
                    out.addVertex(pose, (v & 1) == 0 ? -half : half, (v & 2) == 0 ? 0 : height, (v & 4) == 0 ? -half : half)
                            .setColor(color).setUv(i == 1 || i == 2 ? 1f : 0f, i >= 2 ? 1f : 0f)
                            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, face[4], face[5], face[6]);
                }
            }
            metrics.replaced(player);
        } finally {
            stack.popPose();
        }
        if (parent != null) {
            float partial = event.getPartialTick();
            float yaw = Mth.lerp(partial, e.yRotO, e.getYRot());
            parent.invoke(event.getRenderer(), e, yaw, partial, stack, buffers, light);
        }
    }
}
