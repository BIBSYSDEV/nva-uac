# component-tests

Component tests: the use cases as a client sees them (plan, section 8), through HTTP to the
assembled service, with a PostgreSQL started by Dev Services and tokens from the mock issuer. It
has test code only; nothing depends on it and nothing here is deployed. Docker must be running.

What a route answers is asserted here and nowhere else. The HTTP adapter keeps the tests of what
holds for every route (problems, tokens, the contract), the application modules test only what
their packaging adds, and core and the persistence adapter test their own layer.

One class per route, with Given, When and Then as blocks separated by a blank line. All classes
share one start of the application, so none uses a test profile: each profile starts it again.
The tests write their rows straight into the database and run in the build only. Deployed
environments are tested in
[nva-api-integration-test](https://github.com/BIBSYSDEV/nva-api-integration-test), where the
tests of the Cristin API move to nva-uac phase by phase.
