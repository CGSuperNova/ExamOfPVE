package com.examofpve;

import com.examofpve.command.ExamCommand;
import com.examofpve.config.ConfigManager;
import com.examofpve.economy.EconomyService;
import com.examofpve.listener.ChallengeListener;
import com.examofpve.listener.CompatEntityListener;
import com.examofpve.listener.PauseListener;
import com.examofpve.listener.PlayerListener;
import com.examofpve.listener.WorldProtectionListener;
import com.examofpve.manager.DataManager;
import com.examofpve.manager.ExamManager;
import com.examofpve.manager.ExamNotificationService;
import com.examofpve.manager.WorldManager;
import com.examofpve.manager.CooldownManager;
import com.examofpve.mob.MobSpawner;
import com.examofpve.placeholderapi.PlaceholderAPIExpansion;
import com.examofpve.reset.ResetManager;
import com.examofpve.sim.SimCommand;
import com.examofpve.sim.SimManager;
import com.examofpve.sim.SimSettings;
import com.examofpve.shop.ShopManager;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * ExamOfPVE 主类。
 * 面向 JDK 21 + Paper 1.21.11。
 */
public final class ExamOfPVEPlugin extends JavaPlugin {

    private ConfigManager configManager;
    private WorldManager worldManager;
    private MobSpawner mobSpawner;
    private EconomyService economyService;
    private DataManager dataManager;
    private ExamManager examManager;
    private ExamNotificationService notificationService;
    private SimSettings simSettings;
    private SimManager simManager;
    private SimCommand simCommand;
    private ShopManager shopManager;
    /** 2.4.0 R5：正式/模拟考核独立冷却（构造函数会从 data.yml 载入）。 */
    private CooldownManager cooldownManager;
    /** 2.4.0 R4：/exam reset 场上怪物随机重排。 */
    private ResetManager resetManager;
    /** 2.3.3：定时批量落盘任务 ID（cancel 后复位为 -1）。 */
    private int dataSaveTaskId = -1;

    @Override
    public void onEnable() {
        configManager = new ConfigManager(this);
        configManager.reload();

        worldManager = new WorldManager(this);
        mobSpawner = new MobSpawner(this);
        economyService = new EconomyService();
        dataManager = new DataManager(this);
        // 2.4.0 R5：冷却管理器依赖 dataManager，须在其之后创建（构造时载入持久化冷却）
        cooldownManager = new CooldownManager(this, dataManager);
        examManager = new ExamManager(this);
        // 2.4.0 R4：重置管理器依赖命令与会话，examManager 就绪后创建即可
        resetManager = new ResetManager(this);
        notificationService = new ExamNotificationService(this);
        notificationService.start();

        // 模拟考核（2.0）：依赖 examManager，必须在其之后创建
        simSettings = new SimSettings();
        simSettings.reload(configManager.getConfig());
        simManager = new SimManager(this, simSettings);
        simManager.startQueueTask();
        simCommand = new SimCommand(this, simManager, simSettings);

        // 怪物币商城（2.1 原生）：商品配置 shop.yml，购买逻辑全部内置
        shopManager = new ShopManager(this);
        shopManager.reload();

        PluginCommand command = getCommand("exam");
        if (command != null) {
            ExamCommand executor = new ExamCommand(this);
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }

        getServer().getPluginManager().registerEvents(new PlayerListener(this), this);
        getServer().getPluginManager().registerEvents(new WorldProtectionListener(this), this);
        getServer().getPluginManager().registerEvents(new ChallengeListener(this), this);
        getServer().getPluginManager().registerEvents(new PauseListener(this), this);
        // 2.4.1：第三方附魔插件（CrazyEnchantments 等）召唤物兼容拦截
        getServer().getPluginManager().registerEvents(new CompatEntityListener(this), this);

        if (!worldManager.isAvailable()) {
            getLogger().warning("未检测到 Multiverse-Core，世界加载/卸载功能不可用。");
        }

        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
            new PlaceholderAPIExpansion(this).register();
            getLogger().info("已注册 PlaceholderAPI 变量（%examofpve_*%）。");
        }

        // 2.3.3：data.yml 由每次变更同步写盘改为脏标记 + 定时批量落盘
        startDataSaveTask();

        getLogger().info("ExamOfPVE 已启用。");
    }

    @Override
    public void onDisable() {
        if (notificationService != null) {
            notificationService.stop();
        }
        if (simManager != null) {
            simManager.shutdown();
        }
        if (examManager != null) {
            examManager.shutdown();
        }
        stopDataSaveTask();
        if (dataManager != null) {
            // 关闭时无条件强制写回一次，确保最后一个周期的变更不丢失
            dataManager.save();
        }
        getLogger().info("ExamOfPVE 已禁用。");
    }

    /** 2.3.3：启动定时批量落盘任务，间隔由 settings.data-save-interval-seconds 控制。 */
    private void startDataSaveTask() {
        int seconds = configManager.getDataSaveIntervalSeconds();
        long ticks = com.examofpve.util.SaveIntervals.toTicks(seconds);
        dataSaveTaskId = Bukkit.getScheduler().runTaskTimer(this, () -> dataManager.flush(),
                ticks, ticks).getTaskId();
        getLogger().info("data.yml 定时落盘已启用：每 " + seconds + " 秒一次（脏标记批量写回）。");
    }

    private void stopDataSaveTask() {
        if (dataSaveTaskId >= 0) {
            Bukkit.getScheduler().cancelTask(dataSaveTaskId);
            dataSaveTaskId = -1;
        }
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public WorldManager getWorldManager() {
        return worldManager;
    }

    public MobSpawner getMobSpawner() {
        return mobSpawner;
    }

    public EconomyService getEconomyService() {
        return economyService;
    }

    public DataManager getDataManager() {
        return dataManager;
    }

    public ExamManager getExamManager() {
        return examManager;
    }

    public SimSettings getSimSettings() {
        return simSettings;
    }

    public SimManager getSimManager() {
        return simManager;
    }

    public SimCommand getSimCommand() {
        return simCommand;
    }

    public ShopManager getShopManager() {
        return shopManager;
    }

    public CooldownManager getCooldownManager() {
        return cooldownManager;
    }

    public ResetManager getResetManager() {
        return resetManager;
    }
}
