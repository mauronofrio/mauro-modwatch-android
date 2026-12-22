// Collegamento e messaggi in Kotlin puro: nessuna dipendenza Android
plugins {
    alias(libs.plugins.kotlin.jvm)
}
kotlin { jvmToolchain(17) }
dependencies {
    testImplementation(libs.junit)
}
