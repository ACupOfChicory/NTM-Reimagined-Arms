package acup.gunfeel.gl54;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

import acup.gunfeel.mixin.MixinAmmoPress;
import acup.gunfeel.mixin.MixinAmmoPressScreen;

// Real adapters, including calls hidden by the fake window (DataSlot, Slot.super, the client and the callback).
class MagWindows26Test {
    @Test
    void adaptersKeepTheirCallsAndShortCircuits() throws Exception {
        StringBuilder actual = new StringBuilder();
        snapshot(actual, MagItem.class, "use", "give");
        snapshot(actual, PressLoading.class, "perform");
        snapshot(actual, MagMenu.class, "quickMoveStack", "clicked", "slotsChanged", "setCells", "key", "access$000");
        snapshot(actual, Class.forName("acup.gunfeel.gl54.MagMenu$1"), "slot", "containerSlot", "locked", "hasItem", "item", "one", "moveOut", "isEmpty", "shrink", "changed", "key", "remaining", "setCells");
        snapshot(actual, Class.forName("acup.gunfeel.gl54.MagMenu$Held"), "mayPlace", "mayPickup");
        snapshot(actual, Class.forName("acup.gunfeel.gl54.MagMenu$Cell"), "mayPlace", "mayPickup", "getMaxStackSize");
        snapshot(actual, MixinAmmoPress.class, "gunfeel$store", "gunfeel$place", "gunfeel$control", "gunfeel$load", "gunfeel$save");
        snapshot(actual, MixinAmmoPressScreen.class, "gunfeel$search", "gunfeel$refresh");
        String expected = Files.readString(Path.of("src/test/resources/gl54/g5-adapters.asm"));
        if (!expected.equals(actual.toString())) Files.writeString(Files.createDirectories(Path.of("build")).resolve("g5-adapters.actual"), actual);
        assertEquals(expected, actual.toString());
    }

    static void snapshot(StringBuilder out, Class<?> type, String... methods) throws Exception {
        var node = MagShelfReads26Test.node(type);
        for (String name : methods) {
            MethodNode m = node.methods.stream().filter(x -> x.name.equals(name)).findFirst().orElseThrow();
            out.append(type.getName()).append('.').append(m.name).append(m.desc).append('\n');
            // Argument loads matter too: order, local reuse, and invokespecial versus invokevirtual are frozen.
            var offsets = new java.util.IdentityHashMap<org.objectweb.asm.tree.LabelNode, Integer>();
            int offset = 0;
            for (AbstractInsnNode i : m.instructions) {
                if (i instanceof org.objectweb.asm.tree.LabelNode label) offsets.put(label, offset);
                if (i.getOpcode() >= 0) offset++;
            }
            for (AbstractInsnNode i : m.instructions) {
                if (i.getOpcode() < 0) continue;
                if (i instanceof VarInsnNode v) out.append("  var ").append(v.getOpcode()).append(' ').append(v.var).append('\n');
                else if (i instanceof org.objectweb.asm.tree.MethodInsnNode call)
                    out.append("  call ").append(call.getOpcode()).append(' ').append(call.owner).append('.').append(call.name).append(call.desc).append('\n');
                else if (i instanceof org.objectweb.asm.tree.FieldInsnNode f)
                    out.append("  field ").append(f.getOpcode()).append(' ').append(f.owner).append('.').append(f.name).append(':').append(f.desc).append('\n');
                else if (i instanceof org.objectweb.asm.tree.JumpInsnNode jump)
                    out.append("  ").append(org.objectweb.asm.util.Printer.OPCODES[jump.getOpcode()]).append(" @").append(offsets.get(jump.label)).append('\n');
                else if (i instanceof org.objectweb.asm.tree.IntInsnNode n)
                    out.append("  ").append(org.objectweb.asm.util.Printer.OPCODES[n.getOpcode()]).append(' ').append(n.operand).append('\n');
                else if (i instanceof org.objectweb.asm.tree.IincInsnNode n)
                    out.append("  IINC ").append(n.var).append(' ').append(n.incr).append('\n');
                else {
                    MethodNode one = new MethodNode();
                    one.instructions.add(i.clone(new java.util.HashMap<>()));
                    List<String> lines = MagShelfReads26Test.code(one);
                    assertFalse(lines.isEmpty(), "unhandled instruction " + i.getClass().getSimpleName());
                    for (String line : lines) out.append("  ").append(line.stripTrailing()).append('\n');
                }
            }
        }
    }

    @Test
    void cellPickupAllocatesNothingBesidesTakeCell() throws Exception {
        var node = MagShelfReads26Test.node(MagClicks.class);
        MethodNode m = MagShelfReads26Test.own(node, "cellPickup");
        for (AbstractInsnNode i : m.instructions) assertFalse(i instanceof TypeInsnNode && i.getOpcode() == Opcodes.NEW);
        assertEquals(List.of("acup/gunfeel/gl54/MagWindow.takeCell(Ljava/util/List;)I", "IF_ICMPNE", "ICONST_1", "GOTO", "ICONST_0", "IRETURN"), MagShelfReads26Test.code(m));
    }

    @Test
    void windowIsOnePrivateFinalObjectPerMenu() throws Exception {
        var field = MagMenu.class.getDeclaredField("window");
        assertTrue(java.lang.reflect.Modifier.isPrivate(field.getModifiers()));
        assertTrue(java.lang.reflect.Modifier.isFinal(field.getModifiers()));
        assertEquals(MagClicks.Window.class, field.getType());
        var node = MagShelfReads26Test.node(MagMenu.class);
        int makes = 0;
        for (MethodNode m : node.methods) for (AbstractInsnNode i : m.instructions)
            if (i instanceof TypeInsnNode n && n.getOpcode() == Opcodes.NEW && n.desc.equals("acup/gunfeel/gl54/MagMenu$1")) makes++;
        assertEquals(1, makes);
        for (String method : List.of("quickMoveStack", "clicked"))
            for (AbstractInsnNode i : MagShelfReads26Test.own(node, method).instructions)
                assertFalse(i instanceof TypeInsnNode && i.getOpcode() == Opcodes.NEW);
    }
}
