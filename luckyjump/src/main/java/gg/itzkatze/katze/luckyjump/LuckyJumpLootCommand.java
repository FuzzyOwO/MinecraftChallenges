package gg.itzkatze.katze.luckyjump;

import gg.itzkatze.katze.commands.framework.CallerType;
import gg.itzkatze.katze.commands.framework.CommandCaller;
import gg.itzkatze.katze.commands.framework.KatzeCommand;
import gg.itzkatze.katze.player.KatzePlayer;
import net.kyori.adventure.text.Component;
import org.bukkit.permissions.PermissionDefault;
import org.jetbrains.annotations.NotNull;

import java.util.List;

final class LuckyJumpLootCommand extends KatzeCommand {
    private final LuckyJumpGame game;

    LuckyJumpLootCommand(LuckyJumpGame game) {
        super("luckyjumploot", List.of(), CallerType.PLAYER, "/luckyjumploot", PermissionDefault.OP,
                "Open the LuckyJump loot testing menu in the arena");
        this.game = game;
    }

    @Override
    public void executeCommand(@NotNull CommandCaller caller, String[] args) {
        if (!(caller instanceof KatzePlayer player) || player.getPlayer() == null) return;
        if (!LuckyJumpLootGUI.canUse(game, player.getPlayer())) {
            caller.sendMessage(Component.translatable("katze.luckyjump.admin_loot.arena_only"));
            return;
        }
        new LuckyJumpLootGUI(game, 0).open(player);
    }

    @Override
    public List<String> tabComplete(CommandCaller caller, String[] args) {return List.of();}
}
