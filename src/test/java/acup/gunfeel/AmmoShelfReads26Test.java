package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.io.InputStream;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.util.Printer;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import acup.gunfeel.host.AmmoShelf;

// AmmoLockBase's shelf on 26.2 (AmmoLock.Shelf): each method the one game call the old AmmoLock made in its place
// (2520a8b: count, pick, belt, reload; d186958: unload), named after it, or NtmApi's where NTM's versions differ; the facades MixinAmmoLock, MixinAmmoLockBelt,
// the HUD, the menu, the AI and the stands call keep their descriptors, and only pass on to core; select's game reads
// through its nested adapter still unload and reload in the same order
class AmmoShelfReads26Test {
    static final Map<String, List<String>> WANT = new TreeMap<>();

    static {
        WANT.put("accepted", List.of("CHECKCAST com/hbm/items/weapon/sedna/mags/Magazine", "acup/gunfeel/AmmoLock.accepted(Lcom/hbm/items/weapon/sedna/mags/Magazine;)Ljava/util/List;", "ARETURN"));
        WANT.put("ammoBag", List.of("CHECKCAST net/minecraft/world/item/ItemStack", "acup/gunfeel/NtmApi.ammoBag(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/Container;", "ARETURN"));
        WANT.put("ammoReloadCount", List.of("CHECKCAST com/hbm/items/weapon/sedna/BulletConfig", "com/hbm/items/weapon/sedna/BulletConfig.ammoReloadCount:I", "IRETURN"));
        WANT.put("beltType", List.of("CHECKCAST net/minecraft/world/item/ItemStack", "com/hbm/items/weapon/sedna/mags/MagazineBelt.getMagType(Lnet/minecraft/world/item/ItemStack;)I", "IFLT", "com/hbm/items/weapon/sedna/BulletConfig.configs:Ljava/util/List;", "java/util/List.size()I", "IF_ICMPGE", "com/hbm/items/weapon/sedna/BulletConfig.configs:Ljava/util/List;", "java/util/List.get(I)Ljava/lang/Object;", "GOTO", "ACONST_NULL", "ARETURN"));
        WANT.put("capacity", List.of("CHECKCAST com/hbm/items/weapon/sedna/mags/MagazineSingleTypeBase", "com/hbm/items/weapon/sedna/mags/MagazineSingleTypeBase.capacity:I", "IRETURN"));
        WANT.put("chosen", List.of("CHECKCAST net/minecraft/world/item/ItemStack", "acup/gunfeel/AmmoLock.chosen(Lnet/minecraft/world/item/ItemStack;)Lcom/hbm/items/weapon/sedna/BulletConfig;", "ARETURN"));
        WANT.put("fromBag", List.of("CHECKCAST net/minecraft/world/item/ItemStack", "CHECKCAST com/hbm/items/weapon/sedna/mags/MagazineSingleTypeBase", "com/hbm/items/weapon/sedna/mags/MagazineSingleTypeBase.index:I", "indy makeConcatWithConstants [gunfeel_frombag\u0001]", "com/hbm/items/weapon/sedna/GunBaseNTItem.getValueInt(Lnet/minecraft/world/item/ItemStack;Ljava/lang/String;)I", "IFEQ", "ICONST_1", "GOTO", "ICONST_0", "IRETURN"));
        WANT.put("getAmount", List.of("CHECKCAST com/hbm/items/weapon/sedna/mags/MagazineSingleTypeBase", "CHECKCAST net/minecraft/world/item/ItemStack", "ACONST_NULL", "com/hbm/items/weapon/sedna/mags/MagazineSingleTypeBase.getAmount(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/Container;)I", "IRETURN"));
        WANT.put("getCapacity", List.of("CHECKCAST com/hbm/items/weapon/sedna/mags/MagazineSingleTypeBase", "CHECKCAST net/minecraft/world/item/ItemStack", "com/hbm/items/weapon/sedna/mags/MagazineSingleTypeBase.getCapacity(Lnet/minecraft/world/item/ItemStack;)I", "IRETURN"));
        WANT.put("getContainerSize", List.of("CHECKCAST net/minecraft/world/Container", "net/minecraft/world/Container.getContainerSize()I", "IRETURN"));
        WANT.put("getCount", List.of("CHECKCAST net/minecraft/world/item/ItemStack", "net/minecraft/world/item/ItemStack.getCount()I", "IRETURN"));
        WANT.put("getItem", List.of("CHECKCAST net/minecraft/world/Container", "net/minecraft/world/Container.getItem(I)Lnet/minecraft/world/item/ItemStack;", "ARETURN"));
        WANT.put("getType", List.of("CHECKCAST com/hbm/items/weapon/sedna/mags/MagazineSingleTypeBase", "CHECKCAST net/minecraft/world/item/ItemStack", "ACONST_NULL", "com/hbm/items/weapon/sedna/mags/MagazineSingleTypeBase.getType(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/Container;)Lcom/hbm/items/weapon/sedna/BulletConfig;", "ARETURN"));
        WANT.put("isEmpty", List.of("CHECKCAST net/minecraft/world/item/ItemStack", "net/minecraft/world/item/ItemStack.isEmpty()Z", "IRETURN"));
        WANT.put("isInfiniteBag", List.of("CHECKCAST net/minecraft/world/item/ItemStack", "acup/gunfeel/NtmApi.infiniteBag(Lnet/minecraft/world/item/ItemStack;)Z", "IRETURN"));
        WANT.put("locked", List.of("CHECKCAST net/minecraft/world/item/ItemStack", "acup/gunfeel/AmmoLock.locked(Lnet/minecraft/world/item/ItemStack;)Z", "IRETURN"));
        WANT.put("matchesAmmo", List.of("CHECKCAST com/hbm/items/weapon/sedna/BulletConfig", "CHECKCAST net/minecraft/world/item/ItemStack", "com/hbm/items/weapon/sedna/BulletConfig.matchesAmmo(Lnet/minecraft/world/item/ItemStack;)Z", "IRETURN"));
        WANT.put("ownCount", List.of("INSTANCEOF acup/gunfeel/gl54/GrenadeType", "IFEQ", "CHECKCAST acup/gunfeel/gl54/GrenadeType", "CHECKCAST net/minecraft/world/Container", "acup/gunfeel/gl54/GrenadeType.count(Lnet/minecraft/world/Container;)I", "GOTO", "ldc -2147483648", "IRETURN"));
        WANT.put("removeItem", List.of("CHECKCAST net/minecraft/world/Container", "net/minecraft/world/Container.removeItem(II)Lnet/minecraft/world/item/ItemStack;", "POP", "RETURN"));
        WANT.put("setAmount", List.of("CHECKCAST com/hbm/items/weapon/sedna/mags/MagazineSingleTypeBase", "CHECKCAST net/minecraft/world/item/ItemStack", "com/hbm/items/weapon/sedna/mags/MagazineSingleTypeBase.setAmount(Lnet/minecraft/world/item/ItemStack;I)V", "RETURN"));
        WANT.put("setFromBag", List.of("CHECKCAST net/minecraft/world/item/ItemStack", "CHECKCAST com/hbm/items/weapon/sedna/mags/MagazineSingleTypeBase", "com/hbm/items/weapon/sedna/mags/MagazineSingleTypeBase.index:I", "indy makeConcatWithConstants [gunfeel_frombag\u0001]", "IFEQ", "ICONST_1", "GOTO", "ICONST_0", "com/hbm/items/weapon/sedna/GunBaseNTItem.setValueInt(Lnet/minecraft/world/item/ItemStack;Ljava/lang/String;I)V", "RETURN"));
        WANT.put("setType", List.of("CHECKCAST com/hbm/items/weapon/sedna/mags/MagazineSingleTypeBase", "CHECKCAST net/minecraft/world/item/ItemStack", "CHECKCAST com/hbm/items/weapon/sedna/BulletConfig", "com/hbm/items/weapon/sedna/mags/MagazineSingleTypeBase.setType(Lnet/minecraft/world/item/ItemStack;Lcom/hbm/items/weapon/sedna/BulletConfig;)V", "RETURN"));
        WANT.put("unchoose", List.of("CHECKCAST net/minecraft/world/item/ItemStack", "ldc gunfeel_ammonext", "ICONST_0", "com/hbm/items/weapon/sedna/GunBaseNTItem.setValueInt(Lnet/minecraft/world/item/ItemStack;Ljava/lang/String;I)V", "RETURN"));
        WANT.put("universal", List.of("CHECKCAST net/minecraft/world/Container", "acup/gunfeel/UniversalBag.in(Lnet/minecraft/world/Container;)Z", "IRETURN"));
        WANT.put("hasItem", List.of("CHECKCAST com/hbm/items/weapon/sedna/BulletConfig", "com/hbm/items/weapon/sedna/BulletConfig.ammoItem:Ljava/util/function/Supplier;", "IFNULL", "ICONST_1", "GOTO", "ICONST_0", "IRETURN"));
        WANT.put("ammoStack", List.of("CHECKCAST com/hbm/items/weapon/sedna/BulletConfig", "com/hbm/items/weapon/sedna/BulletConfig.ammoStack()Lnet/minecraft/world/item/ItemStack;", "ARETURN"));
        WANT.put("copyWithCount", List.of("CHECKCAST net/minecraft/world/item/ItemStack", "net/minecraft/world/item/ItemStack.copyWithCount(I)Lnet/minecraft/world/item/ItemStack;", "ARETURN"));
        WANT.put("shrink", List.of("CHECKCAST net/minecraft/world/item/ItemStack", "net/minecraft/world/item/ItemStack.shrink(I)V", "RETURN"));
        WANT.put("isSameItemSameComponents", List.of("CHECKCAST net/minecraft/world/item/ItemStack", "CHECKCAST net/minecraft/world/item/ItemStack", "net/minecraft/world/item/ItemStack.isSameItemSameComponents(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Z", "IRETURN"));
        WANT.put("getMaxStackSize", List.of("CHECKCAST net/minecraft/world/Container", "CHECKCAST net/minecraft/world/item/ItemStack", "net/minecraft/world/Container.getMaxStackSize(Lnet/minecraft/world/item/ItemStack;)I", "IRETURN"));
        WANT.put("setItem", List.of("CHECKCAST net/minecraft/world/Container", "CHECKCAST net/minecraft/world/item/ItemStack", "net/minecraft/world/Container.setItem(ILnet/minecraft/world/item/ItemStack;)V", "RETURN"));
        WANT.put("add", List.of("CHECKCAST net/minecraft/world/entity/player/Inventory", "CHECKCAST net/minecraft/world/item/ItemStack", "net/minecraft/world/entity/player/Inventory.add(Lnet/minecraft/world/item/ItemStack;)Z", "POP", "RETURN"));
        WANT.put("drop", List.of("CHECKCAST net/minecraft/server/level/ServerPlayer", "CHECKCAST net/minecraft/world/item/ItemStack", "ICONST_0", "net/minecraft/server/level/ServerPlayer.drop(Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/entity/item/ItemEntity;", "POP", "RETURN"));
        WANT.put("inventory", List.of("CHECKCAST net/minecraft/server/level/ServerPlayer", "net/minecraft/server/level/ServerPlayer.getInventory()Lnet/minecraft/world/entity/player/Inventory;", "ARETURN"));
    }

    static ClassNode node(Class<?> type) throws Exception {
        try (InputStream in = type.getResourceAsStream("/" + type.getName().replace('.', '/') + ".class")) {
            assertNotNull(in);
            ClassNode n = new ClassNode();
            new ClassReader(in.readAllBytes()).accept(n, 0);
            return n;
        }
    }

    static List<String> accesses(MethodNode m) {
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode i : m.instructions) {
            if (i instanceof MethodInsnNode x) out.add(x.owner + "." + x.name + x.desc);
            if (i instanceof FieldInsnNode x) out.add(x.owner + "." + x.name + ":" + x.desc);
        }
        return out;
    }

    // Expand only select's version boundary: the old expected game calls below remain unchanged.
    static List<String> selectionAccesses(MethodNode m) throws Exception {
        ClassNode adapter = node(Class.forName("acup.gunfeel.AmmoLock$Selection", false, AmmoLock.class.getClassLoader()));
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode i : m.instructions) {
            if (i instanceof MethodInsnNode x) {
                if (x.owner.equals("acup/gunfeel/AmmoLockBase$Selection")) {
                    MethodNode call = adapter.methods.stream().filter(a -> a.name.equals(x.name) && a.desc.equals(x.desc)).findFirst().orElseThrow();
                    out.addAll(accesses(call));
                } else out.add(x.owner + "." + x.name + x.desc);
            }
            if (i instanceof FieldInsnNode x) out.add(x.owner + "." + x.name + ":" + x.desc);
        }
        return out;
    }

    // the Shelf's one-liners whole: calls and fields, and the constants, the string recipes, the jumps, the type checks
    // and the plain instructions between them (a tag's name, 1 or 0, >= or >); only the loads of the arguments left out
    static List<String> code(MethodNode m) {
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode i : m.instructions) {
            if (i instanceof MethodInsnNode x) out.add(x.owner + "." + x.name + x.desc);
            else if (i instanceof FieldInsnNode x) out.add(x.owner + "." + x.name + ":" + x.desc);
            else if (i instanceof LdcInsnNode x) out.add("ldc " + x.cst);
            else if (i instanceof InvokeDynamicInsnNode x) out.add("indy " + x.name + " " + java.util.Arrays.toString(x.bsmArgs));
            else if (i instanceof JumpInsnNode) out.add(Printer.OPCODES[i.getOpcode()]);
            else if (i instanceof TypeInsnNode x) out.add(Printer.OPCODES[i.getOpcode()] + " " + x.desc);
            else if (i instanceof InsnNode || i instanceof IntInsnNode) out.add(Printer.OPCODES[i.getOpcode()]);
        }
        return out;
    }

    static MethodNode own(ClassNode n, String name) {
        return n.methods.stream().filter(m -> m.name.equals(name) && (m.access & Opcodes.ACC_SYNTHETIC) == 0
                && (m.access & Opcodes.ACC_BRIDGE) == 0).findFirst().orElseThrow();
    }

    @Test
    void eachMethodIsItsGameCall() throws Exception {
        Class<?> shelf = CoreServices.root().port(AmmoShelf.class).getClass();
        assertEquals("acup.gunfeel.AmmoLock$Shelf", shelf.getName());
        ClassNode n = node(shelf);
        Map<String, List<String>> actual = new TreeMap<>();
        for (String m : WANT.keySet()) actual.put(m, code(own(n, m)));
        assertEquals(WANT, actual);
        for (var m : AmmoShelf.class.getDeclaredMethods()) if (!Modifier.isStatic(m.getModifiers())) assertTrue(WANT.containsKey(m.getName()), m.getName());
        assertEquals(AmmoShelf.class.getMethods().length, WANT.size());
    }

    // the facades keep what their callers link against, and pass on to core with nothing more read
    @Test
    void theCallersKeepTheirMethods() throws Exception {
        String st = "Lnet/minecraft/world/item/ItemStack;", bc = "Lcom/hbm/items/weapon/sedna/BulletConfig;", c = "Lnet/minecraft/world/Container;",
                mags = "Lcom/hbm/items/weapon/sedna/mags/", sp = "Lnet/minecraft/server/level/ServerPlayer;";
        List<String> want = List.of("locked(" + st + ")Z", "chosen(" + st + ")" + bc, "primary(" + st + ")" + mags + "Magazine;",
                "accepted(" + mags + "Magazine;)Ljava/util/List;", "count(" + bc + c + ")I", "pick(Ljava/util/List;" + bc + st + c + ")" + bc,
                "topUp(" + mags + "MagazineSingleTypeBase;" + st + c + ")" + bc, "endless(" + mags + "MagazineBelt;" + st + c + ")Z",
                "belt(" + mags + "MagazineBelt;" + st + ")Ljava/util/List;", "reload(" + mags + "MagazineSingleTypeBase;" + st + c + "I)Z",
                "toggle(" + sp + ")V", "select(" + sp + "I)V");
        ClassNode n = node(AmmoLock.class);
        List<String> have = n.methods.stream().filter(m -> (m.access & Opcodes.ACC_PUBLIC) != 0 && (m.access & Opcodes.ACC_STATIC) != 0).map(m -> m.name + m.desc).toList();
        assertEquals(want, have);
        assertEquals(List.of("acup/gunfeel/AmmoLockBase.count(Ljava/lang/Object;Ljava/lang/Object;)I", "IRETURN"), code(own(n, "count")));
        assertEquals(List.of("acup/gunfeel/AmmoLockBase.pick(Ljava/util/List;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;",
                "CHECKCAST com/hbm/items/weapon/sedna/BulletConfig", "ARETURN"), code(own(n, "pick")));
        assertEquals(List.of("com/hbm/items/weapon/sedna/mags/MagazineBelt.acceptedBullets:Ljava/util/List;",
                "acup/gunfeel/AmmoLockBase.belt(Ljava/util/List;Ljava/lang/Object;)Ljava/util/List;", "ARETURN"), code(own(n, "belt")));
        assertEquals(List.of("acup/gunfeel/AmmoLockBase.reload(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;I)Z", "IRETURN"), code(own(n, "reload")));
        for (String f : List.of("KEY:Ljava/lang/String;", "NEXT:Ljava/lang/String;", "FROM_BAG:Ljava/lang/String;", "INFINITE:I", "STACK:Ljava/lang/ThreadLocal;"))
            assertTrue(n.fields.stream().anyMatch(x -> (x.name + ":" + x.desc).equals(f) && (x.access & Opcodes.ACC_PUBLIC) != 0 && (x.access & Opcodes.ACC_STATIC) != 0), f);
        assertEquals(AmmoLockBase.INFINITE, AmmoLock.INFINITE);
        assertEquals(List.of("acup/gunfeel/AmmoLockBase.unload(Ljava/lang/Object;Ljava/lang/Object;IZ)V", "RETURN"), code(own(n, "unload")));
    }

    // select at d186958, every game call in its order: unload, then the magazine emptied, its type set, the reload
    @Test
    void selectUnloadsThenEmptiesThenReloadsAsItDid() throws Exception {
        assertEquals(List.of("acup/gunfeel/AmmoLock.SELECTION:Lacup/gunfeel/AmmoLock$Selection;",
                "acup/gunfeel/AmmoLockBase.select(Ljava/lang/Object;ILacup/gunfeel/AmmoLockBase$Selection;)V", "RETURN"),
                code(own(node(AmmoLock.class), "select")));
        assertEquals(List.of(
                "net/minecraft/server/level/ServerPlayer.getMainHandItem()Lnet/minecraft/world/item/ItemStack;",
                "net/minecraft/world/item/ItemStack.getItem()Lnet/minecraft/world/item/Item;",
                "com/hbm/items/weapon/sedna/BulletConfig.configs:Ljava/util/List;",
                "java/util/List.size()I",
                "com/hbm/items/weapon/sedna/GunBaseNTItem.getConfigCount()I",
                "com/hbm/items/weapon/sedna/GunBaseNTItem.getState(Lnet/minecraft/world/item/ItemStack;I)Lcom/hbm/items/weapon/sedna/GunBaseNTItem$GunState;",
                "com/hbm/items/weapon/sedna/GunBaseNTItem$GunState.IDLE:Lcom/hbm/items/weapon/sedna/GunBaseNTItem$GunState;",
                "acup/gunfeel/AmmoLock.primary(Lnet/minecraft/world/item/ItemStack;)Lcom/hbm/items/weapon/sedna/mags/Magazine;",
                "com/hbm/items/weapon/sedna/BulletConfig.configs:Ljava/util/List;",
                "java/util/List.get(I)Ljava/lang/Object;",
                "acup/gunfeel/AmmoLock.accepted(Lcom/hbm/items/weapon/sedna/mags/Magazine;)Ljava/util/List;",
                "java/util/List.contains(Ljava/lang/Object;)Z",
                "net/minecraft/server/level/ServerPlayer.getInventory()Lnet/minecraft/world/entity/player/Inventory;",
                "acup/gunfeel/AmmoLock.count(Lcom/hbm/items/weapon/sedna/BulletConfig;Lnet/minecraft/world/Container;)I",
                "com/hbm/items/weapon/sedna/GunBaseNTItem.setValueInt(Lnet/minecraft/world/item/ItemStack;Ljava/lang/String;I)V",
                "com/hbm/items/weapon/sedna/mags/MagazineBelt.setMagType(Lnet/minecraft/world/item/ItemStack;I)V",
                "com/hbm/items/weapon/sedna/mags/MagazineSingleTypeBase.getType(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/Container;)Lcom/hbm/items/weapon/sedna/BulletConfig;",
                "com/hbm/items/weapon/sedna/mags/MagazineSingleTypeBase.getAmount(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/Container;)I",
                "com/hbm/items/weapon/sedna/mags/MagazineSingleTypeBase.getCapacity(Lnet/minecraft/world/item/ItemStack;)I",
                "com/hbm/items/weapon/sedna/mags/MagazineSingleTypeBase.index:I",
                "com/hbm/items/weapon/sedna/GunBaseNTItem.getValueInt(Lnet/minecraft/world/item/ItemStack;Ljava/lang/String;)I",
                "acup/gunfeel/AmmoLock.unload(Lnet/minecraft/server/level/ServerPlayer;Lcom/hbm/items/weapon/sedna/BulletConfig;IZ)V",
                "com/hbm/items/weapon/sedna/mags/MagazineSingleTypeBase.setAmount(Lnet/minecraft/world/item/ItemStack;I)V",
                "com/hbm/items/weapon/sedna/mags/MagazineSingleTypeBase.setType(Lnet/minecraft/world/item/ItemStack;Lcom/hbm/items/weapon/sedna/BulletConfig;)V",
                "com/hbm/handler/KeybindType.RELOAD:Lcom/hbm/handler/KeybindType;",
                "acup/gunfeel/NtmApi.key(Lcom/hbm/items/weapon/sedna/GunBaseNTItem;Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/item/ItemStack;Lcom/hbm/handler/KeybindType;Z)V",
                "com/hbm/handler/KeybindType.RELOAD:Lcom/hbm/handler/KeybindType;",
                "acup/gunfeel/NtmApi.key(Lcom/hbm/items/weapon/sedna/GunBaseNTItem;Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/item/ItemStack;Lcom/hbm/handler/KeybindType;Z)V"), selectionAccesses(own(node(AmmoLockBase.class), "select")));
    }
}
