package sbtblood

import java.util.Base64

/** Scala.js から Blood の関数を呼ぶ Scala のコードを作る。
  *
  * WebAssembly はコードに埋め込む。読み込み方が Node.js やブラウザー、バンドラーで違うのを避け、同期で呼べるようにするため。
  */
private[sbtblood] object JsBinding {

  /** 文字列リテラルは、クラスファイルに入る 65535 バイトまでにする */
  private val ChunkSize = 60000

  /** 異常終了の名前。番号は 1 から。Blood の版を上げたら compiler/bir/types.blood の TRAPS に合わせる */
  private val TrapNames =
    Seq(
      "integer_overflow",
      "division_by_zero",
      "shift_out_of_bounds",
      "bounds_check",
      "requires_violation",
      "ensures_violation",
      "arena_out_of_memory",
      "step_budget_exceeded",
      "assertion_failed",
      "utf8_boundary",
      "heap_budget_exceeded",
      "callback_off_thread",
      "host_memory_limit",
      "host_depth_limit",
      "buffer_copy_budget_exceeded",
      "host_step_limit",
      "empty_read",
      "use_after_free",
      "double_free",
      "change_under_view",
      "deadlock"
    )

  /** WebAssembly の size_t は 32 ビットなので、Array[Long] とは並びが違う */
  def restrict(header: Header): Header = {
    val (unsupported, functions) =
      header.functions.partitionMap(function => {
        function.params
          .collectFirst { case Param.Slice(name, Scalar.Size, _) =>
            Unsupported(function.symbol, s"parameter `$name`: slice of size_t")
          }
          .toLeft(function)
      })
    Header(functions, header.unsupported ++ unsupported)
  }

  def generate(
      pkg: String,
      name: String,
      module: Array[Byte],
      functions: Seq[Function]
  ): String = {
    val chunks =
      Base64.getEncoder
        .encodeToString(module)
        .grouped(ChunkSize)
        .map(quoted)
        .mkString(",\n")
    s"""package $pkg
       |
       |import java.nio.ByteOrder
       |import java.nio.LongBuffer
       |import java.util.Base64
       |import scala.scalajs.LinkingInfo
       |import scala.scalajs.js
       |import scala.scalajs.js.typedarray.*
       |import scala.scalajs.js.typedarray.DataViewExt.*
       |import scala.util.Try
       |
       |object $name {
       |${Binding.Trap}
       |  @js.native
       |  private trait Exports extends js.Object {
       |${Binding.indent(functions.map(declaration).mkString("\n"), 4)}
       |    def blood_alloc(size: Int, align: Int): Int = js.native
       |    def blood_free(pointer: Int, size: Int): Unit = js.native
       |    def __blood_last_trap_ptr(): Int = js.native
       |  }
       |
       |  private object C {
       |    private val module: js.Dynamic = {
       |      val base64 =
       |        Seq(
       |${Binding.indent(chunks, 10)}
       |        ).mkString
       |      val bytes = Base64.getDecoder.decode(base64)
       |      js.Dynamic.newInstance(js.Dynamic.global.WebAssembly.Module)(bytes.toTypedArray)
       |    }
       |
       |    private var instance: Option[js.Dynamic] = None
       |
       |    private def exports: js.Dynamic =
       |      instance.getOrElse {
       |        val created =
       |          js.Dynamic.newInstance(js.Dynamic.global.WebAssembly.Instance)(module, js.Object()).exports
       |        if (!js.isUndefined(created.__wasm_call_ctors)) {
       |          val _ = created.__wasm_call_ctors()
       |        }
       |        instance = Some(created)
       |        created
       |      }
       |
       |    def functions: Exports = exports.asInstanceOf[Exports]
       |
       |    /** 異常終了したインスタンスは、スタックなどが途中の状態で残るので使い回さない */
       |    def discard(): Unit = instance = None
       |
       |    /** メモリが伸びると前の ArrayBuffer は使えなくなるので、毎回作る */
       |    def buffer: ArrayBuffer = exports.memory.buffer.asInstanceOf[ArrayBuffer]
       |
       |    def longs(pointer: Int, length: Int): LongBuffer =
       |      TypedArrayBuffer
       |        .wrap(buffer, pointer, length * 8)
       |        .order(ByteOrder.LITTLE_ENDIAN)
       |        .asLongBuffer()
       |
       |    def allocate(size: Int): Int =
       |      if (size == 0) 0
       |      else {
       |        val pointer = functions.blood_alloc(size, 16)
       |        if (pointer <= 0) throw IllegalStateException(s"Blood could not allocate $$size bytes")
       |        pointer
       |      }
       |
       |    def free(pointer: Int, size: Int): Unit =
       |      if (size != 0) functions.blood_free(pointer, size)
       |
       |    def size(value: Long): Int = {
       |      if ((value >>> 32) != 0) throw IllegalArgumentException(s"$$value is out of size_t")
       |      value.toInt
       |    }
       |
       |    private val scratch = DataView(ArrayBuffer(8))
       |
       |    def toBigInt(value: Long): js.BigInt = {
       |      scratch.setInt64(0, value)
       |      scratch.asInstanceOf[js.Dynamic].getBigInt64(0).asInstanceOf[js.BigInt]
       |    }
       |
       |    def toLong(value: js.BigInt): Long = {
       |      val _ = scratch.asInstanceOf[js.Dynamic].setBigInt64(0, value)
       |      scratch.getInt64(0)
       |    }
       |
       |    def failure(cause: => Throwable): Throwable = {
       |      val code = DataView(buffer, functions.__blood_last_trap_ptr(), 4).getInt32(0, true)
       |      discard()
       |      if (code == 0) cause
       |      else Trap(code, s"trap: $${trapNames.lift(code - 1).getOrElse("unknown")}")
       |    }
       |
       |    /** WebAssembly からは、ほかのモジュールの異常終了を捕まえられない。JavaScript の Promise に、同期で実行させて捕まえてもらう。 */
       |    def callFromWebAssembly[A](body: => A): A = {
       |      var result: Option[Try[A]] = None
       |      val promise = js.Promise[Unit]((_, _) => result = Some(Try(body)))
       |      result
       |        .getOrElse {
       |          val _ = promise.`catch`[Unit]((_: Any) => ())
       |          throw failure(IllegalStateException("the Blood function was aborted"))
       |        }
       |        .get
       |    }
       |
       |    private val trapNames: Seq[String] =
       |      Seq(${TrapNames.map(quoted).mkString(", ")})
       |  }
       |
       |  private def call[A](body: Exports => A): A =
       |    if (LinkingInfo.isWebAssembly) C.callFromWebAssembly(body(C.functions))
       |    else {
       |      try body(C.functions)
       |      catch { case e: js.JavaScriptException => throw C.failure(e) }
       |    }
       |
       |${Binding.indent(functions.map(definition).mkString("\n\n"), 2)}
       |}
       |""".stripMargin
  }

  private def quoted(text: String): String = s"\"$text\""

  private def wasmType(scalar: Scalar): String =
    scalar match {
      case Scalar.I64 | Scalar.U64 => "js.BigInt"
      case Scalar.F32 | Scalar.F64 => scalar.scala
      case _                       => "Int"
    }

  private def declaration(function: Function): String = {
    val params =
      function.params.zipWithIndex.flatMap {
        case (Param.Value(_, scalar), i) =>
          Seq(s"p$i: ${wasmType(scalar)}")
        case (Param.Slice(_, _, _), i) =>
          Seq(s"p$i: Int", s"n$i: Int")
      }
    val result = function.result.fold("Unit")(wasmType)
    s"def ${function.symbol}(${params.mkString(", ")}): $result = js.native"
  }

  private def argument(name: String, scalar: Scalar): String =
    scalar match {
      case Scalar.I64 | Scalar.U64 => s"C.toBigInt($name)"
      case Scalar.Size             => s"C.size($name)"
      case _                       => Binding.widened(name, scalar)
    }

  private def result(call: String, scalar: Scalar): String =
    scalar match {
      case Scalar.Bool             => s"$call != 0"
      case Scalar.I8 | Scalar.U8   => s"$call.toByte"
      case Scalar.I16 | Scalar.U16 => s"$call.toShort"
      case Scalar.I64 | Scalar.U64 => s"C.toLong($call)"
      case Scalar.Size             => s"Integer.toUnsignedLong($call)"
      case _                       => call
    }

  private def bytes(element: Scalar): Int =
    element.scala match {
      case "Boolean" | "Byte" => 1
      case "Short"            => 2
      case "Int" | "Float"    => 4
      case _                  => 8
    }

  /** まとめてコピーできる型付き配列。Array[Long] に当たるものは無い */
  private def typedArray(element: Scalar): Option[String] =
    element.scala match {
      case "Byte"   => Some("Int8Array")
      case "Short"  => Some("Int16Array")
      case "Int"    => Some("Int32Array")
      case "Float"  => Some("Float32Array")
      case "Double" => Some("Float64Array")
      case _        => None
    }

  private def definition(function: Function): String = {
    val slices =
      function.params.zipWithIndex.collect { case (s: Param.Slice, i) =>
        (s, i)
      }
    val copyIn =
      slices.flatMap((slice, i) => {
        val name = Names.lowerCamel(slice.name)
        val put =
          typedArray(slice.element) match {
            case Some(array) =>
              s"$array(C.buffer, s$i, $name.length).set($name.toTypedArray)"
            case None =>
              s"val _ = C.longs(s$i, $name.length).put($name)"
          }
        Seq(
          s"val b$i = Math.multiplyExact($name.length, ${bytes(slice.element)})",
          s"val s$i = C.allocate(b$i)",
          put
        )
      })
    val copyOut =
      slices.collect {
        case (slice, i) if slice.mutable =>
          val name = Names.lowerCamel(slice.name)
          typedArray(slice.element) match {
            case Some(array) =>
              s"System.arraycopy($array(C.buffer, s$i, $name.length).toArray, 0, $name, 0, $name.length)"
            case None =>
              s"val _ = C.longs(s$i, $name.length).get($name)"
          }
      }
    val free = slices.map((_, i) => s"C.free(s$i, b$i)")
    val args =
      function.params.zipWithIndex.flatMap {
        case (Param.Value(name, scalar), _) =>
          Seq(argument(Names.lowerCamel(name), scalar))
        case (Param.Slice(name, _, _), i) =>
          Seq(s"s$i", s"${Names.lowerCamel(name)}.length")
      }
    val invoke = s"exports.${function.symbol}(${args.mkString(", ")})"
    val value = function.result.fold(invoke)(result(invoke, _))
    val body =
      (copyIn ++ Seq(s"val result = $value") ++ copyOut ++ free :+ "result")
        .mkString("\n")
    s"""${Binding.signature(function)} =
       |  call(exports => {
       |${Binding.indent(body, 4)}
       |  })""".stripMargin
  }
}
