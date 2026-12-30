// Top-level build file. All version pins live in gradle/libs.versions.toml.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    // Same AGP artifact as the two above: declaring it here is what lets
    // :benchmark ask for it by alias without a version, instead of Gradle
    // finding AGP already on the classpath and refusing to check compatibility.
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt.android) apply false
    alias(libs.plugins.baselineprofile) apply false
}

/**
 * Robolectric's SDK jars, fetched by Gradle instead of by Robolectric.
 *
 * Robolectric resolves `android-all-instrumented` with its own HTTP client at
 * test time, straight from `repo1.maven.org`. That host rate-limits (HTTP 429)
 * and the failure lands inside a test as `AssertionError at
 * MavenArtifactFetcher`, which reads like a broken assertion. CI run
 * 49177444348 failed exactly this way: 34 × 429, five tests red, no code at
 * fault.
 *
 * Here the same artifacts are ordinary Gradle dependencies: they resolve from
 * the settings repositories (`repo.maven.apache.org`, cached by setup-gradle)
 * and are copied into one directory. Every Test task points Robolectric at
 * that directory and runs offline, so a test can never wait on Maven Central.
 *
 * Two versions, and the second is not optional: every test pins
 * `@Config(sdk = [34])`, but Robolectric's default SDK is `targetSdk = 35`,
 * and its local resolver validates that jar while building the SDK table —
 * before any test runs. Removing 15 makes the suite fail with
 * `Path is not a file: ...15...jar` even though no test asks for SDK 35.
 */
// One configuration per SDK: the two jars are the same module coordinate with
// different versions, so a single configuration resolves to one of them
// (Gradle upgrades 14 to 15) and Robolectric would be missing the other.
fun robolectricSdkConfiguration(name: String, version: String) =
    configurations.create(name) {
        isCanBeConsumed = false
        isCanBeResolved = true
        dependencies.add(project.dependencies.create("org.robolectric:android-all-instrumented:$version"))
    }

val robolectricSdk14 = robolectricSdkConfiguration(
    "robolectricSdk14",
    "14-robolectric-10818077-i7",
)
val robolectricSdk15 = robolectricSdkConfiguration(
    "robolectricSdk15",
    "15-robolectric-12650502-i7",
)

val robolectricDepsDir = layout.buildDirectory.dir("robolectric-deps")

val prepareRobolectricDeps = tasks.register<Copy>("prepareRobolectricDeps") {
    group = "verification"
    description = "Stages Robolectric's SDK jars so tests never fetch them at runtime."
    from(robolectricSdk14)
    from(robolectricSdk15)
    into(robolectricDepsDir)
}

// The performance tests print their measurement (CONFIGBUILD_500_NODES_MS, and
// whatever comes after it). Without this Gradle swallows stdout, so the number
// only ever appears when the assertion fails — too late to see a regression
// coming, and no way to tell a slow runner from a slow change.
subprojects {
    tasks.withType<Test>().configureEach {
        testLogging {
            showStandardStreams = true
        }
        // The screenshot baseline lives in the repository, not in a module's
        // build directory; a test needs one stable way to find the root.
        systemProperty("starveil.rootDir", rootDir.absolutePath)
        // See the comment on robolectricSdkJars: no runtime download, no 429.
        dependsOn(prepareRobolectricDeps)
        systemProperty("robolectric.offline", "true")
        systemProperty(
            "robolectric.dependency.dir",
            robolectricDepsDir.get().asFile.absolutePath,
        )
        // Inert while offline is true, and deliberately so: if a future test
        // needs an SDK that has not been staged yet, the fallback is a mirror
        // rather than the host that rate-limits. Flip offline off knowingly.
        systemProperty(
            "robolectric.dependency.repo.url",
            "https://maven.aliyun.com/repository/public",
        )
    }
}

/**
 * Every string needs a Chinese counterpart, and the format specifiers have to
 * agree.
 *
 * Android's own missing-translation lint only fires when `values-zh` exists at
 * all, and it says nothing about `%1$s` — a translation that drops a specifier
 * compiles, ships, and throws `IllegalFormatException` the moment the screen is
 * opened in that language. Neither is visible in a build that only ever runs in
 * one locale, which is exactly the build this project had.
 *
 * Runs over the source tree rather than the merged resources: a module's own
 * file is what a translator edits, and the merged one is a build output.
 */
tasks.register("checkTranslations") {
    group = "verification"
    description = "Fails when a strings.xml has no values-zh counterpart, or the format specifiers disagree."

    val resFiles = fileTree(rootDir) {
        include("**/src/main/res/values*/strings.xml")
        exclude("**/build/**")
    }
    inputs.files(resFiles).withPropertyName("resFiles")

    doLast {
        val specifier = Regex("%(\\d+\\$)?[-#+ 0,(]*\\d*(\\.\\d+)?[a-zA-Z%]")

        fun readStrings(file: File): Map<String, Pair<String, List<String>>> {
            val doc = javax.xml.parsers.DocumentBuilderFactory.newInstance()
                .newDocumentBuilder()
                .parse(file)
            val nodes = doc.getElementsByTagName("string")
            val out = linkedMapOf<String, Pair<String, List<String>>>()
            for (index in 0 until nodes.length) {
                val element = nodes.item(index) as org.w3c.dom.Element
                if (element.getAttribute("translatable") == "false") continue
                val text = element.textContent
                out[element.getAttribute("name")] =
                    text to specifier.findAll(text).map { it.value }.sorted().toList()
            }
            return out
        }

        val problems = mutableListOf<String>()
        var modules = 0
        var strings = 0

        resFiles.files.sortedBy { it.path }.forEach { file ->
            if (file.parentFile.name != "values") return@forEach
            val moduleDir = file.parentFile.parentFile.parentFile.parentFile.parentFile
            val resDir = moduleDir.resolve("src/main/res")
            val source = readStrings(file)
            val translations = resDir.listFiles()
                ?.filter { it.isDirectory && it.name.startsWith("values-") }
                .orEmpty()
                .sortedBy { it.name }
            if (translations.isEmpty()) {
                problems += "${moduleDir.name}: no values-<locale> directory at all"
                return@forEach
            }
            modules++
            strings += source.size
            for (localeDir in translations) {
                val localeFile = localeDir.resolve("strings.xml")
                if (!localeFile.exists()) {
                    problems += "${moduleDir.name}: ${localeDir.name}/ has no strings.xml"
                    continue
                }
                val translated = readStrings(localeFile)
                (source.keys - translated.keys).forEach {
                    problems += "${moduleDir.name}/${localeDir.name}: missing \"$it\""
                }
                (translated.keys - source.keys).forEach {
                    problems += "${moduleDir.name}/${localeDir.name}: \"$it\" is not in values/"
                }
                (source.keys intersect translated.keys).forEach { key ->
                    val (original, expected) = source.getValue(key)
                    val (text, actual) = translated.getValue(key)
                    if (expected != actual) {
                        problems += "${moduleDir.name}/${localeDir.name}: \"$key\" has $actual, " +
                            "the original has $expected\n    original: $original\n    translated: $text"
                    }
                }
            }
        }

        if (problems.isNotEmpty()) {
            throw GradleException(
                "Translation check failed:\n" + problems.joinToString("\n") { "  - $it" },
            )
        }
        println("checkTranslations: $modules modules, $strings strings, all translated")
    }
}

/**
 * The design system's two rules, checked in CI.
 *
 * 1. A screen asks for a role, never for a number: `StarveilSpacing.lg`, not
 *    `16.dp`. The only places a dp may be written are the token table and the
 *    shared components; everywhere else is debt, and debt may only shrink.
 *    `tools/ui-token-baseline.properties` holds the per-file count it had when
 *    the rule landed, so a new file — or one more dp in an old one — fails.
 * 2. A colour comes from the palette, never from a literal. There is no
 *    baseline for this one: every remaining literal is a component-internal
 *    highlight or a surface that cannot see the Compose palette (the camera
 *    preview, the Glance widget), and those files are named here.
 *
 * The alternative was a lint rule module, which would add a dependency, a
 * second plugin and a build path of its own for two regexes. This runs on the
 * source tree the same way `checkTranslations` does, and CI calls it before
 * lint.
 */
tasks.register("uiTokenCheck") {
    group = "verification"
    description = "Fails on new raw dp values or any literal colour outside the design system."

    val baselinePath = layout.projectDirectory.file("tools/ui-token-baseline.properties")
        .asFile.absolutePath
    val ratchetPath = layout.projectDirectory.file("tools/ui-ratchet-baseline.properties")
        .asFile.absolutePath
    val rootPath = rootDir.absolutePath
    val roots = listOf("app/src/main", "feature", "core/ui/src/main")
    // z71 G3: components/icons no longer carry bare dp; only the token tables
    // under theme/ may define dp. The colour exemption still covers the shared
    // component/icon internals.
    val tokenDirs = listOf(
        "core/ui/src/main/java/com/justnpcx/starveil/core/ui/theme/",
    )
    val componentDirs = listOf(
        "core/ui/src/main/java/com/justnpcx/starveil/core/ui/theme/",
        "core/ui/src/main/java/com/justnpcx/starveil/core/ui/components/",
        "core/ui/src/main/java/com/justnpcx/starveil/core/ui/icons/",
    )
    val themeDirPath = layout.projectDirectory
        .dir("core/ui/src/main/java/com/justnpcx/starveil/core/ui/theme")
        .asFile.absolutePath
    val colorAllowed = setOf(
        // Glance renders RemoteViews: there is no Compose palette in that
        // process, so the widget carries its own three colours.
        "app/src/main/java/com/justnpcx/starveil/widget/StarveilWidget.kt",
        // The camera preview is a black surface with white overlay marks;
        // neither is a page colour.
        "feature/profiles/src/main/java/com/justnpcx/starveil/feature/profiles/QrScannerScreen.kt",
    )
    // Resolved now, as plain paths: the task body must not touch the Project,
    // or the configuration cache cannot store it.
    val sourceFiles = roots.flatMap { root ->
        fileTree(root) {
            include("**/*.kt")
            exclude("**/build/**")
        }.files
    }.map { it.absolutePath }.sorted()
    inputs.files(sourceFiles)
    inputs.file(baselinePath)
    inputs.file(ratchetPath)

    doLast {
        val dp = Regex("""(?<![\w.])-?\d+(?:\.\d+)?\.dp\b""")
        val sp = Regex("""(?<![\w.])-?\d+(?:\.\d+)?\.sp\b""")
        val color = Regex("""Color\(0x|Color\.(White|Black)\b""")
        val hex = Regex("""Color\(0x([0-9A-Fa-f]{8})\)""")
        val typographyPath =
            "core/ui/src/main/java/com/justnpcx/starveil/core/ui/theme/Typography.kt"
        // Z13 §8.8: the ratchet also covers radius literals, alpha literals
        // and references to retired colour aliases. Each count may only go
        // down; a new literal or a new file with one fails the check.
        val radius = Regex("""RoundedCornerShape\(\s*[^)]*?\d+(?:\.\d+)?\.dp""")
        val alpha = Regex("""\balpha\s*=\s*(?:0x[0-9A-Fa-f]+|\d+(?:\.\d+)?f?)\b""")
        val alias = Regex(
            """StarveilColors\.(?:surfaceGlass|surfaceThin|surfaceSolid|glassBorder|hairline|divider|accentText|errText|accentWash|bgTop|bgMid|bgBottom)\b""",
        )

        val baseline = linkedMapOf<String, Int>()
        java.io.File(baselinePath).readLines().forEach { line ->
            val text = line.substringBefore('#').trim()
            if (text.isEmpty() || !text.contains('=')) return@forEach
            val (path, count) = text.split('=', limit = 2)
            baseline[path.trim()] = count.trim().toIntOrNull() ?: 0
        }

        val ratchet = linkedMapOf<String, Int>()
        java.io.File(ratchetPath).readLines().forEach { line ->
            val text = line.substringBefore('#').trim()
            if (text.isEmpty() || !text.contains('|') || !text.contains('=')) return@forEach
            val key = text.substringBefore('=')
            ratchet[key] = text.substringAfter('=').trim().toIntOrNull() ?: 0
        }

        val problems = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        val ratchetSeen = mutableSetOf<String>()

        sourceFiles.forEach { absolute ->
            val file = java.io.File(absolute)
            val path = file.relativeTo(java.io.File(rootPath)).invariantSeparatorsPath
            val isComponent = componentDirs.any { path.startsWith(it) }
            val isToken = tokenDirs.any { path.startsWith(it) }
            val source = file.readText()

            if (!isToken) {
                val dpCount = dp.findAll(source).count()
                if (dpCount > 0) {
                    seen += path
                    val allowed = baseline[path] ?: 0
                    if (dpCount > allowed) {
                        problems += "$path: $dpCount raw dp values, baseline allows $allowed " +
                            "(use StarveilSpacing / a shared component)"
                    }
                }
            }

            // z71 G2: no bare sp outside the type token table in production code.
            if (path != typographyPath && !path.contains("/src/test/")) {
                sp.findAll(source).forEach { match ->
                    val line = source.substring(0, match.range.first).count { it == '\n' } + 1
                    problems += "$path:$line: raw sp ${match.value} (use StarveilType)"
                }
            }

            if (!isComponent && path !in colorAllowed) {
                color.findAll(source).forEach { match ->
                    val line = source.substring(0, match.range.first).count { it == '\n' } + 1
                    problems += "$path:$line: literal colour ${match.value} (use StarveilColors)"
                }
            }

            listOf(
                Triple("radius", radius, "raw radius values (use StarveilShapes)"),
                Triple("alpha", alpha, "raw alpha literals (use a palette alpha or token)"),
                Triple("alias", alias, "retired colour alias (use the role directly)"),
            ).forEach { (kind, regex, message) ->
                val count = regex.findAll(source).count()
                if (count > 0) {
                    val key = "$kind|$path"
                    ratchetSeen += key
                    val allowed = ratchet[key] ?: 0
                    if (count > allowed) {
                        problems += "$path: $count $message, baseline allows $allowed"
                    }
                }
            }
        }

        // z71 G3: no repeated colour hex literals in the token tables.
        val hexSeen = mutableMapOf<String, String>()
        java.io.File(themeDirPath).listFiles { f -> f.isFile && f.name.endsWith(".kt") }
            ?.sortedBy { it.name }
            ?.forEach { file ->
                val rel = file.relativeTo(java.io.File(rootPath)).invariantSeparatorsPath
                hex.findAll(file.readText()).forEach { match ->
                    val value = match.groupValues[1].uppercase()
                    val first = hexSeen.putIfAbsent(value, rel)
                    if (first != null) {
                        problems += "$rel: duplicate colour value 0x$value (already defined in $first)"
                    }
                }
            }

        val stale = baseline.keys - seen
        if (stale.isNotEmpty()) {
            println("uiTokenCheck: ${stale.size} baseline entries are now clean (remove them to tighten the ratchet)")
        }
        val ratchetStale = ratchet.keys - ratchetSeen
        if (ratchetStale.isNotEmpty()) {
            println("uiTokenCheck: ${ratchetStale.size} ratchet baseline entries are now clean (remove them to tighten the ratchet)")
        }
        if (problems.isNotEmpty()) {
            throw GradleException(
                "Design-token check failed:\n" + problems.joinToString("\n") { "  - $it" },
            )
        }
        println("uiTokenCheck: ${seen.size} files with existing dp debt, all within baseline; no literal colours")
    }
}

/**
 * M1: one motion ruler.
 *
 * Every animation outside Motion.kt must reference the Motion object: no bare
 * `tween(`, `spring(`, `durationMillis`, easing literals, animation-use
 * `delay(`, and no `animate*AsState` / `AnimatedVisibility` / `Crossfade` /
 * `animateItem` call without an explicit animationSpec. M3 component internals
 * are not in this source tree.
 */
tasks.register("motionTokenCheck") {
    group = "verification"
    description = "Fails when an animation outside Motion.kt bypasses the Motion ruler."

    val rootPath = rootDir.absolutePath
    val motionFile = "core/ui/src/main/java/com/justnpcx/starveil/core/ui/theme/Motion.kt"
    val roots = listOf("app/src/main", "feature", "core/ui/src/main")
    val sourceFiles = roots.flatMap { root ->
        fileTree(root) {
            include("**/src/main/**/*.kt")
            exclude("**/build/**")
        }.files
    }.map { it.absolutePath }.sorted()
    inputs.files(sourceFiles)

    doLast {
        val root = java.io.File(rootPath)
        val banned = linkedMapOf(
            "durationMillis" to Regex("""\bdurationMillis\b"""),
            "tween(" to Regex("""\btween\s*\("""),
            "spring(" to Regex("""\bspring\s*\("""),
            "easing literal" to Regex(
                """\b(?:CubicBezierEasing|LinearEasing|FastOutSlowInEasing|LinearOutSlowInEasing|EaseInOut|EaseIn|EaseOut|Ease)\b""",
            ),
        )
        val problems = mutableListOf<String>()

        fun lineOf(source: String, index: Int): Int =
            source.substring(0, index).count { it == '\n' } + 1

        fun matchingParen(source: String, open: Int): Int {
            var depth = 0
            var i = open
            while (i < source.length) {
                when (source[i]) {
                    '(' -> depth++
                    ')' -> {
                        depth--
                        if (depth == 0) return i
                    }
                }
                i++
            }
            return source.length - 1
        }

        fun checkCall(
            source: String,
            path: String,
            regex: Regex,
            label: String,
            accepts: (String) -> Boolean,
        ) {
            regex.findAll(source).forEach { match ->
                val open = source.indexOf('(', match.range.first)
                if (open < 0) return@forEach
                val close = matchingParen(source, open)
                val body = source.substring(open, close + 1)
                if (!accepts(body)) {
                    problems += "$path:${lineOf(source, match.range.first)}: $label without explicit animationSpec"
                }
            }
        }

        sourceFiles.forEach { absolute ->
            val file = java.io.File(absolute)
            val path = file.relativeTo(root).invariantSeparatorsPath
            if (path == motionFile) return@forEach
            val source = file.readText()

            banned.forEach { (name, regex) ->
                regex.findAll(source).forEach { match ->
                    problems += "$path:${lineOf(source, match.range.first)}: $name (use Motion)"
                }
            }
            checkCall(
                source,
                path,
                Regex("""\banimate\w*AsState\s*\("""),
                "animate*AsState",
            ) { it.contains("animationSpec") }
            checkCall(
                source,
                path,
                Regex("""\bAnimatedVisibility\s*\("""),
                "AnimatedVisibility",
            ) { body ->
                body.contains("animationSpec") ||
                    body.contains("EnterTransition.None") ||
                    body.contains("ExitTransition.None")
            }
            checkCall(
                source,
                path,
                Regex("""\bCrossfade\s*\("""),
                "Crossfade",
            ) { it.contains("animationSpec") }
            checkCall(
                source,
                path,
                Regex("""\banimateItem\s*\("""),
                "animateItem",
            ) { it.contains("placementSpec") }
            checkCall(
                source,
                path,
                Regex("""\banimateScrollBy\s*\("""),
                "animateScrollBy",
            ) { it.contains("animationSpec") }
            checkCall(
                source,
                path,
                Regex("""\banimateScrollToItem\s*\("""),
                "animateScrollToItem",
            ) { it.contains("animationSpec") }
            checkCall(
                source,
                path,
                Regex("""\.animateTo\s*\("""),
                "Animatable.animateTo",
            ) { it.contains("Motion.") }
            checkCall(
                source,
                path,
                Regex("""\binfiniteRepeatable\s*\("""),
                "infiniteRepeatable",
            ) { it.contains("Motion.") }
            if (source.contains("androidx.compose.animation") || source.contains("Motion.")) {
                checkCall(
                    source,
                    path,
                    Regex("""\bdelay\s*\("""),
                    "delay",
                ) { body ->
                    body.contains("Motion.") ||
                        body.contains("HIGHLIGHT_MS") ||
                        body.contains("MESSAGE_VISIBLE_MS") ||
                        body.contains("STATUS_WORD_MIN_DWELL_MS")
                }
            }
        }

        if (problems.isNotEmpty()) {
            throw GradleException(
                "Motion token check failed:\n" + problems.joinToString("\n") { "  - $it" },
            )
        }
        println("motionTokenCheck: ${sourceFiles.size} files, all animations use Motion")
    }
}
