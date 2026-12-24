# sbt-blood

An sbt 2 plugin to call [Blood](https://github.com/anomalyco/blood) from Scala.
It builds `.blood` sources as a C ABI library and generates the Scala code to call it,
for Scala Native, the JVM and Scala.js.

Blood is pre-alpha, and so is this plugin.

## Requirements

- sbt 2
- [Blood](https://github.com/anomalyco/blood#get-started) (`blood` on the `PATH` or in `~/.blood/bin`) and Clang 16+
- One of:
  - Scala Native 0.5
  - Java 22+ on the JVM
  - Scala.js 1.23+, and `wasm-ld` of LLVM 23+ (`brew install lld`) on the `PATH` or in `BLOOD_WASM_LD`

## Setup

```scala
// project/plugins.sbt
addSbtPlugin("io.github.kijuky" % "sbt-blood-0.0.22" % "0.2.0")
```

The artifact name ends with the Blood version. The plugin always uses that version,
and Blood downloads it if it is not installed.

```scala
// build.sbt
enablePlugins(BloodNativePlugin) // Scala Native
enablePlugins(BloodJvmPlugin)    // JVM
enablePlugins(BloodJsPlugin)     // Scala.js
```

Enable one of them. On the JVM, run with `--enable-native-access=ALL-UNNAMED`.

## Usage

Put a Blood package in `src/main/blood`.

```
// src/main/blood/package.blood
Package {
    name: "text-tools"
    ffi: Ffi { symbols: ["count_byte"] }
}
```

```rust
// src/main/blood/lib.blood
namespace text_tools

@export("count_byte")
pub fn count_byte(text: [u8], needle: u8) -> u64 {
    let n: u64 = 0
    for i in 0..text.len {
        if text[i] == needle { n += 1 }
    }
    n
}
```

Then call it from Scala.

```scala
import blood.TextTools

TextTools.countByte("banana".getBytes, 'a'.toByte) // 3
```

A Blood trap, such as an integer overflow or an out-of-bounds index, is thrown as `TextTools.Trap`.

## Types

| Blood | Scala |
|---|---|
| `bool` | `Boolean` |
| `i8` `u8` / `i16` `u16` / `i32` `u32` / `i64` `u64` | `Byte` / `Short` / `Int` / `Long` |
| `f32` / `f64` | `Float` / `Double` |
| `[T]`, `mut [T]` of the numbers above | `Array[T]` |

Unsigned values keep their bits: `255u8` is `-1: Byte`.
Functions with other types are skipped with a warning.

## Scala.js

The Blood code is compiled to WebAssembly and embedded in the generated Scala code,
so there is no `.wasm` file to serve or to bundle.

- Arrays are copied to and from the memory of the WebAssembly module.
  Pass a lot of data in one call rather than a little in many calls.
- The module is compiled synchronously on the first call. Browsers limit its size on the main thread.
- A page with a Content Security Policy needs `'wasm-unsafe-eval'` in `script-src`.

## Keys

| Key | Default | |
|---|---|---|
| `bloodSource` | `src/main/blood` | The directory of the Blood package |
| `bloodPackage` | `blood` | The Scala package of the generated code |
| `bloodBuildOptions` | `Nil` | Additional options for `blood build` |
| `bloodExecutable` | `blood` | The `blood` command |
| `bloodCheck` / `bloodTest` | | Run `blood check` / `blood test` |

## Restrictions

- One Blood package per Scala Native binary, because the Blood runtime is linked statically.
- The library is built for the machine that runs sbt. A JVM jar works only on the same OS and CPU.
  Scala.js output works everywhere.

## Release

Push a tag `vX.Y.Z`.

## License

Apache-2.0
