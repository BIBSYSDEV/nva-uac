# app-server

The application as a plain HTTP server, for EKS, a private cloud and local development: the
`assembly` behind Quarkus's HTTP server, with Jib to build the container image.

- `./gradlew :app-server:quarkusDev` runs it locally on `http://localhost:8080` with Dev Services.
  PostgreSQL is started, migrated and given the few units in `dev/seed`. Keycloak is started on
  port 8180 as the OIDC issuer, with the realm in `dev/keycloak-realm.json`, whose client gets
  the read scope. Docker is required. A token and a request, with `jq` to read the token:

  ```sh
  TOKEN=$(curl -s http://localhost:8180/realms/nva-uac-local/protocol/openid-connect/token \
    -d grant_type=client_credentials -d client_id=local-client \
    -d client_secret=local-development-only | jq -r .access_token)
  curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/organisations/185.90.0.0
  ```

  With [mise](https://mise.jdx.dev), `mise run dev` and `mise run dev-request [identifier]` do
  the same; the tasks are in `mise.toml`.
- `./gradlew :app-server:build -Dquarkus.container-image.build=true` builds the image
  `no.sikt.nva/nva-uac` without a Dockerfile.
- Health is at `/q/health`, the registered OpenAPI document at `/q/openapi`.

Per-environment configuration, the OIDC issuer and the data source, comes from environment
variables or mounted configuration. The test here runs the walking skeleton over plain HTTP
against a PostgreSQL started by Dev Services.
