package org.galaxio.gatling.javaapi

import java.io.File
import java.lang.reflect.Modifier
import java.net.{URI, URLClassLoader}
import java.nio.file.{Files, Path}
import javax.tools.{Diagnostic, DiagnosticCollector, JavaFileObject, SimpleJavaFileObject, ToolProvider}

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

import scala.jdk.CollectionConverters._

/** The `org.galaxio.gatling.javaapi` facade is replaced in 2.0.0: every public type of it says so to javac. `JdbcDsl` says it
  * on its methods, so that a static import of them can be suppressed where it is used.
  */
class FacadeDeprecationSpec extends AnyFlatSpec with Matchers {

  private val facade = Seq(
    "org.galaxio.gatling.javaapi.actions.BatchAction",
    "org.galaxio.gatling.javaapi.actions.BatchActionBuilder",
    "org.galaxio.gatling.javaapi.actions.BatchInsertAction",
    "org.galaxio.gatling.javaapi.actions.BatchInsertBaseAction",
    "org.galaxio.gatling.javaapi.actions.BatchParameterizedUpdateAction",
    "org.galaxio.gatling.javaapi.actions.BatchUpdateAction",
    "org.galaxio.gatling.javaapi.actions.BatchUpdateBaseAction",
    "org.galaxio.gatling.javaapi.actions.BatchUpdateValuesStepAction",
    "org.galaxio.gatling.javaapi.actions.DBBaseAction",
    "org.galaxio.gatling.javaapi.actions.DBCallActionBuilder",
    "org.galaxio.gatling.javaapi.actions.DBCallActionParamStep",
    "org.galaxio.gatling.javaapi.actions.DBInsertActionBuilder",
    "org.galaxio.gatling.javaapi.actions.DBInsertActionValuesStep",
    "org.galaxio.gatling.javaapi.actions.QueryActionBuilder",
    "org.galaxio.gatling.javaapi.actions.QueryActionParamsStep",
    "org.galaxio.gatling.javaapi.actions.RawCallActionBuilder",
    "org.galaxio.gatling.javaapi.actions.RawSqlActionBuilder",
    "org.galaxio.gatling.javaapi.check.simpleCheckType",
    "org.galaxio.gatling.javaapi.internal.Utils",
    "org.galaxio.gatling.javaapi.protocol.JdbcProtocolBuilder",
    "org.galaxio.gatling.javaapi.protocol.JdbcProtocolBuilderBase",
    "org.galaxio.gatling.javaapi.protocol.JdbcProtocolBuilderConnectionSettingsStep",
    "org.galaxio.gatling.javaapi.protocol.JdbcProtocolBuilderPasswordStep",
    "org.galaxio.gatling.javaapi.protocol.JdbcProtocolBuilderUsernameStep",
  )

  private val Dsl = "org.galaxio.gatling.javaapi.JdbcDsl"

  private def marked(mark: java.lang.Deprecated): Boolean =
    Option(mark).exists(a => a.forRemoval() && a.since() == "1.9.0")

  /** Read from the class loaders sbt sets up, and from the JVM itself for a runner that forks. */
  private def testClasspath: String =
    Iterator
      .iterate(getClass.getClassLoader)(_.getParent)
      .takeWhile(_ != null)
      .collect { case loader: URLClassLoader => loader.getURLs.toSeq }
      .flatten
      .map(url => new File(url.toURI).getPath)
      .concat(System.getProperty("java.class.path").split(File.pathSeparator))
      .distinct
      .mkString(File.pathSeparator)

  /** Compiles a simulation that imports `JdbcDsl` statically, with the default flags of javac, and returns its removal
    * warnings.
    */
  private def removalWarnings(classAnnotation: String): Seq[String] = {
    val output: Path = Files.createTempDirectory("facade-deprecation")
    val code         =
      s"""import static org.galaxio.gatling.javaapi.JdbcDsl.*;
         |
         |$classAnnotation
         |public class QuerySimulation {
         |  Object protocol = DB();
         |  Object request = jdbc("q").query("SELECT 1").check(allResults().saveAs("rows"));
         |}
         |""".stripMargin
    val source       = new SimpleJavaFileObject(URI.create("string:///QuerySimulation.java"), JavaFileObject.Kind.SOURCE) {
      override def getCharContent(ignoreEncodingErrors: Boolean): CharSequence = code
    }
    val diagnostics  = new DiagnosticCollector[JavaFileObject]
    val options      = Seq("-classpath", testClasspath, "-d", output.toString).asJava
    try {
      val succeeded =
        ToolProvider.getSystemJavaCompiler.getTask(null, null, diagnostics, options, null, Seq(source).asJava).call()
      val reported  = diagnostics.getDiagnostics.asScala.toSeq

      withClue(reported.mkString("\n"))(succeeded.booleanValue shouldBe true)
      reported.filter(_.getCode == "compiler.warn.has.been.deprecated.for.removal").map(_.getMessage(null))
    } finally {
      Files.walk(output).sorted(java.util.Comparator.reverseOrder[Path]()).forEach(Files.delete(_))
    }
  }

  "Every type of the 1.x Java facade" should "be deprecated for removal since 1.9.0" in {
    val unmarked = facade.filterNot(name => marked(Class.forName(name).getAnnotation(classOf[java.lang.Deprecated])))

    unmarked shouldBe empty
  }

  "JdbcDsl" should "be deprecated for removal since 1.9.0 by each of its public methods, not as a class" in {
    val dsl     = Class.forName(Dsl)
    val methods = dsl.getDeclaredMethods.toSeq.filter(m => Modifier.isPublic(m.getModifiers) && !m.isSynthetic)

    methods.size should be >= 7
    methods.filterNot(m => marked(m.getAnnotation(classOf[java.lang.Deprecated]))).map(_.getName) shouldBe empty
    Option(dsl.getAnnotation(classOf[java.lang.Deprecated])) shouldBe None
  }

  it should "warn a simulation that calls it, with no flags set" in {
    removalWarnings("").mkString("\n") should include("JdbcDsl")
  }

  it should "let @SuppressWarnings on the class silence a static import of it" in {
    removalWarnings("@SuppressWarnings(\"removal\")") shouldBe empty
  }
}
