
package gg.itzkatze.katze.commands;

import gg.itzkatze.katze.commands.framework.CallerType;
import gg.itzkatze.katze.commands.framework.CommandCaller;
import gg.itzkatze.katze.commands.framework.KatzeCommand;
import gg.itzkatze.katze.lobby.coinflip.CoinflipGUI;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionDefault;

import java.util.List;

public class CoinflipCommand extends KatzeCommand {

    public CoinflipCommand() {
        super(
                "coinflip",
                List.of("cf", "coinfliplist", "cflist"),
                CallerType.PLAYER,
                "/coinflip <Wager> | /coinfliplist",
                PermissionDefault.OP,
                "Play Coinflip or see open Coinflips."
        );
    }

    @Override
    protected void executeCommand(CommandCaller caller, String[] args) {
        Player player = Bukkit.getPlayerExact(caller.getName());

        if (player == null) {
            return;
        }

        if (args.length == 0) {
            CoinflipGUI.openPublicList(player);
            return;
        }

        if (args.length != 1) {
            sendUsage(caller);
            return;
        }

        int bet;

        try {
            bet = Integer.parseInt(args[0]);
        } catch (NumberFormatException exception) {
            caller.sendMessage(Component.text(
                    "§cPlease set a vaild bet."
            ));
            return;
        }

        if (bet <= 0 || bet > Integer.MAX_VALUE / 2) {
            caller.sendMessage(Component.text(
                    "§cThe bet must be postive."
            ));
            return;
        }

        CoinflipGUI.openMenu(player, bet);
    }

    @Override
    protected List<String> tabComplete(CommandCaller caller, String[] args) {
        return List.of();
    }
}
