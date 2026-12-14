package com.examofpve.listener;

import com.examofpve.ExamOfPVEPlugin;
import com.examofpve.config.V241Settings;
import com.examofpve.manager.ExamManager;
import com.examofpve.util.WorldCompatPolicy;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntitySpawnEvent;

/**
 * 2.4.1：第三方附魔插件（CrazyEnchantments 等）召唤物的兼容拦截。
 *
 * <ul>
 *   <li><b>生成即清除</b>：考核世界中任何“未被本场追踪的普通生物”在生成后的下一 tick
 *       被移除。放到下一 tick 是为了让本场考核怪在同 tick 内完成追踪注册，避免误删。</li>
 *   <li><b>伤害拦截</b>：外部生物（召唤物）对任何目标造成的伤害一律取消，
 *       防止其替玩家击杀考核怪、推进进度并刷取怪物币。</li>
 * </ul>
 */
public class CompatEntityListener implements Listener {

    private final ExamOfPVEPlugin plugin;

    public CompatEntityListener(ExamOfPVEPlugin plugin) {
        this.plugin = plugin;
    }

    private ExamManager manager() {
        return plugin.getExamManager();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntitySpawn(EntitySpawnEvent event) {
        V241Settings settings = plugin.getConfigManager().getV241();
        if (!settings.compatEnabled() || !settings.removeForeignMobs()) {
            return;
        }
        Entity entity = event.getEntity();
        if (!(entity instanceof Mob)) {
            return; // 只处理普通生物；盔甲架 / 展示框 / 弹射物等不在此列
        }
        if (!manager().isActiveExamWorld(entity.getWorld())) {
            return;
        }
        // 下一 tick 再判定：本场考核怪在同一 tick 内完成 registerEntity / entityOwner 注册。
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (!entity.isValid()) {
                return;
            }
            if (manager().isTrackedMob(entity.getUniqueId())) {
                return; // 考核自己的怪，保留
            }
            if (!manager().isActiveExamWorld(entity.getWorld())) {
                return;
            }
            entity.remove();
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onForeignDamage(EntityDamageByEntityEvent event) {
        V241Settings settings = plugin.getConfigManager().getV241();
        if (!settings.compatEnabled() || !settings.blockForeignDamage()) {
            return;
        }
        Entity damager = event.getDamager();
        World world = event.getEntity().getWorld();
        if (!manager().isActiveExamWorld(world)) {
            return;
        }
        if (WorldCompatPolicy.shouldCancelForeignDamage(
                damager instanceof Player,
                damager instanceof Mob,
                manager().isTrackedMob(damager.getUniqueId()),
                true)) {
            event.setCancelled(true);
        }
    }
}
