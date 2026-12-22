package ba.sake.deder.packager

class JlinkSuite extends munit.FunSuite {

  test("the feature version comes from the JDK's release file") {
    assertEquals(Jlink.parseFeatureVersion("IMPLEMENTOR=\"Eclipse\"\nJAVA_VERSION=\"21.0.13\"\n"), Some(21))
    assertEquals(Jlink.parseFeatureVersion("JAVA_VERSION=\"25\"\n"), Some(25))
    assertEquals(Jlink.parseFeatureVersion("OTHER=1\n"), None)
  }

  test("jdeps output is a comma-separated module list, on its last line") {
    assertEquals(Jlink.parseModules("java.base,java.sql\n"), Seq("java.base", "java.sql"))
    assertEquals(Jlink.parseModules("Warning: something\njava.base\n"), Seq("java.base"))
    assertEquals(Jlink.parseModules(""), Seq.empty)
  }

  test("jdeps finds the modules of real JARs") {
    val jdk = Jlink.jdkHome(None)
    assume(os.exists(jdk / "bin" / "jdeps"), s"$jdk has no jdeps")
    // os-lib, on the test classpath, uses java.base only
    val osLib = os.Path(classOf[os.Path].getProtectionDomain.getCodeSource.getLocation.toURI)
    assert(Jlink.requiredModules(jdk, Seq(osLib)).contains("java.base"))
  }

  test("the cache key changes with the JARs, the extra modules and the options") {
    val jdk = Jlink.jdkHome(None)
    assume(os.exists(jdk / "release"))
    val dir = os.temp.dir()
    try {
      val jar = dir / "a.jar"
      os.write(jar, "a")
      val key = Jlink.cacheKey(jdk, Seq(jar), Seq.empty, Seq("--strip-debug"))
      assertEquals(Jlink.cacheKey(jdk, Seq(jar), Seq.empty, Seq("--strip-debug")), key)
      assertNotEquals(Jlink.cacheKey(jdk, Seq(jar), Seq("java.naming"), Seq("--strip-debug")), key)
      assertNotEquals(Jlink.cacheKey(jdk, Seq(jar), Seq.empty, Seq.empty), key)
      os.write.over(jar, "longer")
      assertNotEquals(Jlink.cacheKey(jdk, Seq(jar), Seq.empty, Seq("--strip-debug")), key)
    } finally os.remove.all(dir)
  }
}
