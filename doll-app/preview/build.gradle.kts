// Draws the app's screens to pictures without a phone or the Android tools. Compose for desktop is used at a
// version that comes entirely from Maven Central; the screens stick to what it shares with Compose on Android.
plugins { kotlin("jvm") version "2.1.21"; id("org.jetbrains.kotlin.plugin.compose") version "2.1.21" }
dependencies {
    implementation("org.jetbrains.compose.desktop:desktop-jvm-linux-x64:1.5.12")
    implementation("org.json:json:20240303")
    implementation("dolls:engine")
}
sourceSets.main { kotlin.srcDir("../app/src/main/kotlin"); kotlin.include("Shots.kt", "Stand.kt", "**/dolls/ui/**", "**/dolls/core/**") }
tasks.register("cp") { val c = configurations.runtimeClasspath; dependsOn("classes"); doLast { println((listOf(file("build/classes/kotlin/main")) + c.get().files).joinToString(":")) } }
// gradle -p preview shots --args="<folder> home-day dress-day …" (no names: every picture)
tasks.register<JavaExec>("shots") { classpath = sourceSets.main.get().runtimeClasspath; mainClass = "ShotsKt"; systemProperty("java.awt.headless", "true"); systemProperty("fonts", file("../app/src/main/res/font").path) }
