package sbtblood

/** JVM から Blood の関数を呼ぶ Scala のコードを作る。Java 22 以降の java.lang.foreign を使う。
  *
  * invokeExact は、戻り値の型を呼び出しに反映しない Scala 3.3 では失敗するので、invoke で呼ぶ。
  */
private[sbtblood] object JvmBinding {

  /** 共有ライブラリを置くリソースのフォルダー */
  val ResourceDirectory = "blood"

  def generate(
      pkg: String,
      name: String,
      library: String,
      functions: Seq[Function]
  ): String =
    s"""package $pkg
       |
       |import java.lang.foreign.Arena
       |import java.lang.foreign.FunctionDescriptor
       |import java.lang.foreign.Linker
       |import java.lang.foreign.MemorySegment
       |import java.lang.foreign.SymbolLookup
       |import java.lang.foreign.ValueLayout.*
       |import java.lang.invoke.MethodHandle
       |import java.nio.file.Files
       |import java.nio.file.StandardCopyOption
       |import scala.util.Using
       |
       |object $name {
       |${Binding.Trap}
       |  private object C {
       |    private val library: SymbolLookup = {
       |      val file = System.mapLibraryName("$library")
       |      val resource = s"/$ResourceDirectory/$$file"
       |      val copy = Files.createTempFile("blood-", s"-$$file")
       |      copy.toFile.deleteOnExit()
       |      Using.resource(
       |        Option(getClass.getResourceAsStream(resource))
       |          .getOrElse(throw UnsatisfiedLinkError(s"$$resource is not in the classpath"))
       |      )(in => {
       |        Files.copy(in, copy, StandardCopyOption.REPLACE_EXISTING)
       |      })
       |      SymbolLookup.libraryLookup(copy, Arena.global())
       |    }
       |
       |    private def handle(symbol: String, descriptor: FunctionDescriptor): MethodHandle =
       |      Linker.nativeLinker().downcallHandle(library.find(symbol).orElseThrow(), descriptor)
       |
       |${Binding.indent(functions.map(handle).mkString("\n"), 4)}
       |    val threadEnter: MethodHandle =
       |      handle("blood_thread_enter", FunctionDescriptor.of(JAVA_INT))
       |    val lastTrapCode: MethodHandle =
       |      handle("blood_last_trap_code", FunctionDescriptor.of(JAVA_INT))
       |    val lastTrapMessage: MethodHandle =
       |      handle("blood_last_trap_msg", FunctionDescriptor.of(ADDRESS))
       |  }
       |
       |  private def call[A](body: Arena => A): A =
       |    Using.resource(Arena.ofConfined())(arena => {
       |      val _ = C.threadEnter.invoke().asInstanceOf[Int]
       |      val result = body(arena)
       |      val code = C.lastTrapCode.invoke().asInstanceOf[Int]
       |      if (code != 0) {
       |        val message = C.lastTrapMessage.invoke().asInstanceOf[MemorySegment]
       |        throw Trap(code, message.reinterpret(Long.MaxValue).getString(0))
       |      }
       |      result
       |    })
       |
       |${Binding.indent(functions.map(definition).mkString("\n\n"), 2)}
       |}
       |""".stripMargin

  private def layout(scalar: Scalar): String =
    s"JAVA_${scalar.scala.toUpperCase}"

  private def handle(function: Function): String = {
    val params =
      function.params.flatMap {
        case Param.Value(_, scalar) =>
          Seq(if (scalar.isNarrow) "JAVA_INT" else layout(scalar))
        case Param.Slice(_, _, _) =>
          Seq("ADDRESS", "JAVA_LONG")
      }
    val descriptor =
      function.result match {
        case Some(result) =>
          s"FunctionDescriptor.of(${(layout(result) +: params).mkString(", ")})"
        case None =>
          s"FunctionDescriptor.ofVoid(${params.mkString(", ")})"
      }
    s"""val ${function.symbol}: MethodHandle =
       |  handle("${function.symbol}", $descriptor)""".stripMargin
  }

  private def definition(function: Function): String = {
    val slices =
      function.params.zipWithIndex.collect { case (s: Param.Slice, i) =>
        (s, i)
      }
    val copyIn =
      slices.map((slice, i) => {
        val name = Names.lowerCamel(slice.name)
        val element = layout(slice.element)
        s"val s$i = arena.allocateFrom($element, MemorySegment.ofArray($name), $element, 0L, $name.length.toLong)"
      })
    val copyOut =
      slices.collect {
        case (slice, i) if slice.mutable =>
          s"MemorySegment.copy(s$i, 0L, MemorySegment.ofArray(${Names.lowerCamel(slice.name)}), 0L, s$i.byteSize)"
      }
    val args =
      function.params.zipWithIndex.flatMap {
        case (Param.Value(name, scalar), _) =>
          Seq(Binding.widened(Names.lowerCamel(name), scalar))
        case (Param.Slice(name, _, _), i) =>
          Seq(s"s$i", s"${Names.lowerCamel(name)}.length.toLong")
      }
    val invoke =
      s"val result = C.${function.symbol}.invoke(${args.mkString(", ")}).asInstanceOf[${Binding.result(function)}]"
    val body = (copyIn ++ Seq(invoke) ++ copyOut :+ "result").mkString("\n")
    s"""${Binding.signature(function)} =
       |  call(${if (slices.isEmpty) "_" else "arena"} => {
       |${Binding.indent(body, 4)}
       |  })""".stripMargin
  }
}
