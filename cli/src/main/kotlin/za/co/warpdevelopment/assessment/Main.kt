package za.co.warpdevelopment.assessment

import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.absolute

fun main(args: Array<String>) {
    runCatching { execute(args.toList()) }
        .onFailure {
            System.err.println("Error: ${it.message}")
            kotlin.system.exitProcess(1)
        }
}

private fun execute(arguments: List<String>) {
    val options = CliOptions.parse(arguments)
    val root = options.path("project-root", Path.of("").absolute())
    val dictionaryPath = root.resolve("dict.txt")
    val outputPath = options.path("output", root.resolve("out/warp-submission.zip"))
    val dictionary = PasswordDictionary()

    when (options.command) {
        "prepare" -> {
            val count = dictionary.writeTo(dictionaryPath)
            val archive = SubmissionArchive(root).create(options.requiredPath("cv"), dictionaryPath, outputPath)
            println("Prepared $count candidates and archive: $archive (${Files.size(archive)} bytes)")
        }
        "authenticate" -> {
            println("Trying generated candidates at a maximum of 8 requests/second...")
            WarpApiClient().authenticate("John", dictionary.generate())
            println("Authentication succeeded. The temporary URL is intentionally not printed.")
        }
        "submit", "run" -> {
            val archiveBuilder = SubmissionArchive(root)
            val uploadUri = if (options.command == "run") {
                dictionary.writeTo(dictionaryPath)
                archiveBuilder.create(options.requiredPath("cv"), dictionaryPath, outputPath)
                println("Archive verified. Authenticating at a maximum of 8 requests/second...")
                WarpApiClient().authenticate("John", dictionary.generate())
            } else {
                URI.create(System.getenv("WARP_UPLOAD_URL") ?: error("Set WARP_UPLOAD_URL for submit."))
            }
            if (options.command == "submit") check(Files.isRegularFile(outputPath)) {
                "Archive not found. Run prepare first."
            }
            val payload = SubmissionPayload(
                data = archiveBuilder.base64(outputPath),
                name = options.required("name"),
                surname = options.required("surname"),
                email = options.required("email"),
            )
            println("Ready to upload ${Files.size(outputPath)} bytes.")
            if (!options.flag("yes")) {
                print("Type SUBMIT to perform the single upload request: ")
                check(readlnOrNull() == "SUBMIT") { "Upload cancelled." }
            }
            val response = WarpApiClient().upload(uploadUri, payload)
            println("Upload successful: ${response.take(300)}")
        }
        else -> printUsage()
    }
}

private data class CliOptions(
    val command: String,
    val values: Map<String, String>,
    val flags: Set<String>,
) {
    fun required(name: String): String = (
        values[name] ?: System.getenv("WARP_${name.uppercase().replace('-', '_')}")
    )?.takeIf(String::isNotBlank)
        ?: error("Missing required option --$name.")
    fun requiredPath(name: String): Path = Path.of(required(name)).toAbsolutePath().normalize()
    fun path(name: String, default: Path): Path =
        values[name]?.let { Path.of(it).toAbsolutePath().normalize() } ?: default
    fun flag(name: String): Boolean = name in flags

    companion object {
        fun parse(args: List<String>): CliOptions {
            if (args.isEmpty()) return CliOptions("help", emptyMap(), emptySet())
            val values = mutableMapOf<String, String>()
            val flags = mutableSetOf<String>()
            var index = 1
            while (index < args.size) {
                val token = args[index]
                require(token.startsWith("--")) { "Unexpected argument: $token" }
                val name = token.removePrefix("--")
                if (name == "yes") {
                    flags += name
                    index++
                } else {
                    require(index + 1 < args.size) { "Missing value for $token." }
                    values[name] = args[index + 1]
                    index += 2
                }
            }
            return CliOptions(args.first(), values, flags)
        }
    }
}

private fun printUsage() = println(
    """
    Warp Password API Assessment

    prepare --cv <file.pdf> [--output <submission.zip>]
    authenticate
    run --cv <file.pdf> --name <name> --surname <surname> --email <email> [--yes]
    submit --output <submission.zip> --name <name> --surname <surname> --email <email> [--yes]

    `submit` reads the temporary URL from WARP_UPLOAD_URL.
    `run` authenticates and uploads without exposing the temporary URL.
    """.trimIndent(),
)
