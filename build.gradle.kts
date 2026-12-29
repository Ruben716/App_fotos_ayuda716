// AGP 9 trae Kotlin integrado; el plugin de Compose fija la versión de Kotlin para todo el proyecto.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
