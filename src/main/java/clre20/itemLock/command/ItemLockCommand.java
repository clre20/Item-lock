package clre20.itemLock.command;

import clre20.itemLock.ItemLock;
import clre20.itemLock.config.Messages;
import clre20.itemLock.gui.TemplateListGui;
import clre20.itemLock.gui.TemplateSettingsGui;
import clre20.itemLock.config.YamlUpdater;
import clre20.itemLock.model.ItemTemplate;
import clre20.itemLock.security.ContainerWhitelist;
import clre20.itemLock.template.TemplateManager;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * /itemlock 指令與 Tab 補全。每個子指令有自己的權限；說明與補全只列出有權限的項目。
 */
public final class ItemLockCommand implements TabExecutor {

    private record Sub(String name, String permission, String usage) {}

    private static final List<Sub> SUBS = List.of(
            new Sub("help", Perm.HELP, "/itemlock help"),
            new Sub("gui", Perm.LIST, "/itemlock gui"),
            new Sub("list", Perm.LIST, "/itemlock list"),
            new Sub("edit", Perm.EDIT, "/itemlock edit <名稱>"),
            new Sub("add", Perm.ADD, "/itemlock add <名稱> [-f]"),
            new Sub("remove", Perm.REMOVE, "/itemlock remove <名稱>"),
            new Sub("check", Perm.CHECK, "/itemlock check"),
            new Sub("whitelist", Perm.WHITELIST, "/itemlock whitelist <storage|interact> [add|remove] [方塊|#標籤]"),
            new Sub("reload", Perm.RELOAD, "/itemlock reload"),
            new Sub("version", Perm.VERSION, "/itemlock version")
    );

    private final ItemLock plugin;

    public ItemLockCommand(ItemLock plugin) {
        this.plugin = plugin;
    }

    private Messages msg() {
        return plugin.getMessages();
    }

    private TemplateManager templates() {
        return plugin.getTemplateManager();
    }

    private static Sub find(String name) {
        for (Sub s : SUBS) {
            if (s.name().equals(name)) {
                return s;
            }
        }
        return null;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        String name = args.length == 0 ? "help" : args[0].toLowerCase(Locale.ROOT);
        if (name.equals("delete")) {
            name = "remove";
        }
        Sub sub = find(name);
        if (sub == null) {
            msg().send(sender, "command.unknown", "label", label);
            return true;
        }
        if (!sender.hasPermission(sub.permission())) {
            msg().send(sender, "command.no-permission");
            return true;
        }
        switch (sub.name()) {
            case "help" -> help(sender);
            case "gui", "list" -> list(sender);
            case "edit" -> edit(sender, args);
            case "add" -> add(sender, args);
            case "remove" -> remove(sender, args);
            case "check" -> check(sender);
            case "whitelist" -> whitelist(sender, args);
            case "reload" -> reload(sender);
            case "version" -> plugin.getUpdateChecker().reply(sender);
            default -> { }
        }
        return true;
    }

    private void help(CommandSender sender) {
        msg().sendPlain(sender, "command.help-header", "version", plugin.getUpdateChecker().getCurrent());
        for (Sub s : SUBS) {
            if (sender.hasPermission(s.permission())) {
                msg().sendPlain(sender, "command.help-line", "usage", s.usage(), "desc", msg().raw("command.help." + s.name()));
            }
        }
    }

    private void list(CommandSender sender) {
        if (sender instanceof Player player) {
            new TemplateListGui(plugin, 0).open(player);
            return;
        }
        List<ItemTemplate> all = new ArrayList<>(templates().getAll());
        if (all.isEmpty()) {
            msg().send(sender, "command.list-empty");
            return;
        }
        all.sort(Comparator.comparing(ItemTemplate::getId, String.CASE_INSENSITIVE_ORDER));
        msg().send(sender, "command.list-header", "count", all.size());
        for (ItemTemplate t : all) {
            msg().sendPlain(sender, "command.list-item", "id", t.getId(), "material", t.getMaterial().name());
        }
    }

    private void edit(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            msg().send(sender, "command.player-only");
            return;
        }
        if (args.length < 2) {
            msg().send(sender, "command.usage", "usage", "/itemlock edit <名稱>");
            return;
        }
        String id = args[1];
        if (!templates().hasTemplate(id)) {
            msg().send(sender, "command.not-found", "id", id);
            return;
        }
        new TemplateSettingsGui(plugin, id, 0).open(player);
    }

    private void add(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            msg().send(sender, "command.player-only");
            return;
        }
        if (args.length < 2) {
            msg().send(sender, "command.usage", "usage", "/itemlock add <名稱> [-f]");
            return;
        }
        String id = args[1];
        if (!templates().isValidNewId(id)) {
            msg().send(sender, "command.invalid-id");
            return;
        }
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType().isAir()) {
            msg().send(sender, "command.hand-empty");
            return;
        }
        boolean exists = templates().hasTemplate(id);
        boolean force = args.length >= 3 && (args[2].equalsIgnoreCase("-f") || args[2].equalsIgnoreCase("--force"));
        if (exists && !force) {
            msg().send(sender, "command.add-exists", "id", id);
            return;
        }
        try {
            templates().saveTemplate(id, hand);
        } catch (RuntimeException e) {
            plugin.getLogger().warning("儲存樣本失敗 " + id + "：" + e);
            msg().send(sender, "command.save-failed");
            return;
        }
        msg().send(sender, exists ? "command.add-overwrite" : "command.add-success", "id", id);
    }

    private void remove(CommandSender sender, String[] args) {
        if (args.length < 2) {
            msg().send(sender, "command.usage", "usage", "/itemlock remove <名稱>");
            return;
        }
        String id = args[1];
        if (templates().removeTemplate(id)) {
            msg().send(sender, "command.remove-success", "id", id);
        } else {
            msg().send(sender, "command.not-found", "id", id);
        }
    }

    private void check(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            msg().send(sender, "command.player-only");
            return;
        }
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType().isAir()) {
            msg().send(sender, "command.hand-empty");
            return;
        }
        ItemTemplate t = plugin.getItemMatcher().find(hand);
        if (t != null) {
            msg().send(sender, "command.check-protected", "id", t.getId());
        } else {
            msg().send(sender, "command.check-not-protected");
        }
    }

    private static final List<String> WHITELIST_LISTS = List.of("storage", "interact");

    private static String whitelistPath(String list) {
        return list.equalsIgnoreCase("storage") ? "whitelist.storage-blocks" : "whitelist.interact-blocks";
    }

    /**
     * /itemlock whitelist &lt;storage|interact&gt; [add|remove] [方塊|#標籤]。
     * 不加動作時列出清單；add／remove 不加方塊時用準心指著的方塊。改完直接寫回 config.yml 並套用。
     */
    private void whitelist(CommandSender sender, String[] args) {
        Sub sub = find("whitelist");
        if (args.length < 2 || !WHITELIST_LISTS.contains(args[1].toLowerCase(Locale.ROOT))) {
            msg().send(sender, "command.usage", "usage", sub.usage());
            return;
        }
        String list = args[1].toLowerCase(Locale.ROOT);
        String path = whitelistPath(list);
        String listName = msg().raw("command.whitelist-" + list);
        List<String> current = list.equals("storage")
                ? plugin.getPluginConfig().getWhitelistStorage() : plugin.getPluginConfig().getWhitelistInteract();
        if (args.length == 2) {
            msg().send(sender, "command.whitelist-header", "list", listName, "count", current.size(),
                    "entries", String.join(", ", current));
            return;
        }
        String action = args[2].toLowerCase(Locale.ROOT);
        if ((!action.equals("add") && !action.equals("remove")) || args.length > 4) {
            msg().send(sender, "command.usage", "usage", sub.usage());
            return;
        }
        String entry;
        if (args.length == 4) {
            entry = args[3];
        } else if (sender instanceof Player player) {
            Block target = player.getTargetBlockExact(6);
            if (target == null || target.getType().isAir()) {
                msg().send(sender, "command.whitelist-no-target");
                return;
            }
            entry = target.getType().getKey().getKey();
        } else {
            msg().send(sender, "command.whitelist-no-target");
            return;
        }
        String norm = ContainerWhitelist.normalize(entry);
        if (norm.length() > 64) {
            norm = norm.substring(0, 64);
        }
        List<String> entries = new ArrayList<>(current);
        if (action.equals("add")) {
            if (ContainerWhitelist.resolve(norm) == null) {
                msg().send(sender, "command.whitelist-invalid", "entry", norm);
                return;
            }
            if (entries.contains(norm)) {
                msg().send(sender, "command.whitelist-exists", "entry", norm, "list", listName);
                return;
            }
            entries.add(norm);
        } else if (!entries.remove(norm)) {
            msg().send(sender, "command.whitelist-missing", "entry", norm, "list", listName);
            return;
        }
        String value = norm;
        File file = new File(plugin.getDataFolder(), "config.yml");
        // 讀寫 config.yml 在背景執行，完成後回主執行緒套用
        org.bukkit.Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            boolean ok;
            try {
                YamlConfiguration yaml = new YamlConfiguration();
                yaml.load(file);
                yaml.set(path, entries);
                YamlUpdater.writeAtomic(file.toPath(), yaml.saveToString());
                ok = true;
            } catch (IOException | InvalidConfigurationException e) {
                plugin.getLogger().warning("config.yml: " + e.getMessage());
                ok = false;
            }
            boolean saved = ok;
            org.bukkit.Bukkit.getScheduler().runTask(plugin, () -> {
                if (!saved) {
                    msg().send(sender, "command.save-failed");
                    return;
                }
                plugin.getPluginConfig().load();
                msg().send(sender, action.equals("add") ? "command.whitelist-added" : "command.whitelist-removed",
                        "entry", value, "list", listName);
            });
        });
    }

    private void reload(CommandSender sender) {
        int count = plugin.reloadAll();
        msg().send(sender, "command.reload", "count", count);
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            for (Sub s : SUBS) {
                if (s.name().startsWith(prefix) && sender.hasPermission(s.permission())) {
                    out.add(s.name());
                }
            }
            return out;
        }
        String name = args[0].toLowerCase(Locale.ROOT);
        if (name.equals("delete")) {
            name = "remove";
        }
        Sub sub = find(name);
        if (sub == null || !sender.hasPermission(sub.permission())) {
            return out;
        }
        if (args.length == 2) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            switch (sub.name()) {
                case "edit", "remove" -> {
                    for (String id : templates().getIds()) {
                        if (id.toLowerCase(Locale.ROOT).startsWith(prefix)) {
                            out.add(id);
                        }
                    }
                    out.sort(String.CASE_INSENSITIVE_ORDER);
                }
                case "whitelist" -> {
                    for (String l : WHITELIST_LISTS) {
                        if (l.startsWith(prefix)) {
                            out.add(l);
                        }
                    }
                }
                case "add" -> {
                    if (sender instanceof Player player) {
                        ItemStack hand = player.getInventory().getItemInMainHand();
                        if (!hand.getType().isAir()) {
                            String suggestion = hand.getType().name().toLowerCase(Locale.ROOT);
                            if (suggestion.startsWith(prefix)) {
                                out.add(suggestion);
                            }
                        }
                    }
                }
                default -> { }
            }
        } else if (sub.name().equals("whitelist") && args.length == 3) {
            for (String a : List.of("add", "remove")) {
                if (a.startsWith(args[2].toLowerCase(Locale.ROOT))) {
                    out.add(a);
                }
            }
        } else if (sub.name().equals("whitelist") && args.length == 4) {
            whitelistTab(sender, args, out);
        } else if (args.length == 3 && sub.name().equals("add") && templates().hasTemplate(args[1])
                && "-f".startsWith(args[2].toLowerCase(Locale.ROOT))) {
            out.add("-f");
        }
        return out;
    }

    /** whitelist 第 4 個參數：remove 列出目前項目；add 列出準心方塊、常見標籤與符合的方塊 ID（最多 30 個）。 */
    private void whitelistTab(CommandSender sender, String[] args, List<String> out) {
        String prefix = args[3].toLowerCase(Locale.ROOT);
        if (args[2].equalsIgnoreCase("remove")) {
            List<String> current = args[1].equalsIgnoreCase("storage")
                    ? plugin.getPluginConfig().getWhitelistStorage() : plugin.getPluginConfig().getWhitelistInteract();
            for (String e : current) {
                if (e.startsWith(prefix)) {
                    out.add(e);
                }
            }
            return;
        }
        if (!args[2].equalsIgnoreCase("add")) {
            return;
        }
        if (sender instanceof Player player) {
            Block target = player.getTargetBlockExact(6);
            if (target != null && !target.getType().isAir()) {
                String id = target.getType().getKey().getKey();
                if (id.startsWith(prefix)) {
                    out.add(id);
                }
            }
        }
        if (prefix.startsWith("#")) {
            for (String tag : List.of("#shulker_boxes", "#doors", "#trapdoors", "#fence_gates", "#buttons",
                    "#pressure_plates", "#beds", "#all_signs")) {
                if (tag.startsWith(prefix) && !out.contains(tag)) {
                    out.add(tag);
                }
            }
            return;
        }
        for (Material m : Material.values()) {
            if (out.size() >= 30) {
                break;
            }
            if (m.isBlock() && !m.isLegacy() && !m.isAir()) {
                String id = m.getKey().getKey();
                if (id.startsWith(prefix) && !out.contains(id)) {
                    out.add(id);
                }
            }
        }
    }
}
