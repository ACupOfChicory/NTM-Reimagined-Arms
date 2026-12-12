package acup.gunfeel.render;

import java.util.function.IntSupplier;

/**
 * An instanced material's program, which the version gives for core's material of that name
 * ({@link RenderPort1710#instancedSource}): the shader ({@code shaders/core/<program>.vsh} and {@code .fsh}), the GL
 * texture it reads now, the name of its std140 block and the bytes of it a draw reads.
 */
public record Instanced(String program, IntSupplier texture, String block, int bytes) {
}
