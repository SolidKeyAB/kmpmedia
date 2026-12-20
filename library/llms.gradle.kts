// llms.txt index — keeps the "Package map" section of the root llms.txt derived from source.
//
//   ./gradlew :library:updateLlmsTxt   rewrite the generated section of llms.txt
//   ./gradlew :library:checkLlmsTxt    fail if llms.txt is stale (runs in CI)
//
// Only the block between the BEGIN/END markers is generated; everything else in llms.txt
// (rules, exact signatures, recipes) stays hand-written.
//
// What is listed: every public top-level OG* declaration in commonMain that is an entry point —
// a @Composable function, a Modifier.og* extension, an object (codecs, presets, helpers) or a
// documented class — with the first sentence of the KDoc directly above it.

val llmsSourceDir: File = file("src/commonMain/kotlin")
val llmsFile: File = rootProject.file("llms.txt")
val llmsGenerated: File = layout.buildDirectory.file("llms/llms.txt").get().asFile

val generateLlmsTxt by tasks.registering {
    group = "documentation"
    description = "Builds llms.txt with its package map regenerated from commonMain sources."
    val sourceDir = llmsSourceDir
    val template = llmsFile
    val out = llmsGenerated
    inputs.dir(sourceDir)
    inputs.file(template)
    outputs.file(out)

    doLast {
        val begin = "<!-- BEGIN GENERATED: ./gradlew :library:updateLlmsTxt -->"
        val end = "<!-- END GENERATED -->"
        val decl = Regex(
            "^(?:@\\w+(?:\\([^)]*\\))?\\s+)*(?:public\\s+)?((?:(?:expect|data|sealed|enum|abstract|open|value|inline|suspend|operator|infix|fun)\\s+)*)" +
                "(class|object|interface|fun)\\s+(?:<[^>]+>\\s+)?((?:Modifier\\.)?[A-Za-z0-9_]+)",
        )

        // First sentence of a KDoc body: no tags, no markdown links/emphasis, at most 120 chars.
        fun summary(kdoc: List<String>): String {
            val text = kdoc.map { it.trim().removePrefix("*").trim() }.dropWhile { it.isEmpty() }
                .takeWhile { it.isNotEmpty() && !it.startsWith("@") }
                .joinToString(" ")
                .replace(Regex("\\[([^\\]]+)]\\([^)]*\\)"), "$1")
                .replace(Regex("\\[([^\\]]+)]"), "$1")
                .replace("**", "")
            val sentence = Regex("^(.+?[.!?])(?:\\s|$)").find(text)?.groupValues?.get(1) ?: text
            return if (sentence.length <= 120) sentence else sentence.take(117).trimEnd() + "…"
        }

        // package -> (name -> summary); first declaration of a name wins (overloads, expect/actual).
        val index = sortedMapOf<String, LinkedHashMap<String, String>>()
        sourceDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.sortedBy { it.path }.forEach { file ->
            val lines = file.readLines()
            val pkg = lines.firstOrNull { it.startsWith("package ") }?.removePrefix("package ")?.trim() ?: return@forEach
            var doc: List<String>? = null
            var composable = false
            var i = 0
            while (i < lines.size) {
                val line = lines[i]
                when {
                    line.startsWith("/**") -> {
                        val body = mutableListOf<String>()
                        var j = i
                        while (true) {
                            body += lines[j].removePrefix("/**").substringBefore("*/")
                            if (lines[j].contains("*/") || j == lines.lastIndex) break
                            j++
                        }
                        doc = body; composable = false; i = j
                    }
                    line.startsWith("@") && decl.find(line) == null -> composable = composable || line.startsWith("@Composable")
                    else -> {
                        val m = decl.find(line)
                        if (m != null) {
                            val modifiers = m.groupValues[1]
                            val kind = m.groupValues[2]
                            val name = m.groupValues[3]
                            val isComposable = composable || line.contains("@Composable")
                            val isOg = (name.startsWith("OG") && !name.endsWith("Serializer")) || name.startsWith("Modifier.og")
                            val entryPoint = when (kind) {
                                "fun" -> isComposable || name.startsWith("Modifier.")
                                "object" -> true
                                else -> doc != null && !modifiers.contains("enum")
                            }
                            if (isOg && entryPoint) {
                                val label = if (kind == "fun") "$name()" else name
                                index.getOrPut(pkg) { LinkedHashMap() }.putIfAbsent(label, doc?.let(::summary).orEmpty())
                            }
                        }
                        if (line.isNotBlank()) { doc = null; composable = false }
                    }
                }
                i++
            }
        }

        val generated = buildString {
            appendLine(begin)
            appendLine("## Package map")
            appendLine("Every public entry point (composables, `Modifier.og*`, codec/preset objects, documented types), generated from `library/src/commonMain`.")
            index.forEach { (pkg, entries) ->
                appendLine()
                appendLine("### `$pkg`")
                entries.forEach { (name, text) ->
                    appendLine(if (text.isEmpty()) "- `$name`" else "- `$name` — $text")
                }
            }
            append(end)
        }

        val current = template.readText()
        val from = current.indexOf(begin)
        val to = current.indexOf(end)
        check(from >= 0 && to > from) { "llms.txt is missing the generated-section markers:\n$begin\n$end" }
        out.parentFile.mkdirs()
        out.writeText(current.substring(0, from) + generated + current.substring(to + end.length))
    }
}

tasks.register("updateLlmsTxt") {
    group = "documentation"
    description = "Rewrites the generated package map in the root llms.txt."
    val generated = llmsGenerated
    val target = llmsFile
    dependsOn(generateLlmsTxt)
    doLast { generated.copyTo(target, overwrite = true) }
}

tasks.register("checkLlmsTxt") {
    group = "verification"
    description = "Fails when llms.txt's package map is out of date with the sources."
    val generated = llmsGenerated
    val target = llmsFile
    dependsOn(generateLlmsTxt)
    doLast {
        check(generated.readText() == target.readText()) {
            "llms.txt is out of date with the library sources. Run ./gradlew :library:updateLlmsTxt and commit the result."
        }
    }
}
