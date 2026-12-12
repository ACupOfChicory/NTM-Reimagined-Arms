package acup.gunfeel;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

// What a class of the node, as built, calls: "<name><descriptor>" of every method, for what only the game could show.
public final class ClientClasses {
    private ClientClasses() {
    }

    public static Set<String> calls(String name) throws IOException {
        Set<String> out = new HashSet<>();
        try (InputStream in = ClientClasses.class.getClassLoader().getResourceAsStream(name + ".class")) {
            if (in == null) throw new IOException("the node builds no " + name);
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String method, String descriptor, String signature, String[] exceptions) {
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String called, String of, boolean itf) {
                            out.add(owner.substring(owner.lastIndexOf('/') + 1) + "." + called + of);
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        return out;
    }
}
