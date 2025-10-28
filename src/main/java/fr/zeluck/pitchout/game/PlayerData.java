package fr.zeluck.pitchout.game;

import org.bukkit.Location;

public final class PlayerData {

    private int lives;
    private Location lastSpawnLocation;

    public PlayerData(int lives, Location spawnLocation) {
        this.lives = lives;
        this.lastSpawnLocation = spawnLocation.clone();
    }

    public int getLives() {
        return lives;
    }

    public int decrementLives() {
        lives = Math.max(0, lives - 1);
        return lives;
    }

    public void resetLives(int lives) {
        this.lives = lives;
    }

    public Location getLastSpawnLocation() {
        return lastSpawnLocation.clone();
    }

    public void setLastSpawnLocation(Location location) {
        this.lastSpawnLocation = location.clone();
    }
}
