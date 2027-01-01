package dev.nlcs.client;

import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

final class Metrics {
    private final IntOpenHashSet seen = new IntOpenHashSet();
    private final HashMap<String, Integer> skips = new HashMap<>();
    private final HashSet<String> logged = new HashSet<>();
    private final long[] times = new long[2048];
    private int count, cursor, eligible, players, animals;
    private long previous, refresh;
    private Component[] lines = {};

    void reset() {
        count = cursor = 0;
        previous = refresh = 0;
        clearFrame();
    }

    private void clearFrame() {
        seen.clear(); skips.clear();
        eligible = players = animals = 0;
    }

    void begin(boolean hud) {
        clearFrame();
        if (!hud) { previous = 0; return; }
        long now = System.nanoTime();
        if (previous != 0) {
            times[cursor] = now - previous;
            cursor = (cursor + 1) % times.length;
            count = Math.min(count + 1, times.length);
        }
        previous = now;
    }

    boolean first(int id) {
        if (seen.size() >= SessionState.LIMIT) { skip("full"); return false; }
        return seen.add(id);
    }
    void eligible() { eligible++; }
    boolean anyReplacement() { return players + animals != 0; }
    void replaced(boolean player) { if (player) players++; else animals++; }
    void skip(String reason) { skips.merge(reason, 1, Integer::sum); }

    void warn(String key, Throwable error) {
        if (logged.add(key)) LogUtils.getLogger().warn("NLCS: {}", key, error);
    }

    void draw(GuiGraphics gui, ModeController mode, String actual, int size, String global) {
        long now = System.nanoTime();
        if (refresh == 0 || now - refresh >= 500_000_000L) {
            refresh = now;
            String reason = global;
            if (reason == null) {
                int max = 0;
                for (var entry : skips.entrySet()) {
                    if (entry.getValue() > max) { reason = entry.getKey(); max = entry.getValue(); }
                }
            }
            long[] sorted = Arrays.copyOf(times, count);
            Arrays.sort(sorted);
            lines = new Component[]{
                Component.translatable("nlcs.mode", mode.requested.name(), actual, ModeController.flag(mode.players), ModeController.flag(mode.animals)),
                Component.translatable("nlcs.frame", seen.size(), eligible, players, animals),
                Component.translatable("nlcs.cache", size, SessionState.LIMIT, Component.translatable("nlcs.reason." + (reason == null ? "none" : reason))),
                Component.translatable("nlcs.time", percentile(sorted, 50), percentile(sorted, 95), count)
            };
        }
        for (int i = 0; i < lines.length; i++) gui.drawString(Minecraft.getInstance().font, lines[i], 5, 5 + 10 * i, 0xFFFFFFFF);
    }

    private static String percentile(long[] values, int p) {
        if (values.length == 0) return "-";
        return String.format(Locale.ROOT, "%.2f", values[(values.length * p - 1) / 100] / 1_000_000.0);
    }
}
