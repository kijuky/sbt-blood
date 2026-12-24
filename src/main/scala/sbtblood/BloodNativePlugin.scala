package sbtblood

import sbt.*
import sbt.Keys.*
import sbtblood.BloodPlugin.autoImport.*

import scala.scalanative.sbtplugin.ScalaNativePlugin
import scala.scalanative.sbtplugin.ScalaNativePlugin.autoImport.nativeConfig

/** Scala Native から Blood の関数を呼べるようにする。静的ライブラリをリンクする。 */
object BloodNativePlugin extends AutoPlugin {
  override def requires: Plugins = BloodPlugin && ScalaNativePlugin

  override def projectSettings: Seq[Setting[?]] =
    Seq(
      bloodBuild := Def.uncached {
        val name = Blood.packageName(bloodSource.value)
        val dir = target.value / "blood"
        IO.createDirectory(dir)
        val built =
          BloodPlugin.command.value.build(
            name,
            "staticlib",
            bloodBuildOptions.value,
            dir / s"lib$name.a",
            dir / s"$name.h"
          )
        built.copy(file = versioned(built.file))
      },
      bloodBinding := Def.uncached(
        BloodPlugin
          .binding((pkg, library) => {
            NativeBinding.generate(
              pkg,
              Names.upperCamel(library.name),
              library.header.functions
            )
          })
          .value
      ),
      Compile / sourceGenerators += bloodBinding.taskValue,
      nativeConfig := Def.uncached {
        val config = nativeConfig.value
        config.withLinkingOptions(
          config.linkingOptions :+ bloodBuild.value.file.getPath
        )
      }
    )

  /** Scala Native は、リンクのオプションが同じなら再リンクを省く。中身が変わったことが伝わるように、中身から決まるフォルダーに置く。 */
  private def versioned(library: File): File = {
    val parent = library.getParentFile / "lib"
    val file = parent / Hash.toHex(Hash(library)) / library.getName
    if (!file.isFile) {
      IO.delete(parent)
      IO.copyFile(library, file)
    }
    file
  }
}
