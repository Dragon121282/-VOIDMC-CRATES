package com.voidmc.crates;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.NamespacedKey;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public final class VoidCrates extends JavaPlugin implements Listener, TabExecutor {
    private FileConfiguration crates, keys, data;
    private File cratesFile, keysFile, dataFile;
    private NamespacedKey crateTag, keyTag, guiTag;
    private final Map<UUID, String> renamePending = new HashMap<>();
    private final Map<UUID, String> locationPending = new HashMap<>();
    private final Map<UUID, String> rewardPending = new HashMap<>();

    @Override public void onEnable() {
        saveDefaultConfig();
        crateTag = new NamespacedKey(this, "crate_id");
        keyTag = new NamespacedKey(this, "key_id");
        guiTag = new NamespacedKey(this, "gui_action");
        loadStorage();
        Objects.requireNonNull(getCommand("create")).setExecutor(this);
        Objects.requireNonNull(getCommand("create")).setTabCompleter(this);
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("VoidCrates 1.0.0 enabled - Developed by VOIDMC");
    }

    @Override public void onDisable() { saveStorage(); }

    private void loadStorage() {
        cratesFile = new File(getDataFolder(), "crates.yml");
        keysFile = new File(getDataFolder(), "keys.yml");
        dataFile = new File(getDataFolder(), "data.yml");
        if (!getDataFolder().exists()) getDataFolder().mkdirs();
        createIfMissing(cratesFile, "crates.yml");
        createIfMissing(keysFile, "keys.yml");
        createIfMissing(dataFile, "data.yml");
        crates = YamlConfiguration.loadConfiguration(cratesFile);
        keys = YamlConfiguration.loadConfiguration(keysFile);
        data = YamlConfiguration.loadConfiguration(dataFile);
    }

    private void createIfMissing(File file, String resource) {
        if (!file.exists()) saveResource(resource, false);
    }

    private void saveStorage() {
        saveFile(crates, cratesFile); saveFile(keys, keysFile); saveFile(data, dataFile);
    }
    private void saveFile(FileConfiguration cfg, File file) {
        if (cfg == null || file == null) return;
        try { cfg.save(file); } catch (IOException ex) { getLogger().severe("Could not save " + file.getName() + ": " + ex.getMessage()); }
    }

    private String msg(String path) {
        String prefix = color(getConfig().getString("settings.prefix", "&d&lVOID&5&lCRATES &8»"));
        String body = color(getConfig().getString("messages." + path, "&c" + path));
        return prefix + " " + body;
    }
    private String color(String input) {
        if (input == null) return "";
        String s = input;
        java.util.regex.Pattern gradient = java.util.regex.Pattern.compile("<gradient:(#[0-9a-fA-F]{6}):(#[0-9a-fA-F]{6})>(.*?)</gradient>", java.util.regex.Pattern.CASE_INSENSITIVE);
        java.util.regex.Matcher matcher = gradient.matcher(s);
        StringBuffer out = new StringBuffer();
        while (matcher.find()) {
            String text = matcher.group(3);
            int start = Integer.parseInt(matcher.group(1).substring(1), 16);
            int end = Integer.parseInt(matcher.group(2).substring(1), 16);
            StringBuilder colored = new StringBuilder();
            for (int i = 0; i < text.length(); i++) {
                double t = text.length() <= 1 ? 0 : (double) i / (text.length() - 1);
                int r = (int) (((start >> 16) & 255) * (1-t) + ((end >> 16) & 255) * t);
                int g = (int) (((start >> 8) & 255) * (1-t) + ((end >> 8) & 255) * t);
                int b = (int) ((start & 255) * (1-t) + (end & 255) * t);
                colored.append(hexCode((r << 16) | (g << 8) | b)).append(text.charAt(i));
            }
            matcher.appendReplacement(out, java.util.regex.Matcher.quoteReplacement(colored.toString()));
        }
        matcher.appendTail(out);
        s = out.toString();
        java.util.regex.Matcher hex = java.util.regex.Pattern.compile("&#([A-Fa-f0-9]{6})").matcher(s);
        out = new StringBuffer();
        while (hex.find()) hex.appendReplacement(out, java.util.regex.Matcher.quoteReplacement(hexCode(Integer.parseInt(hex.group(1), 16))));
        hex.appendTail(out);
        return ChatColor.translateAlternateColorCodes('&', out.toString());
    }
    private String hexCode(int rgb) {
        StringBuilder code = new StringBuilder("§x");
        for (char c : String.format("%06X", rgb).toCharArray()) code.append('§').append(c);
        return code.toString();
    }
    private String pretty(String id) { return ChatColor.WHITE + id; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] a) {
        if (a.length == 0 || a[0].equalsIgnoreCase("help")) {
            sender.sendMessage(color("&d&lVOIDCRATES &8- &fCommands"));
            sender.sendMessage(color("&f/create edit &7- Open editor"));
            sender.sendMessage(color("&f/create givecrate <name> <player> <amount>"));
            sender.sendMessage(color("&f/create givekey <name> <player> <amount>"));
            sender.sendMessage(color("&f/create giveallkeyall <name> <amount>"));
            sender.sendMessage(color("&f/create giveallcrateall <name> <amount>"));
            sender.sendMessage(color("&f/create setlocation <crate>"));
            sender.sendMessage(color("&f/create addreward <crate> <weight> &7(hold item)"));
            sender.sendMessage(color("&f/create reload"));
            return true;
        }
        String sub = a[0].toLowerCase(Locale.ROOT);
        if (sub.equals("givecrates")) sub = "givecrate";
        if (sub.equals("givekeys")) sub = "givekey";
        if (sub.equals("edit")) {
            if (!admin(sender)) return true;
            if (!(sender instanceof Player p)) { sender.sendMessage(msg("player-only")); return true; }
            openMain(p); return true;
        }
        if (sub.equals("reload")) {
            if (!admin(sender)) return true;
            reloadConfig(); loadStorage(); sender.sendMessage(msg("reloaded")); return true;
        }
        if (sub.equals("givecrate") || sub.equals("givekey")) {
            if (!admin(sender)) return true;
            if (a.length < 4) { sender.sendMessage(color("&cUsage: /create " + sub + " <name> <player> <amount>")); return true; }
            Player target = Bukkit.getPlayerExact(a[2]); int amount = parseAmount(a[3]);
            if (target == null || amount < 1) { sender.sendMessage(color("&cInvalid player or amount.")); return true; }
            String id = normalize(a[1]);
            if (sub.equals("givecrate") && !crates.contains("crates." + id)) { sender.sendMessage(color("&cCrate not found.")); return true; }
            if (sub.equals("givekey") && !keys.contains("keys." + id)) { sender.sendMessage(color("&cKey not found.")); return true; }
            give(target, sub.equals("givecrate") ? crateItem(id, amount) : keyItem(id, amount), amount,
                    sub.equals("givecrate") ? "crate " + id : "key " + id);
            sender.sendMessage(color("&aGiven " + amount + " " + sub + " to " + target.getName() + "."));
            return true;
        }
        if (sub.equals("giveallkeyall") || sub.equals("giveallcrateall")) {
            if (!admin(sender)) return true;
            if (a.length < 3) { sender.sendMessage(color("&cUsage: /create " + sub + " <name> <amount>")); return true; }
            String id = normalize(a[1]); int amount = parseAmount(a[2]);
            boolean crate = sub.equals("giveallcrateall");
            if (amount < 1 || !(crate ? crates.contains("crates." + id) : keys.contains("keys." + id))) {
                sender.sendMessage(color("&cUnknown item or invalid amount.")); return true;
            }
            int count = 0;
            for (Player p : Bukkit.getOnlinePlayers()) {
                give(p, crate ? crateItem(id, amount) : keyItem(id, amount), amount, (crate ? "crate " : "key ") + id);
                count++;
            }
            sender.sendMessage(color("&aDistributed " + amount + " " + (crate ? "crates" : "keys") + " to " + count + " online players."));
            return true;
        }
        if (sub.equals("setlocation")) {
            if (!admin(sender)) return true;
            if (!(sender instanceof Player p)) { sender.sendMessage(msg("player-only")); return true; }
            if (a.length < 2 || !crates.contains("crates." + normalize(a[1]))) { p.sendMessage(color("&cCrate not found.")); return true; }
            locationPending.put(p.getUniqueId(), normalize(a[1]));
            p.sendMessage(color("&d&lVOIDCRATES &7Right-click the block to set this crate location. Type &c/cancel &7to cancel."));
            return true;
        }
        if (sub.equals("addreward")) {
            if (!admin(sender)) return true;
            if (!(sender instanceof Player p)) { sender.sendMessage(msg("player-only")); return true; }
            if (a.length < 3) { p.sendMessage(color("&cUsage: /create addreward <crate> <weight> (hold reward item)")); return true; }
            String id = normalize(a[1]); int weight = parseAmount(a[2]);
            ItemStack hand = p.getInventory().getItemInMainHand();
            if (!crates.contains("crates." + id) || hand.getType().isAir() || weight < 1) { p.sendMessage(color("&cInvalid crate, item or weight.")); return true; }
            int slot = crates.getConfigurationSection("crates." + id + ".rewards") == null ? 0 : crates.getConfigurationSection("crates." + id + ".rewards").getKeys(false).size();
            crates.set("crates." + id + ".rewards." + slot + ".item", hand.clone());
            crates.set("crates." + id + ".rewards." + slot + ".weight", weight);
            saveStorage(); p.sendMessage(color("&aReward added to " + id + " with weight " + weight + ".")); return true;
        }
        if (sub.equals("list")) {
            sender.sendMessage(color("&dCrates: &f" + String.join(", ", crateIds())));
            sender.sendMessage(color("&dKeys: &f" + String.join(", ", keyIds()))); return true;
        }
        if (sub.equals("info")) {
            if (a.length < 2) { sender.sendMessage(color("&c/create info <crate>")); return true; }
            String id = normalize(a[1]);
            sender.sendMessage(color("&dCrate: &f" + id + " &7| Rewards: &f" + rewardCount(id)));
            return true;
        }
        if (sub.equals("preview")) {
            if (!(sender instanceof Player p)) return true;
            String id = a.length > 1 ? normalize(a[1]) : "";
            if (!crates.contains("crates." + id)) { p.sendMessage(color("&cCrate not found.")); return true; }
            openPreview(p, id); return true;
        }
        if (sub.equals("stats")) {
            if (a.length < 2) { sender.sendMessage(color("&c/create stats <player>")); return true; }
            String uuid = Bukkit.getOfflinePlayer(a[1]).getUniqueId().toString();
            sender.sendMessage(color("&d" + a[1] + " opened &f" + data.getInt("players." + uuid + ".opens") + " &dcrates.")); return true;
        }
        if (sub.equals("top")) {
            sender.sendMessage(color("&d&lVOIDCRATES &7Top players:"));
            ConfigurationSection sec = data.getConfigurationSection("players");
            if (sec != null) sec.getKeys(false).stream()
                .sorted((x,y) -> Integer.compare(data.getInt("players." + y + ".opens"), data.getInt("players." + x + ".opens")))
                .limit(10).forEach(uuid -> sender.sendMessage(color("&f" + Bukkit.getOfflinePlayer(UUID.fromString(uuid)).getName() + " &7- &d" + data.getInt("players." + uuid + ".opens"))));
            return true;
        }
        if (sub.equals("reset")) {
            if (!admin(sender)) return true;
            if (a.length < 2) return true;
            crates.set("crates." + normalize(a[1]) + ".rewards", null); saveStorage();
            sender.sendMessage(color("&aRewards reset for " + a[1])); return true;
        }
        sender.sendMessage(color("&cUnknown subcommand. Use /create help."));
        return true;
    }

    private boolean admin(CommandSender s) {
        if (s.hasPermission("voidcrates.admin")) return true;
        s.sendMessage(msg("no-permission")); return false;
    }
    private int parseAmount(String s) { try { return Math.max(0, Math.min(2304, Integer.parseInt(s))); } catch (Exception e) { return -1; } }
    private String normalize(String s) { return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", ""); }
    private List<String> crateIds() { ConfigurationSection s = crates.getConfigurationSection("crates"); return s == null ? new ArrayList<>() : new ArrayList<>(s.getKeys(false)); }
    private List<String> keyIds() { ConfigurationSection s = keys.getConfigurationSection("keys"); return s == null ? new ArrayList<>() : new ArrayList<>(s.getKeys(false)); }
    private int rewardCount(String id) { ConfigurationSection s = crates.getConfigurationSection("crates." + id + ".rewards"); return s == null ? 0 : s.getKeys(false).size(); }

    private ItemStack named(Material mat, String name, String lore) {
        ItemStack it = new ItemStack(mat); ItemMeta m = it.getItemMeta();
        m.setDisplayName(color(name)); if (lore != null) m.setLore(Arrays.asList(color(lore).split("\\n")));
        it.setItemMeta(m); return it;
    }
    private ItemStack crateItem(String id, int amount) {
        Material mat = Material.matchMaterial(crates.getString("crates." + id + ".material", "CHEST"));
        ItemStack it = new ItemStack(mat == null ? Material.CHEST : mat, Math.max(1, Math.min(64, amount)));
        ItemMeta m = it.getItemMeta(); m.setDisplayName(color(crates.getString("crates." + id + ".display", "&d" + id + " Crate")));
        m.setLore(List.of(color("&7VoidCrates"), color("&8ID: " + id)));
        m.getPersistentDataContainer().set(crateTag, PersistentDataType.STRING, id); it.setItemMeta(m); return it;
    }
    private ItemStack keyItem(String id, int amount) {
        Material mat = Material.matchMaterial(keys.getString("keys." + id + ".material", "TRIPWIRE_HOOK"));
        ItemStack it = new ItemStack(mat == null ? Material.TRIPWIRE_HOOK : mat, Math.max(1, Math.min(64, amount)));
        ItemMeta m = it.getItemMeta(); m.setDisplayName(color(keys.getString("keys." + id + ".display", "&d" + id + " Key")));
        m.setLore(List.of(color("&7VoidCrates Key"), color("&8ID: " + id)));
        m.getPersistentDataContainer().set(keyTag, PersistentDataType.STRING, id); it.setItemMeta(m); return it;
    }
    private void give(Player p, ItemStack stack, int requested, String label) {
        int remaining = requested;
        while (remaining > 0) {
            ItemStack part = stack.clone();
            int amount = Math.min(part.getMaxStackSize(), remaining);
            part.setAmount(amount);
            Map<Integer, ItemStack> overflow = p.getInventory().addItem(part);
            overflow.values().forEach(item -> {
                if (getConfig().getBoolean("distribution.drop-overflow-items", true)) p.getWorld().dropItemNaturally(p.getLocation(), item);
            });
            remaining -= amount;
        }
        if (getConfig().getBoolean("distribution.title-enabled", true)) {
            String title = color("&d&lVOIDMC");
            String subtitle = color("&f+" + requested + " " + label.toUpperCase(Locale.ROOT));
            int ticks = getConfig().getInt("distribution.title-duration-ticks", 60);
            p.sendTitle(title, subtitle, 0, ticks, 0);
        }
        p.sendMessage(color("&d&lVOIDCRATES &8» &fYou received " + requested + " " + label + "!"));
    }

    private void openMain(Player p) {
        Inventory inv = Bukkit.createInventory(null, 54, color(getConfig().getString("gui.main-title", "&5&lVOIDCRATES EDITOR")));
        inv.setItem(20, tagged(named(Material.LIME_STAINED_GLASS_PANE, "&2&l+ ᴀᴅᴅ ᴄʀᴇᴀᴛᴇ", "&7Create a new crate"), "add_crate"));
        inv.setItem(24, tagged(named(Material.PINK_STAINED_GLASS_PANE, "&c&l- ᴅᴇʟᴇᴛᴇ ᴄʀᴇᴀᴛᴇ", "&7Choose a crate to delete"), "delete_crate"));
        inv.setItem(29, tagged(named(Material.TRIPWIRE_HOOK, "&e&l+ ᴀᴅᴅ ᴋᴇʏ", "&7Create a new key"), "add_key"));
        inv.setItem(33, tagged(named(Material.BARRIER, "&c&l- ᴅᴇʟᴇᴛᴇ ᴋᴇʏ", "&7Choose a key to delete"), "delete_key"));
        int slot = 0;
        for (String id : crateIds()) {
            if (slot >= 18) break;
            inv.setItem(slot++, tagged(crateItem(id, 1), "edit_crate:" + id));
        }
        slot = 36;
        for (String id : keyIds()) {
            if (slot >= 54) break;
            inv.setItem(slot++, tagged(keyItem(id, 1), "edit_key:" + id));
        }
        p.openInventory(inv);
    }

    private ItemStack tagged(ItemStack item, String action) {
        ItemMeta m = item.getItemMeta(); m.getPersistentDataContainer().set(guiTag, PersistentDataType.STRING, action); item.setItemMeta(m); return item;
    }
    private void openMaterialPicker(Player p, boolean forKey) {
        Inventory inv = Bukkit.createInventory(null, 54, color(forKey ? "&5&lCHOOSE KEY ITEM" : "&5&lCHOOSE CRATE ITEM"));
        Material[] mats = forKey
            ? new Material[]{Material.TRIPWIRE_HOOK, Material.TRIPWIRE, Material.AMETHYST_SHARD, Material.ECHO_SHARD, Material.NETHER_STAR, Material.HEART_OF_THE_SEA, Material.PRISMARINE_SHARD, Material.GOLD_NUGGET, Material.DIAMOND, Material.EMERALD, Material.BLAZE_ROD, Material.PHANTOM_MEMBRANE, Material.NAUTILUS_SHELL, Material.FIREWORK_STAR, Material.ENCHANTED_BOOK}
            : new Material[]{Material.CHEST, Material.TRAPPED_CHEST, Material.ENDER_CHEST, Material.BARREL, Material.SHULKER_BOX, Material.WHITE_SHULKER_BOX, Material.PURPLE_SHULKER_BOX, Material.BLACK_SHULKER_BOX, Material.CHEST_MINECART, Material.DROPPER, Material.DISPENSER, Material.BUNDLE};
        int slot = 0;
        for (Material mat : mats) inv.setItem(slot++, tagged(named(mat, "&d" + mat.name().replace('_',' '), "&7Click to select"), "select:" + (forKey ? "key:" : "crate:") + mat.name()));
        p.openInventory(inv);
    }

    private void openKeyPicker(Player p, String crateId) {
        Inventory inv = Bukkit.createInventory(null, 54, color("&5&lLINK KEY: " + crateId));
        int slot = 0;
        for (String id : keyIds()) {
            if (slot >= 45) break;
            inv.setItem(slot++, tagged(keyItem(id, 1), "choose_key:" + crateId + ":" + id));
        }
        p.openInventory(inv);
    }

    private void openDelete(Player p, boolean key) {
        Inventory inv = Bukkit.createInventory(null, 54, color(key ? "&4&lDELETE KEY" : "&4&lDELETE CRATE"));
        List<String> ids = key ? keyIds() : crateIds(); int slot = 0;
        for (String id : ids) if (slot < 45) inv.setItem(slot++, tagged(key ? keyItem(id,1) : crateItem(id,1), "confirm_delete:" + (key ? "key:" : "crate:") + id));
        p.openInventory(inv);
    }
    private void openConfirm(Player p, String type, String id) {
        Inventory inv = Bukkit.createInventory(null, 27, color("&4&lDELETE " + id.toUpperCase(Locale.ROOT)));
        inv.setItem(11, tagged(named(Material.LIME_CONCRETE, "&a&lSAVE", "&7Confirm deletion"), "do_delete:" + type + ":" + id));
        inv.setItem(15, tagged(named(Material.RED_CONCRETE, "&c&lCANCEL", "&7Go back"), "cancel_delete"));
        p.openInventory(inv);
    }
    private void openCrateEditor(Player p, String id) {
        Inventory inv = Bukkit.createInventory(null, 27, color("&5&lCRATE: " + id));
        inv.setItem(10, tagged(named(Material.NAME_TAG, "&e&lRENAME", "&7Rename this crate"), "rename:crate:" + id));
        inv.setItem(12, tagged(named(Material.TRIPWIRE_HOOK, "&d&lLINK KEY", "&7Choose an existing key for this crate"), "link_key:" + id));
        inv.setItem(14, tagged(named(Material.CHEST, "&b&lADD REWARD", "&7Hold an item and use /create addreward " + id + " <weight>"), "reward_help:" + id));
        inv.setItem(16, tagged(named(Material.COMPASS, "&a&lSET LOCATION", "&7Use /create setlocation " + id), "location_help:" + id));
        inv.setItem(22, tagged(named(Material.BOOK, "&f&lINFO", "&7Rewards: " + rewardCount(id)), "info:" + id));
        p.openInventory(inv);
    }
    private void openKeyEditor(Player p, String id) {
        Inventory inv = Bukkit.createInventory(null, 27, color("&5&lKEY: " + id));
        inv.setItem(13, tagged(named(Material.NAME_TAG, "&e&lRENAME", "&7Rename this key"), "rename:key:" + id));
        p.openInventory(inv);
    }
    private void openPreview(Player p, String id) {
        Inventory inv = Bukkit.createInventory(null, 27, color("&5&lPREVIEW: " + id));
        ConfigurationSection s = crates.getConfigurationSection("crates." + id + ".rewards");
        if (s != null) for (String k : s.getKeys(false)) {
            ItemStack it = s.getItemStack(k + ".item"); if (it != null) inv.addItem(it.clone());
        }
        p.openInventory(inv);
    }

    @EventHandler public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        String title = ChatColor.stripColor(e.getView().getTitle());
        if (title == null || !title.toUpperCase(Locale.ROOT).contains("VOIDCRATES") &&
            !title.toUpperCase(Locale.ROOT).contains("CRATE EDITOR") &&
            !title.toUpperCase(Locale.ROOT).contains("CHOOSE KEY ITEM") &&
            !title.toUpperCase(Locale.ROOT).contains("CHOOSE CRATE ITEM") &&
            !title.toUpperCase(Locale.ROOT).contains("DELETE ") &&
            !title.toUpperCase(Locale.ROOT).contains("CRATE:") &&
            !title.toUpperCase(Locale.ROOT).contains("KEY:") &&
            !title.toUpperCase(Locale.ROOT).contains("PREVIEW:")) return;
        e.setCancelled(true);
        if (e.getClickedInventory() == null || e.getClickedInventory() != e.getView().getTopInventory()) return;
        ItemStack clicked = e.getCurrentItem(); if (clicked == null || !clicked.hasItemMeta()) return;
        String action = clicked.getItemMeta().getPersistentDataContainer().get(guiTag, PersistentDataType.STRING);
        if (action == null) return;
        if (action.equals("add_crate")) { openMaterialPicker(p, false); return; }
        if (action.equals("add_key")) { openMaterialPicker(p, true); return; }
        if (action.startsWith("edit_key:")) { openKeyEditor(p, action.substring(9)); return; }
        if (action.startsWith("link_key:")) { openKeyPicker(p, action.substring(9)); return; }
        if (action.startsWith("choose_key:")) {
            String[] b = action.split(":");
            crates.set("crates." + b[1] + ".key", b[2]); saveStorage();
            p.sendMessage(color("&aKey &f" + b[2] + " &alinked to crate &f" + b[1] + "&a."));
            openCrateEditor(p, b[1]); return;
        }
        if (action.equals("delete_crate")) { openDelete(p, false); return; }
        if (action.equals("delete_key")) { openDelete(p, true); return; }
        if (action.startsWith("edit_crate:")) { openCrateEditor(p, action.substring(11)); return; }
        if (action.startsWith("select:")) {
            String[] bits = action.split(":"); boolean key = bits[1].equals("key"); String material = bits[2];
            String id = key ? "key_" + material.toLowerCase(Locale.ROOT) : "crate_" + material.toLowerCase(Locale.ROOT);
            if (key) {
                if (keys.contains("keys." + id)) { p.sendMessage(color("&cThis key already exists.")); openMain(p); return; }
                keys.set("keys." + id + ".material", material); keys.set("keys." + id + ".display", "&d" + id);
                saveStorage(); p.sendMessage(color("&aKey created. Use /create edit and click it to rename."));
            } else {
                if (crates.contains("crates." + id)) { p.sendMessage(color("&cThis crate already exists.")); openMain(p); return; }
                crates.set("crates." + id + ".material", material); crates.set("crates." + id + ".display", "&d" + id);
                crates.set("crates." + id + ".rewards", new LinkedHashMap<>()); saveStorage();
                p.sendMessage(color("&aCrate created. Use /create edit and click it to edit."));
            }
            openMain(p); return;
        }
        if (action.startsWith("confirm_delete:")) {
            String[] b = action.split(":"); openConfirm(p, b[1], b[2]); return;
        }
        if (action.startsWith("do_delete:")) {
            String[] b = action.split(":");
            if (b[1].equals("key")) keys.set("keys." + b[2], null); else crates.set("crates." + b[2], null);
            saveStorage(); p.sendMessage(color("&aDeleted " + b[2])); openMain(p); return;
        }
        if (action.equals("cancel_delete")) { openMain(p); return; }
        if (action.startsWith("rename:")) {
            String[] b = action.split(":"); renamePending.put(p.getUniqueId(), b[1] + ":" + b[2]);
            p.closeInventory(); p.sendMessage(color("&eType the new display name in chat. Use &c/cancel &eto stop."));
        }
    }

    @EventHandler public void onChat(AsyncPlayerChatEvent e) {
        Player p = e.getPlayer(); String pending = renamePending.remove(p.getUniqueId());
        if (pending == null) return;
        e.setCancelled(true);
        String input = e.getMessage();
        Bukkit.getScheduler().runTask(this, () -> {
            if (input.equalsIgnoreCase("/cancel")) { p.sendMessage(color("&cRename cancelled.")); return; }
            String[] b = pending.split(":"); String path = (b[0].equals("key") ? "keys.keys." : "crates.crates.") + b[1] + ".display";
            if (b[0].equals("key")) keys.set(path, input); else crates.set(path, input);
            saveStorage(); p.sendMessage(color("&aName updated: " + input));
        });
    }

    @EventHandler public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getClickedBlock() == null) return;
        Player p = e.getPlayer(); Block block = e.getClickedBlock();
        String locKey = locationKey(block.getLocation());
        if (locationPending.containsKey(p.getUniqueId())) {
            e.setCancelled(true); String id = locationPending.remove(p.getUniqueId());
            data.set("locations." + locKey, id); saveStorage();
            p.sendMessage(color("&aCrate location set for &f" + id)); return;
        }
        String id = data.getString("locations." + locKey);
        if (id == null || !crates.contains("crates." + id)) return;
        e.setCancelled(true);
        if (!p.hasPermission("voidcrates.use")) { p.sendMessage(msg("no-permission")); return; }
        openCrate(p, id);
    }

    private String locationKey(Location l) {
        return l.getWorld().getName() + "," + l.getBlockX() + "," + l.getBlockY() + "," + l.getBlockZ();
    }
    private void openCrate(Player p, String id) {
        String required = crates.getString("crates." + id + ".key", "");
        if (required.isBlank()) { p.sendMessage(color("&cNo key is linked to this crate yet. Configure crates.yml or link a key in a future editor update.")); return; }
        int slot = -1;
        for (int i = 0; i < p.getInventory().getSize(); i++) {
            ItemStack it = p.getInventory().getItem(i); if (it == null || !it.hasItemMeta()) continue;
            String keyId = it.getItemMeta().getPersistentDataContainer().get(keyTag, PersistentDataType.STRING);
            if (required.equals(keyId)) { slot = i; break; }
        }
        if (slot < 0) { p.sendMessage(msg("no-key")); return; }
        List<ItemStack> rewards = new ArrayList<>(); List<Integer> weights = new ArrayList<>();
        ConfigurationSection s = crates.getConfigurationSection("crates." + id + ".rewards");
        if (s != null) for (String k : s.getKeys(false)) {
            ItemStack item = s.getItemStack(k + ".item"); int w = s.getInt(k + ".weight", 1);
            if (item != null && w > 0) { rewards.add(item); weights.add(w); }
        }
        if (rewards.isEmpty()) { p.sendMessage(msg("no-rewards")); return; }
        if (getConfig().getBoolean("opening.consume-key", true)) {
            ItemStack key = p.getInventory().getItem(slot);
            if (key.getAmount() <= 1) p.getInventory().setItem(slot, null); else key.setAmount(key.getAmount()-1);
        }
        int total = weights.stream().mapToInt(Integer::intValue).sum(); int roll = ThreadLocalRandom.current().nextInt(total);
        int chosen = 0;
        for (int i=0; i<weights.size(); i++) { roll -= weights.get(i); if (roll < 0) { chosen=i; break; } }
        ItemStack reward = rewards.get(chosen).clone();
        Map<Integer, ItemStack> overflow = p.getInventory().addItem(reward);
        overflow.values().forEach(it -> p.getWorld().dropItemNaturally(p.getLocation(), it));
        data.set("players." + p.getUniqueId() + ".name", p.getName());
        data.set("players." + p.getUniqueId() + ".opens", data.getInt("players." + p.getUniqueId() + ".opens") + 1);
        saveStorage();
        p.sendTitle(color("&d&lVOIDCRATES"), color("&fYou won " + reward.getType().name()), 5, 40, 10);
        if (getConfig().getBoolean("opening.broadcast-rare-rewards", true) && weights.get(chosen) <= getConfig().getInt("opening.rare-reward-weight", 5))
            Bukkit.broadcastMessage(color("&d&lVOIDCRATES &8» &f" + p.getName() + " &7won a rare reward from &d" + id + "&7!"));
    }

    @Override public List<String> onTabComplete(CommandSender s, Command c, String a, String[] args) {
        if (args.length == 1) return Arrays.asList("edit","help","reload","givecrate","givekey","giveallkeyall","giveallcrateall","setlocation","addreward","list","info","preview","stats","top","reset");
        if (args.length == 2 && Arrays.asList("givecrate","givekey","giveallkeyall","giveallcrateall","setlocation","addreward","info","preview","reset").contains(args[0].toLowerCase(Locale.ROOT)))
            return args[0].toLowerCase(Locale.ROOT).contains("key") ? keyIds() : crateIds();
        return Collections.emptyList();
    }
}
