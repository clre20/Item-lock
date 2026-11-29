package clre20.itemLock.security;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.DoubleChest;
import org.bukkit.block.ShulkerBox;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 方塊白名單（config.yml 的 whitelist，可用 /itemlock whitelist 在遊戲內修改）：
 * <ul>
 *   <li>storage-blocks：可以放入受保護物品的容器方塊（預設箱子、陷阱箱、木桶、末影箱、潛影盒）</li>
 *   <li>interact-blocks：開啟「禁止右鍵機器」時，手持受保護物品仍可右鍵切換的方塊（預設門、活板門、柵欄門、按鈕、拉桿）</li>
 * </ul>
 * 玩家背包一律算純儲存。取 holder 一律用 {@code getHolder(false)}，不建立方塊快照。
 */
public final class ContainerWhitelist {

    public static final List<String> DEFAULT_STORAGE = List.of(
            "chest", "trapped_chest", "barrel", "ender_chest", "#shulker_boxes");
    public static final List<String> DEFAULT_INTERACT = List.of(
            "#doors", "#trapdoors", "#fence_gates", "#buttons", "lever");

    private static volatile Set<Material> storage = parse(DEFAULT_STORAGE, new ArrayList<>());
    private static volatile Set<Material> interact = parse(DEFAULT_INTERACT, new ArrayList<>());

    private ContainerWhitelist() {}

    /**
     * 套用設定。
     *
     * @return 無效的項目（找不到的方塊或標籤）
     */
    public static List<String> configure(List<String> storageList, List<String> interactList) {
        List<String> invalid = new ArrayList<>();
        Set<Material> s = parse(storageList, invalid);
        Set<Material> i = parse(interactList, invalid);
        storage = s;
        interact = i;
        return invalid;
    }

    private static Set<Material> parse(List<String> entries, List<String> invalid) {
        Set<Material> out = EnumSet.noneOf(Material.class);
        for (String e : entries) {
            Set<Material> m = resolve(e);
            if (m == null) {
                invalid.add(e);
            } else {
                out.addAll(m);
            }
        }
        return out;
    }

    /** 把「方塊 ID」或「#方塊標籤」轉成方塊；無效回傳 null。 */
    public static Set<Material> resolve(String entry) {
        if (entry == null) {
            return null;
        }
        String e = entry.trim().toLowerCase(Locale.ROOT);
        if (e.isEmpty() || e.length() > 64) {
            return null;
        }
        if (e.startsWith("#")) {
            NamespacedKey key = NamespacedKey.fromString(e.substring(1));
            Tag<Material> tag = key == null ? null : Bukkit.getTag(Tag.REGISTRY_BLOCKS, key, Material.class);
            if (tag == null) {
                return null;
            }
            Set<Material> out = EnumSet.noneOf(Material.class);
            out.addAll(tag.getValues());
            return out;
        }
        Material m = Material.matchMaterial(e);
        return m == null || !m.isBlock() || m.isAir() ? null : EnumSet.of(m);
    }

    /** 設定檔中的寫法（小寫；標籤保留 #）。 */
    public static String normalize(String entry) {
        String e = entry.trim().toLowerCase(Locale.ROOT);
        if (e.startsWith("#")) {
            return e.startsWith("#minecraft:") ? "#" + e.substring("#minecraft:".length()) : e;
        }
        return e.startsWith("minecraft:") ? e.substring("minecraft:".length()) : e;
    }

    public static boolean isPureStorage(Inventory inventory) {
        return isPureStorage(inventory, false);
    }

    public static boolean isPureStorage(Inventory inventory, boolean allowVirtualShulkerBox) {
        if (inventory == null) {
            return false;
        }
        InventoryType type = inventory.getType();
        switch (type) {
            case PLAYER -> {
                return true;
            }
            case ENDER_CHEST -> {
                return storage.contains(Material.ENDER_CHEST);
            }
            case SHULKER_BOX -> {
                InventoryHolder holder = inventory.getHolder(false);
                if (holder instanceof ShulkerBox box) {
                    return storage.contains(box.getType());
                }
                return allowVirtualShulkerBox && !(holder instanceof BlockState) && inventory.getLocation() == null;
            }
            default -> {
                InventoryHolder holder = inventory.getHolder(false);
                if (holder instanceof BlockState state) {
                    return storage.contains(state.getType());
                }
                if (holder instanceof DoubleChest chest) {
                    return chest.getLeftSide(false) instanceof BlockState left && storage.contains(left.getType());
                }
                return false;
            }
        }
    }

    /** 沒有方塊的潛影盒介面（手持／隨身開啟）。 */
    public static boolean isVirtualShulkerBox(Inventory inventory) {
        return inventory != null
                && inventory.getType() == InventoryType.SHULKER_BOX
                && !(inventory.getHolder(false) instanceof BlockState)
                && inventory.getLocation() == null;
    }

    /** 右鍵世界方塊時，是否為純儲存容器方塊。 */
    public static boolean isPureStorageBlock(Block block) {
        return block != null && storage.contains(block.getType());
    }

    /** 右鍵只切換狀態的方塊（白名單 interact-blocks）。 */
    public static boolean isSimpleInteractableBlock(Block block) {
        return block != null && interact.contains(block.getType());
    }
}
