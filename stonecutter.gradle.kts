plugins {
    base
    id("dev.kikugie.stonecutter")
    id("dev.isxander.modstitch.base") version "0.8.5" apply false
    // newer loom than modstitch brings: 26.2+ needs it (mojang's own lwjgl builds), and it still runs on gradle 9.4
    id("fabric-loom") version "1.16.3" apply false
    // and newer moddevgradle: neoforge 26.2+ needs its newer neoform runtime (the old one can't recompile the game)
    id("net.neoforged.moddev") version "2.0.149" apply false
}
stonecutter active "1.21.1-neoforge"
