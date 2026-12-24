package sbtblood

/** Scala Native から Blood の関数を呼ぶ Scala のコードを作る。 */
private[sbtblood] object NativeBinding {

  def generate(pkg: String, name: String, functions: Seq[Function]): String = {
    // 使わないものを出すと、-Wunused の警告になる
    val (unsignedImport, pointer) =
      if (functions.exists(Binding.hasSlice))
        (
          "import scala.scalanative.unsigned.*\n",
          """  private def pointer[A](array: Array[A]): Ptr[A] =
            |    if (array.isEmpty) null else array.at(0)
            |
            |""".stripMargin
        )
      else ("", "")
    s"""package $pkg
       |
       |import scala.scalanative.unsafe.*
       |$unsignedImport
       |object $name {
       |${Binding.Trap}
       |  @extern
       |  private object C {
       |${Binding.indent(functions.map(declaration).mkString("\n"), 4)}
       |    def blood_thread_enter(): CInt = extern
       |    def blood_last_trap_code(): CInt = extern
       |    def blood_last_trap_msg(): CString = extern
       |  }
       |
       |  private def call[A](body: => A): A = {
       |    C.blood_thread_enter()
       |    val result = body
       |    val code = C.blood_last_trap_code()
       |    if (code != 0) throw Trap(code, fromCString(C.blood_last_trap_msg()))
       |    result
       |  }
       |
       |$pointer${Binding.indent(functions.map(definition).mkString("\n\n"), 2)}
       |}
       |""".stripMargin
  }

  private def declaration(function: Function): String = {
    val params =
      function.params.zipWithIndex.flatMap {
        case (Param.Value(_, scalar), i) =>
          Seq(s"p$i: ${if (scalar.isNarrow) "Int" else scalar.scala}")
        case (Param.Slice(_, element, _), i) =>
          Seq(s"p$i: Ptr[${element.scala}]", s"n$i: CSize")
      }
    s"def ${function.symbol}(${params.mkString(", ")}): ${Binding.result(function)} = extern"
  }

  private def definition(function: Function): String = {
    val args =
      function.params.flatMap(param => {
        val name = Names.lowerCamel(param.name)
        param match {
          case Param.Value(_, scalar) =>
            Seq(Binding.widened(name, scalar))
          case Param.Slice(_, _, _) =>
            Seq(s"pointer($name)", s"$name.length.toCSize")
        }
      })
    s"""${Binding.signature(function)} =
       |  call(C.${function.symbol}(${args.mkString(", ")}))""".stripMargin
  }
}
