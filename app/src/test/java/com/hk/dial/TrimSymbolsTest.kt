package com.hk.dial

import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.util.zip.GZIPInputStream

class TrimSymbolsTest {
    @Test
    fun allowlistSymbolsResolveInAssets() {
        val projectDir = findProjectDir()
        val allowlist = File(projectDir, "tools/used-symbols.txt")
        require(allowlist.exists()) { "Missing allowlist: ${allowlist.absolutePath}" }
        val names = allowlist.readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        require(names.isNotEmpty()) { "Allowlist is empty" }

        val assetsDir = System.getProperty("trim.assetsDir")?.let(::File)
            ?: listOf(
                File(projectDir, "../Glasmio/glasmio-icons/src/main/assets"),
                File("/data/data/ai.antigem/files/home/projects/Glasmio/glasmio-icons/src/main/assets"),
                File("/data/user/0/ai.antigem/files/home/projects/Glasmio/glasmio-icons/src/main/assets"),
            ).firstOrNull { File(it, "glasmio/sfcompose/names.sfc").exists() }
            ?: error("Cannot find Glasmio sfcompose assets; pass -Dtrim.assetsDir=...")
        val sfDir = File(assetsDir, "glasmio/sfcompose")
        val namesFile = File(sfDir, "names.sfc")
        val indexFile = File(sfDir, "index.sfc")
        require(namesFile.exists()) { "Missing names.sfc at ${namesFile.absolutePath}" }
        require(indexFile.exists()) { "Missing index.sfc at ${indexFile.absolutePath}" }

        val nameMap = readNames(namesFile)
        val indexedBases = readIndexedBases(indexFile)

        val unresolved = mutableListOf<String>()
        val missingIndex = mutableListOf<String>()
        for (name in names) {
            val resolved = nameMap[name]
            if (resolved == null) {
                unresolved += name
                continue
            }
            val base = baseSymbol(resolved)
            val baseDirect = baseSymbol(name)
            if (base !in indexedBases && baseDirect !in indexedBases) {
                missingIndex += "$name -> $resolved"
            }
        }

        if (unresolved.isNotEmpty() || missingIndex.isNotEmpty()) {
            fail(
                buildString {
                    appendLine("Symbol allowlist does not resolve in ${sfDir.absolutePath}")
                    if (unresolved.isNotEmpty()) {
                        appendLine("Unresolved names (${unresolved.size}):")
                        unresolved.forEach { appendLine("  - $it") }
                    }
                    if (missingIndex.isNotEmpty()) {
                        appendLine("Missing index entries (${missingIndex.size}):")
                        missingIndex.forEach { appendLine("  - $it") }
                    }
                }
            )
        }
    }

    private fun findProjectDir(): File {
        var dir = File(System.getProperty("user.dir"))
        repeat(6) {
            if (File(dir, "tools/used-symbols.txt").exists()) return dir
            dir = dir.parentFile ?: return dir
        }
        return File(System.getProperty("user.dir"))
    }

    private fun readNames(file: File): Map<String, String> = buildMap {
        GZIPInputStream(file.inputStream()).bufferedReader().use { reader ->
            reader.forEachLine { line ->
                if (line.isEmpty()) return@forEachLine
                val tab = line.indexOf('\t')
                if (tab < 0) put(line, line) else put(line.substring(0, tab), line.substring(tab + 1))
            }
        }
    }

    private fun readIndexedBases(file: File): Set<String> = buildSet {
        GZIPInputStream(file.inputStream()).bufferedReader().use { reader ->
            val header = reader.readLine() ?: error("Empty index")
            require(header == "GSFC1") { "Bad index header: $header" }
            reader.forEachLine { line ->
                if (line.isEmpty()) return@forEachLine
                val path = line.substringBefore('\t')
                add(baseSymbol(path.removePrefix("symbols/").removeSuffix(".json")))
            }
        }
    }

    private fun baseSymbol(name: String): String {
        val locales = setOf(
            "ar","he","hi","ja","ko","th","zh","el","ru","uk","bn","gu","kn","ml","mr","or","pa","ta","te","ur","fa",
            "km","my","lo","si","ka","hy","am","ne","as","sat","mni","mai","doi","kok","sd","ks","ms","id","tr","vi",
            "pl","cs","sk","hu","ro","hr","sl","fr","de","it","es","pt","nl","sv","da","nb","nn","fi","is","ca","eu",
            "gl","cy","ga","gd","br","lb","mt","sq","mk","bs","sr","bg","kk","uz","az","et","lv","lt","be","tg","tk",
            "mn","sw","af","zu","xh","st","tn","ss","ve","ts","nr","nso","rw","rn","so","ha","yo","ig","om","ti",
            "ln","sg","wo","ff","bm","ee","tw","ak","sn","ny","mg","eo","la","jv","su","ceb","fil","tl","haw","mi",
            "sm","to","fj","yue","nan","wuu","hsb","dsb","fo","kl","se","sa","chr","iu","oj","cr","lkt","moh","nv",
        )
        val parts = name.split('.').toMutableList()
        while (parts.size > 1 && parts.last() in locales) parts.removeAt(parts.lastIndex)
        return parts.joinToString(".")
    }
}
