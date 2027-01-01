package dev.nlcs.client;

import java.lang.ref.WeakReference;
import java.util.LinkedHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.LivingEntity;

final class SessionState {
    static final int LIMIT = 4096;
    private final LinkedHashMap<Integer, IdleTracker> entries = new LinkedHashMap<>(128, 0.75f, true);
    private WeakReference<ClientLevel> level = new WeakReference<>(null);
    long generation, tick;

    boolean remote(Minecraft mc) {
        return mc.level != null && mc.player != null && !mc.hasSingleplayerServer()
                && mc.getConnection() != null && !mc.getConnection().getConnection().isMemoryConnection();
    }

    void checkLevel(ClientLevel current) {
        if (level.get() != current || (current == null && !entries.isEmpty())) {
            clear();
            level = new WeakReference<>(current);
        }
    }

    void clear() {
        entries.clear();
        level.clear();
        generation++;
        tick = 0;
    }

    void advance() {
        tick++;
        var iterator = entries.values().iterator();
        for (int i = 0; i < 64 && iterator.hasNext(); i++) {
            if (tick - iterator.next().lastSeen <= 100) break;
            iterator.remove();
        }
    }

    IdleTracker get(LivingEntity entity) {
        int id = entity.getId();
        IdleTracker entry = entries.get(id);
        if (entry == null && entries.size() >= LIMIT) return null;
        if (entry == null || generation != entry.generation || !entity.getUUID().equals(entry.uuid)) {
            entry = new IdleTracker(generation, entity.getUUID());
            entries.put(id, entry);
        }
        return entry;
    }

    int size() { return entries.size(); }

    void remove(LivingEntity entity) {
        if (entity.level() == level.get()) entries.remove(entity.getId());
    }
}
