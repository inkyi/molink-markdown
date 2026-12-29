package com.inkyi.markdown.parser

import com.inkyi.markdown.core.SourceRange

private fun words(raw: String) = raw.split(' ').toSet()

private val kotlinWords = words("as break class continue do else false for fun if in interface is null object package return super this throw true try typealias typeof val var when while by catch constructor data enum finally import init internal open override private protected public sealed suspend inline abstract out companion const lateinit")
private val javaWords = words("abstract boolean break byte case catch char class const continue default do double else enum extends final finally float for if implements import instanceof int interface long native new null package private protected public record return short static super switch synchronized this throw throws true false try void volatile while var")
private val sqlWords = words("select from where as and or not in is null exists left right inner outer full cross join on by group having order asc desc distinct limit offset union all insert into values delete update set create alter drop table index primary key foreign references case when then else end count sum avg min max like between with true false")
private val jsonWords = words("true false null")

/** 在围栏正文范围内单向扫描，字符串与注释优先于内部关键字。 */
internal fun highlightCode(
    text: String,
    body: SourceRange,
    language: String,
    output: MutableList<SyntaxSpan>,
    check: () -> Unit,
) {
    val keywords = when (language.lowercase()) {
        "kt", "kts", "kotlin" -> kotlinWords
        "java" -> javaWords
        "sql", "mysql", "postgresql", "sqlite" -> sqlWords
        "json" -> jsonWords
        else -> return
    }
    val sql = keywords === sqlWords
    val json = keywords === jsonWords
    val end = body.endExclusive
    var i = body.start
    fun starts(s: String) = i + s.length <= end && text.startsWith(s, i)
    while (i < end) {
        check()
        val start = i
        val ch = text[i]
        val kind = when {
            !json && starts(if (sql) "--" else "//") -> {
                while (i < end && text[i] != '\n') i++
                SyntaxKind.COMMENT
            }
            !json && starts("/*") -> {
                i += 2
                while (i < end && !starts("*/")) i++
                i = minOf(end, i + 2)
                SyntaxKind.COMMENT
            }
            ch == '"' || (!json && ch == '\'') -> {
                val delimiter = if (!json && !sql && starts("\"\"\"")) "\"\"\"" else ch.toString()
                i += delimiter.length
                while (i < end) {
                    if (starts(delimiter)) {
                        i += delimiter.length
                        if (sql && starts(delimiter)) i++ else break
                    } else if (text[i] == '\\' && !sql) {
                        i = minOf(end, i + 2)
                    } else i++
                }
                SyntaxKind.STRING
            }
            ch.isDigit() -> {
                while (i < end && (text[i].isDigit() || text[i] == '.')) i++
                SyntaxKind.NUMBER
            }
            ch.isLetter() || ch == '_' -> {
                while (i < end && (text[i].isLetterOrDigit() || text[i] == '_')) i++
                val word = text.substring(start, i)
                if ((if (sql) word.lowercase() else word) !in keywords) continue
                SyntaxKind.KEYWORD
            }
            else -> {
                i++
                continue
            }
        }
        output.add(SyntaxSpan(kind, SourceRange(start, i)))
    }
}
