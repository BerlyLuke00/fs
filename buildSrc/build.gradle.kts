plugins {
    `kotlin-dsl`
}

dependencies {
    // must match the AGP version in gradle/libs.versions.toml
    implementation("com.android.tools.build:gradle-api:9.4.1")
    implementation("org.ow2.asm:asm:9.8")
}
