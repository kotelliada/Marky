plugins {
    alias(libs.plugins.convention.cmp.feature)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.feature.notes.domain)
        }
    }
}

compose.resources {
    packageOfResClass = "io.kotelliada.marky.feature.notes.presentation.resources"
    publicResClass = false
}
