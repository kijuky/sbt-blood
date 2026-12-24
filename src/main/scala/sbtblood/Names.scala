package sbtblood

/** Blood の名前を Scala の名前にする。 */
private[sbtblood] object Names {
  private val Keywords =
    Set(
      "abstract",
      "case",
      "catch",
      "class",
      "def",
      "do",
      "else",
      "enum",
      "export",
      "extends",
      "false",
      "final",
      "finally",
      "for",
      "given",
      "if",
      "implicit",
      "import",
      "lazy",
      "match",
      "new",
      "null",
      "object",
      "override",
      "package",
      "private",
      "protected",
      "return",
      "sealed",
      "super",
      "then",
      "this",
      "throw",
      "trait",
      "true",
      "try",
      "type",
      "val",
      "var",
      "while",
      "with",
      "yield"
    )

  /** `text-tools` を `TextTools` にする */
  def upperCamel(name: String): String =
    name.split("[^A-Za-z0-9]+").filter(_.nonEmpty).map(_.capitalize).mkString

  /** `count_lines` を `countLines` にする */
  def lowerCamel(name: String): String = {
    val upper = upperCamel(name)
    val lower = upper.take(1).toLowerCase + upper.drop(1)
    if (Keywords(lower)) s"`$lower`" else lower
  }
}
