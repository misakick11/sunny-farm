package farm;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.command.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

public class SunnyFarm extends JavaPlugin implements Listener {

    // id, 이름, 씨앗값, 판매가, 단계당 성장 시간(초)
    record Crop(String id, String name, int seed, int price, int seconds) {}
    static final List<Crop> CROPS = List.of(
        new Crop("strawberry", "딸기", 20, 45, 180),
        new Crop("tomato", "토마토", 35, 80, 270),
        new Crop("corn", "옥수수", 50, 120, 360),
        new Crop("eggplant", "가지", 80, 200, 540),
        new Crop("grape", "포도", 120, 320, 720),
        new Crop("pineapple", "파인애플", 200, 560, 1080));

    // id, 이름, 대상 도구(이름 끝), 가격
    record Magic(String id, String name, String target, int price) {}
    static final List<Magic> MAGICS = List.of(
        new Magic("vampire", "흡혈", "_SWORD", 9000),
        new Magic("thunder", "벼락", "_SWORD", 12000),
        new Magic("vein", "광맥 채굴", "_PICKAXE", 10500),
        new Magic("timber", "벌목", "_AXE", 7500),
        new Magic("swift", "신속", "_BOOTS", 9000),
        new Magic("vital", "생명력", "_CHESTPLATE", 12000),
        new Magic("bounty", "풍작", "_HOE", 6000),
        new Magic("giant", "대어", "FISHING_ROD", 9000),
        new Magic("lucky", "월척 행운", "FISHING_ROD", 12000),
        new Magic("double", "쌍끌이", "FISHING_ROD", 10500));

    // id, 이름, 최소cm, 최대cm, 기본가, 출현 가중치, 희귀 여부
    record Fish(String id, String name, int min, int max, int price, int weight, boolean rare) {}
    static final List<Fish> FISHES = List.of(
        new Fish("crucian", "붕어", 10, 35, 21, 30, false),
        new Fish("mackerel", "고등어", 20, 50, 31, 25, false),
        new Fish("carp", "잉어", 30, 90, 42, 18, false),
        new Fish("salmon", "연어", 40, 100, 62, 12, false),
        new Fish("catfish", "메기", 30, 120, 70, 10, false),
        new Fish("puffer", "복어", 15, 45, 105, 7, true),
        new Fish("eel", "장어", 40, 130, 125, 6, true),
        new Fish("tuna", "참치", 80, 250, 210, 4, true),
        new Fish("swordfish", "황새치", 120, 300, 315, 2, true),
        new Fish("goldkoi", "황금 비단잉어", 30, 100, 1050, 1, true));

    NamespacedKey key(String s) { return new NamespacedKey(this, s); }
    File graveFile, moneyFile;
    YamlConfiguration ranks;
    YamlConfiguration graves;
    final Set<UUID> busy = new HashSet<>();

    @Override public void onEnable() {
        getDataFolder().mkdirs();
        graveFile = new File(getDataFolder(), "graves.yml");
        graves = YamlConfiguration.loadConfiguration(graveFile);
        moneyFile = new File(getDataFolder(), "money.yml");
        ranks = YamlConfiguration.loadConfiguration(moneyFile);
        getServer().getPluginManager().registerEvents(this, this);
        Bukkit.removeRecipe(NamespacedKey.minecraft("jukebox"));
        getServer().getScheduler().runTaskTimer(this, this::tick, 100L, 100L);
        getServer().getScheduler().runTaskTimer(this, () -> { // 20분마다 이벤트
            if (getServer().getOnlinePlayers().isEmpty()) return;
            if (Math.random() < 0.5) meteor(); else boss();
        }, 24000L, 24000L);
    }

    // ───────── 아이템 ─────────
    ItemStack make(Material m, String name, String model, String tag, String value) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Component.text(name));
        if (model != null) meta.setItemModel(new NamespacedKey("farm", model));
        meta.getPersistentDataContainer().set(key(tag), PersistentDataType.STRING, value);
        it.setItemMeta(meta);
        return it;
    }
    String tag(ItemStack it, String tag) {
        if (it == null || !it.hasItemMeta()) return null;
        return it.getItemMeta().getPersistentDataContainer().get(key(tag), PersistentDataType.STRING);
    }
    ItemStack seed(Crop c) { return make(Material.PAPER, c.name + " 씨앗", c.id + "_seeds", "seed", c.id); }
    ItemStack fruit(Crop c, boolean gold) {
        ItemStack it = make(Material.PAPER, gold ? "§6황금 " + c.name : c.name, c.id, "crop", c.id);
        if (gold) {
            ItemMeta meta = it.getItemMeta();
            meta.getPersistentDataContainer().set(key("gold"), PersistentDataType.STRING, "1");
            meta.setEnchantmentGlintOverride(true);
            it.setItemMeta(meta);
        }
        return it;
    }
    LocalDate today() { return LocalDate.now(ZoneId.of("Asia/Seoul")); }
    Crop special() { return CROPS.get((int) (today().toEpochDay() % CROPS.size())); }
    ItemStack can() { return make(Material.FLINT, "물뿌리개 (3x3)", "watering_can", "can", "1"); }
    ItemStack book(Magic m) { return make(Material.ENCHANTED_BOOK, "특수 인챈트: " + m.name, null, "book", m.id); }
    Crop crop(String id) { return CROPS.stream().filter(c -> c.id.equals(id)).findFirst().orElse(null); }
    boolean has(ItemStack it, String magic) { return tag(it, "magic_" + magic) != null; }

    // ───────── 크리퍼: 블록도 몸도 안 다침 ─────────
    @EventHandler public void creeperBlocks(EntityExplodeEvent e) {
        if (e.getEntity() instanceof Creeper) e.blockList().clear();
        else e.blockList().removeIf(b -> graves.contains(id(b)));
    }
    @EventHandler public void creeperDamage(EntityDamageByEntityEvent e) {
        if (e.getDamager() instanceof Creeper) e.setCancelled(true);
    }
    @EventHandler public void blockExplode(BlockExplodeEvent e) { e.blockList().removeIf(b -> graves.contains(id(b))); }

    // ───────── 사망 상자 ─────────
    String id(Block b) { return b.getWorld().getName() + "," + b.getX() + "," + b.getY() + "," + b.getZ(); }
    void saveGraves() {
        try { graves.save(graveFile); } catch (IOException ex) { getLogger().severe("상자 저장 실패: " + ex.getMessage()); }
    }
    @EventHandler(priority = EventPriority.HIGH) public void death(PlayerDeathEvent e) {
        if (e.getKeepInventory() || e.getDrops().isEmpty()) return;
        Player p = e.getEntity();
        stat(p, "death", 1);
        Location l = p.getLocation();
        World w = l.getWorld();
        int y = Math.max(w.getMinHeight() + 1, Math.min(l.getBlockY(), w.getMaxHeight() - 1));
        Block b = w.getBlockAt(l.getBlockX(), y, l.getBlockZ());
        while (b.getY() < w.getMaxHeight() - 1 && (!b.isReplaceable() || graves.contains(id(b)))) b = b.getRelative(BlockFace.UP);
        if (!b.isReplaceable()) return;
        List<ItemStack> items = new ArrayList<>();
        for (ItemStack it : p.getInventory().getContents())
            items.add(it != null && it.containsEnchantment(Enchantment.VANISHING_CURSE) ? null : it);
        graves.set(id(b) + ".owner", p.getUniqueId().toString());
        graves.set(id(b) + ".items", items);
        saveGraves();
        b.setType(Material.CHEST);
        e.getDrops().clear();
        p.sendMessage("§e아이템 상자 위치: " + b.getX() + " " + b.getY() + " " + b.getZ() + " (우클릭해서 회수)");
    }
    void openGrave(Player p, Block b) {
        String k = id(b);
        if (!p.getUniqueId().toString().equals(graves.getString(k + ".owner")) && !p.isOp()) {
            p.sendMessage("§c다른 사람의 상자예요.");
            return;
        }
        List<?> items = graves.getList(k + ".items", List.of());
        PlayerInventory inv = p.getInventory();
        List<ItemStack> rest = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            if (!(items.get(i) instanceof ItemStack it)) continue;
            ItemStack now = inv.getItem(i);
            if (now == null || now.getType().isAir()) inv.setItem(i, it); else rest.add(it);
        }
        for (ItemStack it : rest)
            inv.addItem(it).values().forEach(x -> p.getWorld().dropItem(p.getLocation(), x));
        graves.set(k, null);
        saveGraves();
        b.setType(Material.AIR);
        p.playSound(p.getLocation(), Sound.ENTITY_ITEM_PICKUP, 1f, 1f);
    }

    @EventHandler public void graveBurn(BlockBurnEvent e) { if (graves.contains(id(e.getBlock()))) e.setCancelled(true); }
    @EventHandler public void graveChange(EntityChangeBlockEvent e) { if (graves.contains(id(e.getBlock()))) e.setCancelled(true); }

    // ───────── 밭(주크박스) · 작물 · 물뿌리개 ─────────
    ItemDisplay cropAt(Block soil) {
        Location l = soil.getLocation().add(0.5, 1.5, 0.5);
        for (Entity en : soil.getWorld().getNearbyEntities(l, 0.3, 0.3, 0.3))
            if (en instanceof ItemDisplay d && d.getPersistentDataContainer().has(key("type"), PersistentDataType.STRING)) return d;
        return null;
    }
    int num(Entity e, String k) { return e.getPersistentDataContainer().getOrDefault(key(k), PersistentDataType.INTEGER, 0); }
    void num(Entity e, String k, int v) { e.getPersistentDataContainer().set(key(k), PersistentDataType.INTEGER, v); }
    String type(Entity e) { return e.getPersistentDataContainer().get(key("type"), PersistentDataType.STRING); }
    void look(ItemDisplay d) { d.setItemStack(make(Material.PAPER, "crop", type(d) + "_stage" + num(d, "stage"), "display", "1")); }

    ItemDisplay wetAt(Block soil) {
        Location l = soil.getLocation().add(0.5, 1.005, 0.5);
        for (Entity en : soil.getWorld().getNearbyEntities(l, 0.3, 0.3, 0.3))
            if (en instanceof ItemDisplay d && d.getPersistentDataContainer().has(key("wet"), PersistentDataType.INTEGER)) return d;
        return null;
    }
    void water(Block soil) { // 젖은 상태는 3분 유지
        ItemDisplay d = wetAt(soil);
        if (d == null) {
            d = soil.getWorld().spawn(soil.getLocation().add(0.5, 1.005, 0.5), ItemDisplay.class);
            d.setItemStack(make(Material.PAPER, "wet", "wet_soil", "display", "1"));
        }
        num(d, "wet", 180);
    }

    void tick() {
        for (World w : getServer().getWorlds())
            for (ItemDisplay d : w.getEntitiesByClass(ItemDisplay.class)) {
                Block soil = d.getLocation().subtract(0, 0.5, 0).getBlock();
                if (d.getPersistentDataContainer().has(key("wet"), PersistentDataType.INTEGER)) {
                    int left = num(d, "wet") - 5;
                    if (left <= 0 || soil.getType() != Material.JUKEBOX) d.remove(); else num(d, "wet", left);
                    continue;
                }
                if (type(d) == null) continue;
                Crop c = crop(type(d));
                if (c == null) continue;
                soil = d.getLocation().subtract(0, 1, 0).getBlock();
                if (soil.getType() != Material.JUKEBOX) {
                    w.dropItemNaturally(d.getLocation(), seed(c));
                    d.remove();
                    continue;
                }
                if (num(d, "stage") >= 2) continue;
                boolean wet = wetAt(soil) != null;
                num(d, "total", num(d, "total") + 1);
                if (wet) num(d, "wetCount", num(d, "wetCount") + 1);
                int t = num(d, "time") + (wet ? 10 : 5);
                if (t >= c.seconds) {
                    num(d, "stage", num(d, "stage") + 1);
                    t = 0;
                    look(d);
                }
                num(d, "time", t);
            }
        for (Player p : getServer().getOnlinePlayers()) {
            PlayerInventory inv = p.getInventory();
            if (has(inv.getBoots(), "swift")) p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 140, 0, true, false));
            if (has(inv.getChestplate(), "vital")) p.addPotionEffect(new PotionEffect(PotionEffectType.HEALTH_BOOST, 140, 1, true, false));
        }
    }

    @EventHandler public void interact(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Block b = e.getClickedBlock();
        Player p = e.getPlayer();
        if (graves.contains(id(b))) { e.setCancelled(true); openGrave(p, b); return; }
        if (b.getType() != Material.JUKEBOX) return;
        ItemStack hand = p.getInventory().getItemInMainHand();
        ItemDisplay d = cropAt(b);
        if (tag(hand, "can") != null) {
            e.setCancelled(true);
            for (int x = -1; x <= 1; x++)
                for (int z = -1; z <= 1; z++) {
                    Block s = b.getRelative(x, 0, z);
                    if (s.getType() != Material.JUKEBOX) continue;
                    water(s);
                    s.getWorld().spawnParticle(Particle.SPLASH, s.getLocation().add(0.5, 1.1, 0.5), 15, 0.3, 0.05, 0.3);
                }
            p.playSound(p.getLocation(), Sound.ITEM_BUCKET_EMPTY, 0.6f, 1.6f);
            return;
        }
        Crop seedCrop = crop(tag(hand, "seed"));
        if (seedCrop != null) {
            e.setCancelled(true);
            if (d != null || !b.getRelative(BlockFace.UP).getType().isAir()) return;
            ItemDisplay n = b.getWorld().spawn(b.getLocation().add(0.5, 1.5, 0.5), ItemDisplay.class);
            n.getPersistentDataContainer().set(key("type"), PersistentDataType.STRING, seedCrop.id);
            look(n);
            hand.setAmount(hand.getAmount() - 1);
            return;
        }
        if (d != null) {
            e.setCancelled(true);
            if (num(d, "stage") < 2) {
                p.sendActionBar(Component.text(wetAt(b) == null ? "자라는 중 (물을 주면 2배 빨라요)" : "쑥쑥 자라는 중"));
                return;
            }
            Crop c = crop(type(d));
            int amount = 1 + (has(hand, "bounty") && Math.random() < 0.5 ? 1 : 0);
            double chance = 0.03 + 0.17 * num(d, "wetCount") / Math.max(1, num(d, "total"));
            for (int i = 0; i < amount; i++) {
                boolean gold = Math.random() < chance;
                b.getWorld().dropItemNaturally(d.getLocation(), fruit(c, gold));
                if (gold) stat(p, "gold", 1);
                if (gold) Bukkit.broadcast(Component.text("§6✦ " + p.getName() + "님이 황금 " + c.name + "을(를) 수확했어요!"));
            }
            d.remove();
            stat(p, "harvest", 1);
            if (Math.random() < 0.02) mole(b.getLocation().add(0.5, 1, 0.5));
        }
    }
    @EventHandler(ignoreCancelled = true) public void placeOnCrop(BlockPlaceEvent e) {
        Block below = e.getBlock().getRelative(BlockFace.DOWN);
        if (below.getType() == Material.JUKEBOX && cropAt(below) != null) e.setCancelled(true);
    }

    // ───────── 특수 인챈트 ─────────
    @EventHandler(ignoreCancelled = true) public void applyBook(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p) || e.getView().getTopInventory().getHolder() instanceof Shop
                || e.getView().getTopInventory().getHolder() instanceof Menu) return;
        String magic = tag(e.getCursor(), "book");
        ItemStack target = e.getCurrentItem();
        if (magic == null || target == null) return;
        for (Magic m : MAGICS) {
            if (!m.id.equals(magic) || !target.getType().name().endsWith(m.target) || has(target, m.id)) continue;
            ItemMeta meta = target.getItemMeta();
            meta.getPersistentDataContainer().set(key("magic_" + m.id), PersistentDataType.STRING, "1");
            List<Component> lore = meta.hasLore() ? new ArrayList<>(meta.lore()) : new ArrayList<>();
            lore.add(Component.text("§d✦ " + m.name));
            meta.lore(lore);
            meta.setEnchantmentGlintOverride(true);
            target.setItemMeta(meta);
            e.setCancelled(true);
            p.setItemOnCursor(null);
            p.playSound(p.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 1f, 1f);
        }
    }
    @EventHandler(ignoreCancelled = true) public void hit(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player p) || !(e.getEntity() instanceof LivingEntity target)) return;
        if (e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (has(hand, "vampire"))
            p.setHealth(Math.min(p.getHealth() + e.getFinalDamage() * 0.15, p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue()));
        if (has(hand, "thunder") && Math.random() < 0.15) {
            target.getWorld().strikeLightningEffect(target.getLocation());
            e.setDamage(e.getDamage() + 5);
        }
    }
    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH) public void breakBlock(BlockBreakEvent e) {
        Block b = e.getBlock();
        Player p = e.getPlayer();
        if (graves.contains(id(b))) { e.setCancelled(true); return; }
        if (b.getType() == Material.JUKEBOX) {
            ItemDisplay d = cropAt(b);
            if (d != null) { b.getWorld().dropItemNaturally(d.getLocation(), seed(crop(type(d)))); d.remove(); }
        }
        if (busy.contains(p.getUniqueId())) return;
        ItemStack hand = p.getInventory().getItemInMainHand();
        Material m = b.getType();
        boolean vein = has(hand, "vein") && (m.name().endsWith("_ORE") || m == Material.ANCIENT_DEBRIS);
        boolean timber = has(hand, "timber") && Tag.LOGS.isTagged(m);
        if (!vein && !timber) return;
        Deque<Block> queue = new ArrayDeque<>(List.of(b));
        Set<Block> found = new LinkedHashSet<>();
        while (!queue.isEmpty() && found.size() < 48) {
            Block cur = queue.poll();
            for (int x = -1; x <= 1; x++)
                for (int y = -1; y <= 1; y++)
                    for (int z = -1; z <= 1; z++) {
                        Block n = cur.getRelative(x, y, z);
                        if (n.getType() == m && !n.equals(b) && found.size() < 48 && found.add(n)) queue.add(n);
                    }
        }
        busy.add(p.getUniqueId());
        found.forEach(p::breakBlock);
        busy.remove(p.getUniqueId());
    }
    @EventHandler public void noCraft(PrepareItemCraftEvent e) {
        for (ItemStack it : e.getInventory().getMatrix())
            if (tag(it, "seed") != null || tag(it, "crop") != null || tag(it, "can") != null
                || tag(it, "fish") != null || tag(it, "use") != null) e.getInventory().setResult(null);
    }

    // ───────── 이벤트: 운석 · 현상수배 · 두더지 · 보물 낚시 ─────────
    Block star;
    Zombie bossMob;
    final Set<UUID> fighters = new HashSet<>();

    void say(String msg) { Bukkit.broadcast(Component.text(msg)); }
    void reward(Player p, int amount) { money(p, money(p) + amount); p.sendMessage("§a+" + amount + "원"); }
    Player anyone() {
        List<Player> list = new ArrayList<>(getServer().getOnlinePlayers());
        list.removeIf(p -> p.getWorld().getEnvironment() != World.Environment.NORMAL);
        return list.isEmpty() ? null : list.get((int) (Math.random() * list.size()));
    }
    Block ground(Location l, int min, int max) {
        double angle = Math.random() * Math.PI * 2, dist = min + Math.random() * (max - min);
        return l.getWorld().getHighestBlockAt((int) (l.getX() + Math.cos(angle) * dist),
            (int) (l.getZ() + Math.sin(angle) * dist)).getRelative(BlockFace.UP);
    }
    void clearStar() {
        if (star != null && star.getType() == Material.CRYING_OBSIDIAN) star.setType(Material.AIR);
        star = null;
    }
    @Override public void onDisable() {
        new ArrayList<>(pending.values()).forEach(Runnable::run);
        pending.clear();
        clearStar();
        if (bossMob != null) bossMob.remove();
    }
    void meteor() {
        Player p = anyone();
        if (p == null) return;
        clearStar();
        Block b = ground(p.getLocation(), 60, 150);
        if (!b.getType().isAir()) return;
        star = b;
        star.setType(Material.CRYING_OBSIDIAN);
        star.getWorld().strikeLightningEffect(star.getLocation());
        say("§b☄ 별똥별이 떨어졌다! 좌표 " + star.getX() + " " + star.getY() + " " + star.getZ() + " — 먼저 캐는 사람이 임자!");
    }
    void boss() {
        Player p = anyone();
        if (p == null || (bossMob != null && bossMob.isValid())) return;
        Block b = ground(p.getLocation(), 25, 40);
        fighters.clear();
        bossMob = b.getWorld().spawn(b.getLocation(), Zombie.class, z -> {
            z.customName(Component.text("§c현상수배: 밭 도둑 대장"));
            z.setCustomNameVisible(true);
            z.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).setBaseValue(150);
            z.setHealth(150);
            z.setAdult();
            z.setGlowing(true);
            z.setRemoveWhenFarAway(false);
            z.getEquipment().setHelmet(new ItemStack(Material.GOLDEN_HELMET));
            z.getEquipment().setHelmetDropChance(0);
        });
        say("§c⚔ 밭 도둑 대장 출현! 좌표 " + b.getX() + " " + b.getY() + " " + b.getZ() + " — 같이 잡으면 전원 1000원!");
    }
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true) public void mineStar(BlockBreakEvent e) {
        if (star == null || !e.getBlock().equals(star)) return;
        e.setCancelled(true);
        clearStar();
        Player p = e.getPlayer();
        Magic m = MAGICS.get((int) (Math.random() * MAGICS.size()));
        p.getInventory().addItem(book(m)).values().forEach(x -> p.getWorld().dropItem(p.getLocation(), x));
        reward(p, 500);
        stat(p, "meteor", 1);
        say("§b" + p.getName() + "님이 별똥별에서 [" + m.name + "] 책을 얻었어요!");
    }
    @EventHandler(ignoreCancelled = true) public void bossHit(EntityDamageByEntityEvent e) {
        if (bossMob == null || !e.getEntity().equals(bossMob)) return;
        Entity from = e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player sh ? sh : e.getDamager();
        if (from instanceof Player p) fighters.add(p.getUniqueId());
    }
    @EventHandler public void eventDeath(EntityDeathEvent e) {
        LivingEntity dead = e.getEntity();
        if (dead.equals(bossMob)) {
            for (UUID u : fighters) {
                Player p = Bukkit.getPlayer(u);
                if (p != null) { reward(p, 1000); stat(p, "boss", 1); }
            }
            say("§a밭 도둑 대장을 물리쳤다!");
            bossMob = null;
        } else if (dead.getScoreboardTags().contains("mole") && dead.getKiller() != null) {
            e.getDrops().clear();
            reward(dead.getKiller(), 300);
            stat(dead.getKiller(), "mole", 1);
            say("§e" + dead.getKiller().getName() + "님이 황금 두더지를 잡았어요!");
        }
    }
    void mole(Location l) {
        Rabbit r = l.getWorld().spawn(l, Rabbit.class, x -> {
            x.customName(Component.text("§6황금 두더지"));
            x.setCustomNameVisible(true);
            x.setGlowing(true);
            x.addScoreboardTag("mole");
            x.setPersistent(false);
        });
        getServer().getScheduler().runTaskLater(this, () -> { if (r.isValid()) r.remove(); }, 400L);
        say("§e황금 두더지가 나타났다! 20초 안에 잡으면 300원!");
    }
    @EventHandler(ignoreCancelled = true) public void fishing(PlayerFishEvent e) {
        if (e.getState() != PlayerFishEvent.State.CAUGHT_FISH) return;
        Player p = e.getPlayer();
        ItemStack rod = p.getInventory().getItemInMainHand();
        if (rod.getType() != Material.FISHING_ROD) rod = p.getInventory().getItemInOffHand();
        if (e.getCaught() instanceof Item caught) {
            caught.setItemStack(catchFish(p, rod));
            if (has(rod, "double") && Math.random() < 0.25)
                p.getInventory().addItem(catchFish(p, rod)).values().forEach(x -> p.getWorld().dropItem(p.getLocation(), x));
        }
        if (Math.random() >= 0.1) return;
        double roll = Math.random();
        if (roll < 0.05) {
            Magic m = MAGICS.get((int) (Math.random() * MAGICS.size()));
            p.getInventory().addItem(book(m)).values().forEach(x -> p.getWorld().dropItem(p.getLocation(), x));
            say("§d" + p.getName() + "님이 낚시로 [" + m.name + "] 책을 건졌어요!");
        } else if (roll < 0.8) {
            p.sendMessage("§e보물 상자를 건졌다!");
            reward(p, 100 + (int) (Math.random() * 300));
        } else {
            p.sendMessage("§7낡은 상자를 건졌는데... 좀비가 튀어나왔다!");
            p.getWorld().spawn(p.getLocation().add(1, 0, 1), Drowned.class);
        }
    }

    // ───────── 물고기 · 경험치 구슬 · 귀환서 ─────────
    ItemStack catchFish(Player p, ItemStack rod) {
        boolean lucky = has(rod, "lucky");
        int total = FISHES.stream().mapToInt(x -> x.weight * (lucky && x.rare ? 3 : 1)).sum();
        int roll = (int) (Math.random() * total);
        Fish fish = FISHES.get(0);
        for (Fish x : FISHES) {
            roll -= x.weight * (lucky && x.rare ? 3 : 1);
            if (roll < 0) { fish = x; break; }
        }
        double r = Math.pow(Math.random(), has(rod, "giant") ? 0.8 : 2); // 큰 놈일수록 드묾
        int size = fish.min + (int) Math.round((fish.max - fish.min) * r);
        int price = (int) (fish.price * (0.5 + 1.5 * r));
        String grade = r > 0.9 ? "§6[월척] " : r > 0.6 ? "§b[대] " : "§f";
        ItemStack it = make(Material.PAPER, grade + fish.name + " " + size + "cm", fish.id, "fish", fish.id);
        ItemMeta meta = it.getItemMeta();
        meta.getPersistentDataContainer().set(key("price"), PersistentDataType.INTEGER, price);
        meta.lore(List.of(Component.text("§7판매가 " + price + "원")));
        it.setItemMeta(meta);
        if (r > 0.9 || fish.id.equals("goldkoi"))
            say("§6🎣 " + p.getName() + "님이 " + fish.name + " " + size + "cm를 낚았어요!");
        ranks.set(p.getUniqueId() + ".size", Math.max(stat(p.getUniqueId(), "size"), size));
        stat(p, "fish", 1);
        if (fish.id.equals("goldkoi")) first(p, "dragon");
        return it;
    }
    int value(ItemStack it) {
        if (tag(it, "fish") != null)
            return it.getItemMeta().getPersistentDataContainer().getOrDefault(key("price"), PersistentDataType.INTEGER, 0) * it.getAmount();
        Crop c = crop(tag(it, "crop"));
        if (c == null) return 0;
        return c.price * it.getAmount() * (tag(it, "gold") != null ? 3 : 1) * (c == special() ? 2 : 1);
    }
    ItemStack orb() { return make(Material.PAPER, "§a경험치 구슬 (우클릭)", "xp_orb", "use", "orb"); }
    ItemStack scroll() { return make(Material.PAPER, "§d귀환서 (우클릭)", "scroll", "use", "scroll"); }

    final Set<UUID> returning = new HashSet<>();
    @EventHandler public void useItem(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Player p = e.getPlayer();
        if (e.getClickedBlock() != null && graves.contains(id(e.getClickedBlock()))) return;
        ItemStack hand = p.getInventory().getItemInMainHand();
        String use = tag(hand, "use");
        if (use == null) return;
        e.setCancelled(true);
        if (use.equals("orb")) {
            hand.setAmount(hand.getAmount() - 1);
            p.giveExp(100);
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.4f);
            return;
        }
        if (!returning.add(p.getUniqueId())) return;
        Location start = p.getLocation();
        p.sendMessage("§d3초 뒤 귀환해요. 움직이지 마세요!");
        getServer().getScheduler().runTaskLater(this, () -> {
            returning.remove(p.getUniqueId());
            if (!p.isOnline() || p.isDead()) return;
            if (!p.getWorld().equals(start.getWorld()) || p.getLocation().distanceSquared(start) > 0.5) {
                p.sendMessage("§c움직여서 취소됐어요.");
                return;
            }
            ItemStack now = p.getInventory().getItemInMainHand();
            if (!"scroll".equals(tag(now, "use"))) return;
            now.setAmount(now.getAmount() - 1);
            p.teleport(getServer().getWorlds().get(0).getSpawnLocation().add(0.5, 0, 0.5));
        }, 60L);
    }

    // ───────── 돈 쓰는 곳: 강화 · 뽑기 · 칭호 ─────────
    boolean pay(Player p, int price) {
        if (money(p) < price) { p.sendMessage("§c돈이 부족해요. (필요: " + price + "원)"); return false; }
        money(p, money(p) - price);
        return true;
    }
    void upgrade(Player p) { // 실패해도 장비는 안 깨짐, 돈만 사라짐
        ItemStack it = p.getInventory().getItemInMainHand();
        String n = it.getType().name();
        Enchantment en = n.endsWith("_SWORD") || n.endsWith("_AXE") ? Enchantment.SHARPNESS
            : n.endsWith("_PICKAXE") || n.endsWith("_SHOVEL") ? Enchantment.EFFICIENCY
            : n.endsWith("_HELMET") || n.endsWith("_CHESTPLATE") || n.endsWith("_LEGGINGS") || n.endsWith("_BOOTS") ? Enchantment.PROTECTION
            : null;
        if (en == null) { p.sendMessage("§c검, 도끼, 곡괭이, 삽, 갑옷을 손에 들어주세요."); return; }
        int level = it.getEnchantmentLevel(en);
        if (level >= 10) { p.sendMessage("§e이미 최고 단계예요."); return; }
        if (!pay(p, 1500 * (level + 1))) return;
        if (Math.random() < 0.95 - 0.08 * level) {
            it.addUnsafeEnchantment(en, level + 1);
            if (level + 1 == 10) first(p, "smith");
            p.sendMessage("§a강화 성공! +" + (level + 1));
            p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_USE, 1f, 1.2f);
            if (level + 1 >= 8) say("§6⚒ " + p.getName() + "님이 +" + (level + 1) + " 강화에 성공했어요!");
        } else {
            p.sendMessage("§c강화 실패...");
            p.playSound(p.getLocation(), Sound.ENTITY_ITEM_BREAK, 1f, 0.8f);
        }
    }
    // ── 뽑기: 룰렛 연출 ──
    static class Menu implements InventoryHolder {
        Inventory inv;
        boolean titles;
        public Inventory getInventory() { return inv; }
    }
    record Prize(int weight, int tier, String name, ItemStack icon, java.util.function.Consumer<Player> give) {}
    final Map<UUID, Runnable> pending = new HashMap<>();

    void giveItem(Player p, ItemStack it) {
        p.getInventory().addItem(it).values().forEach(x -> p.getWorld().dropItem(p.getLocation(), x));
    }
    Prize item(int weight, int tier, String name, ItemStack it) {
        return new Prize(weight, tier, name, it, p -> giveItem(p, it.clone()));
    }
    Prize cash(int weight, int tier, int amount) {
        return new Prize(weight, tier, amount + "원", new ItemStack(Material.GOLD_INGOT), p -> reward(p, amount));
    }
    ItemStack many(ItemStack it, int n) { it.setAmount(n); return it; }
    List<Prize> prizes() { // 등급: 0 일반, 1 희귀, 2 영웅, 3 전설
        List<Prize> list = new ArrayList<>(List.of(
            item(12, 0, "경험치 구슬 5개", many(orb(), 5)),
            item(10, 0, "귀환서 8개", many(scroll(), 8)),
            item(12, 0, "황금 당근 32개", new ItemStack(Material.GOLDEN_CARROT, 32)),
            item(10, 0, "파인애플 씨앗 16개", many(seed(crop("pineapple")), 16)),
            item(10, 0, "밭 10개", new ItemStack(Material.JUKEBOX, 10)),
            cash(10, 0, 5000),
            item(8, 1, "다이아몬드 8개", new ItemStack(Material.DIAMOND, 8)),
            item(7, 1, "황금 사과 8개", new ItemStack(Material.GOLDEN_APPLE, 8)),
            item(6, 1, "불사의 토템", new ItemStack(Material.TOTEM_OF_UNDYING)),
            cash(5, 1, 15000),
            item(3, 2, "네더라이트 주괴", new ItemStack(Material.NETHERITE_INGOT)),
            item(2, 2, "마법이 부여된 황금 사과", new ItemStack(Material.ENCHANTED_GOLDEN_APPLE)),
            cash(1, 3, 100000),
            item(1, 3, "겉날개", new ItemStack(Material.ELYTRA))));
        for (Magic m : MAGICS) list.add(item(1, 2, "특수 인챈트: " + m.name, book(m)));
        return list;
    }
    Prize draw(List<Prize> list) {
        int roll = (int) (Math.random() * list.stream().mapToInt(Prize::weight).sum());
        for (Prize x : list) { roll -= x.weight; if (roll < 0) return x; }
        return list.get(0);
    }
    static final String[] TIER = {"§f[일반] ", "§b[희귀] ", "§d[영웅] ", "§6§l[전설] "};
    static final Material[] PANE = {Material.WHITE_STAINED_GLASS_PANE, Material.LIGHT_BLUE_STAINED_GLASS_PANE,
        Material.MAGENTA_STAINED_GLASS_PANE, Material.ORANGE_STAINED_GLASS_PANE};

    ItemStack icon(Prize x) {
        ItemStack it = x.icon.clone();
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Component.text(TIER[x.tier] + x.name));
        it.setItemMeta(meta);
        return it;
    }
    void gacha(Player p) {
        UUID uid = p.getUniqueId();
        if (pending.containsKey(uid) || !pay(p, 10000)) return;
        List<Prize> list = prizes();
        Prize win = draw(list);
        Menu menu = new Menu();
        menu.inv = Bukkit.createInventory(menu, 27, Component.text("✦ 두근두근 뽑기 ✦"));
        List<Prize> reel = new ArrayList<>();
        for (int i = 0; i < 40; i++) reel.add(draw(list));
        reel.set(34, win); // 마지막에 가운데(13번 칸)에 오는 자리
        pending.put(uid, () -> {
            win.give.accept(p);
            stat(p, "gacha", 1);
            if (win.tier == 3) first(p, "heaven");
        });
        Bukkit.getScheduler().runTask(this, () -> p.openInventory(menu.inv));
        spin(p, menu, reel, win, 0);
    }
    void spin(Player p, Menu menu, List<Prize> reel, Prize win, int step) {
        if (!pending.containsKey(p.getUniqueId())) return;
        for (int i = 0; i < 9; i++) {
            Prize x = reel.get(step + i);
            menu.inv.setItem(9 + i, icon(x));
            menu.inv.setItem(i, new ItemStack(i == 4 ? Material.HOPPER : PANE[x.tier]));
            menu.inv.setItem(18 + i, new ItemStack(PANE[x.tier]));
        }
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 0.8f + step * 0.03f);
        if (step < 30) { // 점점 느려짐
            getServer().getScheduler().runTaskLater(this, () -> spin(p, menu, reel, win, step + 1), 1 + step * step / 100);
            return;
        }
        getServer().getScheduler().runTaskLater(this, () -> finish(p, win), 20L);
    }
    void finish(Player p, Prize win) {
        Runnable give = pending.remove(p.getUniqueId());
        if (give == null) return;
        give.run();
        p.showTitle(net.kyori.adventure.title.Title.title(
            Component.text(TIER[win.tier]), Component.text("§f" + win.name)));
        p.playSound(p.getLocation(), win.tier >= 2 ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
        p.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, p.getLocation().add(0, 1, 0), 20 + win.tier * 40, 0.5, 0.8, 0.5, 0.2);
        for (int i = 0; i < win.tier; i++) firework(p.getLocation(), win.tier);
        if (win.tier >= 2) say("§e" + p.getName() + "님이 뽑기에서 " + TIER[win.tier] + "§f" + win.name + "§e 획득!");
    }
    void firework(Location l, int tier) {
        Color color = tier == 3 ? Color.ORANGE : tier == 2 ? Color.FUCHSIA : Color.AQUA;
        l.getWorld().spawn(l, Firework.class, fw -> {
            var meta = fw.getFireworkMeta();
            meta.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.STAR).withColor(color).withTrail().build());
            meta.setPower(1);
            fw.setFireworkMeta(meta);
            fw.addScoreboardTag("show");
        });
    }
    @EventHandler public void showDamage(EntityDamageByEntityEvent e) {
        if (e.getDamager().getScoreboardTags().contains("show")) e.setCancelled(true);
    }
    @EventHandler public void quit(PlayerQuitEvent e) { // 뽑는 중에 나가도 상품은 지급
        Runnable give = pending.remove(e.getPlayer().getUniqueId());
        if (give != null) give.run();
    }

    // ── 칭호: 업적으로 자동 획득 ──
    // kind: "get" 달성하면 누구나 / "top" 1등 한 명(뺏길 수 있음) / "first" 서버 최초 한 명(영구)
    record Title(String id, String name, String kind, String stat, int need, String how) {}
    static final List<Title> TITLES = List.of(
        new Title("farmer", "§a농부", "get", "harvest", 100, "작물 100번 수확"),
        new Title("landlord", "§2대농장주", "get", "harvest", 1000, "작물 1000번 수확"),
        new Title("angler", "§b강태공", "get", "fish", 50, "물고기 50마리"),
        new Title("ocean", "§3바다의 지배자", "get", "fish", 500, "물고기 500마리"),
        new Title("gold", "§6황금손", "get", "gold", 20, "황금 작물 20개"),
        new Title("hunter", "§c현상금 사냥꾼", "get", "boss", 5, "밭 도둑 대장 5번 토벌"),
        new Title("star", "§d별 수집가", "get", "meteor", 3, "별똥별 3번 차지"),
        new Title("mole", "§e두더지 잡이", "get", "mole", 5, "황금 두더지 5마리"),
        new Title("gambler", "§5뽑기 중독", "get", "gacha", 20, "뽑기 20번"),
        new Title("phoenix", "§7불사조", "get", "death", 30, "30번 부활"),
        new Title("rich", "§e자산가", "get", "money", 100000, "소지금 100,000원"),
        new Title("king_money", "§6§l♛ 재벌", "top", "money", 200000, "소지금 서버 1등 (20만원 이상)"),
        new Title("king_farm", "§a§l♛ 농사의 신", "top", "harvest", 500, "수확 횟수 서버 1등 (500 이상)"),
        new Title("king_fish", "§b§l♛ 낚시왕", "top", "size", 200, "가장 큰 물고기 서버 1등 (200cm 이상)"),
        new Title("king_boss", "§c§l♛ 토벌대장", "top", "boss", 10, "대장 토벌 서버 1등 (10번 이상)"),
        new Title("smith", "§d§l★ 전설의 대장장이", "first", "", 0, "서버 최초 +10 강화"),
        new Title("dragon", "§e§l★ 용왕의 선택", "first", "", 0, "서버 최초 황금 비단잉어"),
        new Title("heaven", "§5§l★ 하늘이 내린 자", "first", "", 0, "서버 최초 뽑기 전설 등급"));

    int stat(UUID u, String k) { return ranks.getInt(u + "." + k); }
    boolean owns(Player p, Title t) {
        if (!t.kind.equals("get")) return p.getUniqueId().toString().equals(ranks.getString("unique." + t.id));
        return ranks.getBoolean(p.getUniqueId() + ".got." + t.id);
    }
    void saveRanks() {
        try { ranks.save(moneyFile); } catch (IOException ex) { getLogger().severe("기록 저장 실패: " + ex.getMessage()); }
    }
    void stat(Player p, String k, int add) {
        ranks.set(p.getUniqueId() + "." + k, stat(p.getUniqueId(), k) + add);
        check(p);
    }
    void check(Player p) {
        UUID u = p.getUniqueId();
        ranks.set(u + ".name", p.getName());
        for (Title t : TITLES) {
            if (t.kind.equals("first") || stat(u, t.stat) < t.need || owns(p, t)) continue;
            if (t.kind.equals("get")) {
                ranks.set(u + ".got." + t.id, true);
                celebrate(p, t);
                continue;
            }
            String old = ranks.getString("unique." + t.id);
            if (old != null && stat(u, t.stat) <= stat(UUID.fromString(old), t.stat)) continue; // 더 높아야 뺏음
            ranks.set("unique." + t.id, u.toString());
            celebrate(p, t);
            Player loser = old == null ? null : Bukkit.getPlayer(UUID.fromString(old));
            if (loser != null) {
                loser.sendMessage("§c" + t.name + " §c칭호를 빼앗겼어요!");
                applyTitle(loser);
            }
        }
        saveRanks();
    }
    void first(Player p, String id) {
        if (ranks.contains("unique." + id)) return;
        ranks.set("unique." + id, p.getUniqueId().toString());
        saveRanks();
        TITLES.stream().filter(t -> t.id.equals(id)).forEach(t -> celebrate(p, t));
    }
    void celebrate(Player p, Title t) {
        say("§e" + p.getName() + "님이 칭호 " + t.name + " §e획득!");
        p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        if (!t.kind.equals("get")) firework(p.getLocation(), 3);
    }
    void applyTitle(Player p) {
        String id = ranks.getString(p.getUniqueId() + ".title", "");
        String prefix = TITLES.stream().filter(t -> t.id.equals(id) && owns(p, t))
            .map(t -> t.name + " §f").findFirst().orElse("");
        p.displayName(Component.text(prefix + p.getName()));
        p.playerListName(Component.text(prefix + p.getName()));
    }
    void titleMenu(Player p) {
        Menu menu = new Menu();
        menu.titles = true;
        menu.inv = Bukkit.createInventory(menu, 27, Component.text("칭호 (클릭해서 장착)"));
        for (int i = 0; i < TITLES.size(); i++) {
            Title t = TITLES.get(i);
            ItemStack it = new ItemStack(owns(p, t) ? Material.NAME_TAG : Material.GRAY_DYE);
            ItemMeta meta = it.getItemMeta();
            meta.displayName(Component.text(t.name));
            String holder = t.kind.equals("get") ? null : ranks.getString("unique." + t.id);
            List<Component> lore = new ArrayList<>(List.of(Component.text("§7" + t.how)));
            if (holder != null) lore.add(Component.text("§7현재 주인: " + ranks.getString(holder + ".name")));
            meta.lore(lore);
            it.setItemMeta(meta);
            menu.inv.setItem(i, it);
        }
        Bukkit.getScheduler().runTask(this, () -> p.openInventory(menu.inv));
    }
    @EventHandler public void menuClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Menu menu)) return;
        e.setCancelled(true);
        Player p = (Player) e.getWhoClicked();
        int slot = e.getRawSlot();
        if (!menu.titles || slot < 0 || slot >= TITLES.size() || !owns(p, TITLES.get(slot))) return;
        ranks.set(p.getUniqueId() + ".title", TITLES.get(slot).id);
        saveRanks();
        applyTitle(p);
        p.sendMessage("§a칭호 장착: " + TITLES.get(slot).name);
    }
    @EventHandler public void menuDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Menu) e.setCancelled(true);
    }

    // ───────── 돈 · 상점 ─────────
    int money(Player p) { return p.getPersistentDataContainer().getOrDefault(key("money"), PersistentDataType.INTEGER, 0); }
    void money(Player p, int v) {
        p.getPersistentDataContainer().set(key("money"), PersistentDataType.INTEGER, v);
        ranks.set(p.getUniqueId() + ".name", p.getName());
        ranks.set(p.getUniqueId() + ".money", v);
        check(p);
    }
    @EventHandler public void join(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (!p.hasPlayedBefore()) {
            money(p, 500);
            p.getInventory().addItem(new ItemStack(Material.JUKEBOX, 4), can());
        }
        applyTitle(p);
        String day = today().toString();
        if (!day.equals(p.getPersistentDataContainer().get(key("day"), PersistentDataType.STRING))) {
            p.getPersistentDataContainer().set(key("day"), PersistentDataType.STRING, day);
            money(p, money(p) + 200);
            p.sendMessage("§a출석 보상 200원!");
        }
        p.sendMessage("§e오늘의 인기 작물: " + special().name + " (판매가 2배)");
    }

    static class Shop implements InventoryHolder {
        Inventory inv;
        final Map<Integer, ItemStack> goods = new HashMap<>();
        final Map<Integer, Integer> cost = new HashMap<>();
        public Inventory getInventory() { return inv; }
    }
    void sellSlot(Shop s, int slot, ItemStack item, int price) {
        ItemStack icon = item.clone();
        ItemMeta meta = icon.getItemMeta();
        meta.lore(List.of(Component.text("§6" + price + "원")));
        icon.setItemMeta(meta);
        s.inv.setItem(slot, icon);
        s.goods.put(slot, item);
        s.cost.put(slot, price);
    }
    @Override public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) return true;
        if (cmd.getName().equals("money")) { p.sendMessage("§6소지금: " + money(p) + "원"); return true; }
        if (cmd.getName().equals("rank")) {
            p.sendMessage("§e=== 부자 랭킹 ===");
            var top = ranks.getKeys(false).stream().filter(k -> ranks.contains(k + ".money"))
                .sorted(Comparator.comparingInt((String k) -> ranks.getInt(k + ".money")).reversed()).limit(10).toList();
            for (int i = 0; i < top.size(); i++)
                p.sendMessage((i + 1) + "위 " + ranks.getString(top.get(i) + ".name") + " - " + ranks.getInt(top.get(i) + ".money") + "원");
            return true;
        }
        if (cmd.getName().equals("event")) {
            if (args.length > 0 && args[0].equals("boss")) boss(); else meteor();
            return true;
        }
        switch (cmd.getName()) {
            case "upgrade" -> { upgrade(p); return true; }
            case "gacha" -> { gacha(p); return true; }
            case "title" -> { titleMenu(p); return true; }
            case "send" -> {
                Player to = args.length == 2 ? Bukkit.getPlayerExact(args[0]) : null;
                int amount = args.length == 2 && args[1].matches("\\d{1,8}") ? Integer.parseInt(args[1]) : 0;
                if (to == null || to == p || amount <= 0) { p.sendMessage("§c사용법: /송금 닉네임 금액"); return true; }
                if (pay(p, amount)) { reward(to, amount); p.sendMessage("§a" + to.getName() + "님에게 " + amount + "원을 보냈어요."); }
                return true;
            }
            default -> { }
        }
        Shop s = new Shop();
        s.inv = Bukkit.createInventory(s, 54, Component.text("상점 | 오늘 2배: " + special().name));
        for (int i = 0; i < CROPS.size(); i++) sellSlot(s, i, seed(CROPS.get(i)), CROPS.get(i).seed);
        sellSlot(s, 9, new ItemStack(Material.JUKEBOX), 150);
        sellSlot(s, 10, can(), 300);
        sellSlot(s, 11, orb(), 800);
        sellSlot(s, 12, scroll(), 500);
        s.inv.setItem(35, make(Material.EMERALD, "§a작물·물고기 모두 팔기", null, "button", "sell"));
        for (int i = 0; i < MAGICS.size(); i++) sellSlot(s, 18 + i, book(MAGICS.get(i)), MAGICS.get(i).price);
        s.inv.setItem(45, make(Material.ANVIL, "§e장비 강화 (손에 든 장비)", null, "button", "up"));
        s.inv.setItem(46, make(Material.CHEST, "§d뽑기 10000원", null, "button", "gacha"));
        s.inv.setItem(47, make(Material.NAME_TAG, "§b칭호 도감", null, "button", "title"));
        p.openInventory(s.inv);
        return true;
    }
    @EventHandler public void shopClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Shop s)) return;
        e.setCancelled(true);
        Player p = (Player) e.getWhoClicked();
        if (e.getClickedInventory() == e.getView().getTopInventory()) {
            if (e.getSlot() == 35) {
                int gain = 0;
                ItemStack[] bag = p.getInventory().getStorageContents();
                for (int i = 0; i < bag.length; i++) {
                    int v = value(bag[i]);
                    if (v > 0) { gain += v; p.getInventory().setItem(i, null); }
                }
                money(p, money(p) + gain);
                p.sendMessage("§a+" + gain + "원");
            } else if (e.getSlot() == 45) { upgrade(p); }
            else if (e.getSlot() == 46) { gacha(p); }
            else if (e.getSlot() == 47) { titleMenu(p); }
            else {
                ItemStack item = s.goods.get(e.getSlot());
                if (item == null) return;
                int price = s.cost.get(e.getSlot());
                if (money(p) < price) { p.sendMessage("§c돈이 부족해요."); return; }
                if (p.getInventory().firstEmpty() < 0) { p.sendMessage("§c인벤토리가 가득 찼어요."); return; }
                money(p, money(p) - price);
                p.getInventory().addItem(item.clone());
            }
        } else {
            int gain = value(e.getCurrentItem());
            if (gain == 0) return;
            money(p, money(p) + gain);
            e.setCurrentItem(null);
            p.sendMessage("§a+" + gain + "원");
        }
        p.sendActionBar(Component.text("§6소지금: " + money(p) + "원"));
    }
    @EventHandler public void shopDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Shop) e.setCancelled(true);
    }
}
