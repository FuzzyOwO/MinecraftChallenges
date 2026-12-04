package gg.itzkatze.katze.gui.impl;

import gg.itzkatze.katze.challenges.Challenge;
import gg.itzkatze.katze.challenges.ChallengeType;
import org.junit.jupiter.api.Test;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.*;

class SettingsGameListTest {
    private static Challenge challenge(ChallengeType type) {
        return (Challenge) Proxy.newProxyInstance(Challenge.class.getClassLoader(), new Class<?>[]{Challenge.class},
                (proxy, method, args) -> method.getName().equals("getType") ? type : null);
    }
    private static final class Menu extends SettingsGUI {
        int slot(int index) { return contentSlot(index); }
    }
    @Test void everyRegisteredGameHasAUniqueUsableSelectorSlot() {
        List<Challenge> challenges = Arrays.stream(ChallengeType.values()).map(SettingsGameListTest::challenge).toList();
        List<Challenge> displayed = SettingsGUI.visibleChallenges(challenges);
        assertEquals(challenges.size(), displayed.size());
        assertEquals(Set.of(ChallengeType.values()), displayed.stream().map(Challenge::getType).collect(Collectors.toSet()));
        assertTrue(displayed.stream().anyMatch(c -> c.getType() == ChallengeType.LUCKY_JUMP));
        Menu menu = new Menu();
        Set<Integer> slots = java.util.stream.IntStream.range(0, displayed.size()).map(menu::slot).boxed().collect(Collectors.toSet());
        assertEquals(displayed.size(), slots.size());
        assertTrue(slots.stream().allMatch(slot -> slot >= 0 && slot < 36 && slot != 31 && slot != 35));
    }
}
