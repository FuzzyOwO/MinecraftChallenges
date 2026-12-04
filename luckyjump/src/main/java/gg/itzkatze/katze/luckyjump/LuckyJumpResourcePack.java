package gg.itzkatze.katze.luckyjump;

import gg.itzkatze.katze.KatzeGames;
import gg.itzkatze.katze.luckyjump.loot.legacy.LegacyBlockResourcePacks;
import gg.itzkatze.katze.text.Texts;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;

import java.net.URI;
import java.io.IOException;
import java.nio.file.Path;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.BiConsumer;

final class LuckyJumpResourcePack implements Listener {

    private Map<String, LegacyBlockResourcePacks.Generated> generated = Map.of();
    private LegacyBlockResourcePacks.Mixed mixed;
    private Request active;
    private final BiConsumer<Player, Boolean> mixedVisibility;
    private boolean activeMixed;
    private String activeLabel = "normal";
    private String selectionWarning;
    private boolean enabled;

    LuckyJumpResourcePack(BiConsumer<Player, Boolean> mixedVisibility) {this.mixedVisibility = mixedVisibility;}

    static boolean validUrl(String value) {
        try {
            URI uri = URI.create(value);
            return ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme())) && uri.getHost() != null && uri.getUserInfo() == null;
        } catch (RuntimeException exception) {return false;}
    }

    static byte[] hashFromUrl(String value) {
        URI uri = URI.create(value);
        if (!"download.mc-packs.net".equalsIgnoreCase(uri.getHost())) return null;
        String path = uri.getPath();
        if (path == null || !path.matches("/pack/[0-9a-fA-F]{40}\\.zip")) return null;
        return HexFormat.of().parseHex(path.substring(6, 46));
    }

    void prepareAssets() {
        var plugin = KatzeGames.get();
        try {
            generated = LegacyBlockResourcePacks.generateAll(plugin.getDataDirectory().toPath(), plugin.getLogger()::warning);
            generated.values().forEach(pack -> plugin.getLogger().info("LuckyJump resource pack ready to upload: " + pack.file() + " (SHA-1 " + pack.sha1() + ")"));
            mixed = LegacyBlockResourcePacks.generateMixed(plugin.getDataDirectory().toPath(), generated);
            if (mixed != null) plugin.getLogger().info("LuckyJump random resource pack ready to upload: "
                    + mixed.resource().file() + " (SHA-1 " + mixed.resource().sha1() + ")");
        } catch (IOException exception) {
            plugin.getLogger().warning("Could not scan LuckyJump resource packs: " + exception.getMessage());
        }
    }

    void enable(String archive) {
        enabled = true;
        select(archive);
    }

    void select(String archive) {
        if (!enabled) return;
        var plugin = KatzeGames.get();
        PackSettings config = currentSettings();
        String base = config.normalUrl();
        if (!base.isEmpty() && !validUrl(base)) plugin.getLogger().warning("Invalid luckyjump.resource-pack.url; expected an HTTP(S) URL");
        List<Map<?, ?>> settings = config.overpowered();
        boolean random = LuckyJumpSettings.PackChoice.RANDOM.equals(archive);
        Request selected = random ? randomRequest(config.randomUrl(), mixed) : overpoweredRequest(base, settings, generated, archive);
        var resource = random ? mixed == null ? null : mixed.resource() : archive == null ? null : generated.get(archive);
        String warning = resource == null || selected != null ? null
                : random ? "LuckyJump random block textures require luckyjump.resource-pack.random-url for the generated ZIP (SHA-1 " + resource.sha1() + ")"
                : "LuckyJump is falling back to the normal pack for " + archive + ". " + selectionProblem(settings, archive, resource.sha1());
        if (warning != null && !warning.equals(selectionWarning)) plugin.getLogger().warning(warning);
        selectionWarning = warning;
        Request next = selected == null ? request(base, List.of(), Map.of(), null) : selected;
        String label = selected == null ? "normal" : "Overpowered " + archive;
        activeLabel = label;
        boolean nextMixed = random && selected != null;
        if (Objects.equals(active, next) && activeMixed == nextMixed) return;
        removeActive();
        active = next;
        activeMixed = nextMixed;
        Bukkit.getOnlinePlayers().forEach(this::offer);
    }

    private static PackSettings currentSettings() {
        var plugin = KatzeGames.get();
        try {return readSettings(plugin.getDataDirectory().toPath().resolve("config.yml"));}
        catch (IOException | InvalidConfigurationException exception) {
            plugin.getLogger().warning("LuckyJump could not read config.yml: " + exception.getMessage());
            return settings(plugin.getConfig());
        }
    }

    static PackSettings readSettings(Path path) throws IOException, InvalidConfigurationException {
        var config = new YamlConfiguration();
        config.load(path.toFile());
        return settings(config);
    }

    private static PackSettings settings(org.bukkit.configuration.Configuration config) {
        return new PackSettings(normalizeUrl(config.getString("luckyjump.resource-pack.url", "")),
                config.getMapList("luckyjump.resource-pack.overpowered"), normalizeUrl(config.getString("luckyjump.resource-pack.random-url", "")));
    }

    private static String normalizeUrl(String value) {return value.strip().replace("\\:", ":");}

    private void removeActive() {
        if (active == null) return;
        UUID id = active.id();
        Bukkit.getOnlinePlayers().forEach(player -> {
            if (activeMixed) mixedVisibility.accept(player, false);
            player.removeResourcePack(id);
        });
    }

    void disable() {
        enabled = false;
        removeActive();
        active = null;
        activeMixed = false;
        selectionWarning = null;
    }

    LegacyBlockResourcePacks.Models configuredModels(String archive) {
        if (archive.isEmpty() || !generated.containsKey(archive)) return LegacyBlockResourcePacks.Models.EMPTY;
        PackSettings config = currentSettings();
        return overpoweredRequest(config.normalUrl(), config.overpowered(), generated, archive) == null
                ? LegacyBlockResourcePacks.Models.EMPTY : generated.get(archive).models();
    }

    record RandomArt(Map<String, LegacyBlockResourcePacks.Generated> generated, java.util.Set<String> blockModels) {
        LegacyBlockResourcePacks.Models models(String archive) {
            var pack = generated.get(archive);
            return (pack == null ? LegacyBlockResourcePacks.Models.EMPTY : pack.models())
                    .inNamespace(LegacyBlockResourcePacks.mixedNamespace(archive));
        }

        org.bukkit.NamespacedKey blockModel(String archive) {
            return blockModels.contains(archive) ? new org.bukkit.NamespacedKey(LegacyBlockResourcePacks.mixedNamespace(archive), "lucky_block") : null;
        }
    }

    RandomArt randomArt() {
        if (randomRequest(currentSettings().randomUrl(), mixed) == null) return new RandomArt(Map.of(), java.util.Set.of());
        return new RandomArt(generated, mixed.blockModels());
    }

    static Request randomRequest(String url, LegacyBlockResourcePacks.Mixed pack) {
        if (pack == null || !validUrl(url)) return null;
        byte[] hosted = hashFromUrl(url);
        return hosted == null || matches(pack.resource().sha1(), hosted) ? new Request(url, pack.resource().sha1()) : null;
    }

    void offer(Player player) {
        if (!enabled || active == null) return;
        player.sendResourcePacks(active.adventure(active.id(), Texts.render(Component.translatable("katze.luckyjump.pack.prompt"), player)));
    }

    @EventHandler
    public void join(PlayerJoinEvent event) {
        Bukkit.getScheduler().runTask(KatzeGames.get(), () -> {if (event.getPlayer().isOnline()) offer(event.getPlayer());});
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) {
        if (activeMixed) mixedVisibility.accept(event.getPlayer(), false);
    }

    @EventHandler
    public void status(PlayerResourcePackStatusEvent event) {
        if (!enabled || active == null || !active.id().equals(event.getID())) return;
        if (activeMixed) switch (event.getStatus()) {
            case SUCCESSFULLY_LOADED -> mixedVisibility.accept(event.getPlayer(), true);
            case DECLINED, FAILED_DOWNLOAD, INVALID_URL, FAILED_RELOAD, DISCARDED -> mixedVisibility.accept(event.getPlayer(), false);
            default -> {}
        }
        switch (event.getStatus()) {
            case SUCCESSFULLY_LOADED -> KatzeGames.get().getLogger().info("LuckyJump " + activeLabel + " resource pack loaded for "
                    + event.getPlayer().getName() + (active.sha1() == null ? "" : " (SHA-1 " + active.sha1() + ")"));
            case DECLINED, FAILED_DOWNLOAD, INVALID_URL, FAILED_RELOAD, DISCARDED -> KatzeGames.get().getLogger().warning(
                    "LuckyJump " + activeLabel + " resource pack for " + event.getPlayer().getName() + ": " + event.getStatus()
                            + (active.sha1() == null ? "" : " (expected SHA-1 " + active.sha1() + ")"));
            default -> {}
        }
    }

    static String selectionProblem(List<Map<?, ?>> settings, String archive, String expected) {
        for (var setting : settings) {
            if (!archive.equals(setting.get("file"))) continue;
            if (setting.get("url") instanceof String raw && validUrl(normalizeUrl(raw))) {
                byte[] actual = hashFromUrl(normalizeUrl(raw));
                if (actual != null) return "Configured SHA-1 " + HexFormat.of().formatHex(actual) + " does not match generated SHA-1 " + expected + ".";
            }
            return "The matching entry needs a valid HTTP(S) URL. Expected SHA-1 " + expected + ".";
        }
        return "No URL entry matches the archive filename under luckyjump.resource-pack.overpowered. Expected SHA-1 " + expected + ".";
    }

    static Request request(String base, List<Map<?, ?>> settings, Map<String, LegacyBlockResourcePacks.Generated> generated, String archive) {
        Request overpowered = overpoweredRequest(base, settings, generated, archive);
        if (overpowered != null) return overpowered;
        if (!validUrl(base)) return null;
        byte[] hash = hashFromUrl(base);
        return new Request(base, hash == null ? null : HexFormat.of().formatHex(hash));
    }

    static Request overpoweredRequest(String base, List<Map<?, ?>> settings, Map<String, LegacyBlockResourcePacks.Generated> generated, String archive) {
        var resource = archive == null ? null : generated.get(archive);
        if (resource == null) return null;
        for (var setting : settings) {
            if (!archive.equals(setting.get("file"))) continue;
            if (!(setting.get("url") instanceof String value)) return null;
            String url = normalizeUrl(value);
            if (!validUrl(url)) return null;
            byte[] hosted = hashFromUrl(url);
            return hosted == null || matches(resource.sha1(), hosted) ? new Request(url, resource.sha1()) : null;
        }
        if (generated.size() == 1 && validUrl(base) && matches(resource.sha1(), hashFromUrl(base))) return new Request(base, resource.sha1());
        return null;
    }

    private static boolean matches(String hash, byte[] hosted) {
        return hosted != null && hash.equalsIgnoreCase(HexFormat.of().formatHex(hosted));
    }

    record PackSettings(String normalUrl, List<Map<?, ?>> overpowered, String randomUrl) {}

    record Request(String url, String sha1) {
        UUID id() {
            return UUID.nameUUIDFromBytes(("katzegames:luckyjump:" + url + "|" + sha1).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }

        ResourcePackRequest adventure(UUID id, Component prompt) {
            return ResourcePackRequest.resourcePackRequest().replace(false)
                    .packs(ResourcePackInfo.resourcePackInfo(id, URI.create(url), Objects.requireNonNullElse(sha1, "")))
                    .prompt(prompt).required(false).build();
        }
    }

}

