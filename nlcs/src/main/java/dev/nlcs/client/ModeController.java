package dev.nlcs.client;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.lwjgl.glfw.GLFW;

final class ModeController {
    enum Mode { A, B, C }
    Mode requested = Mode.A;
    boolean players = true, animals = true, hud;

    private KeyMapping cycle, bypass, playerKey, animalKey, hudKey;

    private static KeyMapping key(String id, int code) {
        return new KeyMapping("key.nlcs." + id, code, "key.categories.nlcs");
    }

    void register(RegisterKeyMappingsEvent event) {
        cycle = key("cycle", GLFW.GLFW_KEY_F6);
        bypass = key("bypass", GLFW.GLFW_KEY_F7);
        playerKey = key("players", GLFW.GLFW_KEY_F8);
        animalKey = key("animals", GLFW.GLFW_KEY_F9);
        hudKey = key("hud", GLFW.GLFW_KEY_F10);
        for (var key : new KeyMapping[]{cycle, bypass, playerKey, animalKey, hudKey}) event.register(key);
    }

    void poll(Minecraft mc, SessionState session, Metrics metrics) {
        if (hudKey == null) return;
        if (!session.remote(mc)) {
            while (cycle.consumeClick() || bypass.consumeClick() || playerKey.consumeClick()
                    || animalKey.consumeClick() || hudKey.consumeClick()) { /* discard offline input */ }
            return;
        }
        boolean changed = false;
        while (cycle.consumeClick()) {
            requested = switch (requested) { case A -> Mode.B; case B -> Mode.C; case C -> Mode.A; };
            if (requested == Mode.A) session.clear();
            else hud = true;
            changed = true;
        }
        while (playerKey.consumeClick()) { players = !players; changed = true; }
        while (animalKey.consumeClick()) { animals = !animals; changed = true; }
        while (hudKey.consumeClick()) { hud = !hud; changed = true; }
        while (bypass.consumeClick()) {
            requested = Mode.A;
            session.clear();
            changed = true;
        }
        if (changed) {
            metrics.reset();
            if (mc.player != null) mc.player.displayClientMessage(Component.translatable("nlcs.change",
                    requested.name(), flag(players), flag(animals), flag(hud)), true);
        }
    }

    static Component flag(boolean enabled) { return Component.translatable(enabled ? "options.on" : "options.off"); }
}
