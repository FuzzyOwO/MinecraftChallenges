package gg.itzkatze.katze.luckyjump.loot.legacy;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LegacyEntityActionsTest {

    @Test
    void foundByLoreKeepsFormattingAndUsesTheOpeningPlayer() {
        var lore = LegacyText.component("$aFound by #pName", new Random(5));
        var rendered = LegacyText.playerText(lore, "Clemens");
        assertEquals("Found by Clemens", net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(rendered));
        assertEquals(lore.color(), rendered.color());
    }

    @Test
    void rollsRandomNameFragmentsAndKeepsTheRestOfTheName() {
        var random = new Random(4);
        var names = new java.util.HashSet<String>();
        for (int i = 0; i < 32; i++) {
            names.add(LegacyText.resolve("#randList(Ichibo,Ubuntu) The Astral Flame Snowmage", random));
        }
        assertEquals(java.util.Set.of("Ichibo The Astral Flame Snowmage", "Ubuntu The Astral Flame Snowmage"), names);
        assertEquals("$aCoins, gems!", LegacyText.resolve("$a#randList(\"Coins, gems!\")", random));
    }

    @Test
    void compilesShadeProjectilesAndEntityPayloads() {
        assertCompiles("FireworksRocketEntity", "(LifeTime=20,FireworksItem=(id=fireworks,tag=#randFireworksRocket))", "20", "#circleOffset(0,2)");
        assertCompiles("Sheep", "(CustomName=\"Rainbow Sheep\",CustomNameVisible=true,Color=#rand(0,15))", "16", "#circleOffset(4)");
        assertCompiles("ThrownEgg", "(Motion=#randLaunchMotion(0.6,15))", "40", "");
        assertCompiles("Item", "(Item=(id=diamond,Count=1),Motion=#randLaunchMotion(0.7,18))", "20", "");
        assertCompiles("ThrownExpBottle", "(Motion=#randLaunchMotion)", "#rand(16,32)", "");
        assertCompiles("PrimedTnt", "(Fuse=50b,Motion=#randLaunchMotion)", "15", "");
    }

    @Test
    void compilesVanillaMobEquipmentEffectsAndFallingBlocks() {
        assertCompiles("Zombie", "(Silent=1,Equipment=[(id=iron_sword,tag=(ench=#luckySwordEnchantments)),(),(),(),(id=iron_helmet)],"
                + "ActiveEffects=[(Id=5b,Duration=60s,Amplifier=1b)],Attributes=[(Name=generic.maxHealth,Base=50f)])", "3", "(0,1,-2)");
        assertCompiles("FallingSand", "(Block=#randList(sand,gravel),HurtEntities=1)", "#rand(20,80)", "#circleOffset(2,20)");
        assertCompiles("XPOrb", "(Value=20s)", "1", "");
        assertCompiles("EnderCrystal", "(ShowBottom=0)", "1", "");
        assertCompiles("Fireball", "{Motion:[0.0,-7.0,0.0],direction:[0.0,-7.0,0.0],ExplosionPower:50}", "1", "(1,120,0)");
        assertCompiles("#randList(Zombie,Skeleton)", "()", "1", "");
    }

    @Test
    void boundsCountRadiusAndLaunchVelocity() {
        var random = new Random(5);
        var range = LegacyEntityActions.IntRange.parse("#rand(16,32)", 1, 64);
        var radius = LegacyEntityActions.Radius.parse("#circleOffset(4)");
        var motion = LegacyEntityActions.Motion.parse("#randLaunchMotion(0.6,15)");
        for (int i = 0; i < 128; i++) {
            int count = range.roll(random);
            assertTrue(count >= 16 && count <= 32);
            assertEquals(4, radius.offset(random).length(), 1e-9);
            assertEquals(0.6, motion.velocity(random).length(), 1e-9);
        }
        assertThrows(IllegalArgumentException.class, () -> LegacyEntityActions.IntRange.parse("#rand(20,17)", 1, 64));
        assertThrows(IllegalArgumentException.class, () -> LegacyEntityActions.Radius.parse("#circleOffset(500)"));
        assertThrows(IllegalArgumentException.class, () -> LegacyEntityActions.Motion.parse("#randLaunchMotion(800,0)"));
    }

    private static void assertCompiles(String id, String tags, String amount, String offset) {
        assertDoesNotThrow(() -> LegacyEventActions.compile("entity",
                Map.of("ID", id, "NBTTag", tags, "amount", amount, "posOffset", offset),
                material -> true, null, ignored -> {}));
    }
}
