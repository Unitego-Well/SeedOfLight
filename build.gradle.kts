plugins {
    `java-library`
    `maven-publish`
    id("net.neoforged.moddev") version "2.0.149"
}

group = "org.unitego"
version = providers.gradleProperty("modVersion").get()
java.toolchain.languageVersion = JavaLanguageVersion.of(25)
java.withSourcesJar()

val modId = providers.gradleProperty("modId").get()

repositories {
    mavenLocal()
    mavenCentral()
    exclusiveContent {
        forRepository { maven("https://api.modrinth.com/maven") }
        filter { includeModule("maven.modrinth", "jade") }
    }
    exclusiveContent {
        forRepository { maven("https://maven.firstdark.dev/snapshots") }
        filter {
            includeGroup("com.lowdragmc.photon")
            includeGroup("com.lowdragmc.ldlib2")
        }
    }
    exclusiveContent {
        forRepository { maven("https://maven.theillusivec4.top/") }
        filter { includeGroup("top.theillusivec4.curios") }
    }
    exclusiveContent {
        forRepository { maven("https://dl.cloudsmith.io/public/geckolib3/geckolib/maven/") }
        filter { includeGroup("com.geckolib") }
    }
}

dependencies {
    compileOnly("maven.modrinth:jade:26.1.12+neoforge") { isTransitive = false }
    compileOnly("com.lowdragmc.photon:photon-neoforge-26.1:26.1.2.12") { isTransitive = false }
    compileOnly("com.lowdragmc.ldlib2:ldlib2-neoforge-26.1:26.1.2.49") { isTransitive = false }
    compileOnly("top.theillusivec4.curios:curios-neoforge:15.0.0+26.1.2")
    compileOnly("com.geckolib:geckolib-neoforge-26.1.2:5.5.3")
    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.mockito:mockito-subclass:5.25.0")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

neoForge {
    version = "26.1.2.130"
    addModdingDependenciesTo(sourceSets.test.get())
    mods.register(modId) { sourceSet(sourceSets.main.get()) }
    unitTest {
        enable()
        testedMod.set(mods.named(modId))
        loadedMods.set(setOf(mods.named(modId).get()))
    }
    runs {
        register("client") {
            client()
            gameDirectory = file("run/client")
        }
        register("server") {
            server()
            gameDirectory = file("run/server")
            programArgument("--nogui")
        }
    }
}

tasks.processResources {
    val metadata = mapOf("version" to project.version.toString(), "modId" to modId,
        "displayName" to providers.gradleProperty("displayName").get())
    inputs.properties(metadata)
    filesMatching("META-INF/neoforge.mods.toml") { expand(metadata) }
}

tasks.withType<JavaCompile>().configureEach { options.encoding = "UTF-8" }
val offscreenWindow = providers.gradleProperty("offscreenWindow").orNull.toBoolean()
tasks.test {
    useJUnitPlatform {
        if (offscreenWindow) includeTags("external-runtime") else excludeTags("external-runtime")
    }
    if (offscreenWindow) {
        systemProperty("seedOfLight.test.offscreenWindow", "true")
        outputs.upToDateWhen { false }
    }
}
publishing.publications.register<MavenPublication>("mod") { from(components["java"]) }
