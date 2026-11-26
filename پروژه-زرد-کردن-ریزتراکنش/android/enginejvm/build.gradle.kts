plugins { kotlin("jvm"); application }
dependencies { implementation("org.apache.pdfbox:pdfbox:2.0.30") }
kotlin {
    jvmToolchain(17)
    sourceSets["main"].kotlin.srcDir("../engine/src/main/kotlin")
}
application { mainClass.set(providers.gradleProperty("mainClass").getOrElse("ir.om.highlight.engine.SelfTestKt")) }
