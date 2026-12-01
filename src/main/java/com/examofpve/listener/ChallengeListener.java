package com.examofpve.listener;

import com.examofpve.ExamOfPVEPlugin;
import com.examofpve.config.ChallengeConfig;
import com.examofpve.manager.ExamManager;
import com.examofpve.session.ExamSession;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.Player;
import org.bukkit.entity.ThrownPotion;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.Map;


/**
 * 挑战限制（考核中生效，仅在携带对应挑战的会话内拦截）：
 * 回血限制、禁用原版辅助道具、禁用武器（剑/斧/重锤/矛）、禁止穿戴护甲。
 */
public class ChallengeListener implements Listener {

    private final ExamOfPVEPlugin plugin;

    public ChallengeListener(ExamOfPVEPlugin plugin) {
        this.plugin = plugin;
    }

    private ExamManager manager() {
        return plugin.getExamManager();
    }

    // ---------------- 回血限制 ----------------

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onRegainHealth(EntityRegainHealthEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        ExamSession session = manager().getSession(player.getUniqueId());
        if (session == null) {
            return;
        }
        if (session.hasChallenge(ChallengeConfig.NO_REGEN)) {
            // 禁止任意形式回血
            event.setCancelled(true);
            return;
        }
        if (session.hasChallenge(ChallengeConfig.NO_NATURAL_REGEN)) {
            // 仅禁止自然回血（饥饿/饱和度回血）
            EntityRegainHealthEvent.RegainReason reason = event.getRegainReason();
            if (reason == EntityRegainHealthEvent.RegainReason.REGEN
                    || reason == EntityRegainHealthEvent.RegainReason.SATIATED) {
                event.setCancelled(true);
            }
        }
    }

    // ---------------- 禁用原版辅助道具 ----------------

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onResurrect(EntityResurrectEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        ExamSession session = manager().getSession(player.getUniqueId());
        if (session != null && session.hasChallenge(ChallengeConfig.NO_VANILLA_TOOLS)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        ExamSession session = manager().getSession(player.getUniqueId());
        if (session == null) {
            return;
        }
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        ItemStack item = event.getItem();
        if (item == null) {
            return;
        }
        if (session.hasChallenge(ChallengeConfig.NO_VANILLA_TOOLS) && isBannedTool(item.getType())) {
            event.setCancelled(true);
            plugin.getConfigManager().send(player, "challenge-tool-blocked");
            return;
        }
        if (session.hasChallenge(ChallengeConfig.NO_ARMOR) && isArmor(item.getType())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onProjectileLaunch(ProjectileLaunchEvent event) {
        if (!(event.getEntity() instanceof EnderPearl || event.getEntity() instanceof ThrownPotion)) {
            return;
        }
        if (!(event.getEntity().getShooter() instanceof Player player)) {
            return;
        }
        ExamSession session = manager().getSession(player.getUniqueId());
        if (session != null && session.hasChallenge(ChallengeConfig.NO_VANILLA_TOOLS)) {
            event.setCancelled(true);
        }
    }

    // ---------------- 禁用武器（剑/斧/重锤/矛） ----------------

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamageByEntity(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player)) {
            return;
        }
        ExamSession session = manager().getSession(player.getUniqueId());
        if (session == null || !session.hasChallenge(ChallengeConfig.NO_WEAPON)) {
            return;
        }
        if (isBannedWeapon(player.getInventory().getItemInMainHand().getType())) {
            event.setCancelled(true);
        }
    }

    // ---------------- 禁止穿戴护甲 ----------------

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        ExamSession session = manager().getSession(player.getUniqueId());
        if (session == null || !session.hasChallenge(ChallengeConfig.NO_ARMOR)) {
            return;
        }
        // 盔甲槽 / 副手槽（玩家背包槽位 40）直接禁止放入护甲
        boolean armorSlot = event.getSlotType() == InventoryType.SlotType.ARMOR;
        boolean offhandSlot = event.getClickedInventory() instanceof PlayerInventory
                && event.getSlot() == 40;
        if (armorSlot || offhandSlot) {
            ItemStack onCursor = event.getCursor();
            if (armorSlot || (onCursor != null && isArmor(onCursor.getType()))) {
                event.setCancelled(true);
                return;
            }
        }
        ItemStack current = event.getCurrentItem();
        if (event.isShiftClick() && current != null && isArmor(current.getType())) {
            event.setCancelled(true);
        }
    }

    /**
     * 2.0 补堵：任何途径（创造模式、拖拽、第三方插件、副手交互穿戴等）
     * 触发的实际护甲变化，在事件后立即剥离并把装备退回背包。
     * 这是 no-armor 挑战的最终防线——前面的 InventoryClick 拦截只覆盖常规点击路径。
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onArmorChange(com.destroystokyo.paper.event.player.PlayerArmorChangeEvent event) {
        Player player = event.getPlayer();
        ExamSession session = manager().getSession(player.getUniqueId());
        if (session == null || !session.hasChallenge(ChallengeConfig.NO_ARMOR)) {
            return;
        }
        ItemStack newItem = event.getNewItem();
        if (newItem == null || !isArmor(newItem.getType())) {
            return;
        }
        // 事件不可取消：下一 tick 剥离该护甲并退回背包
        plugin.getServer().getScheduler().runTask(plugin, () -> stripArmor(player));
    }

    private void stripArmor(Player player) {
        if (!player.isOnline() || player.isDead()) {
            return;
        }
        ExamSession session = manager().getSession(player.getUniqueId());
        if (session == null || !session.hasChallenge(ChallengeConfig.NO_ARMOR)) {
            return;
        }
        org.bukkit.inventory.EntityEquipment equipment = player.getEquipment();
        if (equipment == null) {
            return;
        }
        ItemStack[] stripped = {
                equipment.getHelmet(), equipment.getChestplate(),
                equipment.getLeggings(), equipment.getBoots()
        };
        boolean any = false;
        for (ItemStack item : stripped) {
            if (item != null && !item.getType().isAir()) {
                any = true;
                break;
            }
        }
        if (!any) {
            return;
        }
        equipment.setHelmet(null);
        equipment.setChestplate(null);
        equipment.setLeggings(null);
        equipment.setBoots(null);
        // 退回背包；背包满则掉在玩家脚下（不销毁玩家物品）
        Map<Integer, ItemStack> leftover = player.getInventory().addItem(stripped);
        for (ItemStack rest : leftover.values()) {
            World world = player.getWorld();
            world.dropItemNaturally(player.getLocation(), rest);
        }
        plugin.getConfigManager().send(player, "challenge-armor-stripped");
    }

    // ---------------- 工具方法 ----------------

    private boolean isBannedTool(Material material) {
        return material == Material.ENDER_PEARL
                || material == Material.POTION
                || material == Material.SPLASH_POTION
                || material == Material.LINGERING_POTION
                || material == Material.FIREWORK_ROCKET;
    }

    static boolean isBannedWeapon(Material material) {
        if (material == Material.MACE) {
            return true;
        }
        String name = material.name();
        return name.endsWith("_SWORD")
                || name.endsWith("_AXE")
                || name.endsWith("_SPEAR");
    }

    private boolean isArmor(Material material) {
        String name = material.name();
        return name.endsWith("_HELMET")
                || name.endsWith("_CHESTPLATE")
                || name.endsWith("_LEGGINGS")
                || name.endsWith("_BOOTS");
    }
}
