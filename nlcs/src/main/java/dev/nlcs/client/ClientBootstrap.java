package dev.nlcs.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;

public final class ClientBootstrap {
    private final SessionState session = new SessionState();
    private final ModeController mode = new ModeController();
    private final RenderPolicy policy = new RenderPolicy();
    private final BoxRenderer boxes = new BoxRenderer();
    private final Metrics metrics = new Metrics();
    private boolean frame, phase, ended, failedPlayers, failedAnimals, names, verified, sawLiving;
    private String block;
    private Vec3 rayStart, rayEnd;

    private ClientBootstrap() {}

    public static void register(IEventBus modEventBus) {
        var client = new ClientBootstrap();
        modEventBus.addListener(client.mode::register);
        modEventBus.addListener(client::reload);
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(client::tick);
        bus.addListener(client::begin);
        bus.addListener(client::stage);
        bus.addListener(EventPriority.LOWEST, client::living);
        bus.addListener(client::gui);
        bus.addListener(client::end);
        bus.addListener(client::unload);
        bus.addListener(client::leave);
        bus.addListener(client::logout);
    }

    private void reset() {
        frame = phase = ended = verified = false;
        failedPlayers = failedAnimals = false;
        policy.reset();
        session.clear();
        metrics.reset();
    }

    private void reload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) manager -> Minecraft.getInstance().execute(this::reset));
    }

    private void unload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) Minecraft.getInstance().execute(this::reset);
    }

    private void logout(ClientPlayerNetworkEvent.LoggingOut event) { reset(); }

    private void leave(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide() && event.getEntity() instanceof LivingEntity living) session.remove(living);
    }

    private void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        mode.poll(mc, session, metrics);
        if (mode.requested == ModeController.Mode.A) return;
        session.checkLevel(session.remote(mc) ? mc.level : null);
        session.advance();
    }

    private void begin(RenderFrameEvent.Pre event) {
        frame = phase = ended = sawLiving = false;
        block = null;
        if (!mode.hud && mode.requested == ModeController.Mode.A) return;
        Minecraft mc = Minecraft.getInstance();
        if (!session.remote(mc)) { block = "remote"; return; }
        metrics.begin(mode.hud);
        if (mode.requested == ModeController.Mode.A) { block = "bypass"; return; }
        session.checkLevel(mc.level);
        if (mc.screen != null || mc.getOverlay() != null || mc.player.isScoping()
                || mc.getCameraEntity() != mc.player) { block = "view"; return; }
        frame = true;
        block = policy.shaderBlock(metrics);
        if (mode.requested == ModeController.Mode.C && block == null && !verified) block = "view";
        if (mode.requested == ModeController.Mode.C && block == null) {
            names = boxes.namesAvailable(metrics);
            if (!mode.players && !mode.animals) block = "disabled";
            else if ((!mode.players || failedPlayers || !names) && (!mode.animals || failedAnimals)) {
                block = mode.players && !names ? "names" : "error";
            }
        }
    }

    private void stage(RenderLevelStageEvent event) {
        if (!frame || ended) return;
        var stage = event.getStage();
        if (stage == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            ended = phase;
            phase = false;
        } else if (stage == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS && !phase) {
            Minecraft mc = Minecraft.getInstance();
            phase = event.getCamera() == mc.gameRenderer.getMainCamera() && event.getLevelRenderer() == mc.levelRenderer
                    && event.getCamera().getEntity() == mc.player;
            if (phase) {
                var look = event.getCamera().getLookVector();
                rayStart = event.getCamera().getPosition();
                rayEnd = rayStart.add(look.x * 512.0, look.y * 512.0, look.z * 512.0);
            }
        } else if (phase || stage == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || stage == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            phase = false;
            frame = false;
        }
    }

    private void living(RenderLivingEvent.Pre<?, ?> event) {
        if (!phase || event.isCanceled()) return;
        Minecraft mc = Minecraft.getInstance();
        LivingEntity e = event.getEntity();
        if (e.level() != mc.level || e == mc.player || mc.screen != null || mc.getOverlay() != null) return;
        sawLiving = true;
        Class<?> expected = RenderPolicy.renderer(e);
        if (expected == null) return;
        if (mc.getEntityRenderDispatcher().camera != mc.gameRenderer.getMainCamera()
                || event.getMultiBufferSource() != mc.renderBuffers().bufferSource()) {
            metrics.skip("buffer");
            return;
        }
        if (!metrics.first(e.getId())) return;
        boolean player = e instanceof RemotePlayer;
        if (player ? !mode.players : !mode.animals) { metrics.skip("disabled"); return; }
        if (player ? failedPlayers : failedAnimals) { metrics.skip("error"); return; }
        try {
            IdleTracker tracker = session.get(e);
            if (tracker == null) { metrics.skip("full"); return; }
            String protection = event.getRenderer().getClass() != expected ? "renderer" : RenderPolicy.protection(mc, e);
            double distance = mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(e.position());
            String reason = tracker.sample(e, session.tick, player, distance, protection);
            if (reason != null) { metrics.skip(reason); return; }
            // Visual protection only: never modify the game's picking ray or interaction reach.
            if (e.getBoundingBox().clip(rayStart, rayEnd).isPresent()) { metrics.skip("aim"); return; }
            metrics.eligible();
            if (mode.requested != ModeController.Mode.C || block != null) return;
            if (player && !names) { metrics.skip("names"); return; }
            boxes.draw(event, e, player, metrics);
        } catch (Throwable failure) {
            if (failure instanceof VirtualMachineError fatal) throw fatal;
            if (failure instanceof ThreadDeath death) throw death;
            if (player) failedPlayers = true;
            else failedAnimals = true;
            metrics.warn(player ? "players" : "animals", failure);
            metrics.skip("error");
        }
    }

    private void gui(RenderGuiEvent.Post event) {
        if (!mode.hud || Minecraft.getInstance().options.hideGui || !session.remote(Minecraft.getInstance())) return;
        String reason = block;
        String actual = "A";
        if (frame) {
            if (!ended) reason = "view";
            else if (!sawLiving && reason == null) reason = "empty";
            else if (mode.requested == ModeController.Mode.C && reason == null) {
                actual = metrics.anyReplacement() ? "C" : "B";
                if (mode.players && !names) reason = "names";
                if (mode.players && failedPlayers || mode.animals && failedAnimals) reason = "error";
            } else actual = "B";
        }
        metrics.draw(event.getGuiGraphics(), mode, actual, session.size(), reason);
    }

    private void end(RenderFrameEvent.Post event) {
        verified = frame && ended;
        frame = phase = false;
    }
}
