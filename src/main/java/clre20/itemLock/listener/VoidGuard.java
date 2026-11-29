package clre20.itemLock.listener;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.Iterator;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 受保護的掉落物掉進虛空時會直接被移除（不觸發傷害事件，無敵也擋不住）。
 * 這裡記住受保護掉落物的 UUID，每秒檢查一次；快掉出世界時還給丟出的玩家（不在線就送到世界出生點）。
 * 沒有受保護掉落物時不排程任何工作。
 */
public final class VoidGuard {

    private static final int MAX_TRACKED = 4096;
    /** 低於世界最低高度多少格就救回（原版低於最低高度 64 格時移除）。 */
    private static final int RESCUE_BELOW = 16;

    private final Plugin plugin;
    private final Set<UUID> tracked = ConcurrentHashMap.newKeySet();
    private BukkitTask task;

    public VoidGuard(Plugin plugin) {
        this.plugin = plugin;
    }

    /** 主執行緒：開始追蹤一個受保護掉落物。 */
    public void track(Item item) {
        if (tracked.size() >= MAX_TRACKED || !tracked.add(item.getUniqueId())) {
            return;
        }
        if (task == null) {
            task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
        }
    }

    private void tick() {
        Iterator<UUID> it = tracked.iterator();
        while (it.hasNext()) {
            Entity e = Bukkit.getEntity(it.next());
            if (!(e instanceof Item item) || !item.isValid()) {
                it.remove();
                continue;
            }
            World w = item.getWorld();
            if (item.getLocation().getY() >= w.getMinHeight() - RESCUE_BELOW) {
                continue;
            }
            it.remove();
            rescue(item);
        }
        if (tracked.isEmpty() && task != null) {
            task.cancel();
            task = null;
        }
    }

    private static void rescue(Item item) {
        ItemStack stack = item.getItemStack();
        UUID thrower = item.getThrower();
        Player owner = thrower == null ? null : Bukkit.getPlayer(thrower);
        if (owner != null) {
            item.remove();
            for (ItemStack rest : owner.getInventory().addItem(stack).values()) {
                owner.getWorld().dropItem(owner.getLocation(), rest).setOwner(owner.getUniqueId());
            }
            return;
        }
        Location spawn = item.getWorld().getSpawnLocation().add(0.5, 1, 0.5);
        item.setVelocity(new org.bukkit.util.Vector());
        item.teleport(spawn);
    }

    public void shutdown() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        tracked.clear();
    }
}
