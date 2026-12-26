package farm;

import java.util.*;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** ???티켓 → 거대 독수리 보스 → 독수리의 알(20%) → 날아다니는 탈것 */
class Eagle implements Listener {
    final SunnyFarm farm;
    Boss boss;
    final Map<UUID, Ride> rides = new HashMap<>();

    Eagle(SunnyFarm farm) {
        this.farm = farm;
        Bukkit.getScheduler().runTaskTimer(farm, this::tick, 1L, 1L);
    }

    ItemStack ticket() { return farm.make(Material.PAPER, "§d§l???티켓 (우클릭)", "ticket", "use", "ticket"); }
    ItemStack egg() { return farm.make(Material.PAPER, "§6§l독수리의 알 (우클릭)", "eagle_egg", "use", "eegg"); }
    ItemStack whistle() { return farm.make(Material.PAPER, "§e§l독수리 호루라기 (우클릭)", "whistle", "use", "whistle"); }

    // ───────── 모델: 몸통 + 양 날개 ─────────
    ItemDisplay[] spawnModel(Location at) {
        String[] models = {"eagle_body", "eagle_wing_r", "eagle_wing_l"};
        ItemDisplay[] parts = new ItemDisplay[3];
        for (int i = 0; i < 3; i++) {
            ItemStack it = farm.make(Material.PAPER, "eagle", models[i], "use", "none");
            parts[i] = at.getWorld().spawn(at, ItemDisplay.class, d -> {
                d.setItemStack(it);
                d.setPersistent(false);
                d.setTeleportDuration(2);
                d.setViewRange(3f);
            });
        }
        return parts;
    }
    void pose(ItemDisplay[] parts, Location at, float scale, float flap) {
        for (int i = 0; i < 3; i++) {
            parts[i].teleport(at);
            float angle = i == 0 ? 0 : i == 1 ? -flap : flap;
            parts[i].setInterpolationDelay(0);
            parts[i].setInterpolationDuration(2);
            parts[i].setTransformation(new Transformation(new Vector3f(), new Quaternionf().rotationZ(angle),
                new Vector3f(scale), new Quaternionf()));
        }
    }

    // ───────── 아이템 사용 ─────────
    @EventHandler public void use(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Player p = e.getPlayer();
        ItemStack hand = p.getInventory().getItemInMainHand();
        String use = farm.tag(hand, "use");
        if (use == null) return;
        if (use.equals("ticket")) summon(p, hand);
        else if (use.equals("eegg")) hatch(p, hand);
        else if (use.equals("whistle")) {
            if (rides.containsKey(p.getUniqueId())) land(p.getUniqueId());
            else mount(p);
        } else return;
        e.setCancelled(true);
    }

    void command(Player p) { // /독수리 : 호루라기 다시 받기
        if (farm.stat(p.getUniqueId(), "eagle") < 1) { p.sendMessage("§c아직 독수리가 없어요."); return; }
        for (ItemStack it : p.getInventory().getContents())
            if ("whistle".equals(farm.tag(it, "use"))) { p.sendMessage("§e호루라기가 이미 가방에 있어요."); return; }
        farm.giveItem(p, whistle());
    }

    void hatch(Player p, ItemStack hand) {
        if (farm.stat(p.getUniqueId(), "eagle") >= 1) { p.sendMessage("§e이미 독수리가 있어요. 알은 친구에게 줄 수 있어요."); return; }
        hand.setAmount(hand.getAmount() - 1);
        Location at = p.getLocation().add(0, 1, 0);
        if (Math.random() < 0.2) {
            p.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, at, 80, 0.5, 0.8, 0.5, 0.3);
            p.playSound(at, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
            farm.say("§6§l🦅 " + p.getName() + "님의 알에서 독수리가 태어났어요!");
            farm.giveItem(p, whistle());
            farm.stat(p, "eagle", 1);
        } else {
            p.getWorld().spawnParticle(Particle.SMOKE, at, 30, 0.3, 0.4, 0.3, 0.02);
            p.playSound(at, Sound.ENTITY_TURTLE_EGG_BREAK, 1f, 0.8f);
            p.sendMessage("§7알이 깨졌지만 아무것도 없었어요... (20% 확률)");
        }
    }

    // ───────── 보스 ─────────
    class Boss {
        Slime hitbox; // 안 보이는 맞는 부분
        ItemDisplay[] parts;
        BossBar bar;
        UUID owner;
        Location pos, center, aim;
        String phase = "circle";
        int t, life, alone;
        double angle;
        float yaw;
        boolean enraged;
        double maxHp;
        int combo; // 남은 연속 급강하
        Player victim; // 낚아챈 사람
        final List<Location> marks = new ArrayList<>(); // 번개가 떨어질 자리
        final List<Entity> brood = new ArrayList<>(); // 새끼 독수리
    }

    void summon(Player p, ItemStack hand) {
        Location l = p.getLocation();
        World w = p.getWorld();
        if (boss != null) { p.sendMessage("§c이미 다른 독수리와 싸우는 중이에요."); return; }
        if (w.getEnvironment() != World.Environment.NORMAL || w.getName().equals(farm.ROOMS) || farm.safe(l.getBlock())) {
            p.sendMessage("§c야생의 탁 트인 곳에서 사용해 주세요.");
            return;
        }
        if (w.getDifficulty() == Difficulty.PEACEFUL) { p.sendMessage("§c평화로움 난이도에서는 부를 수 없어요."); return; }
        if (w.getHighestBlockYAt(l) > l.getY() + 1) { p.sendMessage("§c머리 위가 뚫린 곳에서 사용해 주세요."); return; }
        hand.setAmount(hand.getAmount() - 1);

        Boss b = new Boss();
        long friends = w.getPlayers().stream().filter(x -> x != p && x.getLocation().distanceSquared(l) < 60 * 60).count();
        double hpMax = Math.min(1000, 800 + 100 * friends);
        b.owner = p.getUniqueId();
        b.center = l.clone();
        b.pos = l.clone().add(0, 18, 0);
        b.hitbox = w.spawn(b.pos, Slime.class, s -> {
            s.setSize(4);
            s.setAI(false);
            s.setInvisible(true);
            s.setSilent(true);
            s.setPersistent(false);
            s.addScoreboardTag("eagle");
            s.getAttribute(Attribute.MAX_HEALTH).setBaseValue(hpMax);
            s.setHealth(s.getAttribute(Attribute.MAX_HEALTH).getValue());
        });
        b.maxHp = b.hitbox.getHealth();
        b.parts = spawnModel(b.pos);
        b.bar = Bukkit.createBossBar("§6§l하늘의 폭군 · 거대 독수리", BarColor.YELLOW, BarStyle.SEGMENTED_10);
        boss = b;
        farm.say("§6§l🦅 " + p.getName() + "님이 거대 독수리를 불러냈어요! §7(" + l.getBlockX() + ", " + l.getBlockZ() + ")");
        w.playSound(l, Sound.ENTITY_ENDER_DRAGON_GROWL, 2f, 1.6f);
    }

    List<Player> fighters(Boss b) {
        return b.pos.getWorld().getPlayers().stream()
            .filter(p -> !p.isDead() && (p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE))
            .filter(p -> p.getLocation().distanceSquared(b.pos) < 60 * 60).toList();
    }

    void phase(Boss b, String next) { b.phase = next; b.t = 0; }

    void move(Boss b, Location to, double speed) {
        Vector step = to.toVector().subtract(b.pos.toVector());
        if (step.length() > speed) step.normalize().multiply(speed);
        if (step.getX() * step.getX() + step.getZ() * step.getZ() > 0.001)
            b.yaw = (float) Math.toDegrees(Math.atan2(-step.getX(), step.getZ()));
        b.pos.add(step);
    }

    void face(Boss b, Location to) {
        b.yaw = (float) Math.toDegrees(Math.atan2(-(to.getX() - b.pos.getX()), to.getZ() - b.pos.getZ()));
    }

    void bossTick(Boss b) {
        if (!b.hitbox.isValid()) { // 청크가 내려갔거나 명령으로 지워짐
            end();
            return;
        }
        List<Player> near = fighters(b);
        b.alone = near.isEmpty() ? b.alone + 1 : 0;
        if (b.alone > 200 || ++b.life > 12000) {
            farm.say("§7거대 독수리가 날아가 버렸어요.");
            end();
            return;
        }
        for (Player p : new ArrayList<>(b.bar.getPlayers())) if (!near.contains(p)) b.bar.removePlayer(p);
        near.forEach(b.bar::addPlayer);
        double hp = b.hitbox.getHealth() / b.maxHp;
        b.bar.setProgress(Math.max(0, Math.min(1, hp)));
        if (!b.enraged && hp < 0.5) {
            b.enraged = true;
            b.bar.setColor(BarColor.RED);
            b.bar.setTitle("§c§l분노한 거대 독수리");
            near.forEach(p -> p.sendMessage("§c§l독수리가 분노했어요! 더 빨라져요!"));
            b.pos.getWorld().playSound(b.pos, Sound.ENTITY_ENDER_DRAGON_GROWL, 2f, 1.9f);
        }
        World w = b.pos.getWorld();
        Player target = near.isEmpty() ? null : near.get((b.life / 200) % near.size());
        if (target != null) b.center = target.getLocation();
        float flap = (float) Math.sin(b.life * (b.enraged ? 0.55 : 0.4)) * 0.55f;
        b.t++;
        switch (b.phase) {
            case "circle" -> { // 머리 위를 빙빙 돎
                b.angle += b.enraged ? 0.085 : 0.055;
                move(b, b.center.clone().add(Math.cos(b.angle) * 10, 8, Math.sin(b.angle) * 10), 0.9);
                if (b.t > (b.enraged ? 22 : 40) && target != null) attack(b, target, near);
            }
            case "warn" -> { // 빨간 표시가 뜬 자리로 곧 급강하
                face(b, b.aim);
                for (int i = 0; i < 24; i++) {
                    double a = i * Math.PI / 12;
                    w.spawnParticle(Particle.DUST, b.aim.clone().add(Math.cos(a) * 3, 0.2, Math.sin(a) * 3), 1,
                        new Particle.DustOptions(Color.RED, 1.6f));
                }
                if (b.t % 5 == 0) w.playSound(b.aim, Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 0.8f + b.t * 0.04f);
                if (b.t > (b.enraged ? 14 : 22)) phase(b, "dive");
            }
            case "dive" -> {
                flap = -0.7f;
                move(b, b.aim.clone().add(0, 0.6, 0), b.enraged ? 2.0 : 1.5);
                if (b.pos.distanceSquared(b.aim.clone().add(0, 0.6, 0)) < 0.5 || b.t > 60) {
                    w.spawnParticle(Particle.EXPLOSION, b.pos, 4, 1.5, 0.3, 1.5);
                    w.playSound(b.pos, Sound.ENTITY_GENERIC_EXPLODE, 1f, 1.3f);
                    for (Player p : near)
                        if (p.getLocation().distanceSquared(b.aim) < 13) {
                            p.damage(b.enraged ? 20 : 15, b.hitbox);
                            p.setVelocity(p.getLocation().toVector().subtract(b.aim.toVector()).setY(0).add(new Vector(0.01, 0, 0))
                                .normalize().multiply(1).setY(0.6));
                        }
                    if (b.combo > 0 && target != null) { // 연속 급강하
                        b.combo--;
                        b.aim = target.getLocation();
                        phase(b, "warn");
                    } else {
                        phase(b, "rest");
                        near.forEach(p -> p.sendActionBar(Component.text("§a§l독수리가 땅에 박혔어요! 지금 공격!")));
                    }
                }
            }
            case "rest" -> { // 빈틈
                flap = -0.45f;
                if (b.t % 4 == 0) w.spawnParticle(Particle.CRIT, b.pos.clone().add(0, 2, 0), 8, 0.8, 0.2, 0.8, 0.05);
                if (b.t > (b.enraged ? 32 : 45)) phase(b, "circle");
            }
            case "feather" -> { // 깃털 화살 난사
                if (target != null) {
                    move(b, target.getLocation().add(7 * Math.cos(b.angle), 7, 7 * Math.sin(b.angle)), 0.7);
                    face(b, target.getLocation());
                }
                if (b.t > 20 && b.t % (b.enraged ? 5 : 8) == 0) {
                    for (Player p : near) {
                        Location from = b.pos.clone().add(0, -1, 0);
                        Vector dir = p.getEyeLocation().toVector().subtract(from.toVector());
                        dir.setY(dir.getY() + dir.length() * 0.04);
                        Arrow arrow = w.spawnArrow(from, dir.normalize(), 1.5f, b.enraged ? 7f : 4f);
                        arrow.setShooter(b.hitbox);
                        arrow.setDamage(b.enraged ? 5 : 4);
                        arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
                        arrow.addScoreboardTag("feather");
                        Bukkit.getScheduler().runTaskLater(farm, arrow::remove, 80L);
                    }
                    w.playSound(b.pos, Sound.ENTITY_ARROW_SHOOT, 2f, 0.7f);
                }
                if (b.t > 90) phase(b, "circle");
            }
            case "gust" -> { // 날갯짓 돌풍 후 바로 급강하
                flap = (float) Math.sin(b.t * 1.3) * 0.9f;
                move(b, b.center.clone().add(0, 4, 0), 0.6);
                w.spawnParticle(Particle.CLOUD, b.pos, 10, 3, 1, 3, 0.1);
                if (b.t == 35) {
                    w.playSound(b.pos, Sound.ENTITY_BREEZE_WIND_BURST, 3f, 0.7f);
                    w.spawnParticle(Particle.GUST_EMITTER_LARGE, b.pos, 2);
                    for (Player p : near) {
                        Vector away = p.getLocation().toVector().subtract(b.pos.toVector()).setY(0);
                        if (away.lengthSquared() > 14 * 14) continue;
                        if (away.lengthSquared() < 0.01) away.setX(1);
                        p.damage(8, b.hitbox);
                        p.setVelocity(away.normalize().multiply(1.6).setY(0.8));
                    }
                }
                if (b.t > 50 && target != null) {
                    b.aim = target.getLocation();
                    phase(b, "warn");
                }
            }
            case "grabwarn" -> { // 한 명을 노림
                if (b.victim == null || !near.contains(b.victim)) { phase(b, "circle"); break; }
                face(b, b.victim.getLocation());
                w.spawnParticle(Particle.DUST, b.victim.getLocation().add(0, 2.6, 0), 6, 0.3, 0.2, 0.3,
                    new Particle.DustOptions(Color.ORANGE, 1.8f));
                if (b.t > (b.enraged ? 18 : 28)) phase(b, "grab");
            }
            case "grab" -> {
                flap = -0.6f;
                if (b.victim == null || !near.contains(b.victim)) { phase(b, "circle"); break; }
                Location to = b.victim.getLocation().add(0, 1.5, 0);
                move(b, to, b.enraged ? 1.3 : 1.0);
                if (b.pos.distanceSquared(to) < 4) {
                    b.victim.damage(5, b.hitbox);
                    b.victim.sendMessage("§c§l독수리에게 낚아채였어요!");
                    w.playSound(b.pos, Sound.ENTITY_PHANTOM_BITE, 2f, 0.6f);
                    phase(b, "carry");
                } else if (b.t > 45) phase(b, "rest"); // 빗나가면 빈틈
            }
            case "carry" -> { // 끌고 올라갔다가 떨어뜨림
                if (b.victim == null || !near.contains(b.victim)) { phase(b, "circle"); break; }
                b.victim.setVelocity(new Vector(0, 0.7, 0));
                b.pos = b.victim.getLocation().add(0, 2.8, 0);
                if (b.t > (b.enraged ? 30 : 24)) phase(b, "circle");
            }
            case "storm" -> { // 발밑에 표시 → 번개, 세 번
                move(b, b.center.clone().add(0, 11, 0), 0.8);
                flap = (float) Math.sin(b.t * 0.9) * 0.8f;
                if (b.t % 32 == 1) {
                    b.marks.clear();
                    for (Player p : near) {
                        b.marks.add(p.getLocation());
                        for (int i = 0; i < (b.enraged ? 4 : 2); i++)
                            b.marks.add(p.getLocation().add(Math.random() * 12 - 6, 0, Math.random() * 12 - 6));
                    }
                }
                if (b.t % 32 < 24)
                    for (Location m : b.marks)
                        w.spawnParticle(Particle.DUST, m.clone().add(0, 0.2, 0), 8, 1.0, 0, 1.0,
                            new Particle.DustOptions(Color.YELLOW, 1.5f));
                if (b.t % 32 == 24)
                    for (Location m : b.marks) {
                        w.strikeLightningEffect(m);
                        for (Player p : near) if (p.getLocation().distanceSquared(m) < 6) p.damage(11, b.hitbox);
                    }
                if (b.t > 96) phase(b, "circle");
            }
            default -> phase(b, "circle");
        }
        b.hitbox.teleport(b.pos.clone().add(0, -1, 0));
        Location model = b.pos.clone();
        model.setYaw(b.yaw);
        model.setPitch(b.phase.equals("dive") ? 35 : 0);
        if (b.life % 2 == 0) pose(b.parts, model, 2.4f, flap);
    }

    void attack(Boss b, Player target, List<Player> near) {
        World w = b.pos.getWorld();
        b.brood.removeIf(x -> !x.isValid());
        double r = Math.random();
        if (r < 0.25) {
            b.combo = b.enraged ? 2 : 1;
            b.aim = target.getLocation();
            phase(b, "warn");
            w.playSound(b.pos, Sound.ENTITY_PHANTOM_SWOOP, 3f, 0.6f);
        } else if (r < 0.43) phase(b, "feather");
        else if (r < 0.55) {
            phase(b, "gust");
            near.forEach(p -> p.sendMessage("§b독수리가 거센 바람을 일으키려 해요! 멀리 떨어지세요!"));
        } else if (r < 0.72) {
            b.victim = near.get((int) (Math.random() * near.size()));
            phase(b, "grabwarn");
            b.victim.sendMessage("§6§l독수리가 당신을 노려요! 계속 움직이세요!");
            w.playSound(b.pos, Sound.ENTITY_ENDER_DRAGON_GROWL, 2f, 2f);
        } else if (r < 0.9 || !b.brood.isEmpty()) {
            phase(b, "storm");
            near.forEach(p -> p.sendMessage("§e하늘이 번쩍여요! 노란 표시를 피하세요!"));
        } else {
            for (int i = 0; i < 3 + (b.enraged ? 2 : 0); i++)
                b.brood.add(w.spawn(b.pos.clone().add(Math.random() * 6 - 3, 1, Math.random() * 6 - 3), Phantom.class, x -> {
                    x.setSize(2);
                    x.setShouldBurnInDay(false);
                    x.setPersistent(false);
                    x.customName(Component.text("§6새끼 독수리"));
                    x.addScoreboardTag("eaglet");
                    x.setTarget(target);
                }));
            near.forEach(p -> p.sendMessage("§c독수리가 새끼들을 불렀어요!"));
            phase(b, "circle");
        }
    }

    void end() {
        Boss b = boss;
        if (b == null) return;
        boss = null;
        b.bar.removeAll();
        b.brood.forEach(Entity::remove);
        for (ItemDisplay d : b.parts) d.remove();
        b.hitbox.remove();
    }

    boolean isBoss(Entity x) { return x.getScoreboardTags().contains("eagle"); }

    @EventHandler(priority = EventPriority.HIGH) public void protect(EntityDamageEvent e) { // 플레이어의 공격만 통함
        if (!isBoss(e.getEntity())) return;
        if (e instanceof EntityDamageByEntityEvent by) {
            boolean shot = by.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player;
            if (shot || by.getDamager() instanceof Player) {
                double open = boss != null && boss.phase.equals("rest") ? 1 : 0.5; // 땅에 박혔을 때만 온전히 들어감
                e.setDamage(Math.min(e.getDamage(), 30) * open * (shot ? 0.6 : 1));
                return;
            }
        }
        if (e.getCause() != EntityDamageEvent.DamageCause.KILL) e.setCancelled(true);
    }
    @EventHandler public void split(SlimeSplitEvent e) { if (isBoss(e.getEntity())) e.setCancelled(true); }
    @EventHandler public void death(EntityDeathEvent e) {
        if (e.getEntity().getScoreboardTags().contains("eaglet")) { e.getDrops().clear(); return; }
        if (boss == null || !isBoss(e.getEntity())) return;
        e.getDrops().clear();
        e.setDroppedExp(300);
        Boss b = boss;
        Player killer = e.getEntity().getKiller();
        Player owner = Bukkit.getPlayer(b.owner);
        Player get = owner != null ? owner : killer;
        b.pos.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, b.pos, 150, 1.5, 1, 1.5, 0.4);
        b.pos.getWorld().playSound(b.pos, Sound.UI_TOAST_CHALLENGE_COMPLETE, 2f, 1f);
        farm.say("§6§l🦅 거대 독수리를 쓰러뜨렸어요!" + (killer != null ? " 마지막 일격: " + killer.getName() : ""));
        end();
        if (get != null) {
            farm.giveItem(get, egg());
            get.sendMessage("§a독수리의 알을 얻었어요! 우클릭하면 20% 확률로 독수리를 얻어요.");
        }
        if (killer != null) farm.stat(killer, "eaglekill", 1);
    }

    // ───────── 탈것: 비행 상태 + 발밑의 독수리 ─────────
    class Ride {
        ItemDisplay[] parts;
        int t;
    }

    void mount(Player p) {
        if (farm.stat(p.getUniqueId(), "eagle") < 1) { p.sendMessage("§c이 독수리는 주인만 부를 수 있어요."); return; }
        if (p.getGameMode() != GameMode.SURVIVAL && p.getGameMode() != GameMode.ADVENTURE) {
            p.sendMessage("§c서바이벌 모드에서 탈 수 있어요.");
            return;
        }
        if (p.getWorld().getName().equals(farm.ROOMS) || p.isInsideVehicle()) { p.sendMessage("§c여기서는 탈 수 없어요."); return; }
        Ride r = new Ride();
        r.parts = spawnModel(p.getLocation());
        rides.put(p.getUniqueId(), r);
        p.setAllowFlight(true);
        p.setFlySpeed(0.07f); // 겉날개보다 느림 (초속 약 8칸)
        p.setVelocity(new Vector(0, 0.7, 0));
        p.playSound(p.getLocation(), Sound.ENTITY_PHANTOM_FLAP, 1f, 0.8f);
        p.sendMessage("§e🦅 이동키로 날고, 스페이스는 상승, 웅크리기는 하강. 착지하거나 호루라기를 다시 불면 내려요.");
        Bukkit.getScheduler().runTaskLater(farm, () -> { if (rides.get(p.getUniqueId()) == r) p.setFlying(true); }, 4L);
    }

    void land(UUID id) {
        Ride r = rides.remove(id);
        if (r == null) return;
        for (ItemDisplay d : r.parts) d.remove();
        Player p = Bukkit.getPlayer(id);
        if (p == null) return;
        ground(p);
        if (!p.isDead()) p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 160, 0));
    }
    void ground(Player p) {
        if (p.getGameMode() != GameMode.SURVIVAL && p.getGameMode() != GameMode.ADVENTURE) return;
        p.setFlying(false);
        p.setAllowFlight(false);
        p.setFlySpeed(0.1f);
    }

    void tick() {
        if (boss != null) bossTick(boss);
        for (UUID id : new ArrayList<>(rides.keySet())) {
            Ride r = rides.get(id);
            Player p = Bukkit.getPlayer(id);
            r.t++;
            if (p == null || p.isDead() || !p.getWorld().equals(r.parts[0].getWorld()) || !r.parts[0].isValid()
                    || p.getWorld().getName().equals(farm.ROOMS) || r.t > 12 && !p.isFlying()) {
                land(id);
                continue;
            }
            Location at = p.getLocation().add(0, -0.4, 0);
            at.setPitch(0);
            if (r.t % 2 == 0) pose(r.parts, at, 1.3f, (float) Math.sin(r.t * 0.3) * 0.5f);
            if (r.t % 14 == 0) p.getWorld().playSound(at, Sound.ENTITY_PHANTOM_FLAP, 0.4f, 0.8f);
        }
    }

    @EventHandler(ignoreCancelled = true) public void hurt(EntityDamageByEntityEvent e) { // 맞으면 내려옴
        if (e.getEntity() instanceof Player p) land(p.getUniqueId());
    }
    @EventHandler public void quit(PlayerQuitEvent e) { land(e.getPlayer().getUniqueId()); }
    @EventHandler public void join(PlayerJoinEvent e) { // 비행 중 서버가 꺼진 경우 원상 복구
        if (e.getPlayer().getAllowFlight()) ground(e.getPlayer());
    }

    void shutdown() {
        new ArrayList<>(rides.keySet()).forEach(this::land);
        end();
    }
}
