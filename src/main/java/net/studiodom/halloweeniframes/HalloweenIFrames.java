package net.studiodom.halloweeniframes;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * ハロウィン台の無敵時間を短くする（2026-11-01）。
 * 生き物の maximumNoDamageTicks を設定値（既定 4＝実際の無敵 2 tick。hwtest で測定）に合わせる。
 * MythicMobs などが出現時に上限を書き換えることがあるので、出現・参加・リスポーン時に加えて 1 秒ごとにも合わせ直す。
 * 0.2.0: 攻撃ゲージ（チャージ）が weak-hit.max-charge 以下で殴ったときの近接ダメージを weak-hit.damage に固定する。
 *   ゲージが 0 に戻るのはダメージの処理のあと（hwtest で順番を確認）なので、ダメージの処理の中で Player#getAttackCooldown() を読めばその攻撃のチャージ
 */
public final class HalloweenIFrames extends JavaPlugin implements Listener {
    private int ticks = 4;
    private final Set<String> worlds = new HashSet<>();
    private boolean weakEnabled = true;
    private double weakMaxCharge = 0.5;
    private double weakDamage = 0.1;
    private boolean debug = false;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        load();
        getServer().getPluginManager().registerEvents(this, this);
        Bukkit.getScheduler().runTaskTimer(this, this::applyAll, 20L, 20L);
        getLogger().info("無敵時間の上限 " + ticks + " tick / 弱い攻撃（チャージ " + weakMaxCharge + " 以下）" + (weakEnabled ? "→ " + weakDamage : "は変えない") + " / worlds: " + (worlds.isEmpty() ? "すべて" : worlds));
    }

    private void load() {
        reloadConfig();
        ticks = Math.max(1, getConfig().getInt("max-no-damage-ticks", 4));
        worlds.clear();
        for (String w : getConfig().getStringList("worlds")) worlds.add(w.toLowerCase(Locale.ROOT));
        weakEnabled = getConfig().getBoolean("weak-hit.enabled", true);
        weakMaxCharge = getConfig().getDouble("weak-hit.max-charge", 0.5);
        weakDamage = getConfig().getDouble("weak-hit.damage", 0.1);
        debug = getConfig().getBoolean("debug", false);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onWeakHit(EntityDamageByEntityEvent event) {
        if (!weakEnabled || !(event.getDamager() instanceof Player player)) return;
        if (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        if (!target(event.getEntity().getWorld())) return;
        float charge = player.getAttackCooldown();
        double before = event.getDamage();
        if (charge <= weakMaxCharge) event.setDamage(weakDamage);
        if (debug) getLogger().info("殴った " + player.getName() + " → " + event.getEntity().getType() + " チャージ " + charge + " ダメージ " + before + " → " + event.getDamage());
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            load();
            sender.sendMessage("HalloweenIFrames: 無敵時間の上限 " + ticks + " / 弱い攻撃 " + (weakEnabled ? "チャージ " + weakMaxCharge + " 以下 → " + weakDamage : "無効") + " / 記録 " + (debug ? "あり" : "なし"));
            return true;
        }
        return false;
    }

    private boolean target(World world) {
        return worlds.isEmpty() || worlds.contains(world.getName().toLowerCase(Locale.ROOT));
    }

    private void apply(LivingEntity entity) {
        if (entity.getMaximumNoDamageTicks() != ticks) entity.setMaximumNoDamageTicks(ticks);
    }

    private void applyAll() {
        for (World world : Bukkit.getWorlds()) {
            if (!target(world)) continue;
            for (LivingEntity entity : world.getLivingEntities()) apply(entity);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent event) {
        LivingEntity entity = event.getEntity();
        if (!target(entity.getWorld())) return;
        // MythicMobs は出現の後に設定を当てるので、1 tick 遅らせてから合わせる
        Bukkit.getScheduler().runTask(this, () -> { if (entity.isValid()) apply(entity); });
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (target(player.getWorld())) apply(player);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(this, () -> { if (player.isOnline() && target(player.getWorld())) apply(player); });
    }
}
