package acup.gunfeel.gl54;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;
import java.io.InputStream;
import java.util.ArrayList;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.util.Printer;

import acup.gunfeel.CoreServices;
import acup.gunfeel.host.MagShelf;

// MagReload's shelf on 26.2 (GrenadeMagazine.Shelf): each method the one game call GrenadeMagazine and GrenadeType made in
// its place (main 91a0558), named after it; the facades the HUD, the wheel, the AI and the stands call keep their
// descriptors and only pass on to core
class MagShelfReads26Test {
    static final Map<String, List<String>> WANT = new TreeMap<>();

    static {
        WANT.put("rounds", List.of("CHECKCAST net/minecraft/world/item/ItemStack", "acup/gunfeel/gl54/MagItem.contents(Lnet/minecraft/world/item/ItemStack;)Lacup/gunfeel/gl54/MagContents;", "acup/gunfeel/gl54/MagContents.rounds()Ljava/util/List;", "ARETURN"));
        WANT.put("grenade", List.of("acup/gunfeel/gl54/Gl54Items.GRENADES:Ljava/util/Map;", "java/util/Map.get(Ljava/lang/Object;)Ljava/lang/Object;", "CHECKCAST com/hbm/registration/RegistryHandle", "IFNONNULL", "ACONST_NULL", "GOTO", "NEW net/minecraft/world/item/ItemStack", "DUP", "com/hbm/registration/RegistryHandle.get()Ljava/lang/Object;", "CHECKCAST net/minecraft/world/level/ItemLike", "net/minecraft/world/item/ItemStack.<init>(Lnet/minecraft/world/level/ItemLike;)V", "ARETURN"));
        WANT.put("kind", List.of("CHECKCAST net/minecraft/world/item/ItemStack", "net/minecraft/world/item/ItemStack.getItem()Lnet/minecraft/world/item/Item;", "INSTANCEOF acup/gunfeel/gl54/GrenadeItem", "IFEQ", "CHECKCAST acup/gunfeel/gl54/GrenadeItem", "acup/gunfeel/gl54/GrenadeItem.kind:Ljava/lang/String;", "GOTO", "ACONST_NULL", "ARETURN"));
        WANT.put("universal", List.of("CHECKCAST net/minecraft/world/Container", "acup/gunfeel/UniversalBag.in(Lnet/minecraft/world/Container;)Z", "IRETURN"));
        WANT.put("emptyMagazine", List.of("CHECKCAST net/minecraft/world/item/ItemStack", "net/minecraft/world/item/ItemStack.getItem()Lnet/minecraft/world/item/Item;", "acup/gunfeel/gl54/Gl54Items.MAG_EMPTY:Lcom/hbm/registration/RegistryHandle;", "com/hbm/registration/RegistryHandle.get()Ljava/lang/Object;", "IF_ACMPNE", "ICONST_1", "GOTO", "ICONST_0", "IRETURN"));
        WANT.put("setItem", List.of("CHECKCAST net/minecraft/world/Container", "CHECKCAST net/minecraft/world/item/ItemStack", "net/minecraft/world/Container.setItem(ILnet/minecraft/world/item/ItemStack;)V", "RETURN"));
        WANT.put("add", List.of("CHECKCAST net/minecraft/world/entity/player/Inventory", "CHECKCAST net/minecraft/world/item/ItemStack", "net/minecraft/world/entity/player/Inventory.add(Lnet/minecraft/world/item/ItemStack;)Z", "POP", "RETURN"));
        WANT.put("addItem", List.of("CHECKCAST net/minecraft/world/SimpleContainer", "CHECKCAST net/minecraft/world/item/ItemStack", "net/minecraft/world/SimpleContainer.addItem(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/item/ItemStack;", "POP", "RETURN"));
        WANT.put("contents", List.of("CHECKCAST net/minecraft/world/item/ItemStack", "net/minecraft/world/item/ItemStack.getItem()Lnet/minecraft/world/item/Item;", "acup/gunfeel/gl54/Gl54Items.MAG:Lcom/hbm/registration/RegistryHandle;", "com/hbm/registration/RegistryHandle.get()Ljava/lang/Object;", "IF_ACMPNE", "acup/gunfeel/gl54/Gl54Items.MAG_CONTENTS:Lcom/hbm/registration/RegistryHandle;", "com/hbm/registration/RegistryHandle.get()Ljava/lang/Object;", "CHECKCAST net/minecraft/core/component/DataComponentType", "net/minecraft/world/item/ItemStack.get(Lnet/minecraft/core/component/DataComponentType;)Ljava/lang/Object;", "CHECKCAST acup/gunfeel/gl54/MagContents", "GOTO", "ACONST_NULL", "IFNONNULL", "ACONST_NULL", "GOTO", "acup/gunfeel/gl54/MagContents.rounds()Ljava/util/List;", "ARETURN"));
        WANT.put("drop", List.of("CHECKCAST net/minecraft/world/entity/player/Inventory", "net/minecraft/world/entity/player/Inventory.player:Lnet/minecraft/world/entity/player/Player;", "CHECKCAST net/minecraft/world/item/ItemStack", "ICONST_0", "net/minecraft/world/entity/player/Player.drop(Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/entity/item/ItemEntity;", "POP", "RETURN"));
        WANT.put("getCapacity", List.of("CHECKCAST acup/gunfeel/gl54/GrenadeMagazine", "CHECKCAST net/minecraft/world/item/ItemStack", "acup/gunfeel/gl54/GrenadeMagazine.getCapacity(Lnet/minecraft/world/item/ItemStack;)I", "IRETURN"));
        WANT.put("getContainerSize", List.of("CHECKCAST net/minecraft/world/Container", "net/minecraft/world/Container.getContainerSize()I", "IRETURN"));
        WANT.put("getCount", List.of("CHECKCAST net/minecraft/world/item/ItemStack", "net/minecraft/world/item/ItemStack.getCount()I", "IRETURN"));
        WANT.put("getItem", List.of("CHECKCAST net/minecraft/world/Container", "net/minecraft/world/Container.getItem(I)Lnet/minecraft/world/item/ItemStack;", "ARETURN"));
        WANT.put("gunMag", List.of("CHECKCAST net/minecraft/world/item/ItemStack", "acup/gunfeel/gl54/GrenadeMagazine.gun(Lnet/minecraft/world/item/ItemStack;)Lacup/gunfeel/gl54/GunMag;", "ARETURN"));
        WANT.put("isEmpty", List.of("CHECKCAST net/minecraft/world/item/ItemStack", "net/minecraft/world/item/ItemStack.isEmpty()Z", "IRETURN"));
        WANT.put("isPlayerInventory", List.of("INSTANCEOF net/minecraft/world/entity/player/Inventory", "IRETURN"));
        WANT.put("isSimpleContainer", List.of("INSTANCEOF net/minecraft/world/SimpleContainer", "IRETURN"));
        WANT.put("locked", List.of("CHECKCAST net/minecraft/world/item/ItemStack", "acup/gunfeel/AmmoLock.locked(Lnet/minecraft/world/item/ItemStack;)Z", "IRETURN"));
        WANT.put("magazine", List.of("NEW acup/gunfeel/gl54/MagContents", "DUP", "acup/gunfeel/gl54/MagContents.<init>(Ljava/util/List;)V", "acup/gunfeel/gl54/Gl54Items.magazine(Lacup/gunfeel/gl54/MagContents;)Lnet/minecraft/world/item/ItemStack;", "ARETURN"));
        WANT.put("removeItem", List.of("CHECKCAST net/minecraft/world/Container", "net/minecraft/world/Container.removeItem(II)Lnet/minecraft/world/item/ItemStack;", "POP", "RETURN"));
        WANT.put("setContents", List.of("CHECKCAST net/minecraft/world/item/ItemStack", "acup/gunfeel/gl54/Gl54Items.MAG_CONTENTS:Lcom/hbm/registration/RegistryHandle;", "com/hbm/registration/RegistryHandle.get()Ljava/lang/Object;", "CHECKCAST net/minecraft/core/component/DataComponentType", "NEW acup/gunfeel/gl54/MagContents", "DUP", "acup/gunfeel/gl54/MagContents.<init>(Ljava/util/List;)V", "net/minecraft/world/item/ItemStack.set(Lnet/minecraft/core/component/DataComponentType;Ljava/lang/Object;)Ljava/lang/Object;", "POP", "RETURN"));
        WANT.put("setGunMag", List.of("CHECKCAST net/minecraft/world/item/ItemStack", "acup/gunfeel/gl54/GrenadeMagazine.set(Lnet/minecraft/world/item/ItemStack;Lacup/gunfeel/gl54/GunMag;)V", "RETURN"));
        WANT.put("shrink", List.of("CHECKCAST net/minecraft/world/item/ItemStack", "net/minecraft/world/item/ItemStack.shrink(I)V", "RETURN"));
    }

    // as AmmoShelfReads26Test: the class read, a method's code without the loads of its arguments
    static ClassNode node(Class<?> type) throws Exception {
        try (InputStream in = type.getResourceAsStream("/" + type.getName().replace('.', '/') + ".class")) {
            assertNotNull(in);
            ClassNode n = new ClassNode();
            new ClassReader(in.readAllBytes()).accept(n, 0);
            return n;
        }
    }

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

    static MethodNode desc(ClassNode n, String name, String desc) {
        return n.methods.stream().filter(m -> m.name.equals(name) && m.desc.equals(desc)).findFirst().orElseThrow(() -> new AssertionError(name + desc + " gone"));
    }

    @Test
    void eachMethodIsItsGameCall() throws Exception {
        Class<?> shelf = CoreServices.root().port(MagShelf.class).getClass();
        assertEquals("acup.gunfeel.gl54.GrenadeMagazine$Shelf", shelf.getName());
        ClassNode n = node(shelf);
        Map<String, List<String>> actual = new TreeMap<>();
        for (String m : WANT.keySet()) actual.put(m, code(own(n, m)));
        assertEquals(WANT, actual);
        for (var m : MagShelf.class.getDeclaredMethods()) if (!Modifier.isStatic(m.getModifiers())) assertTrue(WANT.containsKey(m.getName()), m.getName());
        assertEquals(MagShelf.class.getMethods().length, WANT.size());
    }

    // the facades keep what their callers link against (Hud, RadialMenu, Gl54Stand, the AI's MenuWas, HudWas, AiCheckKit,
    // AmmoLock.Shelf.ownCount, NTM's reload) and pass on to core with nothing more read
    @Test
    void theFacadesPassOn() throws Exception {
        assertEquals(List.of("acup/gunfeel/gl54/MagReload.canReload(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Z", "IRETURN"), code(desc(node(GrenadeMagazine.class), "canReload", "(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/Container;)Z")), "GrenadeMagazine.canReload");
        assertEquals(List.of("acup/gunfeel/gl54/MagReload.reloadAction(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V", "RETURN"), code(desc(node(GrenadeMagazine.class), "reloadAction", "(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/Container;)V")), "GrenadeMagazine.reloadAction");
        assertEquals(List.of("acup/gunfeel/gl54/MagReload.setAmount(Ljava/lang/Object;I)V", "RETURN"), code(desc(node(GrenadeMagazine.class), "setAmount", "(Lnet/minecraft/world/item/ItemStack;I)V")), "GrenadeMagazine.setAmount");
        assertEquals(List.of("acup/gunfeel/gl54/MagReload.wanted(Ljava/lang/Object;Ljava/lang/Object;)Ljava/util/List;", "ARETURN"), code(desc(node(GrenadeMagazine.class), "wanted", "(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/Container;)Ljava/util/List;")), "GrenadeMagazine.wanted");
        assertEquals(List.of("acup/gunfeel/gl54/GrenadeType.contents:Ljava/util/List;", "acup/gunfeel/gl54/MagReload.count(Ljava/util/List;Ljava/lang/Object;)I", "IRETURN"), code(desc(node(GrenadeType.class), "count", "(Lnet/minecraft/world/Container;)I")), "GrenadeType.count");
        assertEquals(List.of("acup/gunfeel/gl54/MagReload.counts(Ljava/lang/Object;)[I", "ARETURN"), code(desc(node(GrenadeType.class), "counts", "(Lnet/minecraft/world/Container;)[I")), "GrenadeType.counts");
        assertEquals(List.of("acup/gunfeel/gl54/MagReload.magazines(Ljava/lang/Object;)Ljava/util/List;", "ARETURN"), code(desc(node(GrenadeType.class), "magazines", "(Lnet/minecraft/world/Container;)Ljava/util/List;")), "GrenadeType.magazines");
    }
}
