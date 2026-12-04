package gg.itzkatze.katze.luckyjump.loot.impl;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlessedPotionTest {
    @Test
    void rollsThreeDistinctEffectsFromThePool() {
        Random random = new Random(7);
        HashSet<BlessedPotion.Blessing> effectsSeen = new HashSet<>();
        for (int i = 0; i < 50; i++) {
            List<BlessedPotion.Blessing> roll = BlessedPotion.roll(random);
            assertEquals(3, roll.size());
            assertEquals(3, new HashSet<>(roll).size());
            effectsSeen.addAll(roll);
        }
        assertTrue(effectsSeen.size() > 3);
    }
}
