package sbtblood

import sbt.*
import sbt.util.Logger

import scala.sys.process.Process
import scala.sys.process.ProcessLogger

/** `blood` コマンドを、このプラグインが対応する版で動かす。ストアは store に置き、ソースのフォルダーを汚さない。 */
private[sbtblood] final class Blood(
    executable: String,
    source: File,
    store: File,
    log: Logger
) {
  def run(args: String*): Unit = {
    val command = Seq(executable, "--db", store.getPath) ++ args
    log.debug(command.mkString(" "))
    val code =
      Process(
        command,
        source,
        "BLOOD_TOOLCHAIN" -> BloodVersion
      ) ! ProcessLogger(log.info(_), log.error(_))
    if (code != 0) sys.error(s"`blood ${args.mkString(" ")}` failed ($code)")
  }

  def build(
      name: String,
      emit: String,
      options: Seq[String],
      library: File,
      header: File
  ): BloodLibrary = {
    val outputs =
      Seq(
        "--emit",
        emit,
        "--emit-header",
        header.getPath,
        "-o",
        library.getPath
      )
    run((Seq("build", name) ++ outputs ++ options)*)
    BloodLibrary(name, library, Header.parse(IO.read(header)))
  }
}

private[sbtblood] object Blood {
  private val Name = """(?m)^\s*name:\s*"([^"]+)"""".r

  /** PATH に無ければ、公式のインストーラーが置く場所のものを使う */
  def defaultExecutable: String = {
    val onPath =
      sys.env
        .getOrElse("PATH", "")
        .split(java.io.File.pathSeparator)
        .exists(dir => (file(dir) / "blood").canExecute)
    val installed = file(sys.props("user.home")) / ".blood" / "bin" / "blood"
    if (!onPath && installed.canExecute) installed.getPath else "blood"
  }

  def packageName(source: File): String = {
    val manifest = source / "package.blood"
    if (!manifest.isFile) sys.error(s"$manifest is not found")
    Name
      .findFirstMatchIn(IO.read(manifest))
      .map(_.group(1))
      .getOrElse(sys.error(s"$manifest has no package name"))
  }
}
