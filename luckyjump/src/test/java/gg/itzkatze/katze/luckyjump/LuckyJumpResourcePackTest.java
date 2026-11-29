package gg.itzkatze.katze.luckyjump;

import gg.itzkatze.katze.luckyjump.loot.legacy.LegacyBlockResourcePacks;
import net.kyori.adventure.text.Component;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.nio.file.Files;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LuckyJumpResourcePackTest {

    @TempDir Path data;

    @Test
    void randomModeUsesTheSeparateUrlAndRejectsAnOutdatedHostedZip() throws Exception {
        String sha = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
        var generated = new LegacyBlockResourcePacks.Mixed(
                new LegacyBlockResourcePacks.Generated(Path.of("resource-pack.zip"), sha), java.util.Set.of("A.zip"));
        var config = data.resolve("config.yml");
        String url = "https://download.mc-packs.net/pack/" + sha + ".zip";
        Files.writeString(config, """
                luckyjump:
                  resource-pack:
                    url: 'https://example.com/normal.zip'
                    random-url: '%s'
                """.formatted(url));
        var settings = LuckyJumpResourcePack.readSettings(config);
        assertEquals(new LuckyJumpResourcePack.Request(url, sha), LuckyJumpResourcePack.randomRequest(settings.randomUrl(), generated));
        assertNull(LuckyJumpResourcePack.randomRequest(url.replace(sha, "b".repeat(40)), generated));
        assertNull(LuckyJumpResourcePack.randomRequest("", generated));
    }

    @Test
    void readsTheCorrectedUrlFromDiskAndReportsTheConfiguredHashBeforeThatEdit() throws Exception {
        String filename = "LuckyBlockShade.zip";
        String previous = "38894b023b09d96c1b47f36c256c9a6e6e70e1cc";
        String expected = "d3af8090516e208330380b32d38e1fcb354145de";
        var generated = Map.of(filename, new LegacyBlockResourcePacks.Generated(Path.of("resource-pack.zip"), expected));
        var settingsFile = data.resolve("config.yml");
        String config = """
                luckyjump:
                  resource-pack:
                    overpowered:
                      - file: 'LuckyBlockShade.zip'
                        url: 'https://download.mc-packs.net/pack/%s.zip'
                """;
        Files.writeString(settingsFile, config.formatted(previous));
        var stale = LuckyJumpResourcePack.readSettings(settingsFile);
        assertNull(LuckyJumpResourcePack.overpoweredRequest(stale.normalUrl(), stale.overpowered(), generated, filename));
        assertTrue(LuckyJumpResourcePack.selectionProblem(stale.overpowered(), filename, expected).contains(previous));
        Files.writeString(settingsFile, config.formatted(expected));
        var fresh = LuckyJumpResourcePack.readSettings(settingsFile);
        assertEquals(expected, LuckyJumpResourcePack.overpoweredRequest(fresh.normalUrl(), fresh.overpowered(), generated, filename).sha1());
    }

    @Test
    void recognizesMcPacksDownloadHashAndValidUrls() {
        String hash = "de89e57a12645d83d45a4dc24e5e170529f04993";
        String url = "https://download.mc-packs.net/pack/" + hash + ".zip";
        assertTrue(LuckyJumpResourcePack.validUrl(url));
        assertEquals(hash, HexFormat.of().formatHex(LuckyJumpResourcePack.hashFromUrl(url)));
        assertNull(LuckyJumpResourcePack.hashFromUrl("https://example.com/pack.zip"));
        assertFalse(LuckyJumpResourcePack.validUrl("file:///pack.zip"));
    }

    @Test
    void acceptsTheNormalUrlForASingleArchiveOnlyWhenItsHostedHashMatches() {
        String archive = "LuckyBlockShade.zip";
        String hash = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
        String url = "https://download.mc-packs.net/pack/" + hash + ".zip";
        String older = "https://download.mc-packs.net/pack/bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb.zip";
        var generated = Map.of(archive, new LegacyBlockResourcePacks.Generated(Path.of("pack.zip"), hash, java.util.Set.of("shade_sword")));
        assertEquals(new LuckyJumpResourcePack.Request(url, hash), LuckyJumpResourcePack.overpoweredRequest(url, List.of(), generated, archive));
        assertNull(LuckyJumpResourcePack.overpoweredRequest(older, List.of(), generated, archive));
        assertNull(LuckyJumpResourcePack.overpoweredRequest("", List.of(Map.of("file", archive, "url", older)), generated, archive));
    }

    @Test
    void usesTheMatchingArchiveUrlAndGeneratedHashAndFallsBackToNormal() {
        String file = "Shade 1.8.zip";
        String hash = "0000000000000000000000000000000000000001";
        String base = "https://example.com/normal.zip";
        String hosted = "https://example.com/shade.zip";
        Map<String, LegacyBlockResourcePacks.Generated> generated = Map.of(file, new LegacyBlockResourcePacks.Generated(Path.of("pack.zip"), hash));
        List<Map<?, ?>> settings = List.of(Map.of("file", "Other.zip", "url", "https://example.com/other.zip"), Map.of("file", file, "url", hosted));
        assertEquals(new LuckyJumpResourcePack.Request(hosted, hash), LuckyJumpResourcePack.request(base, settings, generated, file));
        var request = LuckyJumpResourcePack.request(base, settings, generated, file).adventure(UUID.randomUUID(), Component.empty());
        assertFalse(request.replace());
        assertEquals(hash, request.packs().iterator().next().hash());
        assertEquals(new LuckyJumpResourcePack.Request(base, null), LuckyJumpResourcePack.request(base, settings, generated, null));
        assertEquals(new LuckyJumpResourcePack.Request(base, null), LuckyJumpResourcePack.request(base, settings, Map.of(), file));
        assertNull(LuckyJumpResourcePack.request("", settings, generated, "Other.zip"));
    }

}
