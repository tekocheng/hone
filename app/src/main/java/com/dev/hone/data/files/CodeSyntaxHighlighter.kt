package com.dev.hone.data.files

import java.util.Locale

enum class SyntaxLanguage {
    XML,
    JSON,
    MARKDOWN,
    CONFIG,
    SHELL,
    CODE,
    PLAIN,
}

enum class SyntaxTokenType {
    TAG,
    KEYWORD,
    ATTRIBUTE,
    STRING,
    NUMBER,
    COMMENT,
    INLINE_CODE,
    PUNCTUATION,
}

data class SyntaxToken(
    val start: Int,
    val end: Int,
    val type: SyntaxTokenType,
)

object CodeSyntaxHighlighter {
    private val SHELL_KEYWORDS = setOf(
        "if", "then", "else", "elif", "fi", "for", "in", "do", "done", "while", "until",
        "case", "esac", "function", "local", "export", "return", "exit", "echo", "printf",
        "set", "unset", "shift", "true", "false", "readonly",
    )

    private val CODE_KEYWORDS = setOf(
        "package", "import", "class", "object", "interface", "enum", "data", "sealed", "struct",
        "fun", "fn", "def", "function", "val", "var", "const", "let", "mut", "pub", "use",
        "public", "private", "protected", "internal", "override", "suspend", "inline", "static",
        "final", "abstract", "async", "await", "return", "if", "else", "when", "switch", "case",
        "for", "while", "do", "break", "continue", "try", "catch", "finally", "throw", "new",
        "true", "false", "null", "nil", "None", "True", "False", "this", "super", "self",
        "void", "int", "long", "float", "double", "boolean", "bool", "char", "byte", "short",
    )

    private val CONFIG_BOOLEANS = setOf("true", "false", "yes", "no", "on", "off", "null")

    fun detectLanguage(fileName: String): SyntaxLanguage {
        val lower = fileName.lowercase(Locale.US)
        val ext = lower.substringAfterLast('.', "").takeIf { lower.contains('.') }.orEmpty()
        return when {
            ext in setOf("xml", "html", "htm", "svg", "plist", "xhtml") -> SyntaxLanguage.XML
            ext == "json" -> SyntaxLanguage.JSON
            ext in setOf("md", "markdown") -> SyntaxLanguage.MARKDOWN
            ext in setOf("sh", "bash", "zsh", "rc") -> SyntaxLanguage.SHELL
            ext in setOf("prop", "ini", "cfg", "conf", "yml", "yaml", "toml", "properties", "env") ||
                lower in setOf("build.prop", "hosts", "fstab", "makefile") -> SyntaxLanguage.CONFIG
            ext in setOf("kt", "kts", "java", "py", "js", "ts", "c", "h", "cpp", "hpp", "rs", "go", "gradle", "css") ->
                SyntaxLanguage.CODE
            else -> SyntaxLanguage.PLAIN
        }
    }

    fun tokenizeLine(line: String, language: SyntaxLanguage): List<SyntaxToken> {
        if (line.isEmpty() || language == SyntaxLanguage.PLAIN) return emptyList()
        return when (language) {
            SyntaxLanguage.XML -> tokenizeXml(line)
            SyntaxLanguage.JSON -> tokenizeJson(line)
            SyntaxLanguage.MARKDOWN -> tokenizeMarkdown(line)
            SyntaxLanguage.CONFIG -> tokenizeConfig(line)
            SyntaxLanguage.SHELL -> tokenizeShell(line)
            SyntaxLanguage.CODE -> tokenizeCode(line)
            SyntaxLanguage.PLAIN -> emptyList()
        }
    }

    private fun tokenizeXml(s: String): List<SyntaxToken> {
        val out = ArrayList<SyntaxToken>()
        val len = s.length
        var i = 0
        while (i < len) {
            when {
                s.startsWith("<!--", i) -> {
                    val end = s.indexOf("-->", i + 4).let { if (it >= 0) it + 3 else len }
                    out += SyntaxToken(i, end, SyntaxTokenType.COMMENT)
                    i = end
                }
                s[i] == '<' -> {
                    val closeSlash = i + 1 < len && s[i + 1] == '/'
                    val special = i + 1 < len && (s[i + 1] == '?' || s[i + 1] == '!')
                    val openEnd = if (closeSlash || special) i + 2 else i + 1
                    out += SyntaxToken(i, openEnd, SyntaxTokenType.PUNCTUATION)
                    i = openEnd
                    val nameStart = i
                    while (i < len && isXmlNameChar(s[i])) i++
                    if (i > nameStart) {
                        out += SyntaxToken(nameStart, i, if (special) SyntaxTokenType.KEYWORD else SyntaxTokenType.TAG)
                    }
                    // Scan attributes until '>'
                    while (i < len && s[i] != '>') {
                        when {
                            s[i].isWhitespace() -> i++
                            s[i] == '"' || s[i] == '\'' -> {
                                val end = scanQuoted(s, i)
                                out += SyntaxToken(i, end, SyntaxTokenType.STRING)
                                i = end
                            }
                            s[i] == '=' || s[i] == '/' || s[i] == '?' -> {
                                out += SyntaxToken(i, i + 1, SyntaxTokenType.PUNCTUATION)
                                i++
                            }
                            isXmlNameChar(s[i]) -> {
                                val attrStart = i
                                while (i < len && isXmlNameChar(s[i])) i++
                                out += SyntaxToken(attrStart, i, SyntaxTokenType.ATTRIBUTE)
                            }
                            else -> i++
                        }
                    }
                    if (i < len && s[i] == '>') {
                        out += SyntaxToken(i, i + 1, SyntaxTokenType.PUNCTUATION)
                        i++
                    }
                }
                s[i] == '&' -> {
                    val semi = s.indexOf(';', i + 1)
                    if (semi in (i + 2)..(i + 10)) {
                        out += SyntaxToken(i, semi + 1, SyntaxTokenType.NUMBER)
                        i = semi + 1
                    } else {
                        i++
                    }
                }
                else -> i++
            }
        }
        return out
    }

    private fun tokenizeJson(s: String): List<SyntaxToken> {
        val out = ArrayList<SyntaxToken>()
        val len = s.length
        var i = 0
        while (i < len) {
            val ch = s[i]
            when {
                ch == '"' -> {
                    val end = scanQuoted(s, i)
                    var look = end
                    while (look < len && s[look].isWhitespace()) look++
                    val isKey = look < len && s[look] == ':'
                    out += SyntaxToken(i, end, if (isKey) SyntaxTokenType.ATTRIBUTE else SyntaxTokenType.STRING)
                    i = end
                }
                ch in "{}[]:," -> {
                    out += SyntaxToken(i, i + 1, SyntaxTokenType.PUNCTUATION)
                    i++
                }
                ch == '-' || ch.isDigit() -> {
                    val end = scanNumber(s, i)
                    if (end > i) {
                        out += SyntaxToken(i, end, SyntaxTokenType.NUMBER)
                        i = end
                    } else {
                        i++
                    }
                }
                ch.isLetter() -> {
                    val start = i
                    while (i < len && s[i].isLetter()) i++
                    val word = s.substring(start, i)
                    if (word == "true" || word == "false" || word == "null") {
                        out += SyntaxToken(start, i, SyntaxTokenType.KEYWORD)
                    }
                }
                else -> i++
            }
        }
        return out
    }

    private fun tokenizeMarkdown(s: String): List<SyntaxToken> {
        val trimmed = s.trimStart()
        val lead = s.length - trimmed.length
        if (trimmed.startsWith("#")) {
            val hashes = trimmed.takeWhile { it == '#' }.length
            if (hashes in 1..6 && (trimmed.length == hashes || trimmed[hashes] == ' ')) {
                return listOf(SyntaxToken(lead, s.length, SyntaxTokenType.TAG))
            }
        }
        if (trimmed == "---" || trimmed == "***" || trimmed == "___" || trimmed.startsWith("```")) {
            return listOf(SyntaxToken(lead, s.length, SyntaxTokenType.PUNCTUATION))
        }
        val out = ArrayList<SyntaxToken>()
        var i = lead
        val len = s.length
        // Bullet or ordered list marker
        if (trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("+ ")) {
            out += SyntaxToken(lead, lead + 1, SyntaxTokenType.PUNCTUATION)
            i = lead + 2
        } else if (lead == 0) {
            // YAML frontmatter / metadata "key: value"
            val colon = s.indexOf(':')
            if (colon in 1..28 && s.substring(0, colon).all { it.isLetterOrDigit() || it == '_' || it == '-' }) {
                if (colon + 1 == len || s[colon + 1] == ' ') {
                    out += SyntaxToken(0, colon, SyntaxTokenType.ATTRIBUTE)
                    out += SyntaxToken(colon, colon + 1, SyntaxTokenType.PUNCTUATION)
                    i = colon + 1
                }
            }
        }
        while (i < len) {
            when {
                s[i] == '`' -> {
                    val end = s.indexOf('`', i + 1)
                    if (end > i) {
                        out += SyntaxToken(i, end + 1, SyntaxTokenType.INLINE_CODE)
                        i = end + 1
                    } else {
                        i++
                    }
                }
                s.startsWith("**", i) -> {
                    val end = s.indexOf("**", i + 2)
                    if (end > i + 2) {
                        out += SyntaxToken(i, end + 2, SyntaxTokenType.KEYWORD)
                        i = end + 2
                    } else {
                        i += 2
                    }
                }
                s.startsWith("https://", i) || s.startsWith("http://", i) -> {
                    val start = i
                    while (i < len && !s[i].isWhitespace() && s[i] !in ")]>\"'") i++
                    out += SyntaxToken(start, i, SyntaxTokenType.STRING)
                }
                else -> i++
            }
        }
        return out
    }

    private fun tokenizeConfig(s: String): List<SyntaxToken> {
        val trimmed = s.trimStart()
        val lead = s.length - trimmed.length
        if (trimmed.startsWith("#") || trimmed.startsWith(";")) {
            return listOf(SyntaxToken(lead, s.length, SyntaxTokenType.COMMENT))
        }
        if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
            return listOf(SyntaxToken(lead, s.length, SyntaxTokenType.TAG))
        }
        val out = ArrayList<SyntaxToken>()
        val len = s.length
        var i = lead
        val eqIdx = s.indexOf('=', i)
        val colonIdx = s.indexOf(':', i)
        val sepIdx = listOf(eqIdx, colonIdx).filter { it > i }.minOrNull() ?: -1
        if (sepIdx > i) {
            out += SyntaxToken(i, sepIdx, SyntaxTokenType.ATTRIBUTE)
            out += SyntaxToken(sepIdx, sepIdx + 1, SyntaxTokenType.PUNCTUATION)
            i = sepIdx + 1
        }
        while (i < len) {
            val ch = s[i]
            when {
                ch == '#' && (i == 0 || s[i - 1].isWhitespace()) -> {
                    out += SyntaxToken(i, len, SyntaxTokenType.COMMENT)
                    return out
                }
                ch == '"' || ch == '\'' -> {
                    val end = scanQuoted(s, i)
                    out += SyntaxToken(i, end, SyntaxTokenType.STRING)
                    i = end
                }
                ch.isDigit() && (i == 0 || !s[i - 1].isLetterOrDigit()) -> {
                    val end = scanNumber(s, i)
                    if (end > i && (end == len || !s[end].isLetter())) {
                        out += SyntaxToken(i, end, SyntaxTokenType.NUMBER)
                        i = end
                    } else {
                        i++
                    }
                }
                ch.isLetter() -> {
                    val start = i
                    while (i < len && (s[i].isLetterOrDigit() || s[i] == '_')) i++
                    val word = s.substring(start, i).lowercase(Locale.US)
                    if (word in CONFIG_BOOLEANS) {
                        out += SyntaxToken(start, i, SyntaxTokenType.KEYWORD)
                    }
                }
                else -> i++
            }
        }
        return out
    }

    private fun tokenizeShell(s: String): List<SyntaxToken> {
        val out = ArrayList<SyntaxToken>()
        val len = s.length
        var i = 0
        while (i < len) {
            val ch = s[i]
            when {
                ch == '#' && (i == 0 || s[i - 1].isWhitespace() || s[i - 1] == ';') -> {
                    out += SyntaxToken(i, len, SyntaxTokenType.COMMENT)
                    return out
                }
                ch == '"' || ch == '\'' -> {
                    val end = scanQuoted(s, i)
                    out += SyntaxToken(i, end, SyntaxTokenType.STRING)
                    i = end
                }
                ch == '$' -> {
                    val start = i
                    i++
                    if (i < len && s[i] == '{') {
                        val close = s.indexOf('}', i + 1)
                        i = if (close > i) close + 1 else len
                    } else {
                        while (i < len && (s[i].isLetterOrDigit() || s[i] == '_' || s[i] in "?$#@*!")) i++
                    }
                    out += SyntaxToken(start, i, SyntaxTokenType.INLINE_CODE)
                }
                ch.isLetter() || ch == '_' -> {
                    val start = i
                    while (i < len && (s[i].isLetterOrDigit() || s[i] == '_')) i++
                    if (s.substring(start, i) in SHELL_KEYWORDS) {
                        out += SyntaxToken(start, i, SyntaxTokenType.KEYWORD)
                    }
                }
                ch.isDigit() && (i == 0 || !s[i - 1].isLetterOrDigit()) -> {
                    val end = scanNumber(s, i)
                    if (end > i) {
                        out += SyntaxToken(i, end, SyntaxTokenType.NUMBER)
                        i = end
                    } else {
                        i++
                    }
                }
                else -> i++
            }
        }
        return out
    }

    private fun tokenizeCode(s: String): List<SyntaxToken> {
        val out = ArrayList<SyntaxToken>()
        val len = s.length
        var i = 0
        while (i < len) {
            val ch = s[i]
            when {
                s.startsWith("//", i) || (ch == '#' && (i == 0 || s[i - 1].isWhitespace())) -> {
                    out += SyntaxToken(i, len, SyntaxTokenType.COMMENT)
                    return out
                }
                s.startsWith("/*", i) -> {
                    val end = s.indexOf("*/", i + 2).let { if (it >= 0) it + 2 else len }
                    out += SyntaxToken(i, end, SyntaxTokenType.COMMENT)
                    i = end
                }
                ch == '"' || ch == '\'' || ch == '`' -> {
                    val end = scanQuoted(s, i)
                    out += SyntaxToken(i, end, SyntaxTokenType.STRING)
                    i = end
                }
                ch == '@' && i + 1 < len && s[i + 1].isLetter() -> {
                    val start = i
                    i++
                    while (i < len && (s[i].isLetterOrDigit() || s[i] == '_')) i++
                    out += SyntaxToken(start, i, SyntaxTokenType.ATTRIBUTE)
                }
                ch.isLetter() || ch == '_' -> {
                    val start = i
                    while (i < len && (s[i].isLetterOrDigit() || s[i] == '_')) i++
                    if (s.substring(start, i) in CODE_KEYWORDS) {
                        out += SyntaxToken(start, i, SyntaxTokenType.KEYWORD)
                    }
                }
                ch.isDigit() && (i == 0 || !s[i - 1].isLetterOrDigit()) -> {
                    val end = scanNumber(s, i)
                    if (end > i) {
                        out += SyntaxToken(i, end, SyntaxTokenType.NUMBER)
                        i = end
                    } else {
                        i++
                    }
                }
                else -> i++
            }
        }
        return out
    }

    private fun isXmlNameChar(ch: Char): Boolean =
        ch.isLetterOrDigit() || ch == '_' || ch == '-' || ch == ':' || ch == '.'

    private fun scanQuoted(s: String, start: Int): Int {
        val quote = s[start]
        var i = start + 1
        val len = s.length
        while (i < len) {
            val c = s[i]
            if (c == '\\' && quote != '\'' && i + 1 < len) {
                i += 2
            } else if (c == quote) {
                return i + 1
            } else {
                i++
            }
        }
        return len
    }

    private fun scanNumber(s: String, start: Int): Int {
        var i = start
        val len = s.length
        if (i < len && s[i] == '-') i++
        val digitStart = i
        if (i + 1 < len && s[i] == '0' && (s[i + 1] == 'x' || s[i + 1] == 'X')) {
            i += 2
            while (i < len && (s[i].isDigit() || s[i] in 'a'..'f' || s[i] in 'A'..'F' || s[i] == '_')) i++
            return if (i > digitStart + 2) i else start
        }
        while (i < len && (s[i].isDigit() || s[i] == '_')) i++
        if (i == digitStart) return start
        if (i + 1 < len && s[i] == '.' && s[i + 1].isDigit()) {
            i++
            while (i < len && (s[i].isDigit() || s[i] == '_')) i++
        }
        return i
    }
}
