package sbtblood

import sbt.*
import sbt.Keys.*
import sbtblood.BloodPlugin.autoImport.*

/** JVM から Blood の関数を呼べるようにする。共有ライブラリはリソースとして入れる。 */
object BloodJvmPlugin extends AutoPlugin {
  override def requires: Plugins = BloodPlugin && plugins.JvmPlugin

  override def projectSettings: Seq[Setting[?]] =
    Seq(
      bloodBuild := Def.uncached {
        val name = Blood.packageName(bloodSource.value)
        val dir = target.value / "blood"
        IO.createDirectory(dir)
        BloodPlugin.command.value.build(
          name,
          "cdylib",
          bloodBuildOptions.value,
          dir / System.mapLibraryName(name),
          dir / s"$name.h"
        )
      },
      bloodBinding := Def.uncached(
        BloodPlugin
          .binding((pkg, library) => {
            JvmBinding.generate(
              pkg,
              Names.upperCamel(library.name),
              library.name,
              library.header.functions
            )
          })
          .value
      ),
      Compile / sourceGenerators += bloodBinding.taskValue,
      Compile / resourceGenerators += Def.task {
        val library = bloodBuild.value.file
        val resource =
          (Compile / resourceManaged).value / JvmBinding.ResourceDirectory /
            library.getName
        IO.copyFile(library, resource)
        Seq(resource)
      }.taskValue
    )
}
