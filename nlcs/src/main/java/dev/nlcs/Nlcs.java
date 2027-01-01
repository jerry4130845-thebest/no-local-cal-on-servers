package dev.nlcs;

import dev.nlcs.client.ClientBootstrap;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

@Mod(value = Nlcs.MODID, dist = Dist.CLIENT)
public final class Nlcs {
    public static final String MODID = "nlcs";

    public Nlcs(IEventBus modEventBus) {
        ClientBootstrap.register(modEventBus);
    }
}
