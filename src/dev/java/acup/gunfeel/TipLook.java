package acup.gunfeel;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.hbm.items.ModItems;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;

// runCheckClient -PgasStand=<dir> -PtipLook: the tooltips as the client makes them, NTM's lines and the other listeners' in
// them, of guns, blades, armour and medicines, to a player in a T-51; with the one door open and at balance = ntm. <dir>/tips.txt has
// them whole. Checked: open, none of NTM's damage, thresholds and the game's armour points is left and every line has its
// text; at ntm there is nothing of ours, and NTM's lines are back.
final class TipLook {
    static final boolean ON = Boolean.getBoolean("ntmgunfeel.tipLook");
    private static final List<String> OUT = new ArrayList<>();
    private static final String OURS = "ntmgunfeel.tip.";
    private static final List<String> THEIRS = List.of("gui.weapon.baseDamage", "gui.weapon.damageWithAmmo", "damage.inset", "damage.item", "attribute.name.armor",
            "attribute.name.armor_toughness", "attribute.name.attack_damage");
    private static int phase;
    private static long at;

    private TipLook() {
    }

    private static List<ItemStack> guns() {
        List<ItemStack> out = new ArrayList<>();
        for (String s : List.of("gun_greasegun", "gun_g3", "gun_spas12", "gun_congolake", "gun_tesla_cannon", "gun_amat_subtlety", "gun_flamer", "gun_star_f_akimbo", "gun_autoshotgun_shredder"))
            out.add(item("hbm", s));
        // a round that hurts nobody by itself
        ItemStack henry = item("hbm", "gun_henry");
        if (henry.getItem() instanceof com.hbm.items.weapon.sedna.GunBaseNTItem gun) for (var receiver : NtmApi.receivers(gun.getConfig(henry, 0), henry)) {
            @SuppressWarnings("unchecked")
            var magazine = (com.hbm.items.weapon.sedna.mags.Magazine<com.hbm.items.weapon.sedna.BulletConfig>) receiver.getMagazine(henry);
            magazine.setType(henry, com.hbm.items.weapon.sedna.factory.XFactory44.m44_equestrian_pip);
        }
        out.add(henry);
        ItemStack gl54 = item("ntmgunfeel", "gun_gl54");
        if (gl54.getItem() instanceof com.hbm.items.weapon.sedna.GunBaseNTItem gun)
            for (var receiver : NtmApi.receivers(gun.getConfig(gl54, 0), gl54)) receiver.getMagazine(gl54).setAmount(gl54, 8);
        out.add(gl54);
        return out;
    }

    private static List<ItemStack> armor() {
        List<ItemStack> out = new ArrayList<>(List.of(new ItemStack(Items.IRON_CHESTPLATE), new ItemStack(Items.NETHERITE_CHESTPLATE), new ItemStack(Items.ELYTRA)));
        for (String s : List.of("steel_plate", "t51_plate", "dieselsuit_plate", "asbestos_plate", "hazmat_plate", "fau_plate", "dns_plate", "dns_helmet")) out.add(item("hbm", s));
        ItemStack charged = new ItemStack(ModItems.DNS_PLATE.get());
        HurtTableCheck.full(charged);
        out.add(charged);
        return out;
    }

    private static List<ItemStack> blades() {
        List<ItemStack> out = new ArrayList<>(List.of(new ItemStack(Items.IRON_SWORD), new ItemStack(Items.IRON_PICKAXE)));
        for (String s : List.of("desh_sword", "cmb_sword", "bismuth_axe", "smashing_hammer", "schrabidium_hammer", "ullapool_caber")) out.add(item("hbm", s));
        return out;
    }

    private static List<ItemStack> medicines() {
        return List.of(item("hbm", "syringe_metal_stimpak"), item("hbm", "med_bag"), new ItemStack(Items.GOLDEN_APPLE),
                net.minecraft.world.item.alchemy.PotionContents.createItemStack(Items.POTION, net.minecraft.world.item.alchemy.Potions.HEALING), new ItemStack(Items.BREAD));
    }

    private static ItemStack item(String mod, String name) {
        var item = BuiltInRegistries.ITEM.getOptional(Identifier.fromNamespaceAndPath(mod, name));
        ClientSmoke.check(item.isPresent(), "подсказки: есть предмет " + name);
        return item.map(ItemStack::new).orElse(ItemStack.EMPTY);
    }

    static void frame() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || phase == 3 || mc.level.getGameTime() < at) return;
        try {
            switch (phase) {
                case 0 -> {
                    var server = mc.getSingleplayerServer();
                    server.submit(() -> {
                        var p = server.getPlayerList().getPlayers().getFirst();
                        HurtTableCheck.Kit kit = HurtTableCheck.kit("t51");
                        for (EquipmentSlot slot : HurtTableCheck.WORN) {
                            ItemStack stack = kit.of(slot);
                            HurtTableCheck.full(stack);
                            p.setItemSlot(slot, stack);
                        }
                    }).join();
                    HurtTableCheck.keys(Map.of("balance", "arms", "balance.door", "true"));
                    at = mc.level.getGameTime() + 40;
                    phase = 1;
                }
                case 1 -> {
                    ClientSmoke.check(HurtDoorBase.on(), "подсказки: дверь открыта");
                    all(mc, true);
                    HurtTableCheck.keys(Map.of("balance", "ntm"));
                    at = mc.level.getGameTime() + 40;
                    phase = 2;
                }
                default -> {
                    ClientSmoke.check(!HurtDoorBase.on(), "подсказки: при ntm дверь закрыта");
                    all(mc, false);
                    HurtTableCheck.keys(Map.of());
                    finish();
                }
            }
        } catch (RuntimeException e) {
            GunFeel.LOGGER.error("[tips]", e);
            ClientSmoke.check(false, "подсказки: " + e);
            finish();
        }
    }

    private static void all(Minecraft mc, boolean open) {
        OUT.add("######## " + (open ? "arms, the door open" : "ntm"));
        int guns = 0, sets = 0;
        for (ItemStack s : guns()) if (shows(mc, s, open, true)) guns++;
        // nothing in it, nothing to tell: NTM's number goes all the same
        shows(mc, item("ntmgunfeel", "gun_gl54"), open, false);
        for (ItemStack s : armor()) if (shows(mc, s, open, !s.is(Items.ELYTRA))) sets++;
        for (ItemStack s : blades()) shows(mc, s, open, true);
        for (ItemStack s : medicines()) shows(mc, s, open, !s.is(Items.BREAD));
        ClientSmoke.check(guns > 0 && sets > 0, "подсказки: показаны " + guns + " и " + sets);
    }

    private static boolean shows(Minecraft mc, ItemStack stack, boolean open, boolean wanted) {
        if (stack.isEmpty()) return false;
        List<Component> lines = stack.getTooltipLines(Item.TooltipContext.of(mc.level), mc.player, TooltipFlag.Default.NORMAL);
        boolean ours = false, theirs = false, bare = false;
        OUT.add("== " + BuiltInRegistries.ITEM.getKey(stack.getItem()));
        for (Component l : lines) {
            ours |= has(l, OURS);
            for (String t : THEIRS) theirs |= has(l, t);
            // a key without its text is shown as the key
            bare |= l.getString().contains(OURS);
            OUT.add("   " + l.getString());
            if (open && has(l, OURS)) OUT.add("   " + russian(l));
        }
        String name = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        ClientSmoke.check(ours == (open && wanted), "подсказки: " + name + (open ? " со своими строками " : " при ntm без своих строк ") + ours);
        ClientSmoke.check(!bare, "подсказки: у всех строк есть текст, " + name);
        if (open) ClientSmoke.check(!theirs, "подсказки: у " + name + " нет урона NTM и очков брони");
        return true;
    }

    private static boolean has(Component line, String key) {
        if (line.getContents() instanceof TranslatableContents t) {
            if (t.getKey().startsWith(key.endsWith(".") ? key : key + "\0") || t.getKey().equals(key)) return true;
            for (Object o : t.getArgs()) if (o instanceof Component c && has(c, key)) return true;
        }
        for (Component part : line.getSiblings()) if (has(part, key)) return true;
        return false;
    }

    private static Map<String, String> russian;

    // the same line by the Russian file: the client has one language at a time
    private static String russian(Component line) {
        if (russian == null) try (var in = new InputStreamReader(TipLook.class.getResourceAsStream("/assets/ntmgunfeel/lang/ru_ru.json"), StandardCharsets.UTF_8)) {
            russian = new java.util.HashMap<>();
            com.google.gson.JsonParser.parseReader(in).getAsJsonObject().entrySet().forEach(e -> russian.put(e.getKey(), e.getValue().getAsString()));
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        StringBuilder out = new StringBuilder();
        if (line.getContents() instanceof TranslatableContents t) {
            Object[] with = new Object[t.getArgs().length];
            for (int i = 0; i < with.length; i++) with[i] = t.getArgs()[i] instanceof Component c ? russian(c) : t.getArgs()[i];
            out.append(String.format(java.util.Locale.ROOT, russian.getOrDefault(t.getKey(), t.getKey()), with));
        } else out.append(line.plainCopy().getString());
        for (Component part : line.getSiblings()) out.append(russian(part));
        return out.toString();
    }

    private static void finish() {
        phase = 3;
        try {
            Files.write(Path.of(GasStand.DIR, "tips.txt"), OUT);
        } catch (Exception e) {
            ClientSmoke.check(false, "подсказки: запись " + e);
        }
        ClientSmoke.finish();
    }
}
