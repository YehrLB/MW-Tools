package com.yehrlb.mw;

import cn.nukkit.Player;
import cn.nukkit.Server;
import cn.nukkit.command.Command;
import cn.nukkit.command.CommandSender;
import cn.nukkit.entity.Entity;
import cn.nukkit.event.EventHandler;
import cn.nukkit.event.EventPriority;
import cn.nukkit.event.Listener;
import cn.nukkit.event.entity.EntityLevelChangeEvent;
import cn.nukkit.event.player.PlayerChatEvent;
import cn.nukkit.event.player.PlayerJoinEvent;
import cn.nukkit.event.player.PlayerTeleportEvent;
import cn.nukkit.level.Level;
import cn.nukkit.level.generator.Generator;
import cn.nukkit.plugin.PluginBase;
import cn.nukkit.utils.Config;
import cn.nukkit.utils.TextFormat;

import java.io.File;
import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public class MultiWorldsPlugin extends PluginBase implements Listener {

    private static final String CONFIG_NAME = "worlds.yml";

    private final Lang lang = new Lang();
    private final Map<String, Set<String>> worldAccess = new LinkedHashMap<>();

    private Config worldsConfig;
    private String defaultWorldFolder;

    public Lang lang() {
        return lang;
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        reloadConfig();
        lang.load(this, getConfig().getString("language", "en"));

        if (!getDataFolder().exists()) {
            getDataFolder().mkdirs();
        }
        worldsConfig = new Config(new File(getDataFolder(), CONFIG_NAME), Config.YAML);
        loadConfigData();
        refreshDefaultWorldName();
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info(lang.t("plugin_enabled"));
    }

    @Override
    public void onDisable() {
        saveConfigData();
        getLogger().info(lang.t("plugin_disabled"));
    }

    private void refreshDefaultWorldName() {
        Level def = getServer().getDefaultLevel();
        defaultWorldFolder = def != null ? def.getFolderName() : "world";
    }

    private void loadConfigData() {
        worldAccess.clear();
        @SuppressWarnings("unchecked")
        Map<String, Object> root = worldsConfig.getAll();
        Object accessNode = root.get("access");
        if (accessNode instanceof Map) {
            Map<?, ?> raw = (Map<?, ?>) accessNode;
            for (Map.Entry<?, ?> e : raw.entrySet()) {
                if (e.getKey() == null) {
                    continue;
                }
                String worldKey = normalizeWorldKey(String.valueOf(e.getKey()));
                if (worldKey.isEmpty()) {
                    continue;
                }
                Set<String> players = new LinkedHashSet<>();
                Object listObj = e.getValue();
                if (listObj instanceof List) {
                    for (Object o : (List<?>) listObj) {
                        if (o != null) {
                            String p = o.toString().trim().toLowerCase(Locale.ROOT);
                            if (!p.isEmpty()) {
                                players.add(p);
                            }
                        }
                    }
                }
                worldAccess.put(worldKey, players);
            }
        }
    }

    private void saveConfigData() {
        Map<String, List<String>> out = new LinkedHashMap<>();
        for (Map.Entry<String, Set<String>> e : worldAccess.entrySet()) {
            List<String> sorted = new ArrayList<>(e.getValue());
            Collections.sort(sorted);
            out.put(e.getKey(), sorted);
        }
        worldsConfig.set("access", out);
        worldsConfig.save();
    }

    private String normalizeWorldKey(String name) {
        if (name == null) {
            return "";
        }
        return name.trim().toLowerCase(Locale.ROOT);
    }

    private boolean isUnsafeWorldToken(String name) {
        if (name == null || name.isEmpty()) {
            return true;
        }
        return name.contains("..") || name.contains("/") || name.contains("\\");
    }

    private boolean canEnterWorld(Player player, String targetFolderName) {
        if (player == null) {
            return false;
        }
        if (player.isOp()) {
            return true;
        }
        String folder = targetFolderName == null ? "" : targetFolderName;
        if (folder.equalsIgnoreCase(defaultWorldFolder)) {
            return true;
        }
        Set<String> allowed = worldAccess.get(folder.toLowerCase(Locale.ROOT));
        return allowed != null && allowed.contains(player.getName().toLowerCase(Locale.ROOT));
    }

    private void applyWorldNameTag(Player player) {
        if (player == null || !player.isOnline()) {
            return;
        }
        String w = sanitizeForDisplay(player.getLevel().getFolderName());
        String tag = buildOpPrefix(player)
                + TextFormat.GRAY + "[MW-" + w + "]" + TextFormat.RESET + " " + player.getName();
        try {
            player.setNameTag(tag);
        } catch (Throwable t) {
            getLogger().warning(lang.t("nametag_fail", t.getMessage()));
        }
    }

    private static String sanitizeForDisplay(String world) {
        if (world == null) {
            return "?";
        }
        String s = world.replace("\u00a7", "").replace("{", "").replace("}", "");
        if (s.length() > 32) {
            s = s.substring(0, 32);
        }
        return s;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        refreshDefaultWorldName();
        applyWorldNameTag(event.getPlayer());
    }

    @EventHandler
    public void onTeleport(PlayerTeleportEvent event) {
        if (event.getTo() == null || event.getTo().getLevel() == null) {
            return;
        }
        Level from = event.getFrom() != null ? event.getFrom().getLevel() : null;
        Level to = event.getTo().getLevel();
        if (from == to) {
            return;
        }
        Player p = event.getPlayer();
        if (canEnterWorld(p, to.getFolderName())) {
            getServer().getScheduler().scheduleDelayedTask(this, () -> applyWorldNameTag(p), 1);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLevelChange(EntityLevelChangeEvent event) {
        Entity entity = event.getEntity();
        if (!(entity instanceof Player)) {
            return;
        }
        Player player = (Player) entity;
        Level target = event.getTarget();
        if (target == null) {
            return;
        }
        if (canEnterWorld(player, target.getFolderName())) {
            getServer().getScheduler().scheduleDelayedTask(this, () -> applyWorldNameTag(player), 1);
            return;
        }
        event.setCancelled(true);
        player.sendMessage(lang.t("no_access", target.getFolderName()));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChat(PlayerChatEvent event) {
        Player p = event.getPlayer();
        String world = sanitizeForDisplay(p.getLevel().getFolderName());
        String prefix = buildOpPrefix(p)
                + TextFormat.GRAY + "[MW-" + world + "]" + TextFormat.RESET + " ";
        String fmt = event.getFormat();
        if (fmt == null || fmt.trim().isEmpty() || "chat.type.text".equalsIgnoreCase(fmt.trim())) {
            event.setFormat(prefix + "<{%0}> {%1}");
            return;
        }

        if (fmt.contains("{%0}") && fmt.contains("{%1}")) {
            event.setFormat(prefix + fmt);
            return;
        }

        event.setFormat(prefix + "<{%0}> {%1}");
    }

    private String buildOpPrefix(Player player) {
        if (player != null && player.isOp()) {
            return TextFormat.GOLD + "[OP]" + TextFormat.RESET + " ";
        }
        return "";
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        switch (name) {
            case "mwcreate":
                return cmdMwCreate(sender, args);
            case "mwdelete":
                return cmdMwDelete(sender, args);
            case "mwsave":
                return cmdMwSave(sender, args);
            case "mwplayer":
                return cmdMwPlayer(sender, args);
            case "mwlist":
                return cmdMwList(sender);
            case "mwhelp":
                return cmdMwHelp(sender);
            case "mwgo":
                return cmdMwGo(sender, args);
            case "mwlang":
                return cmdMwLang(sender, args);
            default:
                return false;
        }
    }

    private boolean cmdMwLang(CommandSender sender, String[] args) {
        if (args.length < 1) {
            sender.sendMessage(lang.t("lang_usage"));
            return true;
        }
        String code = Lang.normalize(args[0]);
        getConfig().set("language", code);
        saveConfig();
        lang.load(this, code);
        sender.sendMessage(lang.t("lang_set", code));
        return true;
    }

    private boolean cmdMwCreate(CommandSender sender, String[] args) {
        if (!sender.isOp()) {
            sender.sendMessage(lang.t("op_only_create"));
            return true;
        }
        List<String> tokens = parseQuotedTokens(String.join(" ", args));
        if (tokens.size() < 2) {
            sender.sendMessage(lang.t("usage_create"));
            return true;
        }
        String worldRaw = tokens.get(0);
        String typeRaw = tokens.get(tokens.size() - 1).toLowerCase(Locale.ROOT);
        if (!typeRaw.equals("flat") && !typeRaw.equals("default")) {
            sender.sendMessage(lang.t("bad_world_type"));
            return true;
        }
        if (isUnsafeWorldToken(worldRaw)) {
            sender.sendMessage(lang.t("bad_world_name"));
            return true;
        }
        String worldName = worldRaw.trim();
        Server server = getServer();
        if (server.isLevelGenerated(worldName)) {
            sender.sendMessage(lang.t("world_exists", worldName));
            return true;
        }
        Class<? extends Generator> gen = Generator.getGenerator(typeRaw);
        long seed = System.currentTimeMillis();
        boolean ok = server.generateLevel(worldName, seed, gen);
        if (!ok) {
            sender.sendMessage(lang.t("create_fail"));
            return true;
        }
        if (!server.loadLevel(worldName)) {
            sender.sendMessage(lang.t("create_load_warn"));
        }
        worldAccess.putIfAbsent(worldName.toLowerCase(Locale.ROOT), new LinkedHashSet<>());
        saveConfigData();
        sender.sendMessage(lang.t("world_created", worldName, typeRaw));
        return true;
    }

    private boolean cmdMwDelete(CommandSender sender, String[] args) {
        if (!sender.isOp()) {
            sender.sendMessage(lang.t("op_only_delete"));
            return true;
        }
        List<String> tokens = parseQuotedTokens(String.join(" ", args));
        if (tokens.size() < 1) {
            sender.sendMessage(lang.t("usage_delete"));
            return true;
        }
        String worldName = tokens.get(0).trim();
        if (isUnsafeWorldToken(worldName)) {
            sender.sendMessage(lang.t("bad_world_name"));
            return true;
        }
        refreshDefaultWorldName();
        if (worldName.equalsIgnoreCase(defaultWorldFolder)) {
            sender.sendMessage(lang.t("cannot_delete_default"));
            return true;
        }
        Server server = getServer();
        if (!server.isLevelGenerated(worldName)) {
            sender.sendMessage(lang.t("world_missing", worldName));
            return true;
        }
        Level level = server.getLevelByName(worldName);
        if (level != null) {
            try {
                server.unloadLevel(level, false);
            } catch (Throwable t) {
                sender.sendMessage(lang.t("unload_fail", t.getMessage()));
                return true;
            }
        }
        worldAccess.remove(worldName.toLowerCase(Locale.ROOT));
        saveConfigData();

        Path worldPath = Paths.get(server.getDataPath(), "worlds", worldName);
        try {
            deleteDirectoryRecursive(worldPath);
        } catch (IOException e) {
            sender.sendMessage(lang.t("folder_delete_warn", e.getMessage()));
            return true;
        }
        sender.sendMessage(lang.t("world_deleted", worldName));
        return true;
    }

    private boolean cmdMwSave(CommandSender sender, String[] args) {
        if (!sender.isOp()) {
            sender.sendMessage(lang.t("op_only_save"));
            return true;
        }

        List<String> tokens = parseQuotedTokens(String.join(" ", args));
        if (tokens.size() < 1) {
            sender.sendMessage(lang.t("usage_save"));
            return true;
        }

        String worldName = tokens.get(0).trim();
        if (isUnsafeWorldToken(worldName)) {
            sender.sendMessage(lang.t("bad_world_name"));
            return true;
        }

        refreshDefaultWorldName();
        if (worldName.equalsIgnoreCase(defaultWorldFolder)) {
            sender.sendMessage(lang.t("cannot_unload_default"));
            return true;
        }

        Server server = getServer();
        if (!server.isLevelGenerated(worldName)) {
            sender.sendMessage(lang.t("world_missing", worldName));
            return true;
        }

        Level level = server.getLevelByName(worldName);
        if (level == null) {
            sender.sendMessage(lang.t("already_unloaded", worldName));
            return true;
        }

        try {
            level.save();
            if (!server.unloadLevel(level, false)) {
                sender.sendMessage(lang.t("unload_fail", worldName));
                return true;
            }
        } catch (Throwable t) {
            sender.sendMessage(lang.t("unload_error", t.getMessage()));
            return true;
        }

        sender.sendMessage(lang.t("world_saved", worldName));
        return true;
    }

    private boolean cmdMwPlayer(CommandSender sender, String[] args) {
        if (!sender.isOp()) {
            sender.sendMessage(lang.t("op_only_access"));
            return true;
        }
        List<String> tokens = parseQuotedTokens(String.join(" ", args));
        if (tokens.size() < 3) {
            sender.sendMessage(lang.t("usage_player"));
            return true;
        }
        String action = tokens.get(0).toLowerCase(Locale.ROOT);
        String playerName = tokens.get(1).trim();
        String worldName = tokens.get(2).trim();
        if (playerName.isEmpty() || worldName.isEmpty()) {
            sender.sendMessage(lang.t("player_need_names"));
            return true;
        }
        if (isUnsafeWorldToken(worldName)) {
            sender.sendMessage(lang.t("bad_world_name"));
            return true;
        }
        String worldKey = worldName.toLowerCase(Locale.ROOT);
        String playerKey = playerName.toLowerCase(Locale.ROOT);
        if (!getServer().isLevelGenerated(worldName)) {
            sender.sendMessage(lang.t("world_missing", worldName));
            return true;
        }
        Set<String> set = worldAccess.computeIfAbsent(worldKey, k -> new LinkedHashSet<>());
        if ("add".equals(action)) {
            if (set.add(playerKey)) {
                saveConfigData();
                sender.sendMessage(lang.t("player_access_granted", playerName, worldName));
            } else {
                sender.sendMessage(lang.t("player_access_had"));
            }
            return true;
        }
        if ("remove".equals(action)) {
            if (set.remove(playerKey)) {
                if (set.isEmpty()) {
                    worldAccess.remove(worldKey);
                }
                saveConfigData();
                sender.sendMessage(lang.t("player_access_removed", playerName, worldName));
            } else {
                sender.sendMessage(lang.t("player_access_none"));
            }
            return true;
        }
        sender.sendMessage(lang.t("usage_player"));
        return true;
    }

    private boolean cmdMwList(CommandSender sender) {
        refreshDefaultWorldName();
        Server server = getServer();
        Map<String, Level> byFolder = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Level lv : server.getLevels().values()) {
            if (lv != null) {
                byFolder.put(lv.getFolderName(), lv);
            }
        }
        for (String folderName : listGeneratedWorldFolderNames(server)) {
            Level loaded = server.getLevelByName(folderName);
            if (loaded != null) {
                byFolder.put(loaded.getFolderName(), loaded);
            } else {
                byFolder.putIfAbsent(folderName, null);
            }
        }
        sender.sendMessage(lang.t("list_header"));
        if (byFolder.isEmpty()) {
            sender.sendMessage(lang.t("list_empty"));
        }
        for (Map.Entry<String, Level> e : byFolder.entrySet()) {
            String folder = e.getKey();
            String key = folder.toLowerCase(Locale.ROOT);
            Set<String> players = worldAccess.getOrDefault(key, Collections.emptySet());
            String accessLine;
            if (folder.equalsIgnoreCase(defaultWorldFolder)) {
                accessLine = lang.t("access_everyone");
            } else if (players.isEmpty()) {
                accessLine = lang.t("access_ops_only");
            } else {
                List<String> names = new ArrayList<>(players);
                Collections.sort(names);
                accessLine = lang.t("access_players", String.join(", ", names));
            }
            String loadMark = e.getValue() != null ? lang.t("loaded") : lang.t("unloaded");
            sender.sendMessage(loadMark + "\u00a7f" + folder + " " + accessLine);
        }
        return true;
    }

    private static List<String> listGeneratedWorldFolderNames(Server server) {
        List<String> out = new ArrayList<>();
        File root = new File(server.getDataPath(), "worlds");
        String[] subs = root.list();
        if (subs == null) {
            return out;
        }
        for (String name : subs) {
            if (name == null || name.isEmpty() || name.contains("..")) {
                continue;
            }
            if (server.isLevelGenerated(name)) {
                out.add(name);
            }
        }
        Collections.sort(out, String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    private boolean cmdMwHelp(CommandSender sender) {
        refreshDefaultWorldName();
        sender.sendMessage(lang.t("help_header"));
        if (sender.isOp()) {
            sender.sendMessage(lang.t("help_op"));
            sender.sendMessage(lang.t("help_create"));
            sender.sendMessage(lang.t("help_delete"));
            sender.sendMessage(lang.t("help_save"));
            sender.sendMessage(lang.t("help_player"));
            sender.sendMessage(lang.t("help_list"));
            sender.sendMessage(lang.t("help_go"));
            sender.sendMessage(lang.t("help_lang"));
            sender.sendMessage(lang.t("help_block"));
        } else {
            sender.sendMessage(lang.t("help_player_go"));
            sender.sendMessage(lang.t("help_player_list"));
            sender.sendMessage(lang.t("help_default", defaultWorldFolder));
        }
        return true;
    }

    private boolean cmdMwGo(CommandSender sender, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage(lang.t("players_only"));
            return true;
        }
        Player player = (Player) sender;
        List<String> tokens = parseQuotedTokens(String.join(" ", args));
        if (tokens.size() < 1) {
            sender.sendMessage(lang.t("usage_go"));
            return true;
        }
        String worldName = tokens.get(0).trim();
        if (isUnsafeWorldToken(worldName)) {
            sender.sendMessage(lang.t("bad_world_name"));
            return true;
        }
        refreshDefaultWorldName();
        if (!canEnterWorld(player, worldName)) {
            player.sendMessage(lang.t("no_access", worldName));
            return true;
        }
        Server server = getServer();
        Level level = server.getLevelByName(worldName);
        if (level == null) {
            if (server.isLevelGenerated(worldName)) {
                if (!server.loadLevel(worldName)) {
                    player.sendMessage(lang.t("load_fail"));
                    return true;
                }
                level = server.getLevelByName(worldName);
            }
        }
        if (level == null) {
            player.sendMessage(lang.t("world_not_found"));
            return true;
        }
        player.teleport(level.getSafeSpawn());
        applyWorldNameTag(player);
        player.sendMessage(lang.t("teleported", level.getFolderName()));
        return true;
    }

    private static List<String> parseQuotedTokens(String input) {
        if (input == null || input.trim().isEmpty()) {
            return Collections.emptyList();
        }
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean inQuote = false;
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c == '\"') {
                inQuote = !inQuote;
                continue;
            }
            if (!inQuote && Character.isWhitespace(c)) {
                if (cur.length() > 0) {
                    out.add(cur.toString());
                    cur.setLength(0);
                }
            } else {
                cur.append(c);
            }
        }
        if (cur.length() > 0) {
            out.add(cur.toString());
        }
        return out;
    }

    private static void deleteDirectoryRecursive(Path root) throws IOException {
        if (!Files.exists(root)) {
            return;
        }
        Files.walkFileTree(root, new SimpleFileVisitor<Path>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                if (exc != null) {
                    throw exc;
                }
                Files.delete(dir);
                return FileVisitResult.CONTINUE;
            }
        });
    }
}
