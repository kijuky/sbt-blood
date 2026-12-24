package sbtblood

import munit.FunSuite

class NamesSuite extends FunSuite {
  test("Blood の名前を Scala の名前にする") {
    assertEquals(Names.upperCamel("text-tools"), "TextTools")
    assertEquals(Names.lowerCamel("count_lines"), "countLines")
    assertEquals(Names.lowerCamel("type"), "`type`")
  }
}
