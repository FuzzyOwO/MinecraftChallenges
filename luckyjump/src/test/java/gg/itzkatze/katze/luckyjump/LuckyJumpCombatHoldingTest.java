package gg.itzkatze.katze.luckyjump;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LuckyJumpCombatHoldingTest {

    @Test
    void waitingForSafeRespawnCannotAttack() {
        assertFalse(LuckyJumpCombatListener.attackAllowed(true, true));
        assertFalse(LuckyJumpCombatListener.attackAllowed(false, false));
        assertTrue(LuckyJumpCombatListener.attackAllowed(true, false));
    }

}
