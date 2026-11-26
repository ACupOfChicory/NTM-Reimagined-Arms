package acup.gunfeel.gl54;

import static org.junit.jupiter.api.Assertions.*;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.util.Printer;

// G1: MagItem's bar and the tooltip's order line pass the magazine's own size, its empty flag and the game's full
// saturation and value on to MagLooks, and put a space between the runs; Gl54LooksSameTest has MagLooks against the old code.
// Snapshot of the calls, fields, constants, jumps and local stores (the loads of this and the stack left out).
class MagItemFacadeTest {
    static final Map<String, List<String>> WANT = new TreeMap<>();

    static {
        String mi = "acup/gunfeel/gl54/MagItem", ml = "acup/gunfeel/gl54/MagLooks", st = "Lnet/minecraft/world/item/ItemStack;",
                mc = "acup/gunfeel/gl54/MagContents", size = mc + ".size()I", contents = mi + ".contents(" + st + ")L" + mc + ";";
        WANT.put("isBarVisible", List.of(mi + ".empty:Z", contents, size, ml + ".barVisible(ZI)Z", "IRETURN"));
        WANT.put("getBarWidth", List.of(contents, size, ml + ".barWidth(I)I", "IRETURN"));
        WANT.put("getBarColor", List.of(contents, size, ml + ".barHue(I)F", "FCONST_1", "FCONST_1", "net/minecraft/util/Mth.hsvToRgb(FFF)I", "IRETURN"));
    }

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
            else if (i instanceof JumpInsnNode) out.add(Printer.OPCODES[i.getOpcode()]);
            else if (i instanceof TypeInsnNode x) out.add(Printer.OPCODES[i.getOpcode()] + " " + x.desc);
            else if (i instanceof VarInsnNode x && x.getOpcode() >= 54 && x.getOpcode() <= 58) out.add(Printer.OPCODES[i.getOpcode()] + " " + x.var);
            else if (i instanceof InsnNode || i instanceof IntInsnNode) out.add(Printer.OPCODES[i.getOpcode()]);
        }
        return out;
    }

    static MethodNode own(ClassNode n, String name) {
        return n.methods.stream().filter(m -> m.name.equals(name) && (m.access & org.objectweb.asm.Opcodes.ACC_BRIDGE) == 0).findFirst().orElseThrow();
    }

    @Test
    void theBarIsMagLooksOnTheMagazine() throws Exception {
        ClassNode n = node(MagItem.class);
        Map<String, List<String>> have = new TreeMap<>();
        for (String m : WANT.keySet()) have.put(m, code(own(n, m)));
        assertEquals(WANT, have);
    }

    // the order line: Component.empty, the runs of MagLooks, a space before each but the first, each run's text in its colour
    @Test
    void theOrderLineIsTheRunsSpaced() throws Exception {
        List<String> all = code(own(node(MagItem.class), "appendHoverText"));
        int from = all.indexOf("net/minecraft/network/chat/Component.empty()Lnet/minecraft/network/chat/MutableComponent;");
        int to = all.subList(from < 0 ? 0 : from, all.size()).indexOf("java/util/function/Consumer.accept(Ljava/lang/Object;)V") + Math.max(from, 0);
        assertTrue(from >= 0 && to > from, String.valueOf(all));
        assertEquals(ORDER, all.subList(from, to + 1));
    }

    static final List<String> ORDER = List.of(
            "net/minecraft/network/chat/Component.empty()Lnet/minecraft/network/chat/MutableComponent;",
            "ASTORE 8",
            "ICONST_1",
            "ISTORE 9",
            "acup/gunfeel/gl54/MagContents.rounds()Ljava/util/List;",
            "acup/gunfeel/gl54/MagLooks.runs(Ljava/util/List;)Ljava/util/List;",
            "java/util/List.iterator()Ljava/util/Iterator;",
            "ASTORE 10",
            "java/util/Iterator.hasNext()Z",
            "IFEQ",
            "java/util/Iterator.next()Ljava/lang/Object;",
            "CHECKCAST acup/gunfeel/gl54/MagLooks$Run",
            "ASTORE 11",
            "IFNE",
            "ldc  ",
            "net/minecraft/network/chat/MutableComponent.append(Ljava/lang/String;)Lnet/minecraft/network/chat/MutableComponent;",
            "POP",
            "acup/gunfeel/gl54/MagLooks$Run.text()Ljava/lang/String;",
            "net/minecraft/network/chat/Component.literal(Ljava/lang/String;)Lnet/minecraft/network/chat/MutableComponent;",
            "acup/gunfeel/gl54/MagLooks$Run.rgb()I",
            "net/minecraft/network/chat/MutableComponent.withColor(I)Lnet/minecraft/network/chat/MutableComponent;",
            "net/minecraft/network/chat/MutableComponent.append(Lnet/minecraft/network/chat/Component;)Lnet/minecraft/network/chat/MutableComponent;",
            "POP",
            "ICONST_0",
            "ISTORE 9",
            "GOTO",
            "java/util/function/Consumer.accept(Ljava/lang/Object;)V");
}
