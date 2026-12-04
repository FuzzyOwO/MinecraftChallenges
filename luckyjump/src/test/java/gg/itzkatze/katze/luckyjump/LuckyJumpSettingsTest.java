package gg.itzkatze.katze.luckyjump;

import gg.itzkatze.katze.configuration.ChallengeSettingsManager;
import gg.itzkatze.katze.luckyjump.loot.LuckyJumpLoot;
import gg.itzkatze.katze.luckyjump.loot.RandomLuckyBlocks;
import gg.itzkatze.katze.luckyjump.world.BlockMutationTracker.Position;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class LuckyJumpSettingsTest {
    @Test
    void randomLegacyPackIsAnExplicitPersistedChoice() {
        var automatic = new LuckyJumpSettings.PackChoice("");
        var random = automatic.next(List.of("A.zip", "B.zip"));
        assertEquals(LuckyJumpSettings.PackChoice.RANDOM, random.archive());
        assertEquals(random, automatic.parse(random.serialize()));
        assertEquals("A.zip", random.next(List.of("A.zip", "B.zip")).archive());
        assertEquals(automatic, automatic.next(List.of()));
    }

    @Test
    void randomBlocksKeepTheirArchiveAfterAReorderedRecovery() {
        var drops = LuckyJumpLoot.create(new LuckyJump().game.mobs);
        var mixed = new RandomLuckyBlocks(List.of(new RandomLuckyBlocks.Variant("A.zip", drops, null),
                new RandomLuckyBlocks.Variant("B.zip", drops, null)));
        var round = UUID.fromString("405e0917-f703-4cd6-9cc4-bd37b03384c8");
        var world = UUID.fromString("3f802866-013d-454b-8ea4-ad75bbe7ec62");
        var restored = new RandomLuckyBlocks(mixed.variants());
        var expected = new RandomLuckyBlocks.Variant[24];
        var found = new HashSet<String>();
        for (int x = 0; x < expected.length; x++) {
            expected[x] = mixed.at(round, new Position(world, x, 80, -2));
            found.add(expected[x].archive());
        }
        for (int x = expected.length - 1; x >= 0; x--) assertEquals(expected[x], restored.at(round, new Position(world, x, 80, -2)));
        assertEquals(Set.of("A.zip", "B.zip"), found);
    }

    @Test
    void lootModeDefaultsToNormalAndRoundTripsIndependentlyOfCourseCounts() {
        var settings = new LuckyJump().getSettingsManager();
        settings.importStates(java.util.Map.of("EASY", "2"));
        assertEquals(LuckyJumpSettings.LootMode.NORMAL, LuckyJumpSettings.lootMode(settings));
        settings.setState(LuckyJumpSettings.LOOT_MODE, LuckyJumpSettings.lootMode(settings).next());
        var restored = new LuckyJump().getSettingsManager();
        restored.importStates(settings.exportStates());
        assertEquals(LuckyJumpSettings.LootMode.OVERPOWERED, LuckyJumpSettings.lootMode(restored));
        assertEquals(6, LuckyJumpSettings.courseDefinition(restored).totalModules());
    }

    @Test
    void countsRoundTrip() {
        LuckyJump challenge = new LuckyJump();
        ChallengeSettingsManager settings = challenge.getSettingsManager();
        settings.setState(LuckyJumpSettings.EASY, new LuckyJumpSettings.Count(3));
        settings.setState(LuckyJumpSettings.MEDIUM, new LuckyJumpSettings.Count(2));
        LuckyJump other = new LuckyJump();
        other.getSettingsManager().importStates(settings.exportStates());
        assertEquals(8, LuckyJumpSettings.courseDefinition(other.getSettingsManager()).totalModules());
        assertFalse(challenge.allowsCombination(gg.itzkatze.katze.challenges.ChallengeType.BINGO));
    }

}
