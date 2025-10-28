package fr.zeluck.pitchout.listener;

import fr.zeluck.pitchout.game.GameManager;
import fr.zeluck.pitchout.game.GameState;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

public final class PlayerListener implements Listener {

    private final GameManager gameManager;

    public PlayerListener(GameManager gameManager) {
        this.gameManager = gameManager;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerJoin(PlayerJoinEvent event) {
        gameManager.handleJoin(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        gameManager.handleQuit(event.getPlayer());
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlayerMove(PlayerMoveEvent event) {
        if (gameManager.getState() != GameState.RUNNING) {
            return;
        }
        if (event.getTo() == null) {
            return;
        }
        if (!gameManager.isBelowVoid(event.getTo())) {
            return;
        }
        if (gameManager.isBelowVoid(event.getFrom())) {
            return;
        }
        gameManager.handlePlayerVoid(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        gameManager.getLobbyLocation().ifPresent(event::setRespawnLocation);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityDamage(EntityDamageByEntityEvent event) {
        if (gameManager.getState() != GameState.RUNNING) {
            return;
        }

        if (!(event.getEntity() instanceof Player victim)) {
            return;
        }

        if (!gameManager.isActivePlayer(victim.getUniqueId())) {
            return;
        }

        Player attacker = null;
        if (event.getDamager() instanceof Player playerDamager) {
            attacker = playerDamager;
        } else if (event.getDamager() instanceof Projectile projectile && projectile.getShooter() instanceof Player shooter) {
            attacker = shooter;
        }

        if (attacker == null) {
            return;
        }

        if (!gameManager.isActivePlayer(attacker.getUniqueId())) {
            return;
        }

        event.setDamage(0.0);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFallDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }

        if (event.getCause() != DamageCause.FALL) {
            return;
        }

        event.setCancelled(true);
        player.setFallDistance(0f);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFoodLevelChange(FoodLevelChangeEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }

        event.setCancelled(true);
        event.setFoodLevel(20);
        player.setSaturation(20f);
    }
}
