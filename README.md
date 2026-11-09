# gateway-service

Single entry point for the MIND backend. It is a Spring Cloud Gateway
(WebFlux) edge that terminates client traffic, validates the bearer token with a
custom gateway filter, aggregates every service's OpenAPI document into one
Swagger UI, and proxies each URI prefix to the owning service.

## Runtime shape

| Item | Value |
| --- | --- |
| Port | `9090` |
| Spring application name | `gateway-service` |
| Config Server data | `gateway-service, common-config` |
| Stack | `spring-cloud-starter-gateway-server-webflux`, `spring-boot-starter-webflux`, `springdoc-openapi-starter-webflux-ui:3.1.1` |
| Module | 3 classes — `GatewayApplication`, `GatewayConfig`, `TokenFilter` |

```
gateway-service
└── com.mapnadigital.insights.gateway
    ├── GatewayApplication   @SpringBootApplication (+ excluded auto-configs), @Import(SwaggerConfig),
    │                        @EnableConfigurationProperties({GatewayConfig, JwtConfig});
    │                        declares MessageSource, LocalValidatorFactoryBean, ResponseEntityTemplate beans
    ├── GatewayConfig        @ConfigurationProperties(prefix = "proxy") -> Map<String,String> routes
    └── TokenFilter          extends AbstractGatewayFilterFactory<GatewayConfig>, registered as `TokenFilter`
```

The application deliberately excludes JDBC, Hibernate, Redis, servlet and
reactive security auto-configuration (`excludeName` list in `GatewayApplication`)
because the edge has no database: authentication happens in `TokenFilter` only.

## Routing

The route table lives in the Config Server
(`../config-service/src/main/resources/local`) and targets
the docker/compose service hosts, e.g. `http://alarm-svc`, `http://device-svc`.

| Route id | Path predicate | Filters |
| --- | --- | --- |
| `alarm-service` | `/alarm/definition/**, /alarm/type/**, /alarm/severity/**, /alarm/current/**, /alarm/event/**` | `TokenFilter` |
| `dashboard-service` | `/dashboard/**` | `TokenFilter` |
| `data-service` | `/data/**` | `TokenFilter` |
| `device-service` | `/device/**` | `TokenFilter` |
| `scenario-service` | `/scenario/**` | `TokenFilter` |
| `sms-service` | `/sms/**` | `TokenFilter` |
| `user-service` | `/auth/**, /user/**, /group/**, /company/**, /user-group/**, /user-company/**` | `TokenFilter` |
| `unauthorized_api` | `/auth/captcha, /auth/login/**, /auth/u-login, /auth/register, /auth/verify, /auth/validate/**, /auth/refresh` | none (public) |
| `wallet-service` | `/wallet/**, /transaction/**` | `TokenFilter` |
| `notification-service` | `/notification/**` | `TokenFilter` |
| `notification-websocket` | `/ws` (WebSocket upgrade) | `TokenFilter` |
| `ota-service` | `/ota/**` | `TokenFilter` |
| `share-service` | `/share/**, /shared-device/**, /constant/**` | `TokenFilter` |
| `mindx-service`, `support-service`, `topic-service`, `place-service`, `traffic-service`, `lns-service`, `bill-service` | matching prefix | `TokenFilter` (some also `StripPrefix=1`) |
| `config-service` | `/app/{appType}/{appName}` | `TokenFilter`, `SetPath=/{appName}-{appType}/default` |

Each service also has a `*-docs` route that rewrites `/<svc>/v3/api-docs` to
`/v3/api-docs`, which is what makes the aggregated Swagger UI work.

## Cross-cutting behaviour

- **CORS**: `globalcors` allows all origins/methods/headers with credentials and
  the default `DedupeResponseHeader=Access-Control-Allow-Origin Access-Control-Allow-Credentials`
  filter prevents duplicated headers.
- **Auth**: `TokenFilter` implements the filtering contract of
  `AbstractGatewayFilterFactory<GatewayConfig>`; `GatewayConfig` binds the
  `proxy.routes` map (source path -> target URL) supplied by
  `proxy.yml` / `proxy-new.yml` in the Config Server.
- **WebSocket**: the `notification-websocket` route (`Path=/ws`,
  `uri: ws://notification-svc`) proxies client WebSocket connections to
  `notification-service`. `TokenFilter` validates the JWT before the upgrade:
  the token is read from the `sys-key` header or, for browser clients, from the
  `Sec-WebSocket-Protocol` header (`jwt.name.websocket-token`). The authenticated
  user is then bound to the session by `notification-service`.
- **Docs**: springdoc exposes `/v3/api-docs` and `/swagger-ui/index.html` with an
  explicit `urls` list (user, alarm, dashboard, data, device, mindx, scenario,
  support, wallet, ota, share, lns).
- **Errors/i18n**: `GatewayApplication` builds `ResponseEntityTemplate` from a
  reloadable `MessageSource` (`messages`, `sharedMessages`, 10s cache) and wires
  it into the validator, so validation errors are localised (`messages.properties`
  / `messages_fa.properties` in `src/main/resources`).

## Build and run

```bash
./dev build
./dev run          # local process, expects the Config Server at http://localhost:9088
./dev deploy       # remote host configured in the script header
./dev start|stop|restart|log
```
