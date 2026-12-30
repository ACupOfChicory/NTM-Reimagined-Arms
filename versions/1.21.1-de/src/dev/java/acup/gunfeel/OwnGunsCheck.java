package acup.gunfeel;

import acup.gunfeel.moreguns.GunMoves;
import acup.gunfeel.moreguns.OwnGuns;
import acup.gunfeel.shock.ShockServer;
import com.hbm.handler.HbmKeybinds.EnumKeybind;
import com.hbm.items.ModItems;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.items.weapon.sedna.ItemGunBaseNT.GunState;
import com.hbm.items.weapon.sedna.ItemGunBaseNT.LambdaContext;
import com.hbm.items.weapon.sedna.mods.XWeaponModManager;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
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
            recipes();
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
    }

    private static ItemStack gun(String name, String part) {
        ItemStack stack = new ItemStack(OwnGuns.GUNS.get(name).get());
        if (part != null) XWeaponModManager.install(HurtTableCheck.level, stack, 0, new ItemStack(OwnGuns.PARTS.get(part).get()));
        ItemGunBaseNT.setIsDrawn(stack, true);
        ItemGunBaseNT.setIsEquipped(stack, true);
        ItemGunBaseNT.setState(stack, 0, GunState.IDLE);
        ItemGunBaseNT.setTimer(stack, 0, 0);
        HurtTableCheck.gunner.setItemSlot(EquipmentSlot.MAINHAND, stack);
        return stack;
    }

    private static void tick(ItemStack stack, int ticks) {
        for (int i = 0; i < ticks; i++) ((ItemGunBaseNT) stack.getItem()).inventoryTick(stack, HurtTableCheck.level, HurtTableCheck.gunner, EquipmentSlot.MAINHAND);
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
        ItemGunBaseNT.setTertiary(stack, 0, true);
        ItemGunBaseNT.setIsAiming(stack, true);
        var item = (ItemGunBaseNT) stack.getItem();
        item.handleKeybind(HurtTableCheck.gunner, stack, EnumKeybind.GUN_SECONDARY, true);
        item.handleKeybind(HurtTableCheck.gunner, stack, EnumKeybind.GUN_SECONDARY, false);
        check(who + " lowers the aim", !ItemGunBaseNT.getIsAiming(stack), "aims " + ItemGunBaseNT.getIsAiming(stack));
        tick(stack, 3);
        // pressed again in the middle of it
        item.handleKeybind(HurtTableCheck.gunner, stack, EnumKeybind.GUN_SECONDARY, true);
        item.handleKeybind(HurtTableCheck.gunner, stack, EnumKeybind.GUN_SECONDARY, false);
        tick(stack, lasts + 1);
        float lost = HurtTableCheck.target.getMaxHealth() - HurtTableCheck.target.getHealth();
        check(who + " lands once, by its own line", HURT.equals(List.of(as)), HURT + ", " + lost + " HP");
        check(who + " is over and the held aim is back", ItemGunBaseNT.getState(stack, 0) == GunState.IDLE && ItemGunBaseNT.getIsAiming(stack),
                ItemGunBaseNT.getState(stack, 0) + ", aims " + ItemGunBaseNT.getIsAiming(stack));
        check(who + (shocks ? " shocks" : " does not shock"), ShockServer.shocked(HurtTableCheck.target) == shocks, "shocked " + ShockServer.shocked(HurtTableCheck.target));
        listening = false;
    }

    private static float worn(String part) {
        ItemStack stack = gun(GunMoves.SELF_CHARGER, part);
        var item = (ItemGunBaseNT) stack.getItem();
        var config = item.getConfig(stack, 0);
        for (int i = 0; i < 10; i++) config.getReceivers(stack)[0].getOnFire(stack).accept(stack, new LambdaContext(config, HurtTableCheck.gunner, HurtTableCheck.gunner.getInventory(), 0));
        return ItemGunBaseNT.getWear(stack, 0) / config.getDurability(stack);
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
        var gun = (ItemGunBaseNT) plain.getItem();
        float was = gun.getConfig(plain, 0).getReceivers(plain)[0].getInnateSpread(plain), now = gun.getConfig(laser, 0).getReceivers(laser)[0].getInnateSpread(laser);
        check("the laser leaves 27% of the spread", was > 0 && Math.abs(now / was - 0.27F) < 1e-3, was + " and " + now);
    }

    // one shot of the Self-Charger at the target's body, aimed
    private static void shot(List<Runnable> steps, String part, float[] lost) {
        steps.add(() -> {
            ready(3);
            ItemStack stack = gun(GunMoves.SELF_CHARGER, part);
            ItemGunBaseNT.setIsAiming(stack, true);
            HurtTableCheck.gunner.setXRot(12F);
            var config = ((ItemGunBaseNT) stack.getItem()).getConfig(stack, 0);
            config.getReceivers(stack)[0].getOnFire(stack).accept(stack, new LambdaContext(config, HurtTableCheck.gunner, HurtTableCheck.gunner.getInventory(), 0));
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
        var item = (ItemGunBaseNT) stack.getItem();
        var mag = item.getConfig(stack, 0).getReceivers(stack)[0].getMagazine(stack);
        mag.setAmount(stack, 0);
        item.handleKeybind(HurtTableCheck.gunner, stack, EnumKeybind.RELOAD, true);
        item.handleKeybind(HurtTableCheck.gunner, stack, EnumKeybind.RELOAD, false);
        tick(stack, GunMoves.NAUSEATOR_RELOAD + 2);
        check("the Nauseator takes two lumps for a full tank", mag.getAmount(stack, pockets) == 10 && pockets.getItem(20).getCount() == 1,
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
            ItemStack stack = gun(GunMoves.NAUSEATOR, null);
            var config = ((ItemGunBaseNT) stack.getItem()).getConfig(stack, 0);
            var receiver = config.getReceivers(stack)[0];
            receiver.getMagazine(stack).setAmount(stack, 1);
            ItemGunBaseNT.setIsAiming(stack, true);
            receiver.getOnFire(stack).accept(stack, new LambdaContext(config, HurtTableCheck.gunner, HurtTableCheck.gunner.getInventory(), 0));
        });
        for (int i = 0; i < 20; i++) steps.add(() -> { });
        steps.add(() -> {
            float lost = HurtTableCheck.target.getMaxHealth() - HurtTableCheck.target.getHealth();
            check("the lump hurts by its line", HURT.size() == 1 && HURT.getFirst().endsWith(":nauseator"), HURT + ", " + lost + " HP");
            check("the lump makes sick", HurtTableCheck.target.hasEffect(MobEffects.CONFUSION), String.valueOf(HurtTableCheck.target.getActiveEffects()));
            check("the lump breaks no block", HurtTableCheck.level.getBlockState(glass[0]).is(Blocks.GLASS), "glass beside the target: " + HurtTableCheck.level.getBlockState(glass[0]));
            HurtTableCheck.level.setBlockAndUpdate(glass[0], Blocks.AIR.defaultBlockState());
            HurtTableCheck.target.removeAllEffects();
            listening = false;
        });
    }

    private static void recipes() {
        List<String> all = new ArrayList<>(OwnGuns.GUNS.keySet());
        all.addAll(OwnGuns.PARTS.keySet());
        var manager = HurtTableCheck.level.getServer().getRecipeManager();
        for (String name : all) {
            var item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("ntmgunfeel", name));
            var made = manager.getRecipes().stream().filter(r -> r.id().getNamespace().equals("ntmgunfeel")
                    && r.value().getResultItem(HurtTableCheck.level.registryAccess()).is(item)).toList();
            boolean whole = made.stream().allMatch(r -> !(r.value() instanceof CraftingRecipe c) || c.getIngredients().stream().noneMatch(i -> !i.isEmpty() && i.getItems().length == 0
                    || java.util.Arrays.stream(i.getItems()).anyMatch(s -> s.is(net.minecraft.world.item.Items.BARRIER))));
            check(name + " has one recipe, of things that are", made.size() == 1 && whole, made.stream().map(r -> r.id().getPath()).toList().toString());
        }
    }
}
