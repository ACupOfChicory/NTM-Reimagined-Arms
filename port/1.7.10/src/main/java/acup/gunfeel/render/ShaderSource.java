package acup.gunfeel.render;

import java.io.IOException;

/**
 * A shader's text as the driver gets it: 26.2's imports put in ({@code #moj_import <ntmgunfeel:file.glsl>}, from
 * shaders/include), a define after #version. The shaders are {@code #version 330}: such a program reads nothing of the
 * fixed pipeline, so it is the same one in bare Forge and under Angelica (which rewrites older ones).
 */
final class ShaderSource {
    interface Files {
        /** the text of assets/ntmgunfeel/shaders/{@code path} */
        String read(String path) throws IOException;
    }

    private ShaderSource() {
    }

    static String of(Files files, String path, String define) throws IOException {
        StringBuilder out = new StringBuilder();
        boolean version = false;
        for (String line : files.read(path).replace("\r\n", "\n").split("\n", -1)) {
            String t = line.trim();
            if (t.startsWith("#moj_import")) {
                String what = t.substring(t.indexOf('<') + 1, t.indexOf('>'));
                if (what.equals("minecraft:projection.glsl")) out.append("uniform mat4 ProjMat;\n");
                else if (what.startsWith("ntmgunfeel:")) include(files, what.substring("ntmgunfeel:".length()), out);
                else throw new IOException("shader " + path + ": an import that is not here: " + what);
                continue;
            }
            out.append(line).append('\n');
            if (!version && t.startsWith("#version")) {
                version = true;
                if (define != null) out.append("#define ").append(define).append('\n');
            }
        }
        if (!version) throw new IOException("shader " + path + " has no #version");
        return out.toString();
    }

    private static void include(Files files, String file, StringBuilder out) throws IOException {
        for (String line : files.read("include/" + file).replace("\r\n", "\n").split("\n", -1)) {
            String t = line.trim();
            if (t.startsWith("#version")) continue;
            if (t.startsWith("#moj_import")) throw new IOException("shader include " + file + " imports");
            out.append(line).append('\n');
        }
    }
}
