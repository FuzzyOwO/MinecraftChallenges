plugins { java }

dependencies {
    implementation(project(":core"))
    implementation("net.kyori:adventure-nbt:5.2.0")
    testImplementation("io.papermc.paper:paper-api:${providers.gradleProperty("paperVersion").get()}")
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.10.2")
}

tasks.test { useJUnitPlatform() }

val luckyJumpPack = tasks.register<Zip>("luckyJumpPack") {
    from("src/main/pack")
    archiveFileName.set("KatzeGames-LuckyJump.zip")
    destinationDirectory.set(layout.buildDirectory.dir("pack"))
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}

tasks.processResources {
    from(luckyJumpPack) { into("luckyjump") }
}

val toolsSourceSet = sourceSets.create("tools") {
    java.srcDir("tools")
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}
configurations[toolsSourceSet.implementationConfigurationName].extendsFrom(configurations.implementation.get())
tasks.register<JavaExec>("generateExampleSchematics") {
    classpath = toolsSourceSet.runtimeClasspath
    mainClass.set("GenerateExampleSchematics")
    args(layout.projectDirectory.dir("src/main/resources/luckyjump/examples").asFile.absolutePath)
}

tasks.register<JavaExec>("importLegacyLuckyBlocks") {
    group = "luckyjump"
    description = "Converts a legacy Lucky Block pack's drop tables to JSON."
    classpath = toolsSourceSet.runtimeClasspath
    mainClass.set("ImportLegacyLuckyBlocks")
    args(
        providers.gradleProperty("legacyLuckyBlockPack").getOrElse(rootProject.file("LuckyBlockShade").absolutePath),
        providers.gradleProperty("legacyLuckyBlockOutput").getOrElse(layout.buildDirectory.file("legacy-lucky-blocks.json").get().asFile.absolutePath)
    )
}
