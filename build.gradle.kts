import java.time.Duration

// the one build script: stonecutter runs it once per node (versions/<node>/gradle.properties) and modstitch maps it
// onto fabric loom, neoforge moddevgradle or moddevgradle legacy (forge 1.20.1), whatever the node's platform is
plugins {
    id("dev.kikugie.stonecutter")
    id("dev.isxander.modstitch.base")
}

val mcVersion: String by project
fun prop(name: String): String? = findProperty(name)?.toString()?.takeIf { it.isNotBlank() }
val loader = when {
    modstitch.isLoom -> "fabric"
    modstitch.isModDevGradleLegacy -> "forge"
    else -> "neoforge"
}
val node = stonecutter.current.project // like 1.21.1-neoforge
val theModId = "cuelib"
base.archivesName = "cuelib"

// before the game starts sodium checks the graphics driver, rivatuner, the lwjgl version and so on, and stops on a
// windows dialog that waits for a click (loom's 1.20.1 dev game trips the lwjgl one: it gets a newer lwjgl than the
// real game). nobody's at the test runs to click, so they skip all five. players still get them
val sodiumChecks = listOf("899", "1486", "2048", "2561", "2637").map { "-Dsodium.checks.issue$it=false" }

val runDirs = mutableMapOf<String, File>()
// modstitch hands loom an absolute run folder, which loom then puts under the project folder (on windows). so it gets
// set again, relative, once modstitch is done
gradle.taskGraph.whenReady {
    if (!modstitch.isLoom) return@whenReady
    val runs = project.extensions.getByName("loom").withGroovyBuilder { getProperty("runs") } as NamedDomainObjectContainer<*>
    for ((name, dir) in runDirs) runs.findByName(name)?.withGroovyBuilder { "setRunDir"(dir.relativeTo(projectDir).path) }
}

modstitch {
    minecraftVersion = mcVersion
    javaVersion = if (stonecutter.eval(mcVersion, ">=26.1")) 25 else if (stonecutter.eval(mcVersion, ">=1.20.5")) 21 else 17
    parchment { prop("parchment.version")?.let { mappingsVersion = it } }
    metadata {
        modId = theModId
        modName = "CueLib"
        modVersion = "${prop("mod_version")}+$node"
        modGroup = "dev.spectronomy"
        modLicense = "MIT"
        modDescription = "Live scenes for Minecraft mods: build a set, mark seats and cameras, and put real players into the shot."
        replacementProperties.put("mod_author", "spectronomy")
        replacementProperties.put("mc_range", prop("meta.mc")!!)
        replacementProperties.put("loader_range", prop("meta.loader") ?: "")
        // forge 1.20.1 ignores a mod's resources without a pack.mcmeta
        replacementProperties.put("pack_format", if (stonecutter.eval(mcVersion, ">=1.21")) "34" else "15")
        // forge 1.20.1 runs on srg names, its mixins need the refmap
        replacementProperties.put("refmap", if (loader == "forge") " \"refmap\": \"$theModId.refmap.json\"," else "")
        // 1.21.11 has no DimensionType.timeOfDay any more, the sky reads the day time instead (LevelMixin)
        replacementProperties.put("version_client_mixins", when {
        stonecutter.eval(mcVersion, "<1.21.11") -> ", \"DimensionTypeMixin\""
        stonecutter.eval(mcVersion, ">=26.1") -> ", \"ClientClockManagerMixin\""
        else -> ""
    })
    }
    loom { prop("deps.fabric_loader")?.let { fabricLoaderVersion = it } }
    moddevgradle {
        prop("deps.neoforge")?.let { neoForgeVersion = it }
        prop("deps.forge")?.let { forgeVersion = it }
        defaultRuns()
    }
    mixin {
        addMixinsToModManifest = true
        configs.register(theModId)
    }
    // gradlew :<node>:runAutotest builds the example scene in a fresh world, plays it and saves screenshots
    // to run-autotest/<node>/screenshots (see DevAutotest)
    runs {
        register("autotest") {
            client()
            gameDirectory = layout.projectDirectory.dir(rootProject.file("run-autotest/$node").path)
            runDirs[name] = rootProject.file("run-autotest/$node")
            jvmArgs.add(providers.gradleProperty("cases").orElse("all").map { "-Dcuelib.autotest=$it" })
            jvmArgs.add("-XX:ErrorFile=" + rootProject.file("run-autotest/$node/hs_err_%p.log").path) // a native crash leaves its report here
            programArgs.addAll("--width", "1280", "--height", "720")
            if (loader == "fabric") programArgs.addAll("--username", "Dev")
            // fabric loader shows a swing window when mods don't fit together and waits for a click. headless it just
            // logs and exits. the game itself doesn't care, its Main switches headless on anyway
            if (loader == "fabric") jvmArgs.add("-Djava.awt.headless=true")
            jvmArgs.addAll(sodiumChecks)
        }
        // two players at once: runAutotestServer, runAutotestAlice and runAutotestBob, started side by side (three
        // gradle calls). DevServerTest drives it, screenshots land in run-autotest/<node>-alice and -bob
        val mpDir = rootProject.file("run-autotest/$node-mp").path
        register("autotestServer") {
            server()
            gameDirectory = layout.projectDirectory.dir(rootProject.file("run-autotest/$node-server").path)
            runDirs[name] = rootProject.file("run-autotest/$node-server")
            jvmArgs.addAll("-Dcuelib.autotest=server", "-Dcuelib.autotest.dir=$mpDir")
            programArgs.add("--nogui")
        }
        for (who in listOf("Alice", "Bob")) register("autotest$who") {
            client()
            gameDirectory = layout.projectDirectory.dir(rootProject.file("run-autotest/$node-${who.lowercase()}").path)
            runDirs[name] = rootProject.file("run-autotest/$node-${who.lowercase()}")
            jvmArgs.addAll("-Dcuelib.autotest=mp", "-Dcuelib.autotest.dir=$mpDir")
            jvmArgs.add("-XX:ErrorFile=" + rootProject.file("run-autotest/$node-${who.lowercase()}/hs_err_%p.log").path)
            programArgs.addAll("--username", who, "--width", "960", "--height", "540")
            if (loader == "fabric") jvmArgs.add("-Djava.awt.headless=true")
            jvmArgs.addAll(sodiumChecks)
        }
    }
}

// nobody sits at the test runs, so a game that hangs (neoforge's loader error window, a dialog waiting for a click) gets
// killed after this and the run fails. gradle kills the game itself on a timeout, not just the task. a normal run is 1-3 min
tasks.matching { it.name in setOf("runAutotest", "runAutotestServer", "runAutotestAlice", "runAutotestBob", "runAutotestProd") }.configureEach {
    timeout = Duration.ofMinutes(prop("testTimeout")?.toLong() ?: 10)
}

// gradlew :<node>:runAutotestProd, fabric up to 1.21.11: the same autotest, but on the finished remapped jar in a
// production game (mojang's jar, intermediary names, like a player's), so what we upload gets tested, remapping and all
if (loader == "fabric" && !stonecutter.eval(mcVersion, ">=26.1")) {
    dependencies { "productionRuntimeMods"("net.fabricmc.fabric-api:fabric-api:${prop("deps.fabric_api")}") }
    tasks.register<net.fabricmc.loom.task.prod.ClientProductionRunTask>("runAutotestProd") {
        val dir = rootProject.file("run-autotest/$node-prod")
        runDir = dir
        jvmArgs.addAll("-Dcuelib.autotest=all", "-Djava.awt.headless=true", "-XX:ErrorFile=" + dir.resolve("hs_err_%p.log").path)
        jvmArgs.addAll(sodiumChecks)
        // the dev launcher fills these in, a real game gets them from the launcher. any token works offline
        programArgs.addAll("--width", "1280", "--height", "720", "--username", "Dev", "--accessToken", "0", "--version", "cuelib-prod")
    }
}

// a fresh world and a clean step folder every time, offline so Alice and Bob can join without accounts
tasks.matching { it.name == "runAutotestServer" }.configureEach {
    val serverDir = rootProject.file("run-autotest/$node-server")
    val mpDir = rootProject.file("run-autotest/$node-mp")
    doFirst {
        serverDir.mkdirs()
        serverDir.resolve("world").deleteRecursively()
        serverDir.resolve("server.properties").writeText(
            "online-mode=false\nenforce-secure-profile=false\nspawn-protection=0\nserver-port=25599\nmotd=cuelib test\nview-distance=8\nwhite-list=false\n") // the whitelist is on by default from 26.x
        // the author accepted the minecraft eula for this local test server (fabric's server asks for it)
        serverDir.resolve("eula.txt").writeText("eula=true\n")
        mpDir.deleteRecursively()
        mpDir.mkdirs()
    }
}

// -Pcompat=true: the client test runs get the node's compat.mods (popular client mods, from modrinth) in their mods
// folder, to check we get along with them. without it the folder is emptied, so the normal runs stay vanilla.
// modstitch already adds the modrinth maven
val compat = prop("compat") == "true"
val compatMods = configurations.create("compatMods") { isTransitive = false }
val compatShaders = configurations.create("compatShaders") { isTransitive = false }
if (compat) {
    prop("compat.mods")?.split(",")?.forEach { dependencies.add(compatMods.name, "maven.modrinth:${it.trim()}") }
    prop("compat.shaderpack")?.let { dependencies.add(compatShaders.name, "maven.modrinth:$it@zip") }
}
for ((task, dir) in listOf("runAutotest" to node, "runAutotestAlice" to "$node-alice", "runAutotestBob" to "$node-bob")) {
    val gameDir = rootProject.file("run-autotest/$dir")
    val mods = tasks.register<Sync>("${task}Mods") {
        from(compatMods)
        into(gameDir.resolve("mods"))
    }
    val shaders = tasks.register<Sync>("${task}Shaders") {
        from(compatShaders)
        into(gameDir.resolve("shaderpacks"))
    }
    tasks.matching { it.name == task }.configureEach {
        dependsOn(mods, shaders)
        // with nothing to copy a sync is skipped (NO-SOURCE) and leaves the last run's files behind, so what isn't
        // wanted goes here. iris gets told to use the shader pack, or to stay off without one
        doFirst {
            val pack = compatShaders.files.firstOrNull()
            if (!compat) gameDir.resolve("mods").deleteRecursively()
            if (pack == null) gameDir.resolve("shaderpacks").deleteRecursively()
            gameDir.resolve("config").mkdirs()
            gameDir.resolve("config/iris.properties").writeText(
                if (pack != null) "enableShaders=true\nshaderPack=${pack.name}\n" else "enableShaders=false\n")
        }
        // from 1.21.11 neoforge's dev game wraps the gpu device in a checker, and iris casts it to the real one and
        // crashes. a real game has no checker, so the compat runs switch it off and the plain ones keep it
        if (loader == "neoforge" && stonecutter.eval(mcVersion, ">=1.21.11")) doFirst {
            val toml = gameDir.resolve("config/neoforge-client.toml")
            val key = Regex("(?m)^enableB3DValidationLayer\\s*=.*$")
            val line = "enableB3DValidationLayer = ${!compat}"
            val old = if (toml.exists()) toml.readText() else ""
            toml.parentFile.mkdirs()
            toml.writeText(if (key.containsMatchIn(old)) old.replace(key, line) else "$line\n$old")
        }
    }
}

stonecutter {
    constants {
        put("fabric", loader == "fabric")
        put("neoforge", loader == "neoforge")
        put("forge", loader == "forge")
    }
    // renames between versions. the code is written for 1.21.1, these turn it into the node's names (and back)
    replacements {
        // 1.20.1, the oldest: no payload classes yet (Network carries just enough of them), a few older names, and
        // structures in data/<ns>/structures/
        val old = !stonecutter.eval(mcVersion, ">=1.21")
        string(old) { replace("net.minecraft.network.codec.StreamCodec", "dev.spectronomy.cuelib.Network.StreamCodec") }
        string(old) { replace("net.minecraft.network.protocol.common.custom.CustomPacketPayload", "dev.spectronomy.cuelib.Network.CustomPacketPayload") }
        string(old) { replace("ResourceLocation.fromNamespaceAndPath(", "new ResourceLocation(") }
        string(old) { replace("hasRenderedAllSections()", "hasRenderedAllChunks()") }
        string(old) { replace("Blocks.SHORT_GRASS.defaultBlockState()", "Blocks.GRASS.defaultBlockState()") }
        string(old) { replace("Component.Serializer.fromJson(raw, registries)", "Component.Serializer.fromJson(raw)") }
        string(old) { replace("/structure/ in your mod", "/structures/ in your mod") }
        string(old) { replace("\"/structure/\" + id.getPath()", "\"/structures/\" + id.getPath()") }
        val v1212 = stonecutter.eval(mcVersion, ">=1.21.2")
        val v262 = stonecutter.eval(mcVersion, ">=26.2") // up here: some of the older ones change again on 26.2
        val v1214 = stonecutter.eval(mcVersion, ">=1.21.4")
        string(v1212 && !v262) { replace("EntityType.BLOCK_DISPLAY.create(level)", "EntityType.BLOCK_DISPLAY.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND)") }
        string(v1212 && !v262) { replace("EntityType.MARKER.create(level)", "EntityType.MARKER.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND)") }
        string(v1212) { replace("sound.getLocation()", "sound.location()") }
        string(v1212) { replace("BuiltInRegistries.ITEM.get(", "BuiltInRegistries.ITEM.getValue(") }
        string(v1212) { replace("dims.holders()", "dims.listElements()") }
        // the tab list order, and from 1.21.4 whether the hat layer shows
        string(v1212 && !v1214) { replace("GameType.SURVIVAL, null, null)", "GameType.SURVIVAL, null, 0, null)") }
        string(v1214) { replace("GameType.SURVIVAL, null, null)", "GameType.SURVIVAL, null, true, 0, null)") }
        val v1215 = stonecutter.eval(mcVersion, ">=1.21.5")
        string(v1215) { replace("seat.moveTo(", "seat.snapTo(") }
        string(v1215) { replace("getHeadPose().getX()", "getHeadPose().x()") }
        val v1216 = stonecutter.eval(mcVersion, ">=1.21.6")
        string(v1216) { replace("true, Blocks.STRUCTURE_VOID)", "true, java.util.List.of(Blocks.STRUCTURE_VOID))") }
        string(v1216 && !v262) { replace("mc.getMainRenderTarget(), msg -> {})", "mc.getMainRenderTarget(), 1, msg -> {})") } // 1: full size
        val v1219 = stonecutter.eval(mcVersion, ">=1.21.9")
        string(v1219) { replace("PlayerRenderState", "AvatarRenderState") }
        string(v1219) { replace("entity.player.PlayerRenderer;", "entity.player.AvatarRenderer;") }
        string(v1219) { replace("@Mixin(PlayerRenderer.class)", "@Mixin(AvatarRenderer.class)") }
        string(v1219) { replace("ReceivingLevelScreen", "LevelLoadingScreen") }
        string(v1219) { replace("getGameProfile().getName()", "getGameProfile().name()") }
        string(v1219) { replace("p.getProperties()", "p.properties()") }
        string(v1219) { replace("startRiding(m.seat, true)", "startRiding(m.seat, true, true)") }
        string(v1219) { replace(".getSharedSpawnPos()", ".getRespawnData().pos()") }
        val v12111 = stonecutter.eval(mcVersion, ">=1.21.11")
        // the same text as 1.20.1's "new ResourceLocation(" one above: without its own line here that one wins and the rename misses it
        string(v12111) { replace("ResourceLocation.fromNamespaceAndPath(", "Identifier.fromNamespaceAndPath(") }
        string(v12111) { replace("ResourceLocation", "Identifier") }
        string(v12111) { replace("net.minecraft.Util", "net.minecraft.util.Util") }
        string(v12111) { replace("net.minecraft.client.model.PlayerModel", "net.minecraft.client.model.player.PlayerModel") }
        for (k in listOf("STAGE", "key()", "dimension()")) string(v12111) { replace("$k.location()", "$k.identifier()") }
        string(v12111) { replace("current.getLocation()", "current.getIdentifier()") }
        string(v12111) { replace("canInteractWithBlock", "isWithinBlockInteractionRange") }
        string(v12111) { replace("canInteractWithEntity", "isWithinEntityInteractionRange") }
        val v261 = stonecutter.eval(mcVersion, ">=26.1")
        // the camera's getters lost their "get" (CameraMixin)
        for ((a, b) in listOf("Vec3 getPosition();" to "Vec3 position();", "float getYRot();" to "float yRot();", "float getXRot();" to "float xRot();",
                "CamPose.of(getPosition(), getYRot(), getXRot())" to "CamPose.of(position(), yRot(), xRot())"))
            string(v12111) { replace(a, b) }
        // permission levels became sets
        string(v12111) { replace("withPermission(2)", "withPermission(net.minecraft.server.permissions.LevelBasedPermissionSet.GAMEMASTER)") }
        string(v12111) { replace("withPermission(4)", "withPermission(net.minecraft.server.permissions.LevelBasedPermissionSet.OWNER)") }
        string(v12111) { replace("s -> s.hasPermission(2)", "Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)") }
        // 26.1: the gui is "extracted" now, and a few more renames
        string(v261) { replace("GuiGraphics", "GuiGraphicsExtractor") }
        string(v261) { replace("g.drawString(", "g.text(") }
        string(v261) { replace("g.drawCenteredString(", "g.centeredText(") }
        string(v261) { replace("public void renderBackground(", "public void extractBackground(") }
        string(v261) { replace("public void render(", "public void extractRenderState(") }
        string(v261) { replace("super.render(g,", "super.extractRenderState(g,") }
        string(v261) { replace(".getTags()", ".entityTags()") }
        string(v261) { replace("PayloadTypeRegistry.playS2C()", "PayloadTypeRegistry.clientboundPlay()") }
        string(v261) { replace("PayloadTypeRegistry.playC2S()", "PayloadTypeRegistry.serverboundPlay()") }
        string(v261) { replace("SavedDataType<>(\"cuelib\",", "SavedDataType<>(dev.spectronomy.cuelib.CueLib.id(\"stage\"),") }
        // 26.2: the hud is its own thing (gui.hud), screens and overlays belong to the gui, entity types moved out
        string(v262) { replace("mc.options.hideGui", "mc.gui.hud.isHidden()") }
        string(v262) { replace("mc.gui.getChat()", "mc.gui.hud.getChat()") }
        string(v262) { replace("mc.gui.getGuiTicks()", "mc.gui.hud.getGuiTicks()") }
        string(v262) { replace("Minecraft.renderNames()", "!mc.gui.hud.isHidden()") }
        string(v262) { replace("mc.screen", "mc.gui.screen()") }
        string(v262) { replace("mc.setScreen(", "mc.gui.setScreen(") }
        string(v262) { replace("mc.getOverlay()", "mc.gui.overlay()") }
        string(v262) { replace("mc.getMainRenderTarget(), msg -> {})", "mc.gameRenderer.mainRenderTarget(), 1, msg -> {})") }
        string(v262) { replace("EntityType.BLOCK_DISPLAY.create(level)", "net.minecraft.world.entity.EntityTypes.BLOCK_DISPLAY.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND)") }
        string(v262) { replace("EntityType.MARKER.create(level)", "net.minecraft.world.entity.EntityTypes.MARKER.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND)") }
        string(v262) { replace("EntityType.PLAYER,", "net.minecraft.world.entity.EntityTypes.PLAYER,") }
        // 26.3: a pose stack rotates (by receiver, ".rotate(" is joml's too), and the structure manager got its full name
        val v263 = stonecutter.eval(mcVersion, ">=26.3")
        string(v263) { replace("pose.mulPose(", "pose.rotate(") }
        string(v263) { replace("getStructureManager()", "getStructureTemplateManager()") }
    }
}

dependencies {
    // fabric: payloads and the client entrypoint (every fabric pack has the api anyway)
    prop("deps.fabric_api")?.let { "modstitchModImplementation"("net.fabricmc.fabric-api:fabric-api:$it") }
}

java { withSourcesJar() } // so mods that depend on us can read the code in their ide

listOf("jar", "sourcesJar").forEach { taskName ->
    tasks.named<Jar>(taskName) {
        from(rootProject.file("LICENSE")) {
            into("META-INF")
            rename { "LICENSE_cuelib" }
        }
    }
}

// gradlew release: every node's finished jar in release/ (remapped or reobfuscated where the game runs on other names)
tasks.register<Copy>("release") {
    from(modstitch.finalJarTask)
    into(rootProject.file("release"))
}

tasks.withType<JavaCompile>().configureEach { options.encoding = "UTF-8" }

// 1.21 reads structures from data/<ns>/structure/, 1.20.1 from structures/
if (!stonecutter.eval(mcVersion, ">=1.21")) tasks.named<ProcessResources>("processResources") {
    filesMatching("data/*/structure/**") { path = path.replaceFirst("/structure/", "/structures/") }
}

// the self checks in src/test are plain programs, not junit
modstitch.onEnable { if (modstitch.isModDevGradle) modstitch.moddevgradle { configureNeoForge { addModdingDependenciesTo(sourceSets.test.get()) } } }
val selfTest = tasks.register<JavaExec>("selfTest") {
    dependsOn("testClasses")
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass = "dev.spectronomy.cuelib.SelfTest"
}
tasks.named("check") { dependsOn(selfTest) }
tasks.named<Test>("test") { failOnNoDiscoveredTests = false }
