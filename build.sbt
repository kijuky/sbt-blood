organization := "io.github.kijuky"
homepage := Some(url("https://github.com/kijuky/sbt-blood"))
description := "Calls Blood from Scala"
licenses := Seq(License.Apache2)
versionScheme := Some("early-semver")
developers :=
  List(
    Developer(
      "kijuky",
      "Kizuki YASUE",
      "40358+kijuky@users.noreply.github.com",
      url("https://github.com/kijuky")
    )
  )

// Blood は 1.0 まで互換性が無いので、対応する版ごとに別のアーティファクトにする
val bloodVersion = settingKey[String]("The Blood version this plugin uses")
bloodVersion := IO.read(file(".blood-version")).trim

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
      moduleName := s"sbt-blood-${bloodVersion.value}",
      Compile / sourceGenerators += Def.task {
        val file = (Compile / sourceManaged).value / "BloodVersion.scala"
        IO.write(
          file,
          s"""package sbtblood
             |
             |private[sbtblood] val BloodVersion = "${bloodVersion.value}"
             |""".stripMargin
        )
        Seq(file)
      }.taskValue,
      addSbtPlugin("org.scala-native" % "sbt-scala-native" % "0.5.13"),
      libraryDependencies += "org.scalameta" %% "munit" % "1.3.6" % Test,
      scriptedLaunchOpts ++= Seq(
        "-Xmx1024M",
        s"-Dplugin.name=${moduleName.value}",
        s"-Dplugin.version=${version.value}"
      ),
      // 依存の取得先を切り替えているときは、サンプルのビルドにも同じ取得先を使わせる
      scriptedLaunchOpts ++= Seq(
        "sbt.repository.config",
        "sbt.override.build.repos"
      ).flatMap(key => sys.props.get(key).map(value => s"-D$key=$value")),
      scriptedBufferLog := false
    )
