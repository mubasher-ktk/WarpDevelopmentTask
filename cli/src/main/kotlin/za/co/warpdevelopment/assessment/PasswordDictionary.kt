package za.co.warpdevelopment.assessment

import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path

class PasswordDictionary {
    private val source = "password"
    private val substitutions = mapOf('a' to '@', 's' to '5', 'o' to '0')

    fun generate(): Sequence<String> = sequence {
        val candidate = CharArray(source.length)

        suspend fun SequenceScope<String>.visit(index: Int) {
            if (index == source.length) {
                yield(candidate.concatToString())
                return
            }
            val letter = source[index]
            val choices = buildList {
                add(letter.lowercaseChar())
                add(letter.uppercaseChar())
                substitutions[letter]?.let(::add)
            }
            for (choice in choices) {
                candidate[index] = choice
                visit(index + 1)
            }
        }

        visit(0)
    }

    fun writeTo(path: Path): Int {
        Files.createDirectories(path.toAbsolutePath().parent)
        Files.newBufferedWriter(path, StandardCharsets.UTF_8).use { writer ->
            var count = 0
            generate().forEach {
                writer.appendLine(it)
                count++
            }
            return count
        }
    }
}
