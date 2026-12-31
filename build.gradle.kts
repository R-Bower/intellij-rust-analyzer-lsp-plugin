plugins {
    id("build-standard-jetbrains-plugin-build")
}

// As of 2025-09-21, this fails with IU; disabling.
intellijPlatform.buildSearchableOptions = false

// Overrides the vendor set in the shared buildSrc convention plugin.
intellijPlatform.pluginConfiguration.vendor {
    name = "Ryan Bower"
    email.set(null as String?)
    url.set(null as String?)
}

dependencies {
    // Parses the project's rust-analyzer.toml. Its ANTLR runtime is bundled with the plugin and isn't on the IDE's core classpath.
    implementation("org.tomlj:tomlj:1.1.1")
}