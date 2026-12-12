package acup.gunfeel.dev;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.hbm.handler.HbmKeybinds.EnumKeybind;
import com.hbm.items.ModItems;
import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.items.weapon.sedna.ItemGunBaseNT.GunState;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.factory.GunStateDecider;
import com.hbm.items.weapon.sedna.factory.Lego;
import com.hbm.items.weapon.sedna.mags.MagazineSingleTypeBase;
import com.mojang.authlib.GameProfile;

import acup.gunfeel.EntityBody;
import acup.gunfeel.Prone;
import acup.gunfeel.Stances;
import acup.gunfeel.ai.Stance;
import acup.gunfeel.host.Body;
import acup.gunfeel.tacz.LivingEntityCrawl;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayer;

/** Lying down (Stances, LivingEntityCrawl) and the shots held back while crawling and after a sprint, in a running server. */
public final class ProneCheck {
    private static final Logger LOG = LogManager.getLogger("ProneCheck");
    private static final int Y = 210;

    private final WorldServer level;
    private final int x, z;
    private final List<String> wrong = new ArrayList<>();

    private ProneCheck(WorldServer level) {
        this.level = level;
        x = level.getSpawnPoint().posX;
        z = level.getSpawnPoint().posZ;
    }

    public static void run(MinecraftServer server) {
        ProneCheck c = new ProneCheck(server.worldServerForDimension(0));
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) c.level.setBlock(c.x + dx, Y - 1, c.z + dz, Blocks.stone);
        try {
            c.lying();
            c.crawlingFire();
            c.sprintFire();
        } finally {
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) c.level.setBlockToAir(c.x + dx, Y - 1, c.z + dz);
        }
        if (!c.wrong.isEmpty()) throw new AssertionError(String.join("\n", c.wrong));
    }

    private void expect(String what, Object want, Object got) {
        boolean same = want instanceof Number a && got instanceof Number b ? Math.abs(a.doubleValue() - b.doubleValue()) < 1E-5 : want.equals(got);
        LOG.info("{}: {}", what, got);
        if (!same) wrong.add(what + ": " + got + ", not " + want);
    }

    private FakePlayer player(String name) {
        FakePlayer p = new FakePlayer(level, new GameProfile(UUID.nameUUIDFromBytes(name.getBytes()), name));
        p.setPosition(x + 0.5, Y, z + 0.5);
        p.onGround = true;
        return p;
    }

    // ---- the stance

    private void lying() {
        FakePlayer p = player("prone");
        LivingEntityCrawl c = new LivingEntityCrawl(p);
        p.onGround = false;
        c.crawl(true);
        expect("lies down in the air", false, c.isCrawling());
        p.onGround = true;
        c.crawl(true);
        expect("lies down", true, c.isCrawling() && Prone.lying(p));
        size("lying", p, 0.6, 0.4);
        p.setPosition(x + 0.5, Y, z + 0.5);
        size("lying, moved", p, 0.6, 0.4);

        level.setBlock(x, Y + 1, z, Blocks.stone);
        c.crawl(false);
        expect("crawls by the key under a ceiling", false, c.isCrawling());
        size("no room to stand", p, 0.6, 0.4);
        level.setBlockToAir(x, Y + 1, z);
        Stances.tick(p);
        size("room again", p, 1.8, 1.62);

        c.crawl(true);
        p.onGround = false;
        c.tickCrawling();
        size("off the ground", p, 1.8, 1.62);
    }

    private void size(String what, EntityPlayer p, double height, double eyes) {
        Body b = EntityBody.of(p);
        double[] box = new double[6], eye = new double[3];
        b.box(box);
        b.eye(eye);
        expect(what + ": the box", height, box[4] - box[1]);
        expect(what + ": the game's eyes", eyes, p.posY + p.getEyeHeight() - Y);
        expect(what + ": core's eyes", eyes, eye[1] - Y);
        expect(what + ": standing height", 1.8, b.height(Stance.STAND));
    }

    // ---- the shots

    private static ItemStack loaded() {
        ItemStack stack = new ItemStack(ModItems.gun_g3);
        MagazineSingleTypeBase mag = magazine(stack);
        mag.setType(stack, mag.acceptedBullets.get(0));
        mag.setAmount(stack, 20);
        ItemGunBaseNT.setState(stack, 0, GunState.IDLE);
        ItemGunBaseNT.setIsEquipped(stack, true);
        ItemGunBaseNT.setIsDrawn(stack, true);
        return stack;
    }

    private static Receiver receiver(ItemStack stack) {
        return ((ItemGunBaseNT) stack.getItem()).getConfig(stack, 0).getReceivers(stack)[0];
    }

    private static MagazineSingleTypeBase magazine(ItemStack stack) {
        return (MagazineSingleTypeBase) receiver(stack).getMagazine(stack);
    }

    private static int rounds(ItemStack stack) {
        return magazine(stack).getAmount(stack, null);
    }

    private static ItemGunBaseNT.LambdaContext context(ItemStack stack, EntityLivingBase e) {
        GunConfig config = ((ItemGunBaseNT) stack.getItem()).getConfig(stack, 0);
        return new ItemGunBaseNT.LambdaContext(config, e, e instanceof EntityPlayer p ? p.inventory : null, 0);
    }

    private void crawlingFire() {
        EntityZombie m = new EntityZombie(level);
        m.setLocationAndAngles(x + 0.5, Y, z + 0.5, 0F, 0F);
        m.prevPosX = m.posX;
        m.prevPosZ = m.posZ;
        expect("a click standing still", 19, click(m));
        m.prevPosX = m.posX - 0.065;
        expect("a click walking", 19, click(m));
        Stances.take(m, Stance.PRONE);
        expect("a click crawling", 20, click(m));
        burst("a burst crawling", m, 20, GunState.IDLE);
        m.prevPosX = m.posX;
        expect("a click lying still", 19, click(m));
        burst("a burst lying still", m, 19, GunState.COOLDOWN);
    }

    private int click(EntityLivingBase e) {
        ItemStack stack = loaded();
        Lego.clickReceiver(stack, context(stack, e), 0);
        return rounds(stack);
    }

    private void burst(String what, EntityLivingBase e, int left, GunState after) {
        ItemStack stack = loaded();
        expect(what + ": the gun fires on hold", true, receiver(stack).getRefireOnHold(stack));
        ItemGunBaseNT.setState(stack, 0, GunState.COOLDOWN);
        GunStateDecider.deciderAutoRefire(stack, context(stack, e), GunState.COOLDOWN, 0, 0, () -> true);
        expect(what, left, rounds(stack));
        expect(what + ": the gun's state", after, ItemGunBaseNT.getState(stack, 0));
    }

    private void sprintFire() {
        FakePlayer p = player("sprint");
        ItemStack stack = loaded();
        ItemGunBaseNT gun = (ItemGunBaseNT) stack.getItem();
        p.inventory.setInventorySlotContents(0, stack);
        p.inventory.currentItem = 0;
        p.setSprinting(true);
        for (int i = 0; i < 5; i++) tick(gun, stack, p);
        gun.handleKeybind(p, p.inventory, stack, EnumKeybind.GUN_PRIMARY, true);
        expect("a click in a sprint", 20, rounds(stack));
        p.setSprinting(false);
        int waited = 0;
        while (rounds(stack) == 20 && waited < 20) {
            tick(gun, stack, p);
            waited++;
        }
        expect("ticks from the sprint's end to the shot", 3, waited);
        expect("rounds after it", 19, rounds(stack));
    }

    private void tick(ItemGunBaseNT gun, ItemStack stack, FakePlayer p) {
        p.ticksExisted++;
        gun.onUpdate(stack, level, p, 0, true);
    }
}
