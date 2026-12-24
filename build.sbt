organization := "io.github.kijuky"
version := "0.1.0-SNAPSHOT"

scalacOptions ++= Seq("-no-indent", "-old-syntax")
scalacOptions ++= Seq("-Werror", "-Wunused:all")

addCommandAlias("fix", "set ThisBuild / semanticdbEnabled := true; scalafixAll")
addCommandAlias(
  "fixCheck",
  "set ThisBuild / semanticdbEnabled := true; scalafixAll --check"
)

lazy val root =
  project
    .in(file("."))
    .enablePlugins(SbtPlugin)
    .settings(
      name := "sbt-blood",
      addSbtPlugin("org.scala-native" % "sbt-scala-native" % "0.5.13"),
      libraryDependencies += "org.scalameta" %% "munit" % "1.3.6" % Test,
      scriptedLaunchOpts ++= Seq(
        "-Xmx1024M",
        s"-Dplugin.version=${version.value}"
      ),
      // 依存の取得先を切り替えているときは、サンプルのビルドにも同じ取得先を使わせる
      scriptedLaunchOpts ++= Seq(
        "sbt.repository.config",
        "sbt.override.build.repos"
      ).flatMap(key => sys.props.get(key).map(value => s"-D$key=$value")),
      scriptedBufferLog := false
    )
