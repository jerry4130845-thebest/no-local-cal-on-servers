package dev.nlcs.client;

import java.util.UUID;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.item.ItemStack;

/** A fixed anchor accumulates sub-threshold motion; samples do not retain stacks or models. */
final class IdleTracker {
    private static final EquipmentSlot[] SLOTS = EquipmentSlot.values();
    final UUID uuid;
    final long generation;
    long lastSeen = -2;
    private long since;
    private double x, y, z;
    private float head, body, yaw, pitch;
    private Pose pose;
    private int appearance;
    private boolean far, blocked;

    IdleTracker(long generation, UUID uuid) { this.generation = generation; this.uuid = uuid; }

    String sample(LivingEntity e, long now, boolean player, double distanceSq, String protection) {
        if (distanceSq > 256) far = true;
        if (distanceSq <= 144) far = false;
        if (now != lastSeen) {
            int fingerprint = appearance(e);
            // Below 20 FPS one render can span several ticks. A long gap is not evidence of idling.
            blocked = now - lastSeen > 5 || pose != e.getPose() || appearance != fingerprint
                    || e.distanceToSqr(x, y, z) > 0.0004 || rotated(head, e.yHeadRot)
                    || rotated(body, e.yBodyRot) || rotated(yaw, e.getYRot()) || rotated(pitch, e.getXRot());
            if (blocked || protection != null) {
                x = e.getX(); y = e.getY(); z = e.getZ();
                head = e.yHeadRot; body = e.yBodyRot; yaw = e.getYRot(); pitch = e.getXRot();
                pose = e.getPose(); appearance = fingerprint;
                since = now;
            }
            lastSeen = now;
        }
        if (protection != null) { since = now; blocked = true; return protection; }
        if (!far) return "near";
        if (blocked || now - since < (player ? 300 : 60)) return "active";
        return null;
    }

    private static boolean rotated(float a, float b) { return Math.abs(Mth.wrapDegrees(a - b)) > 2; }

    private static int appearance(LivingEntity e) {
        int hash = 1;
        if (e instanceof Sheep sheep) hash = 2 * sheep.getColor().getId() + (sheep.isSheared() ? 1 : 0);
        if (e instanceof Pig pig && pig.isSaddled()) hash = 2;
        for (EquipmentSlot slot : SLOTS) {
            ItemStack stack = e.getItemBySlot(slot);
            hash = 31 * hash + ItemStack.hashItemAndComponents(stack);
            hash = 31 * hash + stack.getCount();
        }
        return hash;
    }
}
