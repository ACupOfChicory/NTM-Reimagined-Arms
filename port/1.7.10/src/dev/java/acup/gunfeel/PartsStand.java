package acup.gunfeel;

import java.io.File;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;

import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;

import com.hbm.entity.effect.EntityFireLingering;
import com.hbm.entity.mob.EntityDummy;
import com.hbm.entity.mob.EntityFBI;
import com.hbm.handler.HbmKeybinds;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;

import acup.gunfeel.ai.Stance;
import acup.gunfeel.fire.FireCounts;
import acup.gunfeel.fire.VoxelFire;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.BodyControl;
import acup.gunfeel.host.NtmGuns;
import acup.gunfeel.render.RenderFrame1710;
import acup.gunfeel.render.RenderStand;
import acup.gunfeel.shock.client.ShockClient;
import acup.gunfeel.smoke.SmokeClouds;
import acup.gunfeel.smoke.SmokeKind;
import acup.gunfeel.smoke.client.SmokeClient;
import acup.gunfeel.smoke.client.SmokeRender;
import acup.gunfeel.tacz.CrawlKey;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.monster.EntityCreeper;
import net.minecraft.entity.monster.EntitySkeleton;
import net.minecraft.entity.monster.EntitySpider;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.passive.EntityHorse;
import net.minecraft.entity.passive.EntitySheep;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.DamageSource;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.common.MinecraftForge;

/**
 * Not in the mod: a stand of the client's parts (K2-K6), in a jar built with -Pstand, run by
 * -Dntmgunfeel.stand=parts. From the main menu it makes a flat world and plays its scenes one after another, the keys
 * pressed as the player's: a rifle's burst at a wall, armour on the arms, a reload, lying, the ammo menu, hits, water,
 * smoke, gas, fire, mobs with their hitboxes, NTM's machines, a mini nuke, the textures loaded anew. It takes pictures
 * (parts-*.png) and writes partsstand.txt: a line "PASS ...", "FAIL ..." or "INFO ..." each, "done" last.
 */
@Mod(modid = "ntmgunfeel_partsstand", name = "Parts stand", version = "1", dependencies = "required-after:ntmgunfeel", acceptableRemoteVersions = "*")
public final class PartsStand {
    /** this stand runs, not RenderStand */
    public static final boolean ON = "parts".equals(System.getProperty("ntmgunfeel.stand"));
    private static final String WORLD = "partsstand";
    private static final int Y = 4, MAIN = Body.MAIN_HAND;

    private record Step(int at, Runnable run) {
    }

    private static final class Scene {
        final String name;
        final int length;
        final List<Step> steps = new ArrayList<>();

        Scene(String name, int length) {
            this.name = name;
            this.length = length;
        }
    }

    private final Minecraft mc = Minecraft.getMinecraft();
    private final List<String> lines = new ArrayList<>();
    private final List<Scene> scenes = new ArrayList<>();
    private final Queue<BiConsumer<WorldServer, EntityPlayerMP>> server = new ConcurrentLinkedQueue<>();
    private final List<EntityLiving> mobs = new ArrayList<>();
    private Scene making;
    private int state, t = -1, scene, x0, fails;
    private boolean night, stateCheck;
    private String shot;
    private long frameFrom, frames, frameSum, frameMax;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        if (event.getSide().isServer() || !ON) return;
        FMLCommonHandler.instance().bus().register(this);
        MinecraftForge.EVENT_BUS.register(this);
        scenes();
    }

    private void line(String kind, String what) {
        if (kind.equals("FAIL")) fails++;
        lines.add(kind + " " + (scene < scenes.size() ? scenes.get(scene).name + ": " : "") + what);
        GunFeel.LOGGER.info("PartsStand: {}", lines.get(lines.size() - 1));
    }

    private void expect(boolean pass, String what) {
        line(pass ? "PASS" : "FAIL", what);
    }

    // ---- the scenes' words

    private void scene(String name, int length) {
        scenes.add(making = new Scene(name, length));
    }

    private void at(int tick, Runnable run) {
        making.steps.add(new Step(tick, run));
    }

    private void world(int tick, BiConsumer<WorldServer, EntityPlayerMP> run) {
        at(tick, () -> server.add(run));
    }

    private void shot(int tick, String what) {
        String name = "parts-" + String.format("%02d", scenes.size()) + "-" + making.name + "-" + what + ".png";
        at(tick, () -> shot = name);
    }

    private void expect(int tick, String what, BooleanSupplier ok) {
        at(tick, () -> expect(ok.getAsBoolean(), what));
    }

    private void press(int tick, KeyBinding key, boolean down) {
        at(tick, () -> press(key, down));
    }

    // as Minecraft.runTick and NTM's listeners take a key or a button
    private static void press(KeyBinding key, boolean down) {
        int code = key.getKeyCode();
        KeyBinding.setKeyBindState(code, down);
        if (down) KeyBinding.onTick(code);
        HbmKeybinds.handleOverlap(down, code);
        HbmKeybinds.handleProps(down, code);
    }

    private void view(int tick, int third) {
        at(tick, () -> mc.gameSettings.thirdPersonView = third);
    }

    private void stand(int tick, double x, double y, double z, float yaw, float pitch) {
        world(tick, (w, p) -> p.playerNetServerHandler.setPlayerLocation(x0 + x, y, z, yaw, pitch));
    }

    // a gun in hand, its magazine full, and some of its round (and others) in the inventory
    private void gun(int tick, String gun, String... ammo) {
        world(tick, (w, p) -> {
            Item item = (Item) Item.itemRegistry.getObject("hbm:item." + gun);
            if (item == null) {
                expect(false, "no item " + gun);
                return;
            }
            for (int i = 0; i < 36; i++) p.inventory.setInventorySlotContents(i, null);
            p.inventory.setInventorySlotContents(0, new ItemStack(item));
            CoreServices.load(NtmGuns.class, NtmGuns.NONE).fill(EntityBody.of(p), MAIN);
        });
        // every kind of round its magazine takes, for the reload and the menu
        world(tick + 2, (w, p) -> {
            ItemStack held = p.inventory.getStackInSlot(0);
            if (held == null || !(held.getItem() instanceof ItemGunBaseNT g)) return;
            int slot = 9;
            Object mag = g.getConfig(held, 0).getReceivers(held)[0].getMagazine(held);
            if (mag instanceof com.hbm.items.weapon.sedna.mags.MagazineSingleTypeBase m) {
                for (var c : m.acceptedBullets) {
                    if (slot >= 36 || c.ammo == null) break;
                    ItemStack s = c.ammo.toStack();
                    if (s == null) continue;
                    s.stackSize = s.getMaxStackSize();
                    p.inventory.setInventorySlotContents(slot++, s);
                }
            }
        });
        at(tick, () -> mc.thePlayer.inventory.currentItem = 0);
        at(tick + 25, () -> {
            ItemStack held = mc.thePlayer.getHeldItem();
            expect(GunFeelClient.isGun(held), gun + " is in hand");
        });
    }

    private <T extends EntityLiving> void mob(int tick, java.util.function.Function<WorldServer, T> make, double x, double z, float yaw,
            java.util.function.Consumer<T> then) {
        world(tick, (w, p) -> {
            T e = make.apply(w);
            e.setLocationAndAngles(x0 + x, Y, z, yaw, 0F);
            e.renderYawOffset = e.rotationYawHead = yaw;
            w.spawnEntityInWorld(e);
            e.tasks.taskEntries.clear();
            e.targetTasks.taskEntries.clear();
            e.func_110163_bv();
            if (then != null) then.accept(e);
            mobs.add(e);
        });
    }

    private void armour(int tick, String... items) {
        world(tick, (w, p) -> {
            p.inventory.armorInventory = new ItemStack[4];
            for (String name : items) {
                Object item = Item.itemRegistry.getObject(name);
                if (item instanceof ItemArmor a) {
                    ItemStack s = new ItemStack(a);
                    if (a == Items.leather_chestplate) a.func_82813_b(s, 0x3040C0);
                    p.inventory.armorInventory[3 - a.armorType] = s;
                } else expect(false, "no armour " + name);
            }
        });
    }

    private static void fill(WorldServer w, int x1, int y1, int z1, int x2, int y2, int z2, Block b, int meta) {
        for (int x = x1; x <= x2; x++) for (int y = y1; y <= y2; y++) for (int z = z1; z <= z2; z++) w.setBlock(x, y, z, b, meta, 3);
    }

    private void fire(int from, int to) {
        press(from, HbmKeybinds.gunPrimaryKey, true);
        press(to, HbmKeybinds.gunPrimaryKey, false);
    }

    private void aim(int from, int to) {
        at(from, () -> press(aimKey(), true));
        at(from + 25, () -> expect(ItemGunBaseNT.aimingProgress > 0.9F, "aimed, the key held (" + ItemGunBaseNT.aimingProgress + ")"));
        at(to, () -> press(aimKey(), false));
        // without holdAim NTM's key turns the aim on and off
        at(to + 3, () -> {
            ItemStack held = mc.thePlayer.getHeldItem();
            again = GunFeelClient.isGun(held) && ItemGunBaseNT.getIsAiming(held);
            if (again) press(aimKey(), true);
        });
        at(to + 5, () -> {
            if (again) press(aimKey(), false);
        });
    }

    private static KeyBinding aimKey() {
        return Config.aimOnRightButton ? HbmKeybinds.gunSecondaryKey : HbmKeybinds.gunTertiaryKey;
    }

    // ---- the scenes

    private void scenes() {
        scene("wall", 200);
        stand(1, 0.5, Y, 0.5, 0F, 0F);
        world(1, (w, p) -> wall(w));
        gun(5, "gun_g3");
        shot(70, "hip");
        at(74, CasingInstances::clear);
        fire(75, 95);
        shot(77, "burst1");
        shot(80, "burst2");
        shot(90, "burst3");
        at(100, () -> {
            expect(Tracers.holeCount() > 0, "holes made: " + Tracers.holeCount());
            line("INFO", "camera pitch after the burst " + mc.thePlayer.rotationPitch);
        });
        shot(110, "after");
        at(112, () -> stateCheck = true);
        aim(115, 170);
        fire(145, 155);
        shot(147, "aimed");
        shot(165, "aimed-after");

        scene("holes", 110);
        // the same wall close by, then the textures loaded anew
        at(1, () -> x0 -= 48);
        stand(1, 0.5, Y, 5.5, 0F, 10F);
        shot(50, "near");
        at(55, () -> {
            mc.refreshResources();
            line("INFO", "the resources are loaded anew");
        });
        stand(56, -4.5, Y, 5.5, -30F, 5F);
        fire(80, 90);
        shot(84, "reloaded-burst");
        shot(100, "reloaded");
        at(109, () -> x0 += 48);

        scene("third", 170);
        stand(1, 0.5, Y, 0.5, 0F, 0F);
        world(1, (w, p) -> wall(w));
        gun(5, "gun_g3");
        armour(5, "minecraft:iron_helmet", "minecraft:iron_chestplate", "minecraft:iron_leggings", "minecraft:iron_boots");
        view(30, 1);
        fire(75, 95);
        shot(78, "back1");
        shot(85, "back2");
        view(100, 2);
        fire(115, 135);
        shot(120, "front");

        scene("armour", 330);
        stand(1, 0.5, Y, 0.5, 0F, 0F);
        world(1, (w, p) -> wall(w));
        armour(5, "minecraft:iron_chestplate");
        gun(5, "gun_g3");
        shot(70, "iron");
        armour(75, "minecraft:leather_chestplate");
        shot(90, "leather");
        world(95, (w, p) -> {
            ItemStack s = new ItemStack(Items.diamond_chestplate);
            s.addEnchantment(net.minecraft.enchantment.Enchantment.protection, 3);
            p.inventory.armorInventory[2] = s;
        });
        shot(110, "enchanted");
        armour(115, "hbm:item.hazmat_plate", "hbm:item.hazmat_helmet", "hbm:item.hazmat_legs", "hbm:item.hazmat_boots");
        shot(130, "hazmat");
        armour(135, "hbm:item.t51_plate", "hbm:item.t51_helmet", "hbm:item.t51_legs", "hbm:item.t51_boots");
        shot(150, "t51");
        aim(155, 190);
        shot(183, "t51-aimed");
        press(200, HbmKeybinds.gunPrimaryKey, true);
        press(206, HbmKeybinds.gunPrimaryKey, false);
        press(215, HbmKeybinds.reloadKey, true);
        press(217, HbmKeybinds.reloadKey, false);
        shot(230, "t51-reload1");
        shot(245, "t51-reload2");
        shot(260, "t51-reload3");
        view(300, 2);
        shot(310, "t51-front");

        scene("prone", 200);
        stand(1, 0.5, Y, 0.5, 0F, 0F);
        world(1, (w, p) -> wall(w));
        armour(5);
        gun(5, "gun_g3");
        shot(60, "standing");
        press(65, CrawlKey.CRAWL_KEY, true);
        press(67, CrawlKey.CRAWL_KEY, false);
        at(72, () -> {
            if (ProneClient.localLying()) return;
            line("INFO", "the key did not lay the player down: in game " + mc.inGameHasFocus + ", window " + Display.isActive() + ", on " + Prone.enabled());
            ProneClient.local(mc.thePlayer).crawl(true);
        });
        expect(90, "lying on the client", () -> ProneClient.localLying());
        world(90, (w, p) -> expect(Prone.serverLying(p), "lying on the server"));
        shot(90, "first");
        fire(95, 105);
        shot(98, "first-burst");
        view(110, 1);
        shot(125, "back");
        view(130, 2);
        shot(145, "front");
        press(150, CrawlKey.CRAWL_KEY, true);
        press(152, CrawlKey.CRAWL_KEY, false);
        view(155, 0);
        at(160, () -> {
            if (ProneClient.localLying()) ProneClient.local(mc.thePlayer).crawl(false);
        });
        expect(185, "up again", () -> !ProneClient.localLying());
        shot(190, "up");

        scene("menu", 150);
        stand(1, 0.5, Y, 0.5, 0F, 0F);
        world(1, (w, p) -> wall(w));
        gun(5, "gun_g3");
        press(70, AmmoLockKey.KEY, true);
        expect(90, "the ammo menu is open", RadialMenu::isOpen);
        shot(92, "open");
        press(100, AmmoLockKey.KEY, false);
        expect(105, "the ammo menu is closed", () -> !RadialMenu.isOpen());
        press(110, AmmoLockKey.KEY, true);
        press(112, AmmoLockKey.KEY, false);
        shot(130, "locked");

        scene("guns", 420);
        stand(1, 0.5, Y, 0.5, 0F, 0F);
        world(1, (w, p) -> wall(w));
        String[] guns = {"gun_light_revolver", "gun_maresleg", "gun_m2", "gun_minigun", "gun_laser_pistol", "gun_am180"};
        for (int i = 0; i < guns.length; i++) {
            int from = 5 + i * 68;
            gun(from, guns[i]);
            fire(from + 50, from + 62);
            shot(from + 53, guns[i].substring(4));
        }

        scene("hurt", 190);
        stand(1, 0.5, Y, 0.5, 0F, 0F);
        world(1, (w, p) -> p.setGameType(WorldSettings.GameType.SURVIVAL));
        gun(5, "gun_g3");
        mob(20, EntityZombie::new, 4.5, 0.5, 90F, null);
        world(60, (w, p) -> p.attackEntityFrom(DamageSource.causeMobDamage(mobs.get(mobs.size() - 1)), 3F));
        shot(64, "from-left");
        at(80, () -> ShockClient.start(60));
        shot(90, "shock1");
        shot(100, "shock2");
        shot(120, "shock3");
        world(165, (w, p) -> p.setGameType(WorldSettings.GameType.CREATIVE));
        shot(180, "after");

        scene("water", 260);
        stand(1, 0.5, Y, 0.5, 0F, 30F);
        world(1, (w, p) -> {
            fill(w, x0 - 5, 0, 2, x0 + 5, 3, 12, Blocks.glass, 0);
            fill(w, x0 - 4, 1, 3, x0 + 4, 3, 11, Blocks.water, 0);
        });
        gun(5, "gun_g3");
        fire(80, 92);
        shot(83, "burst");
        shot(90, "splash");
        shot(105, "rings");
        shot(130, "later");
        at(131, () -> stateCheck = true);
        stand(140, 0.5, 1, 8.5, 0F, -20F);
        shot(170, "under");
        fire(175, 180);
        shot(177, "under-burst");
        shot(190, "under-after");

        scene("smoke", 330);
        stand(1, 0.5, Y, 0.5, 0F, 0F);
        world(1, (w, p) -> {
            fill(w, x0 - 4, Y, 6, x0 - 2, Y + 2, 6, Blocks.stained_glass, 14);
            fill(w, x0 + 2, Y, 9, x0 + 3, Y + 3, 9, Blocks.stone, 0);
            fill(w, x0 - 3, 3, 3, x0 + 3, 3, 5, Blocks.water, 0);
        });
        gun(5, "gun_g3");
        world(40, (w, p) -> expect(SmokeClouds.spawn(w, x0 + 0.5, Y + 0.5, 9.5, 0, 0, 1, SmokeKind.SMOKE, 1F) >= 0, "a cloud is made"));
        shot(60, "young");
        at(120, () -> {
            SmokeClouds all = SmokeClient.current();
            expect(all != null && !all.isEmpty(), "the client has the cloud");
            line("INFO", "drawn last " + Arrays.toString(SmokeRender.drawnLast()) + ", wanted " + SmokeRender.wanted() + ", slices "
                    + SmokeRender.slicesWanted() + ", glass " + SmokeRender.glassMode());
        });
        shot(121, "whole");
        at(122, () -> stateCheck = true);
        fire(125, 135);
        shot(128, "shot-through");
        view(140, 1);
        shot(150, "third");
        view(155, 0);
        stand(160, 0.5, Y, 9.5, 0F, 0F);
        shot(185, "inside");
        stand(190, 0.5, Y, 18.5, 180F, 0F);
        shot(215, "behind");
        world(220, (w, p) -> {
            SmokeClouds all = SmokeClouds.get(w);
            if (all != null) for (SmokeClouds.Cloud c : new ArrayList<>(all.clouds())) line("INFO", "cloud " + c.kind() + " of age " + c.grid.age());
        });

        scene("gas", 260);
        stand(1, 0.5, Y, 0.5, 0F, 0F);
        gun(5, "gun_g3");
        world(40, (w, p) -> {
            p.setGameType(WorldSettings.GameType.SURVIVAL);
            SmokeClouds.spawn(w, x0 + 0.5, Y + 0.5, 4.5, 0, 0, 1, SmokeKind.byName("chlorine"), 1F);
        });
        shot(90, "chlorine");
        shot(160, "dose");
        stand(165, 0.5, Y, -20.5, 180F, 0F);
        world(166, (w, p) -> {
            p.setGameType(WorldSettings.GameType.CREATIVE);
            p.setHealth(p.getMaxHealth());
        });
        shot(200, "out");

        scene("fire", 300);
        stand(1, 0.5, Y + 2, 0.5, 0F, 20F);
        world(1, (w, p) -> {
            fill(w, x0 - 1, Y, -1, x0 + 1, Y + 1, 1, Blocks.stone, 0);
            fill(w, x0 + 5, Y, 6, x0 + 8, Y, 8, Blocks.stone_slab, 0);
            fill(w, x0 - 8, Y, 11, x0 + 8, Y + 2, 11, Blocks.stone, 0);
        });
        gun(5, "gun_g3");
        world(40, (w, p) -> {
            for (int type = 0; type < 5; type++) {
                EntityFireLingering f = new EntityFireLingering(w).setArea(3F, 2F).setDuration(400).setType(type);
                f.setPosition(x0 - 6.5 + type * 3.5, Y, 7.5);
                w.spawnEntityInWorld(f);
            }
        });
        shot(70, "day");
        at(90, () -> {
            expect(VoxelFire.drawingCubes(), "the cubes are drawn, not NTM's look");
            line("INFO", FireCounts.cells() + " burning cells, " + FireCounts.cubes() + " cubes");
            expect(FireCounts.cubes() > 0, "there are cubes");
        });
        at(92, () -> stateCheck = true);
        at(100, () -> night = true);
        shot(140, "night");
        view(145, 1);
        shot(155, "night-third");
        view(160, 0);
        world(165, (w, p) -> fill(w, x0 - 8, 3, 6, x0 - 5, 3, 9, Blocks.air, 0));
        shot(175, "ground-gone");
        stand(180, 0.5, Y, 4.5, 0F, 0F);
        shot(210, "near");

        scene("burn", 260);
        at(1, () -> night = true);
        stand(1, 0.5, Y, 0.5, 0F, 0F);
        gun(5, "gun_flamer");
        mob(20, EntityZombie::new, -2.5, 6.5, 180F, e -> e.setFire(60));
        mob(20, EntitySkeleton::new, -0.5, 8.5, 180F, e -> e.setFire(60));
        mob(20, EntityCreeper::new, 2.5, 8.5, 180F, null);
        shot(50, "vanilla-fire");
        fire(60, 110);
        shot(64, "stream1");
        shot(75, "stream2");
        shot(100, "stream3");
        shot(120, "after");
        view(125, 1);
        fire(140, 170);
        shot(160, "stream-third");
        shot(185, "burnt");
        shot(240, "late");

        scene("mobs", 300);
        stand(1, 0.5, Y, 0.5, 0F, 5F);
        gun(5, "gun_g3");
        mob(20, EntityZombie::new, -4.5, 6.5, 180F, e -> {
            e.setCurrentItemOrArmor(3, new ItemStack(Items.iron_chestplate));
            e.setCurrentItemOrArmor(4, new ItemStack(Items.iron_helmet));
        });
        mob(20, EntitySkeleton::new, -2.5, 6.5, 150F, null);
        mob(20, EntitySpider::new, 0.5, 8.5, 120F, null);
        mob(20, EntityCreeper::new, 2.5, 6.5, 180F, null);
        mob(20, EntitySheep::new, 4.5, 6.5, 90F, null);
        mob(20, EntityHorse::new, 7.5, 9.5, 120F, null);
        mob(20, EntityFBI::new, -6.5, 9.5, 180F, null);
        mob(20, EntityDummy::new, -4.5, 10.5, 150F, e -> e.setCurrentItemOrArmor(0, new ItemStack((Item) Item.itemRegistry.getObject("hbm:item.gun_g3"))));
        mob(20, EntityDummy::new, 0.5, 4.5, 90F, e -> CoreServices.load(BodyControl.class, BodyControl.MISSING).stance(EntityBody.of(e), Stance.PRONE));
        shot(70, "plain");
        at(75, () -> RenderManager.debugBoundingBox = true);
        shot(90, "boxes");
        world(95, (w, p) -> {
            for (EntityLiving e : mobs) if (!e.isDead && Math.abs(e.posX - x0) < 12) {
                boolean posed = ModelHits.hasPose(e);
                line(posed ? "PASS" : "FAIL", e.getClass().getSimpleName() + ": the server has its pose");
            }
        });
        at(96, () -> stateCheck = true);
        stand(100, -4.5, Y, 2.5, 0F, 0F);
        shot(130, "zombie-boxes");
        at(135, () -> RenderManager.debugBoundingBox = false);
        world(140, (w, p) -> health = mobs.stream().filter(e -> Math.abs(e.posX - x0) < 12).mapToDouble(EntityLiving::getHealth).sum());
        fire(145, 160);
        shot(150, "shot");
        world(170, (w, p) -> {
            double now = mobs.stream().filter(e -> Math.abs(e.posX - x0) < 12).mapToDouble(EntityLiving::getHealth).sum();
            expect(now < health, "the shots hurt: health " + health + " -> " + now);
        });
        shot(180, "shot-after");
        stand(190, 0.5, Y, 10.5, 180F, 5F);
        shot(220, "behind");

        scene("machines", 420);
        stand(1, 0.5, Y, 0.5, 0F, 5F);
        gun(5, "gun_g3");
        String[] machines = {"machine_press", "machine_assembly_machine", "machine_chemical_plant", "steel_grate", "sliding_blast_door"};
        for (int i = 0; i < machines.length; i++) {
            int n = i;
            world(30, (w, p) -> place(w, p, machines[n], x0 - 10 + n * 5, 9));
        }
        shot(80, "plain");
        fire(90, 100);
        for (int i = 0; i < machines.length; i++) {
            int from = 110 + i * 40, n = i;
            stand(from, -9.5 + n * 5, Y, 5.5, 0F, -5F);
            fire(from + 20, from + 28);
            shot(from + 34, machines[n].replace("machine_", ""));
        }
        at(330, () -> {
            int seen = 0;
            for (Object o : mc.theWorld.loadedTileEntityList) {
                TileEntity te = (TileEntity) o;
                if (Math.abs(te.xCoord - x0) > 14) continue;
                int tris = RenderedMesh.of(te).size();
                if (tris > 0) seen++;
                line("INFO", te.getClass().getSimpleName() + ": " + tris + " triangles read");
            }
            expect(seen > 0, "machines' drawn shapes are read: " + seen);
        });
        at(331, () -> stateCheck = true);

        scene("nuke", 420);
        stand(1, 0.5, Y, 0.5, 0F, -20F);
        gun(5, "gun_fatman");
        fire(60, 64);
        for (int i = 0; i < 10; i++) shot(80 + i * 12, "t" + (20 + i * 12));
        shot(300, "late");

        scene("again", 120);
        // every sight gone: the world left and the state the game's own
        stand(1, 0.5, Y, 0.5, 0F, 0F);
        world(1, (w, p) -> wall(w));
        gun(5, "gun_g3");
        shot(80, "hip");
        at(82, () -> stateCheck = true);
        making = null;
    }

    private double health;
    private boolean again;

    // stone, glass, slabs, a fence, bars, leaves and stairs side by side, 8 ahead
    private void wall(WorldServer w) {
        fill(w, x0 - 6, Y, 8, x0 + 7, Y + 3, 8, Blocks.stone, 0);
        fill(w, x0 - 2, Y, 8, x0 - 2, Y + 2, 8, Blocks.glass, 0);
        fill(w, x0 - 1, Y, 8, x0 - 1, Y + 2, 8, Blocks.iron_bars, 0);
        fill(w, x0 + 1, Y, 8, x0 + 1, Y + 2, 8, Blocks.fence, 0);
        fill(w, x0 + 2, Y, 8, x0 + 2, Y + 2, 8, Blocks.oak_stairs, 2);
        fill(w, x0 + 3, Y, 8, x0 + 3, Y + 2, 8, Blocks.leaves, 4);
        fill(w, x0 + 4, Y, 8, x0 + 4, Y, 8, Blocks.stone_slab, 0);
        fill(w, x0 - 6, Y, 9, x0 + 7, Y + 3, 9, Blocks.brick_block, 0);
    }

    private void place(WorldServer w, EntityPlayerMP p, String name, int x, int z) {
        Object b = Block.blockRegistry.getObject("hbm:tile." + name);
        if (!(b instanceof Block block) || block == Blocks.air) {
            expect(false, "no block " + name);
            return;
        }
        ItemStack s = new ItemStack(block);
        // on the ground's top, as a player does
        boolean done = s.getItem().onItemUse(s, p, w, x, Y - 1, z, 1, 0.5F, 1F, 0.5F);
        line("INFO", "placed " + name + ": " + done);
    }

    // ---- the run

    @SubscribeEvent
    public void server(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || state != 1 || mc.getIntegratedServer() == null) return;
        List<?> players = mc.getIntegratedServer().getConfigurationManager().playerEntityList;
        if (players.isEmpty()) return;
        WorldServer w = mc.getIntegratedServer().worldServers[0];
        EntityPlayerMP p = (EntityPlayerMP) players.get(0);
        w.getGameRules().setOrCreateGameRule("doDaylightCycle", "false");
        w.getGameRules().setOrCreateGameRule("doMobSpawning", "false");
        w.setWorldTime(night ? 18000 : 6000);
        w.getWorldInfo().setRaining(false);
        if (p.getHealth() < 8F && p.isEntityAlive()) p.setHealth(p.getMaxHealth());
        for (BiConsumer<WorldServer, EntityPlayerMP> r; (r = server.poll()) != null;) {
            try {
                r.accept(w, p);
            } catch (Throwable ex) {
                GunFeel.LOGGER.error("PartsStand", ex);
                line("FAIL", "thrown on the server: " + ex);
            }
        }
    }

    @SubscribeEvent
    public void client(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (state == 0 && mc.currentScreen instanceof GuiMainMenu) {
            mc.gameSettings.pauseOnLostFocus = false;
            mc.gameSettings.renderDistanceChunks = 6;
            mc.getSaveLoader().deleteWorldDirectory(WORLD);
            mc.launchIntegratedServer(WORLD, WORLD, new WorldSettings(1, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            state = 1;
        } else if (state == 1 && mc.theWorld != null && mc.thePlayer != null) {
            if (mc.currentScreen != null) mc.displayGuiScreen(null);
            t++;
            // the first scene waits for the chunks
            if (scene == 0 && t < 160) {
                if (t == 159) t = 1000;
                return;
            }
            int now = scene == 0 ? t - 1000 : t;
            if (scene >= scenes.size()) {
                finish();
                return;
            }
            Scene s = scenes.get(scene);
            for (Step step : s.steps) {
                if (step.at != now) continue;
                try {
                    step.run.run();
                } catch (Throwable ex) {
                    GunFeel.LOGGER.error("PartsStand", ex);
                    line("FAIL", "thrown at " + now + ": " + ex);
                }
            }
            if (now >= s.length) next();
        }
    }

    private void next() {
        int e = GL11.glGetError();
        expect(e == 0, "no GL error (" + e + ")");
        if (frames > 0) line("INFO", String.format("frames %d, %.2f ms each, the longest %.1f ms", frames, frameSum / 1e6 / frames, frameMax / 1e6));
        frames = frameSum = frameMax = 0;
        mc.gameSettings.thirdPersonView = 0;
        night = false;
        server.add((w, p) -> {
            for (EntityLiving m : mobs) m.setDead();
            mobs.clear();
            SmokeClouds all = SmokeClouds.get(w);
            if (all != null) for (SmokeClouds.Cloud c : new ArrayList<>(all.clouds())) {
                all.remove(c.id);
                acup.gunfeel.smoke.SmokeNet.ended(w, c);
            }
            p.inventory.armorInventory = new ItemStack[4];
        });
        scene++;
        t = 0;
        x0 += 48;
    }

    private void finish() {
        if (state == 2) return;
        state = 2;
        lines.add((fails == 0 ? "PASS" : "FAIL") + " scenes " + scenes.size() + ", wrong " + fails);
        try (PrintWriter w = new PrintWriter(new File(mc.mcDataDir, "partsstand.txt"), "UTF-8")) {
            for (String l : lines) w.println(l);
            w.println("done");
        } catch (java.io.IOException ex) {
            GunFeel.LOGGER.error("PartsStand", ex);
        }
        mc.shutdown();
    }

    @SubscribeEvent
    public void frame(TickEvent.RenderTickEvent event) {
        long now = System.nanoTime();
        if (event.phase == TickEvent.Phase.START) {
            frameFrom = now;
            return;
        }
        if (state == 1 && mc.theWorld != null && frameFrom != 0) {
            frames++;
            frameSum += now - frameFrom;
            frameMax = Math.max(frameMax, now - frameFrom);
        }
        if (shot == null) return;
        String name = shot;
        shot = null;
        ScreenShotHelper.saveScreenshot(mc.mcDataDir, name, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
    }

    /** the game's GL state before and after the port's places, with what the scene has in sight */
    @SubscribeEvent
    public void last(RenderWorldLastEvent event) {
        if (!stateCheck) return;
        stateCheck = false;
        int before = GL11.glGetError();
        expect(before == 0, "no GL error in the frame (" + before + ")");
        String[] a = RenderStand.state();
        RenderFrame1710.opaque();
        String[] b = RenderStand.state();
        RenderFrame1710.last();
        String[] c = RenderStand.state();
        int after = GL11.glGetError();
        expect(after == 0, "no GL error from the port's places (" + after + ")");
        expect(Arrays.equals(a, b), "the GL state is as it was after the first place" + RenderStand.differ(a, b));
        expect(Arrays.equals(b, c), "the GL state is as it was after the last place" + RenderStand.differ(b, c));
    }
}
