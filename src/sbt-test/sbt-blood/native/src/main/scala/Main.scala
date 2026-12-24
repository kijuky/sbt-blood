import blood.TextTools

import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch

object Main {
  def main(args: Array[String]): Unit = {
    check("version", TextTools.version(), args(0).toInt)
    check("count", TextTools.countByte("banana".getBytes, 'a'.toByte), 3L)
    check("high byte", TextTools.countByte(Array(200.toByte, 1), 200.toByte), 1L)
    check("empty", TextTools.countByte(Array.empty, 0), 0L)

    val out = new Array[Int](3)
    TextTools.fillAll(out, 7)
    check("mutable slice", out.toSeq, Seq(7, 7, 7))

    check(
      "narrow integers",
      TextTools.widen(200.toByte, 60000.toShort, -1, -1),
      200L * 1000000 + 60000L * 1000 - 11
    )
    check("bool", TextTools.isPositive(1, false), true)
    check("inverted bool", TextTools.isPositive(1, true), false)
    check("floating", TextTools.scale(Array(1.0, 2.0), 0.5f), 1.5)

    check("divide", TextTools.divide(6, 2), 3L)
    check("trap", trap(TextTools.divide(1, 0)) != 0, true)
    check("after a trap", TextTools.divide(6, 2), 3L)

    concurrentCalls()
  }

  /** Successes and two kinds of traps must not get mixed up between threads. */
  private def concurrentCalls(): Unit = {
    val divisionByZero = trap(TextTools.divide(1, 0))
    val overflow = trap(TextTools.divide(Long.MinValue, -1))
    check("different traps", divisionByZero != overflow, true)

    val failures = new ConcurrentLinkedQueue[Throwable]
    val start = new CountDownLatch(1)
    val threads =
      (1 to 16).map(id => {
        new Thread(() => {
          try {
            start.await()
            val out = new Array[Int](64)
            (1 to 5000).foreach(i => {
              val value = id * 1000000L + i
              check("concurrent value", TextTools.divide(value, 1), value)
              TextTools.fillAll(out, id)
              check("concurrent slice", out.forall(_ == id), true)
              if (id % 2 == 0)
                check("zero", trap(TextTools.divide(value, 0)), divisionByZero)
              else
                check("min", trap(TextTools.divide(Long.MinValue, -1)), overflow)
            })
          } catch {
            case e: Throwable =>
              val _ = failures.add(e)
          }
        })
      })
    threads.foreach(_.start())
    start.countDown()
    threads.foreach(_.join())
    Option(failures.peek()).foreach(e => throw e)
    println(s"concurrent calls: ${threads.size} threads")
  }

  private def trap(call: => Long): Int =
    try {
      val result = call
      sys.error(s"no trap: $result")
    } catch {
      case e: TextTools.Trap => e.code
    }

  private def check[A](name: String, actual: A, expected: A): Unit =
    if (actual != expected) sys.error(s"$name: $actual != $expected")
}
