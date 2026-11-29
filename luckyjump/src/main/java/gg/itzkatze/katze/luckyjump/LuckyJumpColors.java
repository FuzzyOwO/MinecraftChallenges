package gg.itzkatze.katze.luckyjump;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

final class LuckyJumpColors {

    private static final NamedTextColor[] TEAM_COLORS = {NamedTextColor.RED, NamedTextColor.BLUE, NamedTextColor.GREEN,
            NamedTextColor.YELLOW, NamedTextColor.AQUA, NamedTextColor.LIGHT_PURPLE, NamedTextColor.GOLD, NamedTextColor.WHITE};

    private LuckyJumpColors() {}

    static Component name(LuckyJumpParticipant participant) {
        String side = participant.sideId();
        NamedTextColor color = NamedTextColor.GOLD;
        if (side.startsWith("team-")) {
            try {
                color = TEAM_COLORS[Math.floorMod(Integer.parseInt(side.substring(5)), TEAM_COLORS.length)];
            } catch (NumberFormatException ignored) {
                color = NamedTextColor.GOLD;
            }
        }
        return Component.text(participant.name(), color);
    }

}
