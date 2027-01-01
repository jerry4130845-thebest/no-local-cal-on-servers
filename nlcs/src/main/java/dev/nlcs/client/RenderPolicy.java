package dev.nlcs.client;

import java.lang.reflect.Method;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.entity.ChickenRenderer;
import net.minecraft.client.renderer.entity.CowRenderer;
import net.minecraft.client.renderer.entity.PigRenderer;
import net.minecraft.client.renderer.entity.SheepRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.fml.ModList;

final class RenderPolicy {
    private Object iris;
    private Method shaders, shadows;
    private boolean tried, unknown;

    void reset() {
        tried = unknown = false;
        iris = null;
        shaders = shadows = null;
    }

    String shaderBlock(Metrics metrics) {
        try {
            if (!tried) {
                tried = true;
                if (ModList.get().isLoaded("iris")) {
                    Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                    iris = api.getMethod("getInstance").invoke(null);
                    shaders = api.getMethod("isShaderPackInUse");
                    shadows = api.getMethod("isRenderingShadowPass");
                    unknown = iris == null;
                }
            }
            if (unknown) return "unknown";
            if (iris != null && (!Boolean.FALSE.equals(shaders.invoke(iris)) || !Boolean.FALSE.equals(shadows.invoke(iris)))) return "shader";
            return null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            unknown = true;
            metrics.warn("iris", error);
            return "unknown";
        }
    }

    static Class<?> renderer(LivingEntity entity) {
        Class<?> type = entity.getClass();
        if (type == RemotePlayer.class) return PlayerRenderer.class;
        if (type == Cow.class) return CowRenderer.class;
        if (type == Sheep.class) return SheepRenderer.class;
        if (type == Chicken.class) return ChickenRenderer.class;
        if (type == Pig.class) return PigRenderer.class;
        return null;
    }

    static String protection(Minecraft mc, LivingEntity e) {
        if (e == mc.player || e == mc.getCameraEntity() || e.isRemoved() || !e.isAlive()
                || e.isInvisible() || e.isSpectator() || mc.shouldEntityAppearGlowing(e)
                || e.isCurrentlyGlowing() || e.isOnFire() || e.isBaby() || e.isPassenger() || e.isVehicle()
                || e.getPose() != Pose.STANDING || !e.onGround() || e.isInWaterOrBubble() || e.isInLava()
                || e.isFullyFrozen() || e.isAutoSpinAttack() || e.isFallFlying()) return "protected";
        if (e instanceof Animal a) {
            if (a.hasCustomName() || a.isCustomNameVisible()) return "named";
            if (a.isLeashed() || a.isInLove() || a.getTarget() != null) return "protected";
        }
        if (mc.crosshairPickEntity == e || mc.hitResult instanceof EntityHitResult hit && hit.getEntity() == e) return "aim";
        if (e.swinging || e.isUsingItem() || e.hurtTime > 0 || e.deathTime > 0 || e.isSprinting()
                || e.getLastHurtByMob() != null || e.getDeltaMovement().horizontalDistanceSqr() > 0.0004) return "active";
        return null;
    }
}
