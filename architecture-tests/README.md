# architecture-tests

The rules of the plan, section 4, as tests: [ArchUnit](https://www.archunit.org) reads the class
files of every module with production code and fails the build when a dependency breaks a rule.
Gradle already keeps the modules apart; these tests cover what Gradle cannot see, such as I/O in
`core` and cycles between bounded contexts.

It has test code only. It may depend on every module, which are on its test runtime classpath
only to be scanned, and nothing depends on it. An application module joins the list in
`build.gradle` when it gets production classes of its own, and a new adapter module adds its root
package to `Core`, or the core rules fail on its framework imports.
