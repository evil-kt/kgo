// Compare matches, options, capture ranges and zero-width progress on
// both Kotlin implementations. Group output by input family to make
// differences reproducible without including raw control characters.
private val options = listOf(
    RegexOption.IGNORE_CASE, RegexOption.MULTILINE, RegexOption.DOT_MATCHES_ALL,
    RegexOption.LITERAL, RegexOption.COMMENTS, RegexOption.UNIX_LINES, RegexOption.CANON_EQ
)

private fun flags(mask: Int): Set<RegexOption> =
    options.filterIndexed { i, _ -> (mask and (1 shl i)) != 0 }.toSet()

private fun testOne(re: Regex?, text: String): String {
    if (re == null) return "invalid"
    return try {
        val fields = StringBuilder()
        var effective = 0
        val active = re.options
        for (i in options.indices) {
            if (options[i] in active) effective = effective or (1 shl i)
        }
        fields.append(effective).append('|').append(re.matches(text))
        fields.append('|').append(re.containsMatchIn(text))
        for (hit in re.findAll(text).take(40)) {
            fields.append('|').append(hit.range.first).append(':').append(hit.range.last + 1)
            for (i in 1 until hit.groups.size) {
                val g = hit.groups[i]
                if (g == null) fields.append(",-")
                else fields.append(',').append(g.range.first).append(':').append(g.range.last + 1)
            }
        }
        fields.toString()
    } catch (_: IllegalArgumentException) {
        "invalid"
    }
}

private var serial = 0
private var comparisons = 0
private fun compare(texts: List<String>, patterns: List<String>, masks: List<Int>) {
    for (pattern in patterns) for (mask in masks) {
        val re = try { Regex(pattern, flags(mask)) } catch (_: IllegalArgumentException) { null }
        val results = texts.map { testOne(re, it) }
        comparisons += results.size
        println("$serial " + results.joinToString(";"))
        serial++
    }
}

fun main() {
    val standard = listOf(
        "", "x", "a", "aa", "a\n", "\nx\n", "a\rb", "a\r\nb", "a\r\n", "a\u0085b", "x\u2028", "a\u2029b", "\n",
        "\r\n", "\r", "\t", "\u000b", "\u000c", "\u00a0", "\u2007", "\u00e9", "中", "🙂", "İıI", "a1", "aabcdeabc",
        "ab2 abab", "aa12ff", "x y", "x#y", "aeiou", "abc123", "012", "aA", "ab", "dabc", "12-12", "xxyzz", "a\nb",
        "e\u0301",
    )
    // line
    compare(standard, listOf(
        ".", ".+", "^", "\$", "^.*\$", "(?m)^.", "a\$", "^b", "\\Z", "\\A", "\\z", "\\G.", "\\R", "\\R+", "(?s).",
        "(?-s).", "(?m)^\$", "(?m)\\A|\$",
    ), listOf(0, 2, 4, 32, 34))
    // whitespace
    compare(standard, listOf(
        "\\s+", "\\S+", "[\\s]", "\\h", "\\H", "\\v", "\\V", "\\x0b", "\\e", "\\cA", "\\u000c", "\\u0061",
        "\\x{1F642}", "\\Qa a\\E", "\\Qx y\\E", "\\Qx#y\\E",
    ), listOf(0, 16))
    // classes
    compare(standard, listOf(
        "[a-z&&[^aeiou]]+", "[a-z&&[abc]]+", "[a-z&&[^b-d]&&[^x]]+", "[a-d[m-z]]+", "[[a-z]&&[d-y]]+", "[a-z&&[^a]]",
        "[a-z0-9]", "[a-z&&b]", "[\\p{L}&&[^\\p{Lu}]]+", "[\\h]", "[\\v]", "[\\b]", "[\\Qx y\\E]", "(?i)[a-z&&[^A]]",
    ), listOf(0))
    // modes
    compare(standard, listOf(
        "(?i)abc", "(?i)a(?-i)b", "(?is)x(?.)", "(?m)^x\$", "(?i:a)b", "(?-i:a)", "(?d).", "(?x)x  y", "(?i)i",
        "(?i)[a-z]+", "(?iu)I", "(?U)\\w+", "(?U)\\d+", "(?U)\\s+", "(?U)\\b", "(?-U)\\w+", "(\\w+)\\1", "\\b",
        "\\B",
    ), listOf(0, 1, 2))
    // unicode
    compare(standard, listOf(
        "\\p{L}+", "\\p{IsLatin}", "\\p{InBasic_Latin}", "\\p{javaLetter}", "\\p{IsAlphabetic}", "\\p{Ll}",
        "\\p{javaWhitespace}", "\\p{IsWhite_Space}", "\\p{Alpha}", "\\p{Digit}", "\\p{ASCII}", "\\p{Lower}",
        "\\p{IsDigit}", "\\p{IsHan}", "\\p{sc=Latin}", "\\P{Print}", "\\X",
    ), listOf(0))
    // backtracking
    compare(standard, listOf(
        "a*+a", "a++a", "a?+a", "a{1,3}+a", "(ab|a)++b", "[a-z]++e", "(?:a?)*+a", "(?>a*)a", "(\\d++).", "(?<=a)b",
        "(?<!a)b", "(?=a)", "(?!a)", "(?:a|b)*?b", "(?<word>ab)\\k<word>", "([a-z]+)-\\1", "(?:ab)+", "(?:a|ab)++",
        "\\Qab\\E++",
    ), listOf(0))
    // syntax
    compare(standard, listOf(
        "(?P<name>a)", "(?<name>ab)", "(?<bad_name>abc)", "[", "]", "[[]", "{}", "{1}", "*", "(?i", "(?c)a",
        "(?:a{0})*", "\\q", "\\!",
    ), listOf(0))
    val extended = listOf(
        "x", "X", "abcde", "ab12 1", "1\u0301_", "x\u0301", "x\u0301y", "a\u200c", "\u00e9", "e\u0301", "e",
        "\u00e9\u0301", "e\u0301\u0301", "a", "a\u0301", "\u0301", "\u00c9", "E\u0301", "Å", "\u00c5", "A\u030a",
        "\u00c5\u0301", "Ǻ", "aabccc", "🇬🇧🇨🇳", "👨‍👩‍👦‍👦", "1️⃣2️⃣", "👋🏽🫱", "क्‍षक", "가", "가", "각", "각", "A\r\nB",
        "\u2028", "\u2029", "\u0301x", "5", "字", "0.13", "baab", "alpha#tag", " ", "_", "\t", "\u000b", "🙂", "İ",
        "ı", "test", "😀 aa", "Σςσ", "э", "K", "\u2009", "",
    )
    // canonical
    compare(extended, listOf(
        "\u00e9", "\u00e9+", "e\u0301", "[\u00e9]", "[^\u00e9]", "[a-z]", "x", "e", "[e]", "\u00c9", "\u00c5",
        "\u00c5\u0301", "Ǻ", "(\u00e9)(.)?", "\\u00E9", "가", "가", "각", "[가]", "(?c)a", "(?c)[\u00e9]", "\\p{L}",
    ), listOf(64, 65))
    // graphics
    compare(extended, listOf(
        "\\X+", "\\X", "(\\X)(\\X)?", "\\b{g}", "\\b{g}\\X", "\\X\$", "\\X(?=\\X)", "\\b", "\\B", "(?U)\\b",
        "(?U)\\W+", "(?U)\\w+", "(?U)\\S+", "(?i)\\p{L}+", "(?i)\\p{Lu}", "[^\\d]",
    ), listOf(0))
    // properties
    compare(extended, listOf(
        "\\p{InCJK_Unified_Ideographs}", "\\p{InHangulSyllables}", "\\p{sc=Han}", "\\p{IsLetter}",
        "\\p{IsLowercase}", "\\p{IsUppercase}", "\\p{javaLetterOrDigit}", "\\p{javaSpaceChar}", "\\p{IsIdeographic}",
        "\\p{javaMirrored}", "\\p{IsPunctuation}", "\\p{XDigit}", "\\p{javaISOControl}", "[^\\p{Ll}]", "(?i)\\p{Ll}",
        "(?U)\\p{Alnum}", "\\p{all}",
    ), listOf(0))
    // classes2
    compare(extended, listOf(
        "[\\s\\dA-Z]+", "[a-z\\h]", "[x-yA-Y\\p{L}]", "(?iu)[^a-z]", "(?iu)[A-Z]", "(?i)[a-z]", "[a-z&&[b-d]]+",
        "[\\t \\v]+", "[\\u0061-\\u007a]", "[\\Qabc\\E0-9]", "[\\\\\\[\\]]", "[\\x00-\\x7f]", "[^\\t-\\r]",
        "[a&&[a]]", "(?i)[a-z]", "(?i)[\\p{Lu}]", "[\\p{ASCII}&&\\p{Alpha}]", "[A-Z&&[^A-D]]", "[a[b-[c]]]", "[x&y]",
    ), listOf(0, 1))
    // extras
    compare(extended, listOf(
        "(?m)^([^#\\r\\n]+)(#(.*))?\$", "\\G\\w+", "\\G\\W", "^(?s:.)\$", "((?i)A)+", "(?x)[ a-z ]+", "(?x:x \\# y)",
        "(?x)\\Qx y\\E", "a{1,2}+", "(?=a)a++", "(?<=.)\\d+", "(?i)abc(?-i)de", "(.)\\1", "(\\w)\\1", "(\\w+)\\1+",
        "(?!aa)a", "(?<x>[a-z]+)\\k<x>", "^(.)(.*)\\1\$", "^.+?\$", "\\A(?:\\X)+\\z", "\\A\\w++", "(?i)([a-z])\\1",
        "\\R+", "\\s*\$", "\\p{L}++", "\\Q.?\\E", "\\d{1,3}+(?:\\.\\d+)?",
    ), listOf(0, 1, 2, 4, 8, 16, 32))
    check(comparisons == 26856)
}
