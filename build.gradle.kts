// Built once per Minecraft version (see settings.gradle.kts): jar clips-VERSION+MINECRAFT-fabric.jar
plugins {
    id("dev.kikugie.loom-back-compat")
}

val mc: String = sc.current.version
val modVersion = rootProject.property("mod_version").toString()
val unobfuscated = sc.current.parsed >= "26.1"
val javaVersion = if (unobfuscated) 25 else 21

version = "$modVersion+$mc-fabric"
group = "dev.flashclips"
base.archivesName = "clips"

repositories {
    exclusiveContent {
        forRepository { maven("https://api.modrinth.com/maven") { name = "Modrinth" } }
        filter { includeGroup("maven.modrinth") }
    }
}

// 26.1 and newer read a class tweaker with official names; 1.21.11 an access widener with Mojang names
val accessFile = if (unobfuscated) "clips.classtweaker" else "clips.accesswidener"

loom {
    accessWidenerPath = rootProject.file("src/main/resources/$accessFile")
    runConfigs.all {
        runDir = "../../run/$mc"
    }
}

dependencies {
    minecraft("com.mojang:minecraft:$mc")
    loomx.applyMojangMappings()
    modImplementation("net.fabricmc:fabric-loader:${sc.properties["deps.fabric_loader"]}")
    modImplementation("net.fabricmc.fabric-api:fabric-api:${sc.properties["deps.fabric_api"]}")

    // FFmpeg and its natives are bundled inside the mod jar (jar-in-jar).
    val javacpp = rootProject.property("javacpp_version")
    val ffmpeg = rootProject.property("ffmpeg_version")
    implementation(include("org.bytedeco:javacpp:$javacpp")!!)
    implementation(include("org.bytedeco:ffmpeg:$ffmpeg")!!)
    rootProject.property("ffmpeg_platforms").toString().split(',').forEach { p ->
        runtimeOnly(include("org.bytedeco:javacpp:$javacpp:$p")!!)
        runtimeOnly(include("org.bytedeco:ffmpeg:$ffmpeg:$p")!!)
    }
    modCompileOnly("maven.modrinth:modmenu:${sc.properties["deps.modmenu"]}") { isTransitive = false }
    modCompileOnly("maven.modrinth:cloth-config:${sc.properties["deps.cloth_config"]}") { isTransitive = false }
}

java {
    sourceCompatibility = JavaVersion.toVersion(javaVersion)
    targetCompatibility = JavaVersion.toVersion(javaVersion)
}

tasks {
    withType<JavaCompile>().configureEach {
        options.release = javaVersion
        options.encoding = "UTF-8"
    }

    processResources {
        val props = mapOf(
            "version" to modVersion,
            "minecraft" to sc.properties["mod.mc_compat"].toString(),
            "java" to javaVersion.toString(),
            "access" to accessFile,
        )
        props.forEach { (key, value) -> inputs.property(key, value) }
        filesMatching(listOf("fabric.mod.json", "*.mixins.json")) { expand(props) }
        // each version's jar carries only its own access file
        exclude(if (unobfuscated) "clips.accesswidener" else "clips.classtweaker")
    }
}
