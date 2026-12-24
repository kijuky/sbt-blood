scalaVersion := "3.3.7"

enablePlugins(BloodJvmPlugin)

run / fork := true
run / javaOptions += "--enable-native-access=ALL-UNNAMED"

// The sample has a function that is not callable from Scala on purpose.
bloodBinding / logLevel.withRank(KeyRanks.Invisible) := Level.Error

lazy val changeBlood =
  taskKey[Unit]("Changes only the body of a Blood function")

changeBlood := Def.uncached {
  val lib = bloodSource.value / "lib.blood"
  IO.write(lib, IO.read(lib).replace("-> i32 { 1 }", "-> i32 { 2 }"))
}

lazy val checkFailure =
  taskKey[Unit]("Checks that a wrong version fails, without printing the failure")

checkFailure := Def.uncached {
  given FileConverter = fileConverter.value
  val classpath = (Compile / fullClasspath).value.files.mkString(sys.props("path.separator"))
  val java = file(sys.props("java.home")) / "bin" / "java"
  val options = (run / javaOptions).value
  val command = Seq(java.getPath) ++ options ++ Seq("-cp", classpath, "Main", "2")
  val output = new StringBuffer
  val code =
    scala.sys.process.Process(command) !
      scala.sys.process.ProcessLogger(line => { val _ = output.append(line).append('\n') })
  if (code == 0) sys.error("a wrong version must fail")
  if (!output.toString.contains("version: 1 != 2"))
    sys.error(s"failed for another reason ($code): $output")
}
