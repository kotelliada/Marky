plugins {
    alias(libs.plugins.convention.cmp.library)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.domain)
            // Features get the pickers with MarkdownFileType.
            api(projects.core.filepicker)
            implementation(libs.jetbrains.lifecycle.runtime.compose)
            // Features build time labels from kotlinx-datetime types (TimeZone).
            api(libs.kotlinx.datetime)
        }
        commonTest.dependencies {
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

compose.resources {
    packageOfResClass = "io.kotelliada.marky.core.presentation.resources"
    publicResClass = false
}
