package sbtblood

import munit.FunSuite

class HeaderSuite extends FunSuite {

  test("数値とスライスの引数を読む") {
    val header =
      Header.parse(
        "extern uint64_t count(const uint8_t *text_ptr, size_t text_len, uint8_t needle);"
      )
    val expected =
      Function(
        "count",
        Seq(
          Param.Slice("text", Scalar.U8, mutable = false),
          Param.Value("needle", Scalar.U8)
        ),
        Some(Scalar.U64)
      )
    assertEquals(header, Header(Seq(expected), Nil))
  }

  test("書き換えるスライスと、戻り値の無い関数を読む") {
    val header =
      Header.parse("extern void fill(int32_t *out_ptr, size_t out_len);")
    val expected =
      Function(
        "fill",
        Seq(Param.Slice("out", Scalar.I32, mutable = true)),
        None
      )
    assertEquals(header, Header(Seq(expected), Nil))
  }

  test("引数の無い関数を読む") {
    val header = Header.parse("extern int32_t answer(void);")
    assertEquals(
      header,
      Header(Seq(Function("answer", Nil, Some(Scalar.I32))), Nil)
    )
  }

  test("Blood の実行環境の関数は除く") {
    val header = Header.parse("extern int32_t blood_last_trap_code(void);")
    assertEquals(header, Header(Nil, Nil))
  }

  test("対応していない型の関数は、理由を付けて分ける") {
    val header =
      Header.parse(
        """extern bool named(const char *s);
          |extern point_P *make(int32_t x);
          |extern void flags(const bool *f_ptr, size_t f_len);
          |""".stripMargin
      )
    assertEquals(header.functions, Nil)
    assertEquals(
      header.unsupported.map(_.symbol),
      Seq("named", "make", "flags")
    )
  }

  test("レジスターに載らない小さい整数の引数は、対応していない関数にする") {
    val wide = (1 to 6).map(i => s"int64_t a$i").mkString(", ")
    val header =
      Header.parse(
        s"""extern void narrow($wide, uint8_t b);
           |extern void full($wide, int64_t b);
           |""".stripMargin
      )
    assertEquals(header.functions.map(_.symbol), Seq("full"))
    assertEquals(header.unsupported.map(_.symbol), Seq("narrow"))
  }
}
