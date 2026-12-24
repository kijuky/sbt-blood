package sbtblood

/** Blood の関数が C ABI で受け渡しする数値の型。Scala では同じ幅の型で表すので、符号なしの値はビット列として渡る。 */
enum Scalar(val c: String, val scala: String) {
  case Bool extends Scalar("bool", "Boolean")
  case I8 extends Scalar("int8_t", "Byte")
  case U8 extends Scalar("uint8_t", "Byte")
  case I16 extends Scalar("int16_t", "Short")
  case U16 extends Scalar("uint16_t", "Short")
  case I32 extends Scalar("int32_t", "Int")
  case U32 extends Scalar("uint32_t", "Int")
  case I64 extends Scalar("int64_t", "Long")
  case U64 extends Scalar("uint64_t", "Long")
  case Size extends Scalar("size_t", "Long")
  case F32 extends Scalar("float", "Float")
  case F64 extends Scalar("double", "Double")

  def isFloating: Boolean = this == F32 || this == F64

  /** 32 ビットに拡張して渡す必要があるか */
  def isNarrow: Boolean =
    this match {
      case Bool | I8 | U8 | I16 | U16 => true
      case _                          => false
    }
}

enum Param(val name: String) {
  case Value(override val name: String, scalar: Scalar) extends Param(name)
  case Slice(override val name: String, element: Scalar, mutable: Boolean)
      extends Param(name)
}

final case class Function(
    symbol: String,
    params: Seq[Param],
    result: Option[Scalar]
)

final case class Unsupported(symbol: String, reason: String)

final case class Header(
    functions: Seq[Function],
    unsupported: Seq[Unsupported]
)

/** `blood build --emit-header` が出す C のヘッダーを読む。 */
object Header {
  private val Declaration = """extern (.+?)(\w+)\((.*)\);""".r
  private val Pointer = """(const )?(\w+) \*(\w+)_ptr""".r
  private val Plain = """(\w+) (\w+)""".r

  /** どのライブラリのヘッダーにも入る、Blood の実行環境の関数 */
  private val RuntimeSymbols =
    Set(
      "blood_cdylib_last_trap",
      "blood_last_trap_code",
      "blood_last_trap_msg",
      "blood_thread_enter",
      "blood_thread_leave"
    )

  /** 整数の引数がレジスターに載る数。対応する CPU のうち、少ない x86-64 に合わせる */
  private val IntegerRegisters = 6

  def parse(text: String): Header = {
    val parsed =
      text.linesIterator
        .map(_.trim)
        .collect { case Declaration(result, symbol, params) =>
          (result.trim, symbol, params)
        }
        .filterNot((_, symbol, _) => RuntimeSymbols(symbol))
        .map((result, symbol, params) => {
          function(result, symbol, params).left.map(Unsupported(symbol, _))
        })
        .toSeq
    val (unsupported, functions) = parsed.partitionMap(identity)
    Header(functions, unsupported)
  }

  private def function(
      result: String,
      symbol: String,
      params: String
  ): Either[String, Function] = {
    val declared =
      params.split(',').map(_.trim).filterNot(p => p.isEmpty || p == "void")
    for {
      parsedResult <-
        if (result == "void") Right(None) else scalar(result).map(Some(_))
      parsedParams <- this.params(declared.toList)
      _ <- registers(parsedParams)
    } yield Function(symbol, parsedParams, parsedResult)
  }

  private def params(declared: List[String]): Either[String, List[Param]] =
    declared match {
      case Nil =>
        Right(Nil)
      case Pointer(const, element, name) :: length :: rest
          if length == s"size_t ${name}_len" =>
        for {
          parsed <-
            scalar(element).filterOrElse(
              _ != Scalar.Bool,
              s"slice of $element"
            )
          tail <- params(rest)
        } yield Param.Slice(name, parsed, Option(const).isEmpty) :: tail
      case Plain(tpe, name) :: rest =>
        for {
          parsed <- scalar(tpe)
          tail <- params(rest)
        } yield Param.Value(name, parsed) :: tail
      case other :: _ =>
        Left(s"parameter `$other`")
    }

  private def scalar(c: String): Either[String, Scalar] =
    Scalar.values.find(_.c == c).toRight(s"type `$c`")

  /** 小さい整数は 32 ビットにして渡す。スタックに載ると、Apple の arm64 では元の幅で詰めて並ぶので位置がずれる。 */
  private def registers(params: Seq[Param]): Either[String, Unit] = {
    val slots =
      params.scanLeft(0)((used, param) => {
        param match {
          case Param.Slice(_, _, _)              => used + 2
          case Param.Value(_, s) if s.isFloating => used
          case Param.Value(_, _)                 => used + 1
        }
      })
    params
      .zip(slots)
      .collectFirst {
        case (Param.Value(name, s), used)
            if s.isNarrow && used >= IntegerRegisters =>
          s"parameter `$name`: ${s.c} after $IntegerRegisters integer registers"
      }
      .toLeft(())
  }
}
