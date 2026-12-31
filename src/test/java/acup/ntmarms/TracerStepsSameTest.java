package acup.ntmarms;

/** Runs the shared K6 contract against the frozen 26.2 flight bodies. */
class TracerStepsSameTest extends TracerStepsContract {
    @Override protected void oldStep(Shot s, ClientLevel level, double t) { OldTracersFlight.flyStep(s, level, t); }
    @Override protected void oldStrike(Shot s) { OldTracersFlight.strike(s); }

    @org.junit.jupiter.api.Test void fixtureStaffMatchesTheGameAdapter() throws java.io.IOException {
        String game = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/acup/ntmarms/Tracers.java"));
        String fixture = java.nio.file.Files.readString(java.nio.file.Path.of("core/src/testFixtures/java/acup/ntmarms/TracerStepsContract.java"));
        game = staff(game).replace("private static final class FlightStaff", "public static final class FlightStaff")
                .replace("Tracers.", "TracerStepsContract.").replace("acup.ntmarms.water.", "")
                .replace("@org.jspecify.annotations.Nullable ", "")
                .replace("net.minecraft.world.entity.projectile.Projectile", "Projectile")
                .replace("net.minecraft.core.registries.BuiltInRegistries", "BuiltInRegistries")
                .replace("net.minecraft.world.phys.shapes.VoxelShape", "VoxelShape")
                .replace("net.minecraft.world.level.block.state.properties.NoteBlockInstrument", "NoteBlockInstrument")
                .replace("net.minecraft.world.level.block.Blocks", "Blocks");
        org.junit.jupiter.api.Assertions.assertEquals(game, staff(fixture));
    }

    private static String staff(String source) {
        int start = source.indexOf("static final class FlightStaff");
        int line = source.lastIndexOf('\n', start) + 1;
        return source.substring(line, source.indexOf("\n    }", start) + 6);
    }
}

