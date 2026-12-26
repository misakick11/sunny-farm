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
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;

public class SunnyFarm extends JavaPlugin implements Listener {

    // id, 이름, 씨앗값, 판매가, 단계당 성장 시간(초)
    record Crop(String id, String name, int seed, int price, int seconds) {}
    static final List<Crop> CROPS = List.of(
        new Crop("strawberry", "딸기", 50, 70, 180),
        new Crop("tomato", "토마토", 50, 85, 270),
        new Crop("corn", "옥수수", 50, 100, 360),
        new Crop("eggplant", "가지", 50, 130, 540),
        new Crop("grape", "포도", 50, 160, 720),
        new Crop("pineapple", "파인애플", 50, 220, 1080));

    // id, 이름, 대상(이름 끝, 쉼표 구분), 최대 레벨, 설명
    record Magic(String id, String name, String target, int max, String how) {
        boolean fits(Material m) { return Arrays.stream(target.split(",")).anyMatch(t -> m.name().endsWith(t)); }
    }
    static final List<Magic> MAGICS = List.of(
        new Magic("vampire", "흡혈", "_SWORD", 3, "준 피해의 8/16/24% 회복"),
        new Magic("thunder", "벼락", "_SWORD", 3, "10/20/30% 확률로 벼락"),
        new Magic("poison", "맹독", "_SWORD", 3, "적을 중독시킴"),
        new Magic("flame", "화염", "_SWORD", 3, "적을 불태움"),
        new Magic("execute", "처형", "_SWORD,_AXE", 3, "체력 30% 아래 적에게 추가 피해"),
        new Magic("crit", "치명타", "_SWORD,_AXE", 3, "10/20/30% 확률로 1.5배"),
        new Magic("timber", "벌목", "_AXE", 3, "한 번에 16/48/96개"),
        new Magic("vein", "광맥 채굴", "_PICKAXE", 3, "한 번에 16/32/64개"),
        new Magic("haste", "가속", "_PICKAXE", 3, "채굴 속도 증가"),
        new Magic("smelt", "자동 제련", "_PICKAXE", 3, "40/70/100% 확률로 구워서 나옴"),
        new Magic("miner", "광부의 행운", "_PICKAXE", 3, "광석 추가 획득"),
        new Magic("bounty", "풍작", "_HOE", 3, "30/60/100% 확률로 작물 +1"),
        new Magic("replant", "자동 재심기", "_HOE", 3, "25/50/75% 확률로 다시 심어짐"),
        new Magic("midas", "황금 손길", "_HOE", 3, "황금 작물 확률 증가"),
        new Magic("giant", "대어", "FISHING_ROD", 3, "큰 물고기 확률 증가"),
        new Magic("lucky", "월척 행운", "FISHING_ROD", 3, "희귀 물고기 확률 증가"),
        new Magic("double", "쌍끌이", "FISHING_ROD", 3, "15/25/40% 확률로 두 마리"),
        new Magic("treasure", "보물 사냥", "FISHING_ROD", 3, "보물 상자 확률 증가"),
        new Magic("frost", "빙결", "_SWORD,_AXE", 3, "적을 느리게 만듦"),
        new Magic("bounty_hunter", "현상금", "_SWORD", 3, "몬스터 처치 시 5/10/15원"),
        new Magic("magnet", "자석", "_PICKAXE,_AXE,_SHOVEL", 1, "캔 것이 바로 가방으로"),
        new Magic("wisdom", "지혜", "_PICKAXE,_SHOVEL", 3, "광석을 캘 때 경험치 추가"),
        new Magic("pocket", "농부의 주머니", "_HOE", 3, "수확할 때 10/20/30% 확률로 10원"),
        new Magic("haggle", "흥정", "FISHING_ROD", 3, "낚은 물고기 판매가 +10/20/30%"),
        new Magic("study", "낚시 수련", "FISHING_ROD", 3, "낚을 때 경험치 추가"),
        new Magic("full", "든든함", "_HELMET", 3, "30/60/90% 확률로 배고픔 안 줄어듦"),
        new Magic("regen", "재생", "_CHESTPLATE", 3, "체력이 천천히 회복"),
        new Magic("antidote", "해독", "_LEGGINGS", 1, "독 · 위더에 안 걸림"),
        new Magic("dolphin", "물갈퀴", "_BOOTS", 1, "헤엄이 빨라짐"),
        new Magic("night", "야간 투시", "_HELMET", 1, "밤에도 잘 보임"),
        new Magic("breath", "수중 호흡", "_HELMET", 1, "물속에서 숨쉬기"),
        new Magic("vital", "생명력", "_CHESTPLATE", 3, "하트 +2/4/6"),
        new Magic("thorns", "반격", "_CHESTPLATE", 3, "15/30/45% 확률로 반격"),
        new Magic("guard", "수호", "_LEGGINGS", 3, "받는 피해 감소"),
        new Magic("fireproof", "화염 저항", "_LEGGINGS", 1, "불에 안 탐"),
        new Magic("swift", "신속", "_BOOTS", 3, "이동 속도 증가"),
        new Magic("jump", "도약", "_BOOTS", 3, "점프력 증가"),
        new Magic("feather", "깃털 착지", "_BOOTS", 3, "낙하 피해 30/60/90% 감소"));

    // id, 이름, 최소cm, 최대cm, 기본가, 출현 가중치, 희귀 여부
    record Fish(String id, String name, int min, int max, int price, int weight, boolean rare) {}
    static final List<Fish> FISHES = List.of(
        new Fish("crucian", "붕어", 10, 35, 105, 30, false),
        new Fish("mackerel", "고등어", 20, 50, 155, 25, false),
        new Fish("carp", "잉어", 30, 90, 210, 18, false),
        new Fish("salmon", "연어", 40, 100, 310, 12, false),
        new Fish("catfish", "메기", 30, 120, 350, 10, false),
        new Fish("puffer", "복어", 15, 45, 525, 7, true),
        new Fish("eel", "장어", 40, 130, 625, 6, true),
        new Fish("tuna", "참치", 80, 250, 1050, 4, true),
        new Fish("swordfish", "황새치", 120, 300, 1575, 2, true),
        new Fish("goldkoi", "황금 비단잉어", 30, 100, 5250, 1, true));

    NamespacedKey key(String s) { return new NamespacedKey(this, s); }
    File graveFile, moneyFile;
    YamlConfiguration ranks;
    YamlConfiguration graves;
    final Set<UUID> busy = new HashSet<>();

    @Override public void onEnable() {
        getDataFolder().mkdirs();
        getServer().setSpawnRadius(0); // 바닐라 스폰 보호는 OP 아닌 사람의 우클릭까지 막아서 끔 (/protect 가 대신함)
        graveFile = new File(getDataFolder(), "graves.yml");
        graves = YamlConfiguration.loadConfiguration(graveFile);
        moneyFile = new File(getDataFolder(), "money.yml");
        ranks = YamlConfiguration.loadConfiguration(moneyFile);
        getServer().getPluginManager().registerEvents(this, this);
        Bukkit.removeRecipe(NamespacedKey.minecraft("jukebox"));
        getServer().getWorlds().forEach(w -> w.getEntities().forEach(this::removeOldBoss));
        setupRooms();
        eagle = new Eagle(this);
        getServer().getPluginManager().registerEvents(eagle, this);
        getServer().getScheduler().runTaskTimer(this, this::tick, 100L, 100L);
        getServer().getScheduler().runTaskTimer(this, () -> getServer().getOnlinePlayers().forEach(this::refresh), 10L, 10L);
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
    static final int CAN_MAX = 10;
    ItemStack can() {
        ItemStack it = make(Material.FLINT, "§b물뿌리개 (3x3)", "watering_can", "can", "1");
        setWater(it, CAN_MAX);
        return it;
    }
    void setWater(ItemStack it, int water) { // 내구도 막대를 물 게이지로 사용
        ItemMeta meta = it.getItemMeta();
        meta.setMaxStackSize(1);
        meta.getPersistentDataContainer().set(key("fill"), PersistentDataType.INTEGER, water);
        if (meta instanceof org.bukkit.inventory.meta.Damageable d) {
            d.setMaxDamage(CAN_MAX + 1);
            d.setDamage(CAN_MAX - water);
        }
        meta.lore(List.of(Component.text("§b물 " + "■".repeat(water) + "§8" + "■".repeat(CAN_MAX - water) + " §7" + water + "/" + CAN_MAX),
            Component.text("§7물을 보고 우클릭하면 채워져요")));
        it.setItemMeta(meta);
    }
    int water(ItemStack it) { return it.getItemMeta().getPersistentDataContainer().getOrDefault(key("fill"), PersistentDataType.INTEGER, 0); }
    ItemStack stone() { return make(Material.PAPER, "§d마법석", "magic_stone", "stone", "1"); }
    int lv(ItemStack it, String id) { return magicLevel(tag(it, "magic"), id); }
    static int magicLevel(String v, String id) {
        if (v != null)
            for (String one : v.split(";"))
                if (one.startsWith(id + ":")) return Integer.parseInt(one.substring(id.length() + 1));
        return 0;
    }
    int up(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return 0;
        return it.getItemMeta().getPersistentDataContainer().getOrDefault(key("up"), PersistentDataType.INTEGER, 0);
    }
    Crop crop(String id) { return CROPS.stream().filter(c -> c.id.equals(id)).findFirst().orElse(null); }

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
        Player p = e.getEntity();
        var why = p.getLastDamageCause();
        if (why != null) switch (why.getCause()) {
            case LAVA -> stat(p, "lava", 1);
            case FALL -> stat(p, "fall", 1);
            case DROWNING -> stat(p, "drown", 1);
            case VOID -> stat(p, "void", 1);
            case CONTACT -> stat(p, "cactus", 1);
            case STARVATION -> stat(p, "starve", 1);
            case BLOCK_EXPLOSION, ENTITY_EXPLOSION -> stat(p, "boom", 1);
            case FIRE, FIRE_TICK -> stat(p, "fire", 1);
            default -> { }
        }
        if (p.getOpenInventory().getTopInventory().getHolder() instanceof Work w) {
            if (w.finish != null) w.finish.run();
            ItemStack held = w.mode.equals("gacha") ? null : w.inv.getItem(SLOT);
            if (held != null) {
                w.inv.setItem(SLOT, null);
                if (p.getInventory().addItem(held.clone()).isEmpty()) e.getDrops().add(held);
                else p.getWorld().dropItemNaturally(p.getLocation(), held);
            }
        }
        if (!e.getKeepInventory() && !e.getDrops().isEmpty()) { // 인벤 보호권: 하나 쓰고 그대로 부활
            PlayerInventory bag = p.getInventory();
            for (int i = 0; i < bag.getSize(); i++) {
                ItemStack it = bag.getItem(i);
                if (!"keep".equals(tag(it, "use"))) continue;
                if (it.getAmount() > 1) { it.setAmount(it.getAmount() - 1); bag.setItem(i, it); }
                else bag.setItem(i, null);
                e.setKeepInventory(true);
                e.setKeepLevel(true);
                e.getDrops().clear();
                e.setDroppedExp(0);
                stat(p, "death", 1);
                p.sendMessage("§b인벤 보호권을 사용했어요. 아이템이 그대로 남아요!");
                return;
            }
        }
        if (e.getKeepInventory() || e.getDrops().isEmpty()) return;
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
        if (!p.getUniqueId().toString().equals(graves.getString(k + ".owner"))
                && !(p.isOp() && p.getGameMode() == GameMode.CREATIVE)) {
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
    }

    @EventHandler public void interact(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK && e.getAction() != Action.RIGHT_CLICK_AIR) return;
        Block b = e.getClickedBlock();
        Player p = e.getPlayer();
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (b != null && graves.contains(id(b))) { e.setCancelled(true); openGrave(p, b); return; }
        if (b != null && b.getType() == Material.LODESTONE) {
            e.setCancelled(true);
            if (safe(b)) openWork(p, "enchant"); // 광장·인챈트방처럼 보호된 곳의 제단만 작동
            else p.sendMessage("§c마법 제단은 광장(또는 인챈트방)에서만 쓸 수 있어요.");
            return;
        }
        if (tag(hand, "can") != null) {
            e.setCancelled(true);
            useCan(p, hand, b);
            return;
        }
        if (b == null || b.getType() != Material.JUKEBOX) return;
        ItemDisplay d = cropAt(b);
        Crop seedCrop = crop(tag(hand, "seed"));
        if (seedCrop != null) {
            e.setCancelled(true);
            if (d != null || !b.getRelative(BlockFace.UP).getType().isAir()) return;
            plant(b, seedCrop);
            stat(p, "plant", 1);
            p.swingMainHand();
            p.playSound(p.getLocation(), Sound.ITEM_CROP_PLANT, 1f, 1f);
            hand.setAmount(hand.getAmount() - 1);
            return;
        }
        if (d != null) {
            e.setCancelled(true);
            if (num(d, "stage") < 2) {
                p.sendActionBar(Component.text(wetAt(b) == null ? "자라는 중 (물을 주면 2배 빨라요)" : "쑥쑥 자라는 중"));
                return;
            }
            harvest(p, hand, b, d);
        }
    }
    void plant(Block soil, Crop c) {
        ItemDisplay n = soil.getWorld().spawn(soil.getLocation().add(0.5, 1.5, 0.5), ItemDisplay.class);
        n.getPersistentDataContainer().set(key("type"), PersistentDataType.STRING, c.id);
        look(n);
    }
    void useCan(Player p, ItemStack hand, Block b) {
        if (b != null && b.getType() == Material.JUKEBOX) {
            int left = water(hand);
            if (left <= 0) { p.sendActionBar(Component.text("§c물이 없어요. 물을 보고 우클릭해서 채워주세요")); return; }
            for (int x = -1; x <= 1; x++)
                for (int z = -1; z <= 1; z++) {
                    Block s = b.getRelative(x, 0, z);
                    if (s.getType() != Material.JUKEBOX) continue;
                    water(s);
                    s.getWorld().spawnParticle(Particle.SPLASH, s.getLocation().add(0.5, 1.6, 0.5), 25, 0.3, 0.2, 0.3);
                }
            setWater(hand, left - 1);
            p.swingMainHand();
            p.playSound(p.getLocation(), Sound.ITEM_BUCKET_EMPTY, 0.6f, 1.6f);
            return;
        }
        var hit = p.rayTraceBlocks(5, FluidCollisionMode.SOURCE_ONLY);
        if (hit != null && hit.getHitBlock() != null && hit.getHitBlock().getType() == Material.WATER) {
            setWater(hand, CAN_MAX);
            stat(p, "water", 1);
            p.swingMainHand();
            p.playSound(p.getLocation(), Sound.ITEM_BUCKET_FILL, 1f, 1.3f);
            p.sendActionBar(Component.text("§b물을 가득 채웠어요"));
        }
    }
    void harvest(Player p, ItemStack hand, Block soil, ItemDisplay d) {
        Crop c = crop(type(d));
        int bounty = lv(hand, "bounty");
        int amount = 1 + (bounty > 0 && Math.random() < new double[]{0.3, 0.6, 1}[bounty - 1] ? 1 : 0);
        double chance = 0.03 + 0.17 * num(d, "wetCount") / Math.max(1, num(d, "total")) + 0.05 * lv(hand, "midas");
        Location at = d.getLocation();
        for (int i = 0; i < amount; i++) {
            boolean gold = Math.random() < chance;
            Item drop = soil.getWorld().dropItem(at, fruit(c, gold));
            drop.setVelocity(new org.bukkit.util.Vector((Math.random() - 0.5) * 0.15, 0.3, (Math.random() - 0.5) * 0.15));
            if (gold) {
                stat(p, "gold", 1);
            }
        }
        // 수확 모션: 팔 휘두르기 + 작물이 쏙 뽑히며 사라짐
        p.swingMainHand();
        soil.getWorld().playSound(at, Sound.BLOCK_CROP_BREAK, 1f, 1f);
        soil.getWorld().playSound(at, Sound.ENTITY_ITEM_PICKUP, 0.7f, 0.7f);
        soil.getWorld().spawnParticle(Particle.BLOCK, at, 25, 0.25, 0.25, 0.25, Material.OAK_LEAVES.createBlockData());
        soil.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, at, 8, 0.3, 0.3, 0.3);
        d.getPersistentDataContainer().remove(key("type"));
        d.setPersistent(false);
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(5);
        var t = d.getTransformation();
        t.getTranslation().set(0f, 0.7f, 0f);
        t.getScale().set(0.2f, 1.4f, 0.2f);
        d.setTransformation(t);
        getServer().getScheduler().runTaskLater(this, d::remove, 6L);
        int replant = lv(hand, "replant");
        if (replant > 0 && Math.random() < 0.25 * replant) plant(soil, c);
        if (Math.random() < 0.1 * lv(hand, "pocket")) money(p, money(p) + 10);
        stat(p, "h_" + c.id(), 1);
        stat(p, "harvest", 1);
        if (Math.random() < 0.02) mole(soil.getLocation().add(0.5, 1, 0.5));
    }
    @EventHandler(ignoreCancelled = true) public void placeOnCrop(BlockPlaceEvent e) {
        Block below = e.getBlock().getRelative(BlockFace.DOWN);
        if (below.getType() == Material.JUKEBOX && cropAt(below) != null) e.setCancelled(true);
    }

    // ───────── 특수 인챈트 · 강화 효과 ─────────
    @EventHandler(ignoreCancelled = true) public void hit(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player p) || !(e.getEntity() instanceof LivingEntity target)) return;
        if (e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        ItemStack hand = p.getInventory().getItemInMainHand();
        String n = hand.getType().name();
        double damage = e.getDamage();
        if (n.endsWith("_SWORD") || n.endsWith("_AXE")) damage += up(hand);
        var max = target.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
        if (lv(hand, "execute") > 0 && max != null && target.getHealth() < max.getValue() * 0.3)
            damage *= 1 + 0.25 * lv(hand, "execute");
        if (Math.random() < 0.1 * lv(hand, "crit")) {
            damage *= 1.5;
            target.getWorld().spawnParticle(Particle.CRIT, target.getLocation().add(0, 1, 0), 25, 0.3, 0.5, 0.3);
        }
        if (Math.random() < 0.1 * lv(hand, "thunder")) {
            target.getWorld().strikeLightningEffect(target.getLocation());
            damage += 5;
        }
        e.setDamage(damage);
        if (lv(hand, "poison") > 0) target.addPotionEffect(new PotionEffect(PotionEffectType.POISON, 40 * lv(hand, "poison") + 20, 0));
        if (lv(hand, "flame") > 0) target.setFireTicks(60 * lv(hand, "flame"));
        if (lv(hand, "frost") > 0) target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40 * lv(hand, "frost"), 1));
        if (lv(hand, "vampire") > 0)
            p.setHealth(Math.min(p.getHealth() + e.getFinalDamage() * 0.08 * lv(hand, "vampire"),
                p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue()));
    }
    @EventHandler(ignoreCancelled = true) public void armor(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        PlayerInventory inv = p.getInventory();
        int guard = lv(inv.getLeggings(), "guard"), feather = lv(inv.getBoots(), "feather"), thorns = lv(inv.getChestplate(), "thorns");
        if (guard > 0) e.setDamage(e.getDamage() * (1 - 0.05 * guard));
        if (feather > 0 && e.getCause() == EntityDamageEvent.DamageCause.FALL) e.setDamage(e.getDamage() * (1 - 0.3 * feather));
        if (thorns > 0 && e instanceof EntityDamageByEntityEvent by && by.getDamager() instanceof Monster m && Math.random() < 0.15 * thorns)
            m.damage(4);
    }
    void attr(Player p, org.bukkit.attribute.Attribute a, String name, double amount, org.bukkit.attribute.AttributeModifier.Operation op) {
        var inst = p.getAttribute(a);
        if (inst == null) return;
        NamespacedKey k = key(name);
        for (var m : new ArrayList<>(inst.getModifiers()))
            if (m.getKey().equals(k)) {
                if (m.getAmount() == amount) return;
                inst.removeModifier(m);
            }
        if (amount != 0) inst.addModifier(new org.bukkit.attribute.AttributeModifier(k, amount, op, EquipmentSlotGroup.ANY));
    }
    void effect(Player p, PotionEffectType type, int level, int ticks) {
        if (level > 0) p.addPotionEffect(new PotionEffect(type, ticks, level - 1, true, false));
    }
    final Map<UUID, Objective> boards = new HashMap<>();
    void refresh(Player p) { // 0.5초마다: 강화 능력치, 착용 인챈트, 소지금 표시
        PlayerInventory inv = p.getInventory();
        ItemStack hand = inv.getItemInMainHand();
        double hp = up(inv.getHelmet()) + up(inv.getChestplate()) + up(inv.getLeggings()) + up(inv.getBoots())
            + 4 * lv(inv.getChestplate(), "vital");
        attr(p, org.bukkit.attribute.Attribute.MAX_HEALTH, "hp", hp, org.bukkit.attribute.AttributeModifier.Operation.ADD_NUMBER);
        String n = hand.getType().name();
        double dig = (n.endsWith("_PICKAXE") || n.endsWith("_SHOVEL") ? 0.15 * up(hand) : 0) + 0.25 * lv(hand, "haste");
        attr(p, org.bukkit.attribute.Attribute.BLOCK_BREAK_SPEED, "dig", dig, org.bukkit.attribute.AttributeModifier.Operation.ADD_SCALAR);
        effect(p, PotionEffectType.SPEED, lv(inv.getBoots(), "swift"), 40);
        effect(p, PotionEffectType.JUMP_BOOST, lv(inv.getBoots(), "jump"), 40);
        effect(p, PotionEffectType.NIGHT_VISION, lv(inv.getHelmet(), "night"), 260);
        effect(p, PotionEffectType.WATER_BREATHING, lv(inv.getHelmet(), "breath"), 40);
        effect(p, PotionEffectType.FIRE_RESISTANCE, lv(inv.getLeggings(), "fireproof"), 40);
        if (p.isInWater()) effect(p, PotionEffectType.DOLPHINS_GRACE, lv(inv.getBoots(), "dolphin"), 40);
        if (lv(inv.getLeggings(), "antidote") > 0) {
            p.removePotionEffect(PotionEffectType.POISON);
            p.removePotionEffect(PotionEffectType.WITHER);
        }
        int regen = lv(inv.getChestplate(), "regen");
        var full = p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
        if (regen > 0 && !p.isDead() && full != null) p.setHealth(Math.min(full.getValue(), p.getHealth() + 0.05 * regen));
        Objective o = boards.get(p.getUniqueId());
        if (o == null) {
            Scoreboard board = Bukkit.getScoreboardManager().getNewScoreboard();
            o = board.registerNewObjective("farm", Criteria.DUMMY, Component.text("§6§l칭호 레이스"));
            o.setDisplaySlot(DisplaySlot.SIDEBAR);
            boards.put(p.getUniqueId(), o);
            p.setScoreboard(board);
        }
        o.getScore("§6소지금(원)").setScore(money(p));
        o.getScore("§d모은 칭호").setScore(titleCount(p.getUniqueId()));
    }

    // ── 강화 표시: 이름 옆 +N, 설명에 능력치와 특수 인챈트 ──
    static final String[] ROMAN = {"", "I", "II", "III"};
    void redraw(ItemStack it) {
        int level = up(it);
        ItemMeta meta = it.getItemMeta();
        List<Component> lore = new ArrayList<>();
        String n = it.getType().name();
        if (level > 0) {
            String color = level >= 10 ? "§6§l" : level >= 7 ? "§d" : level >= 4 ? "§b" : "§a";
            meta.displayName(Component.translatable(it.getType().translationKey()).append(Component.text(" " + color + "+" + level)));
            lore.add(Component.text(n.endsWith("_SWORD") || n.endsWith("_AXE") ? "§c공격 피해 +" + level
                : n.endsWith("_PICKAXE") || n.endsWith("_SHOVEL") ? "§e채굴 속도 +" + level * 15 + "%"
                : "§a최대 체력 +" + level));
        }
        for (Magic m : MAGICS)
            if (lv(meta, m.id) > 0) {
                lore.add(Component.text("§d✦ " + m.name + " " + ROMAN[lv(meta, m.id)]));
                lore.add(Component.text("§8  " + m.how));
            }
        meta.lore(lore);
        meta.setEnchantmentGlintOverride(tag(it, "magic") != null || level >= 7 ? Boolean.TRUE : null);
        it.setItemMeta(meta);
    }
    int lv(ItemMeta meta, String id) {
        return magicLevel(meta.getPersistentDataContainer().get(key("magic"), PersistentDataType.STRING), id);
    }

    // ── 마법 제단: 장비를 올리면 랜덤 인챈트 ──
    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH) public void breakBlock(BlockBreakEvent e) {
        Block b = e.getBlock();
        Player p = e.getPlayer();
        if (graves.contains(id(b))) { e.setCancelled(true); return; }
        if (b.getType() == Material.JUKEBOX) {
            ItemDisplay d = cropAt(b);
            if (d != null) { b.getWorld().dropItemNaturally(d.getLocation(), seed(crop(type(d)))); d.remove(); }
        }
        ItemStack hand = p.getInventory().getItemInMainHand();
        Material m = b.getType();
        boolean ore = m.name().endsWith("_ORE") || m == Material.ANCIENT_DEBRIS;
        if (ore && p.getGameMode() == GameMode.SURVIVAL) {
            if (Math.random() < 0.15 * lv(hand, "miner"))
                b.getDrops(hand, p).forEach(x -> b.getWorld().dropItemNaturally(b.getLocation(), x));
        }
        if (ore && p.getGameMode() == GameMode.SURVIVAL) stat(p, "ore", 1);
        if (ore && p.getGameMode() == GameMode.SURVIVAL && lv(hand, "wisdom") > 0) p.giveExp(2 * lv(hand, "wisdom"));
        int smelt = lv(hand, "smelt");
        if (smelt > 0 && p.getGameMode() == GameMode.SURVIVAL && Math.random() < new double[]{0.4, 0.7, 1}[smelt - 1]) {
            Material out = m.name().endsWith("IRON_ORE") ? Material.IRON_INGOT : m.name().endsWith("GOLD_ORE") ? Material.GOLD_INGOT
                : m.name().endsWith("COPPER_ORE") ? Material.COPPER_INGOT : m == Material.ANCIENT_DEBRIS ? Material.NETHERITE_SCRAP : null;
            if (out != null) {
                e.setDropItems(false);
                b.getWorld().dropItemNaturally(b.getLocation(), new ItemStack(out));
            }
        }
        if (busy.contains(p.getUniqueId())) return;
        int vein = ore ? lv(hand, "vein") : 0, timber = Tag.LOGS.isTagged(m) ? lv(hand, "timber") : 0;
        if (vein == 0 && timber == 0) return;
        int limit = vein > 0 ? new int[]{16, 32, 64}[vein - 1] : new int[]{16, 48, 96}[timber - 1];
        Deque<Block> queue = new ArrayDeque<>(List.of(b));
        Set<Block> found = new LinkedHashSet<>();
        while (!queue.isEmpty() && found.size() < limit) {
            Block cur = queue.poll();
            for (int x = -1; x <= 1; x++)
                for (int y = -1; y <= 1; y++)
                    for (int z = -1; z <= 1; z++) {
                        Block n = cur.getRelative(x, y, z);
                        if (n.getType() == m && !n.equals(b) && found.size() < limit && found.add(n)) queue.add(n);
                    }
        }
        busy.add(p.getUniqueId());
        found.forEach(p::breakBlock);
        busy.remove(p.getUniqueId());
    }
    @EventHandler(ignoreCancelled = true) public void magnet(BlockDropItemEvent e) {
        Player p = e.getPlayer();
        if (lv(p.getInventory().getItemInMainHand(), "magnet") == 0 || e.getBlockState() instanceof org.bukkit.block.Container) return;
        e.getItems().removeIf(x -> {
            var left = p.getInventory().addItem(x.getItemStack());
            if (left.isEmpty()) return true;
            x.setItemStack(left.values().iterator().next());
            return false;
        });
    }
    @EventHandler public void bountyKill(EntityDeathEvent e) {
        Player p = e.getEntity().getKiller();
        if (p == null || !(e.getEntity() instanceof Monster)) return;
        int level = lv(p.getInventory().getItemInMainHand(), "bounty_hunter");
        if (level > 0) money(p, money(p) + 5 * level);
    }
    @EventHandler(ignoreCancelled = true) public void hunger(FoodLevelChangeEvent e) {
        if (!(e.getEntity() instanceof Player p) || e.getFoodLevel() >= p.getFoodLevel()) return;
        if (Math.random() < 0.3 * lv(p.getInventory().getHelmet(), "full")) e.setCancelled(true);
    }
    @EventHandler public void noCraft(PrepareItemCraftEvent e) {
        for (ItemStack it : e.getInventory().getMatrix())
            if (tag(it, "seed") != null || tag(it, "crop") != null || tag(it, "can") != null || tag(it, "stone") != null
                || tag(it, "fish") != null || tag(it, "use") != null) e.getInventory().setResult(null);
    }

    // ───────── 이벤트: 운석 · 현상수배 · 두더지 · 보물 낚시 ─────────

    Component colored(String text) { // 그라데이션(§x) 색까지 표시
        return net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection().deserialize(text);
    }
    void say(String msg) { Bukkit.broadcast(colored(msg)); }
    void near(Location l, String msg) { // 주변 20칸 안에 있는 사람에게만
        for (Player p : l.getWorld().getPlayers())
            if (p.getLocation().distanceSquared(l) <= 400) p.sendMessage(msg);
    }
    void reward(Player p, int amount) { money(p, money(p) + amount); p.sendMessage("§a+" + amount + "원"); }
    Eagle eagle;
    @Override public void onDisable() {
        if (eagle != null) eagle.shutdown();
        for (Player p : getServer().getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof Work w) takeBack(p, w);
        }
        new ArrayList<>(pending.values()).forEach(Runnable::run);
        pending.clear();
    }
    @EventHandler public void moleDeath(EntityDeathEvent e) {
        LivingEntity dead = e.getEntity();
        if (dead.getScoreboardTags().contains("mole") && dead.getKiller() != null) {
            e.getDrops().clear();
            reward(dead.getKiller(), 300);
            stat(dead.getKiller(), "mole", 1);
            near(dead.getLocation(), "§e" + dead.getKiller().getName() + "님이 황금 두더지를 잡았어요!");
        }
    }
    // 예전에 소환된 밭 도둑 대장이 남아 있으면 불러올 때 제거
    void removeOldBoss(Entity x) {
        if (x instanceof Zombie && x.customName() != null
                && net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText()
                    .serialize(x.customName()).contains("밭 도둑 대장"))
            x.remove();
    }
    @EventHandler public void oldBoss(org.bukkit.event.world.EntitiesLoadEvent e) { e.getEntities().forEach(this::removeOldBoss); }
    void mole(Location l) {
        Rabbit r = l.getWorld().spawn(l, Rabbit.class, x -> {
            x.customName(Component.text("§6황금 두더지"));
            x.setCustomNameVisible(true);
            x.setGlowing(true);
            x.addScoreboardTag("mole");
            x.setPersistent(false);
        });
        getServer().getScheduler().runTaskLater(this, () -> { if (r.isValid()) r.remove(); }, 400L);
        near(l, "§e황금 두더지가 나타났다! 20초 안에 잡으면 300원!");
    }
    @EventHandler(ignoreCancelled = true) public void fastBite(PlayerFishEvent e) { // 낚시터에서는 입질이 빠름
        if (e.getState() != PlayerFishEvent.State.FISHING) return;
        FishHook hook = e.getHook();
        Location l = hook.getLocation();
        if (!l.getWorld().getName().equals(ROOMS) || Math.abs(l.getX() - ROOM_X.get("fishing")) > 50) return;
        ItemStack rod = e.getPlayer().getInventory().getItemInMainHand();
        if (rod.getType() != Material.FISHING_ROD) rod = e.getPlayer().getInventory().getItemInOffHand();
        int lure = Math.min(3, rod.getEnchantmentLevel(Enchantment.LURE));
        hook.setApplyLure(false); // 대기 시간이 짧을 때 바닐라 미끼를 그대로 쓰면 입질이 안 올 수 있어 직접 계산
        hook.setMinWaitTime(40 - 10 * lure);
        hook.setMaxWaitTime(240 - 50 * lure);
    }
    @EventHandler(ignoreCancelled = true) public void fishing(PlayerFishEvent e) {
        if (e.getState() != PlayerFishEvent.State.CAUGHT_FISH) return;
        Player p = e.getPlayer();
        ItemStack rod = p.getInventory().getItemInMainHand();
        if (rod.getType() != Material.FISHING_ROD) rod = p.getInventory().getItemInOffHand();
        if (e.getCaught() instanceof Item caught) {
            caught.setItemStack(catchFish(p, rod));
            if (lv(rod, "double") > 0 && Math.random() < new double[]{0.15, 0.25, 0.4}[lv(rod, "double") - 1])
                p.getInventory().addItem(catchFish(p, rod)).values().forEach(x -> p.getWorld().dropItem(p.getLocation(), x));
        }
        if (Math.random() >= 0.1 + 0.05 * lv(rod, "treasure")) return;
        double roll = Math.random();
        if (roll < 0.05) {
            giveItem(p, stone());
            say("§d" + p.getName() + "님이 낚시로 마법석을 건졌어요!");
        } else if (roll < 0.8) {
            p.sendMessage("§e보물 상자를 건졌다!");
            reward(p, 100 + (int) (Math.random() * 300));
        } else {
            p.sendMessage("§7낡은 상자를 건졌는데... 좀비가 튀어나왔다!");
            p.getWorld().spawn(p.getLocation().add(1, 0, 1), Drowned.class);
            stat(p, "junk", 1);
        }
    }

    // ───────── 물고기 · 경험치 구슬 · 귀환서 ─────────
    ItemStack catchFish(Player p, ItemStack rod) {
        int lucky = 1 + lv(rod, "lucky");
        int total = FISHES.stream().mapToInt(x -> x.weight * (x.rare ? lucky : 1)).sum();
        int roll = (int) (Math.random() * total);
        Fish fish = FISHES.get(0);
        for (Fish x : FISHES) {
            roll -= x.weight * (x.rare ? lucky : 1);
            if (roll < 0) { fish = x; break; }
        }
        double r = Math.pow(Math.random(), new double[]{2, 1.5, 1.1, 0.8}[lv(rod, "giant")]); // 큰 놈일수록 드묾
        int size = fish.min + (int) Math.round((fish.max - fish.min) * r);
        int price = (int) (fish.price * (0.5 + 1.5 * r) * (1 + 0.1 * lv(rod, "haggle")));
        if (lv(rod, "study") > 0) p.giveExp(3 * lv(rod, "study"));
        String grade = r > 0.9 ? "§6[월척] " : r > 0.6 ? "§b[대] " : "§f";
        ItemStack it = make(Material.PAPER, grade + fish.name + " " + size + "cm", fish.id, "fish", fish.id);
        ItemMeta meta = it.getItemMeta();
        meta.getPersistentDataContainer().set(key("price"), PersistentDataType.INTEGER, price);
        meta.lore(List.of(Component.text("§7판매가 " + price + "원")));
        if (r > 0.9 || fish.id.equals("goldkoi"))
            meta.getPersistentDataContainer().set(key("special"), PersistentDataType.STRING, "1");
        it.setItemMeta(meta);
        if (r > 0.9 || fish.id.equals("goldkoi"))
            say("§6🎣 " + p.getName() + "님이 " + fish.name + " " + size + "cm를 낚았어요!");
        ranks.set(p.getUniqueId() + ".size", Math.max(stat(p.getUniqueId(), "size"), size));
        stat(p, "f_" + fish.id, 1);
        if (r > 0.9) stat(p, "big", 1);
        stat(p, "fish", 1);
        if (size <= 12) stat(p, "tiny", 1);
        if (fish.id.equals("goldkoi")) first(p, "dragon");
        return it;
    }
    int value(ItemStack it) {
        if (tag(it, "fish") != null)
            return it.getItemMeta().getPersistentDataContainer().getOrDefault(key("price"), PersistentDataType.INTEGER, 0) * it.getAmount();
        Crop c = crop(tag(it, "crop"));
        if (c == null) return it.hasItemMeta() ? 0 : ORES.getOrDefault(it.getType(), 0) * it.getAmount();
        int base = c.price * it.getAmount() * (tag(it, "gold") != null ? 2 : 1);
        return c == special() ? base * 3 / 2 : base;
    }
    ItemStack orb() { return make(Material.PAPER, "§a경험치 구슬 (우클릭)", "xp_orb", "use", "orb"); }
    ItemStack scroll() { return make(Material.PAPER, "§d귀환서 (우클릭)", "scroll", "use", "scroll"); }

    ItemStack keeper() { return make(Material.ECHO_SHARD, "§b§l인벤 보호권", null, "use", "keep"); }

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
            stat(p, "orb", 1);
            hand.setAmount(hand.getAmount() - 1);
            p.giveExp(100);
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.4f);
            return;
        }
        if (use.equals("scroll")) openScroll(p);
    }
    void openScroll(Player p) {
        Menu menu = new Menu();
        menu.mode = "scroll";
        menu.inv = Bukkit.createInventory(menu, 27, Component.text("어디로 귀환할까요?"));
        menu.inv.setItem(11, button(Material.BELL, "§a광장으로"));
        boolean bed = p.getRespawnLocation() != null;
        menu.inv.setItem(15, button(Material.RED_BED, bed ? "§b내 침대로" : "§8내 침대 없음", bed ? "마지막으로 잔 곳" : "침대에서 자면 갈 수 있어요"));
        p.openInventory(menu.inv);
    }
    void travel(Player p, boolean toPlaza) { // 3초 가만히 있으면 귀환서 1장 사용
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
            Location to = toPlaza ? destination("plaza") : p.getRespawnLocation();
            if (to == null) { p.sendMessage("§c침대를 찾을 수 없어요."); return; }
            ItemStack now = p.getInventory().getItemInMainHand();
            if (!"scroll".equals(tag(now, "use"))) return;
            now.setAmount(now.getAmount() - 1);
            p.teleport(to);
            stat(p, "scroll", 1);
        }, 60L);
    }

    // ───────── 돈 쓰는 곳: 강화 · 뽑기 · 칭호 ─────────
    boolean pay(Player p, int price) {
        if (money(p) < price) { p.sendMessage("§c돈이 부족해요. (필요: " + price + "원)"); return false; }
        money(p, money(p) - price);
        stat(p, "spent", price);
        if (money(p) == 0) stat(p, "broke", 1);
        return true;
    }
    static final int[] UP_CHANCE = {100, 95, 90, 80, 70, 60, 50, 35, 25, 15}; // +1 ~ +10 성공 확률(%)
    boolean upgradable(ItemStack it) {
        return it != null && it.getType().name().matches(".*_(SWORD|AXE|PICKAXE|SHOVEL|HELMET|CHESTPLATE|LEGGINGS|BOOTS)");
    }
    void upgrade(Player p, ItemStack it) { // 실패해도 장비는 안 깨짐, 돈만 사라짐
        int level = up(it);
        if (level >= 10) { p.sendMessage("§e이미 최고 단계예요."); return; }
        if (!pay(p, 1500 * (level + 1))) return;
        if (Math.random() * 100 < UP_CHANCE[level]) {
            ItemMeta meta = it.getItemMeta();
            meta.getPersistentDataContainer().set(key("up"), PersistentDataType.INTEGER, level + 1);
            it.setItemMeta(meta);
            redraw(it);
            if (level + 1 > stat(p.getUniqueId(), "maxup")) stat(p, "maxup", level + 1 - stat(p.getUniqueId(), "maxup"));
            if (level + 1 == 10) first(p, "smith");
            p.sendMessage("§a강화 성공! +" + (level + 1));
            p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_USE, 1f, 1.2f);
            p.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, p.getLocation().add(0, 1, 0), 30, 0.4, 0.6, 0.4, 0.2);
            if (level + 1 >= 8) say("§6⚒ " + p.getName() + "님이 +" + (level + 1) + " 강화에 성공했어요!");
        } else {
            stat(p, "upfail", 1);
            if (level >= 8 && Math.random() < 0.5) {
                stat(p, "updrop", 1); // +8 이상에서만: 실패의 절반은 한 단계 하락 (+7까지는 안 떨어짐)
                ItemMeta meta = it.getItemMeta();
                meta.getPersistentDataContainer().set(key("up"), PersistentDataType.INTEGER, level - 1);
                it.setItemMeta(meta);
                redraw(it);
                p.sendMessage("§4§l강화 실패! §c+" + level + " → +" + (level - 1) + " 로 내려갔어요");
                p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_DESTROY, 1f, 0.8f);
            } else {
                p.sendMessage("§c강화 실패...");
                p.playSound(p.getLocation(), Sound.ENTITY_ITEM_BREAK, 1f, 0.8f);
            }
        }
    }

    // ───────── 작업 창: 강화 · 인챈트 · 뽑기 (버튼을 눌러야만 실행) ─────────
    static final int SLOT = 13, BUTTON = 22;
    static class Work implements InventoryHolder {
        Inventory inv;
        String mode;
        Runnable finish; // 인챈트가 돌아가는 중이면 결과 적용
        public Inventory getInventory() { return inv; }
    }
    void openWork(Player p, String mode) {
        Work w = new Work();
        w.mode = mode;
        w.inv = Bukkit.createInventory(w, 27, Component.text(mode.equals("upgrade") ? "장비 강화" : mode.equals("enchant") ? "마법 제단" : "뽑기"));
        ItemStack pane = button(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 27; i++) w.inv.setItem(i, pane);
        if (!mode.equals("gacha")) w.inv.setItem(SLOT, null);
        drawWork(p, w);
        p.openInventory(w.inv);
    }
    int stones(Player p) {
        int n = 0;
        for (ItemStack it : p.getInventory().getStorageContents())
            if (tag(it, "stone") != null) n += it.getAmount();
        return n;
    }
    void drawWork(Player p, Work w) {
        w.inv.setItem(4, wallet(p));
        if (w.mode.equals("gacha")) {
            w.inv.setItem(SLOT, button(Material.CHEST, "§d§l뽑기 (5000원)", "여기를 누르면 룰렛이 돌아가요",
                "일반 · 희귀 · 영웅 · 전설", "그냥 창을 닫으면 돈이 안 나가요"));
            return;
        }
        ItemStack it = w.inv.getItem(SLOT);
        if (w.mode.equals("upgrade")) {
            w.inv.setItem(BUTTON, it == null ? button(Material.ANVIL, "§7장비를 올려주세요", "아래 가방에서 장비를 클릭하세요")
                : up(it) >= 10 ? button(Material.ANVIL, "§6최고 단계예요")
                : button(Material.ANVIL, "§a§l강화하기 +" + up(it) + " → +" + (up(it) + 1), "비용 " + 1500 * (up(it) + 1) + "원",
                    "성공 확률 " + UP_CHANCE[up(it)] + "%", up(it) >= 8 ? "§c실패 시 50% 확률로 +" + (up(it) - 1) + " 하락 (안 깨짐)" : "실패해도 단계 유지, 안 깨져요"));
            return;
        }
        if (it == null) {
            w.inv.setItem(BUTTON, button(Material.AMETHYST_SHARD, "§7장비를 올려주세요", "아래 가방에서 장비를 클릭하세요"));
            return;
        }
        List<String> lines = new ArrayList<>(List.of("마법석 1개 사용 (보유 " + stones(p) + "개)",
            "1줄은 무조건, 2줄은 30% 확률", "이미 붙은 인챈트는 새 것으로 바뀌어요", "나올 수 있는 인챈트:"));
        MAGICS.stream().filter(m -> m.fits(it.getType())).forEach(m -> lines.add(" - " + m.name));
        w.inv.setItem(BUTTON, button(Material.AMETHYST_SHARD, "§d§l인챈트하기", lines.toArray(new String[0])));
    }
    boolean accepts(Work w, ItemStack it) {
        if (it == null || it.getType().isAir() || it.getAmount() != 1) return false;
        return w.mode.equals("upgrade") ? upgradable(it) : MAGICS.stream().anyMatch(m -> m.fits(it.getType()));
    }
    @EventHandler public void workClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Work w)) return;
        e.setCancelled(true); // 아이템은 아래 코드로만 옮겨서 복사·분실을 막음
        Player p = (Player) e.getWhoClicked();
        int slot = e.getRawSlot();
        if (slot < 0 || w.finish != null) return;
        if (w.mode.equals("gacha")) {
            if (slot == SLOT) gacha(p);
            return;
        }
        ItemStack held = w.inv.getItem(SLOT);
        if (slot >= 27) { // 가방에서 올리기
            ItemStack it = e.getCurrentItem();
            if (!accepts(w, it)) return;
            w.inv.setItem(SLOT, it.clone());
            e.setCurrentItem(held);
        } else if (slot == SLOT && held != null) { // 내리기
            w.inv.setItem(SLOT, null);
            giveItem(p, held);
        } else if (slot == BUTTON && held != null) {
            if (w.mode.equals("upgrade")) upgrade(p, held); else enchant(p, w);
        }
        if (w.finish == null) drawWork(p, w);
    }
    @EventHandler public void workDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Work) e.setCancelled(true);
    }
    @EventHandler public void workClose(InventoryCloseEvent e) {
        if (e.getInventory().getHolder() instanceof Work w) takeBack((Player) e.getPlayer(), w);
    }
    void takeBack(Player p, Work w) {
        if (w.finish != null) w.finish.run();
        if (w.mode.equals("gacha")) return;
        ItemStack it = w.inv.getItem(SLOT);
        if (it == null) return;
        w.inv.setItem(SLOT, null);
        giveItem(p, it);
    }
    void enchant(Player p, Work w) {
        ItemStack gear = w.inv.getItem(SLOT);
        List<Magic> fit = MAGICS.stream().filter(m -> m.fits(gear.getType())).toList();
        ItemStack found = null;
        for (ItemStack it : p.getInventory().getStorageContents())
            if (tag(it, "stone") != null) { found = it; break; }
        if (found == null) { p.sendMessage("§c마법석이 없어요. 잡화 상인에게 살 수 있어요."); return; }
        found.setAmount(found.getAmount() - 1);
        List<Magic> pool = new ArrayList<>(fit);
        Collections.shuffle(pool);
        List<Magic> got = new ArrayList<>(pool.subList(0, pool.size() > 1 && Math.random() < 0.3 ? 2 : 1)); // 30%로 두 줄
        List<Integer> levels = new ArrayList<>();
        for (Magic m : got) {
            double r = Math.random();
            levels.add(Math.min(m.max, r < 0.65 ? 1 : r < 0.92 ? 2 : 3));
        }
        w.finish = () -> {
            w.finish = null;
            ItemStack target = w.inv.getItem(SLOT);
            ItemMeta meta = target.getItemMeta();
            List<String> saved = new ArrayList<>(), names = new ArrayList<>();
            for (int i = 0; i < got.size(); i++) {
                saved.add(got.get(i).id + ":" + levels.get(i));
                names.add(got.get(i).name + " " + ROMAN[levels.get(i)]);
            }
            meta.getPersistentDataContainer().set(key("magic"), PersistentDataType.STRING, String.join(";", saved));
            target.setItemMeta(meta);
            redraw(target);
            stat(p, "ench", 1);
            boolean top = levels.contains(3);
            if (top) first(p, "wizard");
            w.inv.setItem(BUTTON, button(Material.NETHER_STAR, "§d§l" + String.join(" + ", names),
                got.size() > 1 ? "✨ 두 줄이 붙었어요!" : got.get(0).how, "장비를 클릭하면 가져와요"));
            p.playSound(p.getLocation(), top || got.size() > 1 ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.BLOCK_ENCHANTMENT_TABLE_USE, 1f, 1f);
            if (top) say("§d✦ " + p.getName() + "님이 " + String.join(" + ", names) + " 인챈트를 뽑았어요!");
        };
        roll(p, w, fit, 0);
    }
    void roll(Player p, Work w, List<Magic> fit, int step) { // 이름이 돌아가다가 점점 느려짐
        if (w.finish == null) return;
        if (step >= 14) { w.finish.run(); return; }
        w.inv.setItem(BUTTON, button(Material.AMETHYST_SHARD, "§d" + fit.get(step % fit.size()).name, "두근두근..."));
        p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 0.6f + step * 0.07f);
        getServer().getScheduler().runTaskLater(this, () -> roll(p, w, fit, step + 1), 1 + step * step / 60);
    }

    // ───────── 상인 보호 · 왼쪽 클릭으로도 열기 ─────────
    boolean isNpc(Entity x) { return x.getPersistentDataContainer().has(key("npc"), PersistentDataType.STRING); }
    void openNpc(Player p, String type) {
        Bukkit.getScheduler().runTask(this, () -> {
            switch (type) {
                case "shop" -> openShop(p);
                case "sell" -> openSellMenu(p);
                case "crop", "fish", "ore" -> openSell(p, type);
                case "food" -> openFood(p);
                case "upgrade", "gacha" -> openWork(p, type);
                default -> { }
            }
        });
    }
    @EventHandler public void npcTransform(org.bukkit.event.entity.EntityTransformEvent e) { // 번개 맞아도 마녀가 안 됨
        if (isNpc(e.getEntity())) e.setCancelled(true);
    }
    @EventHandler public void npcDamage(EntityDamageEvent e) {
        if (isNpc(e.getEntity()) && e.getCause() == EntityDamageEvent.DamageCause.LIGHTNING) e.setCancelled(true);
    }
    @EventHandler public void npcLeftClick(io.papermc.paper.event.player.PrePlayerAttackEntityEvent e) {
        if (!isNpc(e.getAttacked())) return;
        Player p = e.getPlayer();
        if (p.isOp() && p.getGameMode() == GameMode.CREATIVE) return;
        e.setCancelled(true);
        stat(p, "poke", 1);
        openNpc(p, e.getAttacked().getPersistentDataContainer().get(key("npc"), PersistentDataType.STRING));
    }

    @EventHandler public void noElytra(EntityToggleGlideEvent e) { // 청크 부담 때문에 겉날개 활공 금지
        if (!e.isGliding() || !(e.getEntity() instanceof Player p)) return;
        e.setCancelled(true);
        p.sendActionBar(Component.text("§c이 서버에서는 겉날개를 쓸 수 없어요."));
    }

    // ── 뽑기: 룰렛 연출 ──
    static class Menu implements InventoryHolder {
        Inventory inv;
        String mode = "";
        int page;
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
    ItemStack gear(Material m, String name, int up) { // 미리 강화된 장비
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Component.text(name));
        meta.getPersistentDataContainer().set(key("up"), PersistentDataType.INTEGER, up);
        it.setItemMeta(meta);
        redraw(it);
        return it;
    }
    ItemStack legendRod() {
        ItemStack it = new ItemStack(Material.FISHING_ROD);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Component.text("§6§l강태공의 낚싯대"));
        meta.addEnchant(Enchantment.LUCK_OF_THE_SEA, 3, true);
        meta.addEnchant(Enchantment.LURE, 3, true);
        meta.addEnchant(Enchantment.UNBREAKING, 3, true);
        it.setItemMeta(meta);
        return it;
    }
    ItemStack book(Enchantment ench) {
        ItemStack it = new ItemStack(Material.ENCHANTED_BOOK);
        var meta = (org.bukkit.inventory.meta.EnchantmentStorageMeta) it.getItemMeta();
        meta.addStoredEnchant(ench, 1, true);
        it.setItemMeta(meta);
        return it;
    }
    Prize goods(int weight, int tier, String name, Material m, int n) {
        return item(weight, tier, name, new ItemStack(m, n));
    }
    List<Prize> prizes() { // 등급: 0 일반, 1 희귀, 2 영웅, 3 전설
        return new ArrayList<>(List.of(
            // 일반 62%
            item(50, 0, "경험치 구슬 5개", many(orb(), 5)),
            item(50, 0, "귀환서 6개", many(scroll(), 6)),
            item(45, 0, "딸기 씨앗 48개", many(seed(crop("strawberry")), 48)),
            item(45, 0, "파인애플 씨앗 32개", many(seed(crop("pineapple")), 32)),
            goods(45, 0, "밭 8개", Material.JUKEBOX, 8),
            goods(40, 0, "황금 당근 24개", Material.GOLDEN_CARROT, 24),
            goods(40, 0, "스테이크 32개", Material.COOKED_BEEF, 32),
            goods(25, 0, "케이크", Material.CAKE, 1),
            goods(40, 0, "철 주괴 16개", Material.IRON_INGOT, 16),
            goods(25, 0, "벚나무 묘목 8개", Material.CHERRY_SAPLING, 8),
            goods(25, 0, "폭죽 32개", Material.FIREWORK_ROCKET, 32),
            goods(10, 0, "화살 64개", Material.ARROW, 64),
            goods(20, 0, "안장", Material.SADDLE, 1),
            goods(20, 0, "이름표 2개", Material.NAME_TAG, 2),
            goods(20, 0, "늑대 생성 알", Material.WOLF_SPAWN_EGG, 1),
            goods(20, 0, "고양이 생성 알", Material.CAT_SPAWN_EGG, 1),
            goods(15, 0, "앵무새 생성 알", Material.PARROT_SPAWN_EGG, 1),
            goods(10, 0, "알레이 생성 알", Material.ALLAY_SPAWN_EGG, 1),
            goods(15, 0, "음반 - Pigstep", Material.MUSIC_DISC_PIGSTEP, 1),
            cash(60, 0, 2000),
            // 희귀 26%
            item(65, 1, "마법석 2개", many(stone(), 2)),
            goods(35, 1, "다이아몬드 8개", Material.DIAMOND, 8),
            goods(30, 1, "황금 사과 6개", Material.GOLDEN_APPLE, 6),
            goods(30, 1, "불사의 토템", Material.TOTEM_OF_UNDYING, 1),
            goods(25, 1, "경험치 병 32개", Material.EXPERIENCE_BOTTLE, 32),
            goods(20, 1, "엔더 진주 16개", Material.ENDER_PEARL, 16),
            cash(55, 1, 7000),
            // 영웅 10%
            item(14, 2, "인벤 보호권", keeper()),
            item(12, 2, "마법석 6개", many(stone(), 6)),
            item(10, 2, "강태공의 낚싯대", legendRod()),
            item(10, 2, "+3 다이아 곡괭이", gear(Material.DIAMOND_PICKAXE, "§b대박 곡괭이", 3)),
            item(10, 2, "+3 다이아 검", gear(Material.DIAMOND_SWORD, "§b대박 검", 3)),
            item(8, 2, "+3 다이아 흉갑", gear(Material.DIAMOND_CHESTPLATE, "§b대박 흉갑", 3)),
            goods(10, 2, "셜커 상자", Material.SHULKER_BOX, 1),
            goods(8, 2, "마법이 부여된 황금 사과", Material.ENCHANTED_GOLDEN_APPLE, 1),
            goods(6, 2, "삼지창", Material.TRIDENT, 1),
            goods(6, 2, "신호기", Material.BEACON, 1),
            cash(6, 2, 15000),
            // 전설 2%
            goods(4, 3, "네더라이트 주괴", Material.NETHERITE_INGOT, 1),
            cash(3, 3, 50000),
            item(3, 3, "마법석 20개", many(stone(), 20)),
            item(3, 3, "+5 네더라이트 검", gear(Material.NETHERITE_SWORD, "§6§l전설의 검", 5)),
            item(2, 3, "+5 네더라이트 곡괭이", gear(Material.NETHERITE_PICKAXE, "§6§l전설의 곡괭이", 5)),
            item(2, 3, "+5 네더라이트 흉갑", gear(Material.NETHERITE_CHESTPLATE, "§6§l전설의 흉갑", 5)),
            item(2, 3, "수선 마법 부여 책", book(Enchantment.MENDING)),
            goods(1, 3, "드래곤 알 (장식 트로피)", Material.DRAGON_EGG, 1)));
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
        if (pending.containsKey(uid) || !pay(p, 5000)) return;
        List<Prize> list = prizes();
        Prize win = draw(list);
        Menu menu = new Menu();
        menu.inv = Bukkit.createInventory(menu, 27, Component.text("✦ 두근두근 뽑기 ✦"));
        List<Prize> reel = new ArrayList<>();
        for (int i = 0; i < 40; i++) reel.add(draw(list));
        reel.set(26, win); // 마지막에 가운데(13번 칸)에 오는 자리
        pending.put(uid, () -> {
            win.give.accept(p);
            stat(p, "gacha", 1);
            if (win.tier == 0) stat(p, "trash", 1);
            if (win.tier == 3) { stat(p, "legend", 1); first(p, "heaven"); }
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
        if (step < 22) { // 점점 느려짐
            getServer().getScheduler().runTaskLater(this, () -> spin(p, menu, reel, win, step + 1), 1 + step * step / 160);
            return;
        }
        getServer().getScheduler().runTaskLater(this, () -> finish(p, win), 8L);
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
        new Title("mole", "§e두더지 잡이", "get", "mole", 5, "황금 두더지 5마리"),
        new Title("gambler", "§5뽑기 중독", "get", "gacha", 20, "뽑기 20번"),
        new Title("phoenix", "§7불사조", "get", "death", 30, "30번 부활"),
        new Title("rich", "§e자산가", "get", "money", 30000, "소지금 30,000원"),
        new Title("king_money", "§6§l♛ 재벌", "top", "money", 50000, "소지금 서버 1등 (5만원 이상)"),
        new Title("king_farm", "§a§l♛ 농사의 신", "top", "harvest", 500, "수확 횟수 서버 1등 (500 이상)"),
        new Title("king_fish", "§b§l♛ 낚시왕", "top", "size", 200, "가장 큰 물고기 서버 1등 (200cm 이상)"),
        new Title("sprout", "§a새싹 농부", "get", "harvest", 10, "작물 10번 수확"),
        new Title("tycoon", "§2§l농업 재벌", "get", "harvest", 5000, "작물 5000번 수확"),
        new Title("planter", "§a씨앗 장인", "get", "plant", 500, "씨앗 500개 심기"),
        new Title("water", "§b물주기 달인", "get", "water", 100, "물뿌리개 100번 채우기"),
        new Title("hobby", "§b낚시 입문", "get", "fish", 10, "물고기 10마리"),
        new Title("shiny", "§e첫 황금", "get", "gold", 1, "황금 작물 첫 수확"),
        new Title("midas", "§6§l미다스", "get", "gold", 100, "황금 작물 100개"),
        new Title("seller", "§e장사꾼", "get", "sold", 50000, "누적 판매 50,000원"),
        new Title("merchant", "§6거상", "get", "sold", 300000, "누적 판매 300,000원"),
        new Title("miner", "§7광부", "get", "ore", 500, "광석 500개 채굴"),
        new Title("slayer", "§c몬스터 사냥꾼", "get", "kill", 500, "몬스터 500마리 처치"),
        new Title("mole30", "§e두더지의 천적", "get", "mole", 30, "황금 두더지 30마리"),
        new Title("gamble100", "§5§l도박왕", "get", "gacha", 100, "뽑기 100번"),
        new Title("mage", "§d마법 연구가", "get", "ench", 30, "인챈트 30번"),
        new Title("rich2", "§6만석꾼", "get", "money", 150000, "소지금 150,000원"),
        new Title("lava", "§6뜨거운 맛", "hidden", "lava", 1, "숨겨진 조건"),
        new Title("gravity", "§7중력 체험자", "hidden", "fall", 10, "숨겨진 조건"),
        new Title("swim", "§9맥주병", "hidden", "drown", 3, "숨겨진 조건"),
        new Title("abyss", "§8심연을 본 자", "hidden", "void", 1, "숨겨진 조건"),
        new Title("anvil", "§4모루의 원수", "hidden", "updrop", 5, "숨겨진 조건"),
        new Title("unlucky", "§8꺾이지 않는 마음", "hidden", "upfail", 50, "숨겨진 조건"),
        new Title("guest", "§3불청객 수집가", "hidden", "junk", 5, "숨겨진 조건"),
        new Title("tiny", "§f월척...?", "hidden", "tiny", 10, "숨겨진 조건"),
        new Title("dud", "§8꽝손", "hidden", "trash", 30, "숨겨진 조건"),
        new Title("show", "§d관심 받고 싶어", "hidden", "brag", 30, "숨겨진 조건"),
        new Title("angel", "§f§l기부 천사", "hidden", "sent", 50000, "숨겨진 조건"),
        new Title("broke", "§7빈털터리", "hidden", "broke", 1, "숨겨진 조건"),
        new Title("gourmet", "§2괴식 미식가", "hidden", "rotten", 20, "숨겨진 조건"),
        new Title("sleepy", "§9잠꾸러기", "hidden", "sleep", 20, "숨겨진 조건"),
        new Title("bully", "§c상인 괴롭히기", "hidden", "poke", 50, "숨겨진 조건"),
        new Title("h_strawberry", "§c딸기 공주", "get", "h_strawberry", 100, "딸기 100번 수확"),
        new Title("h_tomato", "§c토마토 대장", "get", "h_tomato", 100, "토마토 100번 수확"),
        new Title("h_corn", "§e옥수수 털이범", "get", "h_corn", 100, "옥수수 100번 수확"),
        new Title("h_eggplant", "§5가지가지 한다", "get", "h_eggplant", 100, "가지 100번 수확"),
        new Title("h_grape", "§d와인 장인", "get", "h_grape", 100, "포도 100번 수확"),
        new Title("h_pineapple", "§6파인애플 왕", "get", "h_pineapple", 100, "파인애플 100번 수확"),
        new Title("harvest2500", "§a수확 기계", "get", "harvest", 2500, "작물 2500번 수확"),
        new Title("plant100", "§a모종삽", "get", "plant", 100, "씨앗 100개 심기"),
        new Title("plant2000", "§2§l푸른 대지", "get", "plant", 2000, "씨앗 2000개 심기"),
        new Title("water300", "§3인간 스프링클러", "get", "water", 300, "물뿌리개 300번 채우기"),
        new Title("fish200", "§b어부", "get", "fish", 200, "물고기 200마리"),
        new Title("big5", "§6월척 헌터", "get", "big", 5, "월척 5마리"),
        new Title("big30", "§6§l월척 제조기", "get", "big", 30, "월척 30마리"),
        new Title("puffer", "§e복어 조리사", "get", "f_puffer", 10, "복어 10마리"),
        new Title("tuna", "§9참치 해체쇼", "get", "f_tuna", 10, "참치 10마리"),
        new Title("sword", "§3청새치 사냥꾼", "get", "f_swordfish", 5, "청새치 5마리"),
        new Title("koi", "§6비단잉어 수집가", "get", "f_goldkoi", 3, "황금 비단잉어 3마리"),
        new Title("gold300", "§6§l황금 농장", "get", "gold", 300, "황금 작물 300개"),
        new Title("spent1", "§e지름신", "get", "spent", 30000, "누적 30,000원 쓰기"),
        new Title("spent2", "§6§l큰손", "get", "spent", 200000, "누적 200,000원 쓰기"),
        new Title("gacha1", "§d첫 뽑기", "get", "gacha", 1, "뽑기 1번"),
        new Title("legend", "§6전설을 본 자", "get", "legend", 1, "뽑기 전설 1번"),
        new Title("legend5", "§6§l행운의 화신", "get", "legend", 5, "뽑기 전설 5번"),
        new Title("ench1", "§d첫 마법", "get", "ench", 1, "인챈트 1번"),
        new Title("ench100", "§5§l대마법사", "get", "ench", 100, "인챈트 100번"),
        new Title("up5", "§7쓸만한 장비", "get", "maxup", 5, "+5 강화 성공"),
        new Title("up7", "§b명장", "get", "maxup", 7, "+7 강화 성공"),
        new Title("up9", "§c§l신의 망치", "get", "maxup", 9, "+9 강화 성공"),
        new Title("kill100", "§c파수꾼", "get", "kill", 100, "몬스터 100마리 처치"),
        new Title("kill2000", "§4§l학살자", "get", "kill", 2000, "몬스터 2000마리 처치"),
        new Title("ore100", "§7초보 광부", "get", "ore", 100, "광석 100개 채굴"),
        new Title("ore2000", "§8§l땅굴왕", "get", "ore", 2000, "광석 2000개 채굴"),
        new Title("mole1", "§e뿅망치", "get", "mole", 1, "황금 두더지 1마리"),
        new Title("orb20", "§a경험치 흡입기", "get", "orb", 20, "경험치 구슬 20개 사용"),
        new Title("scroll20", "§d집순이 집돌이", "get", "scroll", 20, "귀환서 20번 사용"),
        new Title("portal50", "§5차원 여행자", "get", "portal", 50, "포탈 50번 타기"),
        new Title("death100", "§8§l윤회", "hidden", "death", 100, "숨겨진 조건"),
        new Title("brag100", "§d§l슈퍼스타", "hidden", "brag", 100, "숨겨진 조건"),
        new Title("sleep100", "§9§l겨울잠", "hidden", "sleep", 100, "숨겨진 조건"),
        new Title("angel2", "§f§l산타클로스", "hidden", "sent", 200000, "숨겨진 조건"),
        new Title("titles10", "§f칭호 수집가", "get", "titles", 10, "칭호 10개 모으기"),
        new Title("titles30", "§b칭호 사냥꾼", "get", "titles", 30, "칭호 30개 모으기"),
        new Title("titles50", "§d§l칭호 박사", "get", "titles", 50, "칭호 50개 모으기"),
        new Title("titles70", "§6§l★ 칭호 마스터", "get", "titles", 70, "칭호 70개 모으기"),
        new Title("cactus", "§2선인장 포옹", "hidden", "cactus", 1, "숨겨진 조건"),
        new Title("starve", "§6배고픈 영혼", "hidden", "starve", 1, "숨겨진 조건"),
        new Title("boom", "§c폭발은 예술", "hidden", "boom", 3, "숨겨진 조건"),
        new Title("fire", "§c불타는 청춘", "hidden", "fire", 3, "숨겨진 조건"),
        new Title("milk", "§f우유 중독", "hidden", "milk", 10, "숨겨진 조건"),
        new Title("spider", "§5거미 눈 시식가", "hidden", "spider", 5, "숨겨진 조건"),
        new Title("cookie", "§6쿠키 몬스터", "hidden", "cookie", 64, "숨겨진 조건"),
        new Title("chorus", "§d순간이동 맛집", "hidden", "chorus", 10, "숨겨진 조건"),
        new Title("sneak", "§8닌자", "hidden", "sneak", 1000, "숨겨진 조건"),
        new Title("jump", "§b캥거루", "hidden", "jump", 5000, "숨겨진 조건"),
        new Title("drop", "§7흘리고 다니는 사람", "hidden", "drop", 500, "숨겨진 조건"),
        new Title("egg", "§e계란 투척범", "hidden", "egg", 50, "숨겨진 조건"),
        new Title("snow", "§f눈싸움 대장", "hidden", "snowball", 100, "숨겨진 조건"),
        new Title("king_gacha", "§5§l♛ 뽑기의 제왕", "top", "gacha", 30, "뽑기 횟수 서버 1등 (30 이상)"),
        new Title("king_kill", "§c§l♛ 전장의 지배자", "top", "kill", 300, "몬스터 처치 서버 1등 (300 이상)"),
        new Title("king_ore", "§8§l♛ 광산왕", "top", "ore", 300, "광석 채굴 서버 1등 (300 이상)"),
        new Title("king_mole", "§e§l♛ 두더지 사냥왕", "top", "mole", 10, "황금 두더지 서버 1등 (10 이상)"),
        new Title("king_gold", "§6§l♛ 황금의 주인", "top", "gold", 50, "황금 작물 서버 1등 (50 이상)"),
        new Title("king_spent", "§d§l♛ 플렉스왕", "top", "spent", 50000, "쓴 돈 서버 1등 (50000 이상)"),
        new Title("king_death", "§4§l♛ 죽음의 단골", "top", "death", 10, "죽은 횟수 서버 1등 (10 이상)"),
        new Title("f_harvest", "§a§l★ 최초의 대농", "first", "harvest", 1000, "서버 최초 작물 1000번 수확"),
        new Title("f_fish", "§b§l★ 최초의 선장", "first", "fish", 300, "서버 최초 물고기 300마리"),
        new Title("f_up7", "§c§l★ 최초의 명장", "first", "maxup", 7, "서버 최초 +7 강화"),
        new Title("f_kill", "§4§l★ 최초의 영웅", "first", "kill", 1000, "서버 최초 몬스터 1000마리"),
        new Title("f_ore", "§7§l★ 최초의 광맥", "first", "ore", 1000, "서버 최초 광석 1000개"),
        new Title("f_sold", "§e§l★ 최초의 상단주", "first", "sold", 100000, "서버 최초 누적 판매 100,000원"),
        new Title("f_titles30", "§f§l★ 선두 주자", "first", "titles", 30, "서버 최초 칭호 30개"),
        new Title("f_titles60", "§6§l★ 독주", "first", "titles", 60, "서버 최초 칭호 60개"),
        new Title("ender", "§x§8§a§2§b§f§f§l⚔§x§9§f§2§e§e§d§l §x§b§5§3§2§d§a§l드§x§c§a§3§5§c§8§l래§x§d§f§3§8§b§6§l곤§x§f§4§3§b§a§3§l §x§f§f§4§9§9§1§l슬§x§f§f§6§1§7§e§l레§x§f§f§7§9§6§b§l이§x§f§f§9§1§5§8§l어§x§f§f§a§9§4§6§l §x§f§f§c§1§3§3§l⚔", "special", "", 0, "엔더 드래곤을 쓰러뜨린 자"),
        new Title("eagle_hunter", "§6독수리 사냥꾼", "get", "eaglekill", 1, "거대 독수리 쓰러뜨리기"),
        new Title("eagle_rider", "§e§l하늘의 주인", "get", "eagle", 1, "독수리 탈것 얻기"),
        new Title("million", "§6§l★ 최초의 대부호", "first", "", 0, "서버 최초 소지금 300,000원"),
        new Title("wizard", "§b§l★ 마법의 선구자", "first", "", 0, "서버 최초 III 인챈트"),
        new Title("smith", "§d§l★ 전설의 대장장이", "first", "", 0, "서버 최초 +10 강화"),
        new Title("dragon", "§e§l★ 용왕의 선택", "first", "", 0, "서버 최초 황금 비단잉어"),
        new Title("heaven", "§5§l★ 하늘이 내린 자", "first", "", 0, "서버 최초 뽑기 전설 등급"));

    int stat(UUID u, String k) { return ranks.getInt(u + "." + k); }
    boolean owns(Player p, Title t) { return owns(p.getUniqueId(), t); }
    boolean owns(UUID u, Title t) {
        if (!t.kind.equals("get") && !t.kind.equals("special")) return u.toString().equals(ranks.getString("unique." + t.id));
        return ranks.getBoolean(u + ".got." + t.id);
    }
    int titleCount(UUID u) { return (int) TITLES.stream().filter(t -> owns(u, t)).count(); }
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
            if (t.kind.equals("special") || (t.kind.equals("first") && t.stat.isEmpty()) || owns(p, t)) continue;
            if ((t.kind.equals("first") || t.kind.equals("hidden")) && ranks.getString("unique." + t.id) != null) continue; // 이미 주인 있음
            if ((t.stat.equals("titles") ? titleCount(u) : stat(u, t.stat)) < t.need) continue;
            if (t.kind.equals("get")) {
                ranks.set(u + ".got." + t.id, true);
                celebrate(p, t);
                continue;
            }
            String old = ranks.getString("unique." + t.id); // first·hidden 은 여기서 항상 null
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
        say("§e" + p.getName() + "님이 " + (t.kind.equals("hidden") || t.kind.equals("special") ? "§d§l히든 §e" : "") + "칭호 " + t.name + " §e획득!");
        p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        if (!t.kind.equals("get")) firework(p.getLocation(), t.kind.equals("hidden") ? 2 : 3);
    }
    void applyTitle(Player p) {
        String id = ranks.getString(p.getUniqueId() + ".title", "");
        String prefix = TITLES.stream().filter(t -> t.id.equals(id) && owns(p, t))
            .map(t -> t.name + " §f").findFirst().orElse("");
        p.displayName(colored(prefix + p.getName()));
        p.playerListName(colored(prefix + p.getName()));
    }
    void titleMenu(Player p, int page) {
        Menu menu = new Menu();
        menu.mode = "titles";
        menu.page = page;
        int pages = (TITLES.size() + 44) / 45;
        menu.inv = Bukkit.createInventory(menu, 54, Component.text("칭호 도감 " + (page + 1) + "/" + pages + " (클릭해서 장착)"));
        if (page > 0) menu.inv.setItem(45, button(Material.ARROW, "§f이전 쪽"));
        menu.inv.setItem(49, button(Material.BOOK, "§d모은 칭호 " + titleCount(p.getUniqueId()) + " / " + TITLES.size()));
        if (page < pages - 1) menu.inv.setItem(53, button(Material.ARROW, "§f다음 쪽"));
        for (int i = page * 45; i < Math.min(TITLES.size(), page * 45 + 45); i++) {
            Title t = TITLES.get(i);
            ItemStack it = new ItemStack(owns(p, t) ? Material.NAME_TAG : Material.GRAY_DYE);
            ItemMeta meta = it.getItemMeta();
            boolean secret = (t.kind.equals("hidden") || t.kind.equals("special")) && !owns(p, t);
            meta.displayName(colored(secret ? "§8§l???" : t.name));
            String holder = t.kind.equals("get") || t.kind.equals("special") ? null : ranks.getString("unique." + t.id);
            List<Component> lore = new ArrayList<>(List.of(Component.text("§7" + (secret && t.kind.equals("special") ? "숨겨진 조건" : t.how))));
            if (holder != null) lore.add(Component.text("§7현재 주인: " + ranks.getString(holder + ".name")));
            else if (t.kind.equals("hidden")) lore.add(Component.text("§8최초 발견자 한 명만 가질 수 있어요"));
            meta.lore(lore);
            it.setItemMeta(meta);
            menu.inv.setItem(i - page * 45, it);
        }
        Bukkit.getScheduler().runTask(this, () -> p.openInventory(menu.inv));
    }
    @EventHandler public void menuClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Menu menu)) return;
        e.setCancelled(true);
        Player p = (Player) e.getWhoClicked();
        int slot = e.getRawSlot();
        if (menu.mode.equals("scroll")) {
            if (slot == 11 || (slot == 15 && p.getRespawnLocation() != null))
                Bukkit.getScheduler().runTask(this, () -> { p.closeInventory(); travel(p, slot == 11); });
            return;
        }
        if (menu.mode.equals("main") || menu.mode.equals("sell")) { mainClick(p, menu.mode, slot); return; }
        if (!menu.mode.equals("titles") || slot < 0 || slot >= 54) return;
        if (slot >= 45) {
            int next = slot == 45 ? menu.page - 1 : slot == 53 ? menu.page + 1 : menu.page;
            if (next != menu.page && next >= 0 && next * 45 < TITLES.size()) titleMenu(p, next);
            return;
        }
        int index = menu.page * 45 + slot;
        if (index >= TITLES.size() || !owns(p, TITLES.get(index))) return;
        ranks.set(p.getUniqueId() + ".title", TITLES.get(index).id);
        saveRanks();
        applyTitle(p);
        p.sendMessage("§a칭호 장착: " + TITLES.get(index).name);
    }
    @EventHandler public void menuDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Menu) e.setCancelled(true);
    }

    // ───────── 시작 광장 만들기 (OP 전용) ─────────
    void plaza(Player p) {
        World w = p.getWorld();
        if (w.getEnvironment() != World.Environment.NORMAL) { p.sendMessage("§c오버월드에서만 만들 수 있어요."); return; }
        Block c = p.getLocation().getBlock().getRelative(BlockFace.DOWN);
        int r = 8;
        for (int x = -r; x <= r; x++) // 상자, 밭 같은 게 있으면 지우지 않고 중단
            for (int z = -r; z <= r; z++)
                for (int y = -1; y <= 12; y++)
                    if (c.getRelative(x, y, z).getState() instanceof org.bukkit.block.TileState) {
                        p.sendMessage("§c이 범위에 상자나 밭 같은 블록이 있어요. 다른 곳에서 해주세요.");
                        return;
                    }
        for (int x = -r; x <= r; x++)
            for (int z = -r; z <= r; z++) {
                for (int y = 1; y <= 12; y++) c.getRelative(x, y, z).setType(Material.AIR, false);
                for (int y = -4; y < 0; y++) {
                    Block under = c.getRelative(x, y, z);
                    if (under.getType().isAir() || under.isLiquid()) under.setType(Material.DIRT, false);
                }
                int edge = Math.max(Math.abs(x), Math.abs(z));
                Material floor = edge == r ? Material.STONE_BRICKS : x == 0 || z == 0 ? Material.DIRT_PATH : Material.GRASS_BLOCK;
                c.getRelative(x, 0, z).setType(floor, false);
            }
        for (int x = -r; x <= r; x += r) // 가로등
            for (int z = -r; z <= r; z += r) {
                if (x == 0 && z == 0) continue;
                c.getRelative(x, 1, z).setType(Material.OAK_FENCE, false);
                c.getRelative(x, 2, z).setType(Material.OAK_FENCE, false);
                c.getRelative(x, 3, z).setType(Material.LANTERN, false);
            }
        for (int x = 3; x <= 5; x++) // 물뿌리개 채우는 연못
            for (int z = 3; z <= 5; z++) c.getRelative(x, 0, z).setType(Material.WATER, false);
        for (int x = -6; x <= -3; x++) // 공용 밭
            for (int z = 3; z <= 4; z++) c.getRelative(x, 0, z).setType(Material.JUKEBOX);
        c.getRelative(0, 1, -5).setType(Material.LODESTONE);
        for (int x = 3; x <= 6; x += 3) // 꽃
            for (int z = -6; z <= -3; z++) c.getRelative(x, 1, z).setType(z % 2 == 0 ? Material.POPPY : Material.DANDELION, false);
        w.setSpawnLocation(c.getLocation().add(0, 1, 0));
        w.setGameRule(GameRule.SPAWN_RADIUS, 0);
        p.sendMessage("§a광장을 만들고 시작 지점으로 정했어요.");
    }

    // ───────── 보호 구역: OP 말고는 부수기 · 설치 · 폭발 · 불 · 물 모두 차단 ─────────
    boolean safe(Block b) {
        if (b.getWorld().getName().equals(ROOMS) || portalAt(b, 1) != null) return true;
        for (String area : getConfig().getStringList("protect")) {
            String[] v = area.split(",");
            if (b.getWorld().getName().equals(v[0]) && Math.abs(b.getX() - Integer.parseInt(v[1])) <= Integer.parseInt(v[3])
                    && Math.abs(b.getZ() - Integer.parseInt(v[2])) <= Integer.parseInt(v[3])) return true;
        }
        return false;
    }
    boolean deny(Player p, Block b) {
        if (p.isOp() || !safe(b)) return false;
        p.sendActionBar(Component.text("§c보호 구역이에요"));
        return true;
    }
    boolean overlap(String a, String b) {
        String[] v = a.split(","), w = b.split(",");
        int reach = Integer.parseInt(v[3]) + Integer.parseInt(w[3]);
        return v[0].equals(w[0]) && Math.abs(Integer.parseInt(v[1]) - Integer.parseInt(w[1])) <= reach
            && Math.abs(Integer.parseInt(v[2]) - Integer.parseInt(w[2])) <= reach;
    }
    void protect(Player p, String[] args) { // /보호 [반지름]  ·  /보호 해제
        List<String> areas = new ArrayList<>(getConfig().getStringList("protect"));
        Block b = p.getLocation().getBlock();
        if (args.length > 0 && (args[0].equals("off") || args[0].equals("해제"))) {
            int before = areas.size();
            if (args.length > 1 && (args[1].equals("all") || args[1].equals("전체"))) areas.clear();
            else { // 서 있는 곳의 구역 + 거기에 겹쳐 이어진 구역 모두
                List<String> found = new ArrayList<>(areas.stream().filter(a -> {
                    String[] v = a.split(",");
                    return b.getWorld().getName().equals(v[0]) && Math.abs(b.getX() - Integer.parseInt(v[1])) <= Integer.parseInt(v[3])
                        && Math.abs(b.getZ() - Integer.parseInt(v[2])) <= Integer.parseInt(v[3]);
                }).toList());
                areas.removeAll(found);
                for (int n = 0; n < found.size(); n++) {
                    String from = found.get(n);
                    var next = areas.stream().filter(a -> overlap(from, a)).toList();
                    found.addAll(next);
                    areas.removeAll(next);
                }
            }
            p.sendMessage(before == areas.size() ? "§c여기는 보호 구역이 아니에요. 전부 풀려면 /protect off all"
                : "§e보호 구역 " + (before - areas.size()) + "개를 풀었어요. 남은 구역 " + areas.size() + "개");
        } else {
            int r = args.length > 0 && args[0].matches("\\d{1,3}") ? Integer.parseInt(args[0]) : 15;
            areas.add(b.getWorld().getName() + "," + b.getX() + "," + b.getZ() + "," + r);
            p.sendMessage("§a여기를 중심으로 " + (r * 2 + 1) + "x" + (r * 2 + 1) + "칸을 보호해요. (위아래 전체)");
            for (int i = -r; i <= r; i++) // 경계 표시
                for (Location l : List.of(b.getLocation().add(i, 1, -r), b.getLocation().add(i, 1, r),
                        b.getLocation().add(-r, 1, i), b.getLocation().add(r, 1, i)))
                    p.spawnParticle(Particle.HAPPY_VILLAGER, l.add(0.5, 0, 0.5), 6, 0.2, 0.4, 0.2);
        }
        getConfig().set("protect", areas);
        saveConfig();
    }
    @EventHandler(priority = EventPriority.LOWEST) public void safeBreak(BlockBreakEvent e) {
        if (shulker(e.getBlock()) && e.getPlayer().getUniqueId().toString().equals(boxOwner(e.getBlock()))) return;
        if (deny(e.getPlayer(), e.getBlock())) e.setCancelled(true);
    }
    boolean shulker(Block b) { return org.bukkit.Tag.SHULKER_BOXES.isTagged(b.getType()); }
    String boxOwner(Block b) {
        return b.getState() instanceof org.bukkit.block.TileState t
            ? t.getPersistentDataContainer().get(key("owner"), PersistentDataType.STRING) : null;
    }
    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR) public void boxPlaced(BlockPlaceEvent e) {
        Block b = e.getBlock();
        if (!shulker(b)) return;
        String owner = e.getPlayer().getUniqueId().toString();
        Bukkit.getScheduler().runTask(this, () -> { // 내용물이 다 들어간 다음에 주인 표시
            if (!shulker(b) || !(b.getState() instanceof org.bukkit.block.TileState t)) return;
            t.getPersistentDataContainer().set(key("owner"), PersistentDataType.STRING, owner);
            t.update();
        });
    }
    @EventHandler public void boxOpen(PlayerInteractEvent e) {
        Block b = e.getClickedBlock();
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || b == null || !shulker(b) || !safe(b)) return;
        String owner = boxOwner(b);
        if (owner == null || owner.equals(e.getPlayer().getUniqueId().toString()) || e.getPlayer().isOp()) return;
        e.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
        e.getPlayer().sendActionBar(Component.text("§c다른 사람의 셜커 상자예요."));
    }
    @EventHandler(priority = EventPriority.LOWEST) public void safePlace(BlockPlaceEvent e) { if (!shulker(e.getBlock()) && deny(e.getPlayer(), e.getBlock())) e.setCancelled(true); }
    @EventHandler public void safeEmpty(PlayerBucketEmptyEvent e) { if (deny(e.getPlayer(), e.getBlock())) e.setCancelled(true); }
    @EventHandler public void safeFill(PlayerBucketFillEvent e) { if (deny(e.getPlayer(), e.getBlock())) e.setCancelled(true); }
    @EventHandler public void safeExplode(EntityExplodeEvent e) { e.blockList().removeIf(this::safe); }
    @EventHandler public void safeBlockExplode(BlockExplodeEvent e) { e.blockList().removeIf(this::safe); }
    @EventHandler public void safeBurn(BlockBurnEvent e) { if (safe(e.getBlock())) e.setCancelled(true); }
    @EventHandler public void safeChange(EntityChangeBlockEvent e) { if (safe(e.getBlock())) e.setCancelled(true); }
    @EventHandler public void safeIgnite(BlockIgniteEvent e) {
        if (safe(e.getBlock()) && (e.getPlayer() == null || !e.getPlayer().isOp())) e.setCancelled(true);
    }
    @EventHandler public void safeFlow(BlockFromToEvent e) { if (safe(e.getToBlock()) && !safe(e.getBlock())) e.setCancelled(true); }
    @EventHandler public void safePush(BlockPistonExtendEvent e) {
        if (!safe(e.getBlock()) && e.getBlocks().stream().anyMatch(x -> safe(x) || safe(x.getRelative(e.getDirection())))) e.setCancelled(true);
    }
    @EventHandler public void safePull(BlockPistonRetractEvent e) {
        if (!safe(e.getBlock()) && e.getBlocks().stream().anyMatch(this::safe)) e.setCancelled(true);
    }
    @EventHandler public void safeGrow(org.bukkit.event.world.StructureGrowEvent e) { e.getBlocks().removeIf(x -> safe(x.getBlock())); }
    @EventHandler public void safeTrample(PlayerInteractEvent e) {
        if (e.getAction() == Action.PHYSICAL && e.getClickedBlock() != null && safe(e.getClickedBlock())) e.setCancelled(true);
    }
    @EventHandler public void safeHanging(org.bukkit.event.hanging.HangingBreakEvent e) {
        if (!safe(e.getEntity().getLocation().getBlock())) return;
        if (e instanceof org.bukkit.event.hanging.HangingBreakByEntityEvent by && by.getRemover() instanceof Player p && p.isOp()) return;
        e.setCancelled(true);
    }
    @EventHandler public void safeFrame(PlayerInteractEntityEvent e) {
        if ((e.getRightClicked() instanceof ItemFrame || e.getRightClicked() instanceof ArmorStand)
                && deny(e.getPlayer(), e.getRightClicked().getLocation().getBlock())) e.setCancelled(true);
    }
    @EventHandler public void safeDecor(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof ItemFrame || e.getEntity() instanceof ArmorStand)) return;
        if (safe(e.getEntity().getLocation().getBlock()) && !(e.getDamager() instanceof Player p && p.isOp())) e.setCancelled(true);
    }
    @EventHandler public void safeSpawn(CreatureSpawnEvent e) {
        if (e.getSpawnReason() == CreatureSpawnEvent.SpawnReason.NATURAL && e.getEntity() instanceof Monster
                && safe(e.getLocation().getBlock())) e.setCancelled(true);
    }

    @EventHandler public void killCount(EntityDeathEvent e) {
        if (e.getEntity() instanceof Monster && e.getEntity().getKiller() != null) stat(e.getEntity().getKiller(), "kill", 1);
    }
    @EventHandler(ignoreCancelled = true) public void eat(PlayerItemConsumeEvent e) {
        String k = switch (e.getItem().getType()) {
            case ROTTEN_FLESH -> "rotten";
            case MILK_BUCKET -> "milk";
            case SPIDER_EYE -> "spider";
            case COOKIE -> "cookie";
            case CHORUS_FRUIT -> "chorus";
            default -> null;
        };
        if (k != null) stat(e.getPlayer(), k, 1);
    }
    void bump(Player p, String k) { // 자주 일어나는 일은 10번마다만 확인·저장
        int v = stat(p.getUniqueId(), k) + 1;
        ranks.set(p.getUniqueId() + "." + k, v);
        if (v % 10 == 0) check(p);
    }
    @EventHandler public void sneakCount(PlayerToggleSneakEvent e) { if (e.isSneaking()) bump(e.getPlayer(), "sneak"); }
    @EventHandler(ignoreCancelled = true) public void jumpCount(com.destroystokyo.paper.event.player.PlayerJumpEvent e) { bump(e.getPlayer(), "jump"); }
    @EventHandler(ignoreCancelled = true) public void dropCount(PlayerDropItemEvent e) { bump(e.getPlayer(), "drop"); }
    @EventHandler(ignoreCancelled = true) public void throwCount(ProjectileLaunchEvent e) {
        if (!(e.getEntity().getShooter() instanceof Player p)) return;
        if (e.getEntity() instanceof Egg) bump(p, "egg");
        if (e.getEntity() instanceof Snowball) bump(p, "snowball");
    }
    @EventHandler(ignoreCancelled = true) public void sleepCount(PlayerBedEnterEvent e) {
        if (e.getBedEnterResult() == PlayerBedEnterEvent.BedEnterResult.OK) stat(e.getPlayer(), "sleep", 1);
    }

    // ── 초기화: 돈, 기록, 칭호 (아이템은 그대로) ──
    void wipe(Player p) {
        String id = p.getUniqueId().toString();
        ranks.set(id, null);
        for (Title t : TITLES) if (id.equals(ranks.getString("unique." + t.id))) ranks.set("unique." + t.id, null);
        p.getPersistentDataContainer().set(key("season"), PersistentDataType.INTEGER, getConfig().getInt("season"));
        money(p, 500);
        applyTitle(p);
        p.sendMessage("§e돈, 기록, 칭호가 초기화됐어요.");
    }
    void resetCommand(Player p, String[] args) {
        if (args.length >= 1 && (args[0].equals("all") || args[0].equals("전체"))) {
            if (args.length < 2 || !(args[1].equals("confirm") || args[1].equals("확인"))) {
                p.sendMessage("§c모두의 돈·기록·칭호가 지워져요. 정말이면 /reset all confirm");
                return;
            }
            getConfig().set("season", getConfig().getInt("season") + 1); // 접속 안 한 사람은 들어올 때 초기화
            saveConfig();
            ranks = new YamlConfiguration();
            getServer().getOnlinePlayers().forEach(this::wipe);
            saveRanks();
            return;
        }
        Player target = args.length == 0 ? p : Bukkit.getPlayerExact(args[0]);
        if (target == null) { p.sendMessage("§c접속 중인 닉네임이 아니에요."); return; }
        wipe(target);
    }

    @EventHandler(priority = EventPriority.LOW) public void safeFight(EntityDamageByEntityEvent e) {
        Entity from = e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Entity sh ? sh : e.getDamager();
        boolean inside = safe(e.getEntity().getLocation().getBlock()) || safe(from.getLocation().getBlock());
        if (!inside) return;
        if (e.getEntity() instanceof Player) e.setCancelled(true); // 누구도 사람을 때릴 수 없음
        else if (from instanceof Player p && !p.isOp() && !(e.getEntity() instanceof Monster)) e.setCancelled(true);
    }
    @EventHandler public void safeCombust(EntityCombustByEntityEvent e) {
        if (e.getEntity() instanceof Player && safe(e.getEntity().getLocation().getBlock())) e.setCancelled(true);
    }
    @EventHandler public void noTntPrime(TNTPrimeEvent e) { e.setCancelled(true); }
    @EventHandler public void noTntEntity(EntitySpawnEvent e) {
        if (e.getEntity() instanceof TNTPrimed || e.getEntity() instanceof org.bukkit.entity.minecart.ExplosiveMinecart) e.setCancelled(true);
    }
    @EventHandler public void noTntPlace(BlockPlaceEvent e) {
        if (e.getBlock().getType() == Material.TNT) {
            e.setCancelled(true);
            e.getPlayer().sendActionBar(Component.text("§cTNT는 사용할 수 없어요"));
        }
    }

    // ───────── 별도 공간(공허 세계)과 포탈 ─────────
    static final String ROOMS = "sunny_rooms";
    static final Map<String, String> PLACES = Map.of("plaza", "광장", "shop", "상점", "enchant", "인챈트방",
        "fishing", "낚시터", "wild", "야생");
    static final Map<String, String> ALIAS = Map.of("광장", "plaza", "상점", "shop", "인챈트", "enchant", "인챈트방", "enchant",
        "낚시", "fishing", "낚시터", "fishing", "야생", "wild");
    static final Map<String, Integer> ROOM_X = Map.of("shop", 0, "enchant", 300, "fishing", 600);
    final Map<UUID, Long> portalCooldown = new HashMap<>();

    void setupRooms() {
        World w = new WorldCreator(ROOMS).generator(new org.bukkit.generator.ChunkGenerator() {}).createWorld();
        w.setGameRule(GameRule.DO_MOB_SPAWNING, false);
        w.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
        w.setGameRule(GameRule.DO_WEATHER_CYCLE, false);
        w.setTime(6000);
        ROOM_X.forEach((name, x) -> buildRoom(w, name, x));
    }
    void buildRoom(World w, String name, int cx) { // 처음 한 번만 만듦
        if (!w.getBlockAt(cx, 99, 0).getType().isAir()) return;
        int r = 14;
        for (int x = -r; x <= r; x++)
            for (int z = -r; z <= r; z++) {
                boolean edge = Math.max(Math.abs(x), Math.abs(z)) == r;
                Material floor = edge ? Material.STONE_BRICKS : name.equals("enchant") ? Material.DEEPSLATE_TILES
                    : name.equals("shop") ? Material.SPRUCE_PLANKS : Material.GRASS_BLOCK;
                for (int y = 95; y < 99; y++) w.getBlockAt(cx + x, y, z).setType(Material.STONE, false);
                w.getBlockAt(cx + x, 99, z).setType(floor, false);
                if (edge) w.getBlockAt(cx + x, 100, z).setType(Material.OAK_FENCE);
                if (name.equals("fishing") && Math.abs(x) <= 8 && z >= -2 && z <= 11)
                    for (int y = 96; y <= 99; y++) w.getBlockAt(cx + x, y, z).setType(Material.WATER, false);
            }
        for (int x = -r + 1; x <= r - 1; x += r - 1)
            for (int z = -r + 1; z <= r - 1; z += r - 1)
                if (x != 0 || z != 0) w.getBlockAt(cx + x, 100, z).setType(Material.LANTERN);
        if (name.equals("enchant")) w.getBlockAt(cx, 100, 5).setType(Material.LODESTONE);
    }
    String place(Location l) { return l.getWorld().getName() + "," + l.getX() + "," + l.getY() + "," + l.getZ() + "," + l.getYaw(); }
    Location destination(String name) {
        String saved = getConfig().getString("arrive." + name);
        if (saved != null) {
            String[] v = saved.split(",");
            World w = Bukkit.getWorld(v[0]);
            if (w != null) return new Location(w, Double.parseDouble(v[1]), Double.parseDouble(v[2]), Double.parseDouble(v[3]), Float.parseFloat(v[4]), 0);
        }
        if (ROOM_X.containsKey(name)) return new Location(Bukkit.getWorld(ROOMS), ROOM_X.get(name) + 0.5, 100, -8.5, 0, 0);
        World main = getServer().getWorlds().get(0);
        if (name.equals("wild")) {
            Location l = new Location(main, -316.5, 65, 1265.5);
            if (!l.getBlock().isPassable() || !l.getBlock().getRelative(BlockFace.UP).isPassable())
                l.setY(main.getHighestBlockYAt(-317, 1265) + 1);
            return l;
        }
        return main.getSpawnLocation().add(0.5, 0, 0.5);
    }
    // 저장 형식: 목적지;세계;x1;y1;z1;x2;y2;z2
    String portalAt(Block b, int margin) {
        for (String line : getConfig().getStringList("portals")) {
            String[] v = line.split(";");
            if (b.getWorld().getName().equals(v[1])
                    && b.getX() >= Integer.parseInt(v[2]) - margin && b.getX() <= Integer.parseInt(v[5]) + margin
                    && b.getY() >= Integer.parseInt(v[3]) - margin && b.getY() <= Integer.parseInt(v[6]) + margin
                    && b.getZ() >= Integer.parseInt(v[4]) - margin && b.getZ() <= Integer.parseInt(v[7]) + margin) return line;
        }
        return null;
    }
    void makePortal(Player p, String dest) { // 3칸 앞에, 바라보는 방향을 막는 문 모양
        BlockFace front = p.getFacing();
        int sx = -front.getModZ(), sz = front.getModX();
        Block c = p.getLocation().getBlock().getRelative(front, 3);
        for (int a = -2; a <= 2; a++)
            for (int y = -1; y <= 3; y++) {
                Block b = c.getRelative(sx * a, y, sz * a);
                if (b.getState() instanceof org.bukkit.block.TileState || portalAt(b, 0) != null) {
                    p.sendMessage("§c이 자리에 상자, 밭, 다른 포탈이 있어요.");
                    return;
                }
            }
        Block one = c.getRelative(-sx, 0, -sz), two = c.getRelative(sx, 2, sz);
        List<String> portals = new ArrayList<>(getConfig().getStringList("portals"));
        portals.add(dest + ";" + c.getWorld().getName() + ";" + Math.min(one.getX(), two.getX()) + ";" + one.getY() + ";"
            + Math.min(one.getZ(), two.getZ()) + ";" + Math.max(one.getX(), two.getX()) + ";" + two.getY() + ";" + Math.max(one.getZ(), two.getZ()));
        getConfig().set("portals", portals); // 블록을 놓기 전에 저장해야 포탈 블록이 유지됨
        saveConfig();
        var inside = (org.bukkit.block.data.Orientable) Material.NETHER_PORTAL.createBlockData();
        inside.setAxis(sx != 0 ? Axis.X : Axis.Z);
        for (int a = -2; a <= 2; a++)
            for (int y = -1; y <= 3; y++) {
                Block b = c.getRelative(sx * a, y, sz * a);
                if (Math.abs(a) == 2 || y == -1 || y == 3) b.setType(Material.CRYING_OBSIDIAN, false);
                else b.setBlockData(inside, false);
            }
        Block sign = c.getRelative(0, 4, 0);
        sign.getWorld().spawn(sign.getLocation().add(0.5, 0.3, 0.5), TextDisplay.class, t -> {
            t.text(Component.text("§e§l" + PLACES.get(dest)));
            t.setBillboard(Display.Billboard.CENTER);
            t.addScoreboardTag("portal_sign");
        });
        p.sendMessage("§a" + PLACES.get(dest) + " 포탈을 만들었어요.");
    }
    void removePortal(Player p) {
        String found = portalAt(p.getLocation().getBlock(), 5);
        if (found == null) { p.sendMessage("§c5칸 안에 포탈이 없어요."); return; }
        String[] v = found.split(";");
        List<String> portals = new ArrayList<>(getConfig().getStringList("portals"));
        portals.remove(found);
        getConfig().set("portals", portals);
        saveConfig();
        World w = p.getWorld();
        for (int x = Integer.parseInt(v[2]); x <= Integer.parseInt(v[5]); x++)
            for (int y = Integer.parseInt(v[3]); y <= Integer.parseInt(v[6]); y++)
                for (int z = Integer.parseInt(v[4]); z <= Integer.parseInt(v[7]); z++) w.getBlockAt(x, y, z).setType(Material.AIR, false);
        p.getNearbyEntities(8, 8, 8).stream().filter(x -> x.getScoreboardTags().contains("portal_sign")).forEach(Entity::remove);
        p.sendMessage("§e포탈을 지웠어요. 남은 틀은 직접 치워주세요.");
    }
    void portalCommand(Player p, String[] args) {
        String action = args.length > 0 ? args[0] : "";
        String name = args.length > 1 ? ALIAS.getOrDefault(args[1], args[1]) : "";
        if (action.equals("remove")) removePortal(p);
        else if (!PLACES.containsKey(name))
            p.sendMessage("§c사용법: /portal make|go|arrive 이름(shop, enchant, fishing, wild, plaza)  ·  /portal remove");
        else if (action.equals("make")) makePortal(p, name);
        else if (action.equals("go")) p.teleport(destination(name));
        else if (action.equals("arrive")) {
            getConfig().set("arrive." + name, place(p.getLocation()));
            saveConfig();
            p.sendMessage("§a여기를 " + PLACES.get(name) + " 도착 지점으로 정했어요.");
        }
    }
    @EventHandler public void walkPortal(PlayerMoveEvent e) {
        if (!e.hasChangedBlock()) return;
        Player p = e.getPlayer();
        if (p.getWorld().getName().equals(ROOMS) && e.getTo().getY() < 60) { // 섬 밖으로 떨어지면 광장으로
            p.setFallDistance(0);
            Bukkit.getScheduler().runTask(this, () -> p.teleport(destination("plaza")));
            return;
        }
        String found = portalAt(e.getTo().getBlock(), 0);
        if (found == null || portalCooldown.getOrDefault(p.getUniqueId(), 0L) > System.currentTimeMillis()) return;
        portalCooldown.put(p.getUniqueId(), System.currentTimeMillis() + 2000);
        String dest = found.split(";")[0];
        Bukkit.getScheduler().runTask(this, () -> {
            p.teleport(destination(dest));
            p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1f);
            p.sendActionBar(Component.text("§e" + PLACES.get(dest)));
            stat(p, "portal", 1);
        });
    }
    @EventHandler public void portalPhysics(BlockPhysicsEvent e) {
        if (e.getBlock().getType() == Material.NETHER_PORTAL && portalAt(e.getBlock(), 0) != null) e.setCancelled(true);
    }
    @EventHandler public void noVanillaPortal(PlayerPortalEvent e) {
        if (portalAt(e.getFrom().getBlock(), 1) != null) e.setCancelled(true);
    }
    @EventHandler public void noEntityPortal(EntityPortalEvent e) {
        if (portalAt(e.getFrom().getBlock(), 1) != null) e.setCancelled(true);
    }

    // ───────── 돈 · 상점 ─────────
    int money(Player p) { return p.getPersistentDataContainer().getOrDefault(key("money"), PersistentDataType.INTEGER, 0); }
    void money(Player p, int v) {
        p.getPersistentDataContainer().set(key("money"), PersistentDataType.INTEGER, v);
        ranks.set(p.getUniqueId() + ".name", p.getName());
        ranks.set(p.getUniqueId() + ".money", v);
        if (v >= 300000) first(p, "million");
        check(p);
    }
    @EventHandler public void join(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (!p.hasPlayedBefore()) {
            money(p, 500);
            p.getInventory().addItem(new ItemStack(Material.JUKEBOX, 4), can());
        }
        if (p.getPersistentDataContainer().getOrDefault(key("season"), PersistentDataType.INTEGER, 0) != getConfig().getInt("season"))
            wipe(p);
        applyTitle(p);
        boards.remove(p.getUniqueId());
        String day = today().toString();
        if (!day.equals(p.getPersistentDataContainer().get(key("day"), PersistentDataType.STRING))) {
            p.getPersistentDataContainer().set(key("day"), PersistentDataType.STRING, day);
            money(p, money(p) + 200);
            p.sendMessage("§a출석 보상 200원!");
        }
        p.sendMessage("§e오늘의 인기 작물: " + special().name + " (판매가·씨앗값 1.5배)");
    }

    static class Shop implements InventoryHolder {
        Inventory inv;
        String mode = "buy"; // buy, qty(개수 고르기), crop, fish
        ItemStack item; // qty 창: 살 물건, 묶음 값, 개수, 돌아갈 상점
        int price, qty;
        Shop from;
        final Map<Integer, ItemStack> goods = new HashMap<>();
        final Map<Integer, Integer> cost = new HashMap<>();
        public Inventory getInventory() { return inv; }
    }
    void sellSlot(Shop s, int slot, ItemStack item, int price) {
        ItemStack icon = item.clone();
        ItemMeta meta = icon.getItemMeta();
        List<Component> lore = meta.hasLore() ? new ArrayList<>(meta.lore()) : new ArrayList<>();
        lore.add(Component.text("§6가격 " + price + "원"));
        meta.lore(lore);
        icon.setItemMeta(meta);
        s.inv.setItem(slot, icon);
        s.goods.put(slot, item);
        s.cost.put(slot, price);
    }
    ItemStack button(Material m, String name, String... lines) {
        ItemStack it = make(m, name, null, "button", "1");
        ItemMeta meta = it.getItemMeta();
        meta.lore(Arrays.stream(lines).map(x -> (Component) Component.text("§7" + x)).toList());
        it.setItemMeta(meta);
        return it;
    }
    ItemStack wallet(Player p) { return button(Material.GOLD_INGOT, "§6내 돈: " + money(p) + "원"); }
    void openShop(Player p) {
        Shop s = new Shop();
        s.inv = Bukkit.createInventory(s, 54, Component.text("상점 | 오늘 1.5배: " + special().name));
        for (int i = 0; i < CROPS.size(); i++) sellSlot(s, i, seed(CROPS.get(i)), CROPS.get(i) == special() ? CROPS.get(i).seed * 3 / 2 : CROPS.get(i).seed);
        sellSlot(s, 9, new ItemStack(Material.JUKEBOX), 300);
        sellSlot(s, 10, can(), 300);
        sellSlot(s, 11, orb(), 800);
        sellSlot(s, 12, scroll(), 250);
        sellSlot(s, 18, stone(), 3000);
        sellSlot(s, 19, keeper(), 50000);
        sellSlot(s, 20, eagle.ticket(), 30000);
        s.inv.setItem(49, wallet(p));
        p.openInventory(s.inv);
    }
    static final Map<Material, Integer> ORES = Map.of(Material.IRON_INGOT, 45, Material.GOLD_INGOT, 90,
        Material.DIAMOND, 450, Material.EMERALD, 90);
    void openFood(Player p) {
        Shop s = new Shop();
        s.inv = Bukkit.createInventory(s, 54, Component.text("음식 상점"));
        sellSlot(s, 0, new ItemStack(Material.BREAD, 8), 120);
        sellSlot(s, 1, new ItemStack(Material.BAKED_POTATO, 8), 120);
        sellSlot(s, 2, new ItemStack(Material.COOKED_CHICKEN, 8), 180);
        sellSlot(s, 3, new ItemStack(Material.COOKED_PORKCHOP, 8), 220);
        sellSlot(s, 4, new ItemStack(Material.COOKED_BEEF, 8), 220);
        sellSlot(s, 5, new ItemStack(Material.GOLDEN_CARROT, 8), 450);
        sellSlot(s, 6, new ItemStack(Material.CAKE), 250);
        sellSlot(s, 7, new ItemStack(Material.GOLDEN_APPLE), 800);
        s.inv.setItem(49, wallet(p));
        p.openInventory(s.inv);
    }
    boolean sellable(ItemStack it, String mode) {
        if (mode.equals("ore")) return it != null && !it.hasItemMeta() && ORES.containsKey(it.getType());
        return tag(it, mode) != null && value(it) > 0;
    }
    boolean rare(ItemStack it) { return tag(it, "gold") != null || tag(it, "special") != null; }
    void openSell(Player p, String mode) {
        Shop s = new Shop();
        s.mode = mode;
        s.inv = Bukkit.createInventory(s, 54, Component.text(mode.equals("crop") ? "작물 판매" : mode.equals("ore") ? "광물 판매" : "물고기 판매"));
        fillSell(p, s);
        p.openInventory(s.inv);
    }
    void fillSell(Player p, Shop s) {
        s.inv.clear();
        ItemStack[] bag = p.getInventory().getStorageContents();
        for (int i = 0; i < bag.length; i++) {
            if (!sellable(bag[i], s.mode)) continue;
            ItemStack icon = bag[i].clone();
            ItemMeta meta = icon.getItemMeta();
            List<Component> lore = new ArrayList<>(List.of(Component.text("§6판매가 " + value(bag[i]) + "원 §7(클릭)")));
            if (rare(bag[i])) lore.add(Component.text("§d✨ 특별! 모두 팔기에서 제외돼요"));
            meta.lore(lore);
            icon.setItemMeta(meta);
            s.inv.setItem(i, icon);
        }
        s.inv.setItem(45, button(Material.ARROW, "§f닫기"));
        s.inv.setItem(49, wallet(p));
        s.inv.setItem(53, button(Material.EMERALD, "§a일반 등급 모두 팔기", "특별한 건 남겨둬요"));
    }
    void openMain(Player p) {
        Menu menu = new Menu();
        menu.mode = "main";
        menu.inv = Bukkit.createInventory(menu, 27, Component.text("칭호 레이스 메뉴"));
        menu.inv.setItem(4, wallet(p));
        menu.inv.setItem(11, button(Material.NAME_TAG, "§b칭호 도감"));
        menu.inv.setItem(13, button(Material.GOLD_BLOCK, "§e랭킹", "칭호 레이스 · 부자 순위"));
        menu.inv.setItem(15, button(Material.SPYGLASS, "§6자랑하기", "손에 든 아이템을 모두에게 보여줘요"));
        menu.inv.setItem(22, button(Material.EMERALD, "§a사고팔기 · 강화 · 뽑기", "광장 상인에게 가세요"));
        p.openInventory(menu.inv);
    }
    void openSellMenu(Player p) {
        Menu menu = new Menu();
        menu.mode = "sell";
        menu.inv = Bukkit.createInventory(menu, 27, Component.text("무엇을 팔까요?"));
        menu.inv.setItem(4, wallet(p));
        menu.inv.setItem(11, button(Material.WHEAT, "§a작물 판매"));
        menu.inv.setItem(15, button(Material.COD, "§b물고기 판매"));
        menu.inv.setItem(13, button(Material.DIAMOND, "§e광물 판매", "철 · 금 · 다이아 · 에메랄드"));
        p.openInventory(menu.inv);
    }
    void mainClick(Player p, String mode, int slot) {
        Bukkit.getScheduler().runTask(this, () -> {
            if (mode.equals("sell")) {
                if (slot == 11) openSell(p, "crop");
                if (slot == 15) openSell(p, "fish");
                if (slot == 13) openSell(p, "ore");
                return;
            }
            switch (slot) {
                case 11 -> titleMenu(p, 0);
                case 13 -> { p.closeInventory(); p.performCommand("sunnyfarm:rank"); }
                case 15 -> { p.closeInventory(); brag(p); }
                default -> { }
            }
        });
    }

    // ───────── 상인 NPC · 상점 가판대 ─────────
    static final Map<String, String> NPCS = Map.of("shop", "§a§l잡화 상인", "sell", "§e§l수매 상인", "crop", "§a§l작물 상인", "fish", "§b§l생선 상인",
        "upgrade", "§c§l대장장이", "gacha", "§d§l뽑기 상인",
        "ore", "§7§l광물 상인", "food", "§6§l음식 상인");
    void npc(Location at, String type) {
        at.getWorld().spawn(at, Villager.class, v -> {
            v.customName(Component.text(NPCS.get(type)));
            v.setCustomNameVisible(true);
            v.setProfession(type.equals("shop") ? Villager.Profession.FARMER : type.equals("sell") ? Villager.Profession.LIBRARIAN
                : type.equals("crop") ? Villager.Profession.BUTCHER : type.equals("fish") ? Villager.Profession.FISHERMAN
                : type.equals("upgrade") ? Villager.Profession.WEAPONSMITH : type.equals("ore") ? Villager.Profession.TOOLSMITH
                : type.equals("food") ? Villager.Profession.SHEPHERD : Villager.Profession.CLERIC);
            v.setAI(false);
            v.setInvulnerable(true);
            v.setSilent(true);
            v.setRemoveWhenFarAway(false);
            v.getPersistentDataContainer().set(key("npc"), PersistentDataType.STRING, type);
        });
    }
    void npcCommand(Player p, String[] args) { // /npc shop|sell|upgrade|gacha|remove
        String type = args.length > 0 ? args[0] : "";
        if (type.equals("remove")) {
            p.getNearbyEntities(3, 3, 3).stream()
                .filter(x -> x.getPersistentDataContainer().has(key("npc"), PersistentDataType.STRING))
                .forEach(Entity::remove);
            p.sendMessage("§e근처 상인을 지웠어요.");
        } else if (NPCS.containsKey(type)) {
            Location at = p.getLocation().getBlock().getLocation().add(0.5, 0, 0.5);
            at.setYaw(p.getLocation().getYaw());
            npc(at, type);
        } else p.sendMessage("§c사용법: /npc shop | crop | fish | ore | food | upgrade | gacha | remove");
    }
    void stall(Player p) { // 서 있는 곳에, 바라보는 쪽이 손님 쪽인 7x3 가판대
        BlockFace front = p.getFacing();
        int fx = front.getModX(), fz = front.getModZ();
        Block o = p.getLocation().getBlock();
        java.util.function.BiFunction<Integer, Integer, Block> at = (a, d) -> o.getRelative(-fz * a + fx * d, 0, fx * a + fz * d);
        for (int a = -3; a <= 3; a++)
            for (int d = -1; d <= 1; d++)
                for (int y = 0; y <= 3; y++)
                    if (at.apply(a, d).getRelative(0, y, 0).getState() instanceof org.bukkit.block.TileState) {
                        p.sendMessage("§c이 자리에 상자나 밭 같은 블록이 있어요.");
                        return;
                    }
        for (int a = -3; a <= 3; a++)
            for (int d = -1; d <= 1; d++) {
                Block base = at.apply(a, d);
                for (int y = 0; y <= 2; y++) base.getRelative(0, y, 0).setType(Material.AIR);
                base.getRelative(0, 3, 0).setType(a % 2 == 0 ? Material.WHITE_WOOL : Material.RED_WOOL);
                boolean end = Math.abs(a) == 3;
                if (d == 1) base.setType(end ? Material.BARREL : Material.SPRUCE_SLAB);
                if (end && d != 0)
                    for (int y = d == 1 ? 1 : 0; y <= 2; y++) base.getRelative(0, y, 0).setType(Material.OAK_FENCE);
            }
        for (int a : new int[]{-2, 2}) {
            Block lamp = at.apply(a, 0).getRelative(0, 2, 0);
            var data = (org.bukkit.block.data.type.Lantern) Material.LANTERN.createBlockData();
            data.setHanging(true);
            lamp.setBlockData(data);
        }
        String[] types = {"shop", "crop", "fish", "upgrade", "gacha"};
        for (int i = 0; i < types.length; i++) {
            Location l = at.apply(i - 2, 0).getLocation().add(0.5, 0, 0.5);
            l.setDirection(new org.bukkit.util.Vector(fx, 0, fz));
            npc(l, types[i]);
        }
        p.teleport(at.apply(0, 3).getLocation().add(0.5, 0, 0.5));
        p.sendMessage("§a상점을 지었어요.");
    }
    @EventHandler public void talk(PlayerInteractEntityEvent e) {
        String type = e.getRightClicked().getPersistentDataContainer().get(key("npc"), PersistentDataType.STRING);
        if (type == null) return;
        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND) return;
        openNpc(e.getPlayer(), type);
    }

    void grant(Player p, String[] args) { // /칭호지급 닉네임 [회수]
        Player to = args.length > 0 ? Bukkit.getPlayerExact(args[0]) : null;
        if (to == null) { p.sendMessage("§c사용법: /칭호지급 닉네임  (접속 중인 사람, 뒤에 '회수'를 붙이면 뺏어요)"); return; }
        Title t = TITLES.stream().filter(x -> x.id.equals("ender")).findFirst().orElseThrow();
        String path = to.getUniqueId() + ".got." + t.id;
        if (args.length > 1 && args[1].equals("회수")) {
            ranks.set(path, null);
            p.sendMessage("§e칭호를 회수했어요.");
        } else if (owns(to, t)) {
            p.sendMessage("§e이미 가지고 있어요.");
            return;
        } else {
            ranks.set(path, true);
            ranks.set(to.getUniqueId() + ".title", t.id); // 바로 장착
            celebrate(to, t);
        }
        ranks.set(to.getUniqueId() + ".name", to.getName());
        saveRanks();
        applyTitle(to);
    }
    void brag(Player p) {
        ItemStack it = p.getInventory().getItemInMainHand();
        if (it.getType().isAir()) { p.sendMessage("§c자랑할 아이템을 손에 들어주세요."); return; }
        stat(p, "brag", 1);
        Bukkit.broadcast(Component.text("§e[자랑] " + p.getName() + "님: ").append(it.displayName()));
    }
    @EventHandler public void swapMenu(PlayerSwapHandItemsEvent e) { // 웅크리고 F
        if (!e.getPlayer().isSneaking()) return;
        e.setCancelled(true);
        openMain(e.getPlayer());
    }

    @Override public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) return true;
        if (cmd.getName().equals("money")) { p.sendMessage("§6소지금: " + money(p) + "원"); return true; }
        if (cmd.getName().equals("rank")) {
            p.sendMessage("§d=== 칭호 레이스 (전체 " + TITLES.size() + "개) ===");
            var race = ranks.getKeys(false).stream().filter(k -> ranks.contains(k + ".money")).map(UUID::fromString)
                .sorted(Comparator.comparingInt((UUID u) -> titleCount(u)).reversed()).limit(10).toList();
            for (int i = 0; i < race.size(); i++)
                p.sendMessage((i + 1) + "위 " + ranks.getString(race.get(i) + ".name") + " - " + titleCount(race.get(i)) + "개");
            p.sendMessage("§e=== 부자 랭킹 ===");
            var top = ranks.getKeys(false).stream().filter(k -> ranks.contains(k + ".money"))
                .sorted(Comparator.comparingInt((String k) -> ranks.getInt(k + ".money")).reversed()).limit(10).toList();
            for (int i = 0; i < top.size(); i++)
                p.sendMessage((i + 1) + "위 " + ranks.getString(top.get(i) + ".name") + " - " + ranks.getInt(top.get(i) + ".money") + "원");
            return true;
        }
        if (!p.isOp() && Set.of("shop", "upgrade", "gacha").contains(cmd.getName())) {
            p.sendMessage("§c광장에 있는 상인에게 가세요.");
            return true;
        }
        switch (cmd.getName()) {
            case "grant" -> { grant(p, args); return true; }
            case "eagle" -> { eagle.command(p); return true; }
            case "npc" -> { npcCommand(p, args); return true; }
            case "portal" -> { portalCommand(p, args); return true; }
            case "reset" -> { resetCommand(p, args); return true; }
            case "stall" -> { stall(p); return true; }
            case "menu" -> { openMain(p); return true; }
            case "plaza" -> { plaza(p); return true; }
            case "protect" -> { protect(p, args); return true; }
            case "givemoney" -> { // /돈지급 금액  또는  /돈지급 닉네임 금액
                Player to = args.length == 2 ? Bukkit.getPlayerExact(args[0]) : p;
                String num = args.length > 0 ? args[args.length - 1] : "";
                if (to == null || !num.matches("\\d{1,9}")) { p.sendMessage("§c사용법: /돈지급 [닉네임] 금액"); return true; }
                reward(to, Integer.parseInt(num));
                return true;
            }
            case "brag" -> { brag(p); return true; }
            case "upgrade" -> { openWork(p, "upgrade"); return true; }
            case "gacha" -> { openWork(p, "gacha"); return true; }
            case "title" -> { titleMenu(p, 0); return true; }
            case "send" -> {
                Player to = args.length == 2 ? Bukkit.getPlayerExact(args[0]) : null;
                int amount = args.length == 2 && args[1].matches("\\d{1,8}") ? Integer.parseInt(args[1]) : 0;
                if (to == null || to == p || amount <= 0) { p.sendMessage("§c사용법: /송금 닉네임 금액"); return true; }
                if (pay(p, amount)) { stat(p, "sent", amount); reward(to, amount); p.sendMessage("§a" + to.getName() + "님에게 " + amount + "원을 보냈어요."); }
                return true;
            }
            default -> { }
        }
        openShop(p);
        return true;
    }
    @EventHandler public void shopClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Shop s)) return;
        e.setCancelled(true);
        Player p = (Player) e.getWhoClicked();
        int slot = e.getRawSlot();
        if (slot < 0 || slot >= 54) return;
        if (s.mode.equals("qty")) { qtyClick(p, s, slot); return; }
        if (!s.mode.equals("buy")) {
            if (slot == 45) { Bukkit.getScheduler().runTask(this, () -> p.closeInventory()); return; }
            ItemStack[] bag = p.getInventory().getStorageContents();
            int gain = 0;
            for (int i = 0; i < bag.length; i++) {
                boolean chosen = slot == i || (slot == 53 && !rare(bag[i]));
                if (!chosen || !sellable(bag[i], s.mode)) continue;
                gain += value(bag[i]);
                p.getInventory().setItem(i, null);
            }
            if (gain > 0) {
                stat(p, "sold", gain);
                money(p, money(p) + gain);
                p.sendMessage("§a+" + gain + "원");
                p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
            }
            fillSell(p, s);
            return;
        }
        ItemStack item = s.goods.get(slot);
        if (item == null) return;
        Shop q = new Shop();
        q.mode = "qty";
        q.item = item;
        q.price = s.cost.get(slot);
        q.qty = 1;
        q.from = s;
        q.inv = Bukkit.createInventory(q, 27, Component.text("몇 개 살까요?"));
        drawQty(p, q);
        Bukkit.getScheduler().runTask(this, () -> p.openInventory(q.inv));
    }
    void drawQty(Player p, Shop q) {
        ItemStack show = q.item.clone();
        show.setAmount(Math.max(1, Math.min(show.getMaxStackSize(), q.item.getAmount() * q.qty)));
        q.inv.setItem(4, wallet(p));
        q.inv.setItem(10, button(Material.RED_CONCRETE, "§c-10"));
        q.inv.setItem(11, button(Material.PINK_CONCRETE, "§c-1"));
        q.inv.setItem(13, show);
        q.inv.setItem(15, button(Material.LIME_CONCRETE, "§a+1"));
        q.inv.setItem(16, button(Material.GREEN_CONCRETE, "§a+10"));
        q.inv.setItem(18, button(Material.ARROW, "§f상점으로 돌아가기"));
        q.inv.setItem(22, button(Material.EMERALD_BLOCK, "§a§l구매하기", "개수 " + q.qty + (q.item.getAmount() > 1 ? "묶음 (" + q.item.getAmount() * q.qty + "개)" : "개"),
            "합계 " + q.price * q.qty + "원"));
        q.inv.setItem(26, button(Material.HOPPER, "§e최대로 (64)"));
    }
    void qtyClick(Player p, Shop q, int slot) {
        if (slot == 18) {
            q.from.inv.setItem(49, wallet(p));
            Bukkit.getScheduler().runTask(this, () -> p.openInventory(q.from.inv));
            return;
        }
        if (slot == 22) {
            if (p.getInventory().firstEmpty() < 0) { p.sendMessage("§c인벤토리가 가득 찼어요."); return; }
            if (!pay(p, q.price * q.qty)) return;
            for (int left = q.item.getAmount() * q.qty; left > 0; ) {
                ItemStack give = q.item.clone();
                give.setAmount(Math.min(left, give.getMaxStackSize()));
                left -= give.getAmount();
                giveItem(p, give);
            }
            p.sendMessage("§a구매 완료! (-" + q.price * q.qty + "원)");
            p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.2f);
            drawQty(p, q);
            return;
        }
        int add = slot == 10 ? -10 : slot == 11 ? -1 : slot == 15 ? 1 : slot == 16 ? 10 : slot == 26 ? 64 : 0;
        if (add == 0) return;
        q.qty = q.qty == 1 && add == 10 ? 10 : Math.max(1, Math.min(64, q.qty + add)); // 1에서 +10 하면 10
        drawQty(p, q);
    }
    @EventHandler public void shopDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Shop) e.setCancelled(true);
    }
}
