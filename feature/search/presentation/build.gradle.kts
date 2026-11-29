plugins {
    alias(libs.plugins.convention.cmp.feature)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.feature.search.domain)
        }
    }
}

compose.resources {
    packageOfResClass = "io.kotelliada.marky.feature.search.presentation.resources"
    publicResClass = false
}
