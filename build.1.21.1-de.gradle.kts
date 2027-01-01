import java.time.Duration
import java.nio.file.FileSystems
import java.nio.file.Paths
import java.util.zip.ZipFile

// NTM Reimagined Arms for Minecraft 1.21.1 and NTM: Decentralized Edition, on NeoForge 21.1: the Stonecutter node
// 1.21.1-de (settings.gradle.kts), its own build script so that 26.2's (build.gradle.kts) stays as it is.
// - The shared src/main comes from Stonecutter (build/generated/stonecutter/main, the //? comments for 1.21.1 applied),
//   less the files the pending-<part>.txt here still list (not ported yet: off on 1.21.1, simply not built).
// - A file of 1.21.1's own goes under versions/1.21.1-de/src/main/ at the same path as the shared one it replaces
//   (Stonecutter leaves the shared one out); a file only 1.21.1 has goes there too.
// - core/src/main/java is built as on 26.2, at release 21 (CoreBoundaryTest: no //? in it).
// The plan and who owns which pending file: notes/ports/1.21.1-de-plan-2026-12-12.md.
plugins {
    id("net.neoforged.moddev")
}

val root: File = rootProject.projectDir
// ---- the version: counted from git as 26.2's is (build.gradle.kts), never set by hand ----
val BUILD_OFFSET = 82
val mcVersion = project.name // 1.21.1-de
fun git(vararg args: String): String? = runCatching {
    val out = providers.exec {
        commandLine("git", *args)
        workingDir = root
        isIgnoreExitValue = true
    }
    if (out.result.get().exitValue == 0) out.standardOutput.asText.get().trim() else null
}.getOrNull()
val n = git("rev-list", "--count", "HEAD")?.toIntOrNull()?.plus(BUILD_OFFSET)
// for the loader <N>+mc1.21.1-de; for players X<N>; the jar reimagined-arms-X<N>-mc1.21.1-de.jar
version = if (n == null) "0+mc$mcVersion" else "$n+mc$mcVersion"
val displayVersion = if (n == null) "X0-dev" else "X$n"
base.archivesName = "reimagined-arms"
tasks.jar {
    archiveVersion = if (n == null) "X0-dev-mc$mcVersion" else "X$n-mc$mcVersion"
    from(root.resolve("third-party")) { into("META-INF/licenses") }
}

tasks.processResources {
    // the folders of what pending-resources.txt leaves out stay out too
    includeEmptyDirs = false
    val props = mapOf("mod_version" to version.toString(), "mod_display_version" to displayVersion)
    inputs.properties(props)
    filesMatching("META-INF/neoforge.mods.toml") { expand(props) }
}

// 26.2's names that 1.21.1 has under others, turned in one place for all the shared src (the plan, §1), not by //? in
// each file: net.minecraft.resources.Identifier (IdentifierArgument too) is ResourceLocation; a sound's getIdentifier()
// is getLocation(); a ResourceKey's identifier() is location(); ClientPacketDistributor is PacketDistributor;
// the classes renamed or moved, and DE's backport of 26.2's (com.hbm.backport.*): versions/1.21.1-de/renames.txt. Only
// the shared src is turned, never back: the active version stays 26.2 (no stonecutterSwitch to 1.21.1). A part needing another one asks echo (this file is hers).
stonecutter {
    replacements {
        regex(true) { replace("(?<![A-Za-z0-9_])Identifier", "ResourceLocation", "(?<![A-Za-z0-9_])ResourceLocation", "Identifier") }
        regex(true) { replace("getIdentifier\\(\\)", "getLocation()", "getLocation\\(\\)", "getIdentifier()") }
        regex(true) { replace("\\.identifier\\(\\)", ".location()", "\\.location\\(\\)", ".identifier()") }
        // the client's packets to the server: PacketDistributor.sendToServer on 1.21.1, the same call
        regex(true) { replace("(?<![A-Za-z0-9_.])(?:net\\.neoforged\\.neoforge\\.client\\.network\\.)?ClientPacketDistributor(?![A-Za-z0-9_])", "net.neoforged.neoforge.network.PacketDistributor", "net\\.neoforged\\.neoforge\\.network\\.PacketDistributor", "ClientPacketDistributor") }
         // the classes of renames.txt: full names first, then the simple names that differ (a word, not a part of one)
        val lines = file("renames.txt").readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        fun pair(line: String) = line.removePrefix("= ").split(" -> ").let { (from, to) -> from to to }
        val (ntmLines, gameLines) = lines.partition { it.removePrefix("= ").startsWith("com.hbm.") }
        val renames = gameLines.map(::pair)
        for ((from, to) in renames) regex(true) {
            replace("(?<![A-Za-z0-9_.])" + Regex.escape(from) + "(?![A-Za-z0-9_])", to,
                "(?<![A-Za-z0-9_.])" + Regex.escape(to) + "(?![A-Za-z0-9_])", from)
        }
        for ((from, to) in renames) {
            val a = from.substringAfterLast('.')
            val b = to.substringAfterLast('.')
            if (a != b) regex(true) { replace("(?<![A-Za-z0-9_.])$a(?![A-Za-z0-9_])", b, "(?<![A-Za-z0-9_.])$b(?![A-Za-z0-9_])", a) }
        }
        // NTM's own classes: the full name in code and in strings (com.hbm.a.B, com/hbm/a/B of an @At; a nested one is
        // Outer.Inner in code and Outer$Inner in a string), then the simple name, not in quotes ("Magazine" is a mesh's
        // part) and not where the line says "= ". Stonecutter looks for all of them in the text as it was, the earlier
        // and longer match wins, so no name is turned twice. The name stands first and what may not be before it is
        // looked at after: Java then skips along the text (Boyer-Moore) and does not stop at every letter
        fun turn(a: String, b: String, before: String) = regex(true) {
            fun word(s: String) = Regex.escape(s).let { "$it(?<!$before$it)(?![A-Za-z0-9_])" }
            replace(word(a), b, word(b), a)
        }
        for (line in ntmLines) {
            val (from, to) = pair(line)
            turn(from.replace('.', '/'), to.replace('.', '/'), "[a-z0-9_./]")
            if ('$' in to) turn("\"" + from, "\"" + to, "[A-Za-z0-9_.]")
            turn(from.replace('$', '.'), to.replace('$', '.'), "[A-Za-z0-9_.]")
            val (a, b) = listOf(from, to).map { it.substringAfterLast('.').substringAfterLast('$') }
            if (a != b && !line.startsWith("= ")) turn(a, b, "[A-Za-z0-9_.\$/\"]")
        }
    }
}

// Java 21: what 1.21.1 runs on; the compiler of 21 also stops any newer JDK API in the shared code
java.toolchain.languageVersion = JavaLanguageVersion.of(21)
tasks.withType<JavaCompile>().configureEach {
    options.release = 21
    options.encoding = "UTF-8"
    options.isDebug = true
    options.debugOptions.debugLevel = "source,lines"
    options.compilerArgs.addAll(listOf("-proc:none", "-nowarn", "-Xmaxerrs", "10000"))
}

// ---- what of the shared src/main this node does not build yet ----
// (in a run { } so that the filters hold plain values, not the script: the configuration cache keeps them)
run {
    val ownJava: File = projectDir.resolve("src/main/java")
    val ownResources: File = projectDir.resolve("src/main/resources")
    val coreJava: File = root.resolve("core/src/main/java")
    // pending-<part>.txt: one path under src/main/java/acup/ntmarms/ a line (a tab and notes may follow), # comments
    // and not-ported.txt: the shared files 1.21.1 does not need, never built here
    val pendingJava: Set<String> = projectDir.listFiles { f -> f.name == "not-ported.txt" || f.name.startsWith("pending-") && f.name.endsWith(".txt") && f.name != "pending-resources.txt" }!!
        .flatMap { it.readLines() }
        .map { it.substringBefore('\t').trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") }
        .map { "acup/ntmarms/$it" }
        .toSet()
    // the shared data/ comes turned for 1.21.1 (data1211 below), never as Stonecutter copies it
    val turnedData: File = layout.buildDirectory.dir("generated/data-1211").get().asFile
    // pending-resources.txt: globs under src/main/resources/
    val pendingResources: List<String> = projectDir.resolve("pending-resources.txt").readLines()
        .map { it.substringBefore('\t').trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") }
    sourceSets.main {
        java {
            srcDir(coreJava)
            exclude { !it.isDirectory && !it.file.startsWith(ownJava) && !it.file.startsWith(coreJava) && it.relativePath.pathString in pendingJava }
        }
        resources {
            exclude { e ->
                !e.isDirectory && !e.file.startsWith(ownResources) && !e.file.startsWith(turnedData) &&
                    (e.relativePath.pathString.startsWith("data/") || pendingResources.any {
                        FileSystems.getDefault().getPathMatcher("glob:$it").matches(Paths.get(e.relativePath.pathString))
                    })
            }
        }
    }
}
// 26.2's item models (assets/ntmarms/items/*.json, which 1.21.1 does not read) as 1.21.1's: for each item a
// models/item/<item>.json when its own name holds no model (a parent: the model items/ names; a composite: its models'
// layers one after another, NeoForge's item_layers, as item/generated takes five). Tints are not turned: no item of the
// mod has them. An items/ file of another shape (hbm:gun) is left to its part. The node does not join DE as an addon
// (coordinator3 12-12: our sounds and tooltips stay 26.2's).
val itemModels = tasks.register("itemModels") {
    val assets = root.resolve("src/main/resources/assets/ntmarms")
    val out = layout.buildDirectory.dir("generated/item-models")
    inputs.dir(assets.resolve("items"))
    inputs.dir(assets.resolve("models/item"))
    outputs.dir(out)
    doLast {
        val dir = out.get().asFile
        dir.deleteRecursively()
        val models = dir.resolve("assets/ntmarms/models/item").apply { mkdirs() }
        fun json(f: File): Map<*, *> = groovy.json.JsonSlurper().parse(f) as Map<*, *>
        fun modelFile(id: String): File {
            require(id.startsWith("ntmarms:item/")) { "item model outside ntmarms:item/: $id" }
            return assets.resolve("models/item/${id.removePrefix("ntmarms:item/")}.json")
        }
        for (f in assets.resolve("items").listFiles()!!.filter { it.name.endsWith(".json") }.sortedBy { it.name }) {
            val item = f.name.removeSuffix(".json")
            val model = json(f)["model"] as Map<*, *>
            val own = assets.resolve("models/item/$item.json")
            when (model["type"]) {
                "minecraft:model" -> {
                    val id = model["model"] as String
                    check(model["tints"] == null) { "$item: tints are not turned" }
                    if (modelFile(id) == own) continue
                    check(!own.exists()) { "$item: models/item/$item.json is there and items/ names $id" }
                    models.resolve("$item.json").writeText(groovy.json.JsonOutput.prettyPrint(
                        groovy.json.JsonOutput.toJson(mapOf("parent" to id))) + "\n")
                }
                "minecraft:composite" -> {
                    check(!own.exists()) { "$item: models/item/$item.json is there and items/ is a composite" }
                    val layers = linkedMapOf<String, Any?>()
                    for (part in model["models"] as List<*>) {
                        part as Map<*, *>
                        check(part["type"] == "minecraft:model") { "$item: a composite of ${part["type"]}" }
                        val m = json(modelFile(part["model"] as String))
                        check(m["parent"] == "minecraft:item/generated") { "$item: ${part["model"]} is not item/generated" }
                        val tex = m["textures"] as Map<*, *>
                        val n = tex.keys.count { (it as String).startsWith("layer") }
                        check(part["tints"] == null) { "$item: tints are not turned" }
                        for (i in 0 until n) layers["layer${layers.size}"] = tex["layer$i"] ?: error("$item: ${part["model"]} has no layer$i")
                    }
                    models.resolve("$item.json").writeText(groovy.json.JsonOutput.prettyPrint(groovy.json.JsonOutput.toJson(
                        mapOf("parent" to "minecraft:item/generated", "loader" to "neoforge:item_layers", "textures" to layers))) + "\n")
                }
                else -> {} // hbm:gun and the like: its part
            }
        }
    }
}
sourceSets.main { resources.srcDir(itemModels) }

// 26.2's data (src/main/resources/data: the recipes, tags, the poisoned biome) as 1.21.1 and DE read it, turned here
// rather than kept twice. What differs: a custom ingredient's type is "type" on 1.21.1, "neoforge:ingredient_type" on
// 26.2; 26.2's components ingredient may ask for a component missing ("!hbm:fluid_content": {}, the empty gas tank),
// 1.21.1's cannot: it is no components at all and strict, as DE's own t51_plate has it; NTM's "a gun with nothing on
// it" (hbm:matchers) is the gun itself, DE's input_state below says the rest; a biome's colours are numbers,
// its sky in effects, not in 26.2's attributes, its fog and water fog said (vanilla's), carvers a map. Strings for
// items and tags, results by "id", the conditions, the tags: the same on both. Anything else of 26.2's it does not know
// (another attribute, a components ingredient both with and without components) fails the build, not the game.
// -PrecipeCheck on runServer reads every recipe of it by 1.21.1's codec (RecipeReadCheck).
val data1211 = tasks.register("data1211") {
    val src = root.resolve("src/main/resources/data")
    val out = layout.buildDirectory.dir("generated/data-1211")
    // DE's crafting takes an item with a changed component only where the recipe's input_state names it: the five guns
    // made of a gun (gun_uzi_akimbo...) would not take one that was fired or loaded. NTM's 26.2 has no such field, so
    // our recipes in DE's place (hbm/recipe, ntmarms/recipe/ntm) get DE's own
    val de = root.resolve(project.property("deps.ntm") as String)
    inputs.dir(src)
    inputs.files(de)
    outputs.dir(out)
    doLast {
        val dir = out.get().asFile
        dir.deleteRecursively()
        val deJar = ZipFile(de)
        fun inputState(rel: String, recipe: Any?): Any? {
            val name = Regex("(?:hbm/recipe|ntmarms/recipe/ntm)/([^/]+\\.json)").matchEntire(rel)?.groupValues?.get(1) ?: return recipe
            val entry = deJar.getEntry("data/hbm/recipe/$name") ?: return recipe
            val theirs = deJar.getInputStream(entry).use { groovy.json.JsonSlurper().parse(it) } as Map<*, *>
            // NTM's own recipe under our condition: DE's here, which may differ from 26.2's (the T-51 of a worn titanium part)
            if (rel.startsWith("ntmarms/")) return linkedMapOf("neoforge:conditions" to (recipe as Map<*, *>)["neoforge:conditions"]) + theirs
            // what a 26.2 recipe says of an ingredient's state (input_state) is NTM NEXT's rule: DE's own ingredient in its
            // place, whole parts alone for the T-51
            recipe as Map<*, *>
            val key = recipe["key"] as Map<*, *>
            val theirKey = theirs["key"] as Map<*, *>
            val next = (recipe["input_state"] as Map<*, *>?)?.keys ?: emptySet<Any?>()
            for (k in next) check(k in theirKey) { "$rel: DE's recipe has no $k, whose state ours keeps" }
            val ours = recipe - "input_state" + ("key" to key + next.associateWith { theirKey[it] })
            val state = theirs["input_state"] as Map<*, *>? ?: return if (next.isEmpty()) recipe else ours
            for (k in state.keys) check((ours["key"] as Map<*, *>)[k] == theirKey[k]) { "$rel: $k is not what DE's recipe has there, its input_state does not fit" }
            return ours + ("input_state" to state)
        }
        fun ingredients(where: String, o: Any?): Any? = when (o) {
            is Map<*, *> -> if (o["neoforge:ingredient_type"] == "hbm:matchers") {
                check((o["predicates"] as Map<*, *>).keys == setOf("hbm:unmodified_gun")) { "$where: a matchers ingredient DE has no counterpart for: ${o["predicates"]}" }
                o["base"]
            } else {
                val m = linkedMapOf<String, Any?>()
                for ((k, v) in o) {
                    k as String
                    if (k == "neoforge:ingredient_type") check(o["type"] == null) { "$where: an ingredient with both types" }
                    m[if (k == "neoforge:ingredient_type") "type" else k] = ingredients(where, v)
                }
                val components = m["components"]
                if (m["type"] == "neoforge:components" && components is Map<*, *>) {
                    val lacks = components.keys.count { (it as String).startsWith("!") }
                    if (lacks > 0) {
                        check(lacks == components.size) { "$where: a components ingredient with some components and without others: 1.21.1 cannot say it" }
                        m["components"] = emptyMap<String, Any?>()
                        m["strict"] = true
                    }
                }
                m
            }
            is List<*> -> o.map { ingredients(where, it) }
            else -> o
        }
        fun colour(where: String, v: Any?): Any? = when {
            v is String && v.startsWith("#") -> v.removePrefix("#").toInt(16)
            v is Number -> v
            else -> error("$where: a colour $v")
        }
        fun biome(where: String, b: Map<*, *>): Map<String, Any?> {
            val m = linkedMapOf<String, Any?>()
            for ((k, v) in b) m[k as String] = v
            val effects = linkedMapOf<String, Any?>()
            for ((k, v) in m["effects"] as Map<*, *>) effects[k as String] = if ((k as String).endsWith("_color")) colour(where, v) else v
            for ((k, v) in (m.remove("attributes") as Map<*, *>?) ?: emptyMap<Any?, Any?>()) when (k) {
                "minecraft:visual/sky_color" -> effects["sky_color"] = colour(where, v)
                else -> error("$where: the attribute $k, which 1.21.1's biome has no field for")
            }
            check("sky_color" in effects) { "$where: no sky colour" }
            effects.putIfAbsent("fog_color", 12638463)
            effects.putIfAbsent("water_fog_color", 329011)
            m["effects"] = effects
            val carvers = m["carvers"]
            if (carvers is List<*>) {
                check(carvers.isEmpty()) { "$where: carvers as a list" }
                m["carvers"] = emptyMap<String, Any?>()
            }
            return m
        }
        for (f in src.walkTopDown().filter { it.isFile }.sortedBy { it.path }) {
            val rel = f.relativeTo(src).invariantSeparatorsPath
            val target = dir.resolve("data/$rel")
            target.parentFile.mkdirs()
            if (!f.name.endsWith(".json")) {
                f.copyTo(target)
                continue
            }
            val json = groovy.json.JsonSlurper().parse(f)
            val turned = if (Regex("[^/]+/worldgen/biome/.+").matches(rel)) biome(rel, json as Map<*, *>) else inputState(rel, ingredients(rel, json))
            target.writeText(groovy.json.JsonOutput.prettyPrint(groovy.json.JsonOutput.toJson(turned)) + "\n")
        }
        deJar.close()
    }
}
sourceSets.main { resources.srcDir(data1211) }

// src/ldlstub: LambDynamicLights' API as far as the fire's light uses it (FireLdlBehavior), compiled against only: never
// in the jar nor in the dev runs' mod (in the game LDL's own; FireLdl looks for LDL first). As 26.2's (alpha 12-12)
val ldlStub: SourceSet = sourceSets.create("ldlStub") {
    java.setSrcDirs(listOf(root.resolve("src/ldlstub/java")))
    compileClasspath = configurations["compileClasspath"]
}
sourceSets.main {
    compileClasspath += ldlStub.output
}

// The mixins against the classes they change (tools/MixinCheck.java, 26.2's, with MixinProbe of this jar): with the DE
// the mod is built for a miss is an error here, not a system off in the game. A mixin built but listed by no
// config is an error, as on 26.2: never applied, and an accessor of it ends the game at the first cast (KeyMappingAccess,
// 12-12). A mixin of a file still in a pending list is not built, so not checked.
val tools: SourceSet = sourceSets.create("tools") {
    java.setSrcDirs(listOf(root.resolve("tools")))
    java.include("MixinCheck.java", "ResourceCheck.java")
}
dependencies {
    "toolsImplementation"(sourceSets.main.get().output)
    "toolsImplementation"("org.ow2.asm:asm-tree:9.10.1")
    "toolsImplementation"("org.ow2.asm:asm-util:9.10.1")
}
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
        listOf(classes.get(), game.files.filter { it.name.endsWith(".jar") }.joinToString(":"))
    })
}
tasks.check { dependsOn(mixinCheck) }

// What the code reads from the resources against the jar (tools/ResourceCheck.java): the node's pending-resources left
// out of the jar the smoke's and the shock's shaders its own SmokeRender and ShockHud read, and only a player's log said
// so (12-12). The ids, shaders, sound events and jar paths the classes name by constants; another namespace's (NTM's,
// Minecraft's) against their jars. A name put together at run time is listed, not checked.
val resourceCheck = tasks.register<JavaExec>("resourceCheck") {
    group = "verification"
    description = "Checks that every resource the mod's classes name by constants is in the jar (or NTM's, Minecraft's)."
    dependsOn(unpackedJar)
    classpath = tools.runtimeClasspath
    mainClass = "ResourceCheck"
    val game = sourceSets.main.get().compileClasspath
    val classes = unpackedJar.map { it.destinationDir.path }
    val allow = projectDir.resolve("resource-check-allow.txt")
    inputs.file(allow)
    argumentProviders.add(CommandLineArgumentProvider {
        listOf(classes.get(), game.files.filter { it.name.endsWith(".jar") }.joinToString(":"), allow.path)
    })
}
tasks.check { dependsOn(resourceCheck) }

// ---- src/dev on this node: the client's stands (runCheckClient), never in the jar ----
// Most of the shared src/dev is written for 26.2 alone, so a list says what is built here (the opposite of the pending
// lists): dev-files.txt, one path under src/dev/java/acup/ntmarms/ a line, # comments. The //? comments and renames
// work in them as in src/main (Stonecutter turns every source set). A file of the node's own goes under
// versions/1.21.1-de/src/dev/java, at the shared one's path when it replaces it, and needs no line.
val dev: SourceSet = sourceSets.create("dev") {
    val ownDev: File = projectDir.resolve("src/dev")
    val listed: Set<String> = projectDir.resolve("dev-files.txt").readLines()
        .map { it.substringBefore('\t').trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") }
        .map { "acup/ntmarms/$it" }
        .toSet()
    java.exclude { !it.isDirectory && !it.file.startsWith(ownDev) && it.relativePath.pathString !in listed }
    // gun-rounds.txt: NameCheck's list, one for both versions
    resources.exclude { !it.isDirectory && !it.file.startsWith(ownDev) && it.name != "gun-rounds.txt" }
}
dev.compileClasspath += sourceSets.main.get().output + sourceSets.main.get().compileClasspath
dev.runtimeClasspath += sourceSets.main.get().output + sourceSets.main.get().runtimeClasspath

// the node's own tests only (versions/1.21.1-de/src/test: the pending lists); 26.2's (src/test) need 26.2, core's run
// once (:core:test)
sourceSets.test {
    // and those that read the built classes of either version: ServerReachTest and its like, and the two of what the
    // mod takes from NTM (they stand on CompatTest, which is each version's own)
    val sharedCompat: File = root.resolve("src/test/java/acup/ntmarms/compat")
    java.setSrcDirs(listOf(projectDir.resolve("src/test/java"), root.resolve("src/test/java/acup/ntmarms/reach"), sharedCompat))
    java.exclude { !it.isDirectory && it.file.startsWith(sharedCompat) && it.name !in setOf("NtmApiTest.java", "ServerCompatTest.java") }
    resources.setSrcDirs(emptyList<File>())
}
tasks.test {
    useJUnitPlatform()
    systemProperty("ntmarms.root", root.path)
    // the data as the jar has it, against DE's own (GunStateRecipesTest)
    systemProperty("ntmarms.resources", sourceSets.main.get().output.resourcesDir!!.path)
    systemProperty("ntmarms.de", root.resolve(project.property("deps.ntm") as String).path)
    inputs.file(root.resolve("src/main/java/acup/ntmarms/NtmArms.java"))
    inputs.file(projectDir.resolve("src/main/java/acup/ntmarms/NtmArms.java"))
    inputs.file(root.resolve("src/main/java/acup/ntmarms/NtmArmsMod.java"))
    inputs.file(projectDir.resolve("src/main/java/acup/ntmarms/NtmArmsMod.java"))
    inputs.files(fileTree(projectDir) { include("pending-*.txt", "not-ported.txt", "renames.txt") })
}

repositories {
    mavenCentral()
}

// NTM: Decentralized Edition: its jar in libs/mods/ (stonecutter.properties.toml), and what it carries inside
// (META-INF/jarjar: Flywheel, Ponder...) on the compile classpath for the classes of DE that name them
val ntmJar: File = root.resolve(property("deps.ntm") as String)
val ntm = files(ntmJar)
// without DE's jar (GitHub's build of main, a tree whose libs/ lacks it) the node is skipped, 26.2 builds as before
if (!ntmJar.isFile) {
    logger.warn("1.21.1-de: no ${property("deps.ntm")}, the node is skipped")
    tasks.configureEach { enabled = false }
}
val deInside = tasks.register<Sync>("deInside") {
    from(zipTree(ntm.singleFile)) {
        include("META-INF/jarjar/*.jar")
        eachFile { path = name }
        includeEmptyDirs = false
    }
    into(layout.buildDirectory.dir("de-inside"))
}

dependencies {
    compileOnly(ntm)
    compileOnly(fileTree(layout.buildDirectory.dir("de-inside")).builtBy(deInside))
    // DE loads as a mod in the runs, its Flywheel from inside it; the mod jar never contains it
    runtimeOnly(ntm)
    // XZ for Java (0BSD, third-party/xz.txt): the machines' bullet shapes in the jar (ShapePack), its jar inside the mod's
    jarJar(implementation("org.tukaani:xz:1.10")!!)
    // JSpecify's @Nullable (core): 26.2 brings it with Minecraft, 1.21.1 does not
    compileOnly("org.jspecify:jspecify:1.0.0")
    // the tests may name DE's classes (UnitNormalsTest draws through its collector); they run with it by runtimeOnly above
    testCompileOnly(ntm)
    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    // the tests read the built classes (ClientClasses, ServerReachTest)
    testImplementation("org.ow2.asm:asm:9.10.1")
    testImplementation("org.ow2.asm:asm-tree:9.10.1")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

neoForge {
    enable {
        version = property("deps.neoforge") as String
        // no decompiling and recompiling Minecraft: the mod only compiles against it
        setDisableRecompilation(true)
    }
    // the node's tests may name Minecraft's and NeoForge's classes
    addModdingDependenciesTo(sourceSets.test.get())
    mods {
        register(property("mod.id") as String) {
            sourceSet(sourceSets.main.get())
            sourceSet(dev)
        }
    }
    runs {
        register("client") {
            client()
            gameDirectory = root.resolve("run-1.21.1-de")
            jvmArgument("-Xmx4G")
            // -PquickPlay=host:port: straight into that server (the first look at the node in a world, through vkwin)
            providers.gradleProperty("quickPlay").orNull?.let { programArgument("--quickPlayMultiplayer"); programArgument(it) }
            // -PquickWorld=<save>: straight into that world of run-1.21.1-de/saves (one process: lighter than a server and a client)
            providers.gradleProperty("quickWorld").orNull?.let { programArgument("--quickPlaySingleplayer"); programArgument(it) }
        }
        // the stands' client (ClientSmoke of versions/1.21.1-de/src/dev), its game folder apart from 26.2's: both may run at once
        register("checkClient") {
            client()
            gameDirectory = root.resolve("run-client-check-1.21.1-de")
            systemProperty("ntmarms.checkClient", layout.buildDirectory.file("clientcheck/result.txt").get().asFile.absolutePath)
            // the mod's own defaults, as 26.2's stands have them: nothing of a player's settings
            jvmArgument("-Xmx3G")
            programArgument("--width"); programArgument(providers.gradleProperty("standWidth").getOrElse("1280"))
            programArgument("--height"); programArgument(providers.gradleProperty("standHeight").getOrElse("720"))
            // the names 26.2's runs have them under (build.gradle.kts, configureEach): one command for both versions
            for (key in listOf("trace", "traceScenario", "seed", "scenario", "scenarioGuns", "scenarioSkin", "scenarioArmor"))
                providers.gradleProperty(key).orNull?.let { systemProperty("ntmarms.$key", it) }
            if (providers.gradleProperty("traceHex").isPresent) systemProperty("ntmarms.traceHex", "true")
            if (providers.gradleProperty("traceParts").isPresent) systemProperty("ntmarms.traceParts", "true")
            // -Pframes=<folder>: FrameStand's pictures; -PframeScenes=<name,...>, -PframeRuns=<n>, -PframeFault=<name>
            for (key in listOf("frames", "frameScenes", "frameRuns", "frameFault"))
                providers.gradleProperty(key).orNull?.let { systemProperty("ntmarms.$key", it) }
            // -Pgl54CaseStand: the GL-54's spent case against the gun's ejection port (Gl54CaseStand)
            if (providers.gradleProperty("gl54CaseStand").isPresent) systemProperty("ntmarms.gl54CaseStand", "true")
            // -PfragStand=<dir>: the GL-54's fragment grenades in numbers and frames (FragStand)
            systemProperty("ntmarms.fragStand", providers.gradleProperty("fragStand").isPresent.toString())
            providers.gradleProperty("fragStand").orNull?.let { systemProperty("ntmarms.fragStandDir", it) }
            // -PbagStand=<dir>: the universal ammo bag, every gun with every round it takes, five guns played, frames (UniversalBagStand)
            providers.gradleProperty("bagStand").orNull?.let { systemProperty("ntmarms.bagStand", it) }
            // -PstillItems=<dir>: no thing in the inventory or in JEI's list flickers (StillItemsStand); -PstillItemsPages=<n>: the first n pages alone
            for (key in listOf("stillItems", "stillItemsPages", "stillItemsFrames"))
                providers.gradleProperty(key).orNull?.let { systemProperty("ntmarms.$key", it) }
            // -PheldKeysStand: the aim key held on the way back to a gun (HeldKeysStand)
            if (providers.gradleProperty("heldKeysStand").isPresent) systemProperty("ntmarms.heldKeysStand", "true")
            // -PhonestStand=<file>: an honest client's hits over a slow connection, refused or not (HonestStand)
            providers.gradleProperty("honestStand").orNull?.let { systemProperty("ntmarms.honestStand", it) }
            // -PskinStand=<file>: what a shot at the outer layer of a skin counts as (SkinLayerStand)
            providers.gradleProperty("skinStand").orNull?.let { systemProperty("ntmarms.skinStand", it) }
            // -PwornStand=<file.tsv>: the hitbox of worn armour against what is drawn, and shots at its edge (WornHitStand)
            providers.gradleProperty("wornStand").orNull?.let { systemProperty("ntmarms.wornStand", it) }
            // -PrubberStand=<folder>: the rubber slug on a real client, with pictures (RubberStand)
            providers.gradleProperty("rubberStand").orNull?.let { systemProperty("ntmarms.rubberStand", it) }
            // -PsettingsStand=<dir>: the settings clicked in their screen, as a player's game has them (SettingsStand);
            // -PsettingsAgain: another start of the same folder, everything as it was left
            providers.gradleProperty("settingsStand").orNull?.let {
                systemProperty("ntmarms.settingsStand", it)
                systemProperty("ntmarms.playerSettings", "true")
                systemProperty("ntmarms.settingsAgain", providers.gradleProperty("settingsAgain").isPresent.toString())
            }
        }
        // bullets at the sloping faces of NTM's machines (SlopeCheck), as 26.2's runCheckSlope. Its folder takes eula.txt and
        // server.properties from who starts it
        register("checkSlope") {
            server()
            gameDirectory = root.resolve("run-slope-1.21.1-de")
            programArgument("--nogui")
            jvmArgument("-Xmx2G")
            systemProperty("ntmarms.checkSlope", layout.buildDirectory.file("slopecheck/result.txt").get().asFile.absolutePath)
        }
        // hits on mobs that go by this node's own files (MobHitsCheck); its folder's files as checkSlope's
        register("checkMobHits") {
            server()
            gameDirectory = root.resolve("run-mobhits-1.21.1-de")
            programArgument("--nogui")
            jvmArgument("-Xmx2G")
            systemProperty("ntmarms.checkMobHits", layout.buildDirectory.file("mobhits/result.txt").get().asFile.absolutePath)
        }
        // the turrets' blasts on a mob (TurretBlastCheck), as 26.2's runCheckTurretBlast; its folder's files as checkSlope's
        register("checkTurretBlast") {
            server()
            gameDirectory = root.resolve("run-turretblast-1.21.1-de")
            programArgument("--nogui")
            jvmArgument("-Xmx2G")
            systemProperty("ntmarms.checkTurretBlast", layout.buildDirectory.file("turretblast/result.txt").get().asFile.absolutePath)
        }
        register("server") {
            server()
            gameDirectory = root.resolve("run-1.21.1-de-server")
            programArgument("--nogui")
            // -PrecipeCheck: the server reads each recipe of the mod by 1.21.1's codec (those a condition leaves out
            // too), logs "recipe check: <n> read, <m> failed" with each failure, and stops (RecipeReadCheck)
            if (providers.gradleProperty("recipeCheck").isPresent) systemProperty("ntmarms.recipeCheck", "true")
            jvmArgument("-Xmx2G")
        }
        // a modpack author's bots (AiPackCheck), as 26.2's of that name: ./gradlew :1.21.1-de:runCheckPack
        register("checkPack") {
            server()
            gameDirectory = root.resolve("run-pack-1.21.1-de")
            programArgument("--nogui")
            jvmArgument("-Xmx1600M")
            systemProperty("ntmarms.checkAiPack", layout.buildDirectory.file("packcheck/result.txt").get().asFile.absolutePath)
            // -PpackSides, -PpackJumps: as 26.2's
            providers.gradleProperty("packSides").orNull?.let { systemProperty("ntmarms.checkAiPackSides", it) }
            providers.gradleProperty("packJumps").orNull?.let { systemProperty("ntmarms.checkAiPackJumps", it) }
        }
        // what every kind of hurt takes off a player, the sets under a shock, mines and grenades, the armour's wear
        // (HurtTableCheck, SuitCheck, BlastCheck, WearCheck), as 26.2's:
        // ./gradlew :1.21.1-de:runCheckHurts
        register("checkHurts") {
            server()
            gameDirectory = root.resolve("run-hurts-1.21.1-de")
            programArgument("--nogui")
            jvmArgument("-Xmx1600M")
            // -Pmelee: the blows between players in its place (MeleeCheck)
            if (providers.gradleProperty("melee").isPresent) systemProperty("ntmarms.checkMelee", layout.buildDirectory.file("hurtscheck/melee.tsv").get().asFile.absolutePath)
            // -Pturrets: NTM's turrets, what they do and what they stand (TurretCheck)
            else if (providers.gradleProperty("turrets").isPresent) systemProperty("ntmarms.checkTurrets", layout.buildDirectory.file("hurtscheck/turrets.tsv").get().asFile.absolutePath)
            else systemProperty("ntmarms.checkHurts", layout.buildDirectory.file("hurtscheck/result.tsv").get().asFile.absolutePath)
            systemProperty("ntmarms.balanceKeys", "true")
            providers.gradleProperty("standSprint").orNull?.let { systemProperty("ntmarms.standSprint", it) }
        }
        // the one balance's mobs (MobCheck), as 26.2's: ./gradlew :1.21.1-de:runCheckMobBalance
        register("checkMobBalance") {
            server()
            gameDirectory = root.resolve("run-mobbalance-1.21.1-de")
            programArgument("--nogui")
            jvmArgument("-Xmx1600M")
            systemProperty("ntmarms.checkMobBalance", layout.buildDirectory.file("mobbalance/result.tsv").get().asFile.absolutePath)
        }
        // turrets' and bots' hits on a player with the guard and without it (GuardShotsCheck), as 26.2's:
        // ./gradlew :1.21.1-de:runCheckGuard
        register("checkGuard") {
            server()
            gameDirectory = root.resolve("run-guard-1.21.1-de")
            programArgument("--nogui")
            jvmArgument("-Xmx1600M")
            systemProperty("ntmarms.checkGuard", layout.buildDirectory.file("guardcheck/result.txt").get().asFile.absolutePath)
            // -PguardDrawn=<file>: as 26.2's
            providers.gradleProperty("guardDrawn").orNull?.let { systemProperty("ntmarms.guardDrawn", it) }
        }
        // healing in a fight and out of it (HealCheck), as 26.2's: ./gradlew :1.21.1-de:runCheckHeals
        register("checkHeals") {
            server()
            gameDirectory = root.resolve("run-heals-1.21.1-de")
            programArgument("--nogui")
            jvmArgument("-Xmx1600M")
            systemProperty("ntmarms.checkHeals", layout.buildDirectory.file("healscheck/result.tsv").get().asFile.absolutePath)
            systemProperty("ntmarms.balanceKeys", "true")
            providers.gradleProperty("standSprint").orNull?.let { systemProperty("ntmarms.standSprint", it) }
        }
    }
}

tasks.matching { it.name == "runCheckPack" }.configureEach {
    val dir = root.resolve("run-pack-1.21.1-de")
    val port = providers.gradleProperty("serverPort").orNull?.takeIf { it.isNotBlank() } ?: "25652"
    doFirst {
        dir.resolve("world").deleteRecursively()
        dir.resolve("config/ntmarms").deleteRecursively()
        dir.mkdirs()
        dir.resolve("eula.txt").writeText("eula=true\n")
        dir.resolve("server.properties").writeText("level-type=minecraft\\:flat\ngenerate-structures=false\nview-distance=8\nsimulation-distance=8\n" +
            "spawn-protection=0\nonline-mode=false\nspawn-monsters=false\nspawn-animals=false\nmax-players=2\nenable-command-block=true\n" +
            "server-port=$port\nmax-tick-time=-1\n")
    }
}

tasks.matching { it.name == "runCheckHurts" || it.name == "runCheckHeals" || it.name == "runCheckMobBalance" || it.name == "runCheckGuard" }.configureEach {
    val (folder, own) = when (name) {
        "runCheckHeals" -> "run-heals-1.21.1-de" to "25672"
        "runCheckMobBalance" -> "run-mobbalance-1.21.1-de" to "25682"
        "runCheckGuard" -> "run-guard-1.21.1-de" to "25692"
        else -> "run-hurts-1.21.1-de" to "25653"
    }
    val dir = root.resolve(folder)
    val port = providers.gradleProperty("serverPort").orNull?.takeIf { it.isNotBlank() } ?: own
    doFirst {
        dir.resolve("world").deleteRecursively()
        dir.mkdirs()
        dir.resolve("eula.txt").writeText("eula=true\n")
        dir.resolve("server.properties").writeText("level-type=minecraft\\:flat\ngenerate-structures=false\nview-distance=2\nsimulation-distance=2\n" +
            "spawn-protection=0\nonline-mode=false\nspawn-monsters=false\nspawn-animals=false\nmax-players=1\nserver-port=$port\nmax-tick-time=-1\n")
    }
}

// FML 4 (1.21.1) puts no plain library of the classpath into the game's layer: the dev runs need XZ said (the jar has
// it inside, jarJar); ModDevGradle makes this configuration with neoForge { } above
dependencies {
    "additionalRuntimeClasspath"("org.tukaani:xz:1.10")
}

// The stands' client: a clean game folder but for its world, which ClientSmoke makes itself when there is none
tasks.matching { it.name == "runCheckClient" }.configureEach {
    val dir = root.resolve("run-client-check-1.21.1-de")
    val result = layout.buildDirectory.file("clientcheck/result.txt").get().asFile
    val fps = providers.gradleProperty("standMaxFps").getOrElse("60")
    timeout.set(Duration.ofHours(if (providers.gradleProperty("scenario").isPresent) 2 else 1))
    doFirst {
        dir.resolve("config").mkdirs()
        dir.resolve("config/fml.toml").writeText("earlyWindowControl = false\n")
        dir.resolve("options.txt").writeText("pauseOnLostFocus:false\nenableVsync:false\nguiScale:2\nrenderDistance:${if (providers.gradleProperty("frames").isPresent) 10 else 8}\n" +
            "simulationDistance:5\nmaxFps:$fps\ntutorialStep:none\nonboardAccessibility:false\nskipMultiplayerWarning:true\n")
        result.delete()
    }
    doLast {
        check(result.exists() && result.readLines().lastOrNull() == "PASS клиентская проверка") { "Клиентская проверка не прошла: ${result.path}" }
    }
}
