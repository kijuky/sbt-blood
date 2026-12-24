package sbtblood

import java.io.File

/** Blood のソースからビルドした、C ABI のライブラリ。 */
final case class BloodLibrary(name: String, file: File, header: Header)
