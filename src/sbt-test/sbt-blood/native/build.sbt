scalaVersion := "3.3.7"

enablePlugins(BloodNativePlugin)

lazy val changeBlood =
  taskKey[Unit]("Changes only the body of a Blood function")

changeBlood := Def.uncached {
  val lib = bloodSource.value / "lib.blood"
  IO.write(lib, IO.read(lib).replace("-> i32 { 1 }", "-> i32 { 2 }"))
}
