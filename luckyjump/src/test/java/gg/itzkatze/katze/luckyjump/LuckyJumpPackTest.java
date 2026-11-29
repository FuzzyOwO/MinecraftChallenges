package gg.itzkatze.katze.luckyjump;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LuckyJumpPackTest {

    @Test
    void bundledPackContainsOnlySpongeOverride() throws Exception {
        InputStream stream = getClass().getResourceAsStream("/luckyjump/KatzeGames-LuckyJump.zip");
        assertNotNull(stream);
        Set<String> entries = new HashSet<>();
        try (ZipInputStream zip = new ZipInputStream(stream)) {
            for (java.util.zip.ZipEntry entry; (entry = zip.getNextEntry()) != null; ) {
                entries.add(entry.getName());
                if (entry.getName().endsWith("sponge.png")) assertNotNull(ImageIO.read(zip));
            }
        }
        assertTrue(entries.contains("pack.mcmeta"));
        assertTrue(entries.contains("assets/minecraft/textures/block/sponge.png"));
        assertFalse(entries.contains("assets/minecraft/textures/block/wet_sponge.png"));
    }

}
