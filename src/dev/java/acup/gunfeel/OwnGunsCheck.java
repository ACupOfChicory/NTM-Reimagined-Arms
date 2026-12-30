package acup.gunfeel;

import acup.gunfeel.moreguns.GunMoves;
import acup.gunfeel.moreguns.OwnGuns;
import acup.gunfeel.shock.ShockServer;
import com.hbm.handler.KeybindType;
import com.hbm.items.ModItems;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.GunBaseNTItem.GunState;
import com.hbm.items.weapon.sedna.GunBaseNTItem.LambdaContext;
import com.hbm.items.weapon.sedna.mods.XWeaponModManager;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

// A part of runCheckHurts: what the mod's own three guns do that NTM's do not (their shots are NameCheck's): the blows,
// what is put on them, the wear, the lumps loaded and burst, and the recipes.
final class OwnGunsCheck {
    private static final List<String> OUT = new ArrayList<>(), HURT = new ArrayList<>();
    //? if >=26 {
    private static final net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> SICK = MobEffects.NAUSEA;
    //?} else {
    /*private static final net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> SICK = MobEffects.CONFUSION;
    *///?}
    private static boolean listening;
    private static int fails;

    private OwnGunsCheck() {
    }

    static int write(String table) throws IOException {
        Files.write(Path.of(table).resolveSibling("own-guns.tsv"), OUT);
        OUT.stream().filter(s -> s.startsWith("FAIL")).forEach(System.out::println);
        return fails;
    }

    private static void check(String what, boolean ok, String got) {
        if (!ok) fails++;
        OUT.add((ok ? "PASS\t" : "FAIL\t") + what + "\t" + got);
    }

    static void plan(List<Runnable> steps) {
        steps.add(() -> {
            HurtTableCheck.keys(java.util.Map.of("balance", "arms", "balance.door", "true"));
            HurtDoorBase.onLoss(loss -> {
                if (listening && loss.target() == EntityBody.of(HurtTableCheck.target)) HURT.add(loss.what() == null ? "no mark" : loss.what().of() + ":" + loss.what().name());
            });
            recipes(false);
        });
        steps.add(() -> {
            HurtTableCheck.keys(java.util.Map.of("balance", "arms", "balance.door", "true", "moreGuns", "true"));
            var server = HurtTableCheck.level.getServer();
            var loaded = server.reloadResources(List.copyOf(server.getPackRepository().getSelectedIds()));
            server.managedBlock(loaded::isDone);
            recipes(true);
            HurtTableCheck.keys(java.util.Map.of("balance", "arms", "balance.door", "true"));
        });
        steps.add(() -> blow(GunMoves.MANDRAKE, null, "BLADE:mandrake_butt", GunMoves.BUTT, false));
        steps.add(() -> blow(GunMoves.MANDRAKE, "mandrake_shocker", "BLADE:mandrake_butt", GunMoves.BUTT, true));
        steps.add(() -> blow(GunMoves.SELF_CHARGER, null, "BLADE:plasma_bayonet", GunMoves.STAB, false));
        steps.add(OwnGunsCheck::wear);
        steps.add(OwnGunsCheck::spread);
        float[] plain = {0}, pressed = {0};
        shot(steps, null, plain);
        shot(steps, "selfcharger_compressor", pressed);
        steps.add(() -> check("the compressor's shot is a quarter stronger", plain[0] > 0 && Math.abs(pressed[0] / plain[0] - 1.25F) < 0.02F, plain[0] + " and " + pressed[0] + " HP"));
        steps.add(OwnGunsCheck::load);
        lump(steps);
        acid(steps, "t51", 0.4F, 0.4);
        acid(steps, "dns", 0.4F, 0.1);
        washed(steps);
        stream(steps);
        behindWall(steps);
        mends(steps);
    }

    private static ItemStack gun(String name, String part) {
        ItemStack stack = new ItemStack(OwnGuns.GUNS.get(name).get());
        if (part != null) XWeaponModManager.install(HurtTableCheck.level, stack, 0, new ItemStack(OwnGuns.PARTS.get(part).get()));
        GunBaseNTItem.setIsDrawn(stack, true);
        GunBaseNTItem.setIsEquipped(stack, true);
        GunBaseNTItem.setState(stack, 0, GunState.IDLE);
        GunBaseNTItem.setTimer(stack, 0, 0);
        HurtTableCheck.gunner.setItemSlot(EquipmentSlot.MAINHAND, stack);
        return stack;
    }

    private static void tick(ItemStack stack, int ticks) {
        for (int i = 0; i < ticks; i++) ((GunBaseNTItem) stack.getItem()).inventoryTick(stack, HurtTableCheck.level, HurtTableCheck.gunner, EquipmentSlot.MAINHAND);
    }

    // the one who strikes stands before the target
    private static void ready(double apart) {
        SuitCheck.fresh(HurtTableCheck.kit("bare"));
        Vec3 at = HurtTableCheck.target.position();
        HurtStandGame.move(HurtTableCheck.gunner, at.x, at.y, at.z - apart, 0F, 0F);
        HURT.clear();
        listening = true;
    }

    private static void blow(String name, String part, String as, int lasts, boolean shocks) {
        ready(2);
        ItemStack stack = gun(name, part);
        String who = name + (part == null ? "" : " with " + part) + ": the blow";
        // the aim's key is held all along
        GunBaseNTItem.setTertiary(stack, 0, true);
        GunBaseNTItem.setIsAiming(stack, true);
        var item = (GunBaseNTItem) stack.getItem();
        StandNtm.key(HurtTableCheck.gunner, stack, KeybindType.GUN_SECONDARY, true);
        StandNtm.key(HurtTableCheck.gunner, stack, KeybindType.GUN_SECONDARY, false);
        check(who + " lowers the aim", !GunBaseNTItem.getIsAiming(stack), "aims " + GunBaseNTItem.getIsAiming(stack));
        tick(stack, 3);
        // pressed again in the middle of it
        StandNtm.key(HurtTableCheck.gunner, stack, KeybindType.GUN_SECONDARY, true);
        StandNtm.key(HurtTableCheck.gunner, stack, KeybindType.GUN_SECONDARY, false);
        tick(stack, lasts + 1);
        float lost = HurtTableCheck.target.getMaxHealth() - HurtTableCheck.target.getHealth();
        check(who + " lands once, by its own line", HURT.equals(List.of(as)), HURT + ", " + lost + " HP");
        check(who + " is over and the held aim is back", GunBaseNTItem.getState(stack, 0) == GunState.IDLE && GunBaseNTItem.getIsAiming(stack),
                GunBaseNTItem.getState(stack, 0) + ", aims " + GunBaseNTItem.getIsAiming(stack));
        check(who + (shocks ? " shocks" : " does not shock"), ShockServer.shocked(HurtTableCheck.target) == shocks, "shocked " + ShockServer.shocked(HurtTableCheck.target));
        listening = false;
    }

    private static float worn(String part) {
        ItemStack stack = gun(GunMoves.SELF_CHARGER, part);
        var item = (GunBaseNTItem) stack.getItem();
        var config = item.getConfig(stack, 0);
        for (int i = 0; i < 10; i++) NtmApi.receivers(config, stack)[0].getOnFire(stack).accept(stack, new LambdaContext(config, HurtTableCheck.gunner, HurtTableCheck.gunner.getInventory(), 0));
        return GunBaseNTItem.getWear(stack, 0) / config.getDurability(stack);
    }

    private static void wear() {
        ready(4);
        listening = false;
        float plain = worn(null), pressed = worn("selfcharger_compressor");
        check("the Self-Charger shoots with nothing in the pockets and wears", plain > 0, "10 shots: " + plain + " of its life");
        check("the compressor wears it twice as fast", Math.abs(pressed - 2 * plain) < 1e-4, pressed + " of its life");
    }

    private static void spread() {
        ItemStack plain = gun(GunMoves.MANDRAKE, null), laser = gun(GunMoves.MANDRAKE, "mandrake_laser");
        var gun = (GunBaseNTItem) plain.getItem();
        float was = NtmApi.receivers(gun.getConfig(plain, 0), plain)[0].getInnateSpread(plain), now = NtmApi.receivers(gun.getConfig(laser, 0), laser)[0].getInnateSpread(laser);
        check("the laser leaves 64% of the spread", was > 0 && Math.abs(now / was - 0.64F) < 1e-3, was + " and " + now);
    }

    // one shot of the Self-Charger at the target's body, aimed
    private static void shot(List<Runnable> steps, String part, float[] lost) {
        steps.add(() -> {
            ready(3);
            ItemStack stack = gun(GunMoves.SELF_CHARGER, part);
            GunBaseNTItem.setIsAiming(stack, true);
            HurtTableCheck.gunner.setXRot(12F);
            var config = ((GunBaseNTItem) stack.getItem()).getConfig(stack, 0);
            NtmApi.receivers(config, stack)[0].getOnFire(stack).accept(stack, new LambdaContext(config, HurtTableCheck.gunner, HurtTableCheck.gunner.getInventory(), 0));
        });
        for (int i = 0; i < 6; i++) steps.add(() -> { });
        steps.add(() -> {
            lost[0] = HurtTableCheck.target.getMaxHealth() - HurtTableCheck.target.getHealth();
            listening = false;
        });
    }

    private static void load() {
        ItemStack stack = gun(GunMoves.NAUSEATOR, null);
        var pockets = HurtTableCheck.gunner.getInventory();
        pockets.setItem(20, new ItemStack(ModItems.BIOMASS_COMPRESSED.get(), 3));
        var item = (GunBaseNTItem) stack.getItem();
        var mag = NtmApi.receivers(item.getConfig(stack, 0), stack)[0].getMagazine(stack);
        mag.setAmount(stack, 0);
        StandNtm.key(HurtTableCheck.gunner, stack, KeybindType.RELOAD, true);
        StandNtm.key(HurtTableCheck.gunner, stack, KeybindType.RELOAD, false);
        tick(stack, GunMoves.NAUSEATOR_RELOAD + 2);
        check("the Nauseator takes two lumps for a full tank", mag.getAmount(stack, pockets) == 16 && pockets.getItem(20).getCount() == 1,
                mag.getAmount(stack, pockets) + " in it, " + pockets.getItem(20).getCount() + " of 3 lumps left");
        pockets.setItem(20, ItemStack.EMPTY);
    }

    private static void lump(List<Runnable> steps) {
        BlockPos[] glass = {null};
        steps.add(() -> {
            ready(4);
            HurtTableCheck.target.removeAllEffects();
            glass[0] = HurtTableCheck.target.blockPosition().east();
            HurtTableCheck.level.setBlockAndUpdate(glass[0], Blocks.GLASS.defaultBlockState());
            throwLump();
        });
        for (int i = 0; i < 20; i++) steps.add(() -> { });
        steps.add(() -> {
            float lost = HurtTableCheck.target.getMaxHealth() - HurtTableCheck.target.getHealth();
            check("the lump hurts by its line", HURT.size() == 1 && HURT.getFirst().endsWith(":nauseator"), HURT + ", " + lost + " HP");
            check("the lump makes sick", HurtTableCheck.target.hasEffect(SICK), String.valueOf(HurtTableCheck.target.getActiveEffects()));
            check("the lump breaks no block", HurtTableCheck.level.getBlockState(glass[0]).is(Blocks.GLASS), "glass beside the target: " + HurtTableCheck.level.getBlockState(glass[0]));
            HurtTableCheck.level.setBlockAndUpdate(glass[0], Blocks.AIR.defaultBlockState());
            HurtTableCheck.target.removeAllEffects();
            listening = false;
        });
    }

    private static void throwLump() {
        ItemStack stack = gun(GunMoves.NAUSEATOR, null);
        var config = ((GunBaseNTItem) stack.getItem()).getConfig(stack, 0);
        var receiver = NtmApi.receivers(config, stack)[0];
        receiver.getMagazine(stack).setAmount(stack, 1);
        GunBaseNTItem.setIsAiming(stack, true);
        receiver.getOnFire(stack).accept(stack, new LambdaContext(config, HurtTableCheck.gunner, HurtTableCheck.gunner.getInventory(), 0));
    }

    private static float corrosion() {
        return acup.gunfeel.gas.GasServer.corrosion(HurtTableCheck.target);
    }

    private static void wear(String kit) {
        HurtTableCheck.Kit worn = HurtTableCheck.kit(kit);
        SuitCheck.fresh(worn);
        for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack stack = worn.of(slot);
            HurtTableCheck.full(stack);
            HurtTableCheck.target.setItemSlot(slot, stack);
        }
    }

    private static void clean() {
        HurtTableCheck.target.removeAllEffects();
        HurtTableCheck.target.setHealth(HurtTableCheck.target.getMaxHealth());
    }

    // lumps one after another at one in a whole set: the corrosion grows to its top, and each lump hurts the more by what the set has lost
    private static void acid(List<Runnable> steps, String kit, float top, double most) {
        float[] lost = new float[10], k = new float[10];
        steps.add(() -> {
            ready(4);
            wear(kit);
            HurtTableCheck.target.removeData(acup.gunfeel.gas.GasAttach.STATE.get());
        });
        for (int n = 0; n < 10; n++) {
            int i = n;
            for (int t = 0; t < 25; t++) steps.add(() -> { });
            steps.add(() -> {
                clean();
                throwLump();
            });
            for (int t = 0; t < 20; t++) steps.add(() -> { });
            steps.add(() -> {
                lost[i] = HurtTableCheck.target.getMaxHealth() - HurtTableCheck.target.getHealth();
                k[i] = corrosion();
            });
        }
        steps.add(() -> {
            String got = "corrosion " + java.util.Arrays.toString(k) + ", HP " + java.util.Arrays.toString(lost);
            boolean grows = true;
            for (int i = 0; i < 10; i++) grows &= Math.abs(k[i] - Math.min(top, 0.05F * (i + 1))) < 1e-3F;
            check(kit + ": a lump adds a twentieth of corrosion, up to its top", grows, got);
            HurtNumbers n = HurtNumbers.get();
            HurtNumbers.Shot s = n.shot("nauseator", "biomass_compressed", null);
            HurtNumbers.ArmorSet set = n.set(kit, null);
            double times = HurtRule.life(n, s.blast(), set, true, false, false, 1) / HurtRule.life(n, s.blast(), set, true, false, false, 1 - most, 1);
            check(kit + ": the last lump hurts more by what the set has lost", lost[0] > 0 && Math.abs(lost[9] / lost[0] / times - 1) < 0.05, got + ", asked x" + times);
        });
    }

    // held down it throws one each ten ticks: the game's own rest between two hurts takes none of them away
    private static void stream(List<Runnable> steps) {
        steps.add(() -> {
            ready(4);
            wear("t51");
            clean();
        });
        for (int n = 0; n < 4; n++) {
            steps.add(OwnGunsCheck::throwLump);
            for (int t = 1; t < GunMoves.NAUSEATOR_DELAY; t++) steps.add(() -> { });
        }
        for (int t = 0; t < 15; t++) steps.add(() -> { });
        steps.add(() -> check("four lumps in a row hurt four times", HURT.size() == 4, HURT + ", " + (HurtTableCheck.target.getMaxHealth() - HurtTableCheck.target.getHealth()) + " HP"));
    }

    private static void washed(List<Runnable> steps) {
        BlockPos[] at = {null};
        steps.add(() -> {
            check("the corrosion is there before the water", corrosion() > 0.3F, String.valueOf(corrosion()));
            at[0] = HurtTableCheck.target.blockPosition();
            HurtTableCheck.level.setBlockAndUpdate(at[0], Blocks.WATER.defaultBlockState());
        });
        // a fake player has no ticks of its own to feel the water by
        for (int t = 0; t < 45; t++) steps.add(() -> HurtTableCheck.target.baseTick());
        steps.add(() -> {
            check("water washes it off in two seconds", corrosion() == 0F, String.valueOf(corrosion()));
            HurtTableCheck.level.setBlockAndUpdate(at[0], Blocks.AIR.defaultBlockState());
        });
        for (int t = 0; t < 10; t++) steps.add(() -> HurtTableCheck.target.baseTick());
    }

    // left alone: nothing for ten seconds, then the armour mends in ten more
    private static void mends(List<Runnable> steps) {
        float[] k = new float[1];
        steps.add(() -> {
            for (int i = 0; i < 8; i++) acup.gunfeel.gas.GasServer.lump(HurtTableCheck.target);
        });
        for (int t = 0; t < 190; t++) steps.add(() -> { });
        steps.add(() -> k[0] = corrosion());
        for (int t = 0; t < 225; t++) steps.add(() -> { });
        steps.add(() -> check("the armour mends ten seconds after the last lump", Math.abs(k[0] - 0.4F) < 1e-3F && corrosion() == 0F, k[0] + " after 9.5 s, " + corrosion() + " after 21 s"));
    }

    private static void behindWall(List<Runnable> steps) {
        List<BlockPos> wall = new ArrayList<>();
        steps.add(() -> {
            ready(4);
            wear("t51");
            HurtTableCheck.target.removeData(acup.gunfeel.gas.GasAttach.STATE.get());
            clean();
            BlockPos feet = HurtTableCheck.target.blockPosition();
            for (int x = -3; x <= 3; x++) for (int y = 0; y < 5; y++) wall.add(feet.offset(x, y, -1));
            for (BlockPos p : wall) HurtTableCheck.level.setBlockAndUpdate(p, Blocks.STONE.defaultBlockState());
            throwLump();
        });
        for (int t = 0; t < 20; t++) steps.add(() -> { });
        steps.add(() -> {
            check("no acid through a wall", corrosion() == 0F, String.valueOf(corrosion()));
            for (BlockPos p : wall) HurtTableCheck.level.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
            wear("bare");
            clean();
            listening = false;
        });
    }

    // with the setting off, as it is by itself, none; with it on, one each
    private static void recipes(boolean on) {
        List<String> all = new ArrayList<>(OwnGuns.GUNS.keySet());
        all.addAll(OwnGuns.PARTS.keySet());
        var manager = HurtTableCheck.level.getServer().getRecipeManager();
        for (String name : all) {
            var item = McApi.value(BuiltInRegistries.ITEM, Identifier.fromNamespaceAndPath("ntmgunfeel", name));
            //? if >=26 {
            var made = manager.getRecipes().stream().filter(r -> r.id().identifier().getNamespace().equals("ntmgunfeel") && r.value().display().stream().anyMatch(d -> d.result()
                    .resolveForStacks(net.minecraft.world.item.crafting.display.SlotDisplayContext.fromLevel(HurtTableCheck.level)).stream().anyMatch(st -> st.is(item)))).toList();
            boolean whole = made.stream().allMatch(r -> r.value().placementInfo().ingredients().stream().allMatch(ing -> ing.items().findAny().isPresent()));
            String found = made.stream().map(r -> r.id().identifier().getPath()).toList().toString();
            //?} else {
            /*var made = manager.getRecipes().stream().filter(r -> r.id().getNamespace().equals("ntmgunfeel")
                    && r.value().getResultItem(HurtTableCheck.level.registryAccess()).is(item)).toList();
            boolean whole = made.stream().allMatch(r -> !(r.value() instanceof CraftingRecipe c) || c.getIngredients().stream().noneMatch(i -> !i.isEmpty() && i.getItems().length == 0
                    || java.util.Arrays.stream(i.getItems()).anyMatch(s -> s.is(net.minecraft.world.item.Items.BARRIER))));
            String found = made.stream().map(r -> r.id().getPath()).toList().toString();
            *///?}
            check(name + (on ? " has one recipe, of things that are" : " has no recipe with the setting off"), made.size() == (on ? 1 : 0) && whole, found);
        }
    }
}
