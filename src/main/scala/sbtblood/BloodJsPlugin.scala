package sbtblood

import org.scalajs.sbtplugin.ScalaJSPlugin
import sbt.*
import sbt.Keys.*
import sbtblood.BloodPlugin.autoImport.*

/** Scala.js から Blood の関数を呼べるようにする。WebAssembly にして、生成するコードに埋め込む。 */
object BloodJsPlugin extends AutoPlugin {
  override def requires: Plugins = BloodPlugin && ScalaJSPlugin

  override def projectSettings: Seq[Setting[?]] =
    Seq(
      bloodBuild := Def.uncached {
        val name = Blood.packageName(bloodSource.value)
        val dir = target.value / "blood"
        IO.createDirectory(dir)
        val built =
          BloodPlugin.command.value.build(
            name,
            "cdylib",
            Seq("--target", "wasm32-unknown-unknown") ++
              bloodBuildOptions.value,
            dir / s"$name.wasm",
            dir / s"$name.h"
          )
        built.copy(header = JsBinding.restrict(built.header))
      },
      bloodBinding := Def.uncached(
        BloodPlugin
          .binding((pkg, library) => {
            JsBinding.generate(
              pkg,
              Names.upperCamel(library.name),
              IO.readBytes(library.file),
              library.header.functions
            )
          })
          .value
      ),
      Compile / sourceGenerators += bloodBinding.taskValue
    )
}
