package dev.nlcs;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Packaging smoke stub only; runs under check without a game or test framework. */
public final class MetadataSmoke {
    public static void main(String[] args) throws IOException {
        try (var stream = MetadataSmoke.class.getResourceAsStream("/META-INF/neoforge.mods.toml")) {
            if (stream == null) throw new AssertionError("Missing mod metadata");
            var text = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            if (text.contains("${") || !text.contains("modId=\"nlcs\"")) {
                throw new AssertionError("Invalid NLCS metadata expansion");
            }
        }
    }
}
