import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.hk.dial"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "com.hk.dial"
        minSdk = 31
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
    }

    signingConfigs {
        create("release") {
            storeFile = file("/data/data/ai.antigem/files/home/projects/dial-signing/release.jks")
            storePassword = "dialrelease"
            keyAlias = "dial"
            keyPassword = "dialrelease"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    buildFeatures {
        compose = true
        buildConfig = false
    }

    androidResources {
        ignoreAssetsPattern = null
    }

    packaging {
        resources {
            excludes += setOf(
                "DebugProbesKt.bin",
                "kotlin-tooling-metadata.json",
                "kotlin/**",
                "META-INF/*.version",
                "META-INF/**/LICENSE",
                "META-INF/**/LICENSE.txt",
                "META-INF/**/NOTICE",
                "META-INF/**/NOTICE.txt",
                "META-INF/**/*.kotlin_module"
            )
        }
        dex {
            useLegacyPackaging = true
        }
        jniLibs {
            useLegacyPackaging = true
        }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")

    // Glasmio: https://github.com/NEORUAA/Glasmio (Apache-2.0)
    implementation("io.github.neoruaa.glasmio:glasmio-ui:0.1.7")
    implementation("io.github.neoruaa.glasmio:glasmio-scaffold:0.1.7")
    implementation("io.github.neoruaa.glasmio:glasmio-icons:0.1.7")
}

/**
 * Trims the SF Symbols catalog to the symbols this app (and the Glasmio controls it uses)
 * can actually render.
 *
 * glasmio-icons packages the complete public SFCompose catalog (~80 MB). The asset index at
 * glasmio/sfcompose/index.sfc maps every symbol document to a slice of a numbered shard.
 * This task keeps the documents for:
 *  - every lowercase string literal in the app sources (SF symbol names are passed as strings),
 *  - the checked-in library list of symbols referenced inside Glasmio components,
 * resolves the alias table in names.sfc, keeps locale variants of kept symbols, and repacks
 * the kept documents into fresh shards.
 */
abstract class TrimSfSymbolAssets : DefaultTask() {
    @get:InputDirectory
    abstract val mergedAssets: DirectoryProperty

    @get:OutputDirectory
    abstract val trimmedAssets: DirectoryProperty

    @get:InputFiles
    abstract val appSources: ConfigurableFileCollection

    @get:InputFile
    abstract val librarySymbols: RegularFileProperty

    private fun gunzip(bytes: ByteArray): String =
        GZIPInputStream(bytes.inputStream()).bufferedReader().use { it.readText() }

    private fun gzip(text: String): ByteArray {
        val output = ByteArrayOutputStream()
        GZIPOutputStream(output).use { it.write(text.toByteArray()) }
        return output.toByteArray()
    }

    @TaskAction
    fun trim() {
        val input = mergedAssets.get().asFile
        val output = trimmedAssets.get().asFile
        output.deleteRecursively()
        output.mkdirs()

        val sfInput = File(input, "glasmio/sfcompose")
        val sfOutput = File(output, "glasmio/sfcompose").apply { mkdirs() }

        // Copy app-owned assets and the Glasmio names table; only the symbol shards are trimmed.
        input.listFiles()?.forEach { entry ->
            if (entry.name != "glasmio") entry.copyRecursively(File(output, entry.name), overwrite = true)
        }
        File(input, "glasmio").listFiles()?.forEach { entry ->
            if (entry.name != "sfcompose") entry.copyRecursively(File(output, "glasmio/${entry.name}"), overwrite = true)
        }
        val namesFile = File(sfInput, "names.sfc")
        namesFile.copyTo(File(sfOutput, "names.sfc"), overwrite = true)

        val names = gunzip(namesFile.readBytes()).lineSequence()
            .filter { it.isNotEmpty() }
            .associate { line ->
                val tab = line.indexOf('\t')
                if (tab < 0) line to line else line.substring(0, tab) to line.substring(tab + 1)
            }

        val requested = librarySymbols.get().asFile.readLines()
            .filter { it.isNotBlank() }
            .toMutableSet()
        val literal = Regex("\"([a-z0-9.]+)\"")
        appSources.files.filter { it.isFile && it.extension == "kt" }.forEach { source ->
            literal.findAll(source.readText()).forEach { requested += it.groupValues[1] }
        }
        val canonical = requested.mapNotNullTo(mutableSetOf()) { names[it] }

        fun symbolName(path: String): String = path.removePrefix("symbols/").removeSuffix(".json")
        fun baseName(name: String): String = when {
            name.endsWith(".ar") || name.endsWith(".hi") -> name.dropLast(3)
            else -> name
        }

        val indexLines = gunzip(File(sfInput, "index.sfc").readBytes())
            .lineSequence().filter { it.isNotEmpty() }.toList()
        require(indexLines.firstOrNull() == "GSFC1") { "Unsupported Glasmio SFCompose asset index" }
        data class Record(val path: String, val shard: Int, val offset: Int, val length: Int)
        val records = indexLines.drop(1).map { line ->
            val fields = line.split('\t')
            Record(fields[0], fields[1].toInt(), fields[2].toInt(), fields[3].toInt())
        }
        val kept = records.filter { baseName(symbolName(it.path)) in canonical }

        val shardCache = mutableMapOf<Int, ByteArray>()
        fun shard(number: Int): ByteArray = shardCache.getOrPut(number) {
            File(sfInput, "$number.sfc").readBytes()
        }

        val buffer = ByteArrayOutputStream()
        val rebuilt = mutableListOf<String>()
        var shardNumber = 0
        fun flushShard() {
            if (buffer.size() > 0) {
                File(sfOutput, "$shardNumber.sfc").writeBytes(buffer.toByteArray())
                buffer.reset()
                shardNumber++
            }
        }

        kept.forEach { record ->
            val payload = shard(record.shard).copyOfRange(record.offset, record.offset + record.length)
            if (buffer.size() + payload.size > 1_048_576) flushShard()
            rebuilt += "${record.path}\t$shardNumber\t${buffer.size()}\t${payload.size}"
            buffer.write(payload)
        }
        flushShard()

        File(sfOutput, "index.sfc").writeBytes(gzip("GSFC1\n" + rebuilt.joinToString("\n") + "\n"))
        logger.lifecycle("SF symbols trimmed: ${kept.size} documents, $shardNumber shards")
    }
}

androidComponents {
    onVariants { variant ->
        val trim = tasks.register<TrimSfSymbolAssets>(
            "trim${variant.name.replaceFirstChar { it.uppercase() }}SfSymbolAssets"
        ) {
            librarySymbols.set(layout.projectDirectory.file("sf-symbols-library.txt"))
            appSources.from(project.fileTree("src/main") { include("**/*.kt") })
        }
        variant.artifacts.use(trim)
            .wiredWithDirectories(TrimSfSymbolAssets::mergedAssets, TrimSfSymbolAssets::trimmedAssets)
            .toTransform(com.android.build.api.artifact.SingleArtifact.ASSETS)
    }
}
