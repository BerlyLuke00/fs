plugins {
    // AGP comes from buildSrc (needed there for the API 22 bytecode fix)
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
}
