import Dependencies.*

// sbt-git's default JGit reader throws NoWorkTreeException in linked git worktrees
// (where `.git` is a file, not a directory), which breaks project loading there.
// Shell out to the git CLI for read-only git ops so GitVersioning loads from
// worktrees too. (sbt-git helper; sets ThisBuild / useConsoleForROGit := true.)
useReadableConsoleGit

lazy val commonScalacOptions = Seq(
  "-encoding",
  "UTF-8",
  "-Xfatal-warnings",
  "-deprecation",
  "-feature",
  "-unchecked",
  "-Wunused:imports,privates,locals,patvars",
  "-Xlint:adapted-args",
  "-language:implicitConversions",
  "-language:higherKinds",
  "-language:existentials",
  "-language:postfixOps",
)

lazy val root = (project in file("."))
  .enablePlugins(GitVersioning, GatlingPlugin)
  .settings(
    name                        := "gatling-jdbc-plugin",
    scalaVersion                := "2.13.18",
    semanticdbEnabled           := true,
    semanticdbVersion           := scalafixSemanticdb.revision,
    Test / scalafixConfig       := Some(file(".scalafix-test.conf")),
    // Do not publish artifacts for Gatling-specific configurations (simulations/tests)
    Gatling / publishArtifact   := false,
    GatlingIt / publishArtifact := false,
    // Binary-compatibility check against the latest published release.
    mimaPreviousArtifacts       := Set(organization.value %% name.value % "1.8.0"),
    // Coverage floor, set just under measured (stmt=84.45% branch=86.19%, 2026-09-22).
    // Only ever moves up.
    coverageMinimumStmtTotal    := 80,
    coverageMinimumBranchTotal  := 82,
    coverageFailOnMinimum       := true,
    // The specs and examples keep using the 1.x API, which is deprecated for 2.0.0.
    Test / scalacOptions += "-Wconf:cat=deprecation&origin=org\\.galaxio\\.gatling\\..*:s",
    libraryDependencies ++= gatling ++ gatlingCore,
    libraryDependencies ++= Seq(hikari, h2jdbc, scalatest, testcontainersPg, postgresJdbc),
    scalacOptions ++= commonScalacOptions,
  )

lazy val benchmarks = (project in file("benchmarks"))
  .enablePlugins(JmhPlugin)
  .dependsOn(root)
  .settings(
    name                     := "gatling-jdbc-plugin-benchmarks",
    scalaVersion             := "2.13.18",
    semanticdbEnabled        := true,
    semanticdbVersion        := scalafixSemanticdb.revision,
    Compile / scalafixConfig := Some(file(".scalafix-test.conf")),
    publish / skip           := true,
    mimaFailOnNoPrevious     := false,
    mimaPreviousArtifacts    := Set.empty,
    coverageEnabled          := false,
    scalacOptions ++= commonScalacOptions,
    libraryDependencies ++= gatlingCore.map(_.withConfigurations(Some("compile"))),
  )
