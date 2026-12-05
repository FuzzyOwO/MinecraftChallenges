package gg.itzkatze.katze.mobarmy;

import gg.itzkatze.katze.commands.framework.CallerType;
import gg.itzkatze.katze.commands.framework.CommandCaller;
import gg.itzkatze.katze.commands.framework.KatzeCommand;
import gg.itzkatze.katze.player.KatzePlayer;
import org.bukkit.permissions.PermissionDefault;

import java.util.List;

final class MobArmyInfoCommand extends KatzeCommand {

    private final MobArmyGame game;

    MobArmyInfoCommand(MobArmyGame game) {
        super(
                "info", List.of("information"), CallerType.PLAYER, "/info", PermissionDefault.TRUE,
                "View the MobArmy mob limits"
        );
        this.game = game;
    }

    @Override
    protected void executeCommand(CommandCaller caller, String[] args) {
        if (caller instanceof KatzePlayer player && player.getPlayer() != null) new MobLimitsGUI(game, 0).open(player);
    }

    @Override
    protected List<String> tabComplete(CommandCaller caller, String[] args) {
        return List.of();
    }

}
