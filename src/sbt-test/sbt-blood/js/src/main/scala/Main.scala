import blood.TextTools

object Main {
  def main(args: Array[String]): Unit = {
    check("version", TextTools.version(), args(0).toInt)
    check("count", TextTools.countByte("banana".getBytes, 'a'.toByte), 3L)
    check("high byte", TextTools.countByte(Array(200.toByte, 1), 200.toByte), 1L)
    check("empty", TextTools.countByte(Array.empty, 0), 0L)

    val out = new Array[Int](3)
    TextTools.fillAll(out, 7)
    check("mutable slice", out.toSeq, Seq(7, 7, 7))

    val longs = Array(1L, -1L, 0x1_8000_0001L)
    TextTools.addLongs(longs, 1)
    check("long slice", longs.toSeq, Seq(2L, 0L, 0x1_8000_0002L))
    val shorts = Array[Short](1, 2)
    TextTools.addShorts(shorts, Array[Short](10, -20))
    check("two slices", shorts.toSeq, Seq[Short](11, -18))

    check(
      "narrow integers",
      TextTools.widen(200.toByte, 60000.toShort, -1, -1),
      200L * 1000000 + 60000L * 1000 - 11
    )
    check("bool", TextTools.isPositive(1, false), true)
    check("inverted bool", TextTools.isPositive(1, true), false)
    check("floating", TextTools.scale(Array(1.0, 2.0), 0.5f), 1.5)

    check("divide", TextTools.divide(6, 2), 3L)
    check("long", TextTools.divide(Long.MinValue, 1), Long.MinValue)
    check("low word", TextTools.divide(0x1_8000_0001L, 1), 0x1_8000_0001L)

    check("division by zero", trap(TextTools.divide(1, 0)), "blood trap 2: trap: division_by_zero")
    check(
      "overflow",
      trap(TextTools.divide(Long.MinValue, -1)),
      "blood trap 1: trap: integer_overflow"
    )
    check("after a trap", TextTools.divide(6, 2), 3L)

    // Many traps and much more data than the first memory of the module.
    (1 to 1000).foreach(_ => trap(TextTools.divide(1, 0)))
    val large = new Array[Byte](1 << 20)
    (1 to 100).foreach(_ => check("large", TextTools.countByte(large, 0), large.length.toLong))
    println("called Blood from Scala.js")
  }

  private def trap(call: => Long): String =
    try {
      val result = call
      sys.error(s"no trap: $result")
    } catch {
      case e: TextTools.Trap => e.getMessage
    }

  private def check[A](name: String, actual: A, expected: A): Unit =
    if (actual != expected) sys.error(s"$name: $actual != $expected")
}
