package sbtblood

/** 生成する Scala のコードのうち、呼び出し方によらない部分。 */
private[sbtblood] object Binding {

  def signature(function: Function): String = {
    val params =
      function.params.map {
        case Param.Value(name, scalar) =>
          s"${Names.lowerCamel(name)}: ${scalar.scala}"
        case Param.Slice(name, element, _) =>
          s"${Names.lowerCamel(name)}: Array[${element.scala}]"
      }
    s"def ${Names.lowerCamel(function.symbol)}(${params.mkString(", ")}): ${result(function)}"
  }

  def hasSlice(function: Function): Boolean =
    function.params.exists {
      case Param.Slice(_, _, _) => true
      case Param.Value(_, _)    => false
    }

  def result(function: Function): String =
    function.result.fold("Unit")(_.scala)

  /** 32 ビットに拡張した値の式 */
  def widened(name: String, scalar: Scalar): String =
    scalar match {
      case Scalar.Bool            => s"(if ($name) 1 else 0)"
      case Scalar.U8              => s"($name & 0xff)"
      case Scalar.U16             => s"($name & 0xffff)"
      case Scalar.I8 | Scalar.I16 => s"$name.toInt"
      case _                      => name
    }

  /** Blood の関数は異常終了すると 0 を返し、そのスレッドに理由を残す */
  val Trap: String =
    """  /** Blood の関数の異常終了（範囲外の添字、桁あふれなど）。 */
      |  final class Trap(val code: Int, message: String)
      |      extends RuntimeException(s"blood trap $code: $message")
      |""".stripMargin

  def indent(text: String, spaces: Int): String =
    text.linesIterator
      .map(line => if (line.isEmpty) line else " " * spaces + line)
      .mkString("\n")
}
