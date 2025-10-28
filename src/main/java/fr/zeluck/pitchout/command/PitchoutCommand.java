package fr.zeluck.pitchout.command;

import fr.zeluck.pitchout.game.GameManager;
import fr.zeluck.pitchout.game.GameState;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

public final class PitchoutCommand implements CommandExecutor, TabCompleter {

    private static final String ADMIN_PERMISSION = "pitchout.admin";
    private final GameManager gameManager;

    public PitchoutCommand(GameManager gameManager) {
        this.gameManager = gameManager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(ADMIN_PERMISSION)) {
            sender.sendMessage(Component.text("Vous n'avez pas la permission.", NamedTextColor.RED));
            return true;
        }

        if (args.length == 0) {
            sendHelp(sender, label);
            return true;
        }

        String sub = args[0].toLowerCase();
        switch (sub) {
            case "start" -> handleStart(sender);
            case "stop" -> handleStop(sender);
            case "setlobby" -> handleSetLobby(sender);
            case "addspawn" -> handleAddSpawn(sender);
            case "clearspawns" -> handleClearSpawns(sender);
            case "reload" -> handleReload(sender);
            case "info" -> handleInfo(sender);
            default -> sendHelp(sender, label);
        }
        return true;
    }

    private void handleStart(CommandSender sender) {
        gameManager.startGame(sender);
    }

    private void handleStop(CommandSender sender) {
        if (gameManager.getState() != GameState.RUNNING) {
            sender.sendMessage(Component.text("Aucune partie n'est en cours.", NamedTextColor.RED));
            return;
        }
        gameManager.stopGame(Component.text("Partie arrêtée par un administrateur.", NamedTextColor.RED));
        sender.sendMessage(Component.text("Partie arrêtée.", NamedTextColor.GREEN));
    }

    private void handleSetLobby(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Commande réservée aux joueurs.", NamedTextColor.RED));
            return;
        }
        gameManager.setLobbyLocation(player.getLocation());
        sender.sendMessage(Component.text("Lobby enregistré.", NamedTextColor.GREEN));
    }

    private void handleAddSpawn(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Commande réservée aux joueurs.", NamedTextColor.RED));
            return;
        }
        gameManager.addSpawnPoint(player.getLocation());
        sender.sendMessage(Component.text("Point de spawn ajouté (total: " + gameManager.getSpawnPointCount() + ").", NamedTextColor.GREEN));
    }

    private void handleClearSpawns(CommandSender sender) {
        int removed = gameManager.clearSpawnPoints();
        sender.sendMessage(Component.text("" + removed + " point(s) de spawn supprimé(s).", NamedTextColor.YELLOW));
    }

    private void handleReload(CommandSender sender) {
        gameManager.reloadConfigData();
        sender.sendMessage(Component.text("Configuration rechargée.", NamedTextColor.GREEN));
    }

    private void handleInfo(CommandSender sender) {
        Component message = Component.text()
            .append(Component.text("Etat: ", NamedTextColor.GRAY))
            .append(Component.text(gameManager.getState().name(), NamedTextColor.AQUA))
            .append(Component.text(" | Lobby: ", NamedTextColor.GRAY))
            .append(Component.text(gameManager.getLobbyLocation().isPresent() ? "défini" : "non défini", NamedTextColor.AQUA))
            .append(Component.text(" | Spawns: ", NamedTextColor.GRAY))
            .append(Component.text(String.valueOf(gameManager.getSpawnPointCount()), NamedTextColor.AQUA))
            .append(Component.text(" | Joueurs en attente: ", NamedTextColor.GRAY))
            .append(Component.text(String.valueOf(gameManager.getWaitingCount()), NamedTextColor.AQUA))
            .build();
        sender.sendMessage(message);
    }

    private void sendHelp(CommandSender sender, String label) {
        sender.sendMessage(Component.text("Commandes Pitchout:", NamedTextColor.GOLD));
        sender.sendMessage(Component.text("/" + label + " start", NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("/" + label + " stop", NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("/" + label + " setlobby", NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("/" + label + " addspawn", NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("/" + label + " clearspawns", NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("/" + label + " reload", NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("/" + label + " info", NamedTextColor.YELLOW));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> subs = Arrays.asList("start", "stop", "setlobby", "addspawn", "clearspawns", "reload", "info");
            String lower = args[0].toLowerCase();
            List<String> completions = new ArrayList<>();
            for (String sub : subs) {
                if (sub.startsWith(lower)) {
                    completions.add(sub);
                }
            }
            return completions;
        }
        return Collections.emptyList();
    }
}
