# architecture-tests

The rules of the plan, section 4, as tests: [ArchUnit](https://www.archunit.org) reads the class
files of every module with production code and fails the build when a dependency breaks a rule.
Gradle already keeps the modules apart; these tests cover what Gradle cannot see, such as I/O in
`core`, cycles between bounded contexts, and which classes the HTTP adapter may call.

It has test code only. It may depend on every module, which are on its test runtime classpath
only to be scanned, and nothing depends on it. An application module joins the list in
`build.gradle` when it gets production classes of its own, and a new adapter module adds its root
package to `Core`, or the core rules fail on its framework imports.

Core is everything under `no.sikt.nva.uac` outside the adapter and application packages. A
driven port is a core interface that nothing in core implements. An implementation is any class
that implements a core interface, a use case in core or an adapter class, and only the assembly
names one outside its own top-level package. A type declared inside the interface it implements,
such as `FoundUnit.Held`, is a case of that interface and not an implementation.
