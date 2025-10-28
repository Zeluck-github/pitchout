package fr.zeluck.pitchout;

import fr.zeluck.pitchout.command.PitchoutCommand;
import fr.zeluck.pitchout.game.GameManager;
import fr.zeluck.pitchout.listener.PlayerListener;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class Pitchout extends JavaPlugin {

    private GameManager gameManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.gameManager = new GameManager(this);

        PluginCommand command = getCommand("pitchout");
        if (command != null) {
            PitchoutCommand executor = new PitchoutCommand(gameManager);
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }

        Bukkit.getPluginManager().registerEvents(new PlayerListener(gameManager), this);
        Bukkit.getOnlinePlayers().forEach(gameManager::handleJoin);
    }

    @Override
    public void onDisable() {
        if (gameManager != null) {
            gameManager.shutdown();
        }
    }

    public GameManager getGameManager() {
        return gameManager;
    }
}
