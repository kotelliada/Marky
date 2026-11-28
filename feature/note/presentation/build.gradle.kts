plugins {
    alias(libs.plugins.convention.cmp.feature)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.feature.note.domain)
            // Preview blocks, editor syntax tint and toolbar transforms (AGENTS.md section 6).
            implementation(projects.core.markdown)
        }
    }
}

compose.resources {
    packageOfResClass = "io.kotelliada.marky.feature.note.presentation.resources"
    publicResClass = false
}
