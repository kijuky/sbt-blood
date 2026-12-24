package sbtblood

import sbt.*
import sbt.Keys.*

/** `.blood` のソースを検査・テストする。ライブラリの形は [[BloodJvmPlugin]] と [[BloodNativePlugin]] が決める。 */
object BloodPlugin extends AutoPlugin {

  object autoImport {
    val bloodExecutable = settingKey[String]("The blood command")
    val bloodSource =
      settingKey[File]("The directory of the Blood package (package.blood)")
    val bloodBuildOptions =
      settingKey[Seq[String]]("Additional options for `blood build`")
    val bloodPackage =
      settingKey[String]("The Scala package of the generated bindings")
    val bloodBuild =
      taskKey[BloodLibrary]("Builds the Blood package as a C ABI library")
    val bloodBinding =
      taskKey[Seq[File]]("Generates the Scala code to call the library")
    val bloodCheck = taskKey[Unit]("Runs `blood check`")
    val bloodTest = taskKey[Unit]("Runs `blood test`")
  }

  import autoImport.*

  override def projectSettings: Seq[Setting[?]] =
    Seq(
      bloodExecutable := Blood.defaultExecutable,
      bloodSource := (Compile / sourceDirectory).value / "blood",
      bloodBuildOptions := Nil,
      bloodPackage := "blood",
      bloodCheck := Def.uncached(command.value.run("check")),
      bloodTest := Def.uncached(command.value.run("test"))
    )

  private[sbtblood] val command: Def.Initialize[Task[Blood]] =
    Def.task {
      Blood(
        bloodExecutable.value,
        bloodSource.value,
        target.value / "blood" / "store",
        streams.value.log
      )
    }

  /** 生成したコードを書く。呼べない関数は、名前と理由を知らせて飛ばす。 */
  private[sbtblood] def binding(
      generate: (String, BloodLibrary) => String
  ): Def.Initialize[Task[Seq[File]]] =
    Def.task {
      val library = bloodBuild.value
      val log = streams.value.log
      library.header.unsupported.foreach(u => {
        log.warn(s"${u.symbol} is not callable from Scala: ${u.reason}")
      })
      val file =
        (Compile / sourceManaged).value / "blood" /
          s"${Names.upperCamel(library.name)}.scala"
      IO.write(file, generate(bloodPackage.value, library))
      Seq(file)
    }
}
