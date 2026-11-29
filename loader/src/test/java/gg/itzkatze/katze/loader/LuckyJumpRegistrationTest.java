package gg.itzkatze.katze.loader;

import gg.itzkatze.katze.challenges.Challenge;
import gg.itzkatze.katze.challenges.ChallengeRegistry;
import gg.itzkatze.katze.challenges.ChallengeType;
import gg.itzkatze.katze.luckyjump.LuckyJump;
import org.bukkit.plugin.PluginDescriptionFile;
import org.junit.jupiter.api.Test;
import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import static org.junit.jupiter.api.Assertions.*;

class LuckyJumpRegistrationTest {
    private static JarFile plugin() throws Exception {
        return new JarFile(Path.of(System.getProperty("katzegames.test.pluginJar")).toFile());
    }
    @Test void registryFindsDedicatedModeAndRejectsCombinations() {
        Challenge challenge = ChallengeRegistry.getChallenge(ChallengeType.LUCKY_JUMP);
        assertInstanceOf(LuckyJump.class, challenge);
        assertTrue(challenge.locksChallengeSelection());
        for (ChallengeType type : ChallengeType.values()) assertEquals(type == ChallengeType.LUCKY_JUMP, challenge.allowsCombination(type));
    }
    @Test void packagedJarContainsProviderExamplesAndLocalizedResources() throws Exception {
        try (JarFile jar = plugin()) {
            assertNotNull(jar.getJarEntry("gg/itzkatze/katze/luckyjump/LuckyJump.class"));
            JarEntry provider = jar.getJarEntry("META-INF/services/gg.itzkatze.katze.challenges.Challenge");
            assertNotNull(provider);
            try (InputStream input = jar.getInputStream(provider)) {
                Set<String> providers = new String(input.readAllBytes(), StandardCharsets.UTF_8).lines().collect(java.util.stream.Collectors.toSet());
                assertTrue(providers.containsAll(Set.of("gg.itzkatze.katze.luckyjump.LuckyJump", "gg.itzkatze.katze.forcebattle.ForceBattle",
                        "gg.itzkatze.katze.allitems.AllItems", "gg.itzkatze.katze.bingo.Bingo", "gg.itzkatze.katze.mobarmy.MobArmy")));
            }
            for (String category : Set.of("start", "easy", "medium", "hard", "end")) {
                for (String extension : Set.of("json", "schem"))
                    assertNotNull(jar.getJarEntry("luckyjump/examples/modules/" + category + "/example." + extension), category + "." + extension);
            }
            assertNotNull(jar.getJarEntry("luckyjump/examples/arenas/development.schem"));
            assertNotNull(jar.getJarEntry("lang/luckyjump/en.properties"));
            assertNotNull(jar.getJarEntry("lang/luckyjump/de.properties"));
            assertNotNull(jar.getJarEntry("luckyjump/KatzeGames-LuckyJump.zip"));
            assertFalse(jar.stream().map(JarEntry::getName).anyMatch(name -> name.contains("LuckyBlockShade/")
                    || name.contains("assets/lootplusplus/") || name.endsWith("/drops.txt") || name.equals("drops.txt")
                    || name.endsWith("legacy-lucky-blocks.json")));
        }
    }

    @Test void packagedPluginDeclaresLootCommand() throws Exception {
        try (JarFile jar = plugin(); InputStream input = jar.getInputStream(jar.getJarEntry("plugin.yml"))) {
            assertTrue(new PluginDescriptionFile(input).getCommands().containsKey("luckyjumploot"));
        }
    }
    @Test void packagedTranslationsHaveMatchingKeysAndPlaceholders() throws Exception {
        try (JarFile jar = plugin()) {
            java.util.Properties english = new java.util.Properties();
            java.util.Properties german = new java.util.Properties();
            try (java.io.Reader en = new java.io.InputStreamReader(jar.getInputStream(jar.getJarEntry("lang/luckyjump/en.properties")), StandardCharsets.UTF_8);
                 java.io.Reader de = new java.io.InputStreamReader(jar.getInputStream(jar.getJarEntry("lang/luckyjump/de.properties")), StandardCharsets.UTF_8)) {
                english.load(en); german.load(de);
            }
            assertFalse(english.isEmpty());
            assertEquals(english.stringPropertyNames(), german.stringPropertyNames());
            for (String key : english.stringPropertyNames()) assertEquals(placeholders(english.getProperty(key)), placeholders(german.getProperty(key)), key);
        }
    }
    private static Set<String> placeholders(String value) {
        return java.util.regex.Pattern.compile("<[a-zA-Z_][a-zA-Z_0-9]*>").matcher(value).results()
                .map(java.util.regex.MatchResult::group).collect(java.util.stream.Collectors.toSet());
    }    @Test void packagedPackContainsOnlySpongeTextureAndMetadata() throws Exception {
        try (JarFile jar = plugin(); InputStream input = jar.getInputStream(jar.getJarEntry("luckyjump/KatzeGames-LuckyJump.zip"));
             ZipInputStream zip = new ZipInputStream(input)) {
            Map<String, byte[]> files = new HashMap<>();
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) if (!entry.isDirectory()) files.put(entry.getName(), zip.readAllBytes());
            assertEquals(Set.of("pack.mcmeta", "assets/minecraft/textures/block/sponge.png"), files.keySet());
            assertNotNull(ImageIO.read(new ByteArrayInputStream(files.get("assets/minecraft/textures/block/sponge.png"))));
            assertTrue(new String(files.get("pack.mcmeta"), StandardCharsets.UTF_8).contains("\"pack\""));
        }
    }
}
