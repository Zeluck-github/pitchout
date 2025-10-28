package fr.zeluck.pitchout.game;

import fr.zeluck.pitchout.Pitchout;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

public final class GameManager {

    public static final String ADMIN_PERMISSION = "pitchout.admin";

    private final Pitchout plugin;
    private final Map<UUID, PlayerData> activePlayers = new HashMap<>();
    private final Set<UUID> waitingPlayers = new HashSet<>();
    private final List<Location> spawnPoints = new ArrayList<>();
    private BukkitTask arrowTask;
    private GameState state = GameState.WAITING;
    private Location lobbyLocation;
    private int livesPerPlayer;
    private long arrowIntervalTicks;
    private double voidThreshold;

    public GameManager(Pitchout plugin) {
        this.plugin = plugin;
        reloadConfigData();
    }

    public void reloadConfigData() {
        plugin.reloadConfig();
        var config = plugin.getConfig();

        lobbyLocation = readSectionLocation(config.getConfigurationSection("lobby"));
        spawnPoints.clear();
        for (Map<?, ?> point : config.getMapList("arena-spawns")) {
            readMapLocation(point).ifPresent(spawnPoints::add);
        }

        livesPerPlayer = Math.max(1, config.getInt("lives", 3));
        long intervalSeconds = Math.max(1L, config.getLong("arrow-interval-seconds", 20L));
        arrowIntervalTicks = intervalSeconds * 20L;
        voidThreshold = config.getDouble("void-threshold", Double.NaN);
    }

    public void handleJoin(Player player) {
        if (state == GameState.RUNNING) {
            player.getInventory().clear();
            player.setGameMode(GameMode.SPECTATOR);
            player.sendMessage(Component.text("La partie est en cours, vous êtes en mode spectateur.", NamedTextColor.YELLOW));
            return;
        }

        if (player.hasPermission(ADMIN_PERMISSION)) {
            teleportToLobby(player);
            player.getInventory().clear();
            player.setGameMode(GameMode.SPECTATOR);
            player.sendMessage(Component.text("Vous disposez des permissions Pitchout, vous n'êtes pas compté pour la prochaine partie.", NamedTextColor.AQUA));
            return;
        }

        waitingPlayers.add(player.getUniqueId());
        teleportToLobby(player);
        player.getInventory().clear();
        player.setGameMode(GameMode.ADVENTURE);
        player.sendMessage(Component.text("Bienvenue dans le lobby Pitchout !", NamedTextColor.GREEN));
    }

    public void handleQuit(Player player) {
        waitingPlayers.remove(player.getUniqueId());
        if (activePlayers.remove(player.getUniqueId()) != null && state == GameState.RUNNING) {
            broadcast(Component.text(player.getName() + " quitte la partie.", NamedTextColor.YELLOW));
            checkForWinner();
        }
    }

    public void shutdown() {
        stopGame(Component.text("Arrêt du plugin.", NamedTextColor.RED));
    }

    public boolean startGame(CommandSender source) {
        if (state == GameState.RUNNING) {
            source.sendMessage(Component.text("La partie est déjà en cours.", NamedTextColor.RED));
            return false;
        }

        List<Player> participants = waitingPlayers.stream()
            .map(Bukkit::getPlayer)
            .filter(Objects::nonNull)
            .filter(Player::isOnline)
            .filter(player -> !player.hasPermission(ADMIN_PERMISSION))
            .collect(Collectors.toCollection(ArrayList::new));

        Collections.shuffle(participants);

        if (participants.isEmpty()) {
            source.sendMessage(Component.text("Aucun joueur dans le lobby.", NamedTextColor.RED));
            return false;
        }

        if (spawnPoints.size() < participants.size()) {
            source.sendMessage(Component.text("Pas assez de positions de spawn pour tous les joueurs.", NamedTextColor.RED));
            return false;
        }

        activePlayers.clear();
        state = GameState.RUNNING;
        List<Location> shuffledSpawns = new ArrayList<>(spawnPoints);
        Collections.shuffle(shuffledSpawns);
        int index = 0;
        for (Player player : participants) {
            Location spawn = shuffledSpawns.get(index++).clone();
            waitingPlayers.remove(player.getUniqueId());
            player.teleport(spawn);
            prepareForGame(player);
            activePlayers.put(player.getUniqueId(), new PlayerData(livesPerPlayer, spawn));
            sendLivesUpdate(player);
        }

        startArrowTask();
        source.sendMessage(Component.text("Partie lancée pour " + participants.size() + " joueur(s).", NamedTextColor.GREEN));
        broadcast(Component.text("La partie démarre !", NamedTextColor.GOLD));
        return true;
    }

    public void stopGame(Component reason) {
        if (state == GameState.WAITING) {
            return;
        }

        cancelArrowTask();
        state = GameState.WAITING;
        for (UUID uuid : new ArrayList<>(activePlayers.keySet())) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline()) {
                resetPlayerToLobby(player);
                player.sendMessage(reason);
            }
        }
        activePlayers.clear();
    }

    public void handlePlayerVoid(Player player) {
        if (state != GameState.RUNNING) {
            return;
        }

        PlayerData data = activePlayers.get(player.getUniqueId());
        if (data == null) {
            return;
        }

        int remaining = data.decrementLives();
        if (remaining > 0) {
            Location nextSpawn = randomArenaSpawn(data.getLastSpawnLocation());
            if (nextSpawn == null) {
                nextSpawn = data.getLastSpawnLocation();
            }
            player.teleport(nextSpawn);
            data.setLastSpawnLocation(nextSpawn);
            player.setVelocity(new Vector());
            player.setFallDistance(0f);
            player.setHealth(maxHealth(player));
            player.sendMessage(Component.text("Il vous reste " + remaining + " vie(s).", NamedTextColor.YELLOW));
            broadcast(Component.text(player.getName() + " a perdu une vie (" + remaining + " restantes)", NamedTextColor.RED));
            sendLivesUpdate(player);
            return;
        }

        eliminatePlayer(player);
    }

    public boolean isBelowVoid(Location location) {
        double threshold = Double.isNaN(voidThreshold) ? location.getWorld().getMinHeight() : voidThreshold;
        return location.getY() <= threshold;
    }

    public Optional<Location> getLobbyLocation() {
        return Optional.ofNullable(lobbyLocation == null ? null : lobbyLocation.clone());
    }

    public void setLobbyLocation(Location location) {
        this.lobbyLocation = location.clone();
        plugin.getConfig().set("lobby", serializeLocation(location));
        plugin.saveConfig();
        plugin.getComponentLogger().info("Lobby défini en " + formatLocation(location));
    }

    public boolean addSpawnPoint(Location location) {
        spawnPoints.add(location.clone());
        saveArenaSpawns();
        plugin.getComponentLogger().info("Point de spawn ajouté en " + formatLocation(location));
        return true;
    }

    public int clearSpawnPoints() {
        int removed = spawnPoints.size();
        spawnPoints.clear();
        saveArenaSpawns();
        return removed;
    }

    public GameState getState() {
        return state;
    }

    public int getSpawnPointCount() {
        return spawnPoints.size();
    }

    public int getWaitingCount() {
        return waitingPlayers.size();
    }

    public boolean isActivePlayer(UUID uuid) {
        return activePlayers.containsKey(uuid);
    }

    private void prepareForGame(Player player) {
        player.getInventory().clear();
        player.setGameMode(GameMode.SURVIVAL);
        player.setHealth(maxHealth(player));
        player.setFoodLevel(20);
        player.setSaturation(20f);
        giveKit(player);
    }

    private void giveKit(Player player) {
        ItemStack stick = new ItemStack(Material.STICK);
        ItemMeta stickMeta = stick.getItemMeta();
        if (stickMeta != null) {
            stickMeta.displayName(Component.text("Stick KB", NamedTextColor.AQUA));
            stick.setItemMeta(stickMeta);
        }
        stick.addUnsafeEnchantment(org.bukkit.enchantments.Enchantment.KNOCKBACK, 2);

        ItemStack bow = new ItemStack(Material.BOW);
        bow.addUnsafeEnchantment(org.bukkit.enchantments.Enchantment.PUNCH, 2);
        ItemMeta bowMeta = bow.getItemMeta();
        if (bowMeta != null) {
            bowMeta.displayName(Component.text("Arc Punch", NamedTextColor.AQUA));
            bow.setItemMeta(bowMeta);
        }

        ItemStack arrows = new ItemStack(Material.ARROW, 3);

        player.getInventory().setItem(0, stick);
        player.getInventory().setItem(1, bow);
        player.getInventory().setItem(9, arrows);
    }

    private void startArrowTask() {
        cancelArrowTask();
        arrowTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (UUID uuid : activePlayers.keySet()) {
                Player player = Bukkit.getPlayer(uuid);
                if (player == null || !player.isOnline()) {
                    continue;
                }
                player.getInventory().addItem(new ItemStack(Material.ARROW));
                sendLivesUpdate(player);
            }
        }, arrowIntervalTicks, arrowIntervalTicks);
    }

    private void cancelArrowTask() {
        if (arrowTask != null) {
            arrowTask.cancel();
            arrowTask = null;
        }
    }

    private void eliminatePlayer(Player player) {
        activePlayers.remove(player.getUniqueId());
        broadcast(Component.text(player.getName() + " est éliminé !", NamedTextColor.RED));
        player.sendMessage(Component.text("Vous n'avez plus de vies.", NamedTextColor.RED));
        resetPlayerToLobby(player);
        checkForWinner();
    }

    private void checkForWinner() {
        if (state != GameState.RUNNING) {
            return;
        }

        if (activePlayers.size() == 1) {
            UUID winnerId = activePlayers.keySet().iterator().next();
            Player winner = Bukkit.getPlayer(winnerId);
            if (winner != null) {
                broadcast(Component.text(winner.getName() + " remporte la partie !", NamedTextColor.GOLD));
                winner.sendMessage(Component.text("Bravo !", NamedTextColor.GREEN));
                resetPlayerToLobby(winner);
            }
            activePlayers.clear();
            cancelArrowTask();
            state = GameState.WAITING;
            return;
        }

        if (activePlayers.isEmpty()) {
            broadcast(Component.text("La partie se termine faute de joueurs.", NamedTextColor.YELLOW));
            state = GameState.WAITING;
            cancelArrowTask();
        }
    }

    private void resetPlayerToLobby(Player player) {
        teleportToLobby(player);
        player.getInventory().clear();
        player.setHealth(maxHealth(player));
        player.setFoodLevel(20);
        player.setSaturation(20f);

        if (player.hasPermission(ADMIN_PERMISSION)) {
            player.setGameMode(GameMode.SPECTATOR);
            waitingPlayers.remove(player.getUniqueId());
            return;
        }

        waitingPlayers.add(player.getUniqueId());
        player.setGameMode(GameMode.ADVENTURE);
    }

    private void teleportToLobby(Player player) {
        if (lobbyLocation != null) {
            player.teleport(lobbyLocation);
        } else {
            player.teleport(player.getWorld().getSpawnLocation());
        }
    }

    private void broadcast(Component message) {
        Bukkit.getServer().sendMessage(message);
    }

    private void sendLivesUpdate(Player player) {
        PlayerData data = activePlayers.get(player.getUniqueId());
        if (data == null) {
            return;
        }
        player.sendActionBar(Component.text("Vies: " + data.getLives(), NamedTextColor.GREEN));
    }

    private void saveArenaSpawns() {
        List<Map<String, Object>> serialized = new ArrayList<>();
        for (Location location : spawnPoints) {
            serialized.add(serializeLocation(location));
        }
        plugin.getConfig().set("arena-spawns", serialized);
        plugin.saveConfig();
    }

    private Location randomArenaSpawn(Location previous) {
        if (spawnPoints.isEmpty()) {
            return null;
        }

        if (spawnPoints.size() == 1) {
            return spawnPoints.get(0).clone();
        }

        Location candidate;
        int attempts = 0;
        do {
            candidate = spawnPoints.get(ThreadLocalRandom.current().nextInt(spawnPoints.size())).clone();
            attempts++;
        } while (previous != null && sameSpawn(previous, candidate) && attempts < 6);
        return candidate;
    }

    private static boolean sameSpawn(Location first, Location second) {
        if (first.getWorld() == null || second.getWorld() == null) {
            return false;
        }
        if (!Objects.equals(first.getWorld().getUID(), second.getWorld().getUID())) {
            return false;
        }
        return Double.compare(first.getX(), second.getX()) == 0
            && Double.compare(first.getY(), second.getY()) == 0
            && Double.compare(first.getZ(), second.getZ()) == 0
            && Float.compare(first.getYaw(), second.getYaw()) == 0
            && Float.compare(first.getPitch(), second.getPitch()) == 0;
    }

    private static Location readSectionLocation(ConfigurationSection section) {
        if (section == null) {
            return null;
        }
        Map<String, Object> map = new HashMap<>();
        for (String key : section.getKeys(false)) {
            map.put(key, section.get(key));
        }
        return readMapLocation(map).orElse(null);
    }

    private static Optional<Location> readMapLocation(Map<?, ?> map) {
        if (map == null) {
            return Optional.empty();
        }
        String worldName = Objects.toString(map.get("world"), null);
        if (worldName == null) {
            return Optional.empty();
        }
        var world = Bukkit.getWorld(worldName);
        if (world == null) {
            return Optional.empty();
        }
        double x = mapValue(map.get("x"));
        double y = mapValue(map.get("y"));
        double z = mapValue(map.get("z"));
        double yawValue = map.containsKey("yaw") ? mapValue(map.get("yaw")) : 0.0;
        double pitchValue = map.containsKey("pitch") ? mapValue(map.get("pitch")) : 0.0;
        float yaw = (float) yawValue;
        float pitch = (float) pitchValue;
        return Optional.of(new Location(world, x, y, z, yaw, pitch));
    }

    private static double maxHealth(Player player) {
        AttributeInstance attribute = player.getAttribute(Attribute.MAX_HEALTH);
        return attribute != null ? attribute.getValue() : player.getHealth();
    }

    private static double mapValue(Object value) {
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        if (value instanceof String string) {
            try {
                return Double.parseDouble(string);
            } catch (NumberFormatException ignored) {
                return 0.0;
            }
        }
        return 0.0;
    }

    private static Map<String, Object> serializeLocation(Location location) {
        Map<String, Object> serialized = new HashMap<>();
        serialized.put("world", Objects.requireNonNull(location.getWorld()).getName());
        serialized.put("x", location.getX());
        serialized.put("y", location.getY());
        serialized.put("z", location.getZ());
        serialized.put("yaw", location.getYaw());
        serialized.put("pitch", location.getPitch());
        return serialized;
    }

    private static String formatLocation(Location location) {
        return String.format("%s [%.1f, %.1f, %.1f]", Objects.requireNonNull(location.getWorld()).getName(), location.getX(), location.getY(), location.getZ());
    }
}
