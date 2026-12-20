
import me.modmuss50.mpp.ReleaseType
import me.modmuss50.mpp.platforms.modrinth.Modrinth
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile
import java.awt.Desktop
import java.time.Instant

fun vers(name: String): String = project.property("vers.${name}") as String
fun dep(name: String): String = project.property("deps.${name}") as String
fun depOpt(name: String): String? = if (project.hasProperty("deps.$name")) project.property("deps.$name") as String else null

val kotlin = dep("kotlin")
val java = if (stonecutter.eval(stonecutter.current.version, ">=1.20.5"))
    JavaVersion.VERSION_21 else JavaVersion.VERSION_17
val loader = "fabric"

val minecraft = stonecutter.current.version
val modId = project.property("mod.id") as String
val modVersion = project.property("mod.version") as String
group = "com.flooferland"
version = "${modVersion}+$minecraft"
base {
    archivesName.set(modId)
}
val isAlpha = "alpha" in modVersion
val isBeta = "beta" in modVersion
val excludedFromJar = arrayOf("**/.vscode/**")

stonecutter {
    constants["fabric"] = (loader == "fabric")
}

plugins {
    kotlin("jvm")
    kotlin("plugin.serialization")
    idea
    id("com.google.devtools.ksp") version "2.3.4"
    id("dev.kikugie.stonecutter")
    id("fabric-loom")
    id("com.gradleup.shadow") version "9.2.2"
    id("me.modmuss50.mod-publish-plugin") version "1.1.0"
    id("io.gitlab.arturbosch.detekt") version "1.23.8"
}

repositories {
    mavenCentral()
    maven("https://maven.parchmentmc.org") { name = "ParchmentMC" }
    maven("https://pkgs.dev.azure.com/djtheredstoner/DevAuth/_packaging/public/maven/v1") { name = "DevAuth" }
    maven("https://dl.cloudsmith.io/public/geckolib3/geckolib/maven/") { name = "GeckoLib" }
    maven("https://www.jitpack.io") { name = "Jitpack" }
    maven("https://maven.terraformersmc.com/") { name = "Terraformers" }
    maven("https://maven.squiddev.cc") { content { includeGroup("cc.tweaked") } }

    // Veil
    maven("https://maven.blamejared.com") { name = "BlameJared Maven (CrT / Bookshelf)" }

    exclusiveContent {
        forRepository { maven("https://api.modrinth.com/maven") { name = "Modrinth" } }
        filter { includeGroup("maven.modrinth") }
    }

    exclusiveContent {
        forRepository { maven("https://maven.ryanhcode.dev/releases") }
        filter { includeGroup("dev.ryanhcode.sable-companion") }
    }
}

detekt {
    toolVersion = "1.23.8"
    config.setFrom(file("config/detekt/detekt.yml"))
    buildUponDefaultConfig = true
}

// Mappings
loom {
    accessWidenerPath = file("../../src/main/resources/showbiz.classtweaker")
    splitEnvironmentSourceSets()
    mods {
        register(modId) {
            sourceSet("main")
            sourceSet("client")
        }
    }
    runs {
        named("server") {
            server()
            runDirectory.set(File("../../run-server"))
            jvmArguments.add("-Ddevauth.enabled=false")
            environmentVars.put("DEVAUTH_ENABLED", "false")
        }
        named("client") {
            client()
            runDirectory.set(File("../../run"))
            jvmArguments.add("-Ddevauth.enabled=true")
            environmentVars.put("DEVAUTH_ENABLED", "true")
        }
        create("client_offline") {
            client()
            displayName.set("Minecraft Client (Offline)")
            runDirectory.set(File("../../run"))
            jvmArguments.add("-Ddevauth.enabled=false")
            programArguments.addAll(listOf("--username", System.getProperty("user.name", "").replace(" ", "_")))
            environmentVars.put("DEVAUTH_ENABLED", "false")
        }
        create("client_alt") {
            client()
            displayName.set("Minecraft Client (Offline)")
            runDirectory.set(File("../../run-alt"))
            jvmArguments.add("-Ddevauth.enabled=false")
            programArguments.addAll(listOf("--username", if (System.getProperty("user.name", "").lowercase() == "flooferland") "MAWQUEEL" else "MumboJumbo"))
            environmentVars.put("DEVAUTH_ENABLED", "false")
        }
        configureEach {
            generateRunConfig.set(true)
            jvmArguments.addAll((project.property("net.minecraft.jvmargs") as String).split(" "))
            if (name != "datagen") {
                val args = project.property("net.minecraft.jvmargs.devonly") as String
                if (args.isNotEmpty()) jvmArguments.add(args)
            }
        }
    }
    log4jConfigs.from(file("../../src/main/resources/log4j2.xml").absolutePath)
}

val fabricLanguageKotlin = dep("fabric_language_kotlin")
val irlights = "${dep("irlights")}+mc$minecraft"
dependencies {
    minecraft("com.mojang:minecraft:$minecraft")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:${dep("kotlin_json")}")
    implementation("org.jetbrains.kotlin:kotlin-reflect:$kotlin")

    // Loader-specific
    if (loader == "fabric") {
        @Suppress("UnstableApiUsage")  // Fabric.. why is this needed..
        mappings(loom.layered {
            officialMojangMappings()
            parchment("org.parchmentmc.data:parchment-${minecraft}:${dep("parchment")}@zip")
        })

        if (dep("fabric_language_kotlin").split("+")[1] != "kotlin.$kotlin") {
            error("Fabric Language Kotlin and Kotlin version do not match up")
        }
        modImplementation("net.fabricmc:fabric-loader:${dep("fabric_loader")}")
        modImplementation("net.fabricmc.fabric-api:fabric-api:${dep("fabric_api")}")
        modImplementation("net.fabricmc:fabric-language-kotlin:${dep("fabric_language_kotlin")}")
    }

    // External libraries
    // TODO: Relocate these to my own com.flooferland.showbiz.shadow package so other mods using them won't collide with Showbiz
    run {
        // Showbiz data library (https://github.com/FlooferLand/bizlib)
        implementation("com.github.flooferland:bizlib:${dep("bizlib")}")
        include("com.github.flooferland:bizlib:${dep("bizlib")}")
        shadow("com.github.flooferland:bizlib:${dep("bizlib")}")

        // ktoml
        implementation("com.akuleshov7:ktoml-core:${dep("ktoml")}")
        include("com.akuleshov7:ktoml-core:${dep("ktoml")}")
        shadow("com.akuleshov7:ktoml-core:${dep("ktoml")}")

        // XMLUtil
        val xmlutil = dep("xmlutil")
        implementation("io.github.pdvrieze.xmlutil:core:$xmlutil")
        include("io.github.pdvrieze.xmlutil:core:$xmlutil")
        shadow("io.github.pdvrieze.xmlutil:core:$xmlutil")
        implementation("io.github.pdvrieze.xmlutil:serialization:$xmlutil")
        include("io.github.pdvrieze.xmlutil:serialization:$xmlutil")
        shadow("io.github.pdvrieze.xmlutil:serialization:$xmlutil")

        // Source: https://mvnrepository.com/artifact/com.fazecast/jSerialComm
        implementation("com.fazecast:jSerialComm:${dep("jserialcomm")}")
        include("com.fazecast:jSerialComm:${dep("jserialcomm")}")
        shadow("com.fazecast:jSerialComm:${dep("jserialcomm")}")
    }

    // GeckoLib
    modImplementation("software.bernie.geckolib:geckolib-${loader}-${minecraft}:${dep("geckolib")}")

    // IRLights
    compileOnly("com.github.quaIett:irl-core:${dep("irlights_core")}")

    // Veil
    modCompileOnly("foundry.veil:veil-$loader-${minecraft}:${dep("veil")}") {
        exclude(group = "maven.modrinth")
        exclude(group = "me.fallenbreath")
    }
    depOpt("devruntime.sodium")?.let { sodium ->
        if (!sodium.startsWith("0.6"))
            modRuntimeOnly("maven.modrinth:veil:veil-$loader-${minecraft}:${dep("veil")}")
    }

    // CC Tweaked
    compileOnly("cc.tweaked:cc-tweaked-1.21.1-common-api:${dep("cctweaked")}")
    modRuntimeOnly("cc.tweaked:cc-tweaked-$minecraft-$loader:${dep("cctweaked")}")

    // Sable (Create Aeronautics, etc)
    modApi("dev.ryanhcode.sable-companion:sable-companion-$loader-${minecraft}:${dep("sable_companion")}")
    include("dev.ryanhcode.sable-companion:sable-companion-$loader-${minecraft}:${dep("sable_companion")}")

    // Modmenu
    modApi("com.terraformersmc:modmenu:${dep("modmenu")}")

    // Useful dev tools (not included in the mod, helps me ensure mod compatibility and other things)
    modRuntimeOnly("me.djtheredstoner:DevAuth-$loader:${dep("devruntime.dev_auth")}")
    depOpt("devruntime.sodium")?.let { sodium ->
        modRuntimeOnly("maven.modrinth:sodium:mc$minecraft-$sodium-$loader")
    }
    depOpt("devruntime.iris")?.let { iris ->
        modRuntimeOnly("maven.modrinth:iris:$iris+$minecraft-$loader")
    }
    depOpt("devruntime.irlights")?.let { irlights ->
        modRuntimeOnly("maven.modrinth:irlights:$irlights+mc$minecraft")
    }
}

idea.module {
    file("versions").listFiles()?.forEach { excludeDirs.add(File(it, "src")) }
}

tasks.shadowJar {
    from(sourceSets.named("client").get().output)
    excludedFromJar.forEach { exclude(it) }
    dependsOn(tasks.processResources)
    configurations.add(project.configurations.shadow)
    minimize()
}

// License
tasks.jar {
    inputs.property("archivesName", project.base.archivesName.get())
    excludedFromJar.forEach { exclude(it) }
    from("LICENSE") {
        rename { "${it}_${project.base.archivesName}" }
    }
}
tasks.remapJar {
    inputFile.set(tasks.shadowJar.flatMap { it.archiveFile })
    dependsOn(tasks.shadowJar)
}
tasks.withType<ProcessResources>().configureEach {
    duplicatesStrategy = DuplicatesStrategy.WARN
    exclude("**/*.lnk", "**/*.exe", "**/*.dll", "**/*.so", "**/*.jar")
    exclude("projects")
    exclude("scripts")
    exclude("log4j2.xml")
    exclude(".vscode")
    exclude(".venv")
    exclude(".assets_helper")

    // Inserting strings into what-not
    val properties = mapOf(
        "minecraft" to vers("minecraft"),
        "version" to modVersion,
        "versionFull" to version as String,
        "java" to java.toString(),
        "kotlin" to kotlin,
        "fabric_loader" to dep("fabric_loader"),
        "fabric_language_kotlin" to fabricLanguageKotlin,
        "fabric_api" to dep("fabric_api"),
        "geckolib" to dep("geckolib"),
        "irlights" to irlights,
        "cctweaked" to dep("cctweaked"),
        "archivesName" to modId,
        "archivesBaseName" to modId,
        "buildStamp" to Instant.now().epochSecond
    )
    properties.forEach() { (k, v) ->
        inputs.property(k, v)
    }
    filesMatching("fabric.mod.json") { expand(properties) }
    filesMatching("$modId.client.mixins.json") { expand(properties) }
    filesMatching("$modId.client.opt.mixins.json") { expand(properties) }
    filesMatching("$modId.mixins.json") { expand(properties) }
    filesMatching("$modId.opt.mixins.json") { expand(properties) }
    filesMatching("data/showbiz/showbiz.addon.toml") { expand(properties) }
    filesMatching("data/showbiz-wp5/showbiz.addon.toml") { expand(properties) }
    filesMatching("data/showbiz-dev/showbiz.addon.toml") { expand(properties) }
    filesMatching("data/showbiz-legacy/showbiz.addon.toml") { expand(properties) }
}
tasks.register("giveMeTheJarFile") {
    description = "Builds the mod and opens up a file manager"
    dependsOn("assemble")

    val dir = layout.buildDirectory.dir("libs").get().asFile
    doLast {
        if (Desktop.isDesktopSupported()) {
            Desktop.getDesktop().open(dir)
        } else {
            println("\nThe mod jar is in this folder:\n$dir\n")
        }
    }
}

// Datagen
fabricApi {
    configureDataGeneration()
}
sourceSets {
    main {
        resources {
            srcDir("src/main/generated/resources")
        }
    }
}

// Java/Kotlin
java {
    withSourcesJar()
    targetCompatibility = java
    sourceCompatibility = java
}
tasks.remapSourcesJar {
    duplicatesStrategy = DuplicatesStrategy.WARN
}
kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.fromTarget(java.toString()))
    }
    sourceSets.all {
        languageSettings.optIn("kotlin.ExperimentalUnsignedTypes")
    }
}
tasks.withType<KotlinCompile>() {
    compilerOptions {
        freeCompilerArgs.add("-Xannotation-default-target=param-property")
    }
}

tasks.named("publishMods") {
    dependsOn(tasks.named("runDatagen"))
}

publishMods {
    file.set(tasks.remapJar.get().archiveFile)
    changelog.set(
        rootProject.file("changelogs/$modVersion.md")
            .takeIf { it.exists() }
            ?.readText()?.trim()
            ?: "No changelog provided."
    )
    type.set(when {
        isAlpha -> ReleaseType.ALPHA
        isBeta -> ReleaseType.BETA
        else -> ReleaseType.STABLE
    })
    dryRun = System.getenv("dryrun") == "1"

    fun addGeneralDeps(m: Modrinth) {
        m.requires { slug = "fabric-language-kotlin" }
        m.requires { slug = "geckolib" }
        m.optional { slug = "veil" }
        m.optional { slug = "veil-iris-lights-compat" }
        m.optional { slug = "iris" }
        m.optional { slug = "cc-tweaked" }
    }

    val sharedOptions = modrinthOptions {
        projectId = property("mod.modrinthId") as String
        accessToken = providers.environmentVariable("tokens.modrinth")
        minecraftVersions.add(minecraft)
    }

    val versionName = "Showbiz $modVersion+$minecraft"

    // Modrinth releases
    // Temporarily using Sinytra
    modrinth("modrinthFabric") {
        from(sharedOptions)
        displayName.set("$versionName (Fabric)")
        modLoaders.add("fabric")

        addGeneralDeps(this)
        requires { slug = "fabric-api" }
        optional { slug = "modmenu" }
    }

    modrinth("modrinthNeoforge") {
        from(sharedOptions)
        displayName.set("$versionName (Neoforge w/ Sinytra)")
        modLoaders.add("neoforge")

        addGeneralDeps(this)
        requires { slug = "connector" }
        requires { slug = "forgified-fabric-api" }
    }

    // Discord server release
    discord {
        val url = providers.environmentVariable("discord.webhook").orNull ?: return@discord
        webhookUrl = url
        username = versionName
        content = "<@&1441106914648789165>\nGrab the new update [here](<https://modrinth.com/mod/showbiz/versions>)!\n" +
                "If you encounter any bugs, report them in the <#1253489687020966049> channel!\n" +
                "# Changelog\n${changelog.get()}"
    }
}

