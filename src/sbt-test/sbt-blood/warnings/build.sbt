// The generated code must have no warnings, even when no function takes a slice.
ThisBuild / scalaVersion := "3.3.7"
ThisBuild / scalacOptions ++= Seq("-Werror", "-Wunused:all")

lazy val shared = bloodSource := (LocalRootProject / baseDirectory).value / "blood"

lazy val native = project.enablePlugins(BloodNativePlugin).settings(shared)
lazy val jvm = project.enablePlugins(BloodJvmPlugin).settings(shared)
lazy val js = project.enablePlugins(BloodJsPlugin).settings(shared)
