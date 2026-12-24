import org.scalajs.linker.interface.ModuleInitializer

name := "sample"
scalaVersion := "3.3.7"
scalacOptions ++= Seq("-Werror", "-Wunused:all")

enablePlugins(BloodJsPlugin)

lazy val expected = settingKey[String]("The version that the Blood code must return")

expected := "1"

scalaJSUseMainModuleInitializer := true
Compile / scalaJSMainModuleInitializer :=
  Some(ModuleInitializer.mainMethodWithArgs("Main", "main", List(expected.value)))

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
  val _ = (Compile / fastLinkJS).value
  val main = (Compile / fastLinkJS / scalaJSLinkerOutputDirectory).value / "main.js"
  val output = new StringBuffer
  val code =
    scala.sys.process.Process(Seq("node", main.getPath)) !
      scala.sys.process.ProcessLogger(line => { val _ = output.append(line).append('\n') })
  if (code == 0) sys.error("a wrong version must fail")
  if (!output.toString.contains("version: 1 != 2"))
    sys.error(s"failed for another reason ($code): $output")
}

addCommandAlias(
  "useWebAssembly",
  "set scalaJSLinkerConfig ~= (_.withModuleKind(ModuleKind.ESModule).withESFeatures(_.withESVersion(org.scalajs.linker.interface.ESVersion.ES2022).withUseWebAssembly(true)))"
)
