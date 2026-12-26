import java.time.Duration
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption

// The mod for one Minecraft version (versions/<version>/), built by Stonecutter from the shared src/.
// The jar came out the same as the old build.sh's (./gradlew jarDiff): keep the javac flags, add nothing to it.
plugins {
    id("net.neoforged.moddev")
}

val root: File = rootProject.projectDir
// The version is counted from git, never set by hand. BUILD_OFFSET puts the count on the old
// numbers: main at 0.1.201 (917c862) had 119 commits, so it is X201; numbers in between may be skipped.
val BUILD_OFFSET = 82
val mcVersion = project.name // versions/<Minecraft version>/
val loader = property("mod.loader") as String
fun git(vararg args: String): String? = runCatching {
    val out = providers.exec {
        commandLine("git", *args)
        workingDir = root
        isIgnoreExitValue = true
    }
    if (out.result.get().exitValue == 0) out.standardOutput.asText.get().trim() else null
}.getOrNull()
fun count(range: String): Int? = git("rev-list", "--count", range)?.toIntOrNull()

val branch = git("rev-parse", "--abbrev-ref", "HEAD")
// port/*: X<B>.<P>, B = main's commits up to where the port left it, P = the port's own commits since
val portBase = if (branch != null && branch.startsWith("port/"))
    (git("merge-base", "HEAD", "main") ?: git("merge-base", "HEAD", "origin/main")) else null
// (version for the loader, name for players, jar suffix)
val (modVersion, displayVersion, jarVersion) = if (portBase != null) {
    val b = count(portBase)?.plus(BUILD_OFFSET)
    val p = count("$portBase..HEAD")
    // for the loader: <B>.<P>+mc<Minecraft version>-<loader>
    if (b == null || p == null) Triple("0+mc$mcVersion-$loader", "X0-dev", "X0-dev-mc$mcVersion-$loader")
    else Triple("$b.$p+mc$mcVersion-$loader", "X$b.$p", "X$b.$p-mc$mcVersion-$loader")
} else {
    // main (and any other branch): <N>+mc<Minecraft version>
    val n = count("HEAD")?.plus(BUILD_OFFSET)
    if (n == null) Triple("0+mc$mcVersion", "X0-dev", "X0-dev-mc$mcVersion")
    else Triple("$n+mc$mcVersion", "X$n", "X$n-mc$mcVersion")
}
version = modVersion
tasks.jar {
    archiveVersion = jarVersion
    from(root.resolve("third-party")) { into("META-INF/licenses") }
}
base.archivesName = "reimagined-arms"

tasks.processResources {
    val props = mapOf("mod_version" to version.toString(), "mod_display_version" to displayVersion)
    inputs.properties(props)
    filesMatching("META-INF/neoforge.mods.toml") { expand(props) }
}

repositories {
    mavenCentral()
}

val ntm = files(root.resolve(property("deps.ntm") as String))

// tools/: MixinCheck and JarDiff, run by the tasks below
val tools: SourceSet = sourceSets.create("tools") {
    java.setSrcDirs(listOf(root.resolve("tools")))
    java.include("*.java")
}

// src/dev: what only the dev runs have: the checks, stands, benches and the mob review (runCheck*, runReviewMobs, the
// client's stands), never in the jar. The dev runs have them as part of the mod (same module, so the same packages),
// through their own @Mod (CheckMod) and the client's port of checks (ClientChecks, Wiring); the jar has neither, so its
// port is the empty one
// core/src/editor: the arm editor's model, for its screen here and the tests
val dev: SourceSet = sourceSets.create("dev") {
    java.setSrcDirs(listOf(root.resolve("src/dev/java"), root.resolve("core/src/editor/java")))
    resources.setSrcDirs(listOf(root.resolve("src/dev/resources")))
}

dependencies {
    compileOnly(ntm)
    // XZ for Java (0BSD, third-party/xz.txt): the machines' bullet shapes in the jar (ShapePack), its jar inside the mod's
    jarJar(implementation("org.tukaani:xz:1.10")!!)
    compileOnly(files(root.resolve("libs/mods/crankshaft-neoforge-1.7.2+mc26.2.jar")))
    testImplementation(files(root.resolve("libs/mods/crankshaft-neoforge-1.7.2+mc26.2.jar")))
    // NTM loads as a mod in the dev runs (runDumpBlocks); the mod jar never contains it
    runtimeOnly(ntm)
    testImplementation(ntm)
    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    // LWJGL's own library for the tests that check against BufferBuilder (ModelDebugLineVerticesTest): the version
    // Minecraft 26.2 ships, for Linux, where the tests run (here and on CI)
    testRuntimeOnly("org.lwjgl:lwjgl:3.4.1:natives-linux")
    // MixinCheck shares its checks with the game's (acup.gunfeel.compat.MixinProbe)
    "toolsImplementation"(sourceSets.main.get().output)
    "toolsImplementation"("org.ow2.asm:asm-tree:9.10.1")
    "toolsImplementation"("org.ow2.asm:asm-util:9.10.1")
}

neoForge {
    enable {
        version = property("deps.neoforge") as String
        // no decompiling and recompiling Minecraft: the mod only compiles against it
        setDisableRecompilation(true)
    }

    mods {
        register(property("mod.id") as String) {
            sourceSet(sourceSets.main.get())
            sourceSet(dev)
        }
    }

    runs {
        register("client") {
            client()
            gameDirectory = root.resolve("run")
        }
        register("checkClient") {
            client()
            gameDirectory = root.resolve("run-client-check")
            // -ParmScreenSelfTest: the arm editor screen on five guns: every button, the layout, "what moves the hand" per frame
            systemProperty("ntmgunfeel.armScreenSelfTest",providers.gradleProperty("armScreenSelfTest").isPresent.toString())
            // -PfireTuneSelfTest (TEMPORARY, the owner's F10): the stream's tuning screen in a world (FireTuneCheck)
            systemProperty("ntmgunfeel.fireTuneSelfTest",providers.gradleProperty("fireTuneSelfTest").isPresent.toString())
            // -PeditorsSelfTest: the editors in the dev client (EditorsCheck): the O key, /gunfeel set|unset, F9 and F10
            systemProperty("ntmgunfeel.editorsSelfTest",providers.gradleProperty("editorsSelfTest").isPresent.toString())
            systemProperty("ntmgunfeel.weaponSwaySelfTest",providers.gradleProperty("weaponSwaySelfTest").isPresent.toString())
            // -PmachineGlass: windows of real NTM machines are glass (MachineGlassCheck) instead of the smoke check
            systemProperty("ntmgunfeel.machineGlassCheck",providers.gradleProperty("machineGlass").isPresent.toString())
            // -PfenceSeam: holes where two fences, walls, panes or bars meet lie on their pixels (FenceSeamCheck)
            systemProperty("ntmgunfeel.fenceSeamCheck",providers.gradleProperty("fenceSeam").isPresent.toString())
            // -PfenceAir: bullets through the empty part of fences, walls, panes and bars, by what they draw (FenceAirStand)
            systemProperty("ntmgunfeel.fenceAir",providers.gradleProperty("fenceAir").isPresent.toString())
            // -PwaterFx: the water effects counted per kind per shot on four pools, the surface audit, frames (WaterFxStand)
            systemProperty("ntmgunfeel.waterFx",providers.gradleProperty("waterFx").isPresent.toString())
            // -PglassBack[=fabulous]: glass seen through, and holes on its far side seen through it (GlassBackCheck)
            systemProperty("ntmgunfeel.glassBack",providers.gradleProperty("glassBack").map { it.ifBlank { "fancy" } }.orElse("").get())
            // -PspectatorStand: may a spectator use an NTM gun (SpectatorStand)
            systemProperty("ntmgunfeel.spectatorStand",providers.gradleProperty("spectatorStand").isPresent.toString())
            // -PstingerStand: the Stinger locks on a target in the air, fires, steers to it and hits it (StingerStand)
            systemProperty("ntmgunfeel.stingerStand",providers.gradleProperty("stingerStand").isPresent.toString())
            // -Pgl54CaseStand: the GL-54's spent case against the gun's ejection port, in first person and from the side (Gl54CaseStand)
            systemProperty("ntmgunfeel.gl54CaseStand",providers.gradleProperty("gl54CaseStand").isPresent.toString())
            // -PlevelLeakStand: two teams of AI mobs fight, the player leaves to the title screen, the world's levels must go
            // from memory (LevelLeakStand)
            systemProperty("ntmgunfeel.levelLeakStand",providers.gradleProperty("levelLeakStand").isPresent.toString())
            // -PhudShots: real frames of the corner HUD and the ammo menu into notes/gl54/hud-real (HudShots); the window is
            // 1920 x 1080; -PhudShotsGl54=<quads file>: that model's silhouette made with the mod's code
            systemProperty("ntmgunfeel.hudShots",providers.gradleProperty("hudShots").isPresent.toString())
            systemProperty("ntmgunfeel.hudShotsDir",providers.gradleProperty("hudShotsDir").orElse(root.resolve("notes/hud-shots").path).get())
            providers.gradleProperty("hudShotsGl54").orNull?.let { systemProperty("ntmgunfeel.hudShotsGl54",it) }
            // -PpressShots (with -PstandSize=1920x1080): the ammo press's selector and the magazine window in frames (PressScreenShots)
            systemProperty("ntmgunfeel.pressShots",providers.gradleProperty("pressShots").isPresent.toString())
            providers.gradleProperty("pressShotsDir").orNull?.let { systemProperty("ntmgunfeel.pressShotsDir",it) }
            // -PshockShots (with -PstandSize=1920x1080): the shock's discharges and vignette at the screen's edges in frames (ShockArcsShots)
            systemProperty("ntmgunfeel.shockShots",providers.gradleProperty("shockShots").isPresent.toString())
            providers.gradleProperty("shockShotsDir").orNull?.let { systemProperty("ntmgunfeel.shockShotsDir",it) }
            // -Pgl54Stand=<dir>: the GL-54 in the game in numbers and frames (Gl54Stand): poses at five view turns, the bolt,
            // the case, the grenade (damage by distance, glass, the dud, leaves)
            systemProperty("ntmgunfeel.gl54Stand",providers.gradleProperty("gl54Stand").isPresent.toString())
            providers.gradleProperty("gl54Stand").orNull?.let { systemProperty("ntmgunfeel.gl54StandDir",it) }
            // -Pgl54StandMag (with -Pgl54Stand=<dir>): only the magazines' plan: reloads with their ticks, the pour, a change of
            // kind, a mixed magazine, the HUD's frames (with the block and without), the wheel and the turned camera
            systemProperty("ntmgunfeel.gl54StandMag",providers.gradleProperty("gl54StandMag").isPresent.toString())
            // -PfragStand=<dir>: the GL-54's fragment grenades in numbers and frames (FragStand): hits and damage at the
            // cases of the design, the cover, armour, the incendiary's fire, the tracers' pixels
            systemProperty("ntmgunfeel.fragStand",providers.gradleProperty("fragStand").isPresent.toString())
            providers.gradleProperty("fragStand").orNull?.let { systemProperty("ntmgunfeel.fragStandDir",it) }
            // -PproneStand: lying down on the prone key, its spread, recoil and hits (ProneStand)
            systemProperty("ntmgunfeel.proneStand",providers.gradleProperty("proneStand").isPresent.toString())
            // -Pgl54ReflexStand=<dir> (with -PstandSize=1920x1080): the GL-54's reflex sight, range finder, fuse and laser in numbers
            // and frames (Gl54ReflexStand); -Pgl54ReflexSolve solves the aim pose from the probe, -Pgl54ReflexRelief=<units> sets the eye relief it aims for
            systemProperty("ntmgunfeel.gl54ReflexStand",providers.gradleProperty("gl54ReflexStand").isPresent.toString())
            providers.gradleProperty("gl54ReflexStand").orNull?.let { systemProperty("ntmgunfeel.gl54ReflexStandDir",it) }
            systemProperty("ntmgunfeel.gl54ReflexSolve",providers.gradleProperty("gl54ReflexSolve").isPresent.toString())
            providers.gradleProperty("gl54ReflexRelief").orNull?.let { systemProperty("ntmgunfeel.gl54ReflexRelief",it) }
            // -PsuppressionStand: suppression under fire, its sources, sounds, screen and flinch (SuppressionStand)
            systemProperty("ntmgunfeel.suppressionStand",providers.gradleProperty("suppressionStand").isPresent.toString())
            // -PshockStand: the 12 gauge shock shell, its window, spread, immunity, the AI bot and the HUD's glitch (ShockStand)
            systemProperty("ntmgunfeel.shockStand",providers.gradleProperty("shockStand").isPresent.toString())
            // -PgunWallStand: the gun at a wall: drawn back and the muzzle up by the wall's distance, three guns, a turned camera, a shot at the wall (GunWallStand)
            systemProperty("ntmgunfeel.gunWallStand",providers.gradleProperty("gunWallStand").isPresent.toString())
            // -PcrosshairStand: the dynamic crosshair: styles by class, gap from the spread, the kick, aiming, a frame (CrosshairStand)
            systemProperty("ntmgunfeel.crosshairStand",providers.gradleProperty("crosshairStand").isPresent.toString())
            // -PnewAmmoStand: the rubber slug, the Duplex rounds and the nuclear .50 in the game (NewAmmoStand)
            systemProperty("ntmgunfeel.newAmmoStand",providers.gradleProperty("newAmmoStand").isPresent.toString())
            // -PnewAmmoStand=short: the magazines, the bags and the nuclear .50 only (no rubber slug, no Duplex)
            systemProperty("ntmgunfeel.newAmmoStandMode",providers.gradleProperty("newAmmoStand").getOrElse(""))
            // -PbagStand=<dir>: the universal ammo bag, every gun with every round it takes, five guns played, frames (UniversalBagStand)
            providers.gradleProperty("bagStand").orNull?.let { systemProperty("ntmgunfeel.bagStand",it) }
            // -PgunHitStand: a player hit by an NTM gun, the tilt but no knockback by default (GunHitStand)
            systemProperty("ntmgunfeel.gunHitStand",providers.gradleProperty("gunHitStand").isPresent.toString())
            // -PmassStand: NTM 1.1.0's sealed brick, MASS and the hunter chopper's bullet as the player sees them (MassStand)
            systemProperty("ntmgunfeel.massStand",providers.gradleProperty("massStand").isPresent.toString())
            // -PpressHead: a press's head in the shape bullets meet, moving with the press (PressHeadCheck)
            systemProperty("ntmgunfeel.pressHead",providers.gradleProperty("pressHead").isPresent.toString())
            // -PproneFireStand: no shot while crawling, for a player and a mannequin (ProneFireStand)
            systemProperty("ntmgunfeel.proneFireStand",providers.gradleProperty("proneFireStand").isPresent.toString())
            // -PheldKeysStand: a gun key held as the player comes back to a gun (HeldKeysStand)
            systemProperty("ntmgunfeel.heldKeysStand",providers.gradleProperty("heldKeysStand").isPresent.toString())
            // -PshapesStand=<file>: every NTM machine taken in turn, the jar's table of their shapes written there (ShapesStand)
            systemProperty("ntmgunfeel.shapesStand",providers.gradleProperty("shapesStand").orElse("").get())
            // -PshapesFallback: a machine in the jar's table of shapes is met from there, one left out of it is taken in
            // the game and comes out as the table has it (ShapesFallbackCheck)
            systemProperty("ntmgunfeel.shapesFallback",providers.gradleProperty("shapesFallback").isPresent.toString())
            if(providers.gradleProperty("shapesFallback").isPresent) systemProperty("ntmgunfeel.shapesSkip","hbm:machine_chemical_factory")
            // -PshapesOnly=a,b: only the machines whose names hold one of these (the report alone is what is wanted)
            systemProperty("ntmgunfeel.shapesOnly",providers.gradleProperty("shapesOnly").orElse("").get())
            // -PshapesResume: a stand cut short goes on from <file>.parts, the machines kept there not taken again
            systemProperty("ntmgunfeel.shapesResume",providers.gradleProperty("shapesResume").isPresent.toString())
            // -PsmokeStand=<dir>: smoke clouds measured, frame times and screenshots there (SmokeCloudStand);
            // -PstandSize=1920x1080 the window, -PsmokeBackend=vulkan the renderer
            systemProperty("ntmgunfeel.smokeStand",providers.gradleProperty("smokeStand").orElse("").get())
            // -PholeFrames=<dir>: bullet holes' frames, the same each run, base against branch (HoleFrameStand); -PsmokeFabulous as there
            systemProperty("ntmgunfeel.holeFrames",providers.gradleProperty("holeFrames").orElse("").get())
            // -PsmokeFrames=<dir>: the smoke's frames, the same each run, base against branch (SmokeFrameStand); -PsmokeFabulous as there
            systemProperty("ntmgunfeel.smokeFrames",providers.gradleProperty("smokeFrames").orElse("").get())
            // -PcasingFrames=<dir>: NTM's casings' frames, the same each run, base against branch (CasingFrameStand); -PsmokeFabulous as there
            systemProperty("ntmgunfeel.casingFrames",providers.gradleProperty("casingFrames").orElse("").get())
            // -PchemStand=<dir>: NTM's phosgene creeper and chemical thrower, the clouds, the server's cost and the frames (ChemStand)
            systemProperty("ntmgunfeel.chemStand",providers.gradleProperty("chemStand").orElse("").get())
            // -PwpStand=<dir>: NTM's white phosphorus grenade, its hazes against the mod's white cloud: frames, the server's cost, packets (WpStand)
            systemProperty("ntmgunfeel.wpStand",providers.gradleProperty("wpStand").orElse("").get())
            // -PwpScenes=g40,arty10: only those scenes; -PwpRounds=1: once over (WpStand)
            systemProperty("ntmgunfeel.wpScenes",providers.gradleProperty("wpScenes").orElse("").get())
            systemProperty("ntmgunfeel.wpRounds",providers.gradleProperty("wpRounds").orElse("2").get())
            // -PparticleStand=<dir>: what particles cost a frame by source (NTM's grenades, phosphorus, flamethrower, chemical thrower,
            // rifles, C4, shell, Fat Mine), with them, without them and with their drawing off (ParticleStand);
            // -PparticleScenes=he1,wp3 only those, -PparticleRounds=1 once over
            systemProperty("ntmgunfeel.particleStand",providers.gradleProperty("particleStand").orElse("").get())
            systemProperty("ntmgunfeel.particleScenes",providers.gradleProperty("particleScenes").orElse("").get())
            systemProperty("ntmgunfeel.particleRounds",providers.gradleProperty("particleRounds").orElse("3").get())
            systemProperty("ntmgunfeel.particleHitch",providers.gradleProperty("particleHitch").isPresent.toString())
            // -PstandBase=x,y,z,yaw,pitch: the fire-base-* scenes round that place of the stand's world (-PstandWorld)
            systemProperty("ntmgunfeel.standBase",providers.gradleProperty("standBase").orElse("").get())
            // -PfireLooks=ntm,new+auto,new+own the fire scenes' variants (ParticleStand, VoxelFire: look[+light]);
            // -PfireLook=new|ntm|off / -PfireLight=auto|ldl|own|none NTM's fire's look and light outside the stand
            providers.gradleProperty("fireLooks").orNull?.let { systemProperty("ntmgunfeel.fireLooks", it) }
            // -PstandNoHide=true every frame drawn whole (FPS and 1% low as played); -PstandEyeBack=<blocks> the eye further back
            providers.gradleProperty("standNoHide").orNull?.let { systemProperty("ntmgunfeel.standNoHide", it) }
            providers.gradleProperty("standEyeBack").orNull?.let { systemProperty("ntmgunfeel.standEyeBack", it) }
            providers.gradleProperty("streamFrames").orNull?.let { systemProperty("ntmgunfeel.streamFrames", it) }
            providers.gradleProperty("streamFramesAt").orNull?.let { systemProperty("ntmgunfeel.streamFramesAt", it) }
            providers.gradleProperty("fireLook").orNull?.let { systemProperty("ntmgunfeel.fireLook", it) }
            providers.gradleProperty("fireLight").orNull?.let { systemProperty("ntmgunfeel.fireLight", it) }
            // -PminiNukeStand=<dir>: NTM's small nuclear blasts, its particles against the bombs' cloud (MiniNukeStand)
            systemProperty("ntmgunfeel.miniNukeStand",providers.gradleProperty("miniNukeStand").orElse("").get())
            // -PminiNukeScenes=mine,bmg50: only these scenes
            systemProperty("ntmgunfeel.miniNukeScenes",providers.gradleProperty("miniNukeScenes").orElse("").get())
            // -PgasStand=<dir>: the GL-54's gas grenades in numbers: HP, doses, filter, K, cell counts, the pit, the server's cost (GasStand)
            systemProperty("ntmgunfeel.gasStand",providers.gradleProperty("gasStand").orElse("").get())
            // -PgasStandVis (with -PgasStand): only the gases' looks, the scenarios are skipped
            systemProperty("ntmgunfeel.gasVisOnly",providers.gradleProperty("gasStandVis").isPresent.toString())
            // -PgasSoil (with -PgasStand): poisoned ground and the gas stirred by bullets and a blast (GasSoilStand)
            systemProperty("ntmgunfeel.gasSoil",providers.gradleProperty("gasSoil").isPresent.toString())
            // -PgunWeight (with -PgasStand): the heavy guns' slowing and their tooltips (GunWeightStand)
            systemProperty("ntmgunfeel.gunWeight",providers.gradleProperty("gunWeight").isPresent.toString())
            // -PtipLook (with -PgasStand): the whole tooltips of guns, armour and medicines, the balance's door open and at ntm (TipLook)
            providers.gradleProperty("tipLook").orNull?.let {
                systemProperty("ntmgunfeel.tipLook", "true")
                // the stand sets the balance's keys in its file (BalanceKeys.dev): for players they are fixed in the mod
                systemProperty("ntmgunfeel.balanceKeys", "true")
            }
            // -PlowAmmoStand=<dir>: the GL-54's LOW AMMO against the game's bars in every window and GUI scale (LowAmmoStand)
            providers.gradleProperty("lowAmmoStand").orNull?.let { systemProperty("ntmgunfeel.lowAmmoStand", it) }
            // -PscopeSmoke (with -PgasStand): a scoped gun aimed in and out with and without smoke about (ScopeSmokeStand)
            systemProperty("ntmgunfeel.scopeSmoke",providers.gradleProperty("scopeSmoke").isPresent.toString())
            // -Pframes=<dir>: FrameStand's pictures, the same scenes on every version (tools/frame_diff.py compares them);
            // -PframeScenes=<name,...>, -PframeRuns=<n>, -PframeFault=<key>=<value>,... (a setting changed on purpose)
            for (key in listOf("frames", "frameScenes", "frameRuns", "frameFault"))
                providers.gradleProperty(key).orNull?.let { systemProperty("ntmgunfeel.$key", it) }
            // -PsettingsStand=<dir>: the settings clicked in their screen, as a player's game has them (SettingsStand);
            // -PsettingsAgain: another start of the same folder, everything as it was left
            providers.gradleProperty("settingsStand").orNull?.let {
                systemProperty("ntmgunfeel.settingsStand", it)
                systemProperty("ntmgunfeel.playerSettings", "true")
                systemProperty("ntmgunfeel.settingsAgain", providers.gradleProperty("settingsAgain").isPresent.toString())
            }
            // -PsettingsJoin=<dir>: the server's settings from a player's game, on runCheckSettingsServer (SettingsJoinStand)
            providers.gradleProperty("settingsJoin").orNull?.let {
                systemProperty("ntmgunfeel.settingsJoin", it)
                systemProperty("ntmgunfeel.settingsServerAt", "localhost:" + providers.gradleProperty("serverPort").getOrElse("25652"))
                systemProperty("ntmgunfeel.playerSettings", "true")
            }
            // -PscopeJitter (with -PscopeSmoke): the frame rate jumping frame to frame and a thousand particles about
            systemProperty("ntmgunfeel.scopeJitter",providers.gradleProperty("scopeJitter").isPresent.toString())
            // -PscopeBots (with -PscopeSmoke): AI bots shooting at the player instead of smoke
            systemProperty("ntmgunfeel.scopeBots",providers.gradleProperty("scopeBots").isPresent.toString())
            // -PscopeOldFov (with -PscopeSmoke): the gun model's FOV with NTM's own (the last frame's) partial tick, to compare
            systemProperty("ntmgunfeel.scopeOldFov",providers.gradleProperty("scopeOldFov").isPresent.toString())
            // -PsmokePoses=sky,wall: only the poses whose names start with one of these
            systemProperty("ntmgunfeel.smokePoses",providers.gradleProperty("smokePoses").orElse("").get())
            // -PsmokeFabulous: the stand runs with improved transparency on (with NTM's Flywheel its OIT lays the translucent
            // things); -PsmokeFabulous=chain: and Flywheel's translucent terrain off for the run, so the vanilla transparency chain does
            systemProperty("ntmgunfeel.smokeFabulous",providers.gradleProperty("smokeFabulous").map { it.ifBlank { "true" } }.orElse("false").get())
            // the shapes stand keeps every machine's shapes it takes (with their faces, over a gigabyte)
            jvmArgument(if(providers.gradleProperty("shapesStand").isPresent) "-Xmx6G" else if(providers.gradleProperty("smokeStand").isPresent || providers.gradleProperty("chemStand").isPresent || providers.gradleProperty("wpStand").isPresent || providers.gradleProperty("particleStand").isPresent || providers.gradleProperty("miniNukeStand").isPresent || providers.gradleProperty("gasStand").isPresent || providers.gradleProperty("gl54Stand").isPresent || providers.gradleProperty("fragStand").isPresent || providers.gradleProperty("gl54ReflexStand").isPresent || providers.gradleProperty("waterFx").isPresent || providers.gradleProperty("hudShots").isPresent) "-Xmx3G" else "-Xmx2500M")
            // -PgcLog=<file>: the collector's pauses with their times, to set against a long frame
            providers.gradleProperty("gcLog").orNull?.let { jvmArgument("-Xlog:gc*:file=$it:uptime,time") }
            systemProperty("ntmgunfeel.checkClient", layout.buildDirectory.file("clientcheck/result.txt").get().asFile.path)
            val size = providers.gradleProperty("standSize").orElse(if(providers.gradleProperty("hudShots").isPresent || providers.gradleProperty("gl54StandMag").isPresent) "1920x1080" else "854x480").get().split("x")
            programArguments.addAll("--width", size[0], "--height", size[1])
            providers.gradleProperty("smokeBackend").orNull?.let { programArguments.addAll("--graphicsBackend", it) }
        }
        register("checkMobs") {
            client()
            gameDirectory = root.resolve("run-mob-check")
            jvmArgument("-Xmx2500M")
            systemProperty("ntmgunfeel.checkClient", layout.buildDirectory.file("mobcheck/result.txt").get().asFile.path)
            systemProperty("ntmgunfeel.checkMobs", "true")
            systemProperty("MC_DEBUG_ENABLED", "true")
            systemProperty("MC_DEBUG_PREFER_WAYLAND", "true")
            providers.gradleProperty("mobCases").orNull?.let { systemProperty("ntmgunfeel.mobCases", it) }
            providers.gradleProperty("mobHealth").orNull?.let { systemProperty("ntmgunfeel.mobHealth", it) }
            systemProperty("ntmgunfeel.contourShots",providers.gradleProperty("mobContourShots").isPresent.toString())
            systemProperty("ntmgunfeel.checkHeads",providers.gradleProperty("checkHeads").isPresent.toString())
            systemProperty("ntmgunfeel.checkLimbs",providers.gradleProperty("checkLimbs").isPresent.toString())
            // -PcheckHeadBindings: строки привязки головы и конечностей; -PdumpParts: части каждой позы в notes/head-labels/research
            systemProperty("ntmgunfeel.checkHeadBindings",providers.gradleProperty("checkHeadBindings").isPresent.toString())
            systemProperty("ntmgunfeel.checkTurn",providers.gradleProperty("checkTurn").isPresent.toString())
            systemProperty("ntmgunfeel.dumpParts",providers.gradleProperty("dumpParts").isPresent.toString())
            systemProperty("ntmgunfeel.checkExplosives",providers.gradleProperty("checkExplosives").isPresent.toString())
            // -PcheckNpcShots: пули турелей и NPC NTM по мобу и блокам против той же пули у игрока (NpcShotSmoke)
            systemProperty("ntmgunfeel.checkNpcShots",providers.gradleProperty("checkNpcShots").isPresent.toString())
            systemProperty("ntmgunfeel.checkAvatarLayers",providers.gradleProperty("checkAvatarLayers").isPresent.toString())
            if(providers.gradleProperty("selectionSelfTest").isPresent) {
                systemProperty("ntmgunfeel.mobReview","true")
                systemProperty("ntmgunfeel.limbLabels","true")
                systemProperty("ntmgunfeel.selectionSelfTest","true")
                systemProperty("ntmgunfeel.headLabelDir",root.resolve("notes/selection-self-test").path)
                systemProperty("ntmgunfeel.mobReviewDir",root.resolve("notes/selection-self-test/review").path)
            }
            programArguments.addAll("--width", if(providers.gradleProperty("mobContourShots").isPresent) "1708" else "854",
                    "--height", if(providers.gradleProperty("mobContourShots").isPresent) "960" else "480")
        }
        register("benchHoles") {
            client()
            val loaded=providers.gradleProperty("holeBenchLoaded").isPresent
            gameDirectory=root.resolve(if(loaded) "run-hole-bench-loaded" else "run-hole-bench")
            jvmArgument(if(loaded) "-Xmx6000M" else "-Xmx3000M")
            val label=providers.gradleProperty("holeBenchLabel").orElse("before").get()
            require(label.matches(Regex("[a-zA-Z0-9_-]+")))
            systemProperty("ntmgunfeel.checkClient",layout.buildDirectory.file("holebench/result.txt").get().asFile.path)
            systemProperty("ntmgunfeel.benchHoles","true")
            systemProperty("ntmgunfeel.holeBenchLegacy",providers.gradleProperty("holeBenchLegacy").isPresent.toString())
            systemProperty("ntmgunfeel.holeBenchFile",root.resolve("notes/hole-bench/$label.tsv").path)
            providers.gradleProperty("holeBenchSurfaces").orNull?.let { systemProperty("ntmgunfeel.holeBenchSurfaces",it) }
            providers.gradleProperty("holeBenchRepeats").orNull?.let { systemProperty("ntmgunfeel.holeBenchRepeats",it) }
            providers.gradleProperty("holeBenchShells").orNull?.let { systemProperty("ntmgunfeel.holeBenchShells",it) }
            providers.gradleProperty("holeBenchModes").orNull?.let { systemProperty("ntmgunfeel.holeBenchModes",it) }
            systemProperty("ntmgunfeel.holeBenchCheckMotion",providers.gradleProperty("holeBenchCheckMotion").isPresent.toString())
            systemProperty("ntmgunfeel.holeBenchLoaded",loaded.toString())
            systemProperty("ntmgunfeel.holeBenchRealism",providers.gradleProperty("holeBenchRealism").isPresent.toString())
            providers.gradleProperty("holeBenchOrigin").orNull?.let { systemProperty("ntmgunfeel.holeBenchOrigin",it) }
            systemProperty("MC_DEBUG_ENABLED","true")
            systemProperty("MC_DEBUG_PREFER_WAYLAND","true")
            jvmArgument("-XX:StartFlightRecording=filename=${root.resolve("notes/hole-bench/$label.jfr").path},settings=profile,dumponexit=true")
            programArguments.addAll("--width",if(loaded) "1920" else "1280","--height",if(loaded) "1080" else "800")
        }
        register("benchMobs") {
            client()
            gameDirectory = root.resolve("run-mob-bench")
            jvmArgument("-Xmx3000M")
            val label=providers.gradleProperty("mobBenchLabel").orElse("before").get()
            require(label.matches(Regex("[a-zA-Z0-9_-]+")))
            systemProperty("ntmgunfeel.checkClient",layout.buildDirectory.file("mobbench/result.txt").get().asFile.path)
            systemProperty("ntmgunfeel.benchMobs","true")
            systemProperty("ntmgunfeel.benchLegacy",providers.gradleProperty("mobBenchLegacy").isPresent.toString())
            providers.gradleProperty("mobBenchScenes").orNull?.let { systemProperty("ntmgunfeel.benchScenes",it) }
            // -PmobBenchLimit=<ms>[,<walking ms>]: fail a scene whose F3+B adds more than that over vanilla's F3+B;
            // -PcontourAge: count the contour points older than the last frame's model or -PcontourLag=<ms> (1/60 s)
            providers.gradleProperty("mobBenchLimit").orNull?.let { systemProperty("ntmgunfeel.benchLimit",it) }
            systemProperty("ntmgunfeel.contourAge",providers.gradleProperty("contourAge").isPresent.toString())
            providers.gradleProperty("contourLag").orNull?.let { systemProperty("ntmgunfeel.contourLag",it) }
            providers.gradleProperty("mobBenchFps").orNull?.let { systemProperty("ntmgunfeel.benchFps",it) }
            systemProperty("ntmgunfeel.benchFile",root.resolve("notes/mob-bench/$label.tsv").path)
            systemProperty("MC_DEBUG_ENABLED","true")
            systemProperty("MC_DEBUG_PREFER_WAYLAND","true")
            jvmArgument("-XX:StartFlightRecording=filename=${root.resolve("notes/mob-bench/$label.jfr").path},settings=profile,dumponexit=true")
            programArguments.addAll("--width","1280","--height","800")
        }
        // the AI mob animation stand (BotStand): the hitbox per pose, jumps on the game's frames, 100 agents' cost;
        // -PbotStandLabel=<name> writes notes/ai/bot-stand/<name>.tsv
        register("benchBots") {
            client()
            gameDirectory = root.resolve("run-bot-stand")
            jvmArgument("-Xmx3G")
            val label=providers.gradleProperty("botStandLabel").orElse("stand").get()
            require(label.matches(Regex("[a-zA-Z0-9_-]+")))
            systemProperty("ntmgunfeel.checkClient",layout.buildDirectory.file("botstand/result.txt").get().asFile.path)
            systemProperty("ntmgunfeel.botStand","true")
            systemProperty("ntmgunfeel.botStandFile",root.resolve("notes/ai/bot-stand/$label.tsv").path)
            // -PsuitBendStand: only the suits bent at the knee and the elbow (SuitBend) in every pose and 100 in a
            // suit; =cost: the 100 alone
            providers.gradleProperty("suitBendStand").orNull?.let { systemProperty("ntmgunfeel.suitBendStand",it.ifEmpty { "all" }) }
            // -PsuitHitsStand: the suits' hits on the bent limbs, each suit in each pose at four turns (SuitHitsStand),
            // the rays into notes/ai/bot-stand/<name>-hits.bin.gz
            systemProperty("ntmgunfeel.suitHitsStand",providers.gradleProperty("suitHitsStand").isPresent.toString())
            // -PbotHandStand: only the layer armour at the hands, the agent against the player (BotHandStand)
            if(providers.gradleProperty("botHandStand").isPresent) systemProperty("ntmgunfeel.botHandStand","true")
            // -PbotFeelStand: only how the body moves, frame by frame (BotFeelStand): <name>-feel.tsv, <name>-feel-ticks.tsv
            if(providers.gradleProperty("botFeelStand").isPresent) systemProperty("ntmgunfeel.botFeelStand","true")
            // -PbotStrafeStand[=shots]: only the steps aside, back and crouched in each of botStrafe's ways (BotStrafeStand):
            // <name>-feel.tsv, the shots over the frames held; shots: pictures into <name>-shots/
            providers.gradleProperty("botStrafeStand").orNull?.let { systemProperty("ntmgunfeel.botStrafeStand", it.ifEmpty { "all" }) }
            // -PbotGait=<n>: the feel stand's mobs play gait variant n (BotGaits.variant), not each its own (-1: the
            // mod's own clips)
            providers.gradleProperty("botGait").orNull?.let { systemProperty("ntmgunfeel.botGait", it) }
            // -PbotLowMoves=off: no moves from people down into the crouch and up out of it, the mod's own crouch
            // (BotAnimator.lowMoves), to set the two side by side
            providers.gradleProperty("botLowMoves").orNull?.let { systemProperty("ntmgunfeel.botLowMoves", it) }
            // -PsuitCostSuit=<name>: the cost's suit (BotStandHits.LOADOUTS' name, e.g. T51) instead of Steamsuit
            providers.gradleProperty("suitCostSuit").orNull?.let { systemProperty("ntmgunfeel.suitCostSuit", it) }
            // -PbotStandJfr: a flight recording of the run beside its table
            if(providers.gradleProperty("botStandJfr").isPresent) jvmArgument("-XX:StartFlightRecording=filename=${root.resolve("notes/ai/bot-stand/$label.jfr").path},settings=profile,dumponexit=true")
            providers.gradleProperty("mobBenchFps").orNull?.let { systemProperty("ntmgunfeel.benchFps",it) }
            systemProperty("MC_DEBUG_ENABLED","true")
            systemProperty("MC_DEBUG_PREFER_WAYLAND","true")
            programArguments.addAll("--width","1280","--height","800")
        }
        // the client's frame under fire (FireStand): -PfireStand=<cases ;-separated> -PfireStandLabel=<name>
        // [-PfireStandJfr]; notes/perf/fire-stand/<name>.tsv
        register("fireStand") {
            client()
            gameDirectory = root.resolve("run-fire-stand")
            jvmArgument("-Xmx3G")
            val label=providers.gradleProperty("fireStandLabel").orElse("stand").get()
            require(label.matches(Regex("[a-zA-Z0-9_-]+")))
            systemProperty("ntmgunfeel.checkClient",layout.buildDirectory.file("firestand/result.txt").get().asFile.path)
            systemProperty("ntmgunfeel.fireStand","true")
            systemProperty("ntmgunfeel.fireStandCases",providers.gradleProperty("fireStand").orElse("dns:32:fire").get())
            systemProperty("ntmgunfeel.fireStandFile",root.resolve("notes/perf/fire-stand/$label.tsv").path)
            // as the game runs for players: no GL validation of every pass (NeoForge's dev default), see FireStand.start
            systemProperty("neoforge.disableGlValidation","true")
            // -PfireStandJfc=<file.jfc>: the recording's settings instead of `profile`, stacks 256 deep
            if(providers.gradleProperty("fireStandJfr").isPresent) {
                jvmArgument("-XX:StartFlightRecording=filename=${root.resolve("notes/perf/fire-stand/$label.jfr").path},settings=${providers.gradleProperty("fireStandJfc").orElse("profile").get()},dumponexit=true")
                jvmArgument("-XX:FlightRecorderOptions=stackdepth=256")
            }
            systemProperty("MC_DEBUG_ENABLED","true")
            systemProperty("MC_DEBUG_PREFER_WAYLAND","true")
            programArguments.addAll("--width","1280","--height","800")
        }
        // the blast stand (BlastStand): NTM's blasts by the body's parts against NTM's own, and their cost;
        // -PblastStandLabel=<name> writes notes/blast-stand/<name>.tsv
        register("blastStand") {
            client()
            gameDirectory = root.resolve("run-blast-stand")
            jvmArgument("-Xmx3G")
            val label=providers.gradleProperty("blastStandLabel").orElse("stand").get()
            require(label.matches(Regex("[a-zA-Z0-9_-]+")))
            systemProperty("ntmgunfeel.checkClient",layout.buildDirectory.file("blaststand/result.txt").get().asFile.path)
            systemProperty("ntmgunfeel.blastStand","true")
            systemProperty("ntmgunfeel.blastStandFile",root.resolve("notes/blast-stand/$label.tsv").path)
            // -PblastStandBoxes=<file>: only the agent's boxes crouching and lying, for the mob AI
            providers.gradleProperty("blastStandBoxes").orNull?.let { systemProperty("ntmgunfeel.blastStandBoxes",it) }
            // -PblastStandHits=<file>: only a player's shots at a standing crowd of agents, hit or not on the server
            providers.gradleProperty("blastStandHits").orNull?.let { systemProperty("ntmgunfeel.blastStandHits",it) }
            // -PhonestStand=<file>: instead, an honest client's hits over a slow connection, refused or not (HonestStand)
            providers.gradleProperty("honestStand").orNull?.let { systemProperty("ntmgunfeel.honestStand",it) }
            // -PbodyStand=<file>: instead, a player's body as the server builds it against the one the game draws (BodyStand)
            providers.gradleProperty("bodyStand").orNull?.let { systemProperty("ntmgunfeel.bodyStand",it) }
            // -PskinStand=<file>: instead, what a shot at the outer layer of a skin counts as (SkinLayerStand)
            providers.gradleProperty("skinStand").orNull?.let { systemProperty("ntmgunfeel.skinStand",it) }
            // -PrubberStand=<folder>: instead, the rubber slug on a real client, with pictures (RubberStand)
            providers.gradleProperty("rubberStand").orNull?.let { systemProperty("ntmgunfeel.rubberStand",it) }
            // -PhonestOnly=<file> with a regex: only the phases whose "guard|wire|scene|lie" it finds
            providers.gradleProperty("honestOnly").orNull?.let { systemProperty("ntmgunfeel.honestOnly",it) }
            // -PhonestHead=<margin>[,<margin>...]: the phases with the guard once with each headMargin
            providers.gradleProperty("honestHead").orNull?.let { systemProperty("ntmgunfeel.honestHead",it) }
            // -PblastStandJfr=<file>: a flight recording of the run, for where the blasts' time goes
            providers.gradleProperty("blastStandJfr").orNull?.let { jvmArgument("-XX:StartFlightRecording=filename=$it,settings=profile,dumponexit=true") }
            systemProperty("MC_DEBUG_ENABLED","true")
            systemProperty("MC_DEBUG_PREFER_WAYLAND","true")
            programArguments.addAll("--width","1280","--height","800")
        }
        // the glass stand (GlassStand): NTM machines with clear pixels in rows, for the owner to say glass or empty;
        // -PglassStand=survey finds them and writes notes/glass-stand/list.tsv
        register("glassStand") {
            client()
            gameDirectory = root.resolve("run-glass-stand")
            jvmArgument("-Xmx3000M")
            systemProperty("ntmgunfeel.checkClient", layout.buildDirectory.file("glassstand/result.txt").get().asFile.path)
            systemProperty("ntmgunfeel.glassStand", providers.gradleProperty("glassStand").orNull ?: "stand")
            systemProperty("ntmgunfeel.glassStandDir", root.resolve("notes/glass-stand").path)
            systemProperty("ntmgunfeel.glassStandRules", root.resolve("src/main/resources/ntmgunfeel-machine-glass.txt").path)
            systemProperty("ntmgunfeel.glassStandCheck", providers.gradleProperty("glassStandCheck").isPresent.toString())
            programArguments.addAll("--width","1600","--height","900")
        }
        register("reviewMobs") {
            client()
            gameDirectory = root.resolve("run-mob-review")
            jvmArgument("-Xmx3000M")
            systemProperty("ntmgunfeel.checkClient", layout.buildDirectory.file("mobreview/result.txt").get().asFile.path)
            systemProperty("ntmgunfeel.checkMobs", "true")
            systemProperty("ntmgunfeel.mobReview", "true")
            val selfTest=providers.gradleProperty("mobReviewSelfTest").isPresent
            systemProperty("ntmgunfeel.headLabels",providers.gradleProperty("headLabels").isPresent.toString())
            systemProperty("ntmgunfeel.limbLabels",providers.gradleProperty("limbLabels").isPresent.toString())
            systemProperty("ntmgunfeel.headLabelSelfTest",providers.gradleProperty("headLabelSelfTest").isPresent.toString())
            systemProperty("ntmgunfeel.headCutSelfTest",providers.gradleProperty("headCutSelfTest").isPresent.toString())
            systemProperty("ntmgunfeel.headLabelDir",root.resolve(if(providers.gradleProperty("headLabelSelfTest").isPresent) "notes/head-labels/self-test" else if(providers.gradleProperty("limbLabels").isPresent) "notes/limb-labels" else "notes/head-labels").path)
            systemProperty("ntmgunfeel.mobReviewSelfTest", selfTest.toString())
            val sweep=providers.gradleProperty("mobRenderSweep").isPresent
            systemProperty("ntmgunfeel.mobRenderSweep",sweep.toString())
            systemProperty("ntmgunfeel.checkExtraBoxes",providers.gradleProperty("mobCheckExtraBoxes").isPresent.toString())
            systemProperty("ntmgunfeel.checkHeads",providers.gradleProperty("checkHeads").isPresent.toString())
            systemProperty("ntmgunfeel.checkHeadBindings",providers.gradleProperty("checkHeadBindings").isPresent.toString())
            systemProperty("ntmgunfeel.checkTurn",providers.gradleProperty("checkTurn").isPresent.toString())
            systemProperty("ntmgunfeel.mobBabiesOnly",providers.gradleProperty("mobBabiesOnly").isPresent.toString())
            providers.gradleProperty("mobNamespaces").orNull?.let { systemProperty("ntmgunfeel.mobNamespaces",it) }
            providers.gradleProperty("mobCases").orNull?.let { systemProperty("ntmgunfeel.mobCases",it) }
            providers.gradleProperty("mobStart").orNull?.let { systemProperty("ntmgunfeel.mobStart",it) }
            systemProperty("ntmgunfeel.mobReviewDir", root.resolve(if(sweep) "notes/external-mob-review/sweep" else if(selfTest) "notes/mob-review/self-test" else if(providers.gradleProperty("mobBabiesOnly").isPresent) "notes/mob-review/babies" else "notes/mob-review").path)
            systemProperty("MC_DEBUG_ENABLED", "true")
            systemProperty("MC_DEBUG_PREFER_WAYLAND", "true")
            programArguments.addAll("--width", "1280", "--height", "800")
        }
        // a dedicated server that writes what the game knows about every block (BlockDump) and stops before any
        // world: the facts the material tests run on. No client, no assets, no world generation.
        register("dumpBlocks") {
            server()
            gameDirectory = root.resolve("run-dump")
            programArgument("--nogui")
            jvmArgument("-Xmx1200M")
            systemProperty("ntmgunfeel.dumpBlocks", layout.buildDirectory.file("blockdump/blocks.tsv").get().asFile.path)
        }
        // a dedicated server that checks the server's settings for the players (SettingsCheck): it plays the server and a
        // player on another game's server, writes versions/26.2/build/settingscheck/result.txt and stops before any world
        register("checkSettings") {
            server()
            gameDirectory = root.resolve("run-check")
            programArgument("--nogui")
            jvmArgument("-Xmx1200M")
            systemProperty("ntmgunfeel.checkSettings", layout.buildDirectory.file("settingscheck/result.txt").get().asFile.path)
            // the stand sets the balance's keys in its file (BalanceKeys.dev): for players they are fixed in the mod
            systemProperty("ntmgunfeel.balanceKeys", "true")
        }
        // a dedicated server for a client of its own (runCheckClient -PsettingsJoin=<dir>, SettingsJoinStand): its settings
        // seen, clicked and forged from there (SettingsServerStand); it runs until the client says stop
        register("checkSettingsServer") {
            server()
            gameDirectory = root.resolve("run-settings")
            programArgument("--nogui")
            jvmArgument("-Xmx1600M")
            systemProperty("ntmgunfeel.settingsServer", providers.gradleProperty("settingsJoin").getOrElse(""))
            systemProperty("ntmgunfeel.playerSettings", "true")
        }
        // bullets on real blocks in a small flat world (BulletCheck)
        register("checkBullets") {
            server()
            gameDirectory = root.resolve("run-bullets")
            programArgument("--nogui")
            jvmArgument("-Xmx1200M")
            systemProperty("ntmgunfeel.checkBullets", layout.buildDirectory.file("bulletcheck/result.txt").get().asFile.path)
        }
        // the living spread in power armour (SpreadCheck): ./gradlew runCheckSpread -PnoAssets, the result is a tsv
        register("checkSpread") {
            server()
            gameDirectory = root.resolve("run-spread")
            programArgument("--nogui")
            jvmArgument("-Xmx1200M")
            systemProperty("ntmgunfeel.checkSpread", layout.buildDirectory.file("spreadcheck/result.tsv").get().asFile.path)
            // the stand sets the balance's keys in its file (BalanceKeys.dev): for players they are fixed in the mod
            systemProperty("ntmgunfeel.balanceKeys", "true")
            // -PstandSprint=false: the ticks in real time (by default /tick sprint: the same ticks, the clock not waited for)
            providers.gradleProperty("standSprint").orNull?.let { systemProperty("ntmgunfeel.standSprint", it) }
        }
        // the damage cap with NTM's real guns (DamageCapCheck): ./gradlew runCheckCap -PnoAssets
        register("checkCap") {
            server()
            gameDirectory = root.resolve("run-cap")
            programArgument("--nogui")
            jvmArgument("-Xmx1200M")
            systemProperty("ntmgunfeel.checkCap", layout.buildDirectory.file("capcheck/result.txt").get().asFile.path)
            // -PstandSprint=false: the ticks in real time (by default /tick sprint: the same ticks, the clock not waited for)
            providers.gradleProperty("standSprint").orNull?.let { systemProperty("ntmgunfeel.standSprint", it) }
        }
        // what every kind of hurt takes off a player, a tsv (HurtTableCheck): ./gradlew runCheckHurts -PnoAssets
        register("checkHurts") {
            server()
            gameDirectory = root.resolve("run-hurts")
            programArgument("--nogui")
            jvmArgument("-Xmx1200M")
            // -Pmelee: the blows between players in its place (MeleeCheck)
            if (providers.gradleProperty("melee").isPresent) systemProperty("ntmgunfeel.checkMelee", layout.buildDirectory.file("hurtscheck/melee.tsv").get().asFile.path)
            // -Pturrets: NTM's turrets, what they do and what they stand (TurretCheck)
            else if (providers.gradleProperty("turrets").isPresent) systemProperty("ntmgunfeel.checkTurrets", layout.buildDirectory.file("hurtscheck/turrets.tsv").get().asFile.path)
            else systemProperty("ntmgunfeel.checkHurts", layout.buildDirectory.file("hurtscheck/result.tsv").get().asFile.path)
            // the stand sets the balance's keys in its file (BalanceKeys.dev): for players they are fixed in the mod
            systemProperty("ntmgunfeel.balanceKeys", "true")
            // -PstandSprint=false: the ticks in real time (by default /tick sprint: the same ticks, the clock not waited for)
            providers.gradleProperty("standSprint").orNull?.let { systemProperty("ntmgunfeel.standSprint", it) }
        }
        // the one balance's mobs: their blows, their health, what gets through to them (MobCheck): ./gradlew runCheckMobBalance -PnoAssets
        register("checkMobBalance") {
            server()
            gameDirectory = root.resolve("run-mobbalance")
            programArgument("--nogui")
            jvmArgument("-Xmx1200M")
            systemProperty("ntmgunfeel.checkMobBalance", layout.buildDirectory.file("mobbalance/result.tsv").get().asFile.path)
        }
        // healing in a fight and out of it with NTM's real medicines (HealCheck): ./gradlew runCheckHeals -PnoAssets
        register("checkHeals") {
            server()
            gameDirectory = root.resolve("run-heals")
            programArgument("--nogui")
            jvmArgument("-Xmx1200M")
            systemProperty("ntmgunfeel.checkHeals", layout.buildDirectory.file("healscheck/result.tsv").get().asFile.path)
            systemProperty("ntmgunfeel.balanceKeys", "true")
            providers.gradleProperty("standSprint").orNull?.let { systemProperty("ntmgunfeel.standSprint", it) }
        }
        // the balance's armour with NTM's real guns (BalanceCheck): ./gradlew runCheckBalance -PnoAssets
        register("checkBalance") {
            server()
            gameDirectory = root.resolve("run-balance")
            programArgument("--nogui")
            jvmArgument("-Xmx1200M")
            systemProperty("ntmgunfeel.checkBalance", layout.buildDirectory.file("balancecheck/result.txt").get().asFile.path)
            // the stand sets the balance's keys in its file (BalanceKeys.dev): for players they are fixed in the mod
            systemProperty("ntmgunfeel.balanceKeys", "true")
            // -PstandSprint=false: the ticks in real time (by default /tick sprint: the same ticks, the clock not waited for)
            providers.gradleProperty("standSprint").orNull?.let { systemProperty("ntmgunfeel.standSprint", it) }
            // -PbalanceOnly=dns,1b: only these passes (BalanceCheck.only)
            providers.gradleProperty("balanceOnly").orNull?.let { systemProperty("ntmgunfeel.checkBalance.only", it) }
            // -PbalanceCells=<file>: the pass "mx", the model's cells (BalanceCheck.planMatrix)
            providers.gradleProperty("balanceCells").orNull?.let { systemProperty("ntmgunfeel.checkBalance.cells", it) }
            providers.gradleProperty("balanceCellHits").orNull?.let { systemProperty("ntmgunfeel.checkBalance.cellHits", "true") }
            // -PbalanceTeam=<file>: the pass "team", n shooters on one target (BalanceCheck.planTeam)
            providers.gradleProperty("balanceTeam").orNull?.let { systemProperty("ntmgunfeel.checkBalance.team", it) }
            // -PbalanceShare=<gun or gun.ammo,...>: the pass "ps" only for these (BalanceCheck.planShare)
            providers.gradleProperty("balanceShare").orNull?.let { systemProperty("ntmgunfeel.checkBalance.share", it) }
            providers.gradleProperty("balanceShareKeys").orNull?.let { systemProperty("ntmgunfeel.checkBalance.shareKeys", it) }
            providers.gradleProperty("balanceShareDist").orNull?.let { systemProperty("ntmgunfeel.checkBalance.shareDist", it) }
            // -PbalanceCellsHome=true: the pass mx at the role's working distance, aimed, the range rule on (Fable №2, stage 5)
            providers.gradleProperty("balanceCellsHome").orNull?.let { systemProperty("ntmgunfeel.checkBalance.cellsHome", it) }
            providers.gradleProperty("balanceCellsDist").orNull?.let { systemProperty("ntmgunfeel.checkBalance.cellsDist", it) }
            providers.gradleProperty("balanceCellsClicks").orNull?.let { systemProperty("ntmgunfeel.checkBalance.cellsClicks", it) }
            // -PbalanceTestLog=true: the server's test log on (each shot's spread), each pass marked in it
            providers.gradleProperty("balanceTestLog").orNull?.let { systemProperty("ntmgunfeel.checkBalance.testLog", it) }
            providers.gradleProperty("balanceShareCrouch").orNull?.let { systemProperty("ntmgunfeel.checkBalance.shareCrouch", it) }
            // -PbalanceShareShots=<n>: projectiles an aimed cell of the pass "ps" (from the hip half), in place of 200
            providers.gradleProperty("balanceShareShots").orNull?.let { systemProperty("ntmgunfeel.checkBalance.shareShots", it) }
            // -PbalanceFinal=true: the passes with the final scheme on (balance.final; by default off: they check X908's machine)
            providers.gradleProperty("balanceFinal").orNull?.let { systemProperty("ntmgunfeel.checkBalance.final", it) }
            // -PbalanceLanes=<n>: n pairs of shooter and target at once, the cases of a pass shared out (8; 1: one pair)
            providers.gradleProperty("balanceLanes").orNull?.let { systemProperty("ntmgunfeel.checkBalance.lanes", it) }
            // Fable №3: -PbalanceRangePairs=<gun:ammo:set,...>, -PbalanceRangeDist=<blocks,...>, -PbalanceRangeClicks=<n>,
            // -PbalanceRangeHip=true: the pass "rg" (and "rf") for these; -PbalanceTrenchPairs=<gun:ammo,...>: the pass "tb";
            // -PbalanceFights=<n>, -PbalanceFightLimit=<ticks>: the pass "rf", fights by distance
            providers.gradleProperty("balanceRangePairs").orNull?.let { systemProperty("ntmgunfeel.checkBalance.rangePairs", it) }
            providers.gradleProperty("balanceRangeDist").orNull?.let { systemProperty("ntmgunfeel.checkBalance.rangeDist", it) }
            providers.gradleProperty("balanceRangeClicks").orNull?.let { systemProperty("ntmgunfeel.checkBalance.rangeClicks", it) }
            providers.gradleProperty("balanceRangeHip").orNull?.let { systemProperty("ntmgunfeel.checkBalance.rangeHip", it) }
            providers.gradleProperty("balanceTrenchPairs").orNull?.let { systemProperty("ntmgunfeel.checkBalance.trenchPairs", it) }
            providers.gradleProperty("balanceFights").orNull?.let { systemProperty("ntmgunfeel.checkBalance.fights", it) }
            providers.gradleProperty("balanceFightLimit").orNull?.let { systemProperty("ntmgunfeel.checkBalance.fightLimit", it) }
            // -PbalanceAimAll=true: the pass "aim" over every gun of the scheme's pairs
            providers.gradleProperty("balanceAimAll").orNull?.let { systemProperty("ntmgunfeel.checkBalance.aimAll", it) }
        }
        // NTM's turrets and a flamethrower's fires on a player against the balance's tables (SchemeCheck), with the
        // players' settings: ./gradlew runCheckScheme -PnoAssets
        register("checkScheme") {
            server()
            gameDirectory = root.resolve("run-scheme")
            programArgument("--nogui")
            jvmArgument("-Xmx1200M")
            systemProperty("ntmgunfeel.checkScheme", layout.buildDirectory.file("schemecheck/result.txt").get().asFile.path)
            systemProperty("ntmgunfeel.checkScheme.tables", root.resolve("core/src/test/tables").path)
            // -PschemeMobs: the turrets on mobs alone, to compare with a run of NTM's own
            if (providers.gradleProperty("schemeMobs").isPresent) systemProperty("ntmgunfeel.checkScheme.mobs", "true")
            // -PschemePose: the turrets on a mob whose body is known, to compare likewise
            if (providers.gradleProperty("schemePose").isPresent) systemProperty("ntmgunfeel.checkScheme.pose", "true")
            // -PschemeLeft: the hits the balance leaves to NTM alone, to compare likewise
            if (providers.gradleProperty("schemeLeft").isPresent) systemProperty("ntmgunfeel.checkScheme.left", "true")
        }
        // turrets' and bots' hits on a player with the guard and without it, the player's client honest or not
        // (GuardShotsCheck): ./gradlew runCheckGuard -PnoAssets
        register("checkGuard") {
            server()
            gameDirectory = root.resolve("run-guard")
            programArgument("--nogui")
            jvmArgument("-Xmx1200M")
            systemProperty("ntmgunfeel.checkGuard", layout.buildDirectory.file("guardcheck/result.txt").get().asFile.path)
            // -PguardDrawn=<file>: the poses a client drew on BodyStand (<its file>.drawn)
            providers.gradleProperty("guardDrawn").orNull?.let { systemProperty("ntmgunfeel.guardDrawn",it) }
        }
        // the new gun mechanisms and their recipes (MechanismCheck): ./gradlew runCheckMechanisms -PnoAssets
        register("checkMechanisms") {
            server()
            gameDirectory = root.resolve("run-mechanisms")
            programArgument("--nogui")
            jvmArgument("-Xmx1200M")
            systemProperty("ntmgunfeel.checkMechanisms", layout.buildDirectory.file("mechanismcheck/result.txt").get().asFile.path)
            // the stand sets the balance's keys in its file (BalanceKeys.dev): for players they are fixed in the mod
            systemProperty("ntmgunfeel.balanceKeys", "true")
        }
        // bullets in water: a basin in a flat world (WaterCheck), the result is a tsv
        register("checkWater") {
            server()
            gameDirectory = root.resolve("run-water")
            programArgument("--nogui")
            jvmArgument("-Xmx1200M")
            systemProperty("ntmgunfeel.checkWater", layout.buildDirectory.file("watercheck/result.tsv").get().asFile.path)
        }
        // the explosives in water (ExplosiveCheck): ./gradlew runCheckBoom -PnoAssets
        register("checkBoom") {
            server()
            gameDirectory = root.resolve("run-boom")
            programArgument("--nogui")
            jvmArgument("-Xmx1200M")
            systemProperty("ntmgunfeel.checkBoom", layout.buildDirectory.file("boomcheck/result.tsv").get().asFile.path)
        }
        // the doors against smoke (DoorSmokeCheck): ./gradlew runCheckDoors -PnoAssets, the result is a tsv
        register("checkDoors") {
            server()
            gameDirectory = root.resolve("run-doors")
            programArgument("--nogui")
            jvmArgument("-Xmx1200M")
            systemProperty("ntmgunfeel.checkDoors", layout.buildDirectory.file("doorcheck/result.tsv").get().asFile.path)
        }
        // the craters of NTM's nukes against the mob AI's maps and the fire on blocks (CraterCheck):
        // ./gradlew runCheckCrater -PnoAssets
        register("checkCrater") {
            server()
            gameDirectory = root.resolve("run-crater")
            programArgument("--nogui")
            jvmArgument("-Xmx1600M")
            systemProperty("ntmgunfeel.checkCrater", layout.buildDirectory.file("cratercheck/result.txt").get().asFile.path)
        }
        // bullets at the sloping faces of NTM's machines (SlopeCheck): ./gradlew runCheckSlope -PnoAssets
        register("checkSlope") {
            server()
            gameDirectory = root.resolve("run-slope")
            programArgument("--nogui")
            jvmArgument("-Xmx1600M")
            systemProperty("ntmgunfeel.checkSlope", layout.buildDirectory.file("slopecheck/result.txt").get().asFile.path)
        }
        // the turrets' blasts on a mob (TurretBlastCheck): ./gradlew runCheckTurretBlast -PnoAssets
        register("checkTurretBlast") {
            server()
            gameDirectory = root.resolve("run-turretblast")
            programArgument("--nogui")
            jvmArgument("-Xmx1600M")
            systemProperty("ntmgunfeel.checkTurretBlast", layout.buildDirectory.file("turretblast/result.txt").get().asFile.path)
        }
        // the mob AI on real blocks (AiCheck: the tactical map, the senses): ./gradlew runCheckAi -PnoAssets
        register("checkAi") {
            server()
            gameDirectory = root.resolve("run-aicheck")
            programArgument("--nogui")
            jvmArgument("-Xmx1200M")
            systemProperty("ntmgunfeel.checkAi", layout.buildDirectory.file("aicheck/result.txt").get().asFile.path)
            // the stages run sped up (StandSprint, the game's /tick sprint); -PaiRealtime: at 20 ticks a second, as before
            if (providers.gradleProperty("aiRealtime").isPresent) systemProperty("ntmgunfeel.checkAiRealtime", "true")
            // -PaiStage=<name>: that stage of the check alone (AiCheck)
            providers.gradleProperty("aiStage").orNull?.let { systemProperty("ntmgunfeel.checkAiStage", it) }
            // -PaiCheckWarRounds=<n>: the war's rounds (AiCheckWar; 5 by default, one of each kind: the full check's short war)
            providers.gradleProperty("aiCheckWarRounds").orNull?.let { systemProperty("ntmgunfeel.checkAiWarRounds", it) }
            // -PaiCheckWarDump=<file>: the war's staff maps, ways and soldiers' places, for a look at them off the stand
            providers.gradleProperty("aiCheckWarDump").orNull?.let { systemProperty("ntmgunfeel.checkAiWarDump", it) }
            // -PaiCheckWarBare: the war's wood with no undergrowth (crowns over the head alone: a look standing goes under them)
            if (providers.gradleProperty("aiCheckWarBare").isPresent) systemProperty("ntmgunfeel.checkAiWarBare", "true")
            // -PaiCheckWarStill: the war's player never hides (the squads going round meet it: the pairs, C4)
            if (providers.gradleProperty("aiCheckWarStill").isPresent) systemProperty("ntmgunfeel.checkAiWarStill", "true")
            // -PaiCheckWarNear=N: the near rounds after the far one, C3 and C4 by turns (2 by default)
            providers.gradleProperty("aiCheckWarNear").orNull?.let { systemProperty("ntmgunfeel.checkAiWarNear", it) }
            // -PaiCheckWarPinned=N: the pinned rounds after the near ones, a squad kept under fire (C5; 2 by default)
            providers.gradleProperty("aiCheckWarPinned").orNull?.let { systemProperty("ntmgunfeel.checkAiWarPinned", it) }
            // -PaiWorld=<a world's folder> -PaiWorldAt=x,y,z,radius[,up]: that world (a copy) read as the AI reads it (AiCheckWorld)
            providers.gradleProperty("aiWorldAt").orNull?.let { systemProperty("ntmgunfeel.checkAiWorld", it) }
            // -PaiLeadLineOff: a shot's line kept clear of its own where they stand, from the eye (AiBots.leadLine), the stand's "before"
            if (providers.gradleProperty("aiLeadLineOff").isPresent) systemProperty("ntmgunfeel.aiLeadLineOff", "true")
            // -PaiLegs=<file>: the fighters' moves, tick by tick, for the legs' replay (AiLegsLog, BotLegsReplayTest)
            providers.gradleProperty("aiLegs").orNull?.let { systemProperty("ntmgunfeel.checkAiLegs", it) }
        }
        // a modpack author's bots: groups, sides, raids (AiPackCheck): ./gradlew runCheckPack -PnoAssets
        register("checkPack") {
            server()
            gameDirectory = root.resolve("run-pack")
            programArgument("--nogui")
            jvmArgument("-Xmx1600M")
            systemProperty("ntmgunfeel.checkAiPack", layout.buildDirectory.file("packcheck/result.txt").get().asFile.path)
            // -PpackSides=4,5,6b: of its later steps the fight of the two sides alone, for each of these
            providers.gradleProperty("packSides").orNull?.let { systemProperty("ntmgunfeel.checkAiPackSides", it) }
            // -PpackJumps=24[off]: no AI mob, the player's jumps alone and whether the chunks round it tick after
            providers.gradleProperty("packJumps").orNull?.let { systemProperty("ntmgunfeel.checkAiPackJumps", it) }
        }
        // the mob AI's server stand (acup.gunfeel.ai.bench.AiBench): MSPT of an arena with no player, empty and with
        // mobs, phase by phase. ./gradlew runBenchAi -PnoAssets [-PbenchAi=<tsv>] [-PbenchAiLithium] [-PbenchAiSim=<n>]
        // [-PbenchAiPhases=empty,fbi100] [-PbenchAiRounds=<n>] [-PserverPort=<25661..25670>]; the run's folder below
        register("benchAi") {
            server()
            gameDirectory = root.resolve("run-ai")
            programArgument("--nogui")
            jvmArgument("-Xmx3G")
            systemProperty("ntmgunfeel.benchAi", root.resolve(providers.gradleProperty("benchAi").orElse("run-ai/bench-ai.tsv").get()).path)
            systemProperty("ntmgunfeel.benchAiLithium", providers.gradleProperty("benchAiLithium").isPresent.toString())
            providers.gradleProperty("benchAiPhases").orNull?.let { systemProperty("ntmgunfeel.benchAiPhases", it) }
            providers.gradleProperty("benchAiRounds").orNull?.let { systemProperty("ntmgunfeel.benchAiRounds", it) }
            // -PbenchAiTerrainOff: no terrain layers (AiTerrain), the stand's "before"
            if (providers.gradleProperty("benchAiTerrainOff").isPresent) systemProperty("ntmgunfeel.aiTerrainOff", "true")
            // -PbenchAiFbiPath=count|ntm: the FBI agents' path counted (FbiPath.STAND), ntm: NTM's search every tick
            providers.gradleProperty("benchAiFbiPath").orNull?.let { systemProperty("ntmgunfeel.standFbiPath", it) }
            // -PbenchAiFbiPathAge=<ticks>: the most ticks an FBI agent's path is put back in (FbiPath.MAX_AGE)
            providers.gradleProperty("benchAiFbiPathAge").orNull?.let { systemProperty("ntmgunfeel.standFbiPathAge", it) }
        }
        // -Ptrace=<file> (relative to the run's folder) or -Ptrace=true: the run writes a trace (Trace.java) to compare
        // with tools/trace_diff.py; -PtraceScenario=<name>, -PtraceHex, -Pseed=<n> go with it
        configureEach {
            providers.gradleProperty("trace").orNull?.let { systemProperty("ntmgunfeel.trace", it) }
            providers.gradleProperty("traceScenario").orNull?.let { systemProperty("ntmgunfeel.traceScenario", it) }
            if (providers.gradleProperty("traceHex").isPresent) systemProperty("ntmgunfeel.traceHex", "true")
            // -PtraceParts: where the gun's parts are drawn, every frame (tools/hand_check.py)
            if (providers.gradleProperty("traceParts").isPresent) systemProperty("ntmgunfeel.traceParts", "true")
            providers.gradleProperty("seed").orNull?.let { systemProperty("ntmgunfeel.seed", it) }
            // -Pscenario=arms, hold, draws, ends, game (runCheckClient, with -Ptrace): TraceScenario plays the guns instead of the smoke check;
            // -PscenarioGuns=<id,...> or all
            providers.gradleProperty("scenario").orNull?.let { systemProperty("ntmgunfeel.scenario", it) }
            providers.gradleProperty("scenarioGuns").orNull?.let { systemProperty("ntmgunfeel.scenarioGuns", it) }
            providers.gradleProperty("scenarioSkin").orNull?.let { systemProperty("ntmgunfeel.scenarioSkin", it) }
            providers.gradleProperty("scenarioArmor").orNull?.let { systemProperty("ntmgunfeel.scenarioArmor", it) }
        }
    }
}

// core/: the code every version shares, compiled into the mod as it always was (the :core project builds it once
// more without Minecraft: core/build.gradle.kts)
sourceSets.main {
    java.srcDir(root.resolve("core/src/main/java"))
}

// src/ldlstub: LambDynamicLights' API as far as the fire's light uses it (FireLdlBehavior), compiled against only: never
// in the jar nor in the dev runs' mod (in the game LDL's own; FireLdl looks for LDL first)
val ldlStub: SourceSet = sourceSets.create("ldlStub") {
    java.setSrcDirs(listOf(root.resolve("src/ldlstub/java")))
    compileClasspath = configurations["compileClasspath"]
}
sourceSets.main {
    compileClasspath += ldlStub.output
}
dev.compileClasspath += sourceSets.main.get().output + sourceSets.main.get().compileClasspath
dev.runtimeClasspath += sourceSets.main.get().output + sourceSets.main.get().runtimeClasspath

// the tests see what the mod compiles against, the Minecraft client included; and core's contract tests
// (core/src/testFixtures: what every version's ports must do), which 26.2's tests extend with its own ports; the dev set (src/dev) is on its classpath too, for their own tests
sourceSets.test {
    java.srcDir(root.resolve("core/src/testFixtures/java"))
    compileClasspath += sourceSets.main.get().compileClasspath + dev.output
    runtimeClasspath += sourceSets.main.get().compileClasspath + dev.output
}

tasks.withType<JavaCompile>().configureEach {
    // javac's -g changes the code itself (constant locals are kept): only source and lines, as javac does by default
    options.release = 25
    options.encoding = "UTF-8"
    options.isDebug = true
    options.debugOptions.debugLevel = "source,lines"
    options.compilerArgs.addAll(listOf("-proc:none", "-nowarn"))
}

// test: every test but the slow ones (@Tag("slow")), on every build; slowTest: the slow ones only, before a merge into
// main. The two together run every test.
val slowTest = tasks.register<Test>("slowTest") {
    group = "verification"
    description = "Runs the tests too slow for every build (@Tag(\"slow\")): ./gradlew build slowTest runs every test."
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform { includeTags("slow") }
    shouldRunAfter(tasks.test)
}
tasks.test {
    useJUnitPlatform { excludeTags("slow") }
    // ReuseTomlTest reads who made each file from the repository root
    inputs.file(root.resolve("REUSE.toml")).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir(root.resolve("LICENSES")).withPathSensitivity(PathSensitivity.RELATIVE)
    // test JVMs side by side, up to 512 MB of heap, 650 MB a JVM all told: three while the machine keeps 5 GB free after
    // them, fewer when it would not (one without /proc/meminfo); -PtestForks=<n> sets it. Counted when the task starts:
    // the configuration cache keeps what was counted when configuring. core's test tasks leave room for these
    val forced = providers.gradleProperty("testForks").orNull?.toInt()
    doFirst {
        maxParallelForks = forced ?: run {
            val freeMb = runCatching {
                File("/proc/meminfo").readLines().first { it.startsWith("MemAvailable:") }.split(Regex("\\s+"))[1].toLong() / 1024
            }.getOrNull()
            if (freeMb == null) 1 else ((freeMb - 5 * 1024) / 650).toInt().coerceIn(1, 3)
        }
        logger.lifecycle("$path: $maxParallelForks test JVMs")
    }
    providers.gradleProperty("headDataset").orNull?.let {
        systemProperty("ntmgunfeel.headDataset",it)
        inputs.file(file(it).resolve("index.json"))
        inputs.dir(file(it).resolve("samples"))
        outputs.file(file(it).resolve("research/oracle.json"))
    }
}
tasks.withType<Test>().configureEach {
    // the tests read src/main/resources and src/test/pinned from the repository root
    workingDir = root
    // SmokeMarchBitTest's copy of SmokeRender's lines before the port (OldMarch.info) crashes the JDK 25's C2 when compiled
    // (LoadNode::can_split_through_phi_base, a JOML matrix get from a phi of two new ones; core's SmokeMarch writes it
    // otherwise; C2: notes/ports-base/bugs.md): keep the reference interpreted
    jvmArgs("-XX:CompileCommand=quiet", "-XX:CompileCommand=exclude,acup.gunfeel.smoke.client.SmokeMarchBitTest\$OldMarch::info")
    inputs.property("pinUpdate", providers.environmentVariable("PIN_UPDATE").orElse(""))
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

// The mixins against the classes they change (tools/MixinCheck.java): Mixin itself only reports a miss by crashing.
val unpackedJar = tasks.register<Sync>("unpackJar") {
    from(zipTree(tasks.jar.flatMap { it.archiveFile }))
    into(layout.buildDirectory.dir("mixincheck"))
}
val mixinCheck = tasks.register<JavaExec>("mixinCheck") {
    group = "verification"
    description = "Checks every mixin against the Minecraft, NeoForge and NTM classes it changes."
    dependsOn(unpackedJar)
    classpath = tools.runtimeClasspath
    mainClass = "MixinCheck"
    val game = sourceSets.main.get().compileClasspath
    val classes = unpackedJar.map { it.destinationDir.path }
    argumentProviders.add(CommandLineArgumentProvider {
        // Необязательная проверка адаптера к установленному Crankshaft и вложенному Vanillate.
        val crankshaft = root.resolve("libs/mods/crankshaft-neoforge-1.7.2+mc26.2.jar")
        val extra=providers.gradleProperty("compatCheckMods").orNull?.let { file(it).listFiles()?.toList() }.orEmpty()
        listOf(classes.get(), (game.files + listOf(crankshaft).filter { it.exists() } + extra)
            .filter { it.name.endsWith(".jar") }.joinToString(":"))
    })
}
tasks.check { dependsOn(mixinCheck) }

// the dump server needs the EULA accepted in its own folder
val checkRuns = mapOf("runDumpBlocks" to "run-dump", "runCheckSettings" to "run-check", "runCheckBullets" to "run-bullets", "runCheckWater" to "run-water", "runCheckBoom" to "run-boom", "runCheckDoors" to "run-doors", "runCheckCrater" to "run-crater", "runCheckSlope" to "run-slope", "runCheckTurretBlast" to "run-turretblast", "runCheckSpread" to "run-spread", "runCheckAi" to "run-aicheck", "runCheckCap" to "run-cap", "runCheckBalance" to "run-balance", "runCheckScheme" to "run-scheme", "runCheckGuard" to "run-guard", "runCheckSettingsServer" to "run-settings", "runCheckHurts" to "run-hurts", "runCheckMobBalance" to "run-mobbalance", "runCheckHeals" to "run-heals")
// Every stand server opens its port before it stops or makes its world, each on one of its own: 25565 is where the real
// servers are (one running there would leave the stand without a port, the stand would not start). -PserverPort=<n>
// sets another, 25565 included.
val checkPorts = mapOf("runCheckBullets" to 25640, "runCheckWater" to 25641, "runCheckBoom" to 25642, "runCheckDoors" to 25648, "runCheckCrater" to 25650, "runCheckSlope" to 25651, "runCheckTurretBlast" to 25677, "runCheckSettings" to 25643, "runDumpBlocks" to 25644, "runCheckSpread" to 25645, "runCheckAi" to 25662, "runCheckCap" to 25646, "runCheckBalance" to 25647, "runCheckScheme" to 25649, "runCheckGuard" to 25654, "runCheckSettingsServer" to 25652, "runCheckHurts" to 25656, "runCheckMobBalance" to 25681, "runCheckHeals" to 25671)
tasks.matching { it.name in checkRuns }.configureEach {
    val dir = root.resolve(checkRuns.getValue(name))
    val port = providers.gradleProperty("serverPort").orNull?.takeIf { it.isNotBlank() } ?: checkPorts.getValue(name).toString()
    doFirst {
        // the dump stops the server before any world: what a stopped run left of one would only break the next
        dir.resolve("world").deleteRecursively()
        dir.mkdirs()
        // the AI check on a world brought from elsewhere: a copy of it is the stand's world
        if (name == "runCheckAi") providers.gradleProperty("aiWorld").orNull?.let { file(it).copyRecursively(dir.resolve("world"), true) }
        dir.resolve("eula.txt").writeText("eula=true\n")
        val properties = dir.resolve("server.properties")
        // the smallest world that still has one: flat, two chunks around, nothing generated on it
        if (name == "runCheckBullets" || name == "runCheckWater" || name == "runCheckBoom" || name == "runCheckDoors" || name == "runCheckCrater" || name == "runCheckSlope" || name == "runCheckTurretBlast" || name == "runCheckSpread" || name == "runCheckAi" || name == "runCheckCap" || name == "runCheckBalance" || name == "runCheckScheme" || name == "runCheckGuard" || name == "runCheckHurts" || name == "runCheckMobBalance" || name == "runCheckHeals") properties.writeText(
            "level-type=minecraft\\:flat\ngenerate-structures=false\nview-distance=2\nsimulation-distance=2\n" +
            "spawn-protection=0\nonline-mode=false\nspawn-monsters=false\nspawn-animals=false\nmax-players=1\n" +
            "server-port=$port\n" +
            // no tick watchdog (max-tick-time 0 or less: none is made): a check runs whole in one tick (BulletCheck.run,
            // about a minute), and on a loaded machine the watchdog's minute cut it off (delta-201, delta-203)
            "max-tick-time=-1\n" +
            // these checks run on with nobody on the server: it must not pause
            (if (name == "runCheckDoors" || name == "runCheckCrater" || name == "runCheckSlope" || name == "runCheckTurretBlast" || name == "runCheckSpread" || name == "runCheckAi" || name == "runCheckCap" || name == "runCheckBalance" || name == "runCheckScheme" || name == "runCheckGuard" || name == "runCheckHurts" || name == "runCheckMobBalance" || name == "runCheckHeals") "pause-when-empty-seconds=0\n" else ""))
        // a player joins this one
        else if (name == "runCheckSettingsServer") properties.writeText(
            "level-type=minecraft\\:flat\ngenerate-structures=false\nview-distance=8\nsimulation-distance=8\ngamemode=creative\n" +
            "spawn-protection=0\nonline-mode=false\nspawn-monsters=false\nspawn-animals=false\nmax-players=2\n" +
            "server-port=$port\nmax-tick-time=-1\npause-when-empty-seconds=0\n")
        // the dump and the settings check make no world: only the port is set, the rest of the file left as the server wrote it
        else properties.writeText((if (properties.exists()) properties.readLines().filter { !it.startsWith("server-port=") && !it.startsWith("max-tick-time=") } else emptyList())
            .joinToString("") { it + "\n" } + "server-port=$port\nmax-tick-time=-1\n")
    }
}

// The bots' files (AiPackCheck): a fresh flat world wide enough for a raid to come from afar, the last run's files gone
tasks.matching { it.name == "runCheckPack" }.configureEach {
    val dir = root.resolve("run-pack")
    val port = providers.gradleProperty("serverPort").orNull?.takeIf { it.isNotBlank() } ?: "25655"
    doFirst {
        dir.resolve("world").deleteRecursively()
        dir.resolve("config/ntmgunfeel").deleteRecursively()
        dir.mkdirs()
        dir.resolve("eula.txt").writeText("eula=true\n")
        dir.resolve("server.properties").writeText("level-type=minecraft\\:flat\ngenerate-structures=false\nview-distance=8\nsimulation-distance=8\n" +
            "spawn-protection=0\nonline-mode=false\nspawn-monsters=false\nspawn-animals=false\nmax-players=2\nenable-command-block=true\n" +
            "server-port=$port\nmax-tick-time=-1\npause-when-empty-seconds=0\n")
    }
}

// The mob AI's stand: a fresh flat world every run (bedrock, 16 dirt, grass: an explosion digs thousands of blocks),
// no pause when empty (the server would stop ticking a minute after it started, with no player ever on it), the
// simulation distance of -PbenchAiSim (10, as on the owner's server; with no player it changes nothing on the
// arena, whose chunks are forced). The port is one of the mob AI's, 25661..25670. -PbenchAiLithium: the owner's
// server's Lithium, FerriteCore and ScalableLux in the run's mods, copied by reflink from ~/ntm-neo-server/mods
// (only read there); without it the run's mods are emptied.
tasks.matching { it.name == "runBenchAi" }.configureEach {
    val dir = root.resolve("run-ai")
    val port = providers.gradleProperty("serverPort").orNull?.takeIf { it.isNotBlank() } ?: "25661"
    val sim = providers.gradleProperty("benchAiSim").orElse("10").get()
    val lithium = providers.gradleProperty("benchAiLithium").isPresent
    val owner = File(System.getProperty("user.home")).resolve("ntm-neo-server/mods")
    timeout.set(Duration.ofMinutes(90))
    doFirst {
        require(port.toIntOrNull() in 25661..25670) { "the mob AI's stand runs on 25661..25670, not $port" }
        require(sim.toIntOrNull() in 2..32) { "simulation-distance 2..32, not $sim" }
        dir.resolve("world").deleteRecursively()
        dir.resolve("mods").deleteRecursively()
        dir.resolve("mods").mkdirs()
        dir.resolve("eula.txt").writeText("eula=true\n")
        val flat = """{"biome":"minecraft:plains","features":false,"lakes":false,"layers":[""" +
            """{"block":"minecraft:bedrock","height":1},{"block":"minecraft:dirt","height":16},""" +
            """{"block":"minecraft:grass_block","height":1}]}"""
        dir.resolve("server.properties").writeText(
            "level-type=minecraft\\:flat\ngenerator-settings=$flat\ngenerate-structures=false\nview-distance=10\n" +
            "simulation-distance=$sim\npause-when-empty-seconds=0\nspawn-protection=0\nonline-mode=false\n" +
            "spawn-monsters=false\nmax-players=1\nserver-port=$port\n")
        if (lithium) for (jar in listOf("lithium-neoforge-0.25.3+mc26.2.jar", "ferritecore-9.0.0-neoforge.jar",
                "ScalableLux-neoforge-0.3.0-alpha.0.16-all.jar")) {
            val from = owner.resolve(jar)
            require(from.isFile) { "no $from" }
            check(ProcessBuilder("cp", "--reflink=always", from.path, dir.resolve("mods/$jar").path).inheritIO().start().waitFor() == 0) {
                "cp --reflink=always $from failed"
            }
        }
    }
}

// Настоящий клиент использует только копию тестового мира и отдельную папку запуска.
tasks.matching { it.name in setOf("runCheckClient","runCheckMobs","runReviewMobs","runBenchMobs","runBenchHoles","runGlassStand","runBenchBots","runBlastStand","runFireStand") }.configureEach {
    val stand = name == "runGlassStand"
    val survey = stand && (providers.gradleProperty("glassStand").orNull == "survey" || providers.gradleProperty("glassStandCheck").isPresent)
    val review = name == "runReviewMobs" || (stand && !survey)
    val bench = name == "runBenchMobs"
    val bots = name == "runBenchBots" || name == "runFireStand"
    val fire = name == "runFireStand"
    val blast = name == "runBlastStand"
    val holes = name == "runBenchHoles"
    val smoke = name == "runCheckClient" && (providers.gradleProperty("smokeStand").isPresent || providers.gradleProperty("chemStand").isPresent || providers.gradleProperty("wpStand").isPresent || providers.gradleProperty("particleStand").isPresent || providers.gradleProperty("gasStand").isPresent)
    val mobs = name == "runCheckMobs" || review
    val selfTest = providers.gradleProperty("mobReviewSelfTest").isPresent || providers.gradleProperty("headLabelSelfTest").isPresent
    // a trace scenario on every gun (-Pscenario, -PscenarioGuns=all) plays for about half an hour; the shapes stand
    // (-PshapesStand) takes every machine in turn
    val scenario = providers.gradleProperty("scenario").isPresent || providers.gradleProperty("shapesStand").isPresent || providers.gradleProperty("fenceSeam").isPresent || providers.gradleProperty("fenceAir").isPresent
    timeout.set(if(providers.gradleProperty("particleStand").isPresent) Duration.ofMinutes(45) else if(survey) Duration.ofMinutes(40) else if(review && !selfTest) Duration.ofDays(1) else if((mobs && !selfTest) || scenario) Duration.ofHours(if(scenario) 2 else 1) else Duration.ofMinutes(if(blast && providers.gradleProperty("honestStand").isPresent) 60 else if(holes || bench || bots || blast || smoke) 30 else 8))
    val result = if(fire) "firestand/result.txt" else if(bots) "botstand/result.txt" else if(blast) "blaststand/result.txt" else if(stand) "glassstand/result.txt" else if(holes) "holebench/result.txt" else if(bench) "mobbench/result.txt" else if(review) "mobreview/result.txt" else if (mobs) "mobcheck/result.txt" else "clientcheck/result.txt"
    doFirst {
        if(holes || review || stand) {
            val runName=if(stand) "glassStand" else if(review) "reviewMobs" else "benchHoles"
            val vmArgs="@${layout.buildDirectory.file("moddev/${runName}RunVmArgs.txt").get().asFile.absolutePath}"
            val active=ProcessHandle.allProcesses().use { processes ->
                processes.filter { it.info().arguments().orElse(emptyArray()).contains(vmArgs) }.map { it.pid() }.toList()
            }
            check(active.isEmpty()) { "Прежний тестовый клиент ещё работает: PID $active. Второе окно не запускается." }
        }
        if(review && providers.gradleProperty("mobReviewSelfTest").isPresent) root.resolve("notes/mob-review/self-test").deleteRecursively()
        if(review && providers.gradleProperty("headLabelSelfTest").isPresent) root.resolve("notes/head-labels/self-test").deleteRecursively()
        val dir = root.resolve(if(fire) "run-fire-stand" else if(bots) "run-bot-stand" else if(blast) "run-blast-stand" else if(stand) "run-glass-stand" else if(holes) { if(providers.gradleProperty("holeBenchLoaded").isPresent) "run-hole-bench-loaded" else "run-hole-bench" } else if(bench) "run-mob-bench" else if(review) "run-mob-review" else if (mobs) "run-mob-check" else "run-client-check")
        if(holes) root.resolve("notes/hole-bench").mkdirs()
        // in the stand's nested kwin (notes/ports/vkwin.sh) MC_DEBUG_PREFER_WAYLAND has GLFW take its Wayland, and the
        // first mouse grab (wp_pointer_warp_v1) breaks the connection: the client closes in the first phase. The
        // stand's Xwayland works. Mob check too (bravo 11-21: runCheckMobs closed after the first case).
        if((holes || bench || bots || blast || (mobs && !review)) && System.getenv("XDG_RUNTIME_DIR")?.contains("/vkwin-home/")==true) (this as JavaExec).environment.remove("WAYLAND_DISPLAY")
        if(bench) root.resolve("notes/mob-bench").mkdirs()
        val source = root.resolve("run-bullets/world")
        require(source.resolve("level.dat").exists()) { "Сначала выполните runCheckBullets: нужен изолированный тестовый мир" }
        val world = dir.resolve("saves/gunfeel-smoke")
        if((review || holes || stand) && world.resolve("session.lock").exists()) {
            FileChannel.open(world.resolve("session.lock").toPath(),StandardOpenOption.WRITE).use { channel ->
                val lease=channel.tryLock()
                check(lease!=null) { "Тестовый мир уже открыт. Закройте прежний клиент перед новым запуском." }
                lease.release()
            }
        }
        if(!review || stand || !world.resolve("level.dat").exists()) {
            world.deleteRecursively()
            // -PstandWorld=<a player's world folder>: the stand in a copy of it (reflink: no room taken till it changes)
            val standWorld = providers.gradleProperty("standWorld").orNull?.let { file(it).canonicalFile }
            if(standWorld != null) {
                world.parentFile.mkdirs()
                check(ProcessBuilder("cp","--reflink=always","-a",standWorld.path,world.path).inheritIO().start().waitFor()==0)
            } else if(holes && providers.gradleProperty("holeBenchLoaded").isPresent) {
                val saved=file(providers.gradleProperty("holeBenchWorld").get()).canonicalFile
                world.parentFile.mkdirs()
                check(ProcessBuilder("cp","--reflink=always","-a",saved.path,world.path).inheritIO().start().waitFor()==0)
            } else source.copyRecursively(world, overwrite = true)
            world.resolve("session.lock").delete()
        }
        dir.resolve("mods").mkdirs()
        dir.resolve("config").mkdirs()
        dir.resolve("config/fml.toml").writeText("earlyWindowControl = false\n")
        // CrankShaft: the libs' one, or with -PstandInstance the player's own
        (providers.gradleProperty("standInstance").orNull?.let { file(it).canonicalFile.resolve("mods").listFiles()!!
                .firstOrNull { it.name.startsWith("crankshaft-") && it.name.endsWith(".jar") } }
            ?: root.resolve("libs/mods/crankshaft-neoforge-1.7.2+mc26.2.jar"))
            .copyTo(dir.resolve("mods/crankshaft.jar"), overwrite = true)
        // -PstandMods=<dir>: other mods' jars for the stand (Sodium, Iris), copied in (reflink) as stand-<name>; -PstandShader=<zip>:
        // an Iris shader pack, turned on. What a run before brought is taken out first
        dir.resolve("mods").listFiles()!!.filter { it.name.startsWith("stand-") }.forEach { it.delete() }
        val standMods = providers.gradleProperty("standMods").orNull?.let { file(it) }
        standMods?.listFiles().orEmpty().filter { it.name.endsWith(".jar") }.forEach {
            check(ProcessBuilder("cp", "--reflink=auto", "-f", it.path, dir.resolve("mods/stand-${it.name}").path).inheritIO().start().waitFor() == 0)
        }
        val standShader = providers.gradleProperty("standShader").orNull?.let { file(it) }
        require(standShader == null || standMods != null) { "-PstandShader needs -PstandMods with Iris in it" }
        if (standShader != null) {
            dir.resolve("shaderpacks").mkdirs()
            standShader.copyTo(dir.resolve("shaderpacks/${standShader.name}"), overwrite = true)
        }
        if (standMods != null) dir.resolve("config/iris.properties").writeText(
            if (standShader != null) "enableShaders=true\nshaderPack=${standShader.name}\n" else "enableShaders=false\n")
        // -PmobCpuGeometry: CrankShaft's backend off. With it on, CrankShaft lays glass and water over the frame itself under
        // improved transparency, and the game's transparency chain is not used (LevelRendererTransparencyMixin)
        dir.resolve("config/crankshaft-client.toml").writeText(
            "backend = \"${if(providers.gradleProperty("mobCpuGeometry").isPresent) "flywheel:off" else "DEFAULT"}\"\n")
        dir.resolve("options.txt").writeText("pauseOnLostFocus:false\nenableVsync:false\nguiScale:2\nrenderDistance:${if(stand || providers.gradleProperty("frames").isPresent) 10 else if(review || bench || smoke) 8 else 3}\nsimulationDistance:5\ninactivityFpsLimit:minimized\nmaxFps:${providers.gradleProperty("standMaxFps").orNull ?: if(stand && providers.gradleProperty("glassStandCheck").isPresent) 260 else 60}\n${if(stand || smoke) "tutorialStep:none\n" else ""}")
        // -PstandInstance=<a player's game folder>: its config folder and options.txt over the stand's, read only (its
        // Sodium, CrankShaft, LDL, Voxy, render distance, particles...); on top only what a stand needs: no pause, no
        // vsync, windowed, no 30 FPS for want of a hand on the keys (his "afk"), the early window off; its Iris shaders
        // only as -PstandShader says
        providers.gradleProperty("standInstance").orNull?.let { file(it).canonicalFile }?.let { original ->
            original.resolve("config").copyRecursively(dir.resolve("config"), overwrite = true)
            dir.resolve("config/fml.toml").writeText("earlyWindowControl = false\n")
            if (standShader != null) dir.resolve("config/iris.properties").writeText("enableShaders=true\nshaderPack=${standShader.name}\n")
            original.resolve("options.txt").copyTo(dir.resolve("options.txt"), overwrite = true)
            dir.resolve("options.txt").appendText("\npauseOnLostFocus:false\nenableVsync:false\nfullscreen:false\ntutorialStep:none\ninactivityFpsLimit:\"minimized\"\n" +
                    (if (providers.gradleProperty("frames").isPresent) "renderDistance:10\n" else ""))
        }
        if(holes && providers.gradleProperty("holeBenchLoaded").isPresent) {
            val original=file(providers.gradleProperty("holeBenchInstance").get()).canonicalFile
            original.resolve("config").copyRecursively(dir.resolve("config"),overwrite=true)
            dir.resolve("config/fml.toml").writeText("earlyWindowControl = false\n")
            original.resolve("mods").listFiles()!!.filter { it.name.endsWith(".jar") && !it.name.startsWith("ntm-next-")
                    && !it.name.startsWith("reimagined-arms-") && !it.name.startsWith("crankshaft-") }
                .forEach { it.copyTo(dir.resolve("mods/${it.name}"),overwrite=true) }
            original.resolve("options.txt").copyTo(dir.resolve("options.txt"),overwrite=true)
            dir.resolve("options.txt").appendText("\npauseOnLostFocus:false\nenableVsync:false\nrenderDistance:12\nmaxFps:260\n")
            val voxy=dir.resolve("config/voxy-config.json")
            voxy.writeText(voxy.readText().replace(Regex("\"section_render_distance\"\\s*:\\s*[0-9.]+"),"\"section_render_distance\": 16.0"))
        }
        layout.buildDirectory.file(result).get().asFile.delete()
    }
    doLast {
        val report = layout.buildDirectory.file(result).get().asFile
        check(review && !selfTest || report.exists() && report.readLines().lastOrNull() == "PASS клиентская проверка") {
            "Клиентская проверка не прошла: ${report.path}"
        }
    }
}

// NeoForm tools ask for Java 21 by default; the Java 25 the build runs on does as well (no second JDK on the Pi)
tasks.withType<net.neoforged.nfrtgradle.NeoFormRuntimeTask>().configureEach {
    javaExecutable = javaToolchains.launcherFor { languageVersion = JavaLanguageVersion.of(25) }
        .map { it.executablePath.asFile.absolutePath }
}

// -PnoAssets (the Pi): skip the game assets, hundreds of MB that only a client needs; the runs get an empty folder.
// runDumpBlocks is a dedicated server, so ./gradlew runDumpBlocks -PnoAssets is all it takes.
if (providers.gradleProperty("installedAssets").isPresent) {
    tasks.named<net.neoforged.nfrtgradle.DownloadAssets>("downloadAssets") {
        val props = assetPropertiesFile
        val installed = providers.gradleProperty("installedAssets")
        actions.clear()
        doLast {
            val dir = File(installed.get())
            require(dir.resolve("indexes/32.json").exists()) { "Нет индекса ресурсов Minecraft 26.2 (32.json)" }
            props.get().asFile.writeText("asset_index=32\nassets_root=" + dir.absolutePath.replace("\\", "/") + "\n")
        }
    }
} else if (providers.gradleProperty("noAssets").isPresent) {
    tasks.named<net.neoforged.nfrtgradle.DownloadAssets>("downloadAssets") {
        val props = assetPropertiesFile
        val empty = layout.buildDirectory.dir("no-assets")
        actions.clear()
        doLast {
            val dir = empty.get().asFile
            dir.resolve("indexes").mkdirs()
            dir.resolve("indexes/none.json").writeText("{\"objects\":{}}")
            props.get().asFile.writeText("asset_index=none\nassets_root=" + dir.absolutePath.replace("\\", "/") + "\n")
        }
    }
}

// ./gradlew jarDiff -Pbaseline=<jar>: does this build run the same as that one (tools/JarDiff.java)
tasks.register<JavaExec>("jarDiff") {
    group = "verification"
    description = "Compares the built jar with -Pbaseline=<jar>: class bytecode without debug info, other files byte for byte."
    dependsOn(tasks.jar)
    classpath = tools.runtimeClasspath
    mainClass = "JarDiff"
    val baseline = providers.gradleProperty("baseline")
    val jar = tasks.jar.flatMap { it.archiveFile }
    argumentProviders.add(CommandLineArgumentProvider { listOf(baseline.get(), jar.get().asFile.path) })
}
