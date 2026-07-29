package za.co.warpdevelopment.assessment

import java.nio.file.Files
import java.nio.file.Path
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.extension
import kotlin.io.path.isRegularFile
import kotlin.io.path.name

private const val MAX_ZIP_BYTES = 5L * 1024 * 1024

class SubmissionArchive(private val projectRoot: Path) {
    fun create(cv: Path, dictionary: Path, destination: Path): Path {
        require(cv.isRegularFile() && cv.extension.equals("pdf", ignoreCase = true)) {
            "CV must be an existing PDF file."
        }
        require(dictionary.isRegularFile()) { "Dictionary file does not exist." }
        Files.createDirectories(destination.toAbsolutePath().parent)

        ZipOutputStream(Files.newOutputStream(destination)).use { zip ->
            addFile(zip, cv, "cv/${cv.name}")
            addFile(zip, dictionary, "dict.txt")
            sourceFiles().forEach { source ->
                addFile(zip, source, "source/${projectRoot.relativize(source).toString().replace('\\', '/')}")
            }
            listOf("README.md", "AI_ASSISTANCE.md").map(projectRoot::resolve)
                .filter(Path::isRegularFile)
                .forEach { addFile(zip, it, it.name) }
        }

        val size = Files.size(destination)
        check(size < MAX_ZIP_BYTES) { "ZIP is $size bytes; it must be smaller than 5 MiB." }
        return destination
    }

    fun base64(path: Path): String = Base64.getEncoder().encodeToString(Files.readAllBytes(path))

    private fun sourceFiles(): List<Path> =
        Files.walk(projectRoot).use { paths ->
            paths.filter(Path::isRegularFile)
                .filter {
                    val relative = projectRoot.relativize(it).toString().replace('\\', '/')
                    relative == "settings.gradle.kts" ||
                        relative == "build.gradle.kts" ||
                        relative == "gradle.properties" ||
                        relative == "gradle/libs.versions.toml" ||
                        relative == "cli/build.gradle.kts" ||
                        relative.startsWith("cli/src/")
                }
                .sorted()
                .toList()
        }

    private fun addFile(zip: ZipOutputStream, file: Path, entryName: String) {
        zip.putNextEntry(ZipEntry(entryName))
        Files.copy(file, zip)
        zip.closeEntry()
    }
}
