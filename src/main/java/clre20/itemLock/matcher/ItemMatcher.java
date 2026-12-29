package clre20.itemLock.matcher;

import clre20.itemLock.config.PluginConfig;
import clre20.itemLock.model.ItemTemplate;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.MapMeta;
import org.bukkit.inventory.meta.Repairable;
import org.bukkit.persistence.PersistentDataContainer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 物品比對。
 * <p>
 * 效能重點：樣本依材質建索引，材質沒有樣本的物品（絕大多數）只做一次 EnumMap 查詢就返回，
 * 不讀 ItemMeta、不建立任何物件。樣本本身預先正規化並記下名稱、Lore 等特徵，比對時不再複製樣本。
 * <p>
 * 比對規則：耐久消耗與修復成本不計；ItemSkin 的外觀（itemskin: 命名空間的 item_model 與 PDC 標籤）不計；
 * 設定 ignore-mythicmobs-type 時 MythicMobs 的物品標記（mythicmobs:type）不計；
 * 設定 ignore-unbreakable 時「無法破壞」不計；已繪製地圖比對 map_id；樣本設定「忽略附魔」時附魔與附魔書的附魔不計；
 * 樣本設定「允許鍛造台」時，鑽石裝備升級成獄髓後（材質不同、其他組件相同）也算同一件；其餘所有組件需相同（不計數量）。
 * 只在主執行緒使用。
 */
public final class ItemMatcher {

    /** ItemSkin 外掛使用的命名空間：外觀與隱藏標籤都不影響比對。 */
    private static final String ITEMSKIN_NAMESPACE = "itemskin";
    /** MythicMobs 物品的類型標記：同一件物品轉成 MM 物品後只多這個 PDC。 */
    private static final NamespacedKey MYTHIC_TYPE = new NamespacedKey("mythicmobs", "type");
    /** 由 rebuild 依設定更新；只在主執行緒讀寫。 */
    private static boolean ignoreMythicType = true;
    /** 由 rebuild 依設定更新；只在主執行緒讀寫。 */
    private static boolean ignoreUnbreakable = true;
    /** item_model 組件從 1.21.4 開始才有，舊版伺服器不呼叫。 */
    private static final boolean ITEM_MODEL_API = hasMethod(ItemMeta.class, "hasItemModel");

    private final PluginConfig config;
    private volatile Map<Material, Entry[]> index = new EnumMap<>(Material.class);

    public ItemMatcher(PluginConfig config) {
        this.config = config;
    }

    /** 樣本變動後重建索引（主執行緒）。 */
    public void rebuild(Collection<ItemTemplate> templates) {
        ignoreMythicType = config.isIgnoreMythicMobsType();
        ignoreUnbreakable = config.isIgnoreUnbreakable();
        Map<Material, List<Entry>> grouped = new EnumMap<>(Material.class);
        List<ItemTemplate> sorted = new ArrayList<>(templates);
        sorted.sort(Comparator.comparing(ItemTemplate::getId));
        for (ItemTemplate t : sorted) {
            ItemStack sample = t.getItemStack();
            if (sample.getType().isAir()) {
                continue;
            }
            boolean ignoreEnchants = t.getSettings().isIgnoreEnchantments(config);
            grouped.computeIfAbsent(sample.getType(), k -> new ArrayList<>(1)).add(new Entry(t, sample, ignoreEnchants));
            // 允許鍛造台：鍛造台升級只換材質、保留其他組件，升級後的樣子也算同一個樣本
            Material upgraded = t.getSettings().isAllowSmithing(config) ? netheriteOf(sample.getType()) : null;
            if (upgraded != null) {
                grouped.computeIfAbsent(upgraded, k -> new ArrayList<>(1))
                        .add(new Entry(t, sample.withType(upgraded), ignoreEnchants));
            }
        }
        Map<Material, Entry[]> built = new EnumMap<>(Material.class);
        grouped.forEach((m, list) -> built.put(m, list.toArray(new Entry[0])));
        this.index = built;
    }

    /** 鑽石裝備升級成獄髓後的材質；不是鑽石裝備時回傳 null。 */
    public static Material netheriteOf(Material material) {
        String name = material.name();
        if (!name.startsWith("DIAMOND_")) {
            return null;
        }
        Material m = Material.getMaterial("NETHERITE_" + name.substring("DIAMOND_".length()));
        return m != null && m.isItem() ? m : null;
    }

    public boolean isProtected(ItemStack item) {
        return find(item) != null;
    }

    /** 回傳命中的樣本；沒有則為 null。 */
    public ItemTemplate find(ItemStack item) {
        if (item == null) {
            return null;
        }
        Entry[] entries = index.get(item.getType());
        if (entries == null) {
            return null;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return null;
        }
        ItemStack normalized = null;
        ItemStack withoutEnchants = null;
        for (Entry e : entries) {
            if (e.mapId >= 0 && meta instanceof MapMeta map && map.hasMapId()) {
                if (map.getMapId() == e.mapId) {
                    return e.template;
                }
                continue;
            }
            // 便宜的特徵先篩，不符就跳過
            if (meta.hasDisplayName() != e.hasName
                    || meta.hasItemName() != e.hasItemName
                    || meta.hasLore() != e.hasLore
                    || (!e.ignoreEnchants && meta.hasEnchants() != e.hasEnchants)
                    || meta.hasCustomModelData() != e.hasModelData) {
                continue;
            }
            if (e.hasName && !Objects.equals(meta.displayName(), e.name)) {
                continue;
            }
            if (e.hasLore && !Objects.equals(meta.lore(), e.lore)) {
                continue;
            }
            if (normalized == null) {
                normalized = normalize(item, meta);
            }
            if (e.ignoreEnchants) {
                if (withoutEnchants == null) {
                    withoutEnchants = stripEnchants(normalized);
                }
                if (withoutEnchants.isSimilar(e.normalized)) {
                    return e.template;
                }
                continue;
            }
            if (normalized.isSimilar(e.normalized)) {
                return e.template;
            }
        }
        return null;
    }

    /**
     * 去掉耐久消耗、修復成本與 ItemSkin 外觀。都沒有時直接回傳原物品，不複製。
     * meta 必須是 item.getItemMeta() 取得的副本（會被修改）。
     */
    private static ItemStack normalize(ItemStack item, ItemMeta meta) {
        boolean changed = false;
        if (meta instanceof Damageable d && d.hasDamage()) {
            d.setDamage(0);
            changed = true;
        }
        if (meta instanceof Repairable r && r.hasRepairCost()) {
            r.setRepairCost(0);
            changed = true;
        }
        if (stripItemSkin(meta)) {
            changed = true;
        }
        if (ignoreUnbreakable && meta.isUnbreakable()) {
            meta.setUnbreakable(false);
            changed = true;
        }
        if (!changed) {
            return item;
        }
        ItemStack copy = item.clone();
        copy.setItemMeta(meta);
        return copy;
    }

    /** 給樣本使用：數量 1、去掉耐久消耗與修復成本。 */
    public static ItemStack normalizeSample(ItemStack item) {
        ItemStack copy = item.clone();
        copy.setAmount(1);
        ItemMeta meta = copy.getItemMeta();
        if (meta != null) {
            ItemStack n = normalize(copy, meta);
            if (n != copy) {
                return n;
            }
        }
        return copy;
    }

    /** 回傳去掉附魔（含附魔書儲存的附魔）的複本；本來就沒有附魔時回傳原物品。 */
    private static ItemStack stripEnchants(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }
        boolean changed = false;
        if (meta.hasEnchants()) {
            for (Enchantment ench : new ArrayList<>(meta.getEnchants().keySet())) {
                meta.removeEnchant(ench);
            }
            changed = true;
        }
        if (meta instanceof EnchantmentStorageMeta book && book.hasStoredEnchants()) {
            for (Enchantment ench : new ArrayList<>(book.getStoredEnchants().keySet())) {
                book.removeStoredEnchant(ench);
            }
            changed = true;
        }
        if (!changed) {
            return item;
        }
        ItemStack copy = item.clone();
        copy.setItemMeta(meta);
        return copy;
    }

    /** 移除 ItemSkin 設定的 item_model（只限 itemskin: 命名空間）與 itemskin: 的 PDC 標籤；設定開啟時一併移除 mythicmobs:type。 */
    private static boolean stripItemSkin(ItemMeta meta) {
        boolean changed = false;
        if (ITEM_MODEL_API && meta.hasItemModel()) {
            NamespacedKey model = meta.getItemModel();
            if (model != null && ITEMSKIN_NAMESPACE.equals(model.getNamespace())) {
                meta.setItemModel(null);
                changed = true;
            }
        }
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        if (!pdc.isEmpty()) {
            for (NamespacedKey key : new ArrayList<>(pdc.getKeys())) {
                if (ITEMSKIN_NAMESPACE.equals(key.getNamespace()) || (ignoreMythicType && MYTHIC_TYPE.equals(key))) {
                    pdc.remove(key);
                    changed = true;
                }
            }
        }
        return changed;
    }

    private static boolean hasMethod(Class<?> type, String name) {
        try {
            type.getMethod(name);
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    private static final class Entry {
        final ItemTemplate template;
        final ItemStack normalized;
        final int mapId;
        final boolean hasName;
        final boolean hasItemName;
        final boolean hasLore;
        final boolean hasEnchants;
        final boolean hasModelData;
        final boolean ignoreEnchants;
        final Component name;
        final List<Component> lore;

        Entry(ItemTemplate template, ItemStack sample, boolean ignoreEnchants) {
            this.template = template;
            this.ignoreEnchants = ignoreEnchants;
            this.normalized = ignoreEnchants ? stripEnchants(normalizeSample(sample)) : normalizeSample(sample);
            ItemMeta meta = normalized.getItemMeta();
            int id = -1;
            if (sample.getType() == Material.FILLED_MAP && meta instanceof MapMeta map && map.hasMapId()) {
                id = map.getMapId();
            }
            this.mapId = id;
            this.hasName = meta != null && meta.hasDisplayName();
            this.hasItemName = meta != null && meta.hasItemName();
            this.hasLore = meta != null && meta.hasLore();
            this.hasEnchants = meta != null && meta.hasEnchants();
            this.hasModelData = meta != null && meta.hasCustomModelData();
            this.name = hasName ? meta.displayName() : null;
            this.lore = hasLore ? meta.lore() : null;
        }
    }
}
