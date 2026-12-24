package sbtblood

import munit.FunSuite

import java.util.Base64

class JsBindingSuite extends FunSuite {

  test("大きな WebAssembly は、クラスファイルに入る長さの文字列に分けて埋め込む") {
    val module = Array.tabulate(200000)(i => (i * 31).toByte)
    val code = JsBinding.generate("blood", "Sample", module, Nil)
    val chunks =
      "\"([A-Za-z0-9+/=]{1000,})\"".r.findAllMatchIn(code).map(_.group(1)).toSeq
    assert(chunks.forall(_.length < 65536))
    assertEquals(Base64.getDecoder.decode(chunks.mkString).toSeq, module.toSeq)
  }

  test("size_t の配列は Array[Long] と並びが違うので、対応していない関数にする") {
    val header =
      Header.parse(
        """extern void sizes(const size_t *s_ptr, size_t s_len);
          |extern size_t size(size_t s);
          |""".stripMargin
      )
    val restricted = JsBinding.restrict(header)
    assertEquals(header.functions.map(_.symbol), Seq("sizes", "size"))
    assertEquals(restricted.functions.map(_.symbol), Seq("size"))
    assertEquals(restricted.unsupported.map(_.symbol), Seq("sizes"))
  }
}
