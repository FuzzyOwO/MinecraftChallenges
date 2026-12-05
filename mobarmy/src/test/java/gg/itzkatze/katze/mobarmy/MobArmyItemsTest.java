package gg.itzkatze.katze.mobarmy;

import gg.itzkatze.katze.util.KatzeColor;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MobArmyItemsTest {
    @Test void waveLoreTotalsDifferentVariantsOfTheSameType() {
        var side = new MobArmyMatch.Side();
        side.mobs.addAll(List.of(mob("DROWNED", "trident", 0), mob("DROWNED", "unarmed", 0),
                mob("DROWNED", "baby", 1), mob("ZOMBIE", "adult", 0)));

        var lore = MobArmyItems.waveLore(side, 0);

        assertEquals(2, lore.size());
        assertEquals("2x ", ((TextComponent) lore.getFirst()).content());
        assertEquals("1x ", ((TextComponent) lore.get(1)).content());
        lore.forEach(line -> {
            assertEquals(KatzeColor.WHITE, line.color());
            assertEquals(TextDecoration.State.FALSE, line.decoration(TextDecoration.ITALIC));
        });
    }

    @Test void configuratorLoreHasWhiteCountsAndGrayHintsWithoutRawMobData() {
        var lore = MobArmyItems.mobLore(List.of(mob("DROWNED", "trident", 0), mob("DROWNED", "unarmed", -1)), 0, false);

        assertEquals(5, lore.size());
        assertEquals(KatzeColor.WHITE, lore.getFirst().color());
        assertEquals(KatzeColor.WHITE, lore.get(1).color());
        assertEquals(Component.empty().color(KatzeColor.WHITE).decoration(TextDecoration.ITALIC, false), lore.get(2));
        assertEquals(KatzeColor.LIGHT_GRAY, lore.get(3).color());
        assertEquals(KatzeColor.LIGHT_GRAY, lore.get(4).color());
        lore.forEach(line -> assertEquals(TextDecoration.State.FALSE, line.decoration(TextDecoration.ITALIC)));
    }

    @Test void detailsLoreShowsOnlyTheCombinedCollectedCount() {
        var lore = MobArmyItems.mobLore(List.of(mob("DROWNED", "trident", 0), mob("DROWNED", "unarmed", -1)), -1, true);
        assertEquals(1, lore.size());
        assertEquals(KatzeColor.WHITE, lore.getFirst().color());
    }

    @Test void capLoreShowsCollectedAgainstCapWithContext() {
        var lore = MobArmyItems.limitLore(200, 124);
        assertEquals(1, lore.size());
        assertEquals("katze.mobarmy.gui.cap", ((TranslatableComponent) lore.getFirst()).key());
    }

    @Test void capLoreOmitsTheCountWithoutSideContext() {
        assertEquals("katze.mobarmy.gui.cap_total",
                ((TranslatableComponent) MobArmyItems.limitLore(200, -1).getFirst()).key());
    }

    @Test void capLoreMarksUncappedAndDisabled() {
        assertEquals("katze.mobarmy.gui.uncapped",
                ((TranslatableComponent) MobArmyItems.limitLore(MobLimitTable.UNLIMITED, 40).getFirst()).key());
        assertEquals("katze.mobarmy.gui.disabled",
                ((TranslatableComponent) MobArmyItems.limitLore(0, 0).getFirst()).key());
    }

    @Test void limitIconUsesTheSpawnEggAndAlwaysResolves() {
        assertEquals(Material.ZOMBIE_SPAWN_EGG, MobArmyItems.limitIcon(EntityType.ZOMBIE));
        assertNotEquals(Material.AIR, MobArmyItems.limitIcon(EntityType.WITHER));
    }

    private static MobArmyMatch.CapturedMob mob(String type, String variant, int wave) {
        var mob = new MobArmyMatch.CapturedMob();
        mob.type = type;
        mob.variant = variant;
        mob.wave = wave;
        return mob;
    }
}
