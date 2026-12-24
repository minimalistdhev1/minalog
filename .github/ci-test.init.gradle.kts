import org.gradle.api.tasks.testing.Test
import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.gradle.api.tasks.testing.logging.TestLogEvent

// CI-only test tuning applied via `--init-script .github/ci-test.init.gradle.kts`.
// Keeps app/build.gradle.kts untouched while preventing Robolectric OOMs, DataStore singleton
// leakage across test classes, and silent hangs on GitHub Actions runners.
allprojects {
  tasks.withType<Test>().configureEach {
    maxHeapSize = "3072m"
    jvmArgs(
      "-XX:+UseG1GC",
      "-XX:MaxMetaspaceSize=1024m",
      "-Dfile.encoding=UTF-8",
    )
    // Run one test class per fresh JVM to avoid cross-test DataStore/Room/singleton pollution
    // and reclaim Robolectric Android framework memory after each class.
    forkEvery = 1
    maxParallelForks = 1

    testLogging {
      events = setOf(TestLogEvent.FAILED, TestLogEvent.SKIPPED)
      exceptionFormat = TestExceptionFormat.SHORT
      showExceptions = true
      showCauses = true
      showStackTraces = true
    }
  }
}
