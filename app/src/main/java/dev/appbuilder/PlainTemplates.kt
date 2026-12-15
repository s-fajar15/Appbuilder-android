package dev.appbuilder

/** A project that is not an Android Gradle project: just files to edit, with an optional command to run them. */
class PlainTemplate(val id: String, val label: String, val language: String, val main: String, val run: String, val files: (String) -> Map<String, String>)

class Detected(val language: String, val run: String, val main: String)

/** Templates for non-Android projects, and detection of what an imported folder contains. Pure Kotlin, no Android classes. */
object PlainTemplates {
    private fun slug(name: String) = name.trim().lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifEmpty { "app" }
    private fun ident(name: String) = slug(name).replace('-', '_')
    private const val GIT = "build/\nnode_modules/\n__pycache__/\n*.pyc\ntarget/\n.env\n"

    val all: List<PlainTemplate> = listOf(
        PlainTemplate("python", "Python", "Python", "main.py", "python main.py") { n ->
            linkedMapOf(
                "main.py" to "def main():\n    print(\"Hello from $n\")\n\n\nif __name__ == \"__main__\":\n    main()\n",
                "requirements.txt" to "",
                "README.md" to "# $n\n\nRun: `python main.py`\n",
                ".gitignore" to GIT,
            )
        },
        PlainTemplate("web", "Web", "Web", "index.html", "") { n ->
            linkedMapOf(
                "index.html" to "<!doctype html>\n<html lang=\"en\">\n<head>\n  <meta charset=\"utf-8\">\n  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n  <title>$n</title>\n  <link rel=\"stylesheet\" href=\"style.css\">\n</head>\n<body>\n  <h1>$n</h1>\n  <button id=\"hello\">Say hello</button>\n  <script src=\"script.js\"></script>\n</body>\n</html>\n",
                "style.css" to "body {\n  font-family: system-ui, sans-serif;\n  margin: 2rem;\n}\n\nbutton {\n  padding: 0.6rem 1.2rem;\n  border-radius: 1.5rem;\n  border: 0;\n}\n",
                "script.js" to "document.getElementById(\"hello\").addEventListener(\"click\", () => {\n  alert(\"Hello from $n\");\n});\n",
                ".gitignore" to GIT,
            )
        },
        PlainTemplate("node", "JavaScript", "JavaScript", "index.js", "node index.js") { n ->
            linkedMapOf(
                "index.js" to "console.log(\"Hello from $n\");\n",
                "package.json" to "{\n  \"name\": \"${slug(n)}\",\n  \"version\": \"1.0.0\",\n  \"main\": \"index.js\",\n  \"scripts\": { \"start\": \"node index.js\" }\n}\n",
                "README.md" to "# $n\n\nRun: `node index.js`\n",
                ".gitignore" to GIT,
            )
        },
        PlainTemplate("c", "C", "C", "main.c", "gcc main.c -o main && ./main") { n ->
            linkedMapOf(
                "main.c" to "#include <stdio.h>\n\nint main(void) {\n    printf(\"Hello from $n\\n\");\n    return 0;\n}\n",
                "README.md" to "# $n\n\nBuild and run: `gcc main.c -o main && ./main`\n",
                ".gitignore" to "main\n*.o\n",
            )
        },
        PlainTemplate("cpp", "C++", "C++", "main.cpp", "g++ main.cpp -o main && ./main") { n ->
            linkedMapOf(
                "main.cpp" to "#include <iostream>\n\nint main() {\n    std::cout << \"Hello from $n\" << std::endl;\n    return 0;\n}\n",
                "README.md" to "# $n\n\nBuild and run: `g++ main.cpp -o main && ./main`\n",
                ".gitignore" to "main\n*.o\n",
            )
        },
        PlainTemplate("go", "Go", "Go", "main.go", "go run .") { n ->
            linkedMapOf(
                "main.go" to "package main\n\nimport \"fmt\"\n\nfunc main() {\n\tfmt.Println(\"Hello from $n\")\n}\n",
                "go.mod" to "module ${slug(n)}\n\ngo 1.22\n",
                ".gitignore" to GIT,
            )
        },
        PlainTemplate("rust", "Rust", "Rust", "src/main.rs", "cargo run") { n ->
            linkedMapOf(
                "src/main.rs" to "fn main() {\n    println!(\"Hello from $n\");\n}\n",
                "Cargo.toml" to "[package]\nname = \"${slug(n)}\"\nversion = \"0.1.0\"\nedition = \"2021\"\n",
                ".gitignore" to "target/\n",
            )
        },
        PlainTemplate("shell", "Shell", "Shell", "main.sh", "sh main.sh") { n ->
            linkedMapOf(
                "main.sh" to "#!/bin/sh\necho \"Hello from $n\"\n",
                "README.md" to "# $n\n\nRun: `sh main.sh`\n",
            )
        },
        PlainTemplate("lua", "Lua", "Lua", "main.lua", "lua main.lua") { n ->
            linkedMapOf(
                "main.lua" to "print(\"Hello from $n\")\n",
                "README.md" to "# $n\n\nRun: `lua main.lua`\n",
            )
        },
        PlainTemplate("flutter", "Flutter", "Flutter", "lib/main.dart", "flutter build apk") { n ->
            val id = Pubspec.packageName(n)
            linkedMapOf(
                "pubspec.yaml" to "name: $id\ndescription: \"$n, a Flutter app.\"\npublish_to: \"none\"\nversion: 1.0.0+1\n\nenvironment:\n  sdk: ^3.0.0\n\ndependencies:\n  flutter:\n    sdk: flutter\n\ndev_dependencies:\n  flutter_test:\n    sdk: flutter\n  flutter_lints: ^3.0.0\n\nflutter:\n  uses-material-design: true\n",
                "lib/main.dart" to "import 'package:flutter/material.dart';\n\nvoid main() {\n  runApp(const MyApp());\n}\n\nclass MyApp extends StatelessWidget {\n  const MyApp({super.key});\n\n  @override\n  Widget build(BuildContext context) {\n    return MaterialApp(\n      title: '$n',\n      theme: ThemeData(colorSchemeSeed: Colors.teal, useMaterial3: true),\n      home: const HomePage(),\n    );\n  }\n}\n\nclass HomePage extends StatefulWidget {\n  const HomePage({super.key});\n\n  @override\n  State<HomePage> createState() => _HomePageState();\n}\n\nclass _HomePageState extends State<HomePage> {\n  int _count = 0;\n\n  @override\n  Widget build(BuildContext context) {\n    return Scaffold(\n      appBar: AppBar(title: const Text('$n')),\n      body: Center(\n        child: Text('Pressed \$_count times', style: Theme.of(context).textTheme.headlineSmall),\n      ),\n      floatingActionButton: FloatingActionButton(\n        onPressed: () => setState(() => _count++),\n        child: const Icon(Icons.add),\n      ),\n    );\n  }\n}\n",
                "test/widget_test.dart" to "import 'package:flutter_test/flutter_test.dart';\nimport 'package:$id/main.dart';\n\nvoid main() {\n  testWidgets('counter increments', (tester) async {\n    await tester.pumpWidget(const MyApp());\n    expect(find.text('Pressed 0 times'), findsOneWidget);\n    await tester.tap(find.byIcon(Icons.add));\n    await tester.pump();\n    expect(find.text('Pressed 1 times'), findsOneWidget);\n  });\n}\n",
                "analysis_options.yaml" to "include: package:flutter_lints/flutter.yaml\n",
                "README.md" to "# $n\n\nA Flutter app.\n\nBuild: `flutter build apk`\n\nThe android/ folder is created on the first build.\n",
                ".gitignore" to ".dart_tool/\n.packages\nbuild/\n.flutter-plugins\n.flutter-plugins-dependencies\n*.iml\n.idea/\nandroid/.gradle/\nandroid/local.properties\nandroid/app/debug\nandroid/app/profile\nandroid/app/release\n",
            )
        },
        PlainTemplate("dart", "Dart", "Dart", "bin/main.dart", "dart run") { n ->
            val id = Pubspec.packageName(n)
            linkedMapOf(
                "pubspec.yaml" to "name: $id\ndescription: \"$n, a Dart command-line app.\"\nversion: 1.0.0\n\nenvironment:\n  sdk: ^3.0.0\n\ndev_dependencies:\n  lints: ^3.0.0\n  test: ^1.24.0\n",
                "bin/main.dart" to "import 'package:$id/$id.dart';\n\nvoid main(List<String> arguments) {\n  print(greeting(arguments.isEmpty ? '$n' : arguments.first));\n}\n",
                "lib/$id.dart" to "String greeting(String name) => 'Hello from \$name';\n",
                "test/${id}_test.dart" to "import 'package:$id/$id.dart';\nimport 'package:test/test.dart';\n\nvoid main() {\n  test('greeting', () {\n    expect(greeting('Dart'), 'Hello from Dart');\n  });\n}\n",
                "analysis_options.yaml" to "include: package:lints/recommended.yaml\n",
                "README.md" to "# $n\n\nRun: `dart run`\n\nTest: `dart test`\n",
                ".gitignore" to ".dart_tool/\n.packages\nbuild/\n",
            )
        },
        PlainTemplate("blank", "Blank", "Text", "README.md", "") { n ->
            linkedMapOf("README.md" to "# $n\n")
        },
    )

    fun byLanguage(l: String): PlainTemplate? = all.firstOrNull { it.language == l }

    /** Files of a new plain project. */
    fun files(t: PlainTemplate, name: String): Map<String, String> = t.files(name.trim())

    private val byExt = mapOf(
        "py" to "Python", "js" to "JavaScript", "mjs" to "JavaScript", "ts" to "TypeScript", "c" to "C", "h" to "C",
        "cpp" to "C++", "cc" to "C++", "hpp" to "C++", "go" to "Go", "rs" to "Rust", "sh" to "Shell", "lua" to "Lua",
        "rb" to "Ruby", "php" to "PHP", "swift" to "Swift", "dart" to "Dart", "cs" to "C#", "html" to "Web", "css" to "Web",
    )
    private val mains = mapOf(
        "Python" to listOf("main.py", "app.py", "__main__.py", "run.py"), "JavaScript" to listOf("index.js", "main.js", "app.js", "server.js"),
        "TypeScript" to listOf("index.ts", "main.ts"), "C" to listOf("main.c"), "C++" to listOf("main.cpp", "main.cc"),
        "Go" to listOf("main.go"), "Rust" to listOf("src/main.rs"), "Shell" to listOf("main.sh", "run.sh"), "Lua" to listOf("main.lua"),
        "Ruby" to listOf("main.rb", "app.rb"), "PHP" to listOf("index.php", "main.php"), "Web" to listOf("index.html"),
    )

    /** Longest folder every file sits under ("" or "name/"), so a ZIP of one folder imports without the extra level. */
    fun commonPrefix(names: List<String>): String {
        val files = names.filter { it.isNotEmpty() && !it.endsWith("/") }
        if (files.isEmpty()) return ""
        val first = files.first().substringBefore('/', "")
        if (first.isEmpty() || files.any { !it.startsWith("$first/") }) return ""
        return "$first/"
    }

    /** What an imported folder is, from its file names (paths relative to the project). Null when there are no files. */
    fun detect(names: List<String>, read: (String) -> String? = { null }): Detected? {
        val files = names.filter { it.isNotEmpty() && !it.endsWith("/") && !it.substringAfterLast('/').startsWith(".") }
        if (files.isEmpty()) return null
        if ("pubspec.yaml" in files) {
            val info = Pubspec.parse(runCatching { read("pubspec.yaml") }.getOrNull().orEmpty())
            val flutter = info.flutter || (info.name == null && files.any { it.startsWith("android/") || it.startsWith("ios/") })
            if (flutter) return Detected("Flutter", "flutter build apk", if ("lib/main.dart" in files) "lib/main.dart" else files.firstOrNull { it.endsWith(".dart") } ?: "pubspec.yaml")
            val main = listOfNotNull(info.name?.let { "bin/$it.dart" }, "bin/main.dart").firstOrNull { it in files }
                ?: files.filter { it.startsWith("bin/") && it.endsWith(".dart") }.minOrNull() ?: files.firstOrNull { it.endsWith(".dart") } ?: "pubspec.yaml"
            return Detected("Dart", "dart run", main)
        }
        val count = HashMap<String, Int>()
        for (f in files) {
            val l = byExt[f.substringAfterLast('.', "").lowercase()] ?: continue
            count[l] = (count[l] ?: 0) + 1
        }
        // A page with only scripts and styles is a web project even when .js files outnumber the HTML.
        val lang = when {
            "Web" in count && files.any { it.endsWith("index.html") } && count.keys.all { it == "Web" || it == "JavaScript" } -> "Web"
            else -> count.maxByOrNull { it.value }?.key
        } ?: return Detected("Text", "", files.firstOrNull { it.endsWith(".md", true) } ?: files.first())
        val main = mains[lang].orEmpty().firstOrNull { m -> files.any { it == m } }
            ?: files.filter { byExt[it.substringAfterLast('.', "").lowercase()] == lang }.minByOrNull { it.count { c -> c == '/' } } ?: files.first()
        val has = { n: String -> files.any { it == n } }
        val run = when (lang) {
            "Python" -> "python $main"
            "JavaScript" -> if (has("package.json")) "npm start" else "node $main"
            "TypeScript" -> "npx tsx $main"
            "C" -> "gcc $main -o main && ./main"
            "C++" -> "g++ $main -o main && ./main"
            "Go" -> "go run ."
            "Dart" -> "dart run $main"
            "Rust" -> if (has("Cargo.toml")) "cargo run" else "rustc $main && ./${main.substringAfterLast('/').substringBeforeLast('.')}"
            "Shell" -> "sh $main"
            "Lua" -> "lua $main"
            "Ruby" -> "ruby $main"
            "PHP" -> "php $main"
            else -> ""
        }
        return Detected(lang, run, main)
    }
}
