
package gg.itzkatze.katze.commands;

import gg.itzkatze.katze.commands.framework.CallerType;
import gg.itzkatze.katze.commands.framework.CommandCaller;
import gg.itzkatze.katze.commands.framework.KatzeCommand;
import gg.itzkatze.katze.lobby.blackjack.BlackjackGUI;
import gg.itzkatze.katze.lobby.blackjack.BlackjackManager;
import gg.itzkatze.katze.lobby.cosmetics.CosmeticStore;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionDefault;

import java.util.List;

public final class BlackjackCommand extends KatzeCommand {

    public BlackjackCommand() {
        super(
                "blackjack",
                List.of("bj"),
                CallerType.PLAYER,
                "/blackjack <Wager>",
                PermissionDefault.TRUE,
                "Play a round of Blackjack for Points"
        );
    }

    @Override
    protected void executeCommand(CommandCaller caller, String[] args) {

        if (args.length != 1) {
            sendUsage(caller);
            return;
        }

        int bet;

        try {
            bet = Integer.parseInt(args[0]);
        } catch (NumberFormatException exception) {
            caller.sendMessage(Component.text(
                    "§cPlease use a vaild entry!"
            ));
            return;
        }

        if (bet <= 0) {
            caller.sendMessage(Component.text(
                    "§cPoints must be higher than 0!"
            ));
            return;
        }

        Player player = Bukkit.getPlayerExact(caller.getName());

        if (player == null) {
            return;
        }

        BlackjackManager manager = BlackjackManager.get();

        if (manager.hasGame(player)) {
            caller.sendMessage(Component.text(
                    "§cYou are currently in a Blackjack round!"
            ));
            return;
        }

        // Einsatz abbuchen
        if (!CosmeticStore.get().spendPoints(player, bet)) {
            caller.sendMessage(Component.text(
                    "§cYou dont have enough points!"
            ));
            return;
        }

        manager.startGame(player, bet);

        caller.sendMessage(Component.text(
                "§aYou bet §e" + bet + " Points!"
        ));

        BlackjackGUI.open(player);
    }

    @Override
    protected List<String> tabComplete(CommandCaller caller, String[] args) {
        return List.of();
    }
}
